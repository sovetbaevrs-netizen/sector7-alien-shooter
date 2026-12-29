package com.orbitstrike.ads

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import kz.interhost.ads.core.*

internal const val BANNER = "banner"
internal const val HOME = "banner_home"
internal const val NATIVE = "native"
internal const val FEED = "native_feed"
internal const val REWARD = "rewarded"
internal const val INTER = "interstitial"
internal const val OPEN = "app_open"

internal class Creative(
    private val display: () -> Unit,
    private val dispose: () -> Unit = {},
    private val suspendAd: () -> Unit = {},
    private val resumeAd: () -> Unit = {}
) : Ad {
    override fun show() = display()
    override fun pause() = suspendAd()
    override fun resume() = resumeAd()
    override fun destroy() = dispose()
}

internal fun Request.attach(view: View) {
    val parent = requireNotNull(container)
    val margin = (12 * view.resources.displayMetrics.density).toInt()
    parent.addView(view, FrameLayout.LayoutParams(if (format == NATIVE) -1 else -2, -2, Gravity.CENTER_HORIZONTAL).apply { topMargin = margin })
}

internal val Request.widthDp: Int get() = (requireNotNull(container).width / activity.resources.displayMetrics.density).toInt()

// Initialization happens on the first route allowed by both Ads Center and the user.
internal abstract class Network(override val provider: String) : Adapter {
    override val formats = setOf(BANNER, "adaptive_banner", NATIVE, REWARD, INTER, OPEN)
    private var ready = false
    private val waiting = mutableSetOf<() -> Unit>()
    private var initializing = false
    private val main = Handler(Looper.getMainLooper())
    abstract fun initialize(ctx: Context, done: () -> Unit)
    abstract fun request(r: Request, id: String): () -> Unit
    abstract fun unit(r: Request): String?

    override fun load(request: Request): () -> Unit {
        val id = unit(request)
        if (id.isNullOrBlank()) {
            request.events.failed()
            return {}
        }
        var dispose: (() -> Unit)? = null
        val start: () -> Unit = {
            if (request.events.valid()) {
                runCatching { dispose = request(request, id) }.onFailure { request.events.failed() }
            }
        }
        if (ready) start() else {
            waiting.add(start)
            if (!initializing) {
                initializing = true
                try {
                    initialize(request.activity.applicationContext) {
                        main.post {
                            ready = true
                            waiting.toList().also { waiting.clear() }.forEach { it() }
                        }
                    }
                } catch (e: Exception) {
                    initializing = false
                    waiting.remove(start)
                    request.events.failed()
                }
            }
        }
        return { waiting.remove(start); dispose?.invoke(); dispose = null }
    }
}
