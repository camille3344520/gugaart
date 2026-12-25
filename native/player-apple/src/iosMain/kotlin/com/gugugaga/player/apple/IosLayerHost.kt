package com.gugugaga.player.apple

import com.gugugaga.app.player.VideoRect
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.objcPtr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSThread
import platform.QuartzCore.CAMetalLayer
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIScreen
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewAutoresizingNone
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_sync
import kotlinx.cinterop.useContents















@OptIn(ExperimentalForeignApi::class)
class IosLayerHost(private val hostView: () -> UIView?) : VideoLayerHost {
    private val hdr = MutableStateFlow(false)
    override val displayHdr: StateFlow<Boolean> = hdr.asStateFlow()


    var viewport: VideoRect? = null
        private set

    private var view: VideoView? = null
    private var metal: CAMetalLayer? = null
    private var core: MpvClient? = null
    private var shown = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var adopt: Job? = null
    private var lastPixels = 0L to 0L
    private var nudgeFlip = 0
    private var lastNudge = ""
    private var lastBase = 0.0


    val frame: List<Double>
        get() = onMain { view?.frame?.useContents { listOf(origin.x, origin.y, size.width, size.height) } ?: emptyList() }

    override fun prepare(client: MpvClient) {
        refreshDisplay()
        val layer = onMain { metal ?: makeLayer() }
        client.setOption("gpu-api", "vulkan")
        client.setOption("gpu-context", "moltenvk")
        client.setOption("wid", layer.objcPtr().toLong().toString())
    }

    private fun makeLayer(): CAMetalLayer {
        val l = CAMetalLayer()
        l.opaque = true
        l.frame = CGRectMake(0.0, 0.0, 16.0, 9.0)
        l.drawableSize = CGSizeMake(32.0, 18.0)
        metal = l
        return l
    }

    override suspend fun attach(client: MpvClient) {
        core = client
        onMain {
            val layer = metal ?: makeLayer()
            val v = view ?: VideoView().also {
                it.userInteractionEnabled = false
                it.backgroundColor = UIColor.blackColor
                it.layer.addSublayer(layer)
                it.onLayout = ::fit
                view = it
            }
            val host = hostView() ?: error("the iOS shell gave no host view for the picture")
            if (v.superview != host) {
                v.removeFromSuperview()
                host.insertSubview(v, atIndex = 0)
            }
            v.hidden = false
            shown = true
            apply()
        }
    }

    override fun setViewport(rect: VideoRect?) {
        viewport = rect
        if (!shown) return
        dispatch_async(dispatch_get_main_queue()) { apply() }
    }





    private fun apply() {
        val v = view ?: return
        val host = v.superview ?: return
        val r = viewport
        val (x, y, w, h) = if (r == null) host.bounds.useContents { listOf(0.0, 0.0, size.width, size.height) }
        else listOf(r.x.toDouble(), r.y.toDouble(), r.w.toDouble(), r.h.toDouble())
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        v.autoresizingMask = if (r == null) UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight else UIViewAutoresizingNone
        v.setFrame(CGRectMake(x, y, w, h))
        CATransaction.commit()
        fit()
    }


    private fun fit() {
        val v = view ?: return
        val layer = metal ?: return
        val (w, h) = v.bounds.useContents { size.width to size.height }
        val scale = (v.window?.screen ?: UIScreen.mainScreen).scale
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        layer.frame = CGRectMake(0.0, 0.0, w, h)
        layer.contentsScale = scale
        val pw = (w * scale).coerceAtLeast(2.0)
        val ph = (h * scale).coerceAtLeast(2.0)
        layer.drawableSize = CGSizeMake(pw, ph)
        CATransaction.commit()
        refreshDisplay()
        val px = pw.toLong() to ph.toLong()
        if (px != lastPixels) {
            lastPixels = px
            scheduleAdopt()
        }
    }


    private fun scheduleAdopt() {
        val c = core ?: return
        adopt?.cancel()
        adopt = scope.launch {
            delay(ADOPT_DEBOUNCE_MS)
            runCatching {
                val current = c.getProperty("video-aspect-override").orEmpty()
                val forced = current.toDoubleOrNull()?.takeIf { it > 0 && current != lastNudge }
                val w = c.getProperty("video-dec-params/dw")?.toDoubleOrNull() ?: return@launch
                val h = c.getProperty("video-dec-params/dh")?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@launch
                val base = forced ?: lastBase.takeIf { current == lastNudge && it > 0 } ?: (w / h)
                lastBase = base
                nudgeFlip = 1 - nudgeFlip
                lastNudge = sixDecimals(base * (1.0 + 0.0001 * (1 + nudgeFlip)))
                c.setProperty("video-aspect-override", lastNudge)
                if (needsReshow(c.getProperty("pause"), c.getProperty("paused-for-cache"))) runCatching { c.command("seek", "0", "relative+exact") }
            }
        }
    }

    override fun release() {
        shown = false
        dispatch_async(dispatch_get_main_queue()) { view?.hidden = true }
    }

    override fun dispose() {
        shown = false
        core = null
        adopt?.cancel()
        dispatch_async(dispatch_get_main_queue()) {
            view?.removeFromSuperview()
            view = null
            metal = null
            lastPixels = 0L to 0L
        }
    }





    fun refreshDisplay() {
        dispatch_async(dispatch_get_main_queue()) {
            val screen = view?.window?.screen ?: hostView()?.window?.screen ?: UIScreen.mainScreen
            hdr.value = runCatching { screen.potentialEDRHeadroom > 1.0 }.getOrDefault(false)
        }
    }

    private companion object {
        const val ADOPT_DEBOUNCE_MS = 120L


        fun needsReshow(pause: String?, pausedForCache: String?): Boolean = pause == "yes" || pausedForCache == "yes"


        fun sixDecimals(v: Double): String {
            val scaled = kotlin.math.round(v * 1_000_000).toLong()
            val whole = scaled / 1_000_000
            val frac = (scaled % 1_000_000).toString().padStart(6, '0')
            return "$whole.$frac"
        }

        fun <T> onMain(block: () -> T): T {
            if (NSThread.isMainThread) return block()
            var out: Result<T>? = null
            dispatch_sync(dispatch_get_main_queue()) { out = runCatching(block) }
            return out!!.getOrThrow()
        }
    }
}


@OptIn(ExperimentalForeignApi::class)
private class VideoView : UIView(frame = CGRectMake(0.0, 0.0, 16.0, 9.0)) {
    var onLayout: (() -> Unit)? = null

    override fun layoutSubviews() {
        super.layoutSubviews()
        onLayout?.invoke()
    }
}
