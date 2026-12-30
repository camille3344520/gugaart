package com.gugaart.ui.player

import androidx.compose.runtime.Immutable
import com.gugaart.ui.tvbox.LIVE_SITE
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot







enum class PipKey { Back, Prev, Play, Pause, Again, More, Retry, Next, Forward }


enum class PipGlyph { Play, Pause, Replay, Prev, Next, Back, Forward }

@Immutable
data class PipAction(val key: PipKey, val glyph: PipGlyph, val label: String, val enabled: Boolean = true)


@Immutable
data class PipPlan(val actions: List<PipAction>, val autoEnter: Boolean)


internal fun isLiveChannel(itemId: String): Boolean = TvBoxRef.parse(itemId)?.site?.startsWith(LIVE_SITE) == true







fun pipActions(snap: PlayerSnapshot, clock: ClockSnapshot, stepSec: Int, onward: Boolean = false, halted: Boolean = false): List<PipAction> {
    val settled = snap.switching == null
    val ended = settled && snap.phase == PlayPhase.Ended

    val running = snap.phase == PlayPhase.Ready || !settled
    val paused = when {
        settled -> clock.paused
        halted -> true

        snap.phase == PlayPhase.Ended || onward -> false
        else -> snap.paused
    }
    val middle = when {
        ended && snap.stillWatching && snap.next != null -> PipAction(PipKey.More, PipGlyph.Play, "继续播放")
        ended -> PipAction(PipKey.Again, PipGlyph.Replay, "重新播放")
        settled && snap.phase == PlayPhase.Error -> PipAction(PipKey.Retry, PipGlyph.Replay, "重试")
        paused -> PipAction(PipKey.Play, PipGlyph.Play, "播放", running)
        else -> PipAction(PipKey.Pause, PipGlyph.Pause, "暂停", running)
    }
    if (isLiveChannel(snap.itemId)) return listOf(middle)
    if (snap.item?.seriesName != null || snap.prev != null || snap.next != null) {
        return listOf(
            PipAction(PipKey.Prev, PipGlyph.Prev, "上一集", snap.prev != null),
            middle,
            PipAction(PipKey.Next, PipGlyph.Next, "下一集", snap.next != null),
        )
    }
    return listOf(
        PipAction(PipKey.Back, PipGlyph.Back, "快退 $stepSec 秒", running || ended),
        middle,
        PipAction(PipKey.Forward, PipGlyph.Forward, "快进 $stepSec 秒", running),
    )
}





fun PlaySession.pipPress(key: PipKey, stepSec: Int) {
    controller.noteUserActivity()
    when (key) {
        PipKey.Play, PipKey.Again -> play()
        PipKey.Pause -> pause()
        PipKey.More -> carryOn()
        PipKey.Retry -> retry()
        PipKey.Prev -> prev()
        PipKey.Next -> next()
        PipKey.Back -> seekBy(-stepSec * 1_000.0)
        PipKey.Forward -> seekBy(stepSec * 1_000.0)
    }
}





fun pipAutoEnter(snap: PlayerSnapshot, clock: ClockSnapshot, audioOnly: Boolean, casting: Boolean, locked: Boolean): Boolean =
    snap.phase == PlayPhase.Ready && snap.switching == null && !clock.paused && !audioOnly && !casting && !locked

fun pipPlan(snap: PlayerSnapshot, clock: ClockSnapshot, stepSec: Int, onward: Boolean, halted: Boolean, audioOnly: Boolean, casting: Boolean, locked: Boolean): PipPlan =
    PipPlan(pipActions(snap, clock, stepSec, onward, halted), pipAutoEnter(snap, clock, audioOnly, casting, locked))





fun pipByHand(enginePlays: Boolean, snap: PlayerSnapshot, clock: ClockSnapshot, audioOnly: Boolean, casting: Boolean, covered: Boolean): Boolean =
    enginePlays && pipAutoEnter(snap, clock, audioOnly, casting, locked = covered)





fun uiFadeMoves(shown: Boolean, alpha: Float, leaving: Boolean): Boolean = !shown || leaving || alpha != 1f
