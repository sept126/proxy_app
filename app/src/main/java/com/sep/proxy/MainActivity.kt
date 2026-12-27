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
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val dns = listOf("Lewat Proxy" to "", "Google" to "8.8.8.8", "Cloudflare" to "1.1.1.1",
        "Quad9" to "9.9.9.9", "OpenDNS" to "208.67.222.222", "AdGuard" to "94.140.14.14",
        "CleanBrowsing" to "185.228.168.9", "Control D" to "76.76.2.0", "Comodo" to "8.26.56.26",
        "DNS.SB" to "185.222.222.222", "Level3" to "4.2.2.1")

    private val proxyTypes = listOf("SOCKS5" to "socks5", "HTTP" to "http", "HTTPS" to "https", "SOCKS4" to "socks4")

    private var onVpnOk: () -> Unit = {}

    private fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun roundBg(colorHex: String, radiusDp: Int, strokeHex: String? = null) = GradientDrawable().apply {
        setColor(Color.parseColor(colorHex))
        cornerRadius = dp(radiusDp).toFloat()
        if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
    }

    // Wrapper Spinner supaya tanda panah ▾ selalu terlihat jelas
    private fun wrapSpinner(spin: Spinner): FrameLayout {
        val wrap = FrameLayout(this).apply {
            background = roundBg("#10161F", 10, "#3A475A")
        }
        spin.background = null
        spin.setPadding(dp(8), dp(2), dp(28), dp(2))
        wrap.addView(spin, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
        val arrow = TextView(this).apply {
            text = "▾"
            textSize = 18f
            setTextColor(Color.parseColor("#A7B4C6"))
            gravity = Gravity.CENTER
            setPadding(0, 0, dp(12), 0)
            isClickable = false
            isFocusable = false
        }
        wrap.addView(arrow, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.END or Gravity.CENTER_VERTICAL
        ))
        return wrap
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.statusBarColor = Color.parseColor("#10161F")
        window.navigationBarColor = Color.parseColor("#10161F")

        val p = getSharedPreferences("p", MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#10161F"))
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
            text = "SOCKS5 Tunnel • Multi-Proxy • Port Kelipatan 10"
            textSize = 12f
            setTextColor(Color.parseColor("#A7B4C6"))
            setPadding(0, dp(2), 0, dp(14))
        })

        // Helper load/save profiles
        fun loadProfiles(): MutableList<JSONObject> {
            val raw = p.getString("profiles", "[]") ?: "[]"
            val arr = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
            return MutableList(arr.length()) { arr.getJSONObject(it) }
        }
        fun saveProfiles(list: List<JSONObject>) {
            val arr = JSONArray()
            list.forEach { arr.put(it) }
            p.edit().putString("profiles", arr.toString()).apply()
        }

        val profiles = loadProfiles()

        // Profile selector card
        val profCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg("#1B2430", 16, "#3A475A")
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        profCard.addView(TextView(this).apply {
            text = "Profil Tersimpan"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A7B4C6"))
            setPadding(dp(2), 0, 0, dp(6))
        })
        val profSpin = Spinner(this)
        profCard.addView(wrapSpinner(profSpin), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(42)
        ))

        val profRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val profName = EditText(this).apply {
            hint = "Nama profil baru"
            setHintTextColor(Color.parseColor("#555D6E"))
            setTextColor(Color.WHITE)
            textSize = 13f
            setSingleLine()
            background = roundBg("#10161F", 10, "#3A475A")
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        fun miniBtn(t: String, bgHex: String, f: () -> Unit) = Button(this).apply {
            text = t
            isAllCaps = false
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (bgHex == "#FFB347") "#1A1206" else "#FFFFFF"))
            background = roundBg(bgHex, 10)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setOnClickListener { f() }
        }
        profRow.addView(profName, LinearLayout.LayoutParams(0, dp(40), 1f).apply { rightMargin = dp(6) })
        val btnSaveProf = miniBtn("+ Simpan", "#FFB347") {}
        val btnDelProf = miniBtn("Hapus", "#6E2329") {}
        profRow.addView(btnSaveProf, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)).apply { rightMargin = dp(6) })
        profRow.addView(btnDelProf, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)))
        profCard.addView(profRow)
        root.addView(profCard)

        root.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(12)) })

        // Card container for inputs
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg("#1B2430", 16, "#3A475A")
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }

        // Tipe Proxy dropdown
        card.addView(TextView(this).apply {
            text = "Tipe Proxy"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A7B4C6"))
            setPadding(dp(2), dp(2), 0, dp(4))
        })
        val typeSpin = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, proxyTypes.map { it.first })
            setSelection(proxyTypes.indexOfFirst { it.second == p.getString("type", "socks5") }.coerceAtLeast(0))
        }
        card.addView(wrapSpinner(typeSpin), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(44)
        ))

        fun field(k: String, label: String, hint: String, def: String = "", isPass: Boolean = false): EditText {
            card.addView(TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#A7B4C6"))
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
                it.background = roundBg("#10161F", 10, "#3A475A")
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

        val lihat = CheckBox(this).apply {
            text = "Tampilkan password"
            textSize = 12f
            setTextColor(Color.parseColor("#A7B4C6"))
            setOnCheckedChangeListener { _, on ->
                pass.inputType = if (on) 145 else 129
                pass.setSelection(pass.text.length)
            }
        }
        card.addView(lihat)

        card.addView(TextView(this).apply {
            text = "DNS Server"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#A7B4C6"))
            setPadding(dp(2), dp(10), 0, dp(4))
        })
        val spin = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, dns.map { it.first })
            setSelection(dns.indexOfFirst { it.second == p.getString("dns", "") }.coerceAtLeast(0))
        }
        card.addView(wrapSpinner(spin), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(44)
        ))
        fun sakelar(t: String, k: String, def: Boolean) = Switch(this).apply {
            text = t
            textSize = 13f
            setTextColor(Color.parseColor("#EEF2F7"))
            isChecked = p.getBoolean(k, def)
            setPadding(0, dp(10), 0, 0)
            card.addView(this)
        }
        val tlsSw = sakelar("TLS (server harus mendukung)", "tls", false)
        val udpSw = sakelar("UDP (tidak bisa bersama TLS)", "udp", true)
        udpSw.isEnabled = !tlsSw.isChecked
        tlsSw.setOnCheckedChangeListener { _, on -> udpSw.isEnabled = !on }
        root.addView(card)

        // Spacer
        root.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(14)) })

        val status = TextView(this).apply {
            text = "● Siap terhubung"
            textSize = 13f
            setTextColor(Color.parseColor("#C9D1D9"))
            background = roundBg("#1B2430", 12, "#3A475A")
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
                    status.background = roundBg("#1B2430", 12, "#3A475A")
                }
            }
        }

        fun refreshSpinner(selectIdx: Int = 0) {
            val names = if (profiles.isEmpty()) listOf("(Belum ada profil tersimpan)")
                        else profiles.map {
                            val t = it.optString("type", "socks5").uppercase()
                            "${it.optString("name", "Proxy")} [$t]"
                        }
            profSpin.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
            if (profiles.isNotEmpty()) profSpin.setSelection(selectIdx.coerceIn(0, profiles.lastIndex))
        }
        refreshSpinner()

        profSpin.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            var firstLoad = true
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                if (firstLoad) { firstLoad = false; return }
                if (profiles.isNotEmpty() && pos in profiles.indices) {
                    val obj = profiles[pos]
                    val t = obj.optString("type", "socks5")
                    typeSpin.setSelection(proxyTypes.indexOfFirst { it.second == t }.coerceAtLeast(0))
                    host.setText(obj.optString("host"))
                    port.setText(obj.optString("port"))
                    user.setText(obj.optString("user"))
                    pass.setText(obj.optString("pass"))
                    val d = obj.optString("dns", "")
                    spin.setSelection(dns.indexOfFirst { it.second == d }.coerceAtLeast(0))
                    profName.setText(obj.optString("name"))
                    tlsSw.isChecked = obj.optBoolean("tls", false)
                    udpSw.isChecked = obj.optBoolean("udp", true)
                    setStatus("● Profil '${obj.optString("name")}' [${t.uppercase()}] dimuat", "idle")
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnSaveProf.setOnClickListener {
            val n = profName.text.toString().trim().ifEmpty { "${host.text}:${port.text}" }
            val t = proxyTypes[typeSpin.selectedItemPosition].second
            val obj = JSONObject().apply {
                put("name", n)
                put("type", t)
                put("host", host.text.toString().trim())
                put("port", port.text.toString().trim().ifEmpty { "824" })
                put("user", user.text.toString().trim())
                put("pass", pass.text.toString())
                put("dns", dns[spin.selectedItemPosition].second)
                put("tls", tlsSw.isChecked)
                put("udp", udpSw.isChecked)
            }
            val existingIdx = profiles.indexOfFirst { it.optString("name").equals(n, true) }
            val targetIdx = if (existingIdx >= 0) {
                profiles[existingIdx] = obj; existingIdx
            } else {
                profiles.add(obj); profiles.lastIndex
            }
            saveProfiles(profiles)
            refreshSpinner(targetIdx)
            setStatus("● Profil '$n' [${t.uppercase()}] disimpan", "on")
        }

        btnDelProf.setOnClickListener {
            if (profiles.isEmpty()) return@setOnClickListener
            val idx = profSpin.selectedItemPosition
            if (idx in profiles.indices) {
                val removed = profiles.removeAt(idx).optString("name")
                saveProfiles(profiles)
                refreshSpinner(0)
                setStatus("● Profil '$removed' dihapus", "idle")
            }
        }

        fun makeBtn(t: String, bgHex: String, f: () -> Unit) = Button(this).apply {
            text = t
            isAllCaps = false
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (bgHex == "#FFB347") "#1A1206" else "#FFFFFF"))
            background = roundBg(bgHex, 12)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { f() }
        }

        fun save() = p.edit()
            .putString("type", proxyTypes[typeSpin.selectedItemPosition].second)
            .putString("host", host.text.toString().trim())
            .putString("port", port.text.toString().trim().ifEmpty { "824" })
            .putString("user", user.text.toString().trim()).putString("pass", pass.text.toString())
            .putString("dns", dns[spin.selectedItemPosition].second)
            .putBoolean("tls", tlsSw.isChecked).putBoolean("udp", udpSw.isChecked).apply()

        val btnToggle = ConnectButton(this)
        var sesi = 0

        fun cekIpOtomatis() {
            val h = p.getString("host", "")!!
            val pt = p.getString("port", "")!!.toIntOrNull() ?: 824
            val u = p.getString("user", "")!!
            val pw = p.getString("pass", "")!!
            val ini = ++sesi
            thread {
                val r = socksTest(h, pt, u, pw, p.getBoolean("tls", false))
                runOnUiThread {
                    if (ini != sesi) return@runOnUiThread
                    val isErr = r.contains("gagal", true) || r.contains("error", true) ||
                        r.contains("null", true) || r.contains("ditolak", true) || r.contains("kode SOCKS5", true)
                    btnToggle.state = if (isErr) 3 else 2
                    setStatus(if (isErr) "● Gagal ($pt)\n$r" else "● Terhubung ($pt)\n$r", if (isErr) "err" else "on")
                }
            }
        }

        fun connect() {
            try {
                save()
                val ask = VpnService.prepare(this)
                if (ask != null) {
                    startActivityForResult(ask, 1)
                } else {
                    startForegroundService(Intent(this, ProxyService::class.java))
                    btnToggle.state = 1
                    setStatus("● Menghubungkan ke ${host.text}:${port.text}\nMengecek IP aktif...", "on")
                    cekIpOtomatis()
                }
            } catch (e: Exception) {
                btnToggle.state = 0
                setStatus("● Gagal saat CONNECT: ${e.javaClass.simpleName}: ${e.message}", "err")
            }
        }

        btnToggle.setOnClickListener {
            if (btnToggle.state != 0) {
                sesi++
                startService(Intent(this, ProxyService::class.java).setAction("stop"))
                btnToggle.state = 0
                setStatus("● Tunnel dihentikan", "idle")
            } else {
                connect()
            }
        }

        onVpnOk = { connect() }
        if (ProxyService.running) btnToggle.state = 2
        root.addView(btnToggle, 2, LinearLayout.LayoutParams(dp(184), dp(184)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14)
        })

        // Row 2: IP BARU (kelipatan 10)
        root.addView(makeBtn("IP BARU (Acak Port 10000–19990)", "#FFB347") {
            val cleanUser = user.text.toString().trim().replace(Regex(";sessid\\.[^;]*"), "")
            user.setText(cleanUser)
            val newPort = (1000..1999).random() * 10
            port.setText(newPort.toString())
            connect()
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { topMargin = dp(10) })

        // Row 3: TES PROXY
        root.addView(makeBtn("TES PROXY", "#30363D") {
            save(); setStatus("● Mengetes koneksi...", "idle")
            val h = p.getString("host", "")!!; val pt = p.getString("port", "")!!.toIntOrNull() ?: 824
            val u = p.getString("user", "")!!; val pw = p.getString("pass", "")!!
            thread {
                val r = socksTest(h, pt, u, pw, p.getBoolean("tls", false))
                runOnUiThread {
                    val isErr = r.contains("gagal", true) || r.contains("error", true) ||
                        r.contains("null", true) || r.contains("ditolak", true) || r.contains("kode SOCKS5", true)
                    setStatus("● $r", if (isErr) "err" else "on")
                }
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(46)
        ).apply { topMargin = dp(10); bottomMargin = dp(14) })

        // Status Box
        root.addView(status, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#10161F"))
            addView(root)
        })
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 1 && res == RESULT_OK) onVpnOk()
    }
}
