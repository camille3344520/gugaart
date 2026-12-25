package com.gugugaga.ds.icons

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.imageResource






object GuguIcons {
    private val cache = HashMap<Triple<GuguIcon, Float, Boolean>, ImageVector>()

    fun vector(icon: GuguIcon, strokeWidth: Float = 2f, filled: Boolean = false): ImageVector {
        require(icon.paths.isNotEmpty()) { "GuguIcon.${icon.name} has no lucide outline; it only exists in the PNG icon set" }
        val key = Triple(icon, strokeWidth, filled)
        cache[key]?.let { return it }
        val b = ImageVector.Builder(name = icon.name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        for (d in icon.paths) {
            b.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build().also { cache[key] = it }
    }
}








const val LUCIDE_STROKE_MATCH: Float = 0.8f


val LocalUseVectorIcons = staticCompositionLocalOf { true }













@Composable
fun Icon(
    icon: GuguIcon,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    strokeWidth: Float = 2f,
    filled: Boolean = false,
    contentDescription: String? = null,
) {
    val alpha = if (com.gugugaga.ds.theme.LocalHideContent.current) 0f else 1f
    val useVector = LocalUseVectorIcons.current
    if (useVector && icon.paths.isNotEmpty()) {
        val isSolid = filled || icon == GuguIcon.Play || (icon == GuguIcon.Star && filled)
        val stroke = if (icon == GuguIcon.Play && isSolid) 1.5f else (strokeWidth * LUCIDE_STROKE_MATCH)
        Image(
            painter = rememberVectorPainter(GuguIcons.vector(icon, stroke, isSolid)),
            contentDescription = contentDescription,
            modifier = modifier.size(size),
            colorFilter = ColorFilter.tint(tint),
            alpha = alpha,
        )
    } else {
        val drawable = guguIconDrawable(icon, filled)
        if (drawable != null) {
            val src = imageResource(drawable)
            val px = with(LocalDensity.current) { size.roundToPx() }
            val sharp = if (src.width > 0 && src.height > 0 && px > 0) remember(src, px) { IconRaster.scaled(src, px) } else null
            if (sharp != null) {
                SharpIcon(sharp, px, tint, alpha, size, contentDescription, modifier)
            } else {
                Image(
                    bitmap = src,
                    contentDescription = contentDescription,
                    modifier = modifier.size(size),
                    alpha = alpha,
                    colorFilter = ColorFilter.tint(tint),
                    filterQuality = FilterQuality.High,
                )
            }
        } else {
            Image(
                painter = rememberVectorPainter(GuguIcons.vector(icon, strokeWidth * LUCIDE_STROKE_MATCH, filled)),
                contentDescription = contentDescription,
                modifier = modifier.size(size),
                colorFilter = ColorFilter.tint(tint),
                alpha = alpha,
            )
        }
    }
}

















@Composable
private fun SharpIcon(bitmap: ImageBitmap, px: Int, tint: Color, alpha: Float, box: Dp, contentDescription: String?, modifier: Modifier) {
    val snap = remember { mutableStateOf(Offset.Zero) }
    val semantics = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    } else {
        Modifier
    }
    Box(
        modifier
            .size(box)
            .onGloballyPositioned { coords ->
                val next = IconRaster.snapOffset(coords.positionInRoot(), Size(coords.size.width.toFloat(), coords.size.height.toFloat()), px)
                if (next != snap.value) snap.value = next
            }
            .then(semantics)
            .drawBehind {
                translate(snap.value.x, snap.value.y) {
                    drawImage(
                        image = bitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(px, px),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(px, px),
                        alpha = alpha,
                        colorFilter = ColorFilter.tint(tint),
                        filterQuality = FilterQuality.Medium,
                    )
                }
            },
    )
}
