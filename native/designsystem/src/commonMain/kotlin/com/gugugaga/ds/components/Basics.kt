package com.gugugaga.ds.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugugaga.ds.glass.LocalGlassNested
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.physics.PressState
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.LocalContrastProbe
import com.gugugaga.ds.theme.LocalHideContent
import com.gugugaga.ds.theme.LocalOnGlass
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned


@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = GuguTheme.type.body,
    color: Color = GuguTheme.colors.text,
    weight: FontWeight? = null,
    size: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
) {
    val hide = LocalHideContent.current
    val probe = LocalContrastProbe.current
    val onGlass = LocalOnGlass.current
    var st = style.copy(color = if (hide) Color.Transparent else color)
    if (weight != null) st = st.copy(fontWeight = weight)
    if (size != TextUnit.Unspecified) st = st.copy(fontSize = size)
    if (align != null) st = st.copy(textAlign = align)
    val key = androidx.compose.runtime.remember { Any() }
    val m = if (probe != null) modifier.onGloballyPositioned { probe.record(key, text, it, color, onGlass) } else modifier
    BasicText(text, m, st, maxLines = maxLines, overflow = TextOverflow.Ellipsis, softWrap = maxLines > 1)
}


@Composable
fun remSp(rem: Float): TextUnit {
    val d = GuguTheme.dimens
    val density = androidx.compose.ui.platform.LocalDensity.current
    return (d.rem.value * rem / density.fontScale).sp
}







@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    material: MaterialName = MaterialName.Panel,
    radius: Dp = GuguTheme.dimens.radiusLg,
    press: PressState? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    keepLarge: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(material, radius, press, keepLarge = keepLarge), contentAlignment = contentAlignment) {
        CompositionLocalProvider(LocalGlassNested provides true, LocalOnGlass provides true, com.gugugaga.ds.glass.LocalGlassNestedFill provides GuguTheme.colors.glassNestedFill) { content() }
    }
}


@Composable
fun Spinner(size: Dp, color: Color = GuguTheme.colors.text, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "spinner")
    val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "spin")
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        val sw = 3f * k
        val r = 9f * k
        val tl = Offset(center.x - r, center.y - r)
        drawArc(color.copy(alpha = color.alpha * 0.2f), 0f, 360f, false, tl, Size(2 * r, 2 * r), style = Stroke(sw))
        rotate(a) { drawArc(color, -90f, 90f, false, tl, Size(2 * r, 2 * r), style = Stroke(sw, cap = StrokeCap.Round)) }
    }
}





@Composable
fun PetalSpinner(size: Dp, color: Color, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "petals")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(800, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        for (i in 0 until 8) {

            val local = ((phase + (8 - i) * 0.125f) % 1f)
            val alpha = 1f - 0.8f * local
            rotate(i * 45f, pivot = center) {
                drawRoundRect(
                    color.copy(alpha = color.alpha * alpha),
                    topLeft = Offset(10.6f * k, 2f * k),
                    size = Size(2.8f * k, 6.4f * k),
                    cornerRadius = CornerRadius(1.4f * k, 1.4f * k),
                )
            }
        }
    }
}

