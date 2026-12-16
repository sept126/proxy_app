package com.sep.proxy

import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket

fun socksTest(host: String, port: Int, user: String, pass: String): String {
    var step = "konek ke server"
    return try {
        Socket().use { s ->
            s.connect(InetSocketAddress(host, port), 15000); s.soTimeout = 30000
            val i = DataInputStream(s.getInputStream()); val o = s.getOutputStream()
            fun read(n: Int) = ByteArray(n).also { i.readFully(it) }
            step = "salam SOCKS5"
            o.write(byteArrayOf(5, 1, 2))
            if (read(2)[1].toInt() != 2) return "Server menolak metode user/password"
            step = "autentikasi"
            val u = user.toByteArray(); val p = pass.toByteArray()
            o.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
            if (read(2)[1].toInt() != 0) return "Autentikasi ditolak: cek username/password"
            step = "CONNECT"
            val d = "api.ipify.org".toByteArray()
            o.write(byteArrayOf(5, 1, 0, 3, d.size.toByte()) + d + byteArrayOf(0, 80))
            val r = read(4)
            if (r[1].toInt() != 0) return "CONNECT ditolak, kode SOCKS5 = ${r[1].toInt() and 255}"
            val len = when (r[3].toInt()) { 1 -> 4; 4 -> 16; else -> read(1)[0].toInt() and 255 }
            read(len + 2)
            step = "cek IP"
            o.write("GET / HTTP/1.1\r\nHost: api.ipify.org\r\nConnection: close\r\n\r\n".toByteArray())
            "OK, IP: " + i.readBytes().decodeToString().substringAfter("\r\n\r\n").trim()
        }
    } catch (e: Exception) { "Gagal saat $step: ${e.message}" }
}
