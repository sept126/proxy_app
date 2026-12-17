package com.sep.proxy

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val dns = listOf("Lewat Proxy" to "", "Google" to "8.8.8.8", "Cloudflare" to "1.1.1.1",
        "Quad9" to "9.9.9.9", "OpenDNS" to "208.67.222.222", "AdGuard" to "94.140.14.14",
        "CleanBrowsing" to "185.228.168.9", "Control D" to "76.76.2.0", "Comodo" to "8.26.56.26",
        "DNS.SB" to "185.222.222.222", "Level3" to "4.2.2.1")

    private fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun roundBg(colorHex: String, radiusDp: Int, strokeHex: String? = null) = GradientDrawable().apply {
        setColor(Color.parseColor(colorHex))
        cornerRadius = dp(radiusDp).toFloat()
        if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.statusBarColor = Color.parseColor("#0F1117")
        window.navigationBarColor = Color.parseColor("#0F1117")

        val p = getSharedPreferences("p", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F1117"))
            setPadding(dp(18), dp(28), dp(18), dp(24))
        }

        // Header
        root.addView(TextView(this).apply {
            text = "Dying Proxy"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "SOCKS5 Tunnel • Sticky Port 10000–19999"
            textSize = 12f
            setTextColor(Color.parseColor("#8B949E"))
            setPadding(0, dp(2), 0, dp(16))
        })

        // Card container for inputs
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg("#1A1D26", 16, "#2A2F3D")
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }

        fun field(k: String, label: String, hint: String, def: String = "", isPass: Boolean = false): EditText {
            card.addView(TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#9DA7B3"))
                setPadding(dp(2), dp(8), 0, dp(4))
            })
            return EditText(this).also {
                it.hint = hint
                it.setHintTextColor(Color.parseColor("#555D6E"))
                it.setTextColor(Color.WHITE)
                it.textSize = 14f
                it.setSingleLine()
                it.setText(p.getString(k, def))
                if (isPass) it.inputType = 129
                it.background = roundBg("#0F1117", 10, "#2E3444")
                it.setPadding(dp(12), dp(11), dp(12), dp(11))
                card.addView(it, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ))
            }
        }

        val host = field("host", "Server", "gw.dataimpulse.com", "gw.dataimpulse.com")
        val port = field("port", "Port", "824", "824")
        val user = field("user", "Username", "login__cr.ye")
        val pass = field("pass", "Password", "Password proxy", "", true)

        card.addView(TextView(this).apply {
            text = "DNS Server"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#9DA7B3"))
            setPadding(dp(2), dp(10), 0, dp(4))
        })
        val spin = Spinner(this).apply {
            background = roundBg("#0F1117", 10, "#2E3444")
            setPadding(dp(8), dp(4), dp(8), dp(4))
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, dns.map { it.first })
            setSelection(dns.indexOfFirst { it.second == p.getString("dns", "") }.coerceAtLeast(0))
        }
        card.addView(spin, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(44)
        ))
        root.addView(card)

        // Spacer
        root.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(16)) })

        val status = TextView(this).apply {
            text = "● Siap terhubung"
            textSize = 13f
            setTextColor(Color.parseColor("#C9D1D9"))
            background = roundBg("#1A1D26", 12, "#2A2F3D")
            setPadding(dp(14), dp(12), dp(14), dp(12))
            gravity = Gravity.START
        }

        fun setStatus(msg: String, state: String) {
            status.text = msg
            when (state) {
                "on" -> {
                    status.setTextColor(Color.parseColor("#3FB950"))
                    status.background = roundBg("#12261A", 12, "#2EA043")
                }
                "err" -> {
                    status.setTextColor(Color.parseColor("#F85149"))
                    status.background = roundBg("#2D1416", 12, "#CF222E")
                }
                else -> {
                    status.setTextColor(Color.parseColor("#C9D1D9"))
                    status.background = roundBg("#1A1D26", 12, "#2A2F3D")
                }
            }
        }

        fun makeBtn(t: String, bgHex: String, f: () -> Unit) = Button(this).apply {
            text = t
            isAllCaps = false
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundBg(bgHex, 12)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { f() }
        }

        fun save() = p.edit().putString("host", host.text.toString().trim())
            .putString("port", port.text.toString().trim().ifEmpty { "824" })
            .putString("user", user.text.toString().trim()).putString("pass", pass.text.toString())
            .putString("dns", dns[spin.selectedItemPosition].second).apply()

        fun cekIpOtomatis() {
            val h = p.getString("host", "")!!
            val pt = p.getString("port", "")!!.toIntOrNull() ?: 824
            val u = p.getString("user", "")!!
            val pw = p.getString("pass", "")!!
            thread {
                val r = socksTest(h, pt, u, pw)
                runOnUiThread {
                    val isErr = r.contains("gagal", true) || r.contains("error", true) || r.contains("null", true) || r.contains("ditolak", true) || r.contains("kode SOCKS5", true)
                    setStatus(if (isErr) "● Gagal ($pt)\n$r" else "● Terhubung ($pt)\n$r", if (isErr) "err" else "on")
                }
            }
        }

        var toggle: Button? = null
        fun tampil(on: Boolean) {
            toggle?.text = if (on) "DISCONNECT" else "CONNECT"
            toggle?.background = roundBg(if (on) "#CF222E" else "#1F883D", 12)
        }
        sync = { tampil(ProxyService.running) }

        fun connect() {
            try {
                save()
                val ask = VpnService.prepare(this)
                if (ask != null) {
                    startActivityForResult(ask, 1)
                } else {
                    startForegroundService(Intent(this, ProxyService::class.java))
                    setStatus("● Terhubung ke ${host.text}:${port.text}\nMengecek IP aktif...", "on")
                    cekIpOtomatis()
                    tampil(true)
                    status.postDelayed({ sync() }, 1500)
                }
            } catch (e: Exception) {
                setStatus("● Gagal saat CONNECT: ${e.javaClass.simpleName}: ${e.message}", "err")
            }
        }

        // Row 1: satu tombol CONNECT / DISCONNECT
        toggle = makeBtn("CONNECT", "#1F883D") {
            if (toggle?.text == "DISCONNECT") {
                startService(Intent(this, ProxyService::class.java).setAction("stop"))
                setStatus("● Tunnel dihentikan", "idle")
                tampil(false)
            } else connect()
        }
        root.addView(toggle, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)))
        sync()

        // Row 2: IP BARU
        root.addView(makeBtn("IP BARU (Acak Port 10000–19999)", "#1F6FEB") {
            val cleanUser = user.text.toString().trim().replace(Regex(";sessid\\.[^;]*"), "")
            user.setText(cleanUser)
            val newPort = (1000..1999).random() * 10
            port.setText(newPort.toString())
            spin.selectedItemPosition.let { cur -> if (cur > 0) spin.setSelection((1 until dns.size).filter { it != cur }.random()) }
            connect()
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { topMargin = dp(10) })

        // Row 3: TES PROXY
        root.addView(makeBtn("TES PROXY", "#30363D") {
            save(); setStatus("● Mengetes koneksi...", "idle")
            val h = p.getString("host", "")!!; val pt = p.getString("port", "")!!.toIntOrNull() ?: 824
            val u = p.getString("user", "")!!; val pw = p.getString("pass", "")!!
            thread { val r = socksTest(h, pt, u, pw); runOnUiThread { setStatus("● $r", "idle") } }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(46)
        ).apply { topMargin = dp(10); bottomMargin = dp(14) })

        // Status Box
        root.addView(status, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F1117"))
            addView(root)
        })
    }

    private var sync: () -> Unit = {}

    override fun onResume() { super.onResume(); sync() }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 1 && res == RESULT_OK) {
            startForegroundService(Intent(this, ProxyService::class.java))
            window.decorView.postDelayed({ sync() }, 1000)
        }
    }
}
