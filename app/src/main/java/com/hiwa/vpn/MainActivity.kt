package com.hiwa.vpn

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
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

class MainActivity : Activity() {
    private lateinit var backend: Backend
    private lateinit var status: TextView
    private lateinit var connectButton: Button
    private var config: Config? = null
    private var tunnelUp = false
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
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
            setBackgroundColor(Color.rgb(18, 14, 27))
        }
        val title = TextView(this).apply {
            text = "HIWA VPN"
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "اتصال مستقل با WireGuard"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 24)
        }
        val explanation = TextView(this).apply {
            text = "Hiwa VPN از تونل داخلی WireGuard استفاده می‌کند و هیچ برنامه VPN دیگری را باز نمی‌کند. سرور رایگان معتبر هنوز به این نسخه متصل نشده است؛ فعلاً برای آزمایش تونل باید کانفیگ معتبر وارد شود."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 18)
        }
        status = TextView(this).apply {
            text = "برای شروع، کانفیگ معتبر WireGuard را وارد کنید."
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 20)
        }
        val freeServerButton = Button(this).apply {
            text = "سرور رایگان داخل Hiwa"
            setOnClickListener { openFreeServerGenerator() }
        }
        val importButton = Button(this).apply {
            text = "وارد کردن کانفیگ WireGuard"
            setOnClickListener { openConfigPicker() }
        }
        connectButton = Button(this).apply {
            text = "اتصال"
            isEnabled = false
            setOnClickListener { toggleTunnel() }
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(explanation)
        root.addView(status)
        root.addView(freeServerButton, fullWidth())
        root.addView(importButton, fullWidth())
        root.addView(connectButton, fullWidth())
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
            text = "تولید کانفیگ WireGuard رایگان توسط VPNBook. پس از دریافت فایل، آن را در Hiwa وارد کنید. اعتبار کانفیگ طبق اعلام سرویس ۷ روز است."
            setTextColor(Color.WHITE)
            setPadding(16, 12, 16, 12)
        }
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            setDownloadListener(DownloadListener { url, userAgent, _, mimeType, _ ->
                if (url.startsWith("https://") && url.contains("vpnbook.com")) {
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setTitle("Hiwa WireGuard configuration")
                        .setDescription("Downloading VPN configuration")
                        .setMimeType(mimeType ?: "text/plain")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "hiwa-wireguard.conf")
                        .addRequestHeader("User-Agent", userAgent ?: "HiwaVPN")
                    CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
                    (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                    Toast.makeText(this@MainActivity, "فایل در Downloads ذخیره می‌شود؛ سپس آن را وارد کنید.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this@MainActivity, "لینک دانلود تأیید نشد", Toast.LENGTH_LONG).show()
                }
            })
            loadUrl("https://static.vpnbook.com/freevpn/wireguard-vpn")
        }
        root.addView(back, fullWidth())
        root.addView(note, fullWidth())
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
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
            startTunnel()
        } else if (requestCode == vpnRequestCode) {
            Toast.makeText(this, "مجوز VPN داده نشد", Toast.LENGTH_LONG).show()
        }
    }

    private fun toggleTunnel() {
        if (tunnelUp) {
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
        if (selected == null) {
            Toast.makeText(this, "هنوز سرور آماده‌ای برای اتصال وجود ندارد", Toast.LENGTH_LONG).show()
            return
        }
        val intent = GoBackend.VpnService.prepare(this)
        if (intent != null) startActivityForResult(intent, vpnRequestCode) else startTunnel()
    }

    private fun startTunnel() {
        val selected = config ?: return
        status.text = "در حال برقراری تونل..."
        connectButton.isEnabled = false
        Thread {
            try {
                backend.setState(tunnel, Tunnel.State.UP, selected)
            } catch (e: Exception) {
                runOnUiThread { showError(e) }
            } finally {
                runOnUiThread { connectButton.isEnabled = true }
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
