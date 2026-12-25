package com.gugugaga.nativeapp.player

import com.gugugaga.app.player.PlayerTrack
import com.gugugaga.app.player.PlayerTracks
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong




















object MpvObserved {
    val DOUBLES = listOf("time-pos", "duration", "speed", "demuxer-cache-time")
    val INTS = listOf("video-params/dw", "video-params/dh", "width", "height")
}





class MpvStateCache {
    @Volatile var timePos: Double? = null
        private set
    @Volatile var duration: Double? = null
        private set
    @Volatile var speed: Double? = null
        private set
    @Volatile var cacheTime: Double? = null
        private set
    @Volatile private var dw: Int? = null
    @Volatile private var dh: Int? = null
    @Volatile private var width: Int? = null
    @Volatile private var height: Int? = null


    fun onDouble(name: String, value: Double): Boolean {
        when (name) {
            "time-pos" -> timePos = value
            "duration" -> duration = value
            "speed" -> speed = value
            "demuxer-cache-time" -> cacheTime = value
            else -> return false
        }
        return true
    }

    fun onLong(name: String, value: Long): Boolean {
        val v = value.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
        when (name) {
            "video-params/dw" -> dw = v
            "video-params/dh" -> dh = v
            "width" -> width = v
            "height" -> height = v
            else -> return false
        }
        return true
    }


    fun onUnset(name: String) {
        when (name) {
            "time-pos" -> timePos = null
            "duration" -> duration = null
            "speed" -> speed = null
            "demuxer-cache-time" -> cacheTime = null
            "video-params/dw" -> dw = null
            "video-params/dh" -> dh = null
            "width" -> width = null
            "height" -> height = null
        }
    }


    fun clearForLoad() {
        timePos = null
        duration = null
        cacheTime = null
        dw = null
        dh = null
        width = null
        height = null
    }


    val videoAspect: Float
        get() {
            val w = dw ?: width ?: return 0f
            val h = dh ?: height ?: return 0f
            return if (w > 0 && h > 0) w.toFloat() / h else 0f
        }
}






object MpvTrackList {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parse(text: String?): PlayerTracks? {
        if (text.isNullOrBlank()) return null
        val arr = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonArray ?: return null
        val audio = ArrayList<PlayerTrack>()
        val subs = ArrayList<PlayerTrack>()
        val video = ArrayList<PlayerTrack>()
        for (el in arr) {
            val o = el as? JsonObject ?: continue
            fun str(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
            fun int(k: String) = (o[k] as? JsonPrimitive)?.intOrNull
            fun flag(k: String) = (o[k] as? JsonPrimitive)?.booleanOrNull == true
            val type = str("type") ?: continue
            val tid = int("id") ?: continue
            val lang = normalizeLang(str("lang"))
            val title = str("title")?.takeIf { it.isNotBlank() }
            val codec = str("codec")?.lowercase(Locale.ROOT)
            val isDefault = flag("default")
            val selected = flag("selected")
            val external = flag("external")
            when (type) {
                "audio" -> {
                    val ch = int("demux-channel-count")?.takeIf { it > 0 }
                    audio += PlayerTrack(TrackIds.mpv('a', tid), "audio", title ?: describeTrack(lang, codec, ch), lang, codec, ch, isDefault, selected, external)
                }
                "sub" -> subs += PlayerTrack(TrackIds.mpv('s', tid), "subtitle", title ?: describeTrack(lang, codec, null), lang, codec, null, isDefault, selected, external)
                "video" -> {
                    if (flag("albumart")) continue
                    val w = int("demux-w")
                    val h = int("demux-h")
                    val label = title ?: if (w != null && h != null) "${w}x$h ${codec ?: ""}".trim() else (codec ?: "video")
                    video += PlayerTrack(TrackIds.mpv('v', tid), "video", label, null, codec, null, isDefault, selected, external)
                }
            }
        }
        return PlayerTracks(audio, subs, video)
    }
}









class MpvCallQueue(
    executor: Executor? = null,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val slowMs: Long = 250,
    private val onSlow: (String, Long) -> Unit = { _, _ -> },
    private val onError: (String, Throwable) -> Unit = { _, _ -> },
) {
    private val owned: ExecutorService? = if (executor == null) newWorker() else null
    private val executor: Executor = executor ?: owned!!


    private val closing = AtomicBoolean(false)

    private val closed = AtomicBoolean(false)
    private val queued = AtomicLong(0)


    val pending: Long get() = queued.get()

    val isClosing: Boolean get() = closing.get()


    fun submit(label: String, block: () -> Unit): Boolean {
        if (closing.get()) return false
        enqueue(label, block)
        return true
    }


    fun close(label: String, block: () -> Unit) {
        if (!closing.compareAndSet(false, true)) return
        enqueue(label) {
            try {
                block()
            } finally {
                closed.set(true)
                owned?.shutdown()
            }
        }
    }





    fun submitAndWait(label: String, timeoutMs: Long, block: () -> Unit): Boolean {
        val done = CountDownLatch(1)
        val accepted = submit(label) {
            try {
                block()
            } finally {
                done.countDown()
            }
        }
        if (!accepted) return true
        return done.await(timeoutMs, TimeUnit.MILLISECONDS)
    }

    private fun enqueue(label: String, block: () -> Unit) {
        queued.incrementAndGet()
        executor.execute {
            try {
                if (closed.get()) return@execute
                val t0 = clock()
                try {
                    block()
                } catch (t: Throwable) {
                    onError(label, t)
                }
                val ms = clock() - t0
                if (ms >= slowMs) onSlow(label, ms)
            } finally {
                queued.decrementAndGet()
            }
        }
    }

    companion object {
        private val ids = AtomicLong(0)


        private fun newWorker(): ExecutorService {
            val n = ids.incrementAndGet()
            return Executors.newSingleThreadExecutor { r -> Thread(r, "gugu-mpv-cmd-$n").apply { isDaemon = true } }
        }
    }
}
