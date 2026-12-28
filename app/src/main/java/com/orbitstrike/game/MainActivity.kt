package com.orbitstrike.game

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.util.Log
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
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.orbitstrike.ads.AdAnalyticsListener
import com.orbitstrike.ads.OrbitAdManager
import com.orbitstrike.ads.UmpConsentManager

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var bannerContainer: FrameLayout
    private lateinit var adManager: OrbitAdManager

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Full-screen immersive dark UI (including display cutout / notch area)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#03060f"))
        }

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            setBackgroundColor(Color.parseColor("#03060f"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                useWideViewPort = true
                loadWithOverviewMode = true
            }
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(AndroidAdsBridge(), "AndroidAds")
        }

        bannerContainer = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            setBackgroundColor(Color.parseColor("#070e21"))
            visibility = View.VISIBLE
        }

        root.addView(webView)
        root.addView(bannerContainer)
        setContentView(root)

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
        UmpConsentManager.requestConsent(this) {
            runOnUiThread {
                adManager.initialize()
                adManager.attachBanner(this, bannerContainer)
            }
        }

        webView.loadUrl("file:///android_asset/index.html")
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        webView.onResume()
        adManager.maybeShowAppOpen(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onPause() {
        webView.onPause()
        super.onPause()
    }

    inner class AndroidAdsBridge {
        @JavascriptInterface
        fun showRewarded(placement: String) {
            runOnUiThread {
                adManager.showRewarded(
                    activity = this@MainActivity,
                    placement = placement,
                    onEarned = { webView.evaluateJavascript("window.__onAdRewardEarned && window.__onAdRewardEarned();", null) },
                    onCancelled = { webView.evaluateJavascript("window.__onAdRewardCancelled && window.__onAdRewardCancelled();", null) }
                )
            }
        }

        @JavascriptInterface
        fun maybeShowInterstitial(placement: String) {
            runOnUiThread {
                adManager.maybeShowInterstitial(this@MainActivity, placement) {
                    webView.evaluateJavascript("window.__onInterstitialClosed && window.__onInterstitialClosed();", null)
                }
            }
        }

        @JavascriptInterface
        fun maybeShowAppOpen() {
            runOnUiThread { adManager.maybeShowAppOpen(this@MainActivity) }
        }

        @JavascriptInterface
        fun setBannerVisible(visible: Boolean) {
            runOnUiThread {
                if (visible) {
                    bannerContainer.visibility = View.VISIBLE
                    adManager.showBanner()
                } else {
                    adManager.hideBanner()
                    bannerContainer.visibility = View.GONE
                }
            }
        }

        @JavascriptInterface
        fun onRunFinished() {
            runOnUiThread { adManager.onRunFinished() }
        }

        @JavascriptInterface
        fun buyRemoveAds() {
            // TODO: подключить Google Play Billing Library
            runOnUiThread {
                adManager.isAdsRemoved = true
                bannerContainer.visibility = View.GONE
                Log.i("OrbitBilling", "Remove Ads активирован (подключи Play Billing для прода)")
            }
        }
    }
}
