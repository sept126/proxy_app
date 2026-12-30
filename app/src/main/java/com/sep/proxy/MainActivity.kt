package com.sep.proxy

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import hev.htproxy.TProxyService
import org.json.JSONArray
import org.json.JSONObject
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private val dns = listOf("Lewat Proxy" to "", "Cloudflare" to "1.1.1.1", "Google" to "8.8.8.8",
        "Quad9" to "9.9.9.9", "OpenDNS" to "208.67.222.222", "AdGuard" to "94.140.14.14",
        "CleanBrowsing" to "185.228.168.9", "Control D" to "76.76.2.0", "Comodo" to "8.26.56.26",
        "DNS.SB" to "185.222.222.222", "Level3" to "4.2.2.1")
    private val p by lazy { getSharedPreferences("p", MODE_PRIVATE) }
    private var sesi = 0
    private var state = 0
    private var pesan = "Terputus"
    private var editing = false
    private var btn: ConnectButton? = null
    private var status: TextView? = null
    private var unduh: TextView? = null
    private var unggah: TextView? = null
    private var rx = 0L
    private var tx = 0L
    private val jam = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            val s = if (ProxyService.running) TProxyService.TProxyGetStats() else null
            val t = s?.get(1) ?: 0L
            val r = s?.get(3) ?: 0L
            unduh?.text = "Unduh\n${maxOf(0L, r - rx) / 1024} KB/s"
            unggah?.text = "Unggah\n${maxOf(0L, t - tx) / 1024} KB/s"
            rx = r
            tx = t
            jam.postDelayed(this, 1000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun warna(c: String) = Color.parseColor(c)
    private fun bg(c: String) = GradientDrawable().apply { setColor(warna(c)); cornerRadius = dp(14).toFloat() }
    private fun lp(w: Int = -1, h: Int = -2, top: Int = 12, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top) }
    private fun baris() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    private fun label(t: String, size: Float = 14f, c: String = "#EEF2F7") = TextView(this).apply {
        text = t; textSize = size; setTextColor(warna(c))
    }
    private fun judul(t: String) = label(t, 22f).apply { setTypeface(null, Typeface.BOLD) }
    private fun tombol(t: String, utama: Boolean, f: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; setTypeface(null, Typeface.BOLD)
        setTextColor(warna(if (utama) "#1A1206" else "#EEF2F7"))
        background = bg(if (utama) "#FFB347" else "#1B2430")
        setOnClickListener { f() }
    }
    private fun halaman() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(24), dp(20), dp(24))
    }
    private fun tampil(v: View) = setContentView(ScrollView(this).apply {
        isFillViewport = true
        setBackgroundColor(warna("#10161F"))
        addView(v)
    })

    private fun daftar(): MutableList<JSONObject> {
        val a = JSONArray(p.getString("profiles", "[]"))
        return MutableList(a.length()) { a.getJSONObject(it) }
    }
    private fun simpan(l: List<JSONObject>) = p.edit().putString("profiles", JSONArray(l).toString()).apply()
    private fun pakai(o: JSONObject, i: Int) {
        val e = p.edit().putInt("sel", i)
        listOf("type", "host", "port", "user", "pass", "dns", "dns_cc").forEach { e.putString(it, o.optString(it)) }
        e.putBoolean("dns_auto", o.optBoolean("dns_auto", true))
        e.putBoolean("tls", o.optBoolean("tls", false)).putBoolean("udp", o.optBoolean("udp", true)).apply()
    }

    private fun atur(s: Int, m: String) {
        state = s; pesan = m
        btn?.state = s
        status?.text = m
    }

    private fun tes(menyambung: Boolean) {
        val ini = ++sesi
        val h = p.getString("host", "")!!
        val pt = p.getString("port", "")!!.toIntOrNull() ?: 824
        val u = p.getString("user", "")!!
        val pw = p.getString("pass", "")!!
        val tls = p.getBoolean("tls", false)
        thread {
            val r = socksTest(h, pt, u, pw, tls)
            if (menyambung) Thread.sleep(1200)
            runOnUiThread {
                if (ini != sesi) return@runOnUiThread
                if (menyambung) atur(if (r.startsWith("IP Aktif")) 2 else 3, r) else status?.text = r
            }
        }
    }


    private fun cekDnsAktif(ip: String, timeoutMs: Int = 1500): Boolean = runCatching {
        java.net.DatagramSocket().use { sock ->
            sock.soTimeout = timeoutMs
            val addr = java.net.InetAddress.getByName(ip)
            val txid = byteArrayOf(0x12, 0x34)
            val out = java.io.ByteArrayOutputStream()
            out.write(txid)
            out.write(byteArrayOf(0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
            out.write(7)
            out.write("example".toByteArray(Charsets.US_ASCII))
            out.write(3)
            out.write("com".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x00, 0x00, 0x01, 0x00, 0x01))
            val pkt = out.toByteArray()
            sock.send(java.net.DatagramPacket(pkt, pkt.size, addr, 53))
            val buf = ByteArray(512)
            val resp = java.net.DatagramPacket(buf, buf.size)
            sock.receive(resp)
            resp.length >= 12 && buf[0] == txid[0] && buf[1] == txid[1] && (buf[3].toInt() and 0x0F) == 0
        }
    }.getOrDefault(false)

    private fun ambilDnsAktifTeratas(cc: String): Pair<String, Boolean>? {
        val k = java.net.URL("https://public-dns.info/nameserver/$cc.json").openConnection() as java.net.HttpURLConnection
        k.connectTimeout = 8000
        k.readTimeout = 8000
        val a = JSONArray(k.inputStream.bufferedReader().use { it.readText() })
        val kandidat = (0 until a.length()).map { a.getJSONObject(it) }
            .filter { !it.optString("ip").contains(':') }
            .sortedByDescending { it.optDouble("reliability") }
            .take(12)
            .map { it.getString("ip") }
        for (ip in kandidat) {
            if (cekDnsAktif(ip)) return ip to true
        }
        return kandidat.firstOrNull()?.let { it to false }
    }

    private fun sinkronDnsAutoSebelumSambung(onDone: (String) -> Unit) {
        thread {
            val autoAktif = p.getBoolean("dns_auto", false)
            val cc = p.getString("dns_cc", "").orEmpty().trim()
            val currentDns = p.getString("dns", "").orEmpty().trim()
            val info = if (!autoAktif || cc.isEmpty()) {
                currentDns.ifEmpty { "default" }
            } else {
                val aktif = currentDns.isNotEmpty() && cekDnsAktif(currentDns)
                if (aktif) {
                    "$currentDns · aktif"
                } else {
                    val res = ambilDnsAktifTeratas(cc)
                    val top = res?.first.orEmpty()
                    if (top.isNotEmpty()) {
                        p.edit().putString("dns", top).apply()
                        val l = daftar()
                        val idx = p.getInt("aktif_idx", -1)
                        if (idx in l.indices) {
                            l[idx].put("dns", top).put("dns_auto", true)
                            simpan(l)
                        }
                        "$top · auto"
                    } else {
                        currentDns.ifEmpty { "default" }
                    }
                }
            }
            runOnUiThread {
                if (!isFinishing) onDone(info)
            }
        }
    }

    private fun sambung() {
        if (p.getString("host", "").isNullOrBlank()) { atur(0, "Tambah profil dulu"); return }
        try {
            val izin = VpnService.prepare(this)
            if (izin != null) { startActivityForResult(izin, 1); return }
            atur(1, "Sinkron & cek DNS…")
            sinkronDnsAutoSebelumSambung { infoDns ->
                startForegroundService(Intent(this, ProxyService::class.java))
                atur(1, "Menghubungkan… · $infoDns")
                tes(true)
            }
        } catch (e: Exception) { atur(0, "Gagal: ${e.message}") }
    }

    private fun putus() {
        sesi++
        startService(Intent(this, ProxyService::class.java).setAction("stop"))
        atur(4, "Memutuskan…")
        val ini = sesi
        jam.postDelayed({ if (ini == sesi && state == 4) atur(0, "Terputus") }, 900)
    }

    private fun beranda() {
        editing = false
        val v = halaman()
        v.addView(judul("Dying Proxy"))
        val b = ConnectButton(this)
        b.state = state
        b.setOnClickListener { if (state == 0) sambung() else if (state != 4) putus() }
        btn = b
        v.addView(b, lp(dp(184), dp(184), 24).apply { gravity = Gravity.CENTER_HORIZONTAL })
        val st = label(pesan, 12f, "#A7B4C6").apply { gravity = Gravity.CENTER }
        status = st
        v.addView(st, lp())

        val stat = baris()
        fun kartu() = label("", 14f).apply { background = bg("#1B2430"); setPadding(dp(16), dp(12), dp(16), dp(12)) }
        val d = kartu()
        val n = kartu()
        unduh = d; unggah = n
        d.text = "Unduh\n0 KB/s"; n.text = "Unggah\n0 KB/s"
        stat.addView(d, lp(0, -2, 0, 1f).apply { rightMargin = dp(12) })
        stat.addView(n, lp(0, -2, 0, 1f))
        v.addView(stat, lp(top = 20))

        val aksi = baris()
        aksi.addView(tombol("IP baru", false) {
            val user = p.getString("user", "")!!.replace(Regex(";sessid\\.[^;]*"), "")
            p.edit().putString("user", user).putString("port", ((1000..1999).random() * 10).toString()).apply()
            sambung()
        }, lp(0, dp(46), 0, 1f).apply { rightMargin = dp(12) })
        aksi.addView(tombol("Tes proxy", false) { status?.text = "Mengetes…"; tes(false) }, lp(0, dp(46), 0, 1f))
        v.addView(aksi, lp())

        v.addView(label("Profil proxy", 15f).apply { setTypeface(null, Typeface.BOLD) }, lp(top = 20))
        val sel = p.getInt("sel", 0)
        daftar().forEachIndexed { i, o ->
            val r = baris().apply {
                background = bg("#1B2430"); gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(8), dp(10))
                setOnClickListener {
                    pakai(o, i)
                    if (state != 0) sambung()
                    beranda()
                }
            }
            val info = o.optString("type").uppercase() + (if (o.optBoolean("tls")) " · TLS" else "") +
                (if (i == sel) " · Dipilih" else "")
            r.addView(label(o.optString("name") + "\n" + info, 14f, if (i == sel) "#FFB347" else "#EEF2F7"), lp(0, -2, 0, 1f))
            r.addView(tombol("Ubah", false) { ubah(i) }, lp(-2, -2, 0))
            v.addView(r, lp(top = 8))
        }
        v.addView(tombol("Tambah profil", true) { ubah(-1) }, lp(h = dp(52), top = 16))
        tampil(v)
    }

    private fun ubah(idx: Int) {
        editing = true
        btn = null; status = null; unduh = null; unggah = null
        val o = daftar().getOrNull(idx) ?: JSONObject()
        val v = halaman()
        v.addView(judul(if (idx < 0) "Profil baru" else "Ubah profil"))

        fun isian(t: String, isi: String): EditText {
            v.addView(label(t, 12f, "#A7B4C6"), lp())
            val e = EditText(this).apply {
                setText(isi); textSize = 14f; setSingleLine(); setTextColor(warna("#EEF2F7"))
                background = bg("#1B2430"); setPadding(dp(12), dp(12), dp(12), dp(12))
            }
            v.addView(e, lp(top = 4))
            return e
        }
        val nama = isian("Nama profil", o.optString("name"))
        val tipe = baris()
        listOf("SOCKS5", "HTTP", "HTTPS", "SOCKS4").forEach {
            val t = tombol(it, it == "SOCKS5") {}
            t.textSize = 11f
            t.isEnabled = it == "SOCKS5"
            t.alpha = if (t.isEnabled) 1f else 0.4f
            tipe.addView(t, lp(0, dp(44), 0, 1f).apply { rightMargin = dp(6) })
        }
        v.addView(tipe, lp())
        val host = isian("Server", o.optString("host"))
        val port = isian("Port", o.optString("port", "824"))
        port.inputType = 2
        val user = isian("Nama pengguna", o.optString("user"))
        val pass = isian("Kata sandi", o.optString("pass"))
        pass.inputType = 129
        v.addView(CheckBox(this).apply {
            text = "Tampilkan password"
            setOnCheckedChangeListener { _, on ->
                pass.inputType = if (on) 145 else 129
                pass.setSelection(pass.text.length)
            }
        }, lp(top = 4))

        fun sakelar(t: String, on: Boolean) = Switch(this).apply {
            text = t; isChecked = on; setTextColor(warna("#EEF2F7"))
            background = bg("#1B2430"); setPadding(dp(16), dp(14), dp(16), dp(14))
            v.addView(this, lp())
        }
        val tls = sakelar("TLS", o.optBoolean("tls", false))
        val udp = sakelar("UDP (mati jika TLS aktif)", o.optBoolean("udp", true))
        udp.isEnabled = !tls.isChecked
        tls.setOnCheckedChangeListener { _, on -> udp.isEnabled = !on }

        v.addView(label("DNS", 12f, "#A7B4C6"), lp())
        val spin = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, dns.map { it.first })
            setSelection(dns.indexOfFirst { it.second == o.optString("dns") }.coerceAtLeast(0))
            background.setTint(warna("#A7B4C6"))
        }
        v.addView(spin, lp(h = dp(48), top = 4))
        val lama = o.optString("dns")
        val custom = isian("DNS custom", if (dns.any { it.second == lama }) "" else lama)

        v.addView(tombol("Cari DNS per negara", false) {
            val id = java.util.Locale("id")
            val negara = java.util.Locale.getISOCountries()
                .map { java.util.Locale("", it).getDisplayCountry(id) to it.lowercase() }
                .sortedBy { it.first }
            android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("Pilih negara")
                .setItems(negara.map { it.first }.toTypedArray()) { _, i ->
                    val ccDipilih = negara[i].second
                    p.edit().putString("dns_cc", ccDipilih).putBoolean("dns_auto", true).apply()
                    ambilDns(ccDipilih, custom)
                }
                .show()
        }.apply { (background as GradientDrawable).setStroke(dp(2), warna("#FFB347")) }, lp(h = dp(48)))

        v.addView(tombol("Simpan profil", true) {
            val h = host.text.toString().trim()
            if (h.isEmpty()) { host.error = "Isi server"; return@tombol }
            val ip = custom.text.toString().trim()
            if (ip.isNotEmpty() && !ip.matches(Regex("""[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+"""))) {
                custom.error = "Isi alamat IPv4"; return@tombol
            }
            val dnsDipakai = ip.ifEmpty { dns[spin.selectedItemPosition].second }
            val ccAktif = if (ip.isEmpty() && spin.selectedItemPosition == 0) "" else p.getString("dns_cc", "").orEmpty()
            val autoAktif = ip.isEmpty() && spin.selectedItemPosition != 0 && ccAktif.isNotBlank()
            val baru = JSONObject()
                .put("name", nama.text.toString().trim().ifEmpty { h })
                .put("type", "socks5").put("host", h)
                .put("port", port.text.toString().trim().ifEmpty { "824" })
                .put("user", user.text.toString().trim()).put("pass", pass.text.toString())
                .put("dns", dnsDipakai)
                .put("dns_cc", ccAktif)
                .put("dns_auto", autoAktif)
                .put("tls", tls.isChecked).put("udp", udp.isChecked)
            val l = daftar()
            val i = if (idx in l.indices) { l[idx] = baru; idx } else { l.add(baru); l.lastIndex }
            simpan(l)
            pakai(baru, i)
            if (baru.optString("dns").isBlank()) {
                p.edit().remove("dns").remove("dns_cc").putBoolean("dns_auto", false).apply()
            }
            if (state != 0) sambung()
            beranda()
        }, lp(h = dp(52), top = 20))

        if (idx >= 0) v.addView(tombol("Hapus profil", false) {
            val l = daftar()
            l.removeAt(idx)
            simpan(l)
            if (state != 0) putus()
            if (l.isEmpty()) p.edit().remove("host").remove("dns").remove("dns_cc").remove("dns_auto").apply() else pakai(l[0], 0)
            beranda()
        }, lp(h = dp(48)))
        tampil(v)
    }

    private fun ambilDns(cc: String, isi: EditText) {
        Toast.makeText(this, "Mengambil daftar DNS…", Toast.LENGTH_SHORT).show()
        thread {
            data class DnsItem(val ip: String, val org: String, val rel: Int)
            val hasil = runCatching {
                val k = java.net.URL("https://public-dns.info/nameserver/$cc.json").openConnection() as java.net.HttpURLConnection
                k.connectTimeout = 15000
                k.readTimeout = 15000
                val a = JSONArray(k.getInputStream().bufferedReader().use { it.readText() })
                (0 until a.length()).map { a.getJSONObject(it) }
                    .filter { !it.optString("ip").contains(':') }
                    .sortedByDescending { it.optDouble("reliability") }
                    .take(30)
                    .map {
                        DnsItem(
                            ip = it.getString("ip"),
                            org = it.optString("as_org").ifBlank { "Resolver" },
                            rel = (it.optDouble("reliability") * 100).toInt()
                        )
                    }
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val semua = hasil.getOrNull()
                if (semua.isNullOrEmpty()) {
                    Toast.makeText(this, "DNS tidak didapat: ${hasil.exceptionOrNull()?.message ?: "daftar kosong"}", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }

                val dlg = android.app.Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
                val root = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = GradientDrawable().apply {
                        setColor(warna("#10161F"))
                        cornerRadius = dp(20).toFloat()
                        setStroke(dp(1), warna("#273549"))
                    }
                    setPadding(dp(16), dp(16), dp(16), dp(16))
                }

                val hdr = baris().apply { gravity = Gravity.CENTER_VERTICAL }
                val judulBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                judulBox.addView(label("Pilih DNS", 18f, "#EEF2F7").apply { setTypeface(null, Typeface.BOLD) })
                judulBox.addView(label("${cc.uppercase()} · ${semua.size} server tersedia", 12f, "#A7B4C6"))
                hdr.addView(judulBox, lp(0, -2, 0, 1f))
                val closeBtn = TextView(this).apply {
                    text = "✕"; textSize = 18f; setTextColor(warna("#A7B4C6"))
                    setPadding(dp(10), dp(4), dp(4), dp(4))
                    setOnClickListener { dlg.dismiss() }
                }
                hdr.addView(closeBtn)
                root.addView(hdr)

                val cari = EditText(this).apply {
                    hint = "Cari IP atau nama ISP..."
                    setHintTextColor(warna("#7E8DA3"))
                    setTextColor(warna("#EEF2F7"))
                    textSize = 13f
                    setSingleLine()
                    background = bg("#1B2430")
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                }
                root.addView(cari, lp(top = 12))

                val listView = ListView(this).apply {
                    divider = null
                    dividerHeight = dp(8)
                    isVerticalScrollBarEnabled = true
                }
                val maxListHeight = (resources.displayMetrics.heightPixels * 0.52).toInt()
                root.addView(listView, LinearLayout.LayoutParams(-1, maxListHeight).apply { topMargin = dp(12) })

                var tampilList = semua.toMutableList()
                val statusProbe = mutableMapOf<String, String>()
                var currentIp = isi.text.toString().trim()

                val adapter = object : BaseAdapter() {
                    override fun getCount() = tampilList.size
                    override fun getItem(pos: Int) = tampilList[pos]
                    override fun getItemId(pos: Int) = pos.toLong()
                    override fun getView(pos: Int, convertView: View?, parent: android.view.ViewGroup?): View {
                        val item = tampilList[pos]
                        val terpilih = item.ip == currentIp
                        val card = (convertView as? LinearLayout) ?: LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                        }
                        card.background = GradientDrawable().apply {
                            setColor(warna(if (terpilih) "#242C3A" else "#1B2430"))
                            cornerRadius = dp(12).toFloat()
                            if (terpilih) setStroke(dp(1), warna("#FFB347"))
                        }
                        card.removeAllViews()

                        val topRow = baris().apply { gravity = Gravity.CENTER_VERTICAL }
                        val dot = label(if (terpilih) "● " else "○ ", 13f, if (terpilih) "#FFB347" else "#7E8DA3")
                        val ipTxt = label(item.ip, 14f, "#EEF2F7").apply { setTypeface(null, Typeface.BOLD) }
                        val badge = TextView(this@MainActivity).apply {
                            text = "${item.rel}%"
                            textSize = 11f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor(warna(if (item.rel >= 95) "#1A1206" else "#EEF2F7"))
                            background = GradientDrawable().apply {
                                setColor(warna(if (item.rel >= 95) "#FFB347" else "#2B384B"))
                                cornerRadius = dp(99).toFloat()
                            }
                            setPadding(dp(8), dp(2), dp(8), dp(2))
                        }
                        topRow.addView(dot)
                        topRow.addView(ipTxt, lp(0, -2, 0, 1f))
                        topRow.addView(badge)
                        card.addView(topRow)

                        val probeInfo = statusProbe[item.ip]?.let { " · $it" } ?: ""
                        val sub = label("${item.org}$probeInfo", 11f, "#A7B4C6").apply {
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        }
                        card.addView(sub, lp(top = 3))
                        return card
                    }
                }
                listView.adapter = adapter

                cari.addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        val q = s?.toString()?.trim()?.lowercase().orEmpty()
                        tampilList = if (q.isEmpty()) semua.toMutableList()
                        else semua.filter { it.ip.lowercase().contains(q) || it.org.lowercase().contains(q) }.toMutableList()
                        adapter.notifyDataSetChanged()
                    }
                    override fun afterTextChanged(s: android.text.Editable?) {}
                })

                listView.setOnItemClickListener { _, _, pos, _ ->
                    isi.setText(tampilList[pos].ip)
                    dlg.dismiss()
                }

                val footer = baris().apply { layoutParams = lp(top = 12) }
                val autoBtn = tombol("Auto-Top DNS", true) {}
                autoBtn.setOnClickListener {
                    Toast.makeText(this, "Mengecek DNS aktif…", Toast.LENGTH_SHORT).show()
                    thread {
                        val terpilih = semua.firstOrNull { cand ->
                            val ok = cekDnsAktif(cand.ip)
                            statusProbe[cand.ip] = if (ok) "Aktif" else "Timeout"
                            ok
                        } ?: semua.first()
                        runOnUiThread {
                            if (isFinishing) return@runOnUiThread
                            isi.setText(terpilih.ip)
                            p.edit().putString("dns", terpilih.ip).putString("dns_cc", cc).putBoolean("dns_auto", true).apply()
                            currentIp = terpilih.ip
                            autoBtn.text = "Cek Ulang"
                            adapter.notifyDataSetChanged()
                        }
                    }
                }
                val tutupBtn = tombol("Tutup", false) { dlg.dismiss() }
                footer.addView(autoBtn, lp(0, dp(46), 0, 1f).apply { rightMargin = dp(8) })
                footer.addView(tutupBtn, lp(0, dp(46), 0, 1f))
                root.addView(footer)

                val wrap = FrameLayout(this).apply {
                    setBackgroundColor(Color.parseColor("#88000000"))
                    setPadding(dp(14), dp(24), dp(14), dp(24))
                    addView(root, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
                    setOnClickListener { dlg.dismiss() }
                }
                root.setOnClickListener {}
                dlg.setContentView(wrap)
                dlg.window?.setLayout(-1, -1)
                dlg.show()
            }
        }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        actionBar?.hide()
        window.statusBarColor = warna("#10161F")
        window.navigationBarColor = warna("#10161F")
        if (ProxyService.running) { state = 2; pesan = "Tersambung" }
        beranda()
    }

    override fun onResume() { super.onResume(); jam.post(ticker) }
    override fun onPause() { jam.removeCallbacks(ticker); super.onPause() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { if (editing) beranda() else super.onBackPressed() }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        if (req == 1 && res == RESULT_OK) sambung()
    }
}
