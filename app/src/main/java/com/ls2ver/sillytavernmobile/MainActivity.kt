package com.ls2ver.sillytavernmobile

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    companion object {
        private const val TERMUX_PACKAGE = "com.termux"
        private const val RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
        private const val TERMUX_HOME = "/data/data/com.termux/files/home"
        private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"
        private const val ST_URL = "http://127.0.0.1:8000/"
        private const val API_URL = "http://127.0.0.1:4141/v1/models"
        private const val REQ_RUN_COMMAND = 701
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var webView: WebView
    private lateinit var statusText: TextView
    private lateinit var apiText: TextView
    private lateinit var loadingPanel: LinearLayout
    private lateinit var progress: ProgressBar
    private var commandSent = false
    private var pageLoaded = false
    private var destroyed = false
    private var probeRunning = false
    private var lastStReady = false
    private var lastApiReady = false
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    private val filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        val uris = if (result.resultCode == RESULT_OK) {
            val data = result.data
            when {
                data?.clipData != null -> Array(data.clipData!!.itemCount) { i -> data.clipData!!.getItemAt(i).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
        } else null
        callback.onReceiveValue(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(17, 19, 26)
        window.navigationBarColor = Color.rgb(17, 19, 26)
        window.decorView.keepScreenOn = true
        buildUi()

        if (!isTermuxInstalled()) {
            showSetup("Termux 앱을 찾을 수 없어. Termux를 먼저 설치하고 한 번 실행해 줘.")
            return
        }

        if (ContextCompat.checkSelfPermission(this, RUN_COMMAND_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            statusText.text = "Termux 실행 권한을 요청하는 중…"
            requestPermissions(arrayOf(RUN_COMMAND_PERMISSION), REQ_RUN_COMMAND)
        } else {
            launchTermuxServers()
        }
        scheduleProbe(1000)
    }

    private fun buildUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(17, 19, 26)) }
        webView = WebView(this).apply {
            setBackgroundColor(Color.rgb(17, 19, 26))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.loadsImagesAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    val host = uri.host.orEmpty()
                    if (host == "127.0.0.1" || host == "localhost") return false
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                        true
                    } catch (_: ActivityNotFoundException) { true }
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) {
                        pageLoaded = false
                        showLoading("SillyTavern 페이지를 불러오지 못했어. 서버 상태를 확인하고 있어…")
                    }
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onPermissionRequest(request: PermissionRequest) {
                    runOnUiThread {
                        val allowed = request.resources.filter {
                            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                        }.toTypedArray()
                        if (allowed.isNotEmpty()) request.grant(allowed) else request.deny()
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    callback: ValueCallback<Array<Uri>>?,
                    params: FileChooserParams?
                ): Boolean {
                    fileCallback?.onReceiveValue(null)
                    fileCallback = callback
                    val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    return try {
                        filePicker.launch(intent)
                        true
                    } catch (_: Exception) {
                        fileCallback = null
                        callback?.onReceiveValue(null)
                        false
                    }
                }
            }
        }
        root.addView(webView, FrameLayout.LayoutParams(-1, -1))

        loadingPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            setBackgroundColor(Color.rgb(17, 19, 26))
        }
        val title = TextView(this).apply {
            text = "SillyTavern Mobile"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            text = "Termux 서버를 시작하고 있어…"
            textSize = 15f
            setTextColor(Color.rgb(210, 214, 226))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(10))
        }
        apiText = TextView(this).apply {
            text = "SillyTavern · 확인 중     Copilot API · 확인 중"
            textSize = 13f
            setTextColor(Color.rgb(155, 161, 180))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(20))
        }
        progress = ProgressBar(this)
        val retry = Button(this).apply {
            text = "서버 다시 실행 / 연결 확인"
            setOnClickListener {
                commandSent = false
                launchTermuxServers()
                showLoading("Termux에 실행 명령을 전달했어. 서버가 준비될 때까지 기다려 줘.")
                scheduleProbe(500)
            }
        }
        val openTermux = Button(this).apply {
            text = "Termux 열기"
            setOnClickListener { openTermux() }
        }
        val help = TextView(this).apply {
            text = "최초 1회 설정이 필요하면 여기를 눌러 확인해 줘."
            textSize = 12f
            setTextColor(Color.rgb(145, 151, 170))
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
            setOnClickListener { showSetup("Termux 설정에서 allow-external-apps=true를 켜고, Android 설정에서 이 앱에 ‘Run commands in Termux environment’ 권한을 허용해 줘.") }
        }
        loadingPanel.addView(title, LinearLayout.LayoutParams(-1, -2))
        loadingPanel.addView(statusText, LinearLayout.LayoutParams(-1, -2))
        loadingPanel.addView(apiText, LinearLayout.LayoutParams(-1, -2))
        loadingPanel.addView(progress, LinearLayout.LayoutParams(dp(42), dp(42)).apply { gravity = Gravity.CENTER })
        loadingPanel.addView(retry, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
        loadingPanel.addView(openTermux, LinearLayout.LayoutParams(-1, -2))
        loadingPanel.addView(help, LinearLayout.LayoutParams(-1, -2))
        root.addView(loadingPanel, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    private fun launchTermuxServers() {
        if (commandSent) return
        if (!isTermuxInstalled()) {
            showSetup("Termux 앱이 설치되어 있지 않아.")
            return
        }
        if (ContextCompat.checkSelfPermission(this, RUN_COMMAND_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(RUN_COMMAND_PERMISSION), REQ_RUN_COMMAND)
            return
        }
        try {
            val script = assets.open("launch-termux.sh").bufferedReader().use { it.readText() }
            val encoded = Base64.encodeToString(script.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val command = "mkdir -p \"\$HOME/.sillytavern-mobile\" && " +
                "printf '%s' '$encoded' | base64 -d > \"\$HOME/.sillytavern-mobile/launch.sh\" && " +
                "chmod 700 \"\$HOME/.sillytavern-mobile/launch.sh\" && " +
                "exec \"\$HOME/.sillytavern-mobile/launch.sh\""

            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName(TERMUX_PACKAGE, "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", TERMUX_BASH)
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", command))
                putExtra("com.termux.RUN_COMMAND_WORKDIR", TERMUX_HOME)
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
                putExtra("com.termux.RUN_COMMAND_COMMAND_LABEL", "SillyTavern Mobile server launcher")
                putExtra("com.termux.RUN_COMMAND_COMMAND_DESCRIPTION", "Starts SillyTavern and the Copilot API proxy")
            }
            startService(intent)
            commandSent = true
            statusText.text = "Termux에 서버 실행 명령을 전달했어."
        } catch (e: SecurityException) {
            showSetup("Termux 실행 권한이 없어. Android 설정에서 SillyTavern Mobile의 추가 권한을 확인해 줄.\n\n${e.message}")
        } catch (e: Exception) {
            showSetup("Termux 실행 요청에 실패했어.\n${e.javaClass.simpleName}: ${e.message}")
        }
    }

    private fun scheduleProbe(delayMs: Long) {
        if (destroyed) return
        mainHandler.postDelayed({
            if (destroyed || probeRunning) return@postDelayed
            probeRunning = true
            io.execute {
                val st = isReachable(ST_URL)
                val api = isReachable(API_URL)
                mainHandler.post {
                    probeRunning = false
                    if (destroyed) return@post
                    lastStReady = st
                    lastApiReady = api
                    apiText.text = "SillyTavern ${if (st) "● 연결됨" else "○ 대기 중"}     Copilot API ${if (api) "● 연결됨" else "○ 대기 중"}"
                    apiText.setTextColor(if (st && api) Color.rgb(119, 224, 166) else Color.rgb(180, 185, 202))
                    if (st && (!pageLoaded || webView.url.isNullOrBlank())) {
                        pageLoaded = true
                        webView.loadUrl(ST_URL)
                        loadingPanel.visibility = View.GONE
                    } else if (!st) {
                        loadingPanel.visibility = View.VISIBLE
                        statusText.text = "SillyTavern 서버가 켜지기를 기다리는 중이야.\nTermux와 ~/SillyTavern 설치 상태를 확인해 줘."
                    } else if (st && !api) {
                        if (loadingPanel.visibility == View.VISIBLE) loadingPanel.visibility = View.GONE
                        Toast.makeText(this, "SillyTavern은 연결됐어. Copilot API는 아직 시작 중이야.", Toast.LENGTH_SHORT).show()
                    }
                    scheduleProbe(if (st && api) 6000 else 2000)
                }
            }
        }, delayMs)
    }

    private fun isReachable(address: String): Boolean {
        return try {
            val connection = URL(address).openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 1300
            connection.readTimeout = 1300
            connection.instanceFollowRedirects = true
            val code = connection.responseCode
            connection.disconnect()
            code in 200..499
        } catch (_: Exception) { false }
    }

    private fun isTermuxInstalled(): Boolean = try {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
        true
    } catch (_: Exception) { false }

    private fun showLoading(message: String) {
        loadingPanel.visibility = View.VISIBLE
        statusText.text = message
        progress.visibility = View.VISIBLE
    }

    private fun showSetup(message: String) {
        loadingPanel.visibility = View.VISIBLE
        statusText.text = message
        progress.visibility = View.GONE
        apiText.text = "필수 설정: Termux + SillyTavern + Node.js"
    }

    private fun openTermux() {
        val launch = packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)
        if (launch != null) startActivity(launch)
        else Toast.makeText(this, "Termux 앱을 찾을 수 없어.", Toast.LENGTH_LONG).show()
    }

    @Deprecated("Deprecated in Android API")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_RUN_COMMAND) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                launchTermuxServers()
                scheduleProbe(500)
            } else {
                showSetup("Termux 명령 실행 권한이 거부됐어.\n\n설정 → 애플리케이션 → SillyTavern Mobile → 권한 → 추가 권한 → ‘Run commands in Termux environment’를 허용해 줘.")
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized && !destroyed) {
            webView.onResume()
            if (webView.url.isNullOrBlank()) pageLoaded = false
            scheduleProbe(300)
        }
    }

    override fun onPause() {
        if (::webView.isInitialized) webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        destroyed = true
        mainHandler.removeCallbacksAndMessages(null)
        io.shutdownNow()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
