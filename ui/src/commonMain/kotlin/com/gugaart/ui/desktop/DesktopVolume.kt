package com.gugaart.ui.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gugaart.ui.desktop.detail.hover
import com.gugaart.ui.desktop.detail.rememberHover
import com.gugaart.ui.desktop.detail.rsp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt


const val VOLUME_STEP = 0.05





class VolumeWheel {
    private var left = 0f
    private var last = Long.MIN_VALUE / 2


    fun add(dy: Float, now: Long): Int {

        if (dy * left < 0f) left = 0f
        left += dy
        if (left < 1f && left > -1f) return 0
        val step = if (left > 0) -1 else 1
        left = 0f
        if (now - last < GAP_MS) return 0
        last = now
        return step
    }

    companion object {
        const val GAP_MS = 45L
    }
}


fun volumeAfter(volume: Double, muted: Boolean, steps: Int): Double {
    val from = if (muted) 0.0 else volume
    val cell = from / VOLUME_STEP
    val at = if (steps > 0) kotlin.math.floor(cell + 1e-6) + steps else kotlin.math.ceil(cell - 1e-6) + steps
    return (at * VOLUME_STEP).coerceIn(0.0, 1.0)
}


fun Modifier.volumeWheel(onStep: (Int) -> Unit): Modifier = composed {
    val step by rememberUpdatedState(onStep)
    pointerInput(Unit) {
        val wheel = VolumeWheel()
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Main)
                if (e.type != PointerEventType.Scroll) continue
                val c = e.changes.firstOrNull() ?: continue
                if (c.isConsumed || c.scrollDelta.y == 0f) continue
                val n = wheel.add(c.scrollDelta.y, c.uptimeMillis)
                e.changes.forEach { it.consume() }
                if (n != 0) step(n)
            }
        }
    }
}


@Composable
fun DockVolume(volume: Double, muted: Boolean, slider: Boolean, onSet: (Double) -> Unit, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val shown = if (muted) 0.0 else volume
    Row(modifier.volumeWheel { onSet(volumeAfter(volume, muted, it)) }.testTag("player-volume"), verticalAlignment = Alignment.CenterVertically) {
        val press = rememberPressState()
        val hover = rememberHover()
        val ink = if (hover.value) colors.onInk else colors.ink
        Box(
            Modifier.size(Guga.rem(4f)).hover(hover).pressGraphics(press).then(if (hover.value) Modifier.background(colors.ink) else Modifier)
                .deskFocusRing(press).pressable(press, label = if (shown == 0.0) "取消静音" else "静音", onClick = onToggle).testTag("player-mute"),
            contentAlignment = Alignment.Center,
        ) { VolumeIcon(shown == 0.0, ink) }
        if (slider) {
            val set by rememberUpdatedState(onSet)
            Box(
                Modifier.width(Guga.rem(9f)).height(Guga.rem(4f))
                    .pointerInput(Unit) {
                        val pad = 6.dp.toPx()
                        fun at(x: Float) = ((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f).toDouble()
                        awaitEachGesture {
                            val d = awaitFirstDown()
                            d.consume()
                            set(at(d.position.x))
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                                if (!c.pressed) break
                                if (c.position.x != c.previousPosition.x) set(at(c.position.x))
                                c.consume()
                            }
                        }
                    }
                    .drawBehind {
                        val pad = 6.dp.toPx()
                        val y = size.height / 2
                        val w = size.width - pad * 2
                        val x = pad + w * shown.toFloat()
                        val h = 2.dp.toPx()
                        drawRect(colors.ink.copy(alpha = 0.28f), Offset(pad, y - h / 2), Size(w, h))
                        drawRect(colors.ink, Offset(pad, y - h / 2), Size(x - pad, h))
                        drawRect(colors.ink, Offset(x - 1.5.dp.toPx(), y - 6.dp.toPx()), Size(3.dp.toPx(), 12.dp.toPx()))
                    }
                    .semantics { contentDescription = "音量 ${(shown * 100).roundToInt()}%" }
                    .testTag("player-volume-bar"),
            )
        }
    }
}


@Composable
private fun VolumeIcon(off: Boolean, ink: Color) {
    val slash = if (!off) Modifier else Modifier.drawWithContent {
        drawContent()
        drawLine(ink, Offset(size.width * 0.08f, size.height * 0.08f), Offset(size.width * 0.92f, size.height * 0.92f), 1.6.dp.toPx(), StrokeCap.Round)
    }
    Box(slash) { Icon(GuguIcon.Volume2, ink.copy(alpha = if (off) 0.6f else 1f), Guga.rem(2f)) }
}




@Composable
fun VolumeFlash(volume: Double, muted: Boolean, dockShown: Boolean, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val shown = if (muted) 0.0 else volume
    var on by remember { mutableStateOf(false) }
    val first = remember { arrayOf<Double?>(shown) }
    LaunchedEffect(shown) {
        if (first[0] == shown) return@LaunchedEffect
        first[0] = shown
        on = true
        delay(1_000)
        on = false
    }
    AnimatedVisibility(on && !dockShown, modifier, enter = fadeIn(tween(120)), exit = fadeOut(tween(260))) {
        Column(
            Modifier.width(Guga.rem(4.4f)).background(colors.paper.copy(alpha = 0.72f)).padding(vertical = Guga.rem(1.4f)).testTag("player-volume-flash"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText("${(shown * 100).roundToInt()}", style = Guga.numeral(rsp(1.4f), colors.ink), maxLines = 1)
            Box(Modifier.padding(vertical = Guga.rem(1f)).width(Guga.rem(0.3f)).height(Guga.rem(13f)).background(colors.ink.copy(alpha = 0.28f)), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(shown.toFloat().coerceIn(0f, 1f)).background(colors.ink))
            }
            VolumeIcon(shown == 0.0, colors.ink)
        }
    }
}
