# ORBIT STRIKE — Production `AdManager.kt` (Android / Kotlin)

Готовая архитектура монетизации для реальной сборки в Android Studio, полностью повторяющая логику из [orbit_strike_shooter.html](file:///home/antigravity/.gemini/jetski/brain/v1/default/jetski_remote_agents_3p_devbox/86852f28-afa4-4f5d-9346-4a3b77066a56/orbit_strike_shooter.html). Поддерживает **Казахстан / СНГ** (Yandex Ads + AdMob) и глобальный рынок **Tier-1** (через медиацию AppLovin MAX / AdMob).

---

## 1. Gradle зависимости (`app/build.gradle.kts`)

```kotlin
dependencies {
    // Google Mobile Ads (AdMob + UMP consent)
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.1.0")

    // Lifecycle для App Open Ad (отслеживание возврата из фона)
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")

    // Хранилище для флага Remove Ads и счётчика забегов
    implementation("androidx.core:core-ktx:1.15.0")

    // Опционально для СНГ / Казахстана (медиация Yandex Ads):
    // implementation("com.yandex.android:mobileads:7.9.0")
    // implementation("com.yandex.ads.mediation:mobileads-google:23.6.0.0")
}
```

---

## 2. `AndroidManifest.xml`

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <application>
        <!-- Тестовый App ID AdMob! Перед релизом замени на свой -->
        <meta-data
            android:name="com.google.android.gms.ads.APPLICATION_ID"
            android:value="ca-app-pub-3940256099942544~3347511713" />
    </application>
</manifest>
```

---

## 3. `AdConfig.kt` (тестовые и боевые ID + Remote Config)

```kotlin
package com.orbitstrike.ads

data class AdRemoteConfig(
    val interstitialCapSec: Long = 45L,
    val graceRuns: Int = 2,
    val appOpenMinBgSec: Long = 30L,
    val enableBannerInMenu: Boolean = true
)

object AdUnitIds {
    // Debug: официальные тестовые ID Google. Release: замени на свои из AdMob / MAX.
    fun interstitial(isDebug: Boolean): String = if (isDebug) {
        "ca-app-pub-3940256099942544/1033173712"
    } else {
        "YOUR_PROD_INTERSTITIAL_ID"
    }

    fun rewarded(isDebug: Boolean): String = if (isDebug) {
        "ca-app-pub-3940256099942544/5224354917"
    } else {
        "YOUR_PROD_REWARDED_ID"
    }

    fun appOpen(isDebug: Boolean): String = if (isDebug) {
        "ca-app-pub-3940256099942544/9257395921"
    } else {
        "YOUR_PROD_APP_OPEN_ID"
    }

    fun banner(isDebug: Boolean): String = if (isDebug) {
        "ca-app-pub-3940256099942544/9214589741"
    } else {
        "YOUR_PROD_BANNER_ID"
    }
}
```

---

## 4. `AdManager.kt` (ядро монетизации)

Включает:
- **Onboarding Grace Period** (0 Interstitial в первые `graceRuns` забегов),
- **Frequency Cap** (кулдаун `interstitialCapSec` секунд),
- **Rewarded Reset** (после просмотра Rewarded Video таймер Interstitial сбрасывается),
- **Строгая выдача награды** только в `OnUserEarnedRewardListener`,
- **Exponential Backoff** при ошибках загрузки,
- **ILRD** (Impression-Level Revenue Data) через `setOnPaidEventListener`,
- **App Open Ad** только при возврате из фона после паузы `>= 30с` и не на первом холодном запуске,
- **Remove Ads IAP** (отключает Interstitial, Banner и App Open, оставляя Rewarded).

```kotlin
package com.orbitstrike.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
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
    fun logAdRevenue(
        placement: String,
        format: String,
        network: String,
        valueUsd: Double,
        currency: String
    )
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

    private var intRetryAttempt = 0
    private var rewRetryAttempt = 0
    private var openRetryAttempt = 0

    private var lastInterstitialAtMs: Long = 0L
    private var backgroundedAtMs: Long = 0L
    private var isShowingFullScreenAd = false

    var runsCompleted: Int
        get() = prefs.getInt("runs_completed", 0)
        private set(value) = prefs.edit().putInt("runs_completed", value).apply()

    var isAdsRemoved: Boolean
        get() = prefs.getBoolean("is_ads_removed", false)
        set(value) {
            prefs.edit().putBoolean("is_ads_removed", value).apply()
            if (value) hideBanner()
        }

    fun initialize() {
        MobileAds.initialize(appContext) {
            analytics.logEvent("ad_sdk_initialized", mapOf("debug" to isDebug))
            preloadAll()
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun updateRemoteConfig(newConfig: AdRemoteConfig) {
        config = newConfig
    }

    fun onRunFinished() {
        runsCompleted += 1
    }

    private fun preloadAll() {
        if (!isAdsRemoved) {
            loadInterstitial()
            loadAppOpen()
        }
        loadRewarded()
    }

    // -------------------------------------------------------------------------
    // INTERSTITIAL
    // -------------------------------------------------------------------------
    private fun loadInterstitial() {
        if (isAdsRemoved || interstitialAd != null) return
        val request = AdRequest.Builder().build()
        InterstitialAd.load(
            appContext,
            AdUnitIds.interstitial(isDebug),
            request,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    intRetryAttempt = 0
                    ad.setOnPaidEventListener { adValue ->
                        reportRevenue("gameover_restart", "interstitial", ad.responseInfo, adValue)
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    analytics.logEvent("ad_failed_to_load", mapOf("format" to "interstitial", "code" to error.code))
                    scheduleRetry(++intRetryAttempt) { loadInterstitial() }
                }
            }
        )
    }

    fun canShowInterstitial(): Pair<Boolean, String> {
        if (isAdsRemoved) return false to "iap_ads_removed"
        if (isShowingFullScreenAd) return false to "already_showing"
        if (runsCompleted < config.graceRuns) return false to "grace_period ($runsCompleted/${config.graceRuns})"
        val elapsedSec = (System.currentTimeMillis() - lastInterstitialAtMs) / 1000L
        if (lastInterstitialAtMs > 0 && elapsedSec < config.interstitialCapSec) {
            return false to "cooldown (${config.interstitialCapSec - elapsedSec}s)"
        }
        if (interstitialAd == null) return false to "not_loaded"
        return true to "ready"
    }

    fun maybeShowInterstitial(activity: Activity, placement: String = "gameover_restart", onDone: (Boolean) -> Unit) {
        val (allowed, reason) = canShowInterstitial()
        if (!allowed) {
            analytics.logEvent("ad_interstitial_skipped", mapOf("placement" to placement, "reason" to reason))
            if (reason == "not_loaded") loadInterstitial()
            onDone(false)
            return
        }
        val ad = interstitialAd ?: run {
            onDone(false)
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullScreenAd = true
                lastInterstitialAtMs = System.currentTimeMillis()
                analytics.logEvent("ad_interstitial_shown", mapOf("placement" to placement))
            }

            override fun onAdDismissedFullScreenContent() {
                isShowingFullScreenAd = false
                interstitialAd = null
                loadInterstitial()
                onDone(true)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                isShowingFullScreenAd = false
                interstitialAd = null
                loadInterstitial()
                onDone(false)
            }
        }
        ad.show(activity)
    }

    // -------------------------------------------------------------------------
    // REWARDED VIDEO
    // -------------------------------------------------------------------------
    private fun loadRewarded() {
        if (rewardedAd != null) return
        val request = AdRequest.Builder().build()
        RewardedAd.load(
            appContext,
            AdUnitIds.rewarded(isDebug),
            request,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    rewRetryAttempt = 0
                    ad.setOnPaidEventListener { adValue ->
                        reportRevenue("rewarded", "rewarded", ad.responseInfo, adValue)
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    analytics.logEvent("ad_failed_to_load", mapOf("format" to "rewarded", "code" to error.code))
                    scheduleRetry(++rewRetryAttempt) { loadRewarded() }
                }
            }
        )
    }

    fun isRewardedReady(): Boolean = rewardedAd != null

    fun showRewarded(
        activity: Activity,
        placement: String,
        onEarned: () -> Unit,
        onClosed: () -> Unit = {},
        onUnavailable: () -> Unit = {}
    ) {
        val ad = rewardedAd
        if (ad == null || isShowingFullScreenAd) {
            analytics.logEvent("ad_rewarded_unavailable", mapOf("placement" to placement))
            loadRewarded()
            onUnavailable()
            return
        }
        var rewardEarned = false
        analytics.logEvent("ad_rewarded_started", mapOf("placement" to placement))

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullScreenAd = true
            }

            override fun onAdDismissedFullScreenContent() {
                isShowingFullScreenAd = false
                rewardedAd = null
                loadRewarded()
                if (rewardEarned) {
                    // Ключевое правило удержания: сброс таймера Interstitial после Rewarded!
                    lastInterstitialAtMs = System.currentTimeMillis()
                    analytics.logEvent("rewarded_reset_interstitial", mapOf("placement" to placement))
                }
                onClosed()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                isShowingFullScreenAd = false
                rewardedAd = null
                loadRewarded()
                onClosed()
            }
        }

        ad.show(activity) {
            // Строго здесь выдаём награду!
            rewardEarned = true
            analytics.logEvent("ad_rewarded_completed", mapOf("placement" to placement))
            onEarned()
        }
    }

    // -------------------------------------------------------------------------
    // APP OPEN AD (при возврате из фона >= 30с)
    // -------------------------------------------------------------------------
    private fun loadAppOpen() {
        if (isAdsRemoved || appOpenAd != null) return
        val request = AdRequest.Builder().build()
        AppOpenAd.load(
            appContext,
            AdUnitIds.appOpen(isDebug),
            request,
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpenAd = ad
                    openRetryAttempt = 0
                    ad.setOnPaidEventListener { adValue ->
                        reportRevenue("app_open_resume", "app_open", ad.responseInfo, adValue)
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpenAd = null
                    scheduleRetry(++openRetryAttempt) { loadAppOpen() }
                }
            }
        )
    }

    override fun onStop(owner: LifecycleOwner) {
        backgroundedAtMs = System.currentTimeMillis()
    }

    fun maybeShowAppOpen(activity: Activity) {
        if (isAdsRemoved || isShowingFullScreenAd || runsCompleted == 0) return
        val bgElapsedSec = (System.currentTimeMillis() - backgroundedAtMs) / 1000L
        if (backgroundedAtMs == 0L || bgElapsedSec < config.appOpenMinBgSec) return
        val ad = appOpenAd ?: run {
            loadAppOpen()
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                isShowingFullScreenAd = true
                analytics.logEvent("app_open_shown", mapOf("bg_sec" to bgElapsedSec))
            }

            override fun onAdDismissedFullScreenContent() {
                isShowingFullScreenAd = false
                appOpenAd = null
                loadAppOpen()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                isShowingFullScreenAd = false
                appOpenAd = null
                loadAppOpen()
            }
        }
        ad.show(activity)
    }

    // -------------------------------------------------------------------------
    // ADAPTIVE BANNER (только в меню/ангаре!)
    // -------------------------------------------------------------------------
    fun attachAdaptiveBanner(activity: Activity, container: ViewGroup) {
        if (isAdsRemoved || !config.enableBannerInMenu) {
            container.removeAllViews()
            return
        }
        val adView = AdView(activity).apply {
            adUnitId = AdUnitIds.banner(isDebug)
            val widthDp = (activity.resources.displayMetrics.widthPixels /
                activity.resources.displayMetrics.density).toInt()
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp))
            setOnPaidEventListener { adValue ->
                reportRevenue("hangar_adaptive_bnr", "banner", responseInfo, adValue)
            }
        }
        container.removeAllViews()
        container.addView(adView)
        adView.loadAd(AdRequest.Builder().build())
        bannerView = adView
    }

    fun hideBanner() {
        bannerView?.visibility = android.view.View.GONE
    }

    fun showBanner() {
        if (!isAdsRemoved && config.enableBannerInMenu) {
            bannerView?.visibility = android.view.View.VISIBLE
        }
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------
    private fun reportRevenue(
        placement: String,
        format: String,
        responseInfo: ResponseInfo?,
        adValue: AdValue
    ) {
        val valueUsd = adValue.valueMicros / 1_000_000.0
        val network = responseInfo?.mediationAdapterClassName ?: "unknown"
        analytics.logAdRevenue(placement, format, network, valueUsd, adValue.currencyCode)
    }

    private fun scheduleRetry(attempt: Int, action: () -> Unit) {
        val delayMs = (min(64.0, 2.0.pow(attempt.toDouble())) * 1000L).toLong()
        mainHandler.postDelayed(action, delayMs)
    }
}
```

---

## 5. Чек-лист перед релизом в Google Play

1. **`app-ads.txt`** — разместить в корне сайта разработчика (обязательно для высокого fill rate и eCPM).
2. **Privacy Policy** — ссылка в консоли Google Play и внутри меню игры.
3. **Google UMP (GDPR/CCPA)** — показать форму согласия для пользователей из ЕС/UK до вызова `MobileAds.initialize()`.
4. **Тестовые устройства** — в debug-сборке использовать только тестовые ID (`AdUnitIds`) и добавить свои устройства в `RequestConfiguration.setTestDeviceIds(...)`, чтобы избежать бана.
5. **Firebase Remote Config** — вынести `interstitialCapSec`, `graceRuns` и `appOpenMinBgSec` для A/B-тестов без обновления APK.
6. **Для Казахстана / СНГ** — подключить **Yandex Mobile Ads** как медиационный источник к AdMob/AppLovin MAX: это заметно поднимает eCPM и Fill Rate на русскоязычной и локальной аудитории.
