package com.orbitstrike.game

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

class PushWorker(private val ctx: Context, params: WorkerParameters) : Worker(ctx,params) {
    private val prefs = Push.prefs(ctx)
    private fun body() = JSONObject().put("app_id",Push.ID).put("package_name",Push.PACKAGE)
    private fun tokenBody(token: String) = body().put("fcm_token",token)
    private fun post(action:String, data: JSONObject): JSONObject {
        // The production endpoint authenticates the installation before adding the server key.
        val endpoint = if (BuildConfig.DEBUG) "api/v1/push/mobile/" else "roy7/push/"
        val connection = URL("https://ads.24test.kz/$endpoint$action").openConnection() as HttpsURLConnection
        try {
            connection.apply {
                requestMethod="POST"
                instanceFollowRedirects=false
                connectTimeout=8000
                readTimeout=10000
                doOutput=true
                setRequestProperty("Content-Type","application/json")
                if (BuildConfig.DEBUG) setRequestProperty("X-App-Key",requireNotNull(PushStore.read(ctx,"testKey")))
                else {
                    val token = Tasks.await(FirebaseAppCheck.getInstance().getAppCheckToken(false),25,TimeUnit.SECONDS)
                    setRequestProperty("X-Firebase-AppCheck",token.token)
                }
                outputStream.use { it.write(data.toString().toByteArray()) }
            }
            val status=connection.responseCode
            if (status>=500 || status==408 || status==429) throw IOException()
            // Never replace identifiers on a registration conflict.
            require(status==200)
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            require(response.getBoolean("ok"))
            return response
        } finally { connection.disconnect() }
    }

    // The mobile API still requires the FCM registration token for refresh and opt-out.
    @Suppress("DEPRECATION")
    private fun synchronize() {
        post("config",body().put("known_version",0))
        val old = PushStore.read(ctx,"token")
        val pending = PushStore.read(ctx,"pendingToken")
        if (!Push.requested(ctx)) {
            listOfNotNull(old,pending).distinct().forEach { post("unregister",tokenBody(it)) }
            Tasks.await(FirebaseMessaging.getInstance().deleteToken(),30,TimeUnit.SECONDS)
            check(prefs.edit().remove("token").remove("pendingToken").remove("last").putBoolean("registered",false).commit())
            return
        }
        val installation = prefs.getString("installation",null) ?: UUID.randomUUID().toString().also {
            check(prefs.edit().putString("installation",it).commit())
        }
        val token=Tasks.await(FirebaseMessaging.getInstance().token,30,TimeUnit.SECONDS)
        if (!Push.requested(ctx) || isStopped) return
        val data=tokenBody(token).put("installation_id",installation).put("platform","android")
            .put("app_version",BuildConfig.VERSION_NAME).put("language",prefs.getString("language","ru"))
            .put("timezone",java.util.TimeZone.getDefault().id)
            .put("marketing_opt_in",false).put("opt_in",true).put("categories",JSONArray().put("updates"))
        PushStore.put(ctx,"pendingToken",token)
        if (old!=null && old!=token) post("refresh",data.put("old_fcm_token",old))
        else post("register",data)
        PushStore.put(ctx,"token",token)
        check(prefs.edit().remove("pendingToken").commit())
        val status=post("status",tokenBody(token)).let { it.optJSONObject("data") ?: it }
        require(status.optBoolean("registered") && status.optBoolean("enabled"))
        prefs.edit().putBoolean("registered",true).putInt("syncedVersion",BuildConfig.VERSION_CODE).putLong("last",System.currentTimeMillis()).apply()
    }

    override fun doWork(): Result {
        if (!Push.supported(ctx)) return Result.success()
        return try {
            synchronize()
            prefs.edit().putString("state",if(Push.requested(ctx))"on" else "off").apply()
            Result.success()
        } catch (e: Exception) {
            val transient=e is IOException || e is java.util.concurrent.TimeoutException ||
                e is java.util.concurrent.ExecutionException
            val retry=transient && (runAttemptCount<5 || !Push.requested(ctx))
            prefs.edit().putString("state",if(retry)"pending" else "pushError").apply()
            if (retry) Result.retry() else Result.failure()
        }
    }
}
