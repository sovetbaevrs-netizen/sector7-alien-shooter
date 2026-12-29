package com.orbitstrike.ads

import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAdView
import com.yandex.mobile.ads.common.AdBindingResult
import com.yandex.mobile.ads.common.AdRequestError
import com.yandex.mobile.ads.common.ImpressionData
import com.yandex.mobile.ads.nativeads.*
import kz.interhost.ads.core.Request

// A single SDK-owned card in place of the banner on the records screen.
private class Card(r: Request, media: View, yandex: Boolean) {
    private val ctx = r.activity
    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()
    private fun row() = LinearLayout(ctx).apply { gravity=Gravity.CENTER_VERTICAL }
    private fun label(size: Int, lines: Int = 1) = TextView(ctx).apply {
        textSize=size.toFloat()
        setTextColor(Color.rgb(233,245,239))
        maxLines=lines
        ellipsize=TextUtils.TruncateAt.END
    }
    val view = LinearLayout(ctx).apply {
        orientation=LinearLayout.VERTICAL
        setBackgroundColor(Color.rgb(18,35,30))
        setPadding(dp(12),dp(6),dp(12),dp(8))
    }
    val sponsored=label(12).apply { setTextColor(Color.rgb(194,238,87)) }
    val title=label(15,2).apply { setTypeface(null,Typeface.BOLD) }
    val advertiser=label(12)
    val icon=ImageView(ctx)
    val body=label(12,2)
    val age=label(12)
    val feedback=ImageView(ctx)
    val warning=label(11,3)
    val action=label(14).apply {
        gravity=Gravity.CENTER
        setBackgroundColor(Color.rgb(184,231,66))
        setTextColor(Color.rgb(7,20,12))
        minHeight=dp(36)
    }

    init {
        val top=row()
        top.addView(sponsored,LinearLayout.LayoutParams(0,-2,1f))
        top.addView(age)
        top.addView(feedback,dp(32),dp(28))
        view.addView(top)
        val content=row()
        content.addView(media,dp(124),dp(124))
        val right=LinearLayout(ctx).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(10),0,0,0)
        }
        val heading=row()
        heading.addView(icon,dp(40),dp(40))
        title.setPadding(dp(6),0,0,0)
        heading.addView(title,LinearLayout.LayoutParams(0,-2,1f))
        right.addView(heading)
        right.addView(advertiser)
        right.addView(body)
        right.addView(action,-1,-2)
        content.addView(right,LinearLayout.LayoutParams(0,-2,1f))
        view.addView(content)
        if(yandex) view.addView(warning)
        else {
            sponsored.text=when(ctx.resources.configuration.locales[0].language) {
                "ru" -> "Реклама"
                "kk" -> "Жарнама"
                else -> "Ad"
            }
            feedback.visibility=View.INVISIBLE
        }
    }
}

internal fun googleCard(r: Request, id: String, request: com.google.android.gms.ads.AdRequest): () -> Unit {
    val events=r.events
    val loader=AdLoader.Builder(r.activity,id).forNativeAd { ad ->
        if(!events.valid()) { ad.destroy(); return@forNativeAd }
        val media=com.google.android.gms.ads.nativead.MediaView(r.activity)
        val card=Card(r,media,false)
        val root=NativeAdView(r.activity)
        root.addView(card.view,FrameLayout.LayoutParams(-1,-2))
        card.title.text=ad.headline
        card.advertiser.text=ad.advertiser
        card.body.text=ad.body
        card.action.text=ad.callToAction
        card.icon.setImageDrawable(ad.icon?.drawable)
        if(ad.icon==null) card.icon.visibility=View.GONE
        if(ad.callToAction.isNullOrBlank()) card.action.visibility=View.GONE
        root.headlineView=card.title
        root.advertiserView=card.advertiser
        root.bodyView=card.body
        root.iconView=card.icon
        root.callToActionView=card.action
        root.mediaView=media
        events.loaded(Creative({
            root.setNativeAd(ad)
            r.attach(root)
        },{
            r.container?.removeView(root)
            root.destroy()
            ad.destroy()
        }))
    }.withAdListener(object : AdListener() {
        override fun onAdClicked()=events.event("click")
        override fun onAdImpression()=events.event("impression")
        override fun onAdFailedToLoad(error: LoadAdError)=events.failed(error.code==com.google.android.gms.ads.AdRequest.ERROR_CODE_NO_FILL)
    }).build()
    loader.loadAd(request)
    return {}
}

internal fun yandexCard(r: Request, request: com.yandex.mobile.ads.common.AdRequest): () -> Unit {
    val loader=NativeAdLoader(r.activity)
    val events=r.events
    loader.loadAd(request, object : NativeAdLoadListener {
        override fun onAdFailedToLoad(error: AdRequestError)=events.failed()
        override fun onAdLoaded(nativeAd: NativeAd) {
            if(!events.valid())return
            val media=MediaView(r.activity)
            val card=Card(r,media,true)
            val root=com.yandex.mobile.ads.nativeads.NativeAdView(r.activity)
            root.addView(card.view,-1,-2)
            val binder=NativeAdViewBinder.Builder(root)
                .setTitleView(card.title).setSponsoredView(card.sponsored)
                .setBodyView(card.body).setCallToActionView(card.action)
                .setAgeView(card.age).setWarningView(card.warning).setDomainView(card.advertiser)
                .setFeedbackView(card.feedback).setIconView(card.icon).setMediaView(media).build()
            nativeAd.setNativeAdEventListener(object : NativeAdEventListener {
                override fun onAdClicked()=events.event("click")
                override fun onImpression(impressionData: ImpressionData?)=events.event("impression")
            })
            events.loaded(Creative({
                check(nativeAd.bindNativeAd(binder) is AdBindingResult.Success)
                r.attach(root)
            },{
                nativeAd.setNativeAdEventListener(null)
                r.container?.removeView(root)
            }))
        }
    })
    return loader::cancelLoading
}
