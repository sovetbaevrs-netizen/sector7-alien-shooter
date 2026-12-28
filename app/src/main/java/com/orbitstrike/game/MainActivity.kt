package com.orbitstrike.game

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.widget.LinearLayout
import com.orbitstrike.ads.*
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {
    private lateinit var game: WebView

    private lateinit var bannerContainer: FrameLayout
    private var adManager: OrbitAdManager? = null

    // Pass physical pixels to the WebView. Only controls need to avoid the camera.
    private var topCutout = "0,0,0"
    private fun syncCutout() {
        game.evaluateJavascript("window.setTopCutout?.($topCutout)", null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        val frame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.sector_dark))
        }
        ViewCompat.setOnApplyWindowInsetsListener(frame) { view, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            view.setPadding(cutout.left, 0, cutout.right, cutout.bottom)
            val bounds = insets.displayCutout?.boundingRects
                ?.filter { it.top < cutout.top && it.bottom > 0 }
                ?.singleOrNull()
            val left = (bounds?.left ?: 0) - cutout.left
            val right = (bounds?.right ?: 0) - cutout.left
            val next = "${cutout.top},$left,$right"
            if (next != topCutout) {
                topCutout = next
                syncCutout()
            }
            insets
        }
        game = WebView(this).apply {
            setBackgroundColor(Color.rgb(7, 10, 9))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                blockNetworkLoads = true
                mediaPlaybackRequiresUserGesture = false
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) = syncCutout()
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
            }
        }
        frame.addView(game, LinearLayout.LayoutParams(-1, 0, 1f))
        bannerContainer = FrameLayout(this).apply { visibility = View.GONE }
        frame.addView(bannerContainer, LinearLayout.LayoutParams(-1, -2))
        if (BuildConfig.ADS_ENABLED) {
            game.addJavascriptInterface(AndroidAdsBridge(), "AndroidAds")
            UmpConsentManager.requestConsent(this) {
                if (!isFinishing && !isDestroyed) setupAds()
            }
        }
        setContentView(frame)
        game.loadUrl("file:///android_asset/index.html")
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                game.evaluateJavascript("window.handleBack?.()") { consumed ->
                    if (consumed != "true" && !isDestroyed) finish()
                }
            }
        })
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    override fun onPause() {
        game.evaluateJavascript("window.backgroundGame?.()", null)
        game.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        game.onResume()
        adManager?.maybeShowAppOpen(this)
        game.evaluateJavascript("window.foregroundGame?.()", null)
    }

    override fun onDestroy() {
        adManager?.destroy()
        (game.parent as? LinearLayout)?.removeView(game)
        game.destroy()
        super.onDestroy()
    }

    private fun setupAds() {
        if (adManager != null) return
        adManager = OrbitAdManager(
            context = this,
            isDebug = BuildConfig.DEBUG,
            analytics = object : AdAnalyticsListener {
                override fun logEvent(name: String, params: Map<String, Any>) {
                    Log.d("OrbitAnalytics", "$name -> $params")
                }
                override fun logAdRevenue(placement: String, format: String, network: String, valueUsd: Double, currency: String) {
                    Log.i("OrbitILRD", "$placement | $format | $network | $valueUsd $currency")
                }
            }
        )
        adManager?.initialize()
        adManager?.attachBanner(this, bannerContainer)
        game.evaluateJavascript("window.syncBanner?.()", null)
    }

    inner class AndroidAdsBridge {
        @JavascriptInterface
        fun showRewarded(placement: String) {
            runOnUiThread {
                val manager = adManager
                if (manager == null) {
                    game.evaluateJavascript("window.__onAdRewardCancelled?.()", null)
                    return@runOnUiThread
                }
                manager.showRewarded(
                    activity = this@MainActivity,
                    placement = placement,
                    onEarned = { game.evaluateJavascript("window.__onAdRewardEarned && window.__onAdRewardEarned();", null) },
                    onCancelled = { game.evaluateJavascript("window.__onAdRewardCancelled && window.__onAdRewardCancelled();", null) }
                )
            }
        }

        @JavascriptInterface
        fun maybeShowInterstitial(placement: String) {
            runOnUiThread {
                val manager = adManager
                if (manager == null) {
                    game.evaluateJavascript("window.__onInterstitialClosed?.()", null)
                    return@runOnUiThread
                }
                manager.maybeShowInterstitial(this@MainActivity, placement) {
                    game.evaluateJavascript("window.__onInterstitialClosed && window.__onInterstitialClosed();", null)
                }
            }
        }

        @JavascriptInterface
        fun maybeShowAppOpen() {
            runOnUiThread { adManager?.maybeShowAppOpen(this@MainActivity) }
        }

        @JavascriptInterface
        fun setBannerVisible(visible: Boolean) {
            runOnUiThread {
                if (visible) {
                    bannerContainer.visibility = View.VISIBLE
                    adManager?.showBanner()
                } else {
                    adManager?.hideBanner()
                    bannerContainer.visibility = View.GONE
                }
            }
        }

        @JavascriptInterface
        fun onRunFinished() {
            runOnUiThread { adManager?.onRunFinished() }
        }

    }
}
