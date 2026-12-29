package com.orbitstrike.ads

import android.content.Context
import com.yandex.mobile.ads.appopenad.*
import com.yandex.mobile.ads.banner.*
import com.yandex.mobile.ads.common.*
import com.yandex.mobile.ads.interstitial.*
import com.yandex.mobile.ads.rewarded.*
import kz.interhost.ads.core.Events
import kz.interhost.ads.core.Request

internal class YandexNetwork : Network("yandex") {
    override fun initialize(ctx: Context, done: () -> Unit) {
        YandexAds.setLocationTracking(false)
        YandexAds.setAppAdAnalyticsReporting(false)
        YandexAds.initialize(ctx) { done() }
    }

    override fun unit(r: Request): String? {
        if (!r.debug) return r.unit.takeIf { it.matches(Regex("R-M-[0-9]+-[0-9]+")) }
        return when (r.format) {
            NATIVE -> "demo-native-app-yandex"
            INTER -> "demo-interstitial-yandex"
            REWARD -> "demo-rewarded-yandex"
            OPEN -> "demo-appopenad-yandex"
            else -> "demo-banner-yandex"
        }
    }

    private class Listener(val events: Events) : InterstitialAdEventListener,
        AppOpenAdEventListener, RewardedAdEventListener {
        override fun onAdShown() = Unit
        override fun onAdFailedToShow(error: AdError) = events.event("load_failed")
        override fun onAdDismissed() = events.event("dismissed")
        override fun onAdClicked() = events.event("click")
        override fun onAdImpression(data: ImpressionData?) = events.event("impression")
        override fun onRewarded(reward: Reward) = events.event("reward")
    }

    override fun request(r: Request, id: String): () -> Unit {
        val a = r.activity
        val events = r.events
        val req = AdRequest.Builder(id).build()
        val listener = Listener(events)
        when (r.format) {
            NATIVE -> return yandexCard(r, req)
            INTER -> {
                val loader = InterstitialAdLoader(a)
                loader.loadAd(req, object : InterstitialAdLoadListener {
                    override fun onAdFailedToLoad(error: AdRequestError) = events.failed()
                    override fun onAdLoaded(ad: InterstitialAd) {
                        ad.setAdEventListener(listener)
                        events.loaded(Creative({ ad.show(a) }, { ad.setAdEventListener(null) }))
                    }
                })
                return loader::cancelLoading
            }
            REWARD -> {
                val loader = RewardedAdLoader(a)
                loader.loadAd(req, object : RewardedAdLoadListener {
                    override fun onAdFailedToLoad(error: AdRequestError) = events.failed()
                    override fun onAdLoaded(ad: RewardedAd) {
                        ad.setAdEventListener(listener)
                        events.loaded(Creative({ ad.show(a) }, { ad.setAdEventListener(null) }))
                    }
                })
                return loader::cancelLoading
            }
            OPEN -> {
                val loader = AppOpenAdLoader(a)
                loader.loadAd(req, object : AppOpenAdLoadListener {
                    override fun onAdFailedToLoad(error: AdRequestError) = events.failed()
                    override fun onAdLoaded(ad: AppOpenAd) {
                        ad.setAdEventListener(listener)
                        events.loaded(Creative({ ad.show(a) }, { ad.setAdEventListener(null) }))
                    }
                })
                return loader::cancelLoading
            }
            else -> {
                val view = BannerAdView(a)
                view.setAdSize(BannerAdSize.sticky(a, r.widthDp))
                val creative = Creative({ r.attach(view) })
                var loaded = false
                view.setBannerAdEventListener(object : BannerAdEventListener {
                    override fun onAdLoaded() {
                        if (!loaded) { loaded = true; events.loaded(creative) }
                    }
                    override fun onAdFailedToLoad(error: AdRequestError) {
                        if (!loaded) events.failed()
                    }
                    override fun onAdClicked() = events.event("click")
                    override fun onImpression(data: ImpressionData?) = events.event("impression")
                })
                view.loadAd(req)
                return { view.setBannerAdEventListener(null); r.container?.removeView(view); view.destroy() }
            }
        }
    }
}
