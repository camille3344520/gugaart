package com.gugugaga.danmaku.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.gugugaga.danmaku.render.ActiveComment
import com.gugugaga.danmaku.render.DanmakuLook
import com.gugugaga.danmaku.render.needsLightOutline
import com.gugugaga.danmaku.render.outlineWidthDevicePx
import com.gugugaga.danmaku.render.shadowLayers
import com.gugugaga.danmaku.render.ShadowLayers







val DanmakuTextStyle = TextStyle(fontFamily = danmakuFontFamily(), fontWeight = FontWeight.Medium, localeList = LocaleList("zh-CN"))


internal val DefaultDanmakuLook = DanmakuLook(DanmakuTextStyle)


private val UNIT = Density(1f, 1f)

private val OUTLINE_LIGHT = Color(1f, 1f, 1f, 0.92f)
private val OUTLINE_DARK = Color(0f, 0f, 0f, 0.92f)

private data class LayoutKey(val text: String, val px: Int)















internal class CommentPainter(
    private val measurer: TextMeasurer,
    val scale: Float,
    look: DanmakuLook = DefaultDanmakuLook,
    private val capacity: Int = 512,
) {
    private val layouts = LinkedHashMap<LayoutKey, TextLayoutResult>()


    var look: DanmakuLook = look
        set(value) {
            if (value == field) return
            field = value
            layouts.clear()
        }

    private val style: TextStyle get() = look.style


    fun logicalWidth(text: String, px: Double): Double = measurer.measure(text, style.copy(fontSize = px.toFloat().sp), softWrap = false, maxLines = 1, density = UNIT).size.width.toDouble()






    fun layoutFor(text: String, fontPx: Double): TextLayoutResult {
        val key = LayoutKey(text, (fontPx * scale * 4).toInt())
        layouts.remove(key)?.let { layouts[key] = it; return it }
        val l = measurer.measure(text, style.copy(fontSize = (fontPx * scale).toFloat().sp), softWrap = false, maxLines = 1, density = UNIT)
        if (layouts.size >= capacity) {
            val it = layouts.keys.iterator()
            var n = capacity / 4
            while (it.hasNext() && n-- > 0) { it.next(); it.remove() }
        }
        layouts[key] = l
        return l
    }
















    fun DrawScope.paint(c: ActiveComment, x: Float, y: Float, shadowLayers: Int) {
        val layout = layoutFor(c.text, c.fontPx)
        val top = y + (c.h.toFloat() * scale - layout.size.height) / 2f
        val fill = Color(0xFF000000.toInt() or (c.item.color and 0xffffff))


        val lightGlyphs = needsLightOutline(c.item.color)
        val shadowTint = if (lightGlyphs) Color.White else Color.Black
        val layers = if (look.effect.hasShadow) shadowLayers else 0
        val g = if (layers > 0) shadowLayers(c.fontPx, scale.toDouble(), look.shadowStrength) else null
        if (look.effect.hasOutline) {


            val o = outlineWidthDevicePx(look.outlineWidthDp, c.fontPx, scale.toDouble()).toFloat()
            val strokeColor = if (lightGlyphs) OUTLINE_LIGHT else OUTLINE_DARK
            if (g != null && g.haloAlpha > 0f) {
                haloPass(layout, x, top, g, shadowTint)
            }
            if (layers >= 2 && g != null) drawText(layout, color = strokeColor, topLeft = Offset(x, top), shadow = dropShadow(g, shadowTint))
            outlinePass(layout, x, top, strokeColor, o)
            drawText(layout, color = fill, topLeft = Offset(x, top))
        } else {

            if (g != null && g.haloAlpha > 0f) haloPass(layout, x, top, g, shadowTint)
            if (layers >= 2 && g != null) drawText(layout, color = fill, topLeft = Offset(x, top), shadow = dropShadow(g, shadowTint))
            drawText(layout, color = fill, topLeft = Offset(x, top))
        }
    }







    private fun DrawScope.haloPass(layout: TextLayoutResult, x: Float, top: Float, g: ShadowLayers, tint: Color) {
        val r = g.haloSpreadPx.toFloat()
        val c = tint.copy(alpha = g.haloAlpha)
        if (r > 0.3f) {
            drawText(layout, color = c, topLeft = Offset(x + r, top))
            drawText(layout, color = c, topLeft = Offset(x - r, top))
            drawText(layout, color = c, topLeft = Offset(x, top + r))
            drawText(layout, color = c, topLeft = Offset(x, top - r))
        }
        drawText(layout, color = c, topLeft = Offset(x, top), shadow = haloShadow(g, tint))
    }






    private fun DrawScope.outlinePass(layout: TextLayoutResult, x: Float, top: Float, color: Color, r: Float) {
        if (r <= 0.05f) return
        for (i in 0 until 8) {
            val a = i * (2.0 * kotlin.math.PI / 8.0)
            drawText(layout, color = color, topLeft = Offset(x + (kotlin.math.cos(a) * r).toFloat(), top + (kotlin.math.sin(a) * r).toFloat()))
        }
        drawText(layout, color = color, topLeft = Offset(x, top))
    }


    private fun haloShadow(g: ShadowLayers, tint: Color): Shadow? {
        if (!look.effect.hasShadow || g.haloAlpha <= 0f) return null
        return Shadow(tint.copy(alpha = g.haloAlpha), Offset.Zero, g.haloBlurPx.toFloat())
    }


    private fun dropShadow(g: ShadowLayers, tint: Color): Shadow? {
        if (!look.effect.hasShadow || g.dropAlpha <= 0f) return null
        return Shadow(tint.copy(alpha = g.dropAlpha), Offset(0f, g.dropOffsetPx.toFloat()), g.dropBlurPx.toFloat())
    }

    fun clear() = layouts.clear()
}