package com.orbitstrike.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.android.gms.ads.*
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlin.math.min
import kotlin.math.pow

interface AdAnalyticsListener {
    fun logEvent(name: String, params: Map<String, Any>)
    fun logAdRevenue(placement: String, format: String, network: String, valueUsd: Double, currency: String)
}

class OrbitAdManager(
    context: Context,
    private val isDebug: Boolean,
    private val analytics: AdAnalyticsListener,
    private var config: AdRemoteConfig = AdRemoteConfig()
) : DefaultLifecycleObserver {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("orbit_ads_prefs", Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var appOpenAd: AppOpenAd? = null
    private var bannerView: AdView? = null

    private var intRetry = 0
    private var rewRetry = 0
    private var openRetry = 0
    private var lastIntAtMs = 0L
    private var bgAtMs = 0L
    private var showingFullScreen = false

    var runsCompleted: Int
        get() = prefs.getInt("runs_completed", 0)
        private set(v) = prefs.edit().putInt("runs_completed", v).apply()

    var isAdsRemoved: Boolean
        get() = prefs.getBoolean("is_ads_removed", false)
        set(v) {
            prefs.edit().putBoolean("is_ads_removed", v).apply()
            if (v) hideBanner()
        }

    private var destroyed = false

    fun destroy() {
        destroyed = true
        ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
        mainHandler.removeCallbacksAndMessages(null)
        bannerView?.destroy()
        bannerView = null
    }

    fun initialize() {
        MobileAds.initialize(appContext) {
            analytics.logEvent("ad_sdk_initialized", mapOf("debug" to isDebug))
            if (!isAdsRemoved) {
                loadInterstitial()
                loadAppOpen()
            }
            loadRewarded()
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun onRunFinished() { runsCompleted += 1 }

    private fun loadInterstitial() {
        if (destroyed) return
        if (isAdsRemoved || interstitialAd != null) return
        InterstitialAd.load(
            appContext, AdUnitIds.interstitial(isDebug), AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad; intRetry = 0
                    ad.setOnPaidEventListener { v -> reportRevenue("gameover_restart", "interstitial", ad.responseInfo, v) }
                }
                override fun onAdFailedToLoad(err: LoadAdError) {
                    interstitialAd = null
                    Log.w("OrbitAds", "Interstitial load failed: ${err.message}")
                    retry(++intRetry) { loadInterstitial() }
                }
            }
        )
    }

    fun maybeShowInterstitial(activity: Activity, placement: String, onDone: (Boolean) -> Unit) {
        val elapsed = (System.currentTimeMillis() - lastIntAtMs) / 1000L
        val allowed = !isAdsRemoved && !showingFullScreen && runsCompleted >= config.graceRuns &&
            (lastIntAtMs == 0L || elapsed >= config.interstitialCapSec) && interstitialAd != null
        if (!allowed) {
            if (interstitialAd == null) loadInterstitial()
            onDone(false)
            return
        }
        val ad = interstitialAd ?: return onDone(false)
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                showingFullScreen = true
                lastIntAtMs = System.currentTimeMillis()
                analytics.logEvent("ad_interstitial_shown", mapOf("placement" to placement))
            }
            override fun onAdDismissedFullScreenContent() {
                showingFullScreen = false; interstitialAd = null; loadInterstitial(); onDone(true)
            }
            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                showingFullScreen = false; interstitialAd = null; loadInterstitial(); onDone(false)
            }
        }
        ad.show(activity)
    }

    private fun loadRewarded() {
        if (destroyed) return
        if (rewardedAd != null) return
        RewardedAd.load(
            appContext, AdUnitIds.rewarded(isDebug), AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad; rewRetry = 0
                    ad.setOnPaidEventListener { v -> reportRevenue("rewarded", "rewarded", ad.responseInfo, v) }
                }
                override fun onAdFailedToLoad(err: LoadAdError) {
                    rewardedAd = null
                    Log.w("OrbitAds", "Rewarded load failed: ${err.message}")
                    retry(++rewRetry) { loadRewarded() }
                }
            }
        )
    }

    fun showRewarded(activity: Activity, placement: String, onEarned: () -> Unit, onCancelled: () -> Unit) {
        val ad = rewardedAd
        if (ad == null || showingFullScreen) {
            loadRewarded(); onCancelled(); return
        }
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() { showingFullScreen = true }
            override fun onAdDismissedFullScreenContent() {
                showingFullScreen = false; rewardedAd = null; loadRewarded()
                if (earned) {
                    // Сброс таймера Interstitial после просмотра Rewarded Video
                    lastIntAtMs = System.currentTimeMillis()
                    analytics.logEvent("rewarded_reset_interstitial", mapOf("placement" to placement))
                } else {
                    onCancelled()
                }
            }
            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                showingFullScreen = false; rewardedAd = null; loadRewarded(); onCancelled()
            }
        }
        ad.show(activity) {
            earned = true
            analytics.logEvent("ad_rewarded_completed", mapOf("placement" to placement))
            onEarned()
        }
    }

    private fun loadAppOpen() {
        if (destroyed) return
        if (isAdsRemoved || appOpenAd != null) return
        AppOpenAd.load(
            appContext, AdUnitIds.appOpen(isDebug), AdRequest.Builder().build(),
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpenAd = ad; openRetry = 0
                    ad.setOnPaidEventListener { v -> reportRevenue("app_open_resume", "app_open", ad.responseInfo, v) }
                }
                override fun onAdFailedToLoad(err: LoadAdError) {
                    appOpenAd = null; retry(++openRetry) { loadAppOpen() }
                }
            }
        )
    }

    override fun onStop(owner: LifecycleOwner) { bgAtMs = System.currentTimeMillis() }

    fun maybeShowAppOpen(activity: Activity) {
        if (isAdsRemoved || showingFullScreen || runsCompleted == 0) return
        val bgSec = (System.currentTimeMillis() - bgAtMs) / 1000L
        if (bgAtMs == 0L || bgSec < config.appOpenMinBgSec) return
        bgAtMs = 0L
        val ad = appOpenAd ?: return loadAppOpen()
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() { showingFullScreen = true }
            override fun onAdDismissedFullScreenContent() { showingFullScreen = false; appOpenAd = null; loadAppOpen() }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { showingFullScreen = false; appOpenAd = null; loadAppOpen() }
        }
        ad.show(activity)
    }

    fun attachBanner(activity: Activity, container: ViewGroup) {
        if (isAdsRemoved || !config.enableBannerInMenu) { container.removeAllViews(); return }
        val adView = AdView(activity).apply {
            adUnitId = AdUnitIds.banner(isDebug)
            val widthDp = (activity.resources.displayMetrics.widthPixels / activity.resources.displayMetrics.density).toInt()
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp))
            setOnPaidEventListener { v -> reportRevenue("hangar_adaptive_bnr", "banner", responseInfo, v) }
        }
        container.removeAllViews()
        container.addView(adView)
        adView.loadAd(AdRequest.Builder().build())
        bannerView = adView
    }

    fun hideBanner() { bannerView?.visibility = View.GONE }
    fun showBanner() { if (!isAdsRemoved && config.enableBannerInMenu) bannerView?.visibility = View.VISIBLE }

    private fun reportRevenue(placement: String, format: String, info: ResponseInfo?, value: AdValue) {
        analytics.logAdRevenue(placement, format, info?.mediationAdapterClassName ?: "unknown", value.valueMicros / 1_000_000.0, value.currencyCode)
    }

    private fun retry(attempt: Int, fn: () -> Unit) {
        if (destroyed) return
        mainHandler.postDelayed(fn, (min(64.0, 2.0.pow(attempt.toDouble())) * 1000L).toLong())
    }
}
