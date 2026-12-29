package com.orbitstrike.game

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import java.util.concurrent.TimeUnit

internal object Push {
    const val ID = 17
    const val PACKAGE = "com.orbitstrike.game"
    const val CHANNEL = "updates"
    fun prefs(ctx: Context) = ctx.getSharedPreferences("roy_push", Context.MODE_PRIVATE)
    fun supported(ctx: Context) = ctx.packageName == PACKAGE && FirebaseApp.getApps(ctx).isNotEmpty()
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
        if (BuildConfig.DEBUG && !p.contains("testKey")) return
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
    private var lang = "ru"
    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, field ->
        if (field == "state" || field == "wanted" || field == "testKey") sendState()
    }
    fun close() = prefs.unregisterOnSharedPreferenceChangeListener(listener)
    private fun text(ru:String, kk:String, en:String) = when(lang) { "ru" -> ru; "kk" -> kk; else -> en }
    private fun sendState() {
        val state = when {
            !Push.supported(host) -> "hidden"
            !prefs.getBoolean("wanted",true) -> "off"
            BuildConfig.DEBUG && !prefs.contains("testKey") -> "pushKey"
            !Push.allowed(host) -> "off"
            else -> prefs.getString("state","pending")
        }
        js("window.pushState?.('$state')")
    }
    fun display(language: String) {
        lang = language
        prefs.edit().putString("language",language).apply()
        sendState()
    }
    fun resume() {
        if (!Push.supported(host)) return
        prefs.registerOnSharedPreferenceChangeListener(listener)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(Push.CHANNEL,"ROY 7 · Updates",NotificationManager.IMPORTANCE_DEFAULT)
            host.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        Push.queue(host)
        sendState()
    }
    fun onPermission(granted: Boolean) {
        prefs.edit().putBoolean("wanted",granted).putString("state","pending").apply()
        if (!granted) FirebaseMessaging.getInstance().isAutoInitEnabled = false
        Push.queue(host,true)
        sendState()
    }
    private fun enable() {
        if (Build.VERSION.SDK_INT>=33 && host.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) askPermission()
        else if (!Push.allowed(host)) {
            prefs.edit().putBoolean("wanted",true).apply()
            host.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:"+host.packageName)))
        } else onPermission(true)
    }
    fun toggle(language: String) {
        lang = language
        prefs.edit().putString("language",language).apply()
        if (!Push.supported(host) || host.lifecycle.currentState!=Lifecycle.State.RESUMED) return
        if (BuildConfig.DEBUG && (!prefs.contains("testKey") || prefs.getString("state","")=="pushError")) {
            val input=EditText(host).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                if (Build.VERSION.SDK_INT>=26) importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
                hint = "X-App-Key"
            }
            val dialog=AlertDialog.Builder(host)
                .setTitle(text("Частный тест Push","Push жеке сынағы","Private Push test"))
                .setView(input)
                .setPositiveButton("OK",null)
                .setNegativeButton(android.R.string.cancel,null)
                .setNeutralButton(text("Выключить","Өшіру","Turn off")) { _,_->onPermission(false) }
                .create()
            dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val key=input.text.toString().trim()
                if (!key.matches(Regex("[a-fA-F0-9]{64}"))) { input.error="X-App-Key"; return@setOnClickListener }
                runCatching { PushStore.put(host,"testKey",key) }.onSuccess {
                    input.text.clear()
                    dialog.dismiss()
                    enable()
                }.onFailure { input.error=text("Ключ не сохранён","Кілт сақталмады","Key not saved") }
            }
        } else if (Push.requested(host)) onPermission(false) else enable()
    }
}
