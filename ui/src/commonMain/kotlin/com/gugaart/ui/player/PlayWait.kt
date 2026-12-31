package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.upstreamText
import com.gugaart.ui.tvbox.TvBoxPlaying
import com.gugaart.ui.tvbox.TvBoxTries
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayRequest
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.ticksToMs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.math.abs







enum class WaitKind {
    None,


    Opening,


    Moving,


    Recovering,
    Buffering,


    Frozen,
}


@Immutable
data class PlayWait(val kind: WaitKind, val headline: String?, val fact: String?, val canSkip: Boolean) {
    companion object {
        val None = PlayWait(WaitKind.None, null, null, canSkip = false)
    }
}

object WaitSpec {

    const val SHOW_MS = 150L


    const val STILL_MS = 2_000L


    const val GRACE_MS = 3_000L
    const val TAIL_MS = 3_000L


    const val SKIP_MS = 8_000L


    const val SKIP_ROOM_MS = 3_000L


    const val NO_DATA_MS = 6_000L


    const val SLIDE_MS = 1_200


    internal const val FRAME_MS = 10_000L


    internal const val JUMP_MS = 1_500.0
}


private val EPISODE_WHYS = setOf("切换剧集", "正在播放下一集")
private val OTHER_SERVER = Regex("^(?:已)?切换到「(.+)」$")
private const val BACK_HOME = "切回原服务器"





fun changingItem(snap: PlayerSnapshot): Boolean {
    val why = snap.switching?.why ?: return false
    if (why in EPISODE_WHYS || snap.phase == PlayPhase.Ended) return true
    if (why == BACK_HOME || OTHER_SERVER.matches(why)) return false
    return snap.framedItemId != null && snap.framedItemId != snap.itemId
}





fun waitedItem(snap: PlayerSnapshot): BaseItemDto? {
    if (snap.phase == PlayPhase.Ended && snap.switching != null) return snap.next
    return snap.item?.takeIf { it.id == snap.itemId } ?: snap.episodes.firstOrNull { it.id == snap.itemId } ?: snap.item.takeIf { snap.switching == null }
}


private fun itemWord(snap: PlayerSnapshot): String? {
    val it = waitedItem(snap)
    return it?.indexNumber?.let { n -> episodeWord(n, it.name) } ?: it?.name?.takeIf { n -> n.isNotBlank() } ?: snap.title.takeIf { t -> t.isNotBlank() && snap.switching == null }
}


private fun targetOf(snap: PlayerSnapshot, why: String, trying: String?): String {
    OTHER_SERVER.matchEntire(why)?.let { return it.groupValues[1] }
    return when {
        why == "切换画质" -> if (snap.maxBitrateMbps <= 0.0) "原画" else "${snap.maxBitrateMbps.toInt()} Mbps"
        why == "切换线路" -> trying ?: "切换线路"
        changingItem(snap) -> itemWord(snap) ?: "切换剧集"

        else -> upstreamText(why)
    }
}







fun waitOf(
    snap: PlayerSnapshot,
    stillMs: Long,
    tries: TvBoxTries.Now?,
    elapsedMs: Long,
    leftMs: Long = Long.MAX_VALUE,
    scrubbing: Boolean = false,
    line: String? = null,
    canSwitchLine: Boolean = false,
    picture: Boolean = snap.framedItemId == snap.itemId,
): PlayWait {
    val now = tries?.takeIf { it.itemId == snap.itemId }
    val lineName = now?.line ?: line

    val movesOn = now?.movesOnAtMs?.let { it - now.startedAtMs < WaitSpec.SKIP_MS + WaitSpec.SKIP_ROOM_MS } == true
    val canSkip = elapsedMs >= WaitSpec.SKIP_MS && (if (now != null) now.total > 1 && !movesOn else canSwitchLine)
    val why = snap.switching?.why
    val ready = snap.phase == PlayPhase.Ready
    return when {
        snap.phase == PlayPhase.Preparing || snap.phase == PlayPhase.Loading -> PlayWait(WaitKind.Opening, itemWord(snap), lineName, canSkip)

        ready && why == null && !picture -> PlayWait(WaitKind.Opening, itemWord(snap), lineName, canSkip)
        why != null && !ready && snap.phase != PlayPhase.Ended -> PlayWait.None

        why == PlayController.QUIET_SWITCH_LABEL && !picture -> PlayWait(WaitKind.Opening, itemWord(snap), lineName, canSkip)
        why == PlayController.QUIET_SWITCH_LABEL -> PlayWait(WaitKind.Recovering, null, null, canSkip)

        why != null -> targetOf(snap, why, now?.line).let { t -> PlayWait(WaitKind.Moving, t, (if (why == "切换线路") now?.line else lineName)?.takeIf { it != t }, canSkip) }
        ready && snap.buffering -> PlayWait(WaitKind.Buffering, "缓冲中", lineName, canSkip)
        ready && !snap.paused && !scrubbing && stillMs >= WaitSpec.STILL_MS && leftMs > WaitSpec.TAIL_MS -> PlayWait(WaitKind.Frozen, "缓冲中", lineName, canSkip)
        else -> PlayWait.None
    }
}


fun waitSpeed(label: String?, zeroMs: Long): String? {
    val v = label?.substringAfterLast(" · ")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (v == "0 KB/s" && zeroMs >= WaitSpec.NO_DATA_MS) "无数据" else v
}


@Composable
fun rememberWaitSpeed(speed: State<String?>): String? {
    val zero = waitSpeed(speed.value, 0) == "0 KB/s"
    var none by remember { mutableStateOf(false) }
    LaunchedEffect(zero) {
        none = false
        if (zero) {
            delay(WaitSpec.NO_DATA_MS)
            none = true
        }
    }
    return waitSpeed(speed.value, if (zero && none) WaitSpec.NO_DATA_MS else 0)
}


fun resumeOf(item: BaseItemDto?, startMs: Long?): Long {
    val dur = ticksToMs(item?.runTimeTicks)
    val at = startMs ?: ticksToMs(item?.userData?.playbackPositionTicks).takeIf { it > 1_000 } ?: 0
    return if (dur > 0 && at >= dur - PlayController.RESUME_END_GUARD_MS) 0 else at.coerceAtLeast(0)
}





fun askedStart(snap: PlayerSnapshot, asked: PlayRequest?): Long? {
    val waited = if (snap.phase == PlayPhase.Ended && snap.switching != null) snap.next?.id else snap.itemId
    return asked?.takeIf { it.itemId == waited }?.startMs
}


@Immutable
class PlayWaiting(val now: PlayWait, val shown: PlayWait)


@Composable
fun rememberPlayWait(play: PlaySession, snap: PlayerSnapshot, scrubbing: Boolean): PlayWaiting {
    val id = snap.itemId
    val tries = TvBoxTries.now?.takeIf { it.itemId == id }

    var last by remember(id) { mutableStateOf<TvBoxTries.Now?>(null) }
    LaunchedEffect(tries) { if (tries != null) last = tries }
    val watch = rememberClockWatch(play)
    val still = watch.still.value
    var late by remember(id) { mutableStateOf(false) }
    val blank = snap.phase == PlayPhase.Ready && snap.framedItemId != id
    LaunchedEffect(id, blank) {
        late = false
        if (blank) {
            delay(WaitSpec.FRAME_MS)
            late = true
        }
    }
    val picture = !blank || late || watch.rolled.value == id
    val calm = waitOf(snap, still.ms, tries, 0, still.leftMs, scrubbing, picture = picture)
    val waiting = calm.kind != WaitKind.None

    var long by remember(id, waiting, tries?.index, tries?.startedAtMs) { mutableStateOf(false) }
    LaunchedEffect(id, waiting, tries?.index, tries?.startedAtMs) {
        if (!waiting) return@LaunchedEffect
        val since = tries?.startedAtMs ?: currentTimeMillis()
        delay((WaitSpec.SKIP_MS - (currentTimeMillis() - since)).coerceIn(0, WaitSpec.SKIP_MS))
        long = true
    }
    var due by remember { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        due = false
        if (waiting) {
            delay(WaitSpec.SHOW_MS)
            due = true
        }
    }
    val seeking = com.gugaart.ui.tvbox.tvboxSeeking(id)
    val now = waitOf(
        snap, still.ms, tries, if (long) WaitSpec.SKIP_MS else 0, still.leftMs, scrubbing,
        line = last?.line, canSwitchLine = (last?.total ?: 0) > 1 && TvBoxPlaying.of(id) != null, picture = picture,
    ).let { if (seeking != null && it.kind != WaitKind.None) it.copy(fact = seeking, canSkip = false) else it }

    val show = waiting && (due || now.kind == WaitKind.Frozen || now.kind == WaitKind.Opening)
    return remember(now, show) { PlayWaiting(now, if (show) now else PlayWait.None) }
}

@Immutable
private data class ClockStill(val ms: Long, val leftMs: Long) {
    companion object {
        val Moving = ClockStill(0, Long.MAX_VALUE)
    }
}

private data class ClockSample(val item: String, val swapping: Boolean, val positionMs: Double, val leftMs: Long, val runs: Boolean)


@Stable
private class ClockWatch {
    val still = mutableStateOf(ClockStill.Moving)
    val rolled = mutableStateOf<String?>(null)
}





@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun rememberClockWatch(play: PlaySession): ClockWatch {
    val controller = play.controller
    val out = remember(controller) { ClockWatch() }

    val calmUntil = remember(controller) { doubleArrayOf(0.0) }
    LaunchedEffect(controller) {
        var was = -1.0
        controller.clock.map { it.positionMs }.collect { at ->
            if (was >= 0 && abs(at - was) > WaitSpec.JUMP_MS) calmUntil[0] = PlayerTime.now() + WaitSpec.GRACE_MS
            was = at
        }
    }
    LaunchedEffect(controller) {
        var was: ClockSample? = null
        combine(controller.engineFlow.flatMapLatest { it?.clock ?: flowOf(null) }, controller.snapshot) { c, s ->
            ClockSample(
                item = s.itemId,
                swapping = s.switching != null || s.phase != PlayPhase.Ready,
                positionMs = c?.positionMs ?: 0.0,
                leftMs = c?.takeIf { it.durationMs > 0 }?.let { (it.durationMs - it.positionMs).toLong() } ?: Long.MAX_VALUE,
                runs = c != null && !c.paused && !c.buffering && c.rate > 0.0,
            )
        }.distinctUntilChanged().collectLatest { s ->
            out.still.value = ClockStill.Moving
            val old = was
            was = s
            if (old != null && old.item == s.item && !old.swapping && !s.swapping && s.positionMs - old.positionMs in 1.0..WaitSpec.JUMP_MS) out.rolled.value = s.item
            val since = PlayerTime.now()
            if (old == null || old.item != s.item || old.swapping && !s.swapping || abs(s.positionMs - old.positionMs) > WaitSpec.JUMP_MS) calmUntil[0] = since + WaitSpec.GRACE_MS
            if (!s.runs || s.swapping) return@collectLatest
            while (true) {
                val wait = maxOf(since + WaitSpec.STILL_MS, calmUntil[0]) - PlayerTime.now()
                if (wait <= 0) break
                delay(wait.toLong() + 1)
            }
            out.still.value = ClockStill(WaitSpec.STILL_MS, s.leftMs)
        }
    }
    return out
}
