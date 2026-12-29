package kz.interhost.ads.core

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.*
import android.util.Base64
import android.view.ViewGroup
import androidx.lifecycle.*
import kz.interhost.ads.analytics.Metrics
import java.lang.ref.WeakReference
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

interface Ad {
    fun show()
    fun pause() {}
    fun resume() {}
    fun destroy()
}
interface Events {
    fun loaded(ad:Ad)
    fun failed(noFill:Boolean=false)
    fun event(type:String)
    fun valid():Boolean
}
data class Request(val activity:Activity,val container:ViewGroup?,val format:String,val unit:String,
                   val slot:JSONObject,val debug:Boolean,val events:Events,val rewardReference:String?=null)
interface Adapter {
    val provider:String
    val formats:Set<String>
    fun load(request:Request):()->Unit
}
interface Privacy {
    fun request(activity:Activity,onChange:(Boolean)->Unit)
    fun options(activity:Activity,onChange:(Boolean)->Unit)
}
fun interface RewardCallback { fun earned() }

object Interhost {
    private val main=Handler(Looper.getMainLooper())
    private val io=Executors.newSingleThreadExecutor()
    private lateinit var app:Application
    private lateinit var key:String
    private lateinit var base:String
    private lateinit var metrics:Metrics
    private val prefs get()=app.getSharedPreferences("ih_$key",Context.MODE_PRIVATE)
    private val adapters=mutableMapOf<String,Adapter>()
    private val keys=mutableMapOf<String,ByteArray>()
    private var privacy:Privacy?=null
    private var policyReady=false
    private var premium=true
    private var google=false
    private var consentGeneration=0L
    private var yandex=false
    private var house=false
    private var country=""
    private var config:JSONObject?=null
    private var status="not_initialized"
    private var version=0L
    private var debug=false
    private lateinit var seed:String
    private var full=false
    private var startedAt=0L
    private val actions=mutableMapOf<String,Int>()
    private var shows=0
    private var last=-86400000L
    private val running=mutableMapOf<String,Session>()
    private val now get()=System.currentTimeMillis()/1000
    private fun ui(){check(Looper.myLooper()==Looper.getMainLooper())}
    @JvmStatic fun register(adapter:Adapter){ui();check(!::app.isInitialized);adapters[adapter.provider]=adapter}
    @JvmStatic fun pin(id:String,publicKey:String){
        ui();check(!::app.isInitialized)
        keys[id]=Base64.decode(publicKey,Base64.DEFAULT).also {require(it.size==32)}
    }
    @JvmStatic fun consent(manager:Privacy){ui();privacy=manager}
    @JvmStatic fun initialize(application:Application,appKey:String,configUrl:String){
        ui()
        if(::app.isInitialized){check(key==appKey);return}
        require(appKey.matches(Regex("[a-z0-9_-]{2,64}")))
        require(URL(configUrl).let{it.protocol=="https"&&it.userInfo==null&&it.query==null&&it.ref==null})
        startedAt=SystemClock.elapsedRealtime()
        key=appKey;app=application;base=configUrl.trimEnd('/')+"/apps/$key/"
        metrics=Metrics(app)
        val info=app.packageManager.getPackageInfo(app.packageName,0)
        version=if(Build.VERSION.SDK_INT>=28)info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        debug=(app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)!=0
        seed=prefs.getString("bucket",null)?:UUID.randomUUID().toString().also{prefs.edit().putString("bucket",it).apply()}
        registerControls()
        status="loading"
        refresh()
    }
    private var front=WeakReference<Activity>(null)
    private var prompt=WeakReference<android.app.AlertDialog>(null)
    private var shown=""
    @Volatile private var opted=false
    private val pulse=object:Runnable {
        override fun run(){
            if(!opted || front.get()==null)return
            sendUsage("")
            main.postDelayed(this,180000L)
        }
    }
    /** Call with true only when analytics is allowed for this installation. */
    @JvmStatic fun analyticsConsent(enabled:Boolean){
        ui()
        if(opted==enabled)return
        opted=enabled
        main.removeCallbacks(pulse)
        if(!enabled){
            prefs.edit().remove("usage").remove("usageSince").apply()
            return
        }
        if(!prefs.contains("usage"))prefs.edit().putString("usage",UUID.randomUUID().toString().replace("-","")).putLong("usageSince",System.currentTimeMillis()).apply()
        if(Build.VERSION.SDK_INT>=30)io.execute {
            runCatching {
                val last=prefs.getLong("usageSince",System.currentTimeMillis())
                val ex=app.getSystemService(android.app.ActivityManager::class.java).getHistoricalProcessExitReasons(null,0,1).firstOrNull()
                if(ex!=null && ex.timestamp>last){
                    val why=when(ex.reason){
                        android.app.ApplicationExitInfo.REASON_CRASH -> "crash"
                        android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "native"
                        android.app.ApplicationExitInfo.REASON_ANR -> "anr"
                        else -> ""
                    }
                    if(why.isNotEmpty())sendUsage(why)
                    prefs.edit().putLong("usageSince",ex.timestamp).apply()
                }
            }
        }
        main.post(pulse)
    }
    @JvmStatic fun reportError(){ui();if(opted)sendUsage("error")}
    private fun sendUsage(reason:String){
        if(!opted)return
        val install=prefs.getString("usage",null)?:return
        io.execute {
            if(!opted||prefs.getString("usage",null)!=install)return@execute
            runCatching {
                val c=URL(base+"activity").openConnection() as HttpsURLConnection
                try{
                    c.connectTimeout=5000;c.readTimeout=5000;c.instanceFollowRedirects=false
                    c.requestMethod="POST";c.doOutput=true
                    c.setRequestProperty("Content-Type","application/json")
                    c.setRequestProperty("Idempotency-Key",UUID.randomUUID().toString())
                    val json=JSONObject().put("installation",install).put("version",version.toString()).put("failure",reason)
                    c.outputStream.use{it.write(json.toString().toByteArray())}
                    c.responseCode
                }finally{c.disconnect()}
            }
        }
    }
    private fun controls():JSONObject?=config?.takeIf{it.optLong("expires_at")>now}?.optJSONObject("controls")
    @JvmStatic fun feature(key:String,fallback:Boolean):Boolean {
        ui();return controls()?.optJSONObject("features")?.optBoolean(key,fallback)?:fallback
    }
    @JvmStatic fun homeUrl(fallback:String,allowedHosts:Set<String>):String {
        ui();val value=controls()?.optString("home")?:return fallback
        return runCatching{val u=java.net.URI(value);if(u.scheme=="https"&&u.userInfo==null&&u.host in allowedHosts)value else fallback}.getOrDefault(fallback)
    }
    @JvmStatic fun pushAction(data:Map<String,String>,allowedHosts:Set<String>):android.app.Notification.Action? {
        val label=data["action_label"]?.take(32)?:return null
        val url=data["click_url"]?:return null
        val u=runCatching{java.net.URI(url)}.getOrNull()?:return null
        if(u.scheme!="https"||u.userInfo!=null||u.host !in allowedHosts)return null
        val intent=android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url))
        val pi=android.app.PendingIntent.getActivity(app,url.hashCode(),intent,android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        return android.app.Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(app,android.R.drawable.ic_menu_view),label,pi).build()
    }
    private fun checkControls(){
        val a=front.get()?:return
        if(a.isFinishing||a.isDestroyed)return
        val c=controls()
        val down=c?.optBoolean("maintenance")==true
        val force=version<(c?.optLong("min_version")?:0L)
        val suggest=version<(c?.optLong("suggest_version")?:0L)
        val tag=c?.optLong("revision").toString()
        if(!down&&!force&&!suggest){prompt.get()?.dismiss();return}
        if(prompt.get()?.isShowing==true && shown==tag)return
        prompt.get()?.dismiss()
        if(!down&&!force&&shown==tag)return
        shown=tag
        val lang=java.util.Locale.getDefault().language
        fun text(ru:String,kk:String,en:String)=when(lang){"ru"->ru;"kk"->kk;else->en}
        val quit=text("Закрыть","Жабу","Close")
        val title=if(down)text("Технические работы","Техникалық жұмыстар","Maintenance") else text("Доступно обновление","Жаңарту қолжетімді","Update available")
        val dlg=android.app.AlertDialog.Builder(a).setTitle(title).setCancelable(!force&&!down)
        c?.optString("message")?.takeIf{it.isNotBlank()}?.let{dlg.setMessage(it)}
        if(!down)dlg.setPositiveButton(text("Обновить","Жаңарту","Update")){_,_->
            runCatching{a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://play.google.com/store/apps/details?id="+app.packageName)))}
            if(force)a.finishAffinity()
        }
        dlg.setNegativeButton(if(force||down)quit else text("Позже","Кейін","Later")){_,_->if(force||down)a.finishAffinity()}
        prompt=WeakReference(dlg.show().apply { setOwnerActivity(a) })
    }
    private fun registerControls(){
        app.registerActivityLifecycleCallbacks(object:Application.ActivityLifecycleCallbacks{
            override fun onActivityResumed(a:Activity){
                if(a.packageName!=app.packageName||a.javaClass.name.startsWith("com.google.android.gms.")||a.javaClass.name.startsWith("com.yandex.mobile.ads."))return
                front=WeakReference(a)
                main.removeCallbacks(pulse)
                if(opted)main.postDelayed(pulse,1000L)
                checkControls()
            }
            override fun onActivityPaused(a:Activity){if(front.get()===a){front.clear();main.removeCallbacks(pulse)}}
            override fun onActivityDestroyed(a:Activity){
                if(prompt.get()?.ownerActivity===a)prompt.clear()
            }
            override fun onActivityStarted(a:Activity){}
            override fun onActivityStopped(a:Activity){}
            override fun onActivityCreated(a:Activity,b:Bundle?){}
            override fun onActivitySaveInstanceState(a:Activity,b:Bundle){}
        })
    }
    private fun verify(wire:String)=Policy.verify(wire,keys,key,if(debug)"com.orbitstrike.game" else app.packageName,prefs.getLong("revision",0),prefs.getLong("issued",0),now){Base64.decode(it,Base64.DEFAULT)}
    var onConfigChanged:(()->Unit)?=null
    fun enabled()=active()
    fun placement(key:String,format:String):Boolean {
        if(!active())return false
        val slot=config?.optJSONObject("placements")?.optJSONObject(key)?:return false
        val type=slot.optString("format")
        return (type==format||format=="banner"&&type=="adaptive_banner") &&
            slot.optBoolean("enabled",true)&&slot.optString("mode")!="off"&&
            runCatching { Policy.matches(slot,country,version) }.getOrDefault(false)
    }
    fun available(key:String,format:String):Boolean {
        if(!placement(key,format))return false
        val slot=config?.optJSONObject("placements")?.optJSONObject(key)?:return false
        return runCatching { Policy.routes(slot,seed,key,now).first.any { net ->
            allowed(net) && adapters[net]?.formats?.contains(slot.optString("format"))==true
        } }.getOrDefault(false)
    }
    fun reasons():String {
        val data=config?.optJSONObject("placements")
        val details=data?.keys()?.asSequence()?.take(12)?.map { k ->
            val slot=data.getJSONObject(k)
            val mode=slot.optString("mode")
            val route=runCatching {Policy.routes(slot,seed,k,now).first.joinToString()}.getOrDefault("invalid")
            val reason=when{
                !active()->"disabled"
                !policyReady->"policy"
                premium->"premium"
                route.isBlank()->"off"
                !allowed(route.substringBefore(","))->"consent"
                else->"eligible"
            }
            "$k $mode ${slot.optJSONObject("weights")?:""} $route $reason"
        }?.joinToString("\n").orEmpty()
        return diagnostics()+"\n"+details
    }
    private fun applyConfig(p:JSONObject){
        val changed=p.getLong("revision")!=config?.optLong("revision")||
            p.opt("placements")?.toString()!=config?.opt("placements").toString()||
            p.optBoolean("enabled")!=config?.optBoolean("enabled")
        if(changed)cancelAll()
        config=p;checkControls();status=if(p.getBoolean("enabled"))"ready" else "disabled"
        onConfigChanged?.invoke()
        main.postDelayed({ if(config===p && now>=p.getLong("expires_at")){status="expired";cancelAll();checkControls();onConfigChanged?.invoke()} },(p.getLong("expires_at")-now+1)*1000L)
    }
    private fun refresh(){
        io.execute {
            val cached=prefs.getString("wire",null)
            val old=cached?.let {runCatching{verify(it)}.getOrNull()}
            if(old!=null)main.post {if(config==null)applyConfig(old)}
            runCatching {
                val caps=adapters.keys.joinToString(",")
                val c=URL(base+"config?version=$version&sdk=1.1.0&capabilities="+caps.ifEmpty{"none"}).openConnection() as HttpsURLConnection
                try{
                    c.instanceFollowRedirects=false;c.connectTimeout=5000;c.readTimeout=6000
                    if(old!=null)c.setRequestProperty("If-None-Match",prefs.getString("etag",""))
                    if(c.responseCode==304){require(old!=null && old.getLong("expires_at")>now);return@runCatching}
                    require(c.responseCode==200 && c.contentLength<=196608)
                    val wire=c.inputStream.bufferedReader().use { reader->
                        val buffer=CharArray(4096);val s=StringBuilder()
                        while(true){val n=reader.read(buffer);if(n<0)break;s.append(buffer,0,n);require(s.length<=196608)}
                        s.toString()
                    }
                    val p=verify(wire)
                    check(prefs.edit().putString("wire",wire).putString("etag",c.getHeaderField("ETag"))
                        .putLong("revision",p.getLong("revision")).putLong("issued",p.getLong("issued_at")).commit())
                    main.post{applyConfig(p)}
                } finally {c.disconnect()}
            }.onFailure {main.post{
                status=if(old==null)"config_error" else "offline_cache"
                if(policyReady&&!premium)config?.optJSONObject("placements")?.let{slots->
                    val slot=slots.keys().asSequence().firstOrNull()
                    if(slot!=null){
                        val net=slots.getJSONObject(slot).optJSONObject("units")?.keys()?.asSequence()?.firstOrNull()?:"house"
                        if(opted&&allowed(net))metrics.count(slot,net,"config_error",version,"")
                    }
                }
            }}
            if(opted)runCatching {metrics.flush(base+"telemetry")}
            main.postDelayed({refresh()},300000L)
        }
    }
    private fun cancelAll(){running.values.toList().filterNot{it.fullscreen&&it.showing}.forEach{it.close()}}
    @JvmStatic fun setPremiumState(value:Boolean){ui();premium=value;if(value)cancelAll()}
    @JvmStatic fun setPolicy(ready:Boolean,yandexAllowed:Boolean,houseConsent:Boolean,countryCode:String){
        ui();cancelAll();consentGeneration++;policyReady=ready;yandex=policyReady&&yandexAllowed;house=policyReady&&houseConsent
        if(!policyReady)google=false
        country=countryCode.takeIf{it.matches(Regex("[A-Z]{2}"))}?:""
    }
    @JvmStatic fun requestConsent(activity:Activity){ui();google=false;cancelAll();val generation=++consentGeneration
        if(policyReady&&!premium)privacy?.request(activity){if(generation==consentGeneration){google=policyReady&&it;onConfigChanged?.invoke()}}}
    @JvmStatic fun showPrivacyOptions(activity:Activity){ui();google=false;cancelAll();val generation=++consentGeneration
        if(policyReady)privacy?.options(activity){if(generation==consentGeneration){google=policyReady&&it;onConfigChanged?.invoke()}}}
    @JvmStatic fun frequency():JSONObject {
        ui()
        return JSONObject(if(active())config?.optJSONObject("frequency")?.toString()?:"{}" else "{}")
    }
    @JvmStatic fun rewardEnabled(feature:String):Boolean {
        ui()
        if(!active()||!policyReady||premium)return false
        val features=config?.optJSONArray("bonus")?:return false
        return (0 until features.length()).any{features.optString(it)==feature}
    }
    private fun dayCount(group:String):Int =
        if(prefs.getLong("day_$group",-1L)==(now+18000L)/86400L)prefs.getInt("count_$group",0) else 0
    private fun recordShow(group:String){
        prefs.edit().putLong("day_$group",(now+18000L)/86400L).putInt("count_$group",dayCount(group)+1).apply()
    }
    @JvmStatic fun diagnostics():String{ui();return "$status / revision="+(config?.optLong("revision")?:0)+" / active="+running.size}
    @JvmStatic fun bindBanner(owner:LifecycleOwner,container:ViewGroup,placement:String){
        start(owner,container,placement,setOf("banner","adaptive_banner","collapsible"),null)
    }
    @JvmStatic fun loadNative(owner:LifecycleOwner,container:ViewGroup,placement:String){
        start(owner,container,placement,setOf("native"),null)
    }
    @JvmStatic fun showInterstitial(activity:Activity,placement:String){start(activity as? LifecycleOwner,null,placement,setOf("interstitial"),null)}

    @JvmStatic fun showRewarded(activity:Activity,placement:String,callback:RewardCallback){
        start(activity as? LifecycleOwner,null,placement,setOf("rewarded","rewarded_interstitial"),callback)
    }
    @JvmStatic fun unbind(placement:String){ui();running[placement]?.takeUnless{it.showing&&it.fullscreen}?.close()}
    private fun allowed(net:String)=policyReady&&!premium&&when(net){"admob"->google;"yandex"->yandex;"house"->house;else->false}
    private fun active()=config?.let{it.getBoolean("enabled")&&!it.getBoolean("child_directed")&&it.getLong("expires_at")>now}==true
    @JvmStatic fun showVerifiedRewarded(activity:Activity,placement:String,reference:String,completed:RewardCallback){
        require(reference.matches(Regex("[A-Za-z0-9_-]{16,128}")))
        start(activity as? LifecycleOwner,null,placement,setOf("rewarded","rewarded_interstitial"),completed,reference)
    }
    // Always release the caller on skip, load failure, timeout, cancellation or dismissal.
    fun present(activity:Activity,key:String,format:String,done:(Boolean)->Unit) {
        var earned=false
        var completed=false
        val finish={ if(!completed){completed=true;done(earned)} }
        if(format !in setOf("app_open","interstitial","rewarded"))return finish()
        val listener=if(format=="rewarded") RewardCallback {earned=true} else null
        if(!start(activity as? LifecycleOwner,null,key,setOf(format),listener,finished=finish))finish()
    }
    fun prepareInterstitial(activity:Activity){
        start(activity as? LifecycleOwner,null,"interstitial",setOf("interstitial"),null,preload=true)
    }
    fun prepareOpen(activity:Activity){
        start(activity as? LifecycleOwner,null,"app_open",setOf("app_open"),null,preload=true)
    }
    fun resumeOpen(){
        val session=running["app_open"]?:return
        val ad=session.ad?:return
        if(session.showing||!session.preload)return
        val limits=session.slot.optJSONObject("limits")?:JSONObject()
        val cap=config?.optJSONObject("fullscreen")?:JSONObject()
        val clock=SystemClock.elapsedRealtime()
        if(!active()||!allowed(session.loadedNetwork)||!session.attemptActive()||
            !Policy.canPresent(full,shows,last,clock,limits)||!Policy.canPresent(full,shows,last,clock,cap)||
            session.owner.get()?.lifecycle?.currentState!=Lifecycle.State.RESUMED)return
        full=true
        session.showing=true
        runCatching{ad.show()}.onFailure{session.close()}
    }
    fun bound(key:String):Boolean {
        val session=running[key]?:return false
        if(session.preload && !session.showing && session.ad!=null && !session.attemptActive()){
            session.close()
            return false
        }
        return true
    }
    private fun start(owner:LifecycleOwner?,box:ViewGroup?,k:String,formats:Set<String>,reward:RewardCallback?,reference:String?=null,finished:(()->Unit)?=null,preload:Boolean=false):Boolean {
        ui()
        if(!policyReady||premium||!active()||owner==null)return false
        val prepared=running[k]
        if(prepared!=null && (preload||k!="interstitial"||!prepared.preload||prepared.showing))return false
        val activity=owner as? Activity ?: box?.context as? Activity ?: return false
        if(!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)||activity.isFinishing||activity.isDestroyed)return false
        if(box!=null&&(!box.isShown||!box.isAttachedToWindow||box.width<=0||box.childCount!=0))return false
        val slot=config?.optJSONObject("placements")?.optJSONObject(k)?:return false
        val format=slot.optString("format")
        if(format !in formats||!placement(k,format))return false
        val limits=slot.optJSONObject("limits")?:JSONObject()
        if(box==null){
            val global=config?.optJSONObject("fullscreen")?:JSONObject()
            val clock=SystemClock.elapsedRealtime()
            if(!Policy.canPresent(full,shows,last,clock,limits)||!Policy.canPresent(full,shows,last,clock,global))return false
        }
        val f=config?.optJSONObject("frequency")
        if(f!=null&&format=="interstitial"&&!preload){
            if(SystemClock.elapsedRealtime()-startedAt<f.optInt("delay",0)*1000L||dayCount("interstitial")>=f.optInt("daily",50))return false
            val steps=(actions[k]?:0)+1
            actions[k]=steps
            if(steps<f.optInt("actions",1))return false
        }
        if(f!=null&&format.startsWith("rewarded")&&dayCount("rewarded")>=f.optInt("videos",50))return false
        if(prepared!=null){
            val readyAd=prepared.ad?:return false
            if(prepared.owner.get()!==owner||!allowed(prepared.loadedNetwork)||!prepared.attemptActive())return false
            prepared.finished=finished
            full=true
            prepared.showing=true
            runCatching { readyAd.show() }.onFailure { prepared.close() }
            return true
        }
        val (route,variant)=runCatching{Policy.routes(slot,seed,k,now)}.getOrNull()?:return false
        val alternate=slot.optBoolean("alternate")&&slot.optString("mode")=="split"&&variant.isEmpty()&&
            slot.optJSONObject("weights")?.optInt("admob")==50&&slot.optJSONObject("weights")?.optInt("yandex")==50
        val paths=if(alternate){
            val next=prefs.getInt("alternate_$k",0).coerceIn(0,1)
            prefs.edit().putInt("alternate_$k",1-next).apply()
            listOf(listOf("admob","yandex")[next])
        } else route
        val available=paths.filter {net->
            val supported=adapters[net]?.formats?.contains(format)==true
            if(opted&&supported&&!allowed(net))metrics.count(k,net,"consent_blocked",version,variant)
            supported&&allowed(net)&&(reference==null||net=="admob")
        }
        if(available.isEmpty())return false
        if(box==null&&!preload)full=true
        val session=Session(WeakReference(activity),WeakReference(owner),WeakReference(box),box==null,k,slot,format,reward,available,variant,reference,finished,preload)
        running[k]=session
        owner.lifecycle.addObserver(session)
        session.begin(0)
        return true
    }
    private class Session(val activity:WeakReference<Activity>,val owner:WeakReference<LifecycleOwner>,
        val box:WeakReference<ViewGroup?>,val fullscreen:Boolean,val k:String,val slot:JSONObject,val format:String,
        val reward:RewardCallback?,val route:List<String>,val variant:String,val reference:String?,var finished:(()->Unit)?,val preload:Boolean):DefaultLifecycleObserver {
        var attempt=Attempt()
        var ad:Ad?=null
        var cancel:(()->Unit)?=null
        var showing=false
        var loadedNetwork=""
        var loadedAt=0L
        fun attemptActive() = !closed && SystemClock.elapsedRealtime()-loadedAt in 0L..3_300_000L
        var pendingTimeout:Runnable?=null
        private val detach=object:android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v:android.view.View){}
            override fun onViewDetachedFromWindow(v:android.view.View)=close()
        }
        init { box.get()?.addOnAttachStateChangeListener(detach) }
        var closed=false
        var impressed=false
        fun close(){
            if(closed)return
            closed=true;attempt.close();pendingTimeout?.let{main.removeCallbacks(it)};pendingTimeout=null
            box.get()?.removeOnAttachStateChangeListener(detach)
            owner.get()?.lifecycle?.removeObserver(this)
            running.remove(k)
            if(fullscreen&&(!preload||showing))full=false
            runCatching{cancel?.invoke()};cancel=null
            runCatching{ad?.destroy()};ad=null
            finished?.invoke()
        }
        override fun onDestroy(owner:LifecycleOwner)=close()
        override fun onPause(owner:LifecycleOwner){if(!showing&&!(preload&&ad!=null))close() else ad?.pause()}
        override fun onResume(owner:LifecycleOwner){if(active()||fullscreen&&showing)ad?.resume() else close()}
        fun begin(index:Int){
            if(closed)return
            val a=activity.get()
            if(a==null||index>=route.size||a.isDestroyed||a.isFinishing){close();return}
            val net=route[index]
            val current=Attempt();attempt=current
            val listener=object:Events {
                fun count(type:String){if(opted)metrics.count(k,net,type,version,variant)}
                override fun valid()=!closed&&current===attempt&&active()&&
                    Policy.eligible(policyReady,premium,allowed(net),
                        owner.get()?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED)==true,
                        config?.optLong("expires_at")?:0,now)&&
                    (fullscreen||box.get()?.isShown==true)
                fun fail(type:String){
                    if(closed||current!==attempt||!current.complete(false))return
                    pendingTimeout?.let{main.removeCallbacks(it)};pendingTimeout=null
                    count(type);cancel?.invoke();cancel=null
                    if(index+1<route.size&&format!="app_open"&&format!="interstitial")main.postDelayed({begin(index+1)},500L*(index+1))
                    else close()
                }
                override fun failed(noFill:Boolean)=fail(if(noFill)"no_fill" else "load_failed")
                override fun loaded(ad:Ad){
                    if(!valid()||!current.complete(true)){
                        if(this@Session.ad!==ad)ad.destroy()
                        if(!closed && current===attempt && !showing)close()
                        return
                    }
                    pendingTimeout?.let{main.removeCallbacks(it)};pendingTimeout=null
                    count("loaded");this@Session.ad=ad
                    loadedAt=SystemClock.elapsedRealtime()
                    loadedNetwork=net
                    if(preload)return
                    showing=true
                    runCatching{ad.show()}.onFailure{count("load_failed");close()}
                }
                override fun event(type:String){
                    if(closed||current!==attempt||!showing)return
                    if(type=="reward"){
                        if(!current.reward())return
                        reward?.earned()
                    }
                    if(type=="impression"&&!impressed){
                        impressed=true
                        if(fullscreen){shows++;last=SystemClock.elapsedRealtime()}
                        if(format=="interstitial"){actions[k]=0;recordShow("interstitial")}
                        if(format.startsWith("rewarded"))recordShow("rewarded")
                    }
                    count(type)
                    if(type=="dismissed"||type=="load_failed")close()
                }
            }
            if(!listener.valid()){close();return}
            val timeout=if(format=="interstitial")1100L else slot.optJSONObject("limits")?.optLong("timeout_ms",7000)?.coerceIn(1000L,15000L)?:7000L
            listener.count("request_started")
            pendingTimeout=Runnable{listener.fail("timeout")}.also{main.postDelayed(it,timeout)}
            val request=Request(a,box.get(),format,slot.optJSONObject("units")?.optString(net)?:"",slot,debug,listener,reference)
            runCatching{adapters.getValue(net).load(request)}.onSuccess{if(closed||current!==attempt)it() else cancel=it}.onFailure{listener.failed()}
        }
    }
}
