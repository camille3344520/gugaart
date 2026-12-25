package com.gugugaga.ds.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow






object ColorMath {
    const val INK = "#10121f"
    const val WHITE = "#ffffff"

    private fun clamp(n: Double, lo: Double, hi: Double) = min(hi, max(lo, n))


    internal fun jsRound(v: Double): Int = kotlin.math.floor(v + 0.5).toInt()


    fun parseRgba(input: String): DoubleArray {
        val s = input.trim().lowercase()
        if (s.startsWith("#")) {
            var h = s.substring(1)
            if (h.all { it in "0123456789abcdef" } && h.length in 3..8) {
                if (h.length == 3 || h.length == 4) h = h.map { "$it$it" }.joinToString("")
                if (h.length == 6 || h.length == 8) {
                    val n = h.substring(0, 6).toInt(16)
                    val a = if (h.length == 8) h.substring(6, 8).toInt(16) / 255.0 else 1.0
                    return doubleArrayOf(((n shr 16) and 255).toDouble(), ((n shr 8) and 255).toDouble(), (n and 255).toDouble(), a)
                }
            }
        }
        val m = Regex("^rgba?\\(\\s*([^)]+)\\)$").find(s)
        if (m != null) {
            val p = m.groupValues[1].split(Regex("[\\s,/]+")).filter { it.isNotEmpty() }
                .map { v -> if (v.endsWith("%")) (v.dropLast(1).toDoubleOrNull() ?: Double.NaN) / 100 * 255 else v.toDoubleOrNull() ?: Double.NaN }
            if (p.size >= 3 && p.take(3).all { it.isFinite() }) {
                val a = if (p.size > 3 && p[3].isFinite()) p[3] else 1.0
                return doubleArrayOf(clamp(p[0], 0.0, 255.0), clamp(p[1], 0.0, 255.0), clamp(p[2], 0.0, 255.0), clamp(if (a > 1) a / 255 else a, 0.0, 1.0))
            }
        }
        return doubleArrayOf(0.0, 0.0, 0.0, 1.0)
    }

    fun hexToRgb(hex: String): DoubleArray = parseRgba(hex).copyOf(3)

    fun rgbToHex(r: Double, g: Double, b: Double): String =
        "#" + listOf(r, g, b).joinToString("") { v -> jsRound(v).coerceIn(0, 255).toString(16).padStart(2, '0') }

    fun rgbToHsl(r0: Double, g0: Double, b0: Double): DoubleArray {
        val r = r0 / 255
        val g = g0 / 255
        val b = b0 / 255
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2
        var h = 0.0
        var s = 0.0
        if (mx != mn) {
            val d = mx - mn
            s = if (l > 0.5) d / (2 - mx - mn) else d / (mx + mn)
            h = when (mx) {
                r -> (g - b) / d + (if (g < b) 6 else 0)
                g -> (b - r) / d + 2
                else -> (r - g) / d + 4
            }
            h *= 60
        }
        return doubleArrayOf(h, s, l)
    }

    fun hslToHex(h: Double, s: Double, l: Double): String {
        val hh = (((h % 360) + 360) % 360) / 360
        val q = if (l < 0.5) l * (1 + s) else l + s - l * s
        val p = 2 * l - q
        fun f(t0: Double): Double {
            val t = (t0 + 1) % 1
            return when {
                t < 1.0 / 6 -> p + (q - p) * 6 * t
                t < 0.5 -> q
                t < 2.0 / 3 -> p + (q - p) * (2.0 / 3 - t) * 6
                else -> p
            }
        }
        return "#" + listOf(f(hh + 1.0 / 3), f(hh), f(hh - 1.0 / 3)).joinToString("") { v -> jsRound(v * 255).toString(16).padStart(2, '0') }
    }


    fun luminance(rgb: DoubleArray): Double {
        fun lin(v: Double): Double {
            val c = v / 255
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(rgb[0]) + 0.7152 * lin(rgb[1]) + 0.0722 * lin(rgb[2])
    }

    fun luminance(hex: String): Double = luminance(hexToRgb(hex))

    fun contrastRatio(a: DoubleArray, b: DoubleArray): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    fun contrastRatio(a: String, b: String): Double = contrastRatio(hexToRgb(a), hexToRgb(b))
    fun contrastRatio(a: String, b: DoubleArray): Double = contrastRatio(hexToRgb(a), b)
    fun contrastRatio(a: Color, b: Color): Double = contrastRatio(a.rgb255(), b.rgb255())


    fun compositeOver(top: DoubleArray, bottom: DoubleArray): DoubleArray {
        val a = if (top.size > 3) clamp(top[3], 0.0, 1.0) else 1.0
        return DoubleArray(3) { i -> top[i] * a + bottom[i] * (1 - a) }
    }

    data class Readable(val color: String, val ratio: Double, val ok: Boolean)


    fun pickReadable(bg: DoubleArray, min: Double = 4.5, candidates: List<String> = listOf(WHITE, INK)): Readable {
        var best: Readable? = null
        for (c in candidates) {
            val ratio = contrastRatio(c, bg)
            if (ratio >= min) return Readable(c, ratio, true)
            if (best == null || ratio > best.ratio) best = Readable(c, ratio, false)
        }
        return best ?: Readable(INK, contrastRatio(INK, bg), false)
    }

    fun pickReadable(bg: String, min: Double = 4.5, candidates: List<String> = listOf(WHITE, INK)): Readable =
        pickReadable(hexToRgb(bg), min, candidates)


    fun neutralFor(ground: String): String = if (luminance(ground) < 0.18) "#f4f2ee" else "#17171c"

    enum class Polarity { Lighter, Darker }





    fun ensureContrast(
        fg: String,
        ground: DoubleArray,
        min: Double = 3.0,
        prefer: Polarity? = null,
        maxSaturation: Double? = null,
        accept: (String) -> Boolean = { true },
    ): String {
        if (contrastRatio(fg, ground) >= min && accept(fg)) return fg
        val rgb = hexToRgb(fg)
        val hsl = rgbToHsl(rgb[0], rgb[1], rgb[2])
        val h = hsl[0]
        val s0 = hsl[1]
        val l0 = hsl[2]
        val headroomLighter = contrastRatio(WHITE, ground) >= contrastRatio("#000000", ground)
        val first = prefer ?: if (headroomLighter) Polarity.Lighter else Polarity.Darker
        for (polarity in listOf(first, if (first == Polarity.Lighter) Polarity.Darker else Polarity.Lighter)) {
            val dir = if (polarity == Polarity.Lighter) 1 else -1
            var l = l0
            while (if (dir > 0) l <= 0.94 else l >= 0.06) {
                val edge = if (dir > 0) max(0.0, l - 0.7) else max(0.0, 0.3 - l)
                val s = min(maxSaturation ?: 1.0, s0 * (1 - min(0.6, edge * 2.2)))
                val hex = hslToHex(h, s, l)
                if (contrastRatio(hex, ground) >= min && accept(hex)) return hex
                l += dir * 0.01
            }
            val neutral = if (polarity == Polarity.Lighter) "#f4f2ee" else "#17171c"
            if (contrastRatio(neutral, ground) >= min && accept(neutral)) return neutral
        }
        return pickReadable(ground, min, listOf(WHITE, "#000000")).color
    }

    fun ensureContrast(fg: String, ground: String, min: Double = 3.0, prefer: Polarity? = null): String =
        ensureContrast(fg, hexToRgb(ground), min, prefer)


    fun color(hex: String): Color {
        val p = parseRgba(hex)
        return Color(p[0].toFloat() / 255f, p[1].toFloat() / 255f, p[2].toFloat() / 255f, p[3].toFloat())
    }

    fun hex(c: Color): String = rgbToHex(c.red * 255.0, c.green * 255.0, c.blue * 255.0)


    fun hueDistance(a: Double, b: Double): Double = min(abs(a - b), 360 - abs(a - b))
}


fun Color.rgb255(): DoubleArray = doubleArrayOf(red * 255.0, green * 255.0, blue * 255.0)


fun hexColor(hex: String): Color = ColorMath.color(hex)


fun contrast(a: Color, b: Color): Double = ColorMath.contrastRatio(a, b)


fun Color.over(bottom: Color): Color {
    val a = alpha
    return Color(red * a + bottom.red * (1 - a), green * a + bottom.green * (1 - a), blue * a + bottom.blue * (1 - a), 1f)
}
