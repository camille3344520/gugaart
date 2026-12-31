package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.Rules
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.ControlsVisibility
import com.gugugaga.app.player.GestureMath
import com.gugugaga.app.player.GestureStart
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.app.player.PlayerPrefsStore
import com.gugugaga.app.player.SurfaceGestures
import com.gugugaga.app.player.TapZone
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt













sealed interface EdgeHint {
    data class Brightness(val value01: Double) : EdgeHint
    data class Volume(val value01: Double) : EdgeHint


    data class Seek(val targetMs: Double, val fromMs: Double, val durationMs: Double) : EdgeHint

    data class Rate(val rate: Double, val kept: Boolean = false) : EdgeHint


    data class Note(val text: String) : EdgeHint
}


fun seekDeltaLabel(targetMs: Double, fromMs: Double): String {
    val d = targetMs - fromMs

    val clock = Rules.clock(abs(d).toLong()).let { if (it.length == 5 && it[0] == '0') it.drop(1) else it }
    return (if (d < 0) "− " else "+ ") + clock
}


fun percentLabel(value01: Double): String = "${(value01.coerceIn(0.0, 1.0) * 100).roundToInt()}%"


fun rateHintLabel(rate: Double): String {
    val tenths = (rate * 10).roundToInt()
    return "${tenths / 10}.${tenths % 10}×"
}





@Immutable
data class StepAim(val itemId: String, val zone: TapZone, val steps: Int, val stepMs: Double, val fromMs: Double, val durationMs: Double) {
    val forward: Boolean get() = zone == TapZone.Right
    val targetMs: Double get() = maxOf(0.0, fromMs + (if (forward) 1 else -1) * steps * stepMs).let { if (durationMs > 0) minOf(it, durationMs) else it }


    fun more(): StepAim = copy(steps = steps + 1).takeIf { it.targetMs != targetMs } ?: this
}


fun stepLabel(aim: StepAim): String = "${if (aim.forward) "+" else "−"} ${(aim.steps * aim.stepMs / 1000).roundToInt()} 秒"





@Stable
class GugaGestures(
    private val controller: PlayController,
    private val platform: PlayerPlatform,
    private val prefs: PlayerPrefsStore,
    private val controls: ControlsVisibility,
    private val scope: CoroutineScope,

    private val seek: (Double) -> Unit,

    private val toggle: () -> Unit,
    private val locked: () -> Boolean,
    private val duration: () -> Double,

    private val onSingleTap: () -> Unit,
    private val stepMs: () -> Double = { STEP_MS },

    private val onLockedTouch: () -> Unit = {},

    private val edges: () -> SystemEdges = { SystemEdges.None },

    private val backMs: () -> Double = stepMs,
) : SurfaceGestures {
    var hint: EdgeHint? by mutableStateOf(null)
        private set


    var hintSeq by mutableIntStateOf(0)
        private set


    var hintHoldMs: Long = HOLD_MS
        private set


    var step: StepAim? by mutableStateOf(null)
        private set


    var mark: Boolean? by mutableStateOf(null)
        private set


    var acting by mutableStateOf(false)
        private set


    var holdsControls by mutableStateOf(false)
        private set


    val barAway: Boolean get() = acting || hint.let { it is EdgeHint.Seek || it is EdgeHint.Rate || it is EdgeHint.Note }


    val keysAway: Boolean get() = acting || hint != null || step != null || mark != null


    val aimMs: Double? get() = step?.targetMs ?: (hint as? EdgeHint.Seek)?.takeIf { hintSeq > 0 && hintHoldMs == 0L }?.targetMs

    private var rateBefore = 1.0
    private var boosting = false
    private var holdRate = LONG_PRESS_RATE
    private var holdKept = false
    private var seekFrom: Double? = null
    private var seekItem: String? = null
    private var stepJob: Job? = null
    private var markJob: Job? = null
    private var settleJob: Job? = null


    private var finger = false


    internal var held = false
        private set


    private var liftLost = false


    private var tapSpent = false





    private var still = false


    internal val place = TouchPlace()


    private var fromEdge = false


    private var lastTap: TouchTap? = null
    private var tapJob: Job? = null

    private fun show(h: EdgeHint, holdMs: Long = HOLD_MS) {
        hint = h
        hintHoldMs = holdMs
        hintSeq++
    }

    fun clear() {
        hint = null
    }



    internal fun fingerDown(zone: TapZone, at: Offset) {
        finger = true
        held = false
        liftLost = false
        still = true
        fromEdge = place.edge(at, edges()) != null
        if (locked()) {
            onLockedTouch()
            return
        }

        if (step?.zone == zone) stepJob?.cancel()
    }


    internal fun fingerMoved() {
        still = false
    }


    internal fun fingerUp(zone: TapZone, tap: TouchTap?, lost: Boolean) {
        finger = false
        still = false
        liftLost = lost
        val aim = step
        val more = tap != null && !lost && aim != null && aim.zone == zone && !locked()
        if (tap != null) tapSpent = lost || more || tap.drifted
        if (more) aimAt(aim!!.more()) else {
            if (aim != null) landStep()
            if (tap != null && !lost && !locked()) pairTap(tap)
        }
        val h = hint
        if (h is EdgeHint.Brightness || h is EdgeHint.Volume) show(h, SETTLE_MS)
        if (acting) settle()
    }


    private fun begin() {
        landStep()
        clearMark()
        settleJob?.cancel()
        if (!acting) {
            holdsControls = controls.visible
            acting = true
        }
        if (!finger) settle()
    }

    private fun settle() {
        settleJob?.cancel()
        settleJob = scope.launch {
            delay(SETTLE_MS)
            acting = false
            holdsControls = false
        }
    }







    private fun pairTap(tap: TouchTap) {
        val first = lastTap?.takeIf { it.zone == tap.zone && tap.downAt - it.downAt < GestureMath.DOUBLE_TAP_MS }
        tapJob?.cancel()
        lastTap = if (first == null) tap else null
        if (first == null) {
            if (tap.drifted) tapJob = scope.launch {
                delay(GestureMath.DOUBLE_TAP_MS)
                singleTap()
            }
        } else if (first.drifted || tap.drifted) {
            tapSpent = true
            doubleTap(tap.zone)
        }
    }

    override fun onTap(zone: TapZone) {
        if (!tapSpent) singleTap()
    }

    private fun singleTap() {
        lastTap = null
        if (locked()) onLockedTouch() else onSingleTap()
    }


    override fun onDoubleTap(zone: TapZone) {
        if (!tapSpent && lastTap == null) doubleTap(zone)
    }

    private fun doubleTap(zone: TapZone) {
        if (locked()) return
        if (zone == TapZone.Center) {
            toggleWithMark()
            return
        }
        if (!canSeek()) return
        landStep()
        aimAt(StepAim(controller.value.itemId, zone, 1, if (zone == TapZone.Right) stepMs() else backMs(), controller.positionMs(), duration()))
    }


    private fun canSeek(): Boolean = controller.value.let { it.phase == PlayPhase.Ready && !it.holding && !changingItem(it) && !com.gugaart.ui.tvbox.TvBoxLives.isLive(it.itemId) }





    private fun aimAt(aim: StepAim) {
        clearMark()
        step = aim
        stepJob?.cancel()
        stepJob = scope.launch {
            delay(STEP_WINDOW_MS)
            landStep()
        }
    }


    fun landStep() {
        stepJob?.cancel()
        val aim = step ?: return
        step = null
        if (!controller.stillOn(aim.itemId)) return
        controller.noteUserActivity()
        seek(aim.targetMs)
        if (controls.visible) controls.bump()
    }


    private fun toggleWithMark() {
        val s = controller.value
        if (s.phase != PlayPhase.Ready || s.switching != null) return
        landStep()
        val goes = s.paused
        toggle()
        mark = goes
        markJob?.cancel()
        markJob = scope.launch {
            delay(SETTLE_MS)
            mark = null
        }
    }

    private fun clearMark() {
        markJob?.cancel()
        mark = null
    }

    override fun onClick() {
        if (locked()) return
        toggle()
    }

    override fun onDoubleClick() {}



    override fun onSeekPreview(target: Double) {
        if (still || fromEdge || locked() || seekFrom == null && !canSeek()) return
        begin()

        val from = seekFrom ?: controller.positionMs().also {
            seekFrom = it
            seekItem = controller.value.itemId
        }
        controller.setScrubbing(true)
        controller.scrubTo(target)
        show(EdgeHint.Seek(target, from, duration()), holdMs = 0)
    }

    override fun onSeekCommit(target: Double) {
        if (liftLost || locked()) {
            onSeekCancel()
            return
        }
        val from = seekFrom ?: return
        controller.setScrubbing(false)
        seek(target)
        show(EdgeHint.Seek(target, from, duration()), holdMs = SETTLE_MS)
        seekFrom = null
    }


    override fun onSeekCancel() {
        val item = seekItem.takeIf { seekFrom != null }
        if (item != null && controller.stillOn(item)) controller.scrubCancel() else controller.setScrubbing(false)
        seekFrom = null
        clear()
    }



    override fun onAdjust(brightness: Boolean, value01: Double) {
        if (still || fromEdge || locked()) return
        begin()
        val hold = if (finger) 0 else HOLD_MS
        if (brightness) {
            platform.brightness?.set(value01)
            show(EdgeHint.Brightness(value01), hold)
        } else {
            val sys = platform.systemVolume
            if (sys != null) sys.set(value01) else controller.setVolume(value01)
            show(EdgeHint.Volume(value01), hold)
        }
    }



    override fun onLongPressStart() {
        held = true
        if (locked() || boosting) return
        begin()
        boosting = true
        holdKept = false
        rateBefore = controller.value.rate

        holdRate = maxOf(LONG_PRESS_RATE, rateBefore)
        controller.setRate(holdRate)
        show(EdgeHint.Rate(holdRate), holdMs = 0)
    }


    override fun onLongPressMove(dxFraction: Double, dyFraction: Double) {
        if (!boosting || holdKept) return
        if (dyFraction <= -GestureMath.HOLD_LOCK_FRACTION) {
            holdKept = true
            show(EdgeHint.Rate(holdRate, kept = true), holdMs = 0)
            return
        }
        val r = GestureMath.holdRateFor(dxFraction)
        if (r != holdRate) {
            holdRate = r
            controller.setRate(r)
            show(EdgeHint.Rate(r), holdMs = 0)
        }
    }

    override fun onLongPressEnd() {
        if (!boosting) return
        boosting = false
        if (holdKept) {
            show(EdgeHint.Rate(holdRate, kept = true), holdMs = 1200)
        } else {
            controller.setRate(rateBefore)
            clear()
        }
    }



    override fun onPinch(ratio: Double) {
        if (!locked()) begin()
    }


    override fun onPinchEnd(ratio: Double) {
        if (locked() || liftLost) return
        val fill = GestureMath.pinchFill(ratio) ?: return
        val mode = if (fill) AspectMode.Cover else AspectMode.Contain
        if (prefs.state.value.aspect != mode) controller.setAspect(mode)
        show(EdgeHint.Note(PictureShape.of(mode).label), holdMs = 900)
    }

    override fun read(): GestureStart {
        val p = prefs.state.value

        return GestureStart(step?.targetMs ?: controller.positionMs(), duration(), platform.systemVolume?.get() ?: if (p.muted) 0.0 else p.volume, platform.brightness?.get())
    }

    override fun onAnyTouch() {
        if (locked()) return
        controller.userGesture()
    }

    companion object {

        const val STEP_MS = 10_000.0


        const val STEP_WINDOW_MS = 700L


        const val SETTLE_MS = 600L


        const val LONG_PRESS_RATE = 2.0
        const val HOLD_MS = 700L
    }
}


internal class TouchTap(val zone: TapZone, val downAt: Long, val drifted: Boolean)


internal fun PlayController.stillOn(item: String): Boolean = value.itemId == item && value.phase != PlayPhase.Ended







internal fun Modifier.watchTouches(g: GugaGestures): Modifier = onPlaced { g.place.at = it }.pointerInput(g) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val w = size.width.toDouble()
        val touch = down.type == PointerType.Touch || down.type == PointerType.Stylus
        val slop = viewConfiguration.touchSlop
        g.fingerDown(GestureMath.tapZone(down.position.x.toDouble(), w), down.position)
        var at = down.position
        var tapped = true
        var drifted = false
        var pinch = false

        var lost = true
        try {
            while (true) {
                val ev = awaitPointerEvent()
                if (tapped && !g.held && ev.changes.count { it.pressed } >= 2) {
                    tapped = false

                    pinch = !drifted
                }
                if (pinch) {
                    if (ev.changes.any { it.pressed }) continue
                    lost = ev.changes.any { it.isConsumed }
                    break
                }
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                at = ch.position
                if (!ch.pressed) {
                    lost = ch.isConsumed

                    if (drifted && ch.uptimeMillis - down.uptimeMillis >= GestureMath.LONG_PRESS_MS) tapped = false
                    break
                }
                val moved = at - down.position
                if (g.held) tapped = false else if (GestureMath.classifyDrag(moved.x.toDouble(), moved.y.toDouble()) != null) {
                    drifted = true
                    if (!touch || moved.getDistance() > slop) {
                        tapped = false
                        g.fingerMoved()
                    }
                }
            }
        } finally {
            val zone = GestureMath.tapZone(at.x.toDouble(), w)
            g.fingerUp(zone, if (tapped && !g.held) TouchTap(zone, down.uptimeMillis, drifted) else null, lost)
        }
    }
}





@Composable
fun BoxScope.EdgeHints(gestures: GugaGestures, top: Dp = 0.dp) {
    val hint = gestures.hint

    LaunchedEffect(gestures.hintSeq) {
        val hold = gestures.hintHoldMs
        if (hold > 0 && gestures.hint != null) {
            delay(hold)
            gestures.clear()
        }
    }

    Fading(hint is EdgeHint.Brightness, Modifier.align(Alignment.CenterStart).padding(start = 12.dp)) {
        (hint as? EdgeHint.Brightness)?.let { LevelBar(GuguIcon.Sun, "亮度", it.value01, Modifier.testTag("hint-bright")) }
    }
    Fading(hint is EdgeHint.Volume, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) {
        (hint as? EdgeHint.Volume)?.let { LevelBar(GuguIcon.Volume2, "音量", it.value01, Modifier.testTag("hint-vol")) }
    }
    Fading(hint is EdgeHint.Seek || hint is EdgeHint.Rate || hint is EdgeHint.Note, Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 12.dp + top)) {
        when (hint) {
            is EdgeHint.Seek -> SeekHint(hint, Modifier.testTag("hint-seek"))
            is EdgeHint.Rate -> RateHint(hint.rate, hint.kept, Modifier.testTag("hint-long"))
            is EdgeHint.Note -> BasicText(
                hint.text,
                Modifier.background(hintPlate()).padding(horizontal = 14.dp, vertical = 8.dp).testTag("hint-note"),
                style = Guga.song(13.sp, FontWeight.Medium, Guga.colors.ink),
                maxLines = 1,
            )
            else -> {}
        }
    }
    for (forward in listOf(false, true)) {
        val aim = gestures.step?.takeIf { it.forward == forward }
        Fading(aim != null, Modifier.align(if (forward) Alignment.CenterEnd else Alignment.CenterStart).fillMaxWidth(1f / 3)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { aim?.let { StepHint(it) } }
        }
    }
    val mark = gestures.mark
    Fading(mark != null, Modifier.align(Alignment.Center)) {
        Box(Modifier.size(PlayerSpec.KEY).background(hintPlate()).testTag("hint-mark"), contentAlignment = Alignment.Center) {
            Icon(if (mark == true) GuguIcon.Play else GuguIcon.Pause, Guga.colors.ink, 34.dp, filled = true, contentDescription = if (mark == true) "继续播放" else "已暂停")
        }
    }
}


@Composable
internal fun hintPlate(): Color = Guga.colors.paper.copy(alpha = PlayerSpec.PLATE)


@Composable
private fun StepHint(aim: StepAim) {
    Column(Modifier.background(hintPlate()).padding(horizontal = 16.dp, vertical = 9.dp).testTag("hint-step"), horizontalAlignment = Alignment.CenterHorizontally) {
        val number = Guga.numeral(24.sp).toSpanStyle()
        val label = stepLabel(aim)
        BasicText(
            buildAnnotatedString {
                withStyle(number) { append(label.removeSuffix("秒")) }
                append("秒")
            },
            style = Guga.song(13.sp, FontWeight.Bold), maxLines = 1,
        )
        BasicText(Rules.clock(aim.targetMs.toLong()), Modifier.padding(top = 2.dp), style = Guga.numeral(13.sp), maxLines = 1)
    }
}


@Composable
private fun LevelBar(icon: GuguIcon, label: String, value01: Double, modifier: Modifier) {
    val colors = Guga.colors
    Column(modifier.width(40.dp).background(hintPlate()).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, colors.ink, 15.dp)
        Box(Modifier.padding(top = 10.dp).width(2.dp).height(84.dp).background(colors.ink.copy(alpha = 0.22f))) {
            Box(Modifier.align(Alignment.BottomCenter).width(2.dp).fillMaxHeight(value01.coerceIn(0.0, 1.0).toFloat()).background(colors.ink))
        }
        BasicText(percentLabel(value01), Modifier.padding(top = 8.dp), style = Guga.numeral(14.sp), maxLines = 1)
        BasicText(label, Modifier.padding(top = 2.dp), style = Guga.song(10.sp, letterSpacing = 0.1.em), maxLines = 1)
    }
}


@Composable
private fun SeekHint(h: EdgeHint.Seek, modifier: Modifier) {
    Row(modifier.background(hintPlate()).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(if (h.targetMs < h.fromMs) "快退" else "快进", style = Guga.song(12.sp, FontWeight.Bold, letterSpacing = 0.1.em), maxLines = 1)
        BasicText(seekDeltaLabel(h.targetMs, h.fromMs), style = Guga.numeral(22.sp), maxLines = 1)
        val total = if (h.durationMs > 0) " / ${Rules.clock(h.durationMs.toLong())}" else ""
        BasicText(Rules.clock(h.targetMs.toLong()) + total, style = Guga.numeral(13.sp), maxLines = 1)
    }
}


@Composable
private fun RateHint(rate: Double, kept: Boolean, modifier: Modifier) {
    val colors = Guga.colors
    Row(modifier.background(hintPlate()).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(GuguIcon.FastForward, colors.ink, 13.dp, filled = true)
        BasicText(rateHintLabel(rate), style = Guga.numeral(22.sp), maxLines = 1)
        BasicText(if (kept) "已锁定" else "左右调速 · 上滑锁定", style = Guga.note(12.sp), maxLines = 1)
    }
}
