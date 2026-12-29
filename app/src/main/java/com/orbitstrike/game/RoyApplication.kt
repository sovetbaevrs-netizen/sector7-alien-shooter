package com.orbitstrike.game

import android.app.Application
import android.app.ActivityManager
import android.os.Process
import com.orbitstrike.ads.*
import kz.interhost.ads.AdsCenter
import kz.interhost.ads.core.Interhost

class RoyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val process = if (android.os.Build.VERSION.SDK_INT >= 28) Application.getProcessName()
            else getSystemService(ActivityManager::class.java).runningAppProcesses?.firstOrNull { it.pid == Process.myPid() }?.processName
        if (process != null && process != packageName) return
        Interhost.register(GoogleNetwork())
        Interhost.register(YandexNetwork())
        Interhost.consent(UmpConsentManager)
        AdsCenter.start(this)
        Interhost.setPremiumState(getSharedPreferences("orbit_ads_prefs", MODE_PRIVATE).getBoolean("is_ads_removed", false))
    }
}
