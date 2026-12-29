package com.orbitstrike.ads

import android.app.Activity
import com.google.android.ump.*
import kz.interhost.ads.core.Privacy

object UmpConsentManager : Privacy {
    fun required(a: Activity) = UserMessagingPlatform.getConsentInformation(a).privacyOptionsRequirementStatus ==
        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    override fun request(activity: Activity, onChange: (Boolean) -> Unit) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(AdPrivacy.restricted(activity)).build()
        info.requestConsentInfoUpdate(activity, params, {
            if (!activity.isDestroyed && !activity.isFinishing) {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    onChange(info.canRequestAds())
                }
            } else onChange(false)
        }, { onChange(info.canRequestAds()) })
    }

    override fun options(activity: Activity, onChange: (Boolean) -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            onChange(UserMessagingPlatform.getConsentInformation(activity).canRequestAds())
        }
    }
}
