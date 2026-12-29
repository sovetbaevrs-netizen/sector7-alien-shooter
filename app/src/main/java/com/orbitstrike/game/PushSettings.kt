package com.orbitstrike.game

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import java.util.concurrent.TimeUnit

internal object Push {
    const val ID = PushPolicy.ID
    const val PACKAGE = PushPolicy.PACKAGE
    const val CHANNEL = "updates"
    fun prefs(ctx: Context) = ctx.getSharedPreferences("roy_push", Context.MODE_PRIVATE)
    fun supported(ctx: Context) = PushPolicy.supported(
        ctx.packageName, BuildConfig.ROY7_PUSH_APP_KEY.isNotEmpty(), FirebaseApp.getApps(ctx).isNotEmpty()
    )
    fun allowed(ctx: Context): Boolean {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 26 ||
            ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
    fun requested(ctx: Context) = prefs(ctx).getBoolean("wanted", true) && allowed(ctx)
    fun queue(ctx: Context, force: Boolean = false) {
        if (!supported(ctx)) return
        val p = prefs(ctx)
        val active = requested(ctx)
        if (!active && !p.contains("token") && !p.contains("pendingToken")) return
        val now = System.currentTimeMillis()
        if (!force && active && p.getInt("syncedVersion",0)==BuildConfig.VERSION_CODE &&
            now - p.getLong("last",0L) in 0..900_000L) return
        val job = OneTimeWorkRequestBuilder<PushWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
        val policy = if (force) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(ctx).enqueueUniqueWork("roy-push-$PACKAGE-$ID",policy,job)
    }
}

class PushSettings(
    private val host: MainActivity, private val js: (String) -> Unit, private val askPermission: () -> Unit
) {
    private val prefs = Push.prefs(host)
    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, field ->
        if (field == "state" || field == "wanted") sendState()
    }
    fun close() = prefs.unregisterOnSharedPreferenceChangeListener(listener)
    private fun sendState() {
        val state = when {
            !Push.supported(host) -> "hidden"
            !prefs.getBoolean("wanted",true) -> "off"
            !Push.allowed(host) -> "off"
            else -> prefs.getString("state","pending")
        }
        js("window.pushState?.('$state')")
    }
    fun display(language: String) {
        prefs.edit().putString("language",language).apply()
        sendState()
    }
    fun resume() {
        if (!Push.supported(host)) return
        // Discard a manually entered 2.1.0 test credential, preserving installation and opt-out.
        if (prefs.contains("testKey")) prefs.edit().remove("testKey").apply()
        prefs.registerOnSharedPreferenceChangeListener(listener)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(Push.CHANNEL,"ROY 7 · Updates",NotificationManager.IMPORTANCE_DEFAULT)
            host.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        Push.queue(host)
        sendState()
    }
    fun onFirstMenu() {
        if (!Push.supported(host) || host.lifecycle.currentState != Lifecycle.State.RESUMED) return
        if (Build.VERSION.SDK_INT < 33) return
        val granted = host.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (PushPolicy.shouldAsk(Build.VERSION.SDK_INT, granted, prefs.getBoolean("asked", false),
                prefs.getBoolean("wanted", true))) {
            prefs.edit().putBoolean("asked",true).apply()
            askPermission()
        } else if (granted && !prefs.contains("asked")) {
            prefs.edit().putBoolean("asked",true).apply()
        }
    }
    fun onPermission(granted: Boolean) {
        prefs.edit().putBoolean("asked",true).putBoolean("wanted",granted).putString("state","pending").apply()
        if (!granted) FirebaseMessaging.getInstance().isAutoInitEnabled = false
        Push.queue(host,true)
        sendState()
    }
    private fun enable() {
        if (Build.VERSION.SDK_INT>=33 && host.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED &&
            (!prefs.getBoolean("asked",false) ||
                host.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS))) {
            prefs.edit().putBoolean("asked",true).apply()
            askPermission()
        }
        else if (!Push.allowed(host)) {
            prefs.edit().putBoolean("wanted",true).apply()
            host.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:"+host.packageName)))
        } else onPermission(true)
    }
    fun toggle(language: String) {
        prefs.edit().putString("language",language).apply()
        if (!Push.supported(host) || host.lifecycle.currentState!=Lifecycle.State.RESUMED) return
        if (Push.requested(host)) onPermission(false) else enable()
    }
}
