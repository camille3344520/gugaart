package com.gugugaga.player.apple

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.awt.ComposeWindow
import com.gugugaga.app.player.PictureInPicture
import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit










private const val RENDER_PARAM_API_TYPE = 1
private const val RENDER_PARAM_SW_SIZE = 17
private const val RENDER_PARAM_SW_FORMAT = 18
private const val RENDER_PARAM_SW_STRIDE = 19
private const val RENDER_PARAM_SW_POINTER = 20
private const val RENDER_UPDATE_FRAME = 1L


private const val PIXEL_FORMAT_32BGRA = 0x42475241


private const val LAYER_STATUS_FAILED = 2L

private fun framework(name: String): NativeLibrary = NativeLibrary.getInstance("/System/Library/Frameworks/$name.framework/$name")

private fun cString(s: String): Memory = Memory(s.length + 1L).apply { setString(0, s) }


private fun renderParams(vararg p: Pair<Int, Pointer?>): Memory = Memory(16L * (p.size + 1)).apply {
    clear()
    p.forEachIndexed { i, (type, data) ->
        setInt(16L * i, type)
        setPointer(16L * i + 8, data)
    }
}


@Structure.FieldOrder("startValue", "startScale", "startFlags", "startEpoch", "durValue", "durScale", "durFlags", "durEpoch")
class PipTimeRangeStruct : Structure(), Structure.ByValue {
    @JvmField var startValue = 0L
    @JvmField var startScale = 0
    @JvmField var startFlags = 0
    @JvmField var startEpoch = 0L
    @JvmField var durValue = 0L
    @JvmField var durScale = 0
    @JvmField var durFlags = 0
    @JvmField var durEpoch = 0L
}


@Structure.FieldOrder("value", "timescale", "flags", "epoch")
class PipCMTimeStruct : Structure(), Structure.ByValue {
    @JvmField var value = 0L
    @JvmField var timescale = 0
    @JvmField var flags = 0
    @JvmField var epoch = 0L
}


internal fun pipRangeStruct(r: PipRange?): PipTimeRangeStruct = PipTimeRangeStruct().apply {
    if (r == null) {
        startFlags = 1 or 8
        durFlags = 1 or 4
    } else {
        startValue = (r.startSec * 600).toLong()
        startScale = 600
        startFlags = 1
        durValue = (r.durationSec * 600).toLong()
        durScale = 600
        durFlags = 1
    }
}

internal fun interface PipCbV1 : Callback { fun invoke(self: Pointer?, sel: Pointer?, a: Pointer?) }
internal fun interface PipCbV2 : Callback { fun invoke(self: Pointer?, sel: Pointer?, a: Pointer?, b: Pointer?) }
internal fun interface PipCbV3 : Callback { fun invoke(self: Pointer?, sel: Pointer?, a: Pointer?, b: Pointer?, c: Pointer?) }
internal fun interface PipCbVByte : Callback { fun invoke(self: Pointer?, sel: Pointer?, a: Pointer?, flag: Byte) }
internal fun interface PipCbVLong : Callback { fun invoke(self: Pointer?, sel: Pointer?, a: Pointer?, v: Long) }
internal fun interface PipCbRInt : Callback { fun invoke(self: Pointer?, sel: Pointer?, a: Pointer?): Int }
internal fun interface PipCbRRange : Callback { fun invoke(self: Pointer?, sel: Pointer?, a: Pointer?): PipTimeRangeStruct }
internal fun interface PipCbUpdate : Callback { fun invoke(ctx: Pointer?) }





internal class JnaPipFrameSink(
    lib: String,
    private val size: PipSize,
    private val layer: Pointer,
    private val stats: PipFrameStats,
) : PipFrameSink, PipFrameIo {
    private val mpv = NativeLibrary.getInstance(lib)
    private val cv = framework("CoreVideo")
    private val cm = framework("CoreMedia")
    private val cf = framework("CoreFoundation")
    private val fCreate = mpv.getFunction("mpv_render_context_create")
    private val fSetCb = mpv.getFunction("mpv_render_context_set_update_callback")
    private val fUpdate = mpv.getFunction("mpv_render_context_update")
    private val fRender = mpv.getFunction("mpv_render_context_render")
    private val fFree = mpv.getFunction("mpv_render_context_free")
    private val poolCreatePixelBuffer = cv.getFunction("CVPixelBufferPoolCreatePixelBuffer")
    private val lockBase = cv.getFunction("CVPixelBufferLockBaseAddress")
    private val unlockBase = cv.getFunction("CVPixelBufferUnlockBaseAddress")
    private val baseAddress = cv.getFunction("CVPixelBufferGetBaseAddress")
    private val bytesPerRow = cv.getFunction("CVPixelBufferGetBytesPerRow")
    private val setAttachment = cv.getFunction("CVBufferSetAttachment")
    private val formatForImage = cm.getFunction("CMVideoFormatDescriptionCreateForImageBuffer")
    private val sampleForImage = cm.getFunction("CMSampleBufferCreateReadyWithImageBuffer")
    private val attachmentsArray = cm.getFunction("CMSampleBufferGetSampleAttachmentsArray")
    private val arrayValue = cf.getFunction("CFArrayGetValueAtIndex")
    private val dictSet = cf.getFunction("CFDictionarySetValue")
    private val release = cf.getFunction("CFRelease")
    private val cfTrue = cf.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0)
    private val displayImmediately = cm.getGlobalVariableAddress("kCMSampleAttachmentKey_DisplayImmediately").getPointer(0)
    private val alphaOpaque = cv.getGlobalVariableAddress("kCVImageBufferAlphaChannelIsOpaque").getPointer(0)

    private var ctx: Pointer? = null
    private var pool: Pointer? = null
    private val wake = Semaphore(0)


    private val onUpdate = PipCbUpdate { wake.release() }
    @Volatile private var running = false
    private var thread: Thread? = null
    private val pump = PipFramePump(this, size, System::nanoTime, stats)


    private val sizeMem = Memory(8).apply { setInt(0, size.width); setInt(4, size.height) }
    private val strideMem = Memory(8)
    private val formatMem = cString("bgr0")
    private val pbOut = Memory(8)
    private val fmtOut = Memory(8)
    private val sbOut = Memory(8)
    private val timing = Memory(72)
    private var queued = 0L


    override fun open(client: MpvClient): Boolean {
        val jna = client as? JnaMpvClient ?: return false
        val rc = jna.withHandle { handle ->
            val out = Memory(8).apply { clear() }
            val r = fCreate.invokeInt(arrayOf<Any?>(out, handle, renderParams(RENDER_PARAM_API_TYPE to cString("sw"))))
            if (r >= 0) {
                ctx = out.getPointer(0)
                fSetCb.invokeVoid(arrayOf<Any?>(ctx, onUpdate, null))
            }
            r
        } ?: -1
        if (rc < 0) return false
        makePool()
        return true
    }

    private fun makePool() {
        val attrs = ObjC.msg(ObjC.cls("NSMutableDictionary"), "dictionary")!!
        fun key(n: String) = cv.getGlobalVariableAddress(n).getPointer(0)
        fun num(v: Int) = ObjC.msg(ObjC.cls("NSNumber"), "numberWithInt:", v)
        ObjC.send(attrs, "setObject:forKey:", num(size.width), key("kCVPixelBufferWidthKey"))
        ObjC.send(attrs, "setObject:forKey:", num(size.height), key("kCVPixelBufferHeightKey"))
        ObjC.send(attrs, "setObject:forKey:", num(PIXEL_FORMAT_32BGRA), key("kCVPixelBufferPixelFormatTypeKey"))
        ObjC.send(attrs, "setObject:forKey:", ObjC.msg(ObjC.cls("NSDictionary"), "dictionary"), key("kCVPixelBufferIOSurfacePropertiesKey"))
        val out = Memory(8).apply { clear() }
        val rc = cv.getFunction("CVPixelBufferPoolCreate").invokeInt(arrayOf<Any?>(null, null, attrs, out))
        check(rc == 0) { "CVPixelBufferPoolCreate $rc" }
        pool = out.getPointer(0)
    }

    override fun start() {
        if (ctx == null || running) return
        running = true
        thread = Thread({ while (running) pump.step() }, "gugu-pip-frames").apply { isDaemon = true; start() }
    }

    override fun stop() {
        running = false
        wake.release()
        thread?.join(2_000)
        thread = null
    }

    override fun close() {
        stop()
        ctx?.let {
            fSetCb.invokeVoid(arrayOf<Any?>(it, null, null))
            fFree.invokeVoid(arrayOf<Any?>(it))
        }
        ctx = null
        pool?.let { release.invokeVoid(arrayOf<Any?>(it)) }
        pool = null
    }

    override fun awaitUpdate(timeoutMs: Long) {
        wake.tryAcquire(timeoutMs, TimeUnit.MILLISECONDS)
        wake.drainPermits()
    }

    override fun frameDue(): Boolean {
        if (!running) return false
        val c = ctx ?: return false
        return fUpdate.invokeLong(arrayOf<Any?>(c)) and RENDER_UPDATE_FRAME != 0L
    }

    override fun renderAndQueue(size: PipSize): Boolean {
        val c = ctx ?: return false
        pbOut.clear()
        if (poolCreatePixelBuffer.invokeInt(arrayOf<Any?>(null, pool, pbOut)) != 0) return false
        val pb = pbOut.getPointer(0) ?: return false
        try {
            lockBase.invokeInt(arrayOf<Any?>(pb, 0L))
            strideMem.setLong(0, bytesPerRow.invokeLong(arrayOf<Any?>(pb)))
            val rc = fRender.invokeInt(
                arrayOf<Any?>(
                    c,
                    renderParams(
                        RENDER_PARAM_SW_SIZE to sizeMem,
                        RENDER_PARAM_SW_FORMAT to formatMem,
                        RENDER_PARAM_SW_STRIDE to strideMem,
                        RENDER_PARAM_SW_POINTER to baseAddress.invokePointer(arrayOf<Any?>(pb)),
                    ),
                ),
            )
            unlockBase.invokeInt(arrayOf<Any?>(pb, 0L))
            if (rc < 0) return false

            setAttachment.invokeVoid(arrayOf<Any?>(pb, alphaOpaque, cfTrue, 1))
            fmtOut.clear()
            if (formatForImage.invokeInt(arrayOf<Any?>(null, pb, fmtOut)) != 0) return false
            val fmt = fmtOut.getPointer(0) ?: return false
            try {

                timing.clear()
                timing.setLong(24, System.nanoTime())
                timing.setInt(32, 1_000_000_000)
                timing.setInt(36, 1)
                sbOut.clear()
                if (sampleForImage.invokeInt(arrayOf<Any?>(null, pb, fmt, timing, sbOut)) != 0) return false
                val sb = sbOut.getPointer(0) ?: return false
                try {
                    val arr = attachmentsArray.invokePointer(arrayOf<Any?>(sb, 1))
                    if (arr != null) dictSet.invokeVoid(arrayOf<Any?>(arrayValue.invokePointer(arrayOf<Any?>(arr, 0L)), displayImmediately, cfTrue))

                    if (++queued % 60L == 0L && ObjC.msgLong(layer, "status") == LAYER_STATUS_FAILED) ObjC.send(layer, "flush")
                    ObjC.send(layer, "enqueueSampleBuffer:", sb)
                } finally {
                    release.invokeVoid(arrayOf<Any?>(sb))
                }
            } finally {
                release.invokeVoid(arrayOf<Any?>(fmt))
            }
        } finally {
            release.invokeVoid(arrayOf<Any?>(pb))
        }
        return true
    }
}






internal class MacPipHost(private val windowHandle: () -> Long?, private val events: Events) {
    interface Events {
        fun setPlaying(playing: Boolean)
        fun isPaused(): Boolean
        fun didStart()
        fun failed()
        fun didStop()


        fun restore(done: () -> Unit)


        fun range(): PipRange? = null


        fun skip(intervalSec: Double) {}
    }

    private val objc = NativeLibrary.getInstance("objc")
    private val cm = framework("CoreMedia")
    private var timebase: Pointer? = null
    var layer: Pointer? = null
        private set
    private var controller: Pointer? = null
    private var delegate: Pointer? = null


    private val v1 = PipCbV1 { _, sel, _ ->
        trace(selName(sel))
        when (selName(sel)) {
            "pictureInPictureControllerDidStartPictureInPicture:" -> events.didStart()
            "pictureInPictureControllerDidStopPictureInPicture:" -> events.didStop()
        }
    }
    private val failedCb = PipCbV2 { _, _, _, _ -> events.failed() }
    private val setPlaying = PipCbVByte { _, _, _, flag -> events.setPlaying(flag.toInt() != 0) }
    private val renderSize = PipCbVLong { _, _, _, _ -> }
    private val isPaused = PipCbRInt { _, _, _ -> trace("isPaused"); if (runCatching { events.isPaused() }.getOrDefault(false)) 1 else 0 }


    private val timeRange = PipCbRRange { _, _, _ -> trace("timeRange"); pipRangeStruct(runCatching { events.range() }.getOrNull()) }


    private val skip = PipCbV3 { _, _, _, time, block ->
        val sec = time?.let { PipTimeline.seconds(it.getLong(0), it.getInt(8), it.getInt(12)) } ?: 0.0
        trace("skip $sec")
        runCatching { events.skip(sec) }
        block?.let { callBlock(it) }
    }
    private val restore = PipCbV2 { _, _, _, block ->
        var called = false
        val done = {
            if (!called) {
                called = true

                trace("restore: completion(true), block=${block != null}")
                block?.let { Function.getFunction(it.getPointer(16)).invokeVoid(arrayOf<Any?>(it, 1)) }
                trace("restore: completion returned")
            }
        }
        runCatching { events.restore(done) }
        done()
    }


    val calls = java.util.concurrent.ConcurrentLinkedQueue<String>()
    fun trace(s: String) {
        calls += "%.3f %s".format(System.nanoTime() / 1e9, s)
        while (calls.size > 200) calls.poll()
    }

    private fun callBlock(block: Pointer) {
        Function.getFunction(block.getPointer(16)).invokeVoid(arrayOf<Any?>(block))
    }

    private fun selName(sel: Pointer?): String = sel?.let { objc.getFunction("sel_getName").invokePointer(arrayOf<Any?>(it))?.getString(0) } ?: ""

    private fun delegateClass(): Pointer {
        val name = "GuguPipDelegate"
        objc.getFunction("objc_getClass").invokePointer(arrayOf<Any>(name))?.let { return it }
        val c = objc.getFunction("objc_allocateClassPair").invokePointer(arrayOf<Any?>(ObjC.cls("NSObject"), name, 0L))!!
        fun add(selector: String, imp: Callback, types: String) = objc.getFunction("class_addMethod").invokeInt(arrayOf<Any?>(c, ObjC.sel(selector), imp, types))

        add("pictureInPictureController:setPlaying:", setPlaying, "v@:@B")
        add("pictureInPictureControllerTimeRangeForPlayback:", timeRange, "{?={?=qiIq}{?=qiIq}}@:@")
        add("pictureInPictureControllerIsPlaybackPaused:", isPaused, "B@:@")
        add("pictureInPictureController:didTransitionToRenderSize:", renderSize, "v@:@{?=ii}")
        add("pictureInPictureController:skipByInterval:completionHandler:", skip, "v@:@{?=qiIq}@?")

        for (s in listOf("WillStart", "DidStart", "WillStop", "DidStop")) add("pictureInPictureController${s}PictureInPicture:", v1, "v@:@")
        add("pictureInPictureController:failedToStartPictureInPictureWithError:", failedCb, "v@:@@")
        add("pictureInPictureController:restoreUserInterfaceForPictureInPictureStopWithCompletionHandler:", restore, "v@:@@?")
        for (p in listOf("AVPictureInPictureSampleBufferPlaybackDelegate", "AVPictureInPictureControllerDelegate")) {
            objc.getFunction("objc_getProtocol").invokePointer(arrayOf<Any>(p))?.let { objc.getFunction("class_addProtocol").invokeInt(arrayOf<Any?>(c, it)) }
        }
        objc.getFunction("objc_registerClassPair").invokeVoid(arrayOf<Any?>(c))
        return c
    }


    fun ensure(): Boolean = ObjC.onMain {
        if (controller != null) return@onMain true
        val host = hostLayer() ?: return@onMain false
        framework("AVFoundation")
        framework("AVKit")
        if (!ObjC.msgBool(ObjC.cls("AVPictureInPictureController"), "isPictureInPictureSupported")) return@onMain false
        val l = ObjC.msg(ObjC.msg(ObjC.cls("AVSampleBufferDisplayLayer"), "alloc")!!, "init")!!
        val b = ObjC.msgRect(host, "bounds")
        ObjC.transaction {
            ObjC.send(l, "setFrame:", ObjC.Rect(0.0, 0.0, b.w, b.h))
            ObjC.send(l, "setVideoGravity:", framework("AVFoundation").getGlobalVariableAddress("AVLayerVideoGravityResizeAspect").getPointer(0))
            ObjC.send(l, "setHidden:", 1)
            ObjC.send(host, "insertSublayer:atIndex:", l, 0)
        }
        layer = l
        val d = ObjC.msg(delegateClass(), "new")!!
        delegate = d
        val source = ObjC.msg(ObjC.msg(ObjC.cls("AVPictureInPictureControllerContentSource"), "alloc")!!, "initWithSampleBufferDisplayLayer:playbackDelegate:", l, d)!!
        val c = ObjC.msg(ObjC.msg(ObjC.cls("AVPictureInPictureController"), "alloc")!!, "initWithContentSource:", source)!!
        ObjC.send(c, "setDelegate:", d)

        ObjC.send(c, "setRequiresLinearPlayback:", 0)

        runCatching {
            val out = Memory(8).apply { clear() }
            val clock = cm.getFunction("CMClockGetHostTimeClock").invokePointer(arrayOf())
            if (cm.getFunction("CMTimebaseCreateWithSourceClock").invokeInt(arrayOf<Any?>(null, clock, out)) == 0) {
                timebase = out.getPointer(0)
                ObjC.send(l, "setControlTimebase:", timebase)
            }
        }
        controller = c
        true
    }


    fun sync(c: PipClock) {
        val tb = timebase ?: return
        val (sec, rate) = PipTimeline.timebase(c)
        runCatching {
            cm.getFunction("CMTimebaseSetTime").invokeInt(arrayOf<Any?>(tb, PipCMTimeStruct().apply { value = (sec * 1_000_000).toLong(); timescale = 1_000_000; flags = 1 }))
            cm.getFunction("CMTimebaseSetRate").invokeInt(arrayOf<Any?>(tb, rate))
        }
    }


    fun invalidate() = ObjC.onMainAsync { controller?.let { ObjC.send(it, "invalidatePlaybackState") } }


    fun show() = ObjC.onMain {
        val l = layer ?: return@onMain
        val b = hostLayer()?.let { ObjC.msgRect(it, "bounds") } ?: return@onMain
        ObjC.transaction {
            ObjC.send(l, "setFrame:", ObjC.Rect(0.0, 0.0, b.w, b.h))
            ObjC.send(l, "setHidden:", 0)
        }
    }


    fun hide() = ObjC.onMain {
        val l = layer ?: return@onMain
        ObjC.send(l, "flushAndRemoveImage")
        ObjC.transaction { ObjC.send(l, "setHidden:", 1) }
    }

    fun possible(): Boolean = ObjC.onMain { controller?.let { ObjC.msgBool(it, "isPictureInPicturePossible") } == true }
    fun active(): Boolean = ObjC.onMain { controller?.let { ObjC.msgBool(it, "isPictureInPictureActive") } == true }
    fun start() = ObjC.onMainAsync { controller?.let { ObjC.send(it, "startPictureInPicture") } }
    fun stop() = ObjC.onMainAsync { controller?.let { ObjC.send(it, "stopPictureInPicture") } }

    private fun hostLayer(): Pointer? {
        val handle = windowHandle()?.takeIf { it != 0L } ?: return null
        val content = ObjC.msg(Pointer(handle), "contentView") ?: return null
        return ObjC.msg(content, "layer")
    }
}







class MacPictureInPicture internal constructor(
    private val core: MpvAppleCore,
    private val libraryPath: String,
    window: () -> ComposeWindow?,
    private val log: (String) -> Unit = {},
) : PictureInPicture {
    private val state = mutableStateOf(false)
    override val active: Boolean get() = state.value


    @Volatile var playback: PipPlayback? = null

    private val worker = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "gugu-pip").apply { isDaemon = true } }
    private val session = PipSessionState()
    private val stats = PipFrameStats()
    @Volatile private var busy = false
    @Volatile private var tRequest = 0L
    @Volatile private var tStarted = 0L
    @Volatile private var lastEnterMs: Double? = null
    @Volatile private var lastEnd: PipEnd? = null
    @Volatile private var lastError: String? = null

    private val host: MacPipHost = MacPipHost({ window()?.windowHandle }, object : MacPipHost.Events {
        override fun setPlaying(playing: Boolean) {
            worker.execute { if (playing) play() else pause() }
        }

        override fun isPaused(): Boolean = playback?.paused ?: false

        override fun range(): PipRange? = PipTimeline.range(playback?.durationMs)

        override fun skip(intervalSec: Double) {
            worker.execute { skipBy(intervalSec) }
        }

        override fun didStart() {
            tStarted = System.nanoTime()
            state.value = true
            worker.execute { startClock() }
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
            worker.execute {
                runCatching { runBlocking { core.pictureBack() } }
                if (end == PipEnd.Closed) pause()
                runCatching { host().hide() }
                state.value = false
            }
        }

        override fun restore(done: () -> Unit) {
            session.restore()
            log("pip: system asks to restore the window")



            worker.execute {
                runCatching { runBlocking { core.pictureBack() } }
                state.value = false
            }
            done()
        }
    })

    private fun host(): MacPipHost = host


    private fun clock(): PipClock? = playback?.let { p -> PipClock(p.positionMs ?: 0.0, p.durationMs, p.paused, p.rate) }

    private var told: PipClock? = null
    private var toldAt = 0L


    private fun syncClock(force: Boolean = false) {
        val c = clock() ?: return
        val now = System.nanoTime()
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
        toldAt = System.nanoTime()
    }






    private var clockJob: java.util.concurrent.ScheduledFuture<*>? = null

    private fun startClock() {
        if (clockJob != null) return
        clockJob = worker.scheduleWithFixedDelay({
            if (state.value) runCatching { syncClock() } else stopClock()
        }, CLOCK_MS, CLOCK_MS, TimeUnit.MILLISECONDS)
    }

    private fun stopClock() {
        clockJob?.cancel(false)
        clockJob = null
    }

    init {

        core.onPictureAwayEnded = {
            session.stopRequested()
            host.stop()
        }
    }

    private fun play() {
        playback?.play() ?: runCatching { runBlocking { core.invoke(com.gugugaga.app.player.NativeCommand.Play) } }
    }

    private fun pause() {
        playback?.pause() ?: runCatching { runBlocking { core.invoke(com.gugugaga.app.player.NativeCommand.Pause) } }
    }


    override fun toggle() {

        if (state.value) {
            session.stopRequested()
            host.stop()

            worker.schedule({
                if (state.value && !runCatching { host.active() }.getOrDefault(false)) {
                    runCatching { runBlocking { core.pictureBack() } }
                    runCatching { host.hide() }
                    state.value = false
                }
            }, STOP_GRACE_MS, TimeUnit.MILLISECONDS)
            return
        }
        if (busy) return
        busy = true
        worker.execute {
            try {
                enter()
            } catch (e: Throwable) {
                lastError = e.message ?: e::class.simpleName
                log("pip: ${lastError}")
                runCatching { runBlocking { core.pictureBack() } }
                runCatching { host.hide() }
            } finally {
                busy = false
            }
        }
    }


    private fun enter() {
        tRequest = System.nanoTime()
        tStarted = 0L
        lastError = null
        lastEnd = null
        if (!runBlocking { core.hasPicture() }) {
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
        val away = runBlocking { core.pictureAway { size -> JnaPipFrameSink(libraryPath, size, layer, stats) } }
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
            runBlocking { core.pictureBack() }
            host.hide()
            return
        }
        waitFor(START_MS) { stats.snapshot().frames > 0 }
        val first = stats.snapshot().firstNanos
        lastEnterMs = (maxOf(tStarted, first ?: tStarted) - tRequest) / 1e6
        log("pip: in the small window %.0f ms after the request".format(lastEnterMs))
    }

    private fun waitFor(ms: Long, ok: () -> Boolean): Boolean {
        val end = System.nanoTime() + ms * 1_000_000
        while (System.nanoTime() < end) {
            if (runCatching(ok).getOrDefault(false)) return true
            Thread.sleep(15)
        }
        return runCatching(ok).getOrDefault(false)
    }


    data class Report(
        val active: Boolean,
        val enterMs: Double?,
        val frames: Int,
        val maxGapMs: Double,
        val hitches: Int,
        val renderErrors: Int,
        val lastEnd: PipEnd?,
        val error: String?,
    )

    fun report(): Report {
        val s = stats.snapshot()
        return Report(state.value, lastEnterMs, s.frames, s.maxGapMs, s.hitches, s.errors, lastEnd, lastError)
    }


    fun delegateCalls(): List<String> = host.calls.toList()


    fun resetStats() = stats.reset()

    companion object {
        private const val POSSIBLE_MS = 1_500L
        private const val START_MS = 5_000L
        private const val STOP_GRACE_MS = 3_000L
        private const val CLOCK_MS = 500L


        internal fun supported(libraryPath: String): Boolean = runCatching {
            framework("AVFoundation")
            framework("AVKit")
            val objc = NativeLibrary.getInstance("objc")
            val lookUp = objc.getFunction("objc_lookUpClass")
            lookUp.invokePointer(arrayOf<Any>("AVPictureInPictureControllerContentSource")) != null &&
                lookUp.invokePointer(arrayOf<Any>("AVSampleBufferDisplayLayer")) != null &&
                NativeLibrary.getInstance(libraryPath).getFunction("mpv_render_context_create") != null
        }.getOrDefault(false)
    }
}
