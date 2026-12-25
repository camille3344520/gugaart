package com.gugugaga.app.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon

enum class PlayerGlyph(val file: String) {
    VolumeX("volume-x"),
    Volume1("volume-1"),
    Maximize("maximize"),
    Minimize("minimize"),
    ChevronsRight("chevrons-right"),
    Unlock("unlock"),
}

private object GlyphVectors {
    val volumeXPaths = arrayOf(
        "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
        "m16.5 14.5 5-5",
        "m16.5 9.5 5 5",
    )
    val volume1Paths = arrayOf(
        "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z",
        "M16 9a5 5 0 0 1 0 6",
    )
    val unlockPaths = arrayOf(
        "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2Z",
        "M7 11V7a5 5 0 0 1 9.9-1",
    )
    val chevronsRightPaths = arrayOf(
        "m6 17 5-5-5-5",
        "m13 17 5-5-5-5",
    )

    fun vector(paths: Array<String>, strokeWidth: Float = 1.6f): ImageVector {
        val b = ImageVector.Builder(name = "glyph", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (d in paths) {
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }
}

@Composable
fun GlyphIcon(glyph: PlayerGlyph, tint: Color, size: Dp, modifier: Modifier = Modifier, strokeWidth: Float = 2f) {
    when (glyph) {
        PlayerGlyph.Maximize -> Icon(GuguIcon.Maximize, tint, size, modifier, strokeWidth = strokeWidth)
        PlayerGlyph.Minimize -> Icon(GuguIcon.Minimize, tint, size, modifier, strokeWidth = strokeWidth)
        PlayerGlyph.VolumeX -> {
            val painter = rememberVectorPainter(remember { GlyphVectors.vector(GlyphVectors.volumeXPaths, strokeWidth * 0.8f) })
            Image(painter, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
        }
        PlayerGlyph.Volume1 -> {
            val painter = rememberVectorPainter(remember { GlyphVectors.vector(GlyphVectors.volume1Paths, strokeWidth * 0.8f) })
            Image(painter, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
        }
        PlayerGlyph.Unlock -> {
            val painter = rememberVectorPainter(remember { GlyphVectors.vector(GlyphVectors.unlockPaths, strokeWidth * 0.8f) })
            Image(painter, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
        }
        PlayerGlyph.ChevronsRight -> {
            val painter = rememberVectorPainter(remember { GlyphVectors.vector(GlyphVectors.chevronsRightPaths, strokeWidth * 0.8f) })
            Image(painter, null, modifier.size(size), colorFilter = ColorFilter.tint(tint))
        }
    }
}
