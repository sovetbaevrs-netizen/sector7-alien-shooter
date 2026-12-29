package com.orbitstrike.game

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class RoyMessaging : FirebaseMessagingService() {
    override fun onRegistered(installationId: String) {
        // Ads Center expects an FCM token. Never submit the installation ID as a token.
        if (Push.supported(this) && Push.requested(this)) Push.queue(this)
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        if (Push.supported(this) && Push.requested(this)) Push.queue(this,true)
    }
    @SuppressLint("MissingPermission")
    override fun onMessageReceived(message: RemoteMessage) {
        if (!Push.supported(this) || !Push.requested(this)) return
        if (message.data["category"]?.let { it!="updates" }==true) return
        val body = message.notification?.body ?: message.data["body"] ?: return
        val title = message.notification?.title ?: message.data["title"] ?: "ROY 7"
        val launch = Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(this,0,launch,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this,Push.CHANNEL)
            .setSmallIcon(R.drawable.seven).setContentTitle(title.take(120)).setContentText(body.take(500))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(2000)))
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build()
        val updatePage = "https://play.google.com/store/apps/details?id=" + Push.PACKAGE
        if (message.data["click_url"] == updatePage) {
            kz.interhost.ads.core.Interhost.pushAction(message.data,setOf("play.google.com"))?.let {
                notification.actions = arrayOf(it)
            }
        }
        NotificationManagerCompat.from(this).notify((message.messageId ?: body).hashCode(),notification)
    }
}
