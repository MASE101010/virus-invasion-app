package com.sapirproductions.virusinvasion

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    companion object {
        private const val START_URL = "https://appassets.androidplatform.net/assets/index.html"
        private val BG = Color.parseColor("#06051A")
    }

    private lateinit var webView: WebView
    lateinit var ads: AdsManager
        private set
    lateinit var billing: BillingManager
        private set

    @Volatile
    private var pageReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !pageReady }
        Handler(Looper.getMainLooper()).postDelayed({ pageReady = true }, 2500)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(BG),
            navigationBarStyle = SystemBarStyle.dark(BG)
        )
        setContentView(R.layout.activity_main)

        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        webView = findViewById(R.id.webview)
        setupWebView()

        ads = AdsManager(this, findViewById<FrameLayout>(R.id.ad_container)) { requestId, success ->
            sendCallback(requestId, success.toString())
        }
        ads.start()

        billing = BillingManager(
            this,
            onResult = { id, json -> sendCallback(id, json) },
            onPrices = { json -> evalJs("window.__setPrices && window.__setPrices($json)") }
        )
        billing.start()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(window.VIApp && window.VIApp.onBack()) ? 'y' : 'n'"
                ) { result ->
                    if (result == null || !result.contains("y")) finish()
                }
            }
        })

        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            webView.loadUrl(START_URL)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            textZoom = 100
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
        }
        webView.setBackgroundColor(BG)
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.addJavascriptInterface(AppBridge(this), "AndroidBridge")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (url.host == WebViewAssetLoader.DEFAULT_DOMAIN) return false
                openExternal(url)
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                pageReady = true
                if (::billing.isInitialized) billing.pushPrices()
            }
        }
    }

    /** result must already be a JS literal (true/false, JSON array, ...). */
    fun sendCallback(id: String, result: String) {
        if (id.isEmpty()) return
        evalJs("window.__nativeCb && window.__nativeCb(${JSONObject.quote(id)}, $result)")
    }

    fun evalJs(js: String) {
        runOnUiThread { if (!isDestroyed) webView.evaluateJavascript(js, null) }
    }

    fun openExternal(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
        }
    }

    fun openStorePage() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")))
        } catch (_: ActivityNotFoundException) {
            openExternal(Uri.parse("https://play.google.com/store/apps/details?id=$packageName"))
        }
    }

    fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.share_title)))
        } catch (_: ActivityNotFoundException) {
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        webView.evaluateJavascript("window.VIApp && window.VIApp.onPause()", null)
        webView.onPause()
        ads.pause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        ads.resume()
        webView.evaluateJavascript("window.VIApp && window.VIApp.onResume()", null)
    }

    override fun onDestroy() {
        ads.destroy()
        billing.destroy()
        webView.removeJavascriptInterface("AndroidBridge")
        webView.destroy()
        super.onDestroy()
    }
}
