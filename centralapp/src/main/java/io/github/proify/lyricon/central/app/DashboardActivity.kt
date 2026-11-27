/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */
package io.github.proify.lyricon.central.app

import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.proify.lyricon.core.R
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * Central 看板内置浏览器。
 *
 * 连接 SystemUI 进程中由 [DashboardServer] 提供的本地页面；未找到服务时显示重试提示。
 */
class DashboardActivity : AppCompatActivity() {

    private lateinit var container: FrameLayout
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private var webView: WebView? = null
    private var isPaused: Boolean = false

    @Volatile
    private var insetTopDp: Int = 0

    @Volatile
    private var insetBottomDp: Int = 0

    @Volatile
    private var insetLeftDp: Int = 0

    @Volatile
    private var insetRightDp: Int = 0

    private val stringCache = ConcurrentHashMap<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setBackgroundDrawable(BG.toDrawable())
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        container = FrameLayout(this)
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32.dp(), 32.dp(), 32.dp(), 32.dp())
        }

        status = TextView(this).apply {
            setTextColor(FG)
            textSize = 14f
            gravity = Gravity.CENTER
            text = getString(R.string.dashboard_connecting)
            setOnClickListener { connect() }
        }
        progress = ProgressBar(this)

        center.addView(
            status,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        )
        center.addView(
            progress,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = 16.dp()
            }
        )
        container.addView(
            center,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        )
        setContentView(container)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val view = webView
                if (view == null) {
                    finish()
                    return
                }
                view.evaluateJavascript(
                    "(window.handleBack && window.handleBack()) === true"
                ) { handled ->
                    if (handled != "true") finish()
                }
            }
        })

        ViewCompat.setOnApplyWindowInsetsListener(container) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val density = resources.displayMetrics.density
            insetTopDp = (bars.top / density).roundToInt()
            insetBottomDp = (bars.bottom / density).roundToInt()
            insetLeftDp = (bars.left / density).roundToInt()
            insetRightDp = (bars.right / density).roundToInt()
            webView?.post {
                webView?.evaluateJavascript(
                    "window.applyInsets && window.applyInsets(" +
                            "$insetTopDp,$insetBottomDp,$insetLeftDp,$insetRightDp)",
                    null
                )
            }
            insets
        }

        connect()
    }

    private fun connect() {
        status.text = getString(R.string.dashboard_connecting)
        status.visibility = View.VISIBLE
        progress.visibility = View.VISIBLE
        removeWebView()

        thread(name = "dashboard-connect", isDaemon = true) {
            val port = findServerPort()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (port == null) {
                    progress.visibility = View.GONE
                    status.text = getString(R.string.dashboard_unavailable)
                    status.visibility = View.VISIBLE
                } else {
                    showDashboard(port)
                }
            }
        }
    }

    private fun findServerPort(): Int? {
        val fastPort = DashboardServer.ports.first
        if (probe(fastPort, 120)) return fastPort
        return DashboardServer.ports.drop(1).firstOrNull { probe(it, 120) }
    }

    private fun probe(port: Int, timeoutMs: Int): Boolean = try {
        val connection =
            URL("http://127.0.0.1:$port/api/health").openConnection() as HttpURLConnection
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.requestMethod = "GET"
        try {
            connection.responseCode == HttpURLConnection.HTTP_OK
        } finally {
            connection.disconnect()
        }
    } catch (_: Exception) {
        false
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun showDashboard(port: Int) {
        status.visibility = View.GONE
        progress.visibility = View.GONE
        removeWebView()

        val view = WebView(this).apply {
            setBackgroundColor(BG)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportZoom(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false
            settings.textZoom = 100
            isLongClickable = false
            setOnLongClickListener { true }
            setOnCreateContextMenuListener { _, _, _ -> }
            addJavascriptInterface(InsetsBridge(), "AndroidInsets")
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            loadUrl("http://127.0.0.1:$port/")
        }
        webView = view
        container.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        )
        if (isPaused) {
            view.onPause()
            view.pauseTimers()
        } else {
            view.onResume()
            view.resumeTimers()
        }
    }

    private fun removeWebView() {
        webView?.let {
            container.removeView(it)
            it.destroy()
        }
        webView = null
    }

    override fun onResume() {
        super.onResume()
        isPaused = false
        webView?.resumeTimers()
        webView?.onResume()
        webView?.evaluateJavascript("window.onHostResume && window.onHostResume()", null)
    }

    override fun onPause() {
        isPaused = true
        webView?.onPause()
        webView?.pauseTimers()
        super.onPause()
    }

    override fun onDestroy() {
        removeWebView()
        super.onDestroy()
    }

    @Suppress("unused")
    private inner class InsetsBridge {

        @SuppressLint("DiscouragedApi")
        @JavascriptInterface
        fun getString(key: String): String {
            stringCache[key]?.let { return it }
            val id = resources.getIdentifier(key, "string", packageName)
            val value = if (id != 0) this@DashboardActivity.getString(id) else key
            stringCache[key] = value
            return value
        }

        @JavascriptInterface
        fun isSystemDark(): Boolean = isSystemDarkMode()

        @JavascriptInterface
        fun getTop(): Int = insetTopDp

        @JavascriptInterface
        fun getBottom(): Int = insetBottomDp

        @JavascriptInterface
        fun getLeft(): Int = insetLeftDp

        @JavascriptInterface
        fun getRight(): Int = insetRightDp

        @JavascriptInterface
        fun setDarkMode(dark: Boolean) {
            runOnUiThread {
                WindowInsetsControllerCompat(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
                webView?.setBackgroundColor(if (dark) DARK_BG else BG)
            }
        }
    }

    private fun isSystemDarkMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val dark = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        webView?.evaluateJavascript(
            "window.onSystemThemeChanged && window.onSystemThemeChanged($dark)",
            null
        )
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()

    private companion object {
        private val BG = Color.rgb(245, 246, 248)
        private val DARK_BG = Color.rgb(11, 15, 23)
        private val FG = Color.rgb(17, 24, 39)
    }
}
