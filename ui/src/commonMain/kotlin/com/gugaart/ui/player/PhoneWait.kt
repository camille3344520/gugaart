package com.gugaart.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlin.math.roundToInt






private object PhoneWaitSpec {
    val LINE = 120.dp
    val LINE_HEIGHT = 2.dp
    val HEADLINE = 16.sp
    val FACT = 12.sp


    const val ROW = 1.5f
    val PAD = 12.dp
    val SKIP_GAP = 10.dp
}





@Composable
internal fun BoxScope.PhoneWaitBlock(wait: PlayWait, speed: State<String?>, center: Float, below: Dp, onSkip: (() -> Unit)? = null) {
    val s = PhoneWaitSpec
    val density = LocalDensity.current
    val headline = with(density) { s.HEADLINE.toDp() } * s.ROW
    val fact = with(density) { s.FACT.toDp() } * s.ROW

    val words = s.PAD * 2 + headline + 8.dp + s.LINE_HEIGHT + 8.dp + fact
    Column(
        Modifier.align(Alignment.TopCenter).layout { m, c ->
            val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
            val y = maxOf(c.maxHeight * center - words.toPx() / 2, below.toPx() + 4.dp.toPx())
            layout(p.width, c.maxHeight) { p.place(0, y.roundToInt()) }
        }.padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.background(hintPlate()).padding(horizontal = 24.dp, vertical = s.PAD).testTag("player-buffer"), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(headline), contentAlignment = Alignment.Center) {
                wait.headline?.let { BasicText(it, Modifier.testTag("wait-headline"), style = Guga.song(s.HEADLINE, FontWeight.Bold, letterSpacing = 0.12.em), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            PhoneWaitLine(Modifier.padding(vertical = 8.dp))
            Box(Modifier.height(fact), contentAlignment = Alignment.Center) { PhoneWaitFact(wait.fact, speed) }
        }
        if (onSkip != null) {
            val press = rememberPressState()
            val colors = Guga.colors
            Row(
                Modifier.padding(top = s.SKIP_GAP).pressGraphics(press).heightIn(min = 48.dp).background(colors.ink).pressable(press, label = "下一条线路", onClick = onSkip)
                    .padding(horizontal = 20.dp).testTag("player-wait-skip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(GuguIcon.SkipForward, colors.onInk, 14.dp, filled = true)
                BasicText("下一条线路", style = Guga.song(15.sp, FontWeight.Bold, colors.onInk, letterSpacing = 0.06.em), maxLines = 1)
            }
        }
    }
}


@Composable
private fun PhoneWaitFact(fact: String?, speed: State<String?>) {
    val text = listOfNotNull(fact, rememberWaitSpeed(speed)).joinToString(" · ")
    if (text.isNotEmpty()) BasicText(text, Modifier.widthIn(max = 320.dp).testTag("wait-fact"), style = Guga.song(PhoneWaitSpec.FACT, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
}


@Composable
private fun PhoneWaitLine(modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val still = LocalMotionPrefs.current.reducedMotion
    val width = PhoneWaitSpec.LINE
    val seg = if (still) width else width / 3
    val t = rememberInfiniteTransition(label = "phone-wait").animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (still) WaitSpec.SLIDE_MS else WaitSpec.SLIDE_MS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "phone-wait-line",
    )
    Box(modifier.width(width).height(PhoneWaitSpec.LINE_HEIGHT).background(colors.ink.copy(alpha = 0.25f)).testTag("wait-line")) {
        Box(
            Modifier.width(seg).height(PhoneWaitSpec.LINE_HEIGHT)
                .graphicsLayer { if (still) alpha = 0.25f + 0.75f * t.value else translationX = (width - seg).toPx() * t.value }
                .background(colors.spot).testTag("wait-seg"),
        )
    }
}


internal fun pipWaitLine(wait: PlayWait): String = listOfNotNull("缓冲中", wait.headline?.takeIf { it != "缓冲中" }).joinToString(" · ")
