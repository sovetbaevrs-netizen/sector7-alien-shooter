package com.orbitstrike.ads

import android.app.AlertDialog
import android.content.Context
import android.os.SystemClock
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import com.orbitstrike.game.BuildConfig
import com.yandex.mobile.ads.common.YandexAds
import kz.interhost.ads.core.Interhost
import java.util.Locale

class OrbitAdManager(
    private val host: AppCompatActivity,
    private val banner: FrameLayout,
    private val script: (String) -> Unit
) {
    private val prefs = host.getSharedPreferences("orbit_ads_prefs", Context.MODE_PRIVATE)
    private val resumed get() = host.lifecycle.currentState == Lifecycle.State.RESUMED &&
        !host.isDestroyed && !host.isFinishing
    private var base = false
    private var locale = "ru"
    private var requesting = false
    private var policyApplied = false
    private var popup: AlertDialog? = null
    private var stopped = 0L
    private val runs get() = prefs.getInt("runs_completed", 0)

    fun start() {
        Interhost.onConfigChanged = { banner.post { refresh() } }
        banner.addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r-l != oldR-oldL && r>l) {
                Interhost.unbind(BANNER)
                banner.post { refresh() }
            }
        }
    }

    fun menu(visible: Boolean, lang: String) {
        locale = lang
        base = visible
        if (!base) {
            Interhost.unbind(BANNER)
            Interhost.unbind(OPEN)
        } else refresh()
    }

    private fun applyPolicy() {
        policyApplied = true
        val adult = prefs.getBoolean("adult", false)
        val yandex = adult && prefs.getBoolean("yandex", false)
        Interhost.setPolicy(adult, yandex, false, Locale.getDefault().country)
        if (adult && Interhost.enabled()) {
            Interhost.requestConsent(host)
            requesting = true
        }
    }

    fun refresh() {
        if (!resumed) return
        if (base && Interhost.enabled()) {
            if (!prefs.contains("adult")) {
                if (popup == null) privacy(locale)
                return
            }
            if (!policyApplied) applyPolicy()
            if (banner.width > 0 && host.resources.configuration.screenHeightDp >= 600 &&
                !Interhost.bound(BANNER) && Interhost.placement(BANNER, BANNER)) {
                Interhost.bindBanner(host, banner, BANNER)
            }
            if (runs >= 2 && !Interhost.bound(OPEN) && Interhost.placement(OPEN, OPEN))
                Interhost.prepareOpen(host)
        }
        val required = requesting && UmpConsentManager.required(host)
        val enabled = prefs.getBoolean("adult",false) && Interhost.placement(REWARD,REWARD)
        script("window.setAdOptions?.($required,$enabled)")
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
        if (base && popup == null && runs >= 2 && background > 0 &&
            SystemClock.elapsedRealtime() - background >= 60_000) Interhost.resumeOpen()
        refresh()
    }

    fun privacy(lang: String) {
        if (!resumed || popup?.isShowing == true) return
        fun t(ru: String, kk: String, en: String) = when(lang) { "ru" -> ru; "kk" -> kk; else -> en }
        fun save(adult: Boolean, yandex: Boolean) {
            if (!yandex && prefs.getBoolean("yandex", false)) YandexAds.setUserConsent(false)
            prefs.edit().putBoolean("adult", adult).putBoolean("yandex", yandex).apply()
            applyPolicy()
            banner.post { refresh() }
        }
        val prompt = t("Возрастная группа", "Жас тобы", "Age group")
        val choices = arrayOf(t("До 18 лет","18 жасқа дейін","Under 18"), "18+", t("Не указывать","Көрсетпеу","Prefer not to say"))
        val builder = AlertDialog.Builder(host).setTitle(prompt)
        if (BuildConfig.DEBUG) builder.setTitle(prompt + "\n" + Interhost.reasons())
        popup = builder.setItems(choices) { _, index ->
            if (index != 1) save(false, false)
            else popup = AlertDialog.Builder(host)
                .setTitle(t("Реклама Яндекса","Яндекс жарнамасы","Yandex ads"))
                .setMessage(t("Разрешить Яндексу обрабатывать данные устройства для показа рекламы? Выбор можно изменить в настройках.",
                    "Жарнама көрсету үшін Яндекске құрылғы деректерін өңдеуге рұқсат бересіз бе? Таңдауды баптаулардан өзгерте аласыз.",
                    "Allow Yandex to process device data to show ads? You can change this in Settings."))
                .setPositiveButton(t("Разрешить","Рұқсат ету","Allow")) { _, _ -> save(true,true) }
                .setNegativeButton(t("Отказаться","Бас тарту","Decline")) { _, _ -> save(true,false) }
                .setOnCancelListener { save(true,false) }.show()
        }.setOnCancelListener { save(false,false) }.show()
    }

    fun destroy() {
        Interhost.onConfigChanged = null
        Interhost.unbind(BANNER)
        Interhost.unbind(OPEN)
        popup?.dismiss()
    }
}
