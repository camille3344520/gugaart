package com.gugaart.ui.components

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import com.gugaart.ui.theme.PressSpec
import androidx.compose.ui.text.style.LineHeightStyle
import com.gugaart.ui.presswork.inked
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlin.math.floor
import kotlin.math.roundToInt


data class OdometerDigit(val now: Char, val next: Char, val roll: Float)





fun odometerDigits(value: Float, minDigits: Int = 2): List<OdometerDigit> {
    val v = value.coerceAtLeast(0f)
    val n = floor(v).toInt()
    val frac = v - n
    val a = n.toString().padStart(minDigits, '0')
    val b = (n + 1).toString().padStart(minDigits, '0')
    val width = maxOf(a.length, b.length)
    val now = a.padStart(width, '0')
    val next = b.padStart(width, '0')
    return List(width) { i -> OdometerDigit(now[i], next[i], if (now[i] != next[i]) frac else 0f) }
}





@Composable
fun RollingNumber(value: Float, style: TextStyle, modifier: Modifier = Modifier, minDigits: Int = 2) {
    val reduced = LocalMotionPrefs.current.reducedMotion
    val shown = if (reduced) value.roundToInt().toFloat() else value
    val digits = odometerDigits(shown, minDigits)
    Row(modifier.clearAndSetSemantics { contentDescription = value.roundToInt().toString() }.testTag("odometer")) {
        for (d in digits) {
            Layout(
                content = {

                    val glyph = if (com.gugaart.ui.tv.TvFlipProbe.odoLayer) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier
                    BasicText(d.now.toString(), glyph, style = style, maxLines = 1)
                    BasicText(d.next.toString(), glyph, style = style, maxLines = 1)
                },

                modifier = Modifier.drawWithContent { clipRect(left = -size.width, right = size.width * 2f) { this@drawWithContent.drawContent() } },
            ) { measurables, constraints ->
                val a = measurables[0].measure(constraints)
                val b = measurables[1].measure(constraints)
                val w = maxOf(a.width, b.width)
                val h = a.height
                layout(w, h) {
                    val dy = (d.roll * h).roundToInt()
                    a.place((w - a.width) / 2, -dy)
                    if (d.roll > 0f) b.place((w - b.width) / 2, h - dy)
                }
            }
        }
    }
}





@Composable
fun IssueOdometer(position: () -> Float, total: Int, modifier: Modifier = Modifier,  spot: Boolean = false) {
    val colors = Guga.colors
    val type = Guga.type

    val numeral = Guga.numeral(type.issue, if (spot) colors.spot else colors.ink).let {
        if (spot) it.copy(lineHeight = type.issue * PressSpec.ISSUE_LINE, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)) else it
    }
    Row(modifier, verticalAlignment = Alignment.Bottom) {

        val at = position().coerceIn(0f, (total - 1).coerceAtLeast(0).toFloat())
        RollingNumber((if (com.gugaart.ui.tv.TvFlipProbe.odometer) at else at.roundToInt().toFloat()) + 1f, numeral, if (spot) Modifier.inked() else Modifier)
        Box(Modifier.padding(start = 6.dp, bottom = with(androidx.compose.ui.platform.LocalDensity.current) { (type.issue.toPx() * 0.2f).toDp() })) {
            BasicText("/ ${total.toString().padStart(2, '0')}", style = Guga.numeral(type.issue * 0.23f, colors.dim), maxLines = 1)
        }
    }
}
