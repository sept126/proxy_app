package com.sep.proxy

import android.app.*
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import hev.htproxy.TProxyService
import java.io.File

class ProxyService : VpnService() {
    private var tun: ParcelFileDescriptor? = null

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
                .addDnsServer(dns.ifEmpty { "198.18.0.2" })
                .addDisallowedApplication(packageName)
            tun = b.establish() ?: error("Izin VPN ditolak")
            var y = "tunnel:\n  mtu: 8500\nsocks5:\n  address: ${q("host")}\n" +
                "  port: ${p.getString("port", "824")!!.toInt()}\n  udp: 'udp'\n" +
                "  username: ${q("user")}\n  password: ${q("pass")}\n"
            if (dns.isEmpty()) y += "mapdns:\n  address: 198.18.0.2\n  port: 53\n" +
                "  network: 100.64.0.0\n  netmask: 255.192.0.0\n  cache-size: 10000\n"
            val f = File(filesDir, "c.yml").apply { writeText(y) }
            check(TProxyService.TProxyStartService(f.path, tun!!.fd)) { "Tunnel gagal start" }
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "Error: ${e.message}", 1).show()
            stopTunnel(); stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun stopTunnel() {
        if (tun != null) { TProxyService.TProxyStopService(); tun?.close(); tun = null }
    }
    override fun onDestroy() { stopTunnel() }
}
