package com.gugaart.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.offset
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.tv.TvPerfGovernor
import com.gugugaga.ds.theme.LocalWindowDp







@Stable
internal class Fade(start: Float, internal var window: DpSize) {
    internal val ink = Animatable(start)
    private val inked by derivedStateOf { ink.value > 0f }


    internal var cut = false
    val value: Float get() = ink.value
    val on: Boolean get() = !cut && inked
}






@Composable
internal fun rememberFade(shown: Boolean, instant: Boolean = false): Fade {
    val window = LocalWindowDp.current
    val fade = remember { Fade(if (shown) 1f else 0f, window) }
    if (shown) fade.window = window
    val cut = !shown && (instant || fade.window != window)
    fade.cut = cut
    LaunchedEffect(fade, shown, cut) {
        val to = if (shown) 1f else 0f
        if (cut || TvPerfGovernor.degraded) fade.ink.snapTo(to)

        else fade.ink.animateTo(to, tween(if (shown) PressSpec.OSD_IN_MS else PressSpec.OSD_OUT_MS, easing = LinearEasing))
    }
    return fade
}


@Composable
internal fun rememberDim(dim: Float): State<Float> {
    val now = remember { Animatable(dim) }
    LaunchedEffect(now, dim) {
        if (TvPerfGovernor.degraded) now.snapTo(dim)
        else now.animateTo(dim, tween(if (dim > now.value) PressSpec.OSD_IN_MS else PressSpec.OSD_OUT_MS, easing = LinearEasing))
    }
    return now.asState()
}












@Composable
internal fun Fading(shown: Boolean, modifier: Modifier = Modifier, instant: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val fade = rememberFade(shown, instant)
    if (!shown && !fade.on) return
    val last = rememberGraphicsLayer()
    val kept = remember { arrayOf(IntSize.Zero) }
    Box(
        modifier

            .layout { inner, limits ->
                val slack = PressSpec.OSD_SLACK.roundToPx()
                val size = if (shown) null else kept[0]
                val p = inner.measure(if (size == null) limits.offset(slack * 2, slack * 2) else Constraints.fixed(size.width + slack * 2, size.height + slack * 2))
                kept[0] = IntSize(p.width - slack * 2, p.height - slack * 2)
                layout(kept[0].width, kept[0].height) { p.place(-slack, -slack) }
            }

            .graphicsLayer { alpha = if (shown) maxOf(fade.value, PressSpec.OSD_FIRST) else fade.value }
            .drawWithContent {
                if (shown) last.record { this@drawWithContent.drawContent() }
                if (last.size != IntSize.Zero) drawLayer(last)
            }
            .padding(PressSpec.OSD_SLACK),
    ) { if (shown) content() }
}
