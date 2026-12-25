package com.gugugaga.player.apple

import androidx.compose.runtime.mutableStateOf
import com.gugugaga.app.player.NativeCommand
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.cValue
import kotlinx.cinterop.cstr
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set
import kotlinx.cinterop.staticCFunction
import kotlinx.cinterop.useContents
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import mpv.MPV_RENDER_PARAM_API_TYPE
import mpv.MPV_RENDER_PARAM_INVALID
import mpv.MPV_RENDER_PARAM_SW_FORMAT
import mpv.MPV_RENDER_PARAM_SW_POINTER
import mpv.MPV_RENDER_PARAM_SW_SIZE
import mpv.MPV_RENDER_PARAM_SW_STRIDE
import mpv.MPV_RENDER_UPDATE_FRAME
import mpv.mpv_render_context_create
import mpv.mpv_render_context_free
import mpv.mpv_render_context_render
import mpv.mpv_render_context_set_update_callback
import mpv.mpv_render_context_update
import mpv.mpv_render_param
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVQueuedSampleBufferRenderingStatusFailed
import platform.AVFoundation.AVSampleBufferDisplayLayer
import platform.AVFoundation.enqueueSampleBuffer
import platform.AVFoundation.flush
import platform.AVFoundation.flushAndRemoveImage
import platform.AVFoundation.status
import platform.AVKit.AVPictureInPictureController
import platform.AVKit.AVPictureInPictureControllerContentSource
import platform.AVKit.AVPictureInPictureControllerDelegateProtocol
import platform.AVKit.AVPictureInPictureSampleBufferPlaybackDelegateProtocol
import platform.AVKit.initWithSampleBufferDisplayLayer
import platform.AVKit.invalidatePlaybackState
import platform.CoreFoundation.CFArrayGetValueAtIndex
import platform.CoreFoundation.CFDictionaryCreate
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.kCFAllocatorDefault
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberSInt32Type
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreMedia.CMSampleBufferCreateReadyWithImageBuffer
import platform.CoreMedia.CMSampleBufferGetSampleAttachmentsArray
import platform.CoreMedia.CMSampleBufferRefVar
import platform.CoreMedia.CMSampleTimingInfo
import platform.CoreMedia.CMClockGetHostTimeClock
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.CoreMedia.CMTimebaseCreateWithSourceClock
import platform.CoreMedia.CMTimebaseRef
import platform.CoreMedia.CMTimebaseRefVar
import platform.CoreMedia.CMTimebaseSetRate
import platform.CoreMedia.CMTimebaseSetTime
import platform.CoreMedia.CMTimeRange
import platform.CoreMedia.CMVideoDimensions
import platform.CoreMedia.CMVideoFormatDescriptionCreateForImageBuffer
import platform.CoreMedia.CMVideoFormatDescriptionRefVar
import platform.CoreMedia.kCMSampleAttachmentKey_DisplayImmediately
import platform.CoreMedia.kCMTimeFlags_NegativeInfinity
import platform.CoreMedia.kCMTimeFlags_PositiveInfinity
import platform.CoreMedia.kCMTimeFlags_Valid
import platform.CoreVideo.CVBufferSetAttachment
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferPoolCreate
import platform.CoreVideo.CVPixelBufferPoolCreatePixelBuffer
import platform.CoreVideo.CVPixelBufferPoolRef
import platform.CoreVideo.CVPixelBufferPoolRefVar
import platform.CoreVideo.CVPixelBufferPoolRelease
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVAttachmentMode_ShouldPropagate
import platform.CoreVideo.kCVImageBufferAlphaChannelIsOpaque
import platform.CoreVideo.kCVPixelBufferHeightKey
import platform.CoreVideo.kCVPixelBufferIOSurfacePropertiesKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelBufferWidthKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSError
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSThread
import platform.QuartzCore.CATransaction
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import platform.darwin.dispatch_sync
import platform.darwin.dispatch_time
import platform.posix.size_tVar
import kotlin.concurrent.Volatile











private fun nanosNow(): Long = (NSProcessInfo.processInfo.systemUptime * 1e9).toLong()


@OptIn(ExperimentalForeignApi::class, DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
internal class CinteropPipFrameSink(
    private val size: PipSize,
    private val layer: AVSampleBufferDisplayLayer,
    private val stats: PipFrameStats,
) : PipFrameSink, PipFrameIo {
    private var ctx: CPointer<cnames.structs.mpv_render_context>? = null
    private var pool: CVPixelBufferPoolRef? = null
    private val wake = dispatch_semaphore_create(0)
    private var self: StableRef<CinteropPipFrameSink>? = null
    private val frames = newSingleThreadContext("gugu-pip-frames")
    private var job: Job? = null
    private val pump = PipFramePump(this, size, ::nanosNow, stats)
    private var queued = 0L

    @Volatile
    private var running = false

    internal fun signal() {
        dispatch_semaphore_signal(wake)
    }


    override fun open(client: MpvClient): Boolean {
        val c = client as? CinteropMpvClient ?: return false
        val rc = c.withHandle { handle ->
            memScoped {
                val out = alloc<kotlinx.cinterop.CPointerVar<cnames.structs.mpv_render_context>>()
                val params = allocArray<mpv_render_param>(2)
                params[0].type = MPV_RENDER_PARAM_API_TYPE
                params[0].data = "sw".cstr.ptr
                params[1].type = MPV_RENDER_PARAM_INVALID
                params[1].data = null
                val r = mpv_render_context_create(out.ptr, handle, params)
                if (r >= 0) ctx = out.value
                r
            }
        } ?: -1
        if (rc < 0 || ctx == null) return false
        val ref = StableRef.create(this)
        self = ref
        mpv_render_context_set_update_callback(ctx, staticCFunction { ud: kotlinx.cinterop.COpaquePointer? -> ud?.asStableRef<CinteropPipFrameSink>()?.get()?.signal(); Unit }, ref.asCPointer())
        makePool()
        return true
    }

    private fun makePool() = memScoped {
        val attrs = CFDictionaryCreateMutable(null, 4, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        fun putInt(key: CFStringRef?, v: Int) {
            val x = alloc<IntVar>()
            x.value = v
            val n = CFNumberCreate(null, kCFNumberSInt32Type, x.ptr)
            CFDictionarySetValue(attrs, key, n)
            CFRelease(n)
        }
        putInt(kCVPixelBufferWidthKey, size.width)
        putInt(kCVPixelBufferHeightKey, size.height)
        putInt(kCVPixelBufferPixelFormatTypeKey, kCVPixelFormatType_32BGRA.toInt())
        val empty = CFDictionaryCreate(null, null, null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        CFDictionarySetValue(attrs, kCVPixelBufferIOSurfacePropertiesKey, empty)
        CFRelease(empty)
        val out = alloc<CVPixelBufferPoolRefVar>()
        val rc = CVPixelBufferPoolCreate(null, null, attrs, out.ptr)
        CFRelease(attrs)
        check(rc == 0) { "CVPixelBufferPoolCreate $rc" }
        pool = out.value
    }

    override fun start() {
        if (ctx == null || running) return
        running = true
        job = CoroutineScope(frames).launch { while (running) pump.step() }
    }

    override fun stop() {
        running = false
        signal()
        val j = job ?: return
        job = null
        runBlocking { withTimeoutOrNull(2_000) { j.join() } }
    }

    override fun close() {
        stop()
        ctx?.let {
            mpv_render_context_set_update_callback(it, null, null)
            mpv_render_context_free(it)
        }
        ctx = null
        self?.dispose()
        self = null
        pool?.let { CVPixelBufferPoolRelease(it) }
        pool = null
        frames.close()
    }

    override fun awaitUpdate(timeoutMs: Long) {
        dispatch_semaphore_wait(wake, dispatch_time(DISPATCH_TIME_NOW, timeoutMs * 1_000_000))
        while (dispatch_semaphore_wait(wake, DISPATCH_TIME_NOW) == 0L) {

        }
    }

    override fun frameDue(): Boolean {
        if (!running) return false
        val c = ctx ?: return false
        return mpv_render_context_update(c) and MPV_RENDER_UPDATE_FRAME.toULong() != 0UL
    }

    override fun renderAndQueue(size: PipSize): Boolean = memScoped {
        val c = ctx ?: return false
        val pbOut = alloc<CVPixelBufferRefVar>()
        if (CVPixelBufferPoolCreatePixelBuffer(null, pool, pbOut.ptr) != 0) return false
        val pb = pbOut.value ?: return false
        try {
            CVPixelBufferLockBaseAddress(pb, 0u)
            val stride = alloc<size_tVar>()
            stride.value = CVPixelBufferGetBytesPerRow(pb)
            val dims = allocArray<IntVar>(2)
            dims[0] = size.width
            dims[1] = size.height
            val params = allocArray<mpv_render_param>(5)
            params[0].type = MPV_RENDER_PARAM_SW_SIZE
            params[0].data = dims
            params[1].type = MPV_RENDER_PARAM_SW_FORMAT
            params[1].data = "bgr0".cstr.ptr
            params[2].type = MPV_RENDER_PARAM_SW_STRIDE
            params[2].data = stride.ptr
            params[3].type = MPV_RENDER_PARAM_SW_POINTER
            params[3].data = CVPixelBufferGetBaseAddress(pb)
            params[4].type = MPV_RENDER_PARAM_INVALID
            params[4].data = null
            val rc = mpv_render_context_render(c, params)
            CVPixelBufferUnlockBaseAddress(pb, 0u)
            if (rc < 0) return false

            CVBufferSetAttachment(pb, kCVImageBufferAlphaChannelIsOpaque, kCFBooleanTrue, kCVAttachmentMode_ShouldPropagate)
            val fmtOut = alloc<CMVideoFormatDescriptionRefVar>()
            if (CMVideoFormatDescriptionCreateForImageBuffer(null, pb, fmtOut.ptr) != 0) return false
            val desc = fmtOut.value ?: return false
            try {

                val timing = alloc<CMSampleTimingInfo>()
                for (t in listOf(timing.duration, timing.decodeTimeStamp)) {
                    t.value = 0
                    t.timescale = 0
                    t.flags = 0u
                    t.epoch = 0
                }
                timing.presentationTimeStamp.value = nanosNow()
                timing.presentationTimeStamp.timescale = 1_000_000_000
                timing.presentationTimeStamp.flags = kCMTimeFlags_Valid
                timing.presentationTimeStamp.epoch = 0
                val sbOut = alloc<CMSampleBufferRefVar>()
                if (CMSampleBufferCreateReadyWithImageBuffer(null, pb, desc, timing.ptr, sbOut.ptr) != 0) return false
                val sb = sbOut.value ?: return false
                try {
                    CMSampleBufferGetSampleAttachmentsArray(sb, true)?.let { arr ->
                        CFDictionarySetValue(CFArrayGetValueAtIndex(arr, 0)?.reinterpret(), kCMSampleAttachmentKey_DisplayImmediately, kCFBooleanTrue)
                    }

                    @Suppress("DEPRECATION")
                    if (++queued % 60L == 0L && layer.status == AVQueuedSampleBufferRenderingStatusFailed) layer.flush()
                    @Suppress("DEPRECATION")
                    layer.enqueueSampleBuffer(sb)
                } finally {
                    CFRelease(sb)
                }
            } finally {
                CFRelease(desc)
            }
        } finally {
            CVPixelBufferRelease(pb)
        }
        true
    }
}





@OptIn(ExperimentalForeignApi::class)
internal class IosPipHost(private val hostView: () -> UIView?, private val events: Events) {
    interface Events {
        fun setPlaying(playing: Boolean)
        fun isPaused(): Boolean
        fun didStart()
        fun failed()
        fun didStop()


        fun restore(done: () -> Unit)


        fun range(): PipRange?


        fun skip(intervalSec: Double)
    }

    var layer: AVSampleBufferDisplayLayer? = null
        private set
    private var view: UIView? = null
    private var controller: AVPictureInPictureController? = null
    private var delegate: PipDelegate? = null
    private var timebase: CMTimebaseRef? = null

    fun ensure(): Boolean = onMain {
        if (controller != null) return@onMain true
        val host = hostView() ?: return@onMain false
        if (!AVPictureInPictureController.isPictureInPictureSupported()) return@onMain false
        val v = UIView(frame = host.bounds)
        v.userInteractionEnabled = false
        v.hidden = true
        v.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        val l = AVSampleBufferDisplayLayer()
        l.frame = v.bounds
        l.videoGravity = AVLayerVideoGravityResizeAspect
        v.layer.addSublayer(l)
        host.insertSubview(v, atIndex = 0)
        val d = PipDelegate(events)


        @Suppress("DEPRECATION_ERROR")
        val source = AVPictureInPictureControllerContentSource.alloc()!!.initWithSampleBufferDisplayLayer(l, playbackDelegate = d)
        val c = AVPictureInPictureController(contentSource = source)
        c.delegate = d

        c.requiresLinearPlayback = false

        memScoped {
            val out = alloc<CMTimebaseRefVar>()
            if (CMTimebaseCreateWithSourceClock(kCFAllocatorDefault, CMClockGetHostTimeClock(), out.ptr) == 0) {
                timebase = out.value
                l.controlTimebase = out.value
            }
        }
        delegate = d
        layer = l
        view = v
        controller = c
        true
    }


    fun show() = onMain {
        val v = view ?: return@onMain
        val l = layer ?: return@onMain
        v.superview?.let { v.setFrame(it.bounds) }
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        l.frame = v.bounds
        CATransaction.commit()
        v.hidden = false
    }


    fun hide() = onMain {
        @Suppress("DEPRECATION")
        layer?.flushAndRemoveImage()
        view?.hidden = true
    }


    fun sync(c: PipClock) {
        val tb = timebase ?: return
        val (sec, rate) = PipTimeline.timebase(c)
        CMTimebaseSetTime(tb, CMTimeMakeWithSeconds(sec, 1_000_000))
        CMTimebaseSetRate(tb, rate)
    }


    fun invalidate() = dispatch_async(dispatch_get_main_queue()) { controller?.invalidatePlaybackState() }

    fun possible(): Boolean = onMain { controller?.pictureInPicturePossible == true }
    fun active(): Boolean = onMain { controller?.pictureInPictureActive == true }
    fun start() = dispatch_async(dispatch_get_main_queue()) { controller?.startPictureInPicture() }
    fun stop() = dispatch_async(dispatch_get_main_queue()) { controller?.stopPictureInPicture() }

    companion object {
        fun <T> onMain(block: () -> T): T {
            if (NSThread.isMainThread) return block()
            var out: Result<T>? = null
            dispatch_sync(dispatch_get_main_queue()) { out = runCatching(block) }
            return out!!.getOrThrow()
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private class PipDelegate(private val events: IosPipHost.Events) :
    NSObject(), AVPictureInPictureSampleBufferPlaybackDelegateProtocol, AVPictureInPictureControllerDelegateProtocol {
    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, setPlaying: Boolean) {
        events.setPlaying(setPlaying)
    }


    override fun pictureInPictureControllerTimeRangeForPlayback(pictureInPictureController: AVPictureInPictureController): CValue<CMTimeRange> {
        val r = runCatching { events.range() }.getOrNull()
        return cValue {
            if (r == null) {
                start.flags = kCMTimeFlags_Valid or kCMTimeFlags_NegativeInfinity
                duration.flags = kCMTimeFlags_Valid or kCMTimeFlags_PositiveInfinity
            } else {
                start.value = (r.startSec * 600).toLong()
                start.timescale = 600
                start.flags = kCMTimeFlags_Valid
                duration.value = (r.durationSec * 600).toLong()
                duration.timescale = 600
                duration.flags = kCMTimeFlags_Valid
            }
        }
    }

    override fun pictureInPictureControllerIsPlaybackPaused(pictureInPictureController: AVPictureInPictureController): Boolean =
        runCatching { events.isPaused() }.getOrDefault(false)

    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, didTransitionToRenderSize: CValue<CMVideoDimensions>) {}

    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, skipByInterval: CValue<CMTime>, completionHandler: () -> Unit) {
        val sec = skipByInterval.useContents { PipTimeline.seconds(value, timescale, flags.toInt()) }
        runCatching { events.skip(sec) }
        completionHandler()
    }

    override fun pictureInPictureControllerDidStartPictureInPicture(pictureInPictureController: AVPictureInPictureController) {
        events.didStart()
    }

    override fun pictureInPictureControllerDidStopPictureInPicture(pictureInPictureController: AVPictureInPictureController) {
        events.didStop()
    }

    override fun pictureInPictureController(pictureInPictureController: AVPictureInPictureController, failedToStartPictureInPictureWithError: NSError) {
        events.failed()
    }

    override fun pictureInPictureController(
        pictureInPictureController: AVPictureInPictureController,
        restoreUserInterfaceForPictureInPictureStopWithCompletionHandler: (Boolean) -> Unit,
    ) {
        var called = false
        val done = {
            if (!called) {
                called = true
                restoreUserInterfaceForPictureInPictureStopWithCompletionHandler(true)
            }
        }
        runCatching { events.restore(done) }
        done()
    }
}






@OptIn(ExperimentalForeignApi::class, DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
class IosPictureInPicture internal constructor(
    private val core: MpvAppleCore,
    hostView: () -> UIView?,
    private val inBackground: () -> Boolean,
    private val log: (String) -> Unit = {},
) : IosPip {
    private val state = mutableStateOf(false)
    override val active: Boolean get() = state.value

    @Volatile
    override var playback: PipPlayback? = null

    private val worker = CoroutineScope(SupervisorJob() + newSingleThreadContext("gugu-pip"))
    private val session = PipSessionState()
    private val stats = PipFrameStats()

    @Volatile private var tRequest = 0L
    @Volatile private var tStarted = 0L
    @Volatile private var lastEnterMs: Double? = null
    @Volatile private var lastEnd: PipEnd? = null
    @Volatile private var lastError: String? = null
    @Volatile private var entering = false

    private val host: IosPipHost = IosPipHost(hostView, object : IosPipHost.Events {
        override fun setPlaying(playing: Boolean) {
            worker.launch { if (playing) play() else pause() }
        }

        override fun isPaused(): Boolean = playback?.paused ?: false

        override fun range(): PipRange? = PipTimeline.range(playback?.durationMs)

        override fun skip(intervalSec: Double) {
            worker.launch { skipBy(intervalSec) }
        }

        override fun didStart() {
            tStarted = nanosNow()
            state.value = true
            worker.launch { startClock() }
            log("pip: system says started")
        }

        override fun failed() {
            lastError = "failedToStartPictureInPicture"
            log("pip: system says failed to start")
        }

        override fun didStop() {
            val end = session.didStop()
            lastEnd = end
            log("pip: system says stopped ($end)")
            worker.launch {
                runCatching { core.pictureBack() }
                if (end == PipEnd.Closed) pause()
                runCatching { host.hide() }
                state.value = false

                if (inBackground()) runCatching { core.background(true) }
            }
        }

        override fun restore(done: () -> Unit) {
            session.restore()
            log("pip: system asks to restore the user interface")
            worker.launch {
                runCatching { core.pictureBack() }
                state.value = false
            }
            done()
        }
    })


    private fun clock(): PipClock? = playback?.let { p -> PipClock(p.positionMs ?: 0.0, p.durationMs, p.paused, p.rate) }

    private var told: PipClock? = null
    private var toldAt = 0L


    private fun syncClock(force: Boolean = false) {
        val c = clock() ?: return
        val now = nanosNow()
        if (force || PipTimeline.needsInvalidate(told, c, (now - toldAt) / 1e6)) {
            host.sync(c)
            host.invalidate()
            told = c
            toldAt = now
        }
    }


    private fun skipBy(intervalSec: Double) {
        val p = playback ?: return
        val target = PipTimeline.skipTarget(p.positionMs ?: 0.0, intervalSec, p.durationMs)
        log("pip: skip $intervalSec s -> ${target.toLong()} ms")
        p.seekTo(target)
        told = clock()?.copy(positionMs = target)?.also { host.sync(it); host.invalidate() }
        toldAt = nanosNow()
    }





    private var clockJob: kotlinx.coroutines.Job? = null

    private fun startClock() {
        if (clockJob?.isActive == true) return
        clockJob = worker.launch {
            while (state.value) {
                delay(CLOCK_MS)
                if (state.value) runCatching { syncClock() }
            }
        }
    }

    init {
        core.onPictureAwayEnded = {
            session.stopRequested()
            host.stop()
        }
    }

    private suspend fun play() {
        playback?.play() ?: runCatching { core.invoke(NativeCommand.Play) }
    }

    private suspend fun pause() {
        playback?.pause() ?: runCatching { core.invoke(NativeCommand.Pause) }
    }


    override fun toggle() {
        if (state.value) {
            session.stopRequested()
            host.stop()
            worker.launch {
                delay(STOP_GRACE_MS)
                if (state.value && !runCatching { host.active() }.getOrDefault(false)) {
                    runCatching { core.pictureBack() }
                    runCatching { host.hide() }
                    state.value = false
                }
            }
            return
        }
        worker.launch { enter() }
    }

    override fun enterIfPlaying() {
        if (state.value || entering) return
        if (playback?.paused != false) return
        worker.launch { enter() }
    }

    private suspend fun enter() {
        if (entering || state.value) return
        entering = true
        try {
            tRequest = nanosNow()
            tStarted = 0L
            lastError = null
            lastEnd = null
            if (!core.hasPicture()) {
                lastError = "nothing on screen"
                return
            }
            if (!host.ensure()) {
                lastError = "picture-in-picture is not supported here"
                return
            }
            host.show()
            session.begin()
            stats.reset()
            val layer = host.layer ?: return
            val away = core.pictureAway { size -> CinteropPipFrameSink(size, layer, stats) }
            if (!away) {
                lastError = "the core could not render software frames"
                host.hide()
                return
            }

            told = null
            runCatching { syncClock(force = true) }
            waitFor(POSSIBLE_MS) { host.possible() }
            host.start()
            waitFor(START_MS) { tStarted != 0L || lastError != null }
            if (tStarted == 0L) {
                lastError = lastError ?: "the system did not start picture-in-picture"
                core.pictureBack()
                host.hide()
                return
            }
            waitFor(START_MS) { stats.snapshot().frames > 0 }
            val first = stats.snapshot().firstNanos
            lastEnterMs = (maxOf(tStarted, first ?: tStarted) - tRequest) / 1e6
            log("pip: in the small window ${lastEnterMs?.toLong()} ms after the request")
        } finally {
            entering = false
        }
    }

    private suspend fun waitFor(ms: Long, ok: () -> Boolean): Boolean {
        val end = nanosNow() + ms * 1_000_000
        while (nanosNow() < end) {
            if (runCatching(ok).getOrDefault(false)) return true
            delay(15)
        }
        return runCatching(ok).getOrDefault(false)
    }

    override fun report(): PipReport {
        val s = stats.snapshot()
        return PipReport(state.value, lastEnterMs, s.frames, s.maxGapMs, s.hitches, s.errors, lastEnd, lastError)
    }

    override fun resetStats() = stats.reset()

    companion object {
        private const val POSSIBLE_MS = 1_500L
        private const val START_MS = 5_000L
        private const val STOP_GRACE_MS = 3_000L
        private const val CLOCK_MS = 500L


        fun supported(): Boolean = runCatching { AVPictureInPictureController.isPictureInPictureSupported() }.getOrDefault(false)
    }
}






@OptIn(ExperimentalForeignApi::class)
internal suspend fun probePipFrames(core: MpvAppleCore, hostView: () -> UIView?, ms: Long): PipReport {
    val stats = PipFrameStats()
    val made = IosPipHost.onMain {
        val host = hostView() ?: return@onMain null
        val v = UIView(frame = host.bounds)
        v.userInteractionEnabled = false
        v.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
        val l = AVSampleBufferDisplayLayer()
        l.frame = v.bounds
        l.videoGravity = AVLayerVideoGravityResizeAspect
        v.layer.addSublayer(l)
        host.insertSubview(v, atIndex = 0)
        v to l
    } ?: return PipReport(false, null, 0, 0.0, 0, 0, null, "no host view")
    val (view, layer) = made
    val t0 = nanosNow()
    var error: String? = null
    var enterMs: Double? = null
    try {
        val away = core.pictureAway { size -> CinteropPipFrameSink(size, layer, stats) }
        if (!away) error = "the core could not render software frames"
        else {
            val end = nanosNow() + ms * 1_000_000
            while (nanosNow() < end) {
                if (enterMs == null) stats.snapshot().firstNanos?.let { enterMs = (it - t0) / 1e6 }
                delay(50)
            }
            core.pictureBack()
        }
    } finally {
        IosPipHost.onMain {
            @Suppress("DEPRECATION")
            layer.flushAndRemoveImage()
            view.removeFromSuperview()
        }
    }
    val s = stats.snapshot()
    return PipReport(false, enterMs, s.frames, s.maxGapMs, s.hitches, s.errors, null, error)
}
