package com.hiwa.vpn

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Color
import android.graphics.Typeface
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
        render()
    }

    private fun render() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 28)
            setBackgroundColor(Color.rgb(13, 10, 23))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 8, 4, 30)
        }
        val brandMark = TextView(this).apply {
            text = "◈"
            textSize = 34f
            setTextColor(Color.rgb(177, 112, 255))
            typeface = Typeface.DEFAULT_BOLD
        }
        val brand = TextView(this).apply {
            text = "HIWA VPN"
            textSize = 23f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(12, 0, 0, 0)
        }
        header.addView(brandMark)
        header.addView(brand)
        root.addView(header)

        val hero = TextView(this).apply {
            text = "اتصال امن، ساده و مستقل"
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 8)
        }
        root.addView(hero)

        val subtitle = TextView(this).apply {
            text = "قدرت‌گرفته از WireGuard"
            textSize = 14f
            setTextColor(Color.rgb(174, 164, 193))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 28)
        }
        root.addView(subtitle)

        val statusPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(18, 20, 18, 20)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(30, 23, 46))
                cornerRadius = 24f
                setStroke(1, Color.rgb(76, 55, 108))
            }
        }
        val statusTitle = TextView(this).apply {
            text = "وضعیت اتصال"
            textSize = 13f
            setTextColor(Color.rgb(177, 160, 204))
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = if (config == null) "آماده اتصال" else "کانفیگ آماده است"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 4)
        }
        val serverInfo = TextView(this).apply {
            text = if (config == null) "هنوز سروری انتخاب نشده" else "کانفیگ WireGuard بارگذاری شده"
            textSize = 12f
            setTextColor(Color.rgb(174, 164, 193))
            gravity = Gravity.CENTER
        }
        statusPanel.addView(statusTitle)
        statusPanel.addView(status)
        statusPanel.addView(serverInfo)
        root.addView(statusPanel, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = 28
        })

        connectButton = Button(this).apply {
            text = if (tunnelUp) "قطع اتصال" else if (config == null) "انتخاب سرور و اتصال" else "اتصال به VPN"
            isAllCaps = false
            textSize = 17f
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(133, 72, 220), Color.rgb(91, 55, 174))
            ).apply { cornerRadius = 22f }
            setPadding(12, 18, 12, 18)
            setOnClickListener { if (config == null && !tunnelUp) openFreeServerGenerator() else toggleTunnel() }
        }
        root.addView(connectButton, LinearLayout.LayoutParams(-1, 62).apply {
            bottomMargin = 14
        })

        val freeServerButton = Button(this).apply {
            text = "دریافت سرور رایگان"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(42, 34, 59))
                cornerRadius = 18f
                setStroke(1, Color.rgb(83, 65, 111))
            }
            setOnClickListener { openFreeServerGenerator() }
        }
        root.addView(freeServerButton, LinearLayout.LayoutParams(-1, 54).apply {
            bottomMargin = 10
        })

        val importButton = Button(this).apply {
            text = "وارد کردن فایل کانفیگ"
            isAllCaps = false
            setTextColor(Color.rgb(218, 205, 239))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = 18f
                setStroke(1, Color.rgb(83, 65, 111))
            }
            setOnClickListener { openConfigPicker() }
        }
        root.addView(importButton, LinearLayout.LayoutParams(-1, 54))

        val footer = TextView(this).apply {
            text = "اتصال داخلی WireGuard  •  Hiwa VPN"
            textSize = 11f
            setTextColor(Color.rgb(119, 108, 139))
            gravity = Gravity.CENTER
            setPadding(0, 30, 0, 0)
        }
        root.addView(footer)
        setContentView(root)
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
}
