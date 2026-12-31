package com.gugaart.desktop.mac

import com.gugaart.ui.player.showsPaused
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.floor








internal data class NowPlayingState(
    val itemId: String,
    val title: String,
    val subtitle: String,
    val durationMs: Double,
    val positionMs: Double,
    val paused: Boolean,
    val buffering: Boolean,
    val rate: Double,
    val canNext: Boolean,
    val canPrev: Boolean,
)


internal enum class NowPlayingKey(val symbol: String) {
    Title("MPMediaItemPropertyTitle"),
    Artist("MPMediaItemPropertyArtist"),
    Duration("MPMediaItemPropertyPlaybackDuration"),
    Artwork("MPMediaItemPropertyArtwork"),
    Elapsed("MPNowPlayingInfoPropertyElapsedPlaybackTime"),
    Rate("MPNowPlayingInfoPropertyPlaybackRate"),
    DefaultRate("MPNowPlayingInfoPropertyDefaultPlaybackRate"),
    MediaType("MPNowPlayingInfoPropertyMediaType"),
}


internal object NowPlayingInfo {

    const val MEDIA_TYPE_VIDEO = 2L


    const val DRIFT_MS = 1_500.0


    fun effectiveRate(s: NowPlayingState): Double = if (s.paused || s.buffering) 0.0 else s.rate





    fun info(s: NowPlayingState, artwork: Any? = null): Map<NowPlayingKey, Any> = buildMap {
        put(NowPlayingKey.Title, s.title)
        if (s.subtitle.isNotEmpty()) put(NowPlayingKey.Artist, s.subtitle)
        if (s.durationMs > 0) put(NowPlayingKey.Duration, s.durationMs / 1000.0)
        put(NowPlayingKey.Elapsed, floor(s.positionMs.coerceAtLeast(0.0) / 1000.0))
        put(NowPlayingKey.Rate, effectiveRate(s))
        put(NowPlayingKey.DefaultRate, s.rate)
        put(NowPlayingKey.MediaType, MEDIA_TYPE_VIDEO)
        if (artwork != null) put(NowPlayingKey.Artwork, artwork)
    }


    fun needsPublish(last: NowPlayingState?, lastAtMs: Long, now: NowPlayingState, nowMs: Long): Boolean {
        if (last == null) return true
        if (last.copy(positionMs = 0.0) != now.copy(positionMs = 0.0)) return true
        val expected = last.positionMs + (nowMs - lastAtMs) * effectiveRate(last)
        return abs(now.positionMs - expected) > DRIFT_MS
    }


    fun stateOf(snap: PlayerSnapshot, clock: ClockSnapshot): NowPlayingState? {
        if (snap.itemId.isEmpty() || snap.title.isEmpty() || snap.phase == PlayPhase.Error) return null
        return NowPlayingState(
            itemId = snap.itemId,
            title = snap.title,
            subtitle = snap.subtitle,
            durationMs = clock.durationMs,
            positionMs = clock.positionMs,
            paused = showsPaused(snap, clock),
            buffering = clock.buffering,
            rate = clock.rate,
            canNext = snap.next != null,
            canPrev = snap.prev != null,
        )
    }
}


internal sealed interface RemoteCommand {
    data object Play : RemoteCommand
    data object Pause : RemoteCommand
    data object Toggle : RemoteCommand
    data object Next : RemoteCommand
    data object Previous : RemoteCommand
    data class Seek(val positionMs: Double) : RemoteCommand
}


internal interface NowPlayingCenter {

    fun publish(state: NowPlayingState, artwork: ByteArray?)


    fun commands(handler: (RemoteCommand) -> Unit)


    fun clear()
}





internal class MacNowPlaying(
    private val scope: CoroutineScope,
    private val center: NowPlayingCenter,

    private val artworkUrl: (PlayerSnapshot) -> String?,
    private val fetch: suspend (String) -> ByteArray?,
    private val onEventThread: (() -> Unit) -> Unit = { javax.swing.SwingUtilities.invokeLater(it) },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var attached: PlayController? = null
    private var job: Job? = null


    @Synchronized
    fun attach(
        controller: PlayController,
        play: () -> Unit = controller::play,
        toggle: () -> Unit = controller::togglePlay,
        seek: (Double) -> Unit = controller::seekTo,
        pause: () -> Unit = controller::pause,
        next: () -> Unit = { controller.playNext() },
        prev: () -> Unit = controller::playPrev,
        halted: Flow<Boolean> = flowOf(false),
        fill: (PlayerSnapshot) -> PlayerSnapshot = { it },
    ) {
        if (attached === controller) return
        detach()
        attached = controller
        center.commands { c ->
            onEventThread {
                if (attached === controller) when (c) {
                    RemoteCommand.Play -> play()
                    RemoteCommand.Pause -> pause()
                    RemoteCommand.Toggle -> toggle()
                    RemoteCommand.Next -> next()
                    RemoteCommand.Previous -> prev()
                    is RemoteCommand.Seek -> seek(c.positionMs)
                }
            }
        }

        job = scope.launch(kotlinx.coroutines.Dispatchers.Default.limitedParallelism(1)) {
            var last: NowPlayingState? = null
            var lastAt = 0L
            var artFor: String? = null
            var art: ByteArray? = null
            var artJob: Job? = null
            combine(controller.snapshot, controller.clock, halted) { s, c, h -> Triple(s, c, h) }.conflate().collect { (snap, clock, held) ->

                val secret = com.gugaart.ui.player.PrivatePlay.covers(snap)
                val state = NowPlayingInfo.stateOf(fill(snap), clock)?.let { if (held) it.copy(paused = true) else it }
                    ?.let { if (secret) it.copy(title = com.gugaart.ui.player.PRIVATE_VIDEO, subtitle = "") else it } ?: return@collect

                val cover = if (secret) com.gugaart.ui.player.PRIVATE_VIDEO else state.itemId
                if (artFor != cover) {

                    artFor = cover
                    art = null
                    artJob?.cancel()
                    val url = runCatching { artworkUrl(snap) }.getOrNull()
                    if (url != null) artJob = launch {
                        val bytes = runCatching { fetch(url) }.getOrNull() ?: return@launch
                        if (artFor == cover) {
                            art = bytes
                            last?.let {
                                val again = it.copy(positionMs = controller.clock.value.positionMs)
                                last = again
                                lastAt = now()
                                center.publish(again, art)
                            }
                        }
                    }
                }
                val t = now()
                if (NowPlayingInfo.needsPublish(last, lastAt, state, t)) {
                    last = state
                    lastAt = t
                    center.publish(state, art)
                }
            }
        }
    }

    @Synchronized
    fun detach() {
        if (attached == null) return
        attached = null
        job?.cancel()
        job = null
        center.clear()
    }
}










internal object SystemNowPlayingCenter : NowPlayingCenter {
    private const val PLAYING = 1L
    private const val PAUSED = 2L
    private const val STOPPED = 3L


    private const val SUCCESS = 0L
    private const val FAILED = 200L

    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val system by lazy { NativeLibrary.getInstance("System") }
    private val mediaPlayer by lazy { NativeLibrary.getInstance("/System/Library/Frameworks/MediaPlayer.framework/MediaPlayer") }
    private val msgSend: Function by lazy { objc.getFunction("objc_msgSend") }
    private val selectors = ConcurrentHashMap<String, Pointer>()

    private fun cls(name: String): Pointer = objc.getFunction("objc_getClass").invokePointer(arrayOf<Any>(name)) ?: error("no Objective-C class $name")
    private fun sel(name: String): Pointer = selectors.getOrPut(name) { objc.getFunction("sel_registerName").invokePointer(arrayOf<Any>(name)) }
    private fun pack(target: Pointer, selector: String, args: Array<out Any?>): Array<Any?> =
        arrayOfNulls<Any?>(args.size + 2).also { it[0] = target; it[1] = sel(selector); args.copyInto(it, 2) }

    private fun msg(target: Pointer, selector: String, vararg args: Any?): Pointer? = msgSend.invokePointer(pack(target, selector, args))
    private fun send(target: Pointer, selector: String, vararg args: Any?) { msgSend.invokeVoid(pack(target, selector, args)) }
    private fun msgDouble(target: Pointer, selector: String): Double = msgSend.invokeDouble(pack(target, selector, emptyArray()))
    private fun msgLong(target: Pointer, selector: String): Long = msgSend.invokeLong(pack(target, selector, emptyArray()))
    private fun nsString(s: String): Pointer = msg(cls("NSString"), "stringWithUTF8String:", s)!!
    private fun constant(symbol: String): Pointer = mediaPlayer.getGlobalVariableAddress(symbol).getPointer(0)

    fun interface Work : Callback {
        fun invoke(ctx: Pointer?)
    }

    private val pending = ConcurrentHashMap<Long, Work>()
    private val seq = AtomicLong()


    private fun onMain(block: () -> Unit) {
        val id = seq.incrementAndGet()
        val work = Work {
            pending.remove(id)
            runCatching {
                mediaPlayer
                block()
            }.onFailure { System.err.println("GuguPlayer [nowplaying] ${it::class.simpleName}: ${it.message}") }
        }
        pending[id] = work
        system.getFunction("dispatch_async_f").invokeVoid(arrayOf<Any?>(system.getGlobalVariableAddress("_dispatch_main_q"), null, work))
    }



    fun interface Action : Callback {
        fun invoke(self: Pointer?, cmd: Pointer?, event: Pointer?): Long
    }

    private val commandSelectors = listOf(
        "playCommand" to "guguPlay:",
        "pauseCommand" to "guguPause:",
        "togglePlayPauseCommand" to "guguToggle:",
        "nextTrackCommand" to "guguNext:",
        "previousTrackCommand" to "guguPrevious:",
        "changePlaybackPositionCommand" to "guguSeek:",
    )

    @Volatile private var handler: ((RemoteCommand) -> Unit)? = null
    private var target: Pointer? = null
    private var registered = false


    private val action = Action { _, cmd, event ->
        val h = handler ?: return@Action FAILED
        val command = when (cmd) {
            sel("guguPlay:") -> RemoteCommand.Play
            sel("guguPause:") -> RemoteCommand.Pause
            sel("guguToggle:") -> RemoteCommand.Toggle
            sel("guguNext:") -> RemoteCommand.Next
            sel("guguPrevious:") -> RemoteCommand.Previous
            sel("guguSeek:") -> event?.let { RemoteCommand.Seek(msgDouble(it, "positionTime") * 1000.0) }
            else -> null
        } ?: return@Action FAILED
        runCatching { h(command) }
        SUCCESS
    }


    private fun target(): Pointer {
        target?.let { return it }
        val name = "GuguNowPlayingTarget"
        var c = objc.getFunction("objc_getClass").invokePointer(arrayOf<Any>(name))
        if (c == null) {
            c = objc.getFunction("objc_allocateClassPair").invokePointer(arrayOf<Any?>(cls("NSObject"), name, 0L)) ?: error("objc_allocateClassPair")

            for ((_, s) in commandSelectors) objc.getFunction("class_addMethod").invokeInt(arrayOf<Any?>(c, sel(s), action, "q@:@"))
            objc.getFunction("objc_registerClassPair").invokeVoid(arrayOf<Any?>(c))
        }
        return msg(c, "new")!!.also { target = it }
    }

    override fun commands(handler: (RemoteCommand) -> Unit) {
        this.handler = handler
        onMain {
            if (registered) return@onMain
            val center = msg(cls("MPRemoteCommandCenter"), "sharedCommandCenter")!!
            val t = target()
            for ((command, s) in commandSelectors) {
                val c = msg(center, command)!!
                send(c, "addTarget:action:", t, sel(s))
                send(c, "setEnabled:", 1)
            }
            registered = true
        }
    }



    fun interface ImageForSize : Callback {
        fun invoke(block: Pointer?, width: Double, height: Double): Pointer?
    }


    @Volatile private var image: Pointer? = null
    private var imageOf: ByteArray? = null
    private var artwork: Pointer? = null
    private val imageForSize = ImageForSize { _, _, _ -> image }


    private val block: Memory by lazy {
        val descriptor = Memory(16).apply { setLong(0, 0); setLong(8, 32) }
        Memory(32 + 16).apply {
            setPointer(0, system.getGlobalVariableAddress("_NSConcreteGlobalBlock"))
            setInt(8, 1 shl 28)
            setInt(12, 0)
            setPointer(16, CallbackReference.getFunctionPointer(imageForSize))

            write(32, descriptor.getByteArray(0, 16), 0, 16)
            setPointer(24, share(32))
        }
    }


    private fun artworkFor(bytes: ByteArray?): Pointer? {
        if (bytes === imageOf) return artwork
        imageOf = bytes
        val old = image
        val oldArtwork = artwork
        image = null
        artwork = null
        if (bytes != null) {
            val mem = Memory(bytes.size.toLong()).apply { write(0, bytes, 0, bytes.size) }
            val data = msg(cls("NSData"), "dataWithBytes:length:", mem, bytes.size.toLong())
            val img = data?.let { msg(msg(cls("NSImage"), "alloc")!!, "initWithData:", it) }
            if (img != null) {
                val w = msgSizeWidth(img)
                image = img
                artwork = msg(msg(cls("MPMediaItemArtwork"), "alloc")!!, "initWithBoundsSize:requestHandler:", w.first, w.second, block)
            }
        }
        oldArtwork?.let { send(it, "release") }
        old?.let { send(it, "release") }
        return artwork
    }


    private fun msgSizeWidth(img: Pointer): Pair<Double, Double> {
        val reps = msg(img, "representations")
        val rep = reps?.takeIf { msgLong(it, "count") > 0 }?.let { msg(it, "objectAtIndex:", 0L) }
        val w = rep?.let { msgLong(it, "pixelsWide") } ?: 0L
        val h = rep?.let { msgLong(it, "pixelsHigh") } ?: 0L
        return if (w > 0 && h > 0) w.toDouble() to h.toDouble() else 600.0 to 900.0
    }



    private fun toObject(v: Any): Pointer = when (v) {
        is String -> nsString(v)
        is Double -> msg(cls("NSNumber"), "numberWithDouble:", v)!!
        is Long -> msg(cls("NSNumber"), "numberWithLongLong:", v)!!
        is Pointer -> v
        else -> error("unsupported now-playing value ${v::class.simpleName}")
    }

    override fun publish(state: NowPlayingState, artwork: ByteArray?) {
        onMain {
            val info = NowPlayingInfo.info(state, artworkFor(artwork))
            val dict = msg(cls("NSMutableDictionary"), "dictionary")!!
            for ((k, v) in info) send(dict, "setObject:forKey:", toObject(v), constant(k.symbol))
            val center = msg(cls("MPNowPlayingInfoCenter"), "defaultCenter")!!
            send(center, "setNowPlayingInfo:", dict)
            send(center, "setPlaybackState:", if (state.paused) PAUSED else PLAYING)
            val commands = msg(cls("MPRemoteCommandCenter"), "sharedCommandCenter")!!
            send(msg(commands, "nextTrackCommand")!!, "setEnabled:", if (state.canNext) 1 else 0)
            send(msg(commands, "previousTrackCommand")!!, "setEnabled:", if (state.canPrev) 1 else 0)
        }
    }

    override fun clear() {
        handler = null
        onMain {
            val center = msg(cls("MPNowPlayingInfoCenter"), "defaultCenter")!!
            send(center, "setNowPlayingInfo:", null as Pointer?)
            send(center, "setPlaybackState:", STOPPED)
            if (registered) {
                registered = false
                val commands = msg(cls("MPRemoteCommandCenter"), "sharedCommandCenter")!!
                val t = target()
                for ((command, _) in commandSelectors) {
                    val c = msg(commands, command)!!
                    send(c, "removeTarget:", t)
                    send(c, "setEnabled:", 0)
                }
            }
            artworkFor(null)
        }
    }


    internal fun readBack(timeoutMs: Long = 3_000): Pair<Int, Long>? {
        val done = java.util.concurrent.CompletableFuture<Pair<Int, Long>>()
        onMain {
            val center = msg(cls("MPNowPlayingInfoCenter"), "defaultCenter")!!
            val info = msg(center, "nowPlayingInfo")
            done.complete((info?.let { msgLong(it, "count").toInt() } ?: 0) to msgLong(center, "playbackState"))
        }
        return runCatching { done.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
    }





    internal fun readBackInfo(timeoutMs: Long = 3_000): Map<String, String>? {
        val done = java.util.concurrent.CompletableFuture<Map<String, String>>()
        onMain {
            val center = msg(cls("MPNowPlayingInfoCenter"), "defaultCenter")!!
            val info = msg(center, "nowPlayingInfo")
            val out = LinkedHashMap<String, String>()
            fun utf8(p: Pointer?): String = p?.let { msg(it, "UTF8String") }?.getString(0, "UTF-8").orEmpty()
            if (info != null) {
                val keys = msg(info, "allKeys")!!
                for (i in 0 until msgLong(keys, "count")) {
                    val k = msg(keys, "objectAtIndex:", i) ?: continue
                    val v = msg(info, "objectForKey:", k)
                    out[utf8(k)] = when {
                        v == null -> ""
                        (msgSend.invokeLong(pack(v, "isKindOfClass:", arrayOf(cls("NSString")))) and 0xff) != 0L -> utf8(v)
                        (msgSend.invokeLong(pack(v, "isKindOfClass:", arrayOf(cls("NSNumber")))) and 0xff) != 0L -> utf8(msg(v, "stringValue"))
                        else -> objc.getFunction("object_getClassName").invokePointer(arrayOf<Any>(v))?.getString(0).orEmpty()
                    }
                }
            }
            done.complete(out)
        }
        return runCatching { done.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
    }


    internal fun commandsEnabled(timeoutMs: Long = 3_000): String? {
        val done = java.util.concurrent.CompletableFuture<String>()
        onMain {
            if (!registered) { done.complete(""); return@onMain }
            val center = msg(cls("MPRemoteCommandCenter"), "sharedCommandCenter")!!
            done.complete(commandSelectors.joinToString(" ") { (command, _) -> "${command.removeSuffix("Command")}=${msgLong(msg(center, command)!!, "isEnabled") and 0xff}" })
        }
        return runCatching { done.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }


    internal fun deliver(selector: String, timeoutMs: Long = 3_000): Long? {
        val done = java.util.concurrent.CompletableFuture<Long>()
        onMain { done.complete(msgSend.invokeLong(arrayOf<Any?>(target(), sel(selector), null))) }
        return runCatching { done.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()
    }


    internal fun artworkWidth(timeoutMs: Long = 3_000): Long? {
        val done = java.util.concurrent.CompletableFuture<Long>()
        onMain {
            val a = artwork
            val img = a?.let { msg(it, "imageWithSize:", 300.0, 300.0) }
            done.complete(img?.let { msgSizeWidth(it).first.toLong() } ?: -1L)
        }
        return runCatching { done.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) }.getOrNull()?.takeIf { it >= 0 }
    }
}
