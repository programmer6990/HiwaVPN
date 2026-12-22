package com.hiwa.vpn

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import java.util.Locale
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.DownloadListener
import android.webkit.CookieManager
import android.app.DownloadManager
import android.os.Environment
import com.wireguard.android.backend.Backend
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    private lateinit var backend: Backend
    private lateinit var status: TextView
    private lateinit var connectButton: Button
    private lateinit var downloadStat: TextView
    private lateinit var uploadStat: TextView
    private lateinit var totalStat: TextView
    private var lastRx = 0L
    private var lastTx = 0L
    private val statsHandler = Handler(Looper.getMainLooper())
    private val statsTick = object : Runnable { override fun run() { updateTrafficStats(); statsHandler.postDelayed(this, 1000) } }
    private var config: Config? = null
    private var tunnelUp = false
    private var autoConnectAfterPermission = false
    @Volatile private var tunnelSessionId = 0
    private val prefs by lazy { getSharedPreferences("hiwa_vpn", MODE_PRIVATE) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val vpnRequestCode = 701
    private val importRequestCode = 702

    private val tunnel = object : Tunnel {
        override fun getName(): String = "HiwaVPN"
        override fun onStateChange(newState: Tunnel.State) {
            runOnUiThread {
                tunnelUp = newState == Tunnel.State.UP
                status.text = when (newState) {
                    Tunnel.State.UP -> "تونل WireGuard فعال است"
                    Tunnel.State.DOWN -> "قطع شده"
                    else -> "در حال اتصال..."
                }
                connectButton.text = if (tunnelUp) "قطع اتصال" else "اتصال"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        backend = GoBackend(this)
        restoreSavedConfig()
        render()
        statsHandler.post(statsTick)
        if (prefs.getBoolean("auto_connect", false) && config != null) {
            mainHandler.postDelayed({ if (!tunnelUp) requestVpnPermissionAndConnect() }, 450)
        }
    }

    private fun render() {
        val bg = Color.rgb(4, 12, 31)
        val panel = Color.rgb(15, 28, 57)
        val cyan = Color.rgb(0, 205, 225)
        val blue = Color.rgb(36, 137, 232)
        val purple = Color.rgb(112, 62, 230)
        fun rounded(color: Int, stroke: Int = Color.TRANSPARENT, radius: Float = 22f) =
            android.graphics.drawable.GradientDrawable().apply {
                setColor(color); cornerRadius = radius
                if (stroke != Color.TRANSPARENT) setStroke(2, stroke)
            }
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
            TextView(this).apply {
                text = value; textSize = size; setTextColor(color)
                gravity = Gravity.CENTER
                if (bold) typeface = Typeface.DEFAULT_BOLD
            }
        fun cardRow(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(14, 12, 14, 12)
            background = rounded(panel, Color.rgb(37, 66, 112), 20f)
        }

        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bg)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 14, 18, 18)
            setBackgroundColor(bg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(2, 8, 2, 18)
        }
        val menu = label("☰", 28f, Color.WHITE, true)
        header.addView(menu, LinearLayout.LayoutParams(48, 54))
        header.addView(ShieldLogoView(), LinearLayout.LayoutParams(54, 58))
        val nameCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val name = TextView(this).apply {
            text = "Hiwa VPN"; textSize = 25f; setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        val tagline = TextView(this).apply {
            text = "Fast  •  Free  •  Secure"; textSize = 12f
            setTextColor(Color.rgb(166, 188, 219))
        }
        nameCol.addView(name); nameCol.addView(tagline)
        header.addView(nameCol, LinearLayout.LayoutParams(0, -2, 1f))
        val lang = label("◎ فارسی⌄", 13f, Color.WHITE)
        lang.background = rounded(bg, Color.rgb(43, 67, 116), 16f)
        header.addView(lang, LinearLayout.LayoutParams(-2, 46))
        root.addView(header)

        val mapPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 16)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(4, 39, 79), Color.rgb(7, 22, 54), Color.rgb(10, 13, 40))
            ).apply { cornerRadius = 28f; setStroke(1, Color.rgb(20, 91, 157)) }
        }
        mapPanel.addView(WorldMapView(), LinearLayout.LayoutParams(-1, 112))
        connectButton = Button(this).apply {
            text = "⏻\nاتصال"
            isAllCaps = false
            textSize = 21f
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0, 181, 215), Color.rgb(58, 63, 197), Color.rgb(111, 48, 184))
            ).apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setStroke(5, Color.rgb(56, 180, 235)) }
            setOnClickListener { if (config == null && !tunnelUp) openFreeServerGenerator() else toggleTunnel() }
        }
        mapPanel.addView(connectButton, LinearLayout.LayoutParams(164, 164).apply { topMargin = (-8) })
        root.addView(mapPanel, LinearLayout.LayoutParams(-1, 290).apply { bottomMargin = 16 })

        val state = label(if (tunnelUp) "🟢  متصل" else "🟢  آماده برای اتصال", 16f, Color.WHITE)
        state.background = rounded(panel, Color.rgb(42, 72, 128), 28f)
        root.addView(state, LinearLayout.LayoutParams(-1, 54).apply { bottomMargin = 14 })

        status = label(
            if (tunnelUp) "اتصال WireGuard برقرار است" else "برای شروع، سرور را انتخاب کنید",
            13f, Color.rgb(182, 199, 226)
        )
        root.addView(status, LinearLayout.LayoutParams(-1, 34))

        val stats = cardRow()
        fun statColumn(caption: String): LinearLayout {
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            col.addView(label(if (caption == "دانلود") "⬇" else if (caption == "آپلود") "⬆" else "▤", 22f, cyan, true))
            val value = label(if (caption == "مصرف کل") "0.00 MB" else "0.0 KB/s", 14f, Color.WHITE, true)
            col.addView(value)
            col.addView(label(caption, 12f, Color.rgb(174, 190, 220)))
            if (caption == "دانلود") downloadStat = value else if (caption == "آپلود") uploadStat = value else totalStat = value
            return col
        }
        listOf("دانلود", "آپلود", "مصرف کل").forEachIndexed { index, caption ->
            stats.addView(statColumn(caption), LinearLayout.LayoutParams(0, 86, 1f))
            if (index < 2) stats.addView(android.view.View(this).apply { setBackgroundColor(Color.rgb(54, 77, 120)) }, LinearLayout.LayoutParams(1, 54))
        }
        root.addView(stats, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 16 })

        val server = cardRow()
        val flag = label("🇺🇸", 34f, Color.WHITE)
        server.addView(flag, LinearLayout.LayoutParams(58, 58))
        val serverText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12,0,0,0) }
        serverText.addView(TextView(this).apply {
            text = if (config == null) "انتخاب سرور" else "سرور WireGuard"
            textSize = 18f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        })
        serverText.addView(TextView(this).apply {
            text = "⚡  Smart Location"; textSize = 12f; setTextColor(Color.rgb(175, 192, 222))
        })
        server.addView(serverText, LinearLayout.LayoutParams(0, -2, 1f))
        server.addView(label("⌄", 28f, Color.WHITE))
        server.setOnClickListener { openFreeServerGenerator() }
        root.addView(server, LinearLayout.LayoutParams(-1, 88).apply { bottomMargin = 14 })

        val shortcuts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val favorites = Button(this).apply {
            text = "⭐  سرورهای محبوب  ›"; isAllCaps = false; textSize = 13f
            setTextColor(Color.WHITE); background = rounded(panel, Color.rgb(38, 60, 104), 18f)
            setOnClickListener {
                try {
                    val favoriteFile = getFileStreamPath("hiwa-favorite.conf")
                    if (favoriteFile.exists()) {
                        val bytes = openFileInput("hiwa-favorite.conf").use { it.readBytes() }
                        config = Config.parse(ByteArrayInputStream(bytes))
                        status.text = "سرور محبوب بارگذاری شد؛ آماده اتصال"
                        Toast.makeText(this@MainActivity, "سرور محبوب انتخاب شد", Toast.LENGTH_SHORT).show()
                    } else {
                        val bytes = openFileInput("hiwa-wireguard.conf").use { it.readBytes() }
                        openFileOutput("hiwa-favorite.conf", MODE_PRIVATE).use { it.write(bytes) }
                        Toast.makeText(this@MainActivity, "سرور فعلی به علاقه‌مندی‌ها اضافه شد", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "ابتدا کانفیگ معتبر وارد کنید", Toast.LENGTH_SHORT).show()
                }
            }
        }
        val history = Button(this).apply {
            text = "◷  تاریخچه اخیر  ›"; isAllCaps = false; textSize = 13f
            setTextColor(Color.WHITE); background = rounded(panel, Color.rgb(38, 60, 104), 18f)
            setOnClickListener {
                val stamp = prefs.getLong("last_connected_at", 0L)
                val message = if (stamp == 0L) "هنوز اتصالی ثبت نشده است" else "آخرین اتصال: " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(stamp))
                Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
            }
        }
        shortcuts.addView(favorites, LinearLayout.LayoutParams(0, 62, 1f).apply { marginEnd = 6 })
        shortcuts.addView(history, LinearLayout.LayoutParams(0, 62, 1f).apply { marginStart = 6 })
        root.addView(shortcuts, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 })

        fun settingRow(icon: String, title: String, detail: String, action: () -> Unit) {
            val row = cardRow()
            row.addView(label(icon, 28f, cyan, true), LinearLayout.LayoutParams(52, 54))
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(this).apply { text = title; textSize = 15f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD })
            texts.addView(TextView(this).apply { text = detail; textSize = 11f; setTextColor(Color.rgb(172, 190, 220)) })
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(label("›", 25f, cyan))
            row.setOnClickListener { action() }
            root.addView(row, LinearLayout.LayoutParams(-1, 78).apply { bottomMargin = 10 })
        }
        settingRow("🛡", "اتصال خودکار", "پس از باز شدن برنامه، اتصال را بررسی کن") {
            val enabled = !prefs.getBoolean("auto_connect", false)
            prefs.edit().putBoolean("auto_connect", enabled).apply()
            Toast.makeText(this, if (enabled) "اتصال خودکار ذخیره شد" else "اتصال خودکار خاموش شد", Toast.LENGTH_SHORT).show()
        }
        settingRow("🔒", "Kill Switch", "برای جلوگیری از نشت، از تنظیمات VPN اندروید فعال شود") {
            try {
                startActivity(Intent("android.net.vpn.SETTINGS"))
            } catch (_: Exception) {
                Toast.makeText(this, "تنظیمات VPN را از بخش شبکه اندروید باز کنید", Toast.LENGTH_LONG).show()
            }
        }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(13, 27, 55), Color.rgb(39, 63, 107), 22f)
            setPadding(4, 10, 4, 10)
        }
        listOf("⚙\nتنظیمات", "★\nعلاقه‌مندی‌ها", "▥\nآمار", "⟳\nبه‌روزرسانی").forEach { item ->
            val t = label(item, 13f, Color.rgb(174, 205, 238))
            bottom.addView(t, LinearLayout.LayoutParams(0, 62, 1f))
        }
        root.addView(bottom, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 })
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun fullWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = 10 }

    private fun openFreeServerGenerator() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(18, 14, 27))
        }
        val back = Button(this).apply {
            text = "بازگشت"
            setOnClickListener { render() }
        }
        val note = TextView(this).apply {
            text = "سرور را انتخاب کنید، شرایط را بپذیرید و بررسی امنیتی سرویس را کامل کنید. پس از Generate، کانفیگ خودکار دریافت و متصل می‌شود."
            setTextColor(Color.WHITE)
            setPadding(16, 12, 16, 12)
        }
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            setDownloadListener(DownloadListener { url, userAgent, _, _, _ ->
                val host = Uri.parse(url).host?.lowercase() ?: ""
                if (url.startsWith("https://") && (host == "vpnbook.com" || host.endsWith(".vpnbook.com"))) {
                    note.text = "در حال دریافت کانفیگ..."
                    fetchAndConnectConfig(url, userAgent ?: "HiwaVPN")
                } else {
                    Toast.makeText(this@MainActivity, "لینک دانلود ناشناس رد شد", Toast.LENGTH_LONG).show()
                }
            })
            loadUrl("https://www.vpnbook.com/freevpn/wireguard-vpn")
        }
        root.addView(back, fullWidth())
        root.addView(note, fullWidth())
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun fetchAndConnectConfig(downloadUrl: String, userAgent: String) {
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 20000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Accept", "text/plain, application/octet-stream, */*")
                    android.webkit.CookieManager.getInstance().getCookie(downloadUrl)?.let {
                        setRequestProperty("Cookie", it)
                    }
                }
                connection.connect()
                val host = URL(connection.url.toString()).host.lowercase()
                if (host != "vpnbook.com" && !host.endsWith(".vpnbook.com"))
                    throw IllegalArgumentException("دامنه دانلود معتبر نیست")
                if (connection.responseCode !in 200..299)
                    throw IllegalStateException("خطای HTTP ${connection.responseCode}")
                val bytes = connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > 131072) throw IllegalArgumentException("حجم فایل غیرعادی است")
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
                val parsed = Config.parse(ByteArrayInputStream(bytes))
                runOnUiThread {
                    config = parsed
                    prefs.edit().putLong("config_created_at", System.currentTimeMillis()).apply()
                    status.text = "کانفیگ دریافت شد؛ در حال اتصال..."
                    requestVpnPermissionAndConnect()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "دریافت کانفیگ ناموفق بود"
                    Toast.makeText(this, "خطا: ${e.message ?: "پاسخ نامعتبر"}", Toast.LENGTH_LONG).show()
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun openConfigPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, importRequestCode)
    }

    @Deprecated("Legacy activity result API retained for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == importRequestCode && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                val raw = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalArgumentException("فایل خوانده نشد")
                config = Config.parse(ByteArrayInputStream(raw))
                persistConfig(raw)
                prefs.edit().putLong("config_created_at", System.currentTimeMillis()).apply()
                connectButton.isEnabled = true
                status.text = "کانفیگ معتبر بارگذاری شد"
                Toast.makeText(this, "کانفیگ آماده اتصال است", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                config = null
                connectButton.isEnabled = false
                status.text = "کانفیگ نامعتبر است"
                Toast.makeText(this, "فایل WireGuard معتبر نیست: ${e.message}", Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == vpnRequestCode && resultCode == RESULT_OK) {
            if (autoConnectAfterPermission) startTunnel()
        } else if (requestCode == vpnRequestCode) {
            autoConnectAfterPermission = false
            Toast.makeText(this, "مجوز VPN داده نشد", Toast.LENGTH_LONG).show()
        }
    }

    private fun toggleTunnel() {
        if (tunnelUp) {
            tunnelSessionId++
            Thread {
                try {
                    backend.setState(tunnel, Tunnel.State.DOWN, null)
                } catch (e: Exception) {
                    runOnUiThread { showError(e) }
                }
            }.start()
            return
        }
        val selected = config
        if (selected == null) { openFreeServerGenerator(); return }
        requestVpnPermissionAndConnect()
    }

    private fun requestVpnPermissionAndConnect() {
        val createdAt = prefs.getLong("config_created_at", 0L)
        if (createdAt > 0L && System.currentTimeMillis() - createdAt >= 604800000L) {
            config = null
            status.text = "کانفیگ منقضی شده؛ کانفیگ تازه دریافت کنید."
            openFreeServerGenerator()
            return
        }
        autoConnectAfterPermission = true
        val intent = GoBackend.VpnService.prepare(this)
        if (intent != null) startActivityForResult(intent, vpnRequestCode) else startTunnel()
    }

    private fun startTunnel() {
        autoConnectAfterPermission = false
        val selected = config ?: return
        status.text = "در حال برقراری تونل..."
        connectButton.isEnabled = false
        val session = ++tunnelSessionId
        Thread {
            try {
                backend.setState(tunnel, Tunnel.State.UP, selected)
                prefs.edit().putLong("last_connected_at", System.currentTimeMillis()).apply()
                monitorInitialHandshake(session)
            } catch (e: Exception) {
                runOnUiThread { showError(e) }
            } finally {
                runOnUiThread { connectButton.isEnabled = true }
            }
        }.start()
    }

    // UP only means the local interface started. Confirm a real peer handshake.
    private fun monitorInitialHandshake(session: Int) {
        Thread {
            try {
                repeat(9) {
                    Thread.sleep(5000)
                    if (session != tunnelSessionId || backend.getState(tunnel) != Tunnel.State.UP) return@Thread
                    val stats = backend.getStatistics(tunnel)
                    val hasHandshake = stats.peers().any { peerKey ->
                        (stats.peer(peerKey)?.latestHandshakeEpochMillis() ?: 0L) > 0L
                    }
                    if (hasHandshake) {
                        runOnUiThread {
                            if (session == tunnelSessionId && tunnelUp) status.text = "اتصال WireGuard برقرار شد"
                        }
                        return@Thread
                    }
                }
                if (session != tunnelSessionId || backend.getState(tunnel) != Tunnel.State.UP) return@Thread
                backend.setState(tunnel, Tunnel.State.DOWN, null)
                runOnUiThread {
                    if (session == tunnelSessionId) {
                        tunnelUp = false
                        connectButton.text = "دریافت سرور و اتصال"
                        status.text = "سرور پاسخ نداد؛ کانفیگ تازه لازم است"
                        Toast.makeText(this, "از این سرور Handshake دریافت نشد. سرور دیگری انتخاب کنید.", Toast.LENGTH_LONG).show()
                        openFreeServerGenerator()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { if (session == tunnelSessionId) status.text = "بررسی پاسخ سرور ناموفق بود" }
            }
        }.start()
    }

    private fun showError(error: Exception) {
        status.text = "اتصال ناموفق بود"
        connectButton.text = "اتصال"
        connectButton.isEnabled = config != null
        Toast.makeText(this, "خطای WireGuard: ${error.message}", Toast.LENGTH_LONG).show()
    }
    private fun persistConfig(bytes: ByteArray) {
        openFileOutput("hiwa-wireguard.conf", MODE_PRIVATE).use { it.write(bytes) }
    }
    private fun restoreSavedConfig() {
        try {
            val bytes = openFileInput("hiwa-wireguard.conf").use { it.readBytes() }
            config = Config.parse(ByteArrayInputStream(bytes))
        } catch (_: Exception) { config = null }
    }
    private fun updateTrafficStats() {
        if (!::downloadStat.isInitialized || !tunnelUp) return
        Thread {
            try {
                val stats = backend.getStatistics(tunnel)
                val rx = stats.totalRx()
                val tx = stats.totalTx()
                val down = if (lastRx == 0L) 0L else (rx - lastRx).coerceAtLeast(0)
                val up = if (lastTx == 0L) 0L else (tx - lastTx).coerceAtLeast(0)
                lastRx = rx; lastTx = tx
                runOnUiThread {
                    if (tunnelUp && ::downloadStat.isInitialized) {
                        downloadStat.text = rate(down)
                        uploadStat.text = rate(up)
                        totalStat.text = String.format(Locale.US, "%.2f MB", (rx + tx) / 1048576.0)
                    }
                }
            } catch (_: Exception) { }
        }.start()
    }
    private fun rate(bytes: Long): String {
        val kb = bytes / 1024.0
        return if (kb >= 1024) String.format(Locale.US, "%.2f MB/s", kb / 1024.0) else String.format(Locale.US, "%.1f KB/s", kb)
    }

    private inner class ShieldLogoView : View(this@MainActivity) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val shield = Path().apply {
                moveTo(w * .5f, h * .04f)
                lineTo(w * .94f, h * .20f)
                lineTo(w * .88f, h * .65f)
                lineTo(w * .5f, h * .96f)
                lineTo(w * .12f, h * .65f)
                lineTo(w * .06f, h * .20f)
                close()
            }
            p.style = Paint.Style.STROKE
            p.strokeWidth = 5f
            p.shader = android.graphics.LinearGradient(0f, 0f, w, h, Color.CYAN, Color.BLUE, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawPath(shield, p)
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            p.textSize = h * .65f
            p.typeface = Typeface.DEFAULT_BOLD
            p.textAlign = Paint.Align.CENTER
            canvas.drawText("H", w * .5f, h * .69f, p)
        }
    }

    private inner class WorldMapView : View(this@MainActivity) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            p.color = Color.rgb(9, 72, 128)
            val continent = Path().apply {
                moveTo(w*.02f,h*.34f); lineTo(w*.10f,h*.16f); lineTo(w*.24f,h*.10f)
                lineTo(w*.32f,h*.24f); lineTo(w*.25f,h*.42f); lineTo(w*.16f,h*.53f)
                lineTo(w*.10f,h*.48f); close()
                moveTo(w*.25f,h*.52f); lineTo(w*.35f,h*.54f); lineTo(w*.39f,h*.72f)
                lineTo(w*.31f,h*.98f); lineTo(w*.25f,h*.77f); close()
                moveTo(w*.48f,h*.28f); lineTo(w*.62f,h*.18f); lineTo(w*.75f,h*.25f)
                lineTo(w*.94f,h*.34f); lineTo(w*.86f,h*.50f); lineTo(w*.73f,h*.48f)
                lineTo(w*.64f,h*.58f); lineTo(w*.55f,h*.47f); close()
                moveTo(w*.57f,h*.58f); lineTo(w*.66f,h*.59f); lineTo(w*.68f,h*.82f)
                lineTo(w*.61f,h*.96f); close()
            }
            canvas.drawPath(continent,p)
            val pts = listOf(.12f to .42f,.28f to .30f,.49f to .40f,.72f to .35f,.88f to .48f)
            p.color = Color.rgb(0,205,255); p.strokeWidth = 2f
            for (i in 0 until pts.size-1) canvas.drawLine(pts[i].first*w,pts[i].second*h,pts[i+1].first*w,pts[i+1].second*h,p)
            pts.forEach { (x,y) -> canvas.drawCircle(x*w,y*h,3.5f,p) }
        }
    }

}
