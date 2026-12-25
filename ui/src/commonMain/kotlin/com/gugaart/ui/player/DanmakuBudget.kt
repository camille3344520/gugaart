package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.PlayerTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt












const val DANMAKU_RELIEF_FPS = 30


const val OVERLOAD_DROPS_PER_SEC = 5.0


const val OVERLOAD_WINDOW_MS = 3_000L





const val OVERLOAD_WINDOWS = 2


const val OVERLOAD_SETTLE_MS = 5_000L







const val OVERLOAD_BLIP_MS = 500L


fun above1080p(width: Int, height: Int): Boolean = max(width, height) > 1920 || min(width, height) > 1088





data class DanmakuLoad(

    val width: Int = 0,
    val height: Int = 0,

    val danmakuOn: Boolean = false,

    val running: Boolean = false,

    val buffering: Boolean = false,

    val stream: String = "",

    val item: String = stream,

    val seeks: Int = 0,

    val layer: Double = 0.0,

    val grabs: Int = 0,
) {

    val moving: Boolean get() = running && !buffering
}







class DanmakuOverloadMemory {

    var above1080p: Boolean = false

    private var first: String? = null
    private var visits = 0


    fun visit(): Int = ++visits

    fun over(watching: String): Boolean = above1080p || first == watching

    fun add(watching: String) {
        if (first != null && first != watching) above1080p = true
        first = watching
    }

    fun forget() {
        above1080p = false
        first = null
    }
}


internal val danmakuOverload = DanmakuOverloadMemory()


data class DanmakuOverload(val dropsPerSec: Double, val width: Int, val height: Int)






class DanmakuBudget(private val memory: DanmakuOverloadMemory) {

    var fpsCap: Int = 0
        private set

    private var load = DanmakuLoad()
    private val visit = memory.visit()

    private val watching: String get() = "$visit|${load.item}"

    private var pictureSince: Double? = null

    private var bufferingSince = 0.0
    private var readAt: Double? = null

    private var base: Long? = null
    private var baseAt = 0.0

    private val bad = ArrayDeque<Window>()

    private class Window(val drops: Long, val ms: Double)


    val measuring: Boolean get() = load.moving && load.danmakuOn && above1080p(load.width, load.height) && !memory.over(watching)

    fun update(next: DanmakuLoad, nowMs: Double) {
        if (next == load) return
        val last = load
        if (next.stream != last.stream) pictureSince = null
        load = next
        if (next.moving && pictureSince == null) pictureSince = nowMs
        if (next.buffering && !last.buffering) bufferingSince = nowMs


        val hiccup = next == last.copy(buffering = next.buffering) && (next.buffering || nowMs - bufferingSince <= OVERLOAD_BLIP_MS)
        if (hiccup) return
        voidWindow()
        decide()
    }


    fun waitMs(nowMs: Double): Long {
        val settled = (pictureSince ?: nowMs) + OVERLOAD_SETTLE_MS
        val next = readAt?.let { it + OVERLOAD_WINDOW_MS } ?: nowMs
        return ceil(max(0.0, max(settled, next) - nowMs)).toLong()
    }


    fun sample(dropped: Long?, nowMs: Double): DanmakuOverload? {
        readAt = nowMs
        val settling = nowMs < (pictureSince ?: nowMs) + OVERLOAD_SETTLE_MS
        val from = base
        val ms = nowMs - baseAt
        if (!measuring || settling || dropped == null) {
            voidWindow()
            return null
        }

        if (from == null || dropped < from || ms <= 0) {
            voidWindow()
            base = dropped
            baseAt = nowMs
            return null
        }
        base = dropped
        baseAt = nowMs
        val drops = dropped - from
        if (drops * 1000.0 / ms < OVERLOAD_DROPS_PER_SEC / 2) {
            bad.clear()
            return null
        }
        bad += Window(drops, ms)
        if (bad.size > OVERLOAD_WINDOWS) bad.removeFirst()
        val perSec = bad.sumOf { it.drops } * 1000.0 / bad.sumOf { it.ms }
        if (bad.size < OVERLOAD_WINDOWS || perSec < OVERLOAD_DROPS_PER_SEC) return null
        memory.add(watching)
        decide()
        return DanmakuOverload(perSec, load.width, load.height)
    }

    private fun decide() {
        fpsCap = when {
            !load.danmakuOn -> 0

            load.width <= 0 || load.height <= 0 -> fpsCap
            memory.over(watching) && above1080p(load.width, load.height) -> DANMAKU_RELIEF_FPS
            else -> 0
        }
    }

    private fun voidWindow() {
        base = null
        bad.clear()
    }
}


internal fun danmakuReliefLine(o: DanmakuOverload): String =
    "danmaku capped at $DANMAKU_RELIEF_FPS fps: ${(o.dropsPerSec * 10).roundToInt() / 10.0} drops/s, picture ${o.width}x${o.height}"


internal fun danmakuLoadOf(snap: PlayerSnapshot, danmakuOn: Boolean, hasComments: Boolean, seeks: Int, layer: Double, grabs: Int = 0): DanmakuLoad = DanmakuLoad(
    width = snap.videoSize?.width ?: 0,
    height = snap.videoSize?.height ?: 0,
    danmakuOn = danmakuOn,
    running = hasComments && snap.phase == PlayPhase.Ready && snap.framedItemId == snap.itemId && !snap.paused &&
        !snap.stalled && !snap.holding && snap.switching == null && snap.rate <= 1.0,
    buffering = snap.buffering,
    stream = "${snap.engineVersion}|${snap.loads}|${snap.itemId}|${snap.sourceId}",
    item = snap.itemId,
    seeks = seeks,
    layer = layer,
    grabs = grabs,
)









@Composable
internal fun RememberDanmakuBudget(controller: PlayController, d: PlayerDanmaku, danmakuOn: Boolean, log: (String) -> Unit) {
    val on by rememberUpdatedState(danmakuOn)
    val write by rememberUpdatedState(log)
    var fpsCap by remember(d) { mutableIntStateOf(0) }
    LaunchedEffect(d) {
        val budget = DanmakuBudget(danmakuOverload)
        val seeks = mutableIntStateOf(0)
        launch { controller.engineFlow.collectLatest { e -> e?.events?.collect { if (it is PlayerEvent.Seeked) seeks.intValue++ } } }
        combine(
            controller.snapshot,
            snapshotFlow { Drawn(on, d.items.isNotEmpty(), seeks.intValue, d.layer.fontPxNow() ?: 0.0, framePace.slow) },
        ) { snap, now -> danmakuLoadOf(snap, now.on, now.comments, now.seeks, now.layer, now.grabs) }.distinctUntilChanged().collectLatest { load ->
            budget.update(load, PlayerTime.now())
            fpsCap = budget.fpsCap
            while (budget.measuring) {
                delay(budget.waitMs(PlayerTime.now()))
                val dropped = controller.engineFlow.value?.stats()?.droppedFrames
                val hit = budget.sample(dropped, PlayerTime.now()) ?: continue
                fpsCap = budget.fpsCap
                write(danmakuReliefLine(hit))
            }
        }
    }
    LaunchedEffect(d) {
        snapshotFlow { fpsCap to d.layer.settings }.collect { (cap, now) ->
            if (now.fpsCap != cap) d.layer.setSettings(now.copy(fpsCap = cap))
        }
    }
}

private data class Drawn(val on: Boolean, val comments: Boolean, val seeks: Int, val layer: Double, val grabs: Int)
