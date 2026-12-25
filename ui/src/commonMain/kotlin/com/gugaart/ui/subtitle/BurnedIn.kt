package com.gugaart.ui.subtitle

import androidx.compose.ui.graphics.ImageBitmap
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.framePace
import com.gugaart.ui.tvbox.TvBoxPlaying
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.app.player.extrapolate
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EngineId
import com.gugugaga.core.MediaSourceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.time.TimeSource












internal data class TextStrip(val strokes: Int, val center: Float, val row: Float)

internal const val BURNED_SAMPLE_WIDTH = 480
private const val MIN_STROKES = 40
private const val MAX_OFF_CENTER = 0.1f
private const val SAME_ROW = 0.08f


internal fun textStrip(argb: IntArray, w: Int, h: Int): TextStrip {
    if (w < 80 || h < 40) return TextStrip(0, 0f, 0f)
    fun luma(x: Int, y: Int): Int {
        val c = argb[y * w + x]
        return ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
    }
    val x0 = (w * 0.12f).toInt()
    val y0 = (h * 0.6f).toInt()
    val y1 = (h * 0.985f).toInt()
    val count = IntArray(y1 - y0)
    val sum = LongArray(y1 - y0)
    for (y in y0 until y1) for (x in x0 until w - x0) {
        val v = luma(x, y)
        if (v <= 110) continue
        if (v - minOf(luma(x - 1, y), luma(x - 2, y)) <= 45 || v - minOf(luma(x + 1, y), luma(x + 2, y)) <= 45) continue
        count[y - y0]++
        sum[y - y0] += x.toLong()
    }
    val band = maxOf(h / 30, 3)
    var best = 0
    var at = 0
    for (i in 0..count.size - band) {
        var n = 0
        for (k in i until i + band) n += count[k]
        if (n > best) {
            best = n
            at = i
        }
    }
    if (best == 0) return TextStrip(0, 0f, 0f)
    var s = 0L
    for (k in at until at + band) s += sum[k]

    return TextStrip((best * (BURNED_SAMPLE_WIDTH.toFloat() / w) * (BURNED_SAMPLE_WIDTH.toFloat() / w)).toInt(), s.toFloat() / best / w, (y0 + at + band / 2f) / h)
}

internal enum class BurnedVerdict { Unknown, Burned, Clean }


internal class BurnedWatch(cues: List<Cue>) {

    data class Spot(val talking: Boolean, val id: Int)

    private val spans: List<LongRange> = buildList {
        for (c in cues.filter { it.endMs > it.startMs }.sortedBy { it.startMs }) {
            val last = lastOrNull()
            if (last != null && c.startMs <= last.last) set(lastIndex, last.first..maxOf(last.last, c.endMs)) else add(c.startMs..c.endMs)
        }
    }
    private val seen = HashSet<Spot>()
    private val talking = ArrayList<TextStrip>()
    private val quiet = ArrayList<TextStrip>()


    fun spotAt(ms: Long): Spot? {
        val i = spans.indexOfLast { it.first <= ms }
        val spot = when {
            i < 0 -> if (spans.isNotEmpty() && ms < spans[0].first - EDGE_MS) Spot(false, -1) else null
            ms <= spans[i].last -> if (ms >= spans[i].first + EDGE_MS && ms <= spans[i].last - EDGE_MS) Spot(true, i) else null
            else -> if (ms >= spans[i].last + EDGE_MS && ms <= (spans.getOrNull(i + 1)?.first ?: Long.MAX_VALUE) - EDGE_MS) Spot(false, i) else null
        }

        return spot?.takeIf { it !in seen && (it.talking || quiet.size < talking.size + 2) }
    }

    fun add(spot: Spot, look: TextStrip) {
        if (seen.add(spot)) (if (spot.talking) talking else quiet).add(look)
    }

    val verdict: BurnedVerdict
        get() {

            val rows = talking.filter(::reads).map { it.row }.sorted()
            val row = rows.getOrNull(rows.size / 2) ?: 0f
            fun hit(t: TextStrip) = reads(t) && abs(t.row - row) <= SAME_ROW
            val on = talking.count(::hit)
            val off = quiet.count(::hit)
            return when {
                on >= 3 && on * 4 >= talking.size * 3 && quiet.size > off && off * 3 <= quiet.size -> BurnedVerdict.Burned
                talking.size >= 4 && on * 2 < talking.size -> BurnedVerdict.Clean
                talking.size >= MAX_LOOKS -> BurnedVerdict.Clean
                else -> BurnedVerdict.Unknown
            }
        }


    fun line(): String = "有话 " + talking.joinToString(" ", transform = ::brief) + "，没话 " + quiet.joinToString(" ", transform = ::brief)

    private fun brief(t: TextStrip) = "${t.strokes}@${(t.row * 100).toInt()}/${(t.center * 100).toInt()}"

    private fun reads(t: TextStrip) = t.strokes >= MIN_STROKES && abs(t.center - 0.5f) <= MAX_OFF_CENTER

    private companion object {

        const val EDGE_MS = 350L
        const val MAX_LOOKS = 14
    }
}


internal object BurnedIn {
    private const val KEEP = 200
    private val known = LinkedHashSet<String>()

    private fun keyOf(item: BaseItemDto, source: MediaSourceInfo?): String {
        val ref = TvBoxRef.parse(item.id) ?: return item.id + "|" + source?.id
        val now = TvBoxPlaying.of(item.id)
        val at = now?.source ?: ref
        return listOf("tvb", at.sub, at.site, at.vod, now?.line ?: ref.line).joinToString("|")
    }

    fun has(item: BaseItemDto, source: MediaSourceInfo?): Boolean = keyOf(item, source) in known

    fun remember(item: BaseItemDto, source: MediaSourceInfo?) {
        known += keyOf(item, source)
        while (known.size > KEEP) known.remove(known.first())
    }

    internal fun reset() = known.clear()


    fun canSee(engine: EngineId, platformLabel: String): Boolean =
        engine == EngineId.Exoplayer || (engine == EngineId.Mpv && !platformLabel.startsWith("Android") && !platformLabel.startsWith("iOS"))





    suspend fun watch(play: PlaySession, itemId: String, index: Int, cues: List<Cue>, platformLabel: String, log: (String) -> Unit): Boolean {
        val w = BurnedWatch(cues)
        var failed = 0
        var slowLooks = 0
        while (true) {
            val now = play.controller.value
            if (now.itemId != itemId || (now.subtitleIndex != index && now.phase == PlayPhase.Ready)) return false
            val engine = play.controller.engineFlow.value
            if (now.phase != PlayPhase.Ready || engine == null) {
                delay(LOOK_MS)
                continue
            }
            if (!canSee(engine.id, platformLabel)) return false
            val src = engine.frameSource ?: return false
            fun spot(): BurnedWatch.Spot? {

                val c = engine.clock.value
                if (c.paused || c.buffering) return null
                return w.spotAt((extrapolate(c, PlayerTime.now()) - play.controller.value.subtitleDelayMs).toLong())
            }
            val spot = spot()
            val t0 = TimeSource.Monotonic.markNow()
            val frame = if (spot == null) null else src.sample(BURNED_SAMPLE_WIDTH)

            val slow = spot != null && framePace.grabbed(t0.elapsedNow().inWholeMilliseconds)
            when {
                spot == null -> Unit
                frame == null -> if (++failed >= MAX_FAILED) return false

                spot() != spot -> Unit
                else -> {
                    w.add(spot, withContext(Dispatchers.Default) { textStrip(pixelsOf(frame), frame.width, frame.height) })
                    when (w.verdict) {
                        BurnedVerdict.Unknown -> Unit
                        BurnedVerdict.Clean -> return false.also { log("画面里没有自带字幕：" + w.line()) }
                        BurnedVerdict.Burned -> return true.also { log("画面自带字幕，关掉找来的：" + w.line()) }
                    }
                }
            }
            if (slow && ++slowLooks >= MAX_SLOW_LOOKS) return false.also { log("取画面太慢，不看有没有自带字幕了：" + w.line()) }
            delay(if (slow) SLOW_LOOK_MS else LOOK_MS)
        }
    }

    private fun pixelsOf(image: ImageBitmap): IntArray = IntArray(image.width * image.height).also { image.readPixels(it) }

    private const val LOOK_MS = 300L
    private const val SLOW_LOOK_MS = 4_000L
    private const val MAX_SLOW_LOOKS = 6
    private const val MAX_FAILED = 10
}
