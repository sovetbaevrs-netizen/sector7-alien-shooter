package com.orbitstrike.ads

import android.content.Context
import android.os.SystemClock
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import com.google.android.gms.ads.AgeRestrictedTreatment
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.yandex.mobile.ads.common.YandexAds
import kz.interhost.ads.core.Interhost
import java.util.Locale

internal object AdPrivacy {
    // Old releases stored the same value for a minor and an unspecified answer.
    fun restricted(ctx: Context): Boolean {
        val prefs = ctx.getSharedPreferences("orbit_ads_prefs", Context.MODE_PRIVATE)
        return prefs.contains("adult") && !prefs.getBoolean("adult", false)
    }

    fun configure(ctx: Context) {
        val limited = restricted(ctx)
        val google = MobileAds.getRequestConfiguration().toBuilder()
            .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
        if (limited) google.setAgeRestrictedTreatment(AgeRestrictedTreatment.CHILD)
        MobileAds.setRequestConfiguration(google.build())
        YandexAds.setAgeRestricted(limited)
        YandexAds.setUserConsent(false)
    }
}

class OrbitAdManager(
    private val host: AppCompatActivity,
    private val banner: FrameLayout,
    private val script: (String) -> Unit
) {
    private val prefs = host.getSharedPreferences("orbit_ads_prefs", Context.MODE_PRIVATE)
    private val resumed get() = host.lifecycle.currentState == Lifecycle.State.RESUMED &&
        !host.isDestroyed && !host.isFinishing
    private var base = false
    private var records = false
    private var policyApplied = false
    private var stopped = 0L
    private val runs get() = prefs.getInt("runs_completed", 0)
    private val retry = Runnable { refresh() }

    fun start() {
        Interhost.onConfigChanged = { banner.post { refresh() } }
        banner.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r-l != oldR-oldL && r>l) {
                clearInline()
                banner.post { refresh() }
            }
        }
    }

    private fun clearInline() {
        Interhost.unbind(HOME)
        Interhost.unbind(FEED)
    }

    fun menu(visible: Boolean, showRecords: Boolean) {
        base = visible
        records = visible && showRecords
        if (!base) {
            clearInline()
            Interhost.unbind(OPEN)
        }
        refresh()
    }

    private fun applyPolicy() {
        policyApplied = true
        AdPrivacy.configure(host)
        // Network availability is separate from consent to personal data processing.
        Interhost.setPolicy(true, true, false, Locale.getDefault().country)
        Interhost.requestConsent(host)
    }

    fun refresh() {
        banner.removeCallbacks(retry)
        if (!resumed) return
        if (base && Interhost.enabled() && !policyApplied) applyPolicy()
        if (base && banner.width>0 && Interhost.enabled()) {
            val height = host.resources.configuration.screenHeightDp
            val card = records && height >= 750 && Interhost.available(FEED,NATIVE)
            if (card) {
                Interhost.unbind(HOME)
                if (!Interhost.bound(FEED)) Interhost.loadNative(host, banner, FEED)
            } else {
                Interhost.unbind(FEED)
                if (height >= 600 && !Interhost.bound(HOME) && Interhost.available(HOME,BANNER))
                    Interhost.bindBanner(host, banner, HOME)
            }
            if (runs >= 2 && !Interhost.bound(OPEN) && Interhost.available(OPEN,OPEN))
                Interhost.prepareOpen(host)
        }
        if (runs >= 1 && !Interhost.bound(INTER) && Interhost.available(INTER,INTER))
            Interhost.prepareInterstitial(host)
        val required = policyApplied && UmpConsentManager.required(host)
        val enabled = Interhost.available(REWARD,REWARD)
        script("window.setAdOptions?.($required,$enabled)")
        if (base && Interhost.enabled()) banner.postDelayed(retry,60_000L)
    }

    fun completed() {
        prefs.edit().putInt("runs_completed", runs + 1).apply()
    }

    fun interstitial(source: String) {
        if (runs < 2 || source !in setOf("gameover","victory") || !resumed) {
            script("window.__onInterstitialClosed?.()")
            return
        }
        Interhost.present(host, INTER, INTER) { script("window.__onInterstitialClosed?.()") }
    }

    fun reward() {
        Interhost.present(host, REWARD, REWARD) { earned ->
            script(if (earned) "window.__onAdRewardEarned?.()" else "window.__onAdRewardCancelled?.()")
        }
    }

    fun stopped() { stopped = SystemClock.elapsedRealtime() }

    fun resumed() {
        val background = stopped
        stopped = 0L
        if (base && runs >= 2 && background > 0 &&
            SystemClock.elapsedRealtime() - background >= 60_000) Interhost.resumeOpen()
        refresh()
    }

    fun destroy() {
        banner.removeCallbacks(retry)
        Interhost.onConfigChanged = null
        clearInline()
        Interhost.unbind(OPEN)
        Interhost.unbind(INTER)
    }
}
