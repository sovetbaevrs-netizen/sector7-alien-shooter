package com.orbitstrike.ads

import android.app.Activity
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Запрашивает согласие пользователя (GDPR / CCPA) через Google UMP
 * перед инициализацией MobileAds SDK.
 */
object UmpConsentManager {
    fun requestConsent(activity: Activity, onComplete: () -> Unit) {
        val params = ConsentRequestParameters.Builder().build()
        val consentInfo: ConsentInformation = UserMessagingPlatform.getConsentInformation(activity)
        consentInfo.requestConsentInfoUpdate(
            activity,
            params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    if (consentInfo.canRequestAds()) onComplete()
                }
            },
            {
                // При ошибке сети не блокируем запуск игры
                if (consentInfo.canRequestAds()) onComplete()
            }
        )
    }
}
