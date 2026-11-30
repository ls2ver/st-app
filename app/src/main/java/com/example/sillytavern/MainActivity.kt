package com.example.sillytavern

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private val url = "http://127.0.0.1:8000"
    private val home = "/data/data/com.termux/files/home"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startServer()
        web = WebView(this)
        setContentView(web)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }
        web.webViewClient = object : WebViewClient() {
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                // 서버가 아직 안 떴으면 2초 뒤 재시도
                if (r.isForMainFrame)
                    Handler(Looper.getMainLooper()).postDelayed({ v.loadUrl(url) }, 2000)
            }
        }
        web.loadUrl(url)
    }

    private fun startServer() {
    val bash = "/data/data/com.termux/files/usr/bin/bash"
    val path = "export PATH=/data/data/com.termux/files/usr/bin:\$PATH; "

    // 세션 1: SillyTavern
    runInTermux(bash,
        path + "termux-wake-lock; cd ~/SillyTavern && npm start",
        "$home/SillyTavern")

    // 세션 2: copilot-api
runInTermux(bash,
    path + "export HOME=$home; export PREFIX=/data/data/com.termux/files/usr; " +
    "cd $home; pkill -f 'node.*copilot-api' || true; " +
    "npx -y copilot-api@latest start > $home/copilot.log 2>&1",
    home)
}

private fun runInTermux(bash: String, cmd: String, workdir: String) {
    val i = Intent("com.termux.RUN_COMMAND").apply {
        setClassName("com.termux", "com.termux.app.RunCommandService")
        putExtra("com.termux.RUN_COMMAND_PATH", bash)
        putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", cmd))
        putExtra("com.termux.RUN_COMMAND_WORKDIR", workdir)
        putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
    }
    try { startService(i) } catch (e: Exception) { e.printStackTrace() }
}

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
