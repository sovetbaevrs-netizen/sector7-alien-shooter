package com.orbitstrike.ads

data class AdRemoteConfig(
    val interstitialCapSec: Long = 45L,
    val graceRuns: Int = 2,
    val appOpenMinBgSec: Long = 30L,
    val enableBannerInMenu: Boolean = true
)

object AdUnitIds {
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
