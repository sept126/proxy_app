package com.sep.proxy

import java.io.*
import java.net.*
import java.util.concurrent.*
import kotlin.concurrent.thread

// SOCKS5 lokal: TCP diteruskan ke proxy, DNS (UDP) diubah jadi DNS lewat TCP
class Relay(private val host: String, private val port: Int, private val user: String,
            private val pass: String, private val dns: String,
            private val tls: Boolean, private val udpOn: Boolean) : Closeable {
    private val server = ServerSocket(0, 256, InetAddress.getByName("127.0.0.1"))
    val localPort get() = server.localPort
    private val pool = Executors.newFixedThreadPool(8)
    private val conn = ThreadLocal<Socket>()
    private val cache = ConcurrentHashMap<String, Pair<Long, ByteArray>>()

    init { thread { while (!server.isClosed) runCatching { val c = server.accept(); thread { handle(c) } } } }

    private fun DataInputStream.read(n: Int) = ByteArray(n).also { readFully(it) }

    private fun upstream(): Socket {
        val s = bukaSoket(host, port, tls)
        try {
            val i = DataInputStream(s.getInputStream()); val o = s.getOutputStream()
            val m = if (user.isEmpty()) 0 else 2
            o.write(byteArrayOf(5, 1, m.toByte())); check(i.read(2)[1].toInt() == m)
            if (m == 2) {
                val u = user.toByteArray(); val p = pass.toByteArray()
                o.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                check(i.read(2)[1].toInt() == 0)
            }
            return s
        } catch (e: Exception) { s.close(); throw e }
    }

    // UDP ASSOCIATE ke server; balasannya diteruskan ke klien lokal
    private fun asosiasi(lokal: DatagramSocket, klien: SocketAddress): Pair<Socket, DatagramSocket> {
        val c = upstream()
        try {
            c.getOutputStream().write(byteArrayOf(5, 3, 0, 1, 0, 0, 0, 0, 0, 0))
            val r = DataInputStream(c.getInputStream()).read(10)
            check(r[1].toInt() == 0 && r[3].toInt() == 1)
            var ip = InetAddress.getByAddress(r.copyOfRange(4, 8))
            if (ip.isAnyLocalAddress) ip = c.inetAddress
            val u = DatagramSocket()
            u.connect(ip, ((r[8].toInt() and 255) shl 8) or (r[9].toInt() and 255))
            c.soTimeout = 0
            thread {
                val buf = ByteArray(65535)
                while (!u.isClosed) runCatching {
                    val pk = DatagramPacket(buf, buf.size); u.receive(pk)
                    lokal.send(DatagramPacket(buf, pk.length, klien))
                }
            }
            return c to u
        } catch (e: Exception) { c.close(); throw e }
    }

    private fun handle(c: Socket) = runCatching {
        c.use {
            val i = DataInputStream(c.getInputStream()); val o = c.getOutputStream()
            i.read(i.read(2)[1].toInt() and 255); o.write(byteArrayOf(5, 0))
            val head = i.read(4)
            val len = when (head[3].toInt()) { 1 -> byteArrayOf(); 4 -> byteArrayOf(); else -> i.read(1) }
            val n = when (head[3].toInt()) { 1 -> 4; 4 -> 16; else -> len[0].toInt() and 255 }
            val req = head + len + i.read(n + 2)
            if (head[1].toInt() == 3) udp(i, o) else upstream().use { s ->
                s.soTimeout = 0; s.getOutputStream().write(req)
                val t = thread { runCatching { s.getInputStream().copyTo(o) }; runCatching { c.close() } }
                runCatching { i.copyTo(s.getOutputStream()) }
                s.close(); t.join()
            }
        }
    }

    private fun udp(i: InputStream, o: OutputStream) {
        val d = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        o.write(byteArrayOf(5, 0, 0, 1, 127, 0, 0, 1, (d.localPort shr 8).toByte(), d.localPort.toByte()))
        var naik: Pair<Socket, DatagramSocket>? = null
        thread {
            val buf = ByteArray(65535)
            var gagal = false
            while (!d.isClosed) runCatching {
                val pk = DatagramPacket(buf, buf.size); d.receive(pk)
                val m = buf.copyOf(pk.length)
                val h = when (m[3].toInt()) { 1 -> 10; 4 -> 22; else -> 7 + (m[4].toInt() and 255) }
                val dport = ((m[h - 2].toInt() and 255) shl 8) or (m[h - 1].toInt() and 255)
                if (dport == 53 && dns.isNotEmpty()) {
                    val from = pk.socketAddress
                    pool.execute { runCatching {
                        val r = m.copyOf(h) + query(m.copyOfRange(h, m.size))
                        d.send(DatagramPacket(r, r.size, from))
                    } }
                } else if (udpOn && !gagal) {
                    if (naik == null) naik = runCatching { asosiasi(d, pk.socketAddress) }
                        .onFailure { gagal = true }.getOrNull()
                    naik?.second?.send(DatagramPacket(m, m.size))
                }
                Unit
            }
        }
        runCatching { while (i.read() >= 0) {} }
        d.close()
        naik?.let { it.first.close(); it.second.close() }
    }

    private fun query(q: ByteArray): ByteArray {
        val key = q.copyOfRange(2, q.size).contentToString()
        cache[key]?.let { if (it.first > System.currentTimeMillis()) return q.copyOf(2) + it.second }
        var last: Exception? = null
        repeat(2) {
            try {
                val s = conn.get()?.takeIf { !it.isClosed } ?: upstream().also { s ->
                    val ip = InetAddress.getAllByName(dns).first { it is java.net.Inet4Address }.address
                    s.getOutputStream().write(byteArrayOf(5, 1, 0, 1) + ip + byteArrayOf(0, 53))
                    check(DataInputStream(s.getInputStream()).read(10)[1].toInt() == 0)
                    conn.set(s)
                }
                s.getOutputStream().write(byteArrayOf((q.size shr 8).toByte(), q.size.toByte()) + q)
                val i = DataInputStream(s.getInputStream())
                val a = i.read(i.readUnsignedShort())
                cache[key] = System.currentTimeMillis() + 60000 to a.copyOfRange(2, a.size)
                return a
            } catch (e: Exception) { last = e; conn.get()?.close(); conn.remove() }
        }
        throw last!!
    }

    override fun close() { server.close(); pool.shutdownNow() }
}
