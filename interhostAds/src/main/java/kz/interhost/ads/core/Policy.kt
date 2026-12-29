package kz.interhost.ads.core

import org.json.JSONObject
import com.google.crypto.tink.subtle.Ed25519Verify
import java.security.MessageDigest

object Policy {
    fun eligible(policyReady:Boolean,premium:Boolean,consent:Boolean,foreground:Boolean,expiresAt:Long,now:Long)=
        policyReady&&!premium&&consent&&foreground&&expiresAt>now

    fun canPresent(busy:Boolean,shows:Int,last:Long,nowMs:Long,limits:JSONObject):Boolean {
        val cap=limits.optInt("max_per_session",3).coerceIn(1,3)
        val interval=limits.optLong("min_interval_seconds",180).coerceIn(180L,86400L)
        return !busy&&shows<cap&&nowMs-last>=interval*1000L
    }
    fun verify(raw:String,keys:Map<String,ByteArray>,app:String,pkg:String,revision:Long,
               time:Long,now:Long,decode:(String)->ByteArray):JSONObject {
        require(raw.length<=196608)
        val env=JSONObject(raw)
        val keyId=env.getString("key_id")
        val bytes=decode(env.getString("payload"))
        Ed25519Verify(requireNotNull(keys[keyId])).verify(decode(env.getString("signature")),bytes)
        val p=JSONObject(String(bytes,Charsets.UTF_8))
        val issued=p.getLong("issued_at")
        val ttl=p.getLong("ttl_seconds")
        require(p.getInt("schema")==1 && p.getString("app_key")==app && p.getString("package_name")==pkg)
        require(p.getString("key_id")==keyId && p.getLong("revision")>=maxOf(1L,revision))
        require(issued>=time && issued<=now+60 && ttl in 1..900 && p.getLong("expires_at")==issued+ttl && now<issued+ttl)
        require(p.getBoolean("enabled").not() || !p.getBoolean("child_directed"))
        val slots=p.optJSONObject("placements")
        if(slots==null)require(p.getJSONArray("placements").length()==0)
        else for(k in slots.keys()){
            val slot=slots.getJSONObject(k)
            require(k.matches(Regex("[a-z0-9_-]{1,64}")))
            if (!slot.optBoolean("enabled",true)||slot.optString("mode")=="off") continue
            require(slot.getString("mode") in listOf("admob","yandex","house","split","fallback"))
            if(slot.getString("mode")=="split")weighted(slot.getJSONObject("weights"),0)
            if(slot.optString("mode")=="fallback")require(slot.getJSONArray("fallback").length()<=2)
        }
        return p
    }
    fun bucket(seed:String,key:String):Int {
        val bytes=MessageDigest.getInstance("SHA-256").digest("$seed/$key".toByteArray())
        return ((bytes[0].toInt() and 255)*256+(bytes[1].toInt() and 255))%100
    }
    fun weighted(weights:JSONObject,bucket:Int):String {
        require(bucket in 0..99)
        var sum=0
        var selected=""
        for(net in weights.keys().asSequence().sorted()){
            val value=weights.get(net) as? Int ?: error("Invalid weight")
            require(value in 0..100 && net in setOf("admob","yandex"))
            sum+=value
            if(bucket<sum && selected.isEmpty())selected=net
        }
        require(sum==100 && selected.isNotEmpty())
        return selected
    }
    fun matches(slot:JSONObject,country:String,version:Long):Boolean {
        val policy=slot.optJSONObject("policy")?:JSONObject()
        if(version !in policy.optLong("min_version",0)..policy.optLong("max_version",Long.MAX_VALUE))return false
        val rules=slot.optJSONArray("rules")?:return !slot.has("rules")
        return rules.length()==0 || (0 until rules.length()).any { i->
            val r=rules.getJSONObject(i)
            val codes=r.getJSONArray("countries")
            version in r.getLong("min")..r.getLong("max") && (codes.length()==0 || (0 until codes.length()).any {codes.getString(it)==country})
        }
    }
    fun routes(slot:JSONObject,seed:String,key:String,now:Long):Pair<List<String>,String>{
        if (!slot.optBoolean("enabled",true)||slot.optString("mode")=="off")return emptyList<String>() to ""
        val tests=slot.optJSONArray("experiments")?:org.json.JSONArray()
        for(i in 0 until tests.length()){
            val e=tests.getJSONObject(i)
            if(now !in e.getLong("start") until e.getLong("end"))continue
            val v=e.getJSONObject("variants")
            val id=e.getLong("id")
            val variant=if(bucket(seed,"experiment/$id")<v.getInt("percent_b"))"B" else "A"
            return listOf(weighted(v.getJSONObject(variant),bucket(seed,key))) to "${id}_$variant"
        }
        val mode=slot.getString("mode")
        val paths=when(mode){
            "split"->{
                val pilot=slot.optJSONObject("pilot")
                val test=!slot.optBoolean("alternate") && pilot!=null && bucket(seed,"control/"+pilot.optLong("test"))>=10
                val weights=if(test)pilot.getJSONObject("weights") else slot.getJSONObject("weights")
                listOf(weighted(weights,bucket(seed,key)))
            }
            "fallback"->{
                val f=slot.getJSONArray("fallback")
                listOf(slot.getString("primary"))+(0 until f.length()).map{f.getString(it)}
            }
            else->listOf(mode)
        }
        return paths.distinct().take(3) to ""
    }
}
class Attempt {
    private var phase=0
    private var paid=false
    fun complete(success:Boolean):Boolean {
        if(phase!=0)return false
        phase=if(success)1 else 2
        return true
    }
    fun reward():Boolean {
        if(phase!=1||paid)return false
        paid=true;return true
    }
    fun close(){phase=2}
}
