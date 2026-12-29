package kz.interhost.ads.analytics

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.UUID
import java.text.SimpleDateFormat
import java.util.*
import javax.net.ssl.HttpsURLConnection

class Metrics(ctx: Context) {
    private val store=ctx.getSharedPreferences("ih_metrics",Context.MODE_PRIVATE)
    private val counters=JSONObject(store.getString("counts","{}")!!)
    @Synchronized fun count(slot:String, provider:String, event:String, version:Long, variant:String) {
        val day=SimpleDateFormat("yyyy-MM-dd",Locale.US).apply { timeZone=TimeZone.getTimeZone("UTC") }.format(Date())
        val key=listOf(slot,provider,event,version,variant,day).joinToString("|")
        if (counters.length()>=100 && !counters.has(key)) return
        counters.put(key,(counters.optInt(key)+1).coerceAtMost(10000))
        store.edit().putString("counts",counters.toString()).apply()
    }
    private fun batch():String? = synchronized(this) {
        store.getString("pending",null)?.let { return it }
        if(counters.length()==0) return null
        val events=JSONArray()
        for(k in counters.keys().asSequence().toList()) {
            val (slot,net,event,version,variant)=k.split('|')
            events.put(JSONObject().put("placement",slot).put("provider",net).put("type",event)
                .put("app_version",version).put("sdk_version","1.0.0").put("variant",variant)
                .put("day",k.substringAfterLast('|')).put("count",counters.remove(k)))
        }
        val data=JSONObject().put("events",events).toString()
        store.edit().putString("pending",data).putString("request",UUID.randomUUID().toString()).putString("counts","{}").commit()
        data
    }
    fun flush(url:String) {
        val payload=batch()?:return
        val c=URL(url).openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects=false
            c.connectTimeout=4000;c.readTimeout=5000
            c.requestMethod="POST";c.doOutput=true
            c.setRequestProperty("Idempotency-Key",store.getString("request",""))
            c.setRequestProperty("Content-Type","application/json")
            c.outputStream.use { it.write(payload.toByteArray()) }
            if(c.responseCode in listOf(200,400,404,409,422)) store.edit().remove("pending").remove("request").commit()
        } finally { c.disconnect() }
    }
}
