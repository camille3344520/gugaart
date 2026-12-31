package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.currentTimeMillis
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch






object BackStep {
    var sec by mutableIntStateOf(0)
    fun of(forwardSec: Int): Int = sec.takeIf { it > 0 } ?: forwardSec
}


val PAUSE_BACK_CHOICES = listOf(0, 3, 5, 10)

fun backStepText(sec: Int): String = if (sec <= 0) "同快进" else "$sec 秒"

fun pauseBackText(sec: Int): String = if (sec <= 0) "关" else "$sec 秒"


internal const val PAUSE_LONG_MS = 60_000L

internal const val LISTEN_AGAIN_MS = 10_000.0


internal class PauseWatch {
    private var item = ""
    private var since = -1L
    private var at = 0.0


    fun resumed(itemId: String, paused: Boolean, posMs: Double, nowMs: Long): Boolean {
        if (paused) {
            if (since < 0 || item != itemId) {
                item = itemId
                since = nowMs
                at = posMs
            }
            return false
        }
        val back = since >= 0 && item == itemId && nowMs - since >= PAUSE_LONG_MS && abs(posMs - at) < 1_500.0
        since = -1
        return back
    }

    fun reset() {
        since = -1
    }
}


internal data class Replay(val itemId: String, val until: Double, val index: Int, val armed: Boolean = false) {

    fun at(posMs: Double): Replay? = when {
        !armed -> if (posMs < until - 500.0) copy(armed = true) else this
        posMs >= until -> null
        else -> this
    }
}

internal class Comfort {
    var replay: Replay? = null


    private var shown: Pair<String, Int>? = null

    fun see(s: PlayerSnapshot) {
        val r = replay
        if (r != null && (s.itemId != r.itemId || (s.switching == null && s.subtitleIndex != r.index))) replay = null
        s.subtitleIndex?.let { shown = "${s.itemId}|${s.sourceId}" to it }
    }


    fun last(s: PlayerSnapshot): Int? = shown?.takeIf { it.first == "${s.itemId}|${s.sourceId}" }?.second
}


private fun PlaySession.filmNow(): PlayerSnapshot? = controller.value.takeIf {
    it.phase == PlayPhase.Ready && it.switching == null && !it.holding &&
        !com.gugaart.ui.tvbox.TvBoxLives.isChannel(it.itemId) && com.gugaart.ui.cast.Cast.active == null
}


internal suspend fun PlaySession.followPauseBack(sec: () -> Int, now: () -> Long = ::currentTimeMillis) {
    val watch = PauseWatch()
    controller.snapshot.collect { s ->
        if (filmNow() == null) return@collect watch.reset()
        if (watch.resumed(s.itemId, s.paused, controller.positionMs(), now()) && sec() > 0) seekBy(-sec() * 1_000.0)
    }
}


internal suspend fun PlaySession.followReplay(): Unit = coroutineScope {
    launch { controller.snapshot.collect { comfort.see(it) } }
    controller.clock.collect { c ->
        val r = comfort.replay ?: return@collect
        val next = r.at(c.positionMs)
        comfort.replay = next
        if (next == null) controller.selectSubtitle(null)
    }
}





fun PlaySession.listenAgain() {
    val s = filmNow() ?: return
    val from = controller.positionMs()
    val held = comfort.replay?.takeIf { it.itemId == s.itemId }
    seekBy(-LISTEN_AGAIN_MS)
    if (held != null) {
        comfort.replay = held.copy(until = maxOf(held.until, from), armed = false)
    } else if (s.subtitleIndex == null && s.mode != PlaybackMode.Transcode && from >= 1_000.0) {
        val options = orderedSubtitles(s)
        val pick = comfort.last(s)?.takeIf { i -> options.any { it.index == i } } ?: options.firstOrNull()?.index
        if (pick != null) {
            comfort.replay = Replay(s.itemId, from, pick)
            controller.selectSubtitle(pick)
        }
    }
    flash("回听 10 秒")
}


fun PlaySession.toggleSubtitle() {
    val s = filmNow() ?: return
    if (s.subtitleIndex != null) {
        chooseSubtitle(null)
        return flash("字幕：关")
    }
    val options = orderedSubtitles(s)
    val to = options.firstOrNull { it.index == comfort.last(s) } ?: options.firstOrNull() ?: return flash("这个片源没有字幕")
    chooseSubtitle(to.index)
    flash("字幕：" + trackLabel(s, to, "Subtitle").plain)
}


@Composable
fun rememberFilmEnd(runtimeSec: Long?, positionSec: Long?, progress: Float): String? {
    val clock = LocalDayClock.current
    rememberMinute(clock)
    val whole = runtimeSec?.takeIf { it > 0 } ?: return null
    return filmEndText(clock(), whole, positionSec.takeIf { progress > 0f })
}


internal fun filmEndText(dayMs: Long, runtimeSec: Long, positionSec: Long?): String {
    val left = (runtimeSec - (positionSec ?: 0L)).takeIf { it > 0 } ?: runtimeSec
    return endTimeOf(dayMs, left * 1_000.0, 1.0, null).text
}
