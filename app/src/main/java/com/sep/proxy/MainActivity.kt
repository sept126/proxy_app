package com.sep.proxy

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val dns = listOf("Lewat Proxy" to "", "Google" to "8.8.8.8", "Cloudflare" to "1.1.1.1",
        "Quad9" to "9.9.9.9", "OpenDNS" to "208.67.222.222", "AdGuard" to "94.140.14.14",
        "CleanBrowsing" to "185.228.168.9", "Control D" to "76.76.2.0", "Comodo" to "8.26.56.26",
        "DNS.SB" to "185.222.222.222", "Level3" to "4.2.2.1")

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val p = getSharedPreferences("p", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 80, 40, 40) }
        fun field(k: String, hint: String, def: String = "") = EditText(this).also {
            it.hint = hint; it.setSingleLine(); it.setText(p.getString(k, def)); box.addView(it)
        }
        val host = field("host", "Server", "gw.dataimpulse.com")
        val port = field("port", "Port", "824")
        val user = field("user", "Username (login__cr.cf)")
        val pass = field("pass", "Password").apply { inputType = 129 }
        val spin = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, dns.map { it.first })
            setSelection(dns.indexOfFirst { it.second == p.getString("dns", "") }.coerceAtLeast(0))
        }
        box.addView(spin)
        fun button(t: String, f: () -> Unit) = box.addView(Button(this).apply { text = t; setOnClickListener { f() } })
        val status = TextView(this)
        fun save() = p.edit().putString("host", host.text.toString().trim())
            .putString("port", port.text.toString().trim().ifEmpty { "824" })
            .putString("user", user.text.toString().trim()).putString("pass", pass.text.toString())
            .putString("dns", dns[spin.selectedItemPosition].second).apply()
        fun connect() {
            try {
                save()
                val ask = VpnService.prepare(this)
                if (ask != null) startActivityForResult(ask, 1)
                else startForegroundService(Intent(this, ProxyService::class.java))
            } catch (e: Exception) {
                status.text = "Gagal saat CONNECT: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
        button("CONNECT") { connect() }
        button("DISCONNECT") { startService(Intent(this, ProxyService::class.java).setAction("stop")) }
        button("IP BARU") {
            val cleanUser = user.text.toString().trim().replace(Regex(";sessid\\.[^;]*"), "")
            user.setText(cleanUser)
            val newPort = (10000..19999).random()
            port.setText(newPort.toString())
            status.text = "Port diganti ke $newPort"
            connect()
        }
        button("TES PROXY") {
            save(); status.text = "Mengetes..."
            val h = p.getString("host", "")!!; val pt = p.getString("port", "")!!.toIntOrNull() ?: 824
            val u = p.getString("user", "")!!; val pw = p.getString("pass", "")!!
            thread { val r = socksTest(h, pt, u, pw); runOnUiThread { status.text = r } }
        }
        box.addView(status)
        setContentView(ScrollView(this).apply { addView(box) })
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 1 && res == RESULT_OK) startForegroundService(Intent(this, ProxyService::class.java))
    }
}
