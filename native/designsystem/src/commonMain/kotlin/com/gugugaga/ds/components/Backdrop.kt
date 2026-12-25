package com.gugugaga.ds.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.gugugaga.ds.glass.blurredCopy
import com.gugugaga.ds.theme.Accent
import com.gugugaga.ds.theme.AccentPalette
import com.gugugaga.ds.theme.GuguColors
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.ThemeName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt












object PageBackdrops {

    const val WASH_DOWNSCALE = 4

    fun solid(color: Color, w: Int = 8, h: Int = 8): ImageBitmap = draw(w, h) { drawRect(color) }


    fun wash(cover: ImageBitmap?, colors: GuguColors, scene: IntSize, density: Float, rem: Float = 16f): ImageBitmap {
        val w = max(16, scene.width / WASH_DOWNSCALE)
        val h = max(16, scene.height / WASH_DOWNSCALE)
        val k = w / max(1f, scene.width.toFloat())
        val neutralTop = if (colors.isDark) Color(0xFF14141C) else Color(0xFFF4F3F1)
        val neutralBottom = if (colors.isDark) Color(0xFF0A0A12) else Color(0xFFE6E5E2)

        val art = if (cover == null || cover.width <= 0 || cover.height <= 0) null else draw(w, h) {
            drawRect(Brush.verticalGradient(listOf(neutralTop, neutralBottom)))

            val s = max(w / cover.width.toFloat(), h / cover.height.toFloat()) * 1.15f
            val dw = cover.width * s
            val dh = cover.height * s
            drawImage(
                cover,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(cover.width, cover.height),
                dstOffset = IntOffset(((w - dw) / 2f).roundToInt(), ((h - dh) / 2f).roundToInt()),
                dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
                colorFilter = ColorFilter.colorMatrix(saturateBrightness(colors.ambientSaturate, colors.ambientBrightness)),
                filterQuality = FilterQuality.Medium,
            )
        }
        val blurred = art?.let { blurredCopy(it, 60f * density * k) }
        val remPx = rem * density * k
        return draw(w, h) {
            if (blurred != null) drawImage(blurred) else drawRect(Brush.verticalGradient(listOf(neutralTop, neutralBottom)))
            if (blurred != null) {
                drawRect(Brush.verticalGradient(listOf(colors.ambientDimTop, colors.ambientDimBottom)))
                val vt = colors.ambientVigTop
                val vb = colors.ambientVigBottom
                val midTop = if (colors.isDark) 0.58f / 0.86f else 0.62f / 0.94f
                val midBottom = if (colors.isDark) 0.48f / 0.82f else 0.5f / 0.9f
                val topEnd = (if (colors.isDark) 16f else 15f) * remPx
                drawRect(Brush.verticalGradient(0f to vt, (5f * remPx / topEnd) to vt.copy(alpha = vt.alpha * midTop), 1f to vt.copy(alpha = 0f), startY = 0f, endY = topEnd))
                val botEnd = (if (colors.isDark) 18f else 16f) * remPx
                drawRect(Brush.verticalGradient(0f to vb, (6f * remPx / botEnd) to vb.copy(alpha = vb.alpha * midBottom), 1f to vb.copy(alpha = 0f), startY = h.toFloat(), endY = h - botEnd))
            }
        }
    }







    fun withArt(base: ImageBitmap, art: ImageBitmap, scene: IntSize, artHeight: Float, fadeFrom: Float = 0.5f, backing: Boolean = true): ImageBitmap {
        val w = max(1, scene.width)
        val h = max(1, scene.height)
        val ah = artHeight.roundToInt().coerceIn(1, h)
        val s = max(w / art.width.toFloat(), ah / art.height.toFloat())
        val sw = (w / s).roundToInt().coerceAtMost(art.width)
        val sh = (ah / s).roundToInt().coerceAtMost(art.height)
        val faded = draw(w, ah) {
            drawImage(art, IntOffset((art.width - sw) / 2, (art.height - sh) / 2), IntSize(sw, sh), dstSize = IntSize(w, ah), filterQuality = FilterQuality.Medium)
            drawRect(Brush.verticalGradient(0f to Color.Black, fadeFrom to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
        }
        return draw(w, h) {
            drawImage(base, IntOffset.Zero, IntSize(base.width, base.height), dstSize = IntSize(w, h), filterQuality = FilterQuality.Medium)
            drawImage(faded)
            if (backing) {

                val dark = Color(0xFF0B0B0E)
                val end = (ah + artHeight * 0.06f).coerceAtMost(h.toFloat())
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent, (ah * 0.3f / end) to dark.copy(alpha = 0f), (ah * 0.75f / end) to dark.copy(alpha = 0.72f),
                        (ah * 0.97f / end) to dark.copy(alpha = 0.72f), 1f to Color.Transparent, startY = 0f, endY = end,
                    ),
                    size = Size(w.toFloat(), end),
                )
            }
        }
    }


    fun saturateBrightness(s: Float, b: Float): ColorMatrix = ColorMatrix(
        floatArrayOf(
            (0.213f + 0.787f * s) * b, (0.715f - 0.715f * s) * b, (0.072f - 0.072f * s) * b, 0f, 0f,
            (0.213f - 0.213f * s) * b, (0.715f + 0.285f * s) * b, (0.072f - 0.072f * s) * b, 0f, 0f,
            (0.213f - 0.213f * s) * b, (0.715f - 0.715f * s) * b, (0.072f + 0.928f * s) * b, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )


    fun draw(w: Int, h: Int, block: DrawScope.() -> Unit): ImageBitmap {
        val bmp = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bmp), Size(w.toFloat(), h.toFloat()), block)
        return bmp
    }





    fun paletteFromImage(image: ImageBitmap): AccentPalette {
        val n = 48
        val s = max(n / image.width.toFloat(), n / image.height.toFloat())
        val sw = n / s
        val sh = n / s
        val small = draw(n, n) {
            drawImage(
                image,
                srcOffset = IntOffset(((image.width - sw) / 2f).roundToInt(), ((image.height - sh) / 2f).roundToInt()),
                srcSize = IntSize(sw.roundToInt(), sh.roundToInt()),
                dstSize = IntSize(n, n),
                filterQuality = FilterQuality.Medium,
            )
        }
        val argb = IntArray(n * n)
        small.readPixels(argb)
        val rgba = IntArray(n * n * 4)
        for (i in argb.indices) {
            val c = argb[i]
            rgba[i * 4] = (c shr 16) and 255
            rgba[i * 4 + 1] = (c shr 8) and 255
            rgba[i * 4 + 2] = c and 255
            rgba[i * 4 + 3] = (c ushr 24) and 255
        }
        return Accent.paletteFromPixels(rgba, 4)
    }
}











@Composable
fun rememberPageBackdrop(cover: ImageBitmap?, scene: IntSize): ImageBitmap {
    val colors = GuguTheme.colors
    val density = LocalDensity.current.density
    val rem = GuguTheme.dimens.rem.value
    val theme = colors.theme
    if (scene.width <= 0) return remember(colors.bg) { PageBackdrops.solid(colors.bg) }
    var rendered by remember { mutableStateOf<Pair<ThemeName, ImageBitmap>?>(null) }
    LaunchedEffect(cover, theme, scene, density) {
        val target = GuguColors.of(theme)
        val bmp = withContext(Dispatchers.Default) { PageBackdrops.wash(cover, target.copy(), scene, density, rem) }
        rendered = theme to bmp
    }
    return washForTheme(theme, rendered) ?: remember(colors.bg) { PageBackdrops.solid(colors.bg) }
}






internal fun <T> washForTheme(theme: ThemeName, rendered: Pair<ThemeName, T>?): T? =
    rendered?.takeIf { it.first == theme }?.second

