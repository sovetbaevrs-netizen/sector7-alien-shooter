package com.orbitstrike.ads

import android.content.Context
import com.google.android.gms.ads.*
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kz.interhost.ads.core.Request

internal class GoogleNetwork : Network("admob") {
    override fun initialize(ctx: Context, done: () -> Unit) {
        MobileAds.initialize(ctx) { done() }
    }

    override fun unit(r: Request): String? {
        val app = r.slot.optJSONObject("app_ids")?.optString(provider).orEmpty()
        if (app.isNotBlank() && app != "ca-app-pub-4389180719495550~9577225546") return null
        if (!r.debug) return r.unit.takeIf { it.matches(Regex("ca-app-pub-4389180719495550/[0-9]{10}")) }
        val demo = when (r.format) {
            NATIVE -> "2247696110"
            INTER -> "1033173712"
            REWARD -> "5224354917"
            OPEN -> "9257395921"
            else -> "9214589741"
        }
        return "ca-app-pub-3940256099942544/$demo"
    }

    override fun request(r: Request, id: String): () -> Unit {
        val a = r.activity
        val events = r.events
        val req = AdRequest.Builder().build()
        fun failed(error: LoadAdError) = events.failed(error.code == AdRequest.ERROR_CODE_NO_FILL)
        val callback = object : FullScreenContentCallback() {
            override fun onAdImpression() = events.event("impression")
            override fun onAdClicked() = events.event("click")
            override fun onAdDismissedFullScreenContent() = events.event("dismissed")
            override fun onAdFailedToShowFullScreenContent(e: AdError) = events.event("load_failed")
        }
        when (r.format) {
            NATIVE -> return googleCard(r, id, req)
            INTER -> InterstitialAd.load(a, id, req, object : InterstitialAdLoadCallback() {
                override fun onAdFailedToLoad(e: LoadAdError) = failed(e)
                override fun onAdLoaded(ad: InterstitialAd) {
                    ad.fullScreenContentCallback = callback
                    events.loaded(Creative({ ad.show(a) }, { ad.fullScreenContentCallback = null }))
                }
            })
            OPEN -> AppOpenAd.load(a, id, req, object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdFailedToLoad(e: LoadAdError) = failed(e)
                override fun onAdLoaded(ad: AppOpenAd) {
                    ad.fullScreenContentCallback = callback
                    events.loaded(Creative({ ad.show(a) }, { ad.fullScreenContentCallback = null }))
                }
            })
            REWARD -> RewardedAd.load(a, id, req, object : RewardedAdLoadCallback() {
                override fun onAdFailedToLoad(e: LoadAdError) = failed(e)
                override fun onAdLoaded(ad: RewardedAd) {
                    ad.fullScreenContentCallback = callback
                    events.loaded(Creative({ ad.show(a) { events.event("reward") } }, { ad.fullScreenContentCallback = null }))
                }
            })
            else -> {
                val view = AdView(a)
                view.adUnitId = id
                view.setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(a, r.widthDp))
                val creative = Creative({ r.attach(view) }, suspendAd = view::pause, resumeAd = view::resume)
                var loaded = false
                view.adListener = object : AdListener() {
                    override fun onAdLoaded() {
                        if (!loaded) { loaded = true; events.loaded(creative) }
                    }
                    override fun onAdImpression() = events.event("impression")
                    override fun onAdClicked() = events.event("click")
                    override fun onAdFailedToLoad(e: LoadAdError) {
                        if (!loaded) failed(e)
                    }
                }
                view.loadAd(req)
                return { r.container?.removeView(view); view.destroy() }
            }
        }
        return {}
    }
}
