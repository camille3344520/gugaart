package com.gugaart.ui.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.desktop.detail.DButton
import com.gugaart.ui.desktop.detail.rsp
import com.gugaart.ui.theme.Guga









private object PipGlyphSpec {
    const val GRID = 24f
    const val STROKE = 1.6f
    const val FRAME_X = 3f
    const val FRAME_Y = 5f
    const val FRAME_W = 18f
    const val FRAME_H = 14f
    const val FRAME_R = 2f
    const val INSET_X = 12f
    const val INSET_Y = 11.5f
    const val INSET_W = 6.5f
    const val INSET_H = 5f
    const val INSET_R = 1f
}


@Composable
internal fun PipGlyph(color: Color, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / PipGlyphSpec.GRID
        drawRoundRect(
            color,
            topLeft = Offset(PipGlyphSpec.FRAME_X * u, PipGlyphSpec.FRAME_Y * u),
            size = Size(PipGlyphSpec.FRAME_W * u, PipGlyphSpec.FRAME_H * u),
            cornerRadius = CornerRadius(PipGlyphSpec.FRAME_R * u),
            style = Stroke(PipGlyphSpec.STROKE * u),
        )
        drawRoundRect(
            color,
            topLeft = Offset(PipGlyphSpec.INSET_X * u, PipGlyphSpec.INSET_Y * u),
            size = Size(PipGlyphSpec.INSET_W * u, PipGlyphSpec.INSET_H * u),
            cornerRadius = CornerRadius(PipGlyphSpec.INSET_R * u),
        )
    }
}





@Composable
internal fun DesktopPipNote(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Box(modifier.fillMaxSize().background(DesktopPlayerSpec.PIP_PAPER).testTag("player-pip-note"), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = Guga.rem(46f)).padding(horizontal = Guga.rem(3f)), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("PICTURE IN PICTURE · 画中画", style = Guga.song(rsp(1.05f), FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
            BasicText("画中画播放中", Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(3.2f), FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1)
            Box(Modifier.padding(top = Guga.rem(2.4f))) {
                DButton("退出画中画", onBack, icon = null, small = true, tag = "player-pip-back")
            }
        }
    }
}
