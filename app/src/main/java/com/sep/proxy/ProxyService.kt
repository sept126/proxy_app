package com.sep.proxy

import android.app.*
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import hev.htproxy.TProxyService
import java.io.File

class ProxyService : VpnService() {
    companion object { var running = false }
    private var tun: ParcelFileDescriptor? = null
    private var relay: Relay? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        stopTunnel()
        if (i == null || i.action == "stop") { stopSelf(); return START_NOT_STICKY }
        val p = getSharedPreferences("p", MODE_PRIVATE)
        fun q(k: String) = "'" + p.getString(k, "")!!.replace("'", "''") + "'"
        val dns = p.getString("dns", "")!!
        try {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel("v", "Proxy", NotificationManager.IMPORTANCE_LOW))
            startForeground(1, Notification.Builder(this, "v").setContentTitle("Proxy aktif")
                .setSmallIcon(android.R.drawable.ic_lock_lock).build())
            val b = Builder().setSession("Sep Proxy").setMtu(8500)
                .addAddress("198.18.0.1", 32).addRoute("0.0.0.0", 0)
                .addAddress("fc00::1", 128).addRoute("::", 0)
                .addDnsServer(if (dns.isEmpty()) "198.18.0.2" else if (dns.matches(Regex("[0-9.]+"))) dns else "1.1.1.1")
                .addDisallowedApplication(packageName)
            tun = b.establish() ?: error("Izin VPN ditolak")
            val tls = p.getBoolean("tls", false)
            val udp = p.getBoolean("udp", true) && !tls
            if (dns.isNotEmpty() || tls || !udp) relay = Relay(p.getString("host", "")!!, p.getString("port", "824")!!.toInt(),
                p.getString("user", "")!!, p.getString("pass", "")!!, dns, tls, udp)
            var y = "tunnel:\n  mtu: 8500\nsocks5:\n  address: ${if (relay != null) "'127.0.0.1'" else q("host")}\n" +
                "  port: ${relay?.localPort ?: p.getString("port", "824")!!.toInt()}\n  udp: 'udp'\n" +
                (if (relay != null) "" else "  username: ${q("user")}\n  password: ${q("pass")}\n")
            if (dns.isEmpty()) y += "mapdns:\n  address: 198.18.0.2\n  port: 53\n" +
                "  network: 100.64.0.0\n  netmask: 255.192.0.0\n  cache-size: 10000\n"
            val f = File(filesDir, "c.yml").apply { writeText(y) }
            check(TProxyService.TProxyStartService(f.path, tun!!.fd)) { "Tunnel gagal start" }
            running = true
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Error: ${e.message}", 1).show()
            stopTunnel(); stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun stopTunnel() {
        running = false
        if (tun != null) { TProxyService.TProxyStopService(); tun?.close(); tun = null }
        relay?.close(); relay = null
    }
    override fun onDestroy() { stopTunnel() }
}
