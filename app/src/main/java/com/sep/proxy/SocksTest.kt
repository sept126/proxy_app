package com.sep.proxy

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket

fun socksTest(host: String, port: Int, user: String, pass: String): String {
    var sock: Socket? = null
    return try {
        val targetHost = "ip-api.com"
        val targetPort = 80
        sock = Socket()
        sock.soTimeout = 15000
        sock.connect(InetSocketAddress(host, port), 15000)

        val out = sock.getOutputStream()
        val inp = sock.getInputStream()

        // 1. SOCKS5 Greeting
        if (user.isNotEmpty()) {
            out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            out.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        out.flush()

        val ver = inp.read()
        val method = inp.read()
        if (ver != 0x05) return "Gagal: bukan server SOCKS5 (ver=$ver)"
        if (method == 0xFF) return "Gagal: metode auth ditolak"

        // 2. Username/Password Auth
        if (method == 0x02) {
            val u = user.toByteArray(Charsets.UTF_8)
            val p = pass.toByteArray(Charsets.UTF_8)
            val auth = ByteArrayOutputStream().apply {
                write(0x01)
                write(u.size)
                write(u)
                write(p.size)
                write(p)
            }.toByteArray()
            out.write(auth)
            out.flush()

            val authVer = inp.read()
            val authStatus = inp.read()
            if (authVer != 0x01 || authStatus != 0x00) {
                return "Gagal: autentikasi proxy ditolak ($authStatus)"
            }
        }

        // 3. CONNECT request ke ip-api.com:80
        val hostBytes = targetHost.toByteArray(Charsets.UTF_8)
        val req = ByteArrayOutputStream().apply {
            write(0x05)
            write(0x01)
            write(0x00)
            write(0x03)
            write(hostBytes.size)
            write(hostBytes)
            write((targetPort shr 8) and 0xFF)
            write(targetPort and 0xFF)
        }.toByteArray()
        out.write(req)
        out.flush()

        val rVer = inp.read()
        val rep = inp.read()
        inp.read() // RSV
        val atyp = inp.read()
        when (atyp) {
            0x01 -> { val b = ByteArray(4); inp.read(b) }
            0x03 -> { val len = inp.read(); if (len > 0) { val b = ByteArray(len); inp.read(b) } }
            0x04 -> { val b = ByteArray(16); inp.read(b) }
        }
        inp.read(); inp.read() // BND.PORT

        if (rVer != 0x05 || rep != 0x00) {
            return "CONNECT ditolak, kode SOCKS5 = $rep"
        }

        // 4. Kirim HTTP GET ke ip-api.com untuk ambil IP + daerah
        val httpReq = "GET /json/?fields=status,message,query,country,countryCode,regionName,city HTTP/1.1\r\n" +
            "Host: $targetHost\r\n" +
            "User-Agent: curl/7.81.0\r\n" +
            "Accept-Encoding: identity\r\n" +
            "Connection: close\r\n\r\n"
        out.write(httpReq.toByteArray(Charsets.UTF_8))
        out.flush()

        val resp = inp.readBytes().toString(Charsets.UTF_8)
        if (resp.isBlank()) {
            return "Gagal cek IP: respons kosong dari server proxy/tujuan"
        }
        val body = resp.substringAfter("\r\n\r\n", resp).trim()
        if (!body.startsWith("{")) {
            return "Gagal cek IP: respons bukan JSON (${body.take(80)})"
        }

        val json = JSONObject(body)
        if (json.optString("status") == "success") {
            val ip = json.optString("query")
            val country = json.optString("country")
            val cc = json.optString("countryCode")
            val region = json.optString("regionName")
            val city = json.optString("city")
            val loc = listOf(city, region, "$country ($cc)").filter { it.isNotBlank() && it != " ()" }.joinToString(", ")
            "IP Aktif: $ip\nLokasi: $loc"
        } else {
            "Gagal cek IP: ${json.optString("message", body)}"
        }
    } catch (e: Exception) {
        "Error: ${e.javaClass.simpleName}: ${e.message}"
    } finally {
        try { sock?.close() } catch (_: Exception) {}
    }
}
