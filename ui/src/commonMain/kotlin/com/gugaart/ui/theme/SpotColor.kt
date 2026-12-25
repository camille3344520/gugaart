package com.gugaart.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt













object SpotColor {
    const val LIGHTNESS = 0.60f
    const val SATURATION = 1.25f
    const val TV_LIGHTNESS = 0.62f
    const val TV_SATURATION = 1.30f


    const val GREY_SPREAD = 26f


    const val MIN_LUMA = 128f

    class Palette(val average: FloatArray, val vibrant: FloatArray)


    fun palette(argb: IntArray): Palette? {
        if (argb.isEmpty()) return null
        val w = DoubleArray(12)
        val br = DoubleArray(12)
        val bg = DoubleArray(12)
        val bb = DoubleArray(12)
        var sr = 0.0
        var sg = 0.0
        var sb = 0.0
        for (p in argb) {
            val r = (p shr 16 and 0xFF).toDouble()
            val g = (p shr 8 and 0xFF).toDouble()
            val b = (p and 0xFF).toDouble()
            val mx = max(r, max(g, b))
            val mn = min(r, min(g, b))
            val s = if (mx > 0) (mx - mn) / mx else 0.0
            val v = mx / 255.0
            sr += r; sg += g; sb += b
            var h = 0.0
            if (mx != mn) {
                h = when (mx) {
                    r -> (g - b) / (mx - mn)
                    g -> 2 + (b - r) / (mx - mn)
                    else -> 4 + (r - g) / (mx - mn)
                }
                h = (h * 60 + 360) % 360
            }
            val weight = s * s * (0.25 + v)
            val i = (h / 30).toInt() % 12
            w[i] += weight; br[i] += r * weight; bg[i] += g * weight; bb[i] += b * weight
        }
        val n = argb.size.toDouble()
        val avg = floatArrayOf((sr / n).toFloat(), (sg / n).toFloat(), (sb / n).toFloat())
        val top = w.indices.maxByOrNull { w[it] } ?: 0
        val vib = if (w[top] > 0) floatArrayOf((br[top] / w[top]).toFloat(), (bg[top] / w[top]).toFloat(), (bb[top] / w[top]).toFloat()) else avg
        return Palette(avg, vib)
    }


    fun tone(rgb: FloatArray, lightness: Float, saturation: Float): FloatArray {
        val mx = max(rgb[0], max(rgb[1], rgb[2]))
        val mn = min(rgb[0], min(rgb[1], rgb[2]))
        val mid = ((mx + mn) / 2f).let { if (it == 0f) 1f else it }
        val o = FloatArray(3) { mid + (rgb[it] - mid) * saturation }
        val l = ((max(o[0], max(o[1], o[2])) + min(o[0], min(o[1], o[2]))) / 2f).let { if (it == 0f) 1f else it }
        val k = lightness * 255f / l
        return FloatArray(3) { (o[it] * k).coerceIn(0f, 255f).roundToInt().toFloat() }
    }


    fun of(argb: IntArray, lightness: Float = LIGHTNESS, saturation: Float = SATURATION): Color {
        val p = palette(argb) ?: return GugaColors.SPOT_FALLBACK
        val vib = p.vibrant
        if (max(vib[0], max(vib[1], vib[2])) - min(vib[0], min(vib[1], vib[2])) < GREY_SPREAD) return GugaColors.SPOT_FALLBACK
        var c = tone(vib, lightness, saturation)
        val luma = 0.3f * c[0] + 0.59f * c[1] + 0.11f * c[2]
        if (luma < MIN_LUMA) {
            val k = (MIN_LUMA - luma) / 190f
            c = FloatArray(3) { c[it] + (255f - c[it]) * k }
        }
        return Color(c[0].roundToInt().coerceIn(0, 255), c[1].roundToInt().coerceIn(0, 255), c[2].roundToInt().coerceIn(0, 255))
    }


    fun contrast(a: Color, b: Color): Float {
        fun lin(v: Float): Double = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        fun lum(c: Color): Double = 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
        val la = lum(a)
        val lb = lum(b)
        return ((max(la, lb) + 0.05) / (min(la, lb) + 0.05)).toFloat()
    }
}
