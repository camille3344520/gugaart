package com.gugugaga.ds.theme

import androidx.compose.runtime.Immutable
import com.gugugaga.ds.theme.ColorMath.INK
import com.gugugaga.ds.theme.ColorMath.WHITE
import com.gugugaga.ds.theme.ColorMath.compositeOver
import com.gugugaga.ds.theme.ColorMath.contrastRatio
import com.gugugaga.ds.theme.ColorMath.ensureContrast
import com.gugugaga.ds.theme.ColorMath.hexToRgb
import com.gugugaga.ds.theme.ColorMath.hslToHex
import com.gugugaga.ds.theme.ColorMath.luminance
import com.gugugaga.ds.theme.ColorMath.pickReadable
import com.gugugaga.ds.theme.ColorMath.rgbToHex
import com.gugugaga.ds.theme.ColorMath.rgbToHsl
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class ThemeName { Dark, Light }


enum class BackdropLook { Dominant, Wash }


@Immutable
data class SafeSet(

    val safe: String,

    val onSafe: String,

    val safeText: String,

    val ground: String,
)


@Immutable
data class AccentPalette(
    val accent: String,
    val hi: String,
    val lo: String,
    val onAccent: String,
    val hue: Int,

    val safe: Map<ThemeName, SafeSet>,

    val dominant: Map<ThemeName, String>,

    val domSafe: Map<ThemeName, SafeSet>,

    val onArt: String,
) {

    fun safeFor(theme: ThemeName, look: BackdropLook): SafeSet = (if (look == BackdropLook.Dominant) domSafe else safe).getValue(theme)
}






object Accent {
    val NEUTRAL_ACCENT_HEX = Triple("#b8b2a7", "#dcd7ce", "#7a7468")
    const val ART_DARK = "#0b0b0e"
    val DEFAULT_GROUND = mapOf(ThemeName.Dark to "#222226", ThemeName.Light to "#d6d5d2")
    val DEFAULT_DOMINANT = mapOf(ThemeName.Dark to "#3d3a36", ThemeName.Light to "#e9e6df")


    val TEXT_TOKENS = mapOf(
        ThemeName.Dark to Triple("#ffffff", "#d6d6de", "#b4b4be"),
        ThemeName.Light to Triple("#1a1a1f", "#3e3e46", "#4c4c54"),
    )
    val DOMINANT_MAX_SATURATION = mapOf(ThemeName.Dark to 0.46, ThemeName.Light to 0.3)


    data class Treatment(val saturate: Double, val brightness: Double, val dim: DoubleArray, val glass: DoubleArray)

    val BACKDROP = mapOf(
        ThemeName.Dark to Treatment(1.05, 0.55, doubleArrayOf(8.0, 8.0, 10.0, 0.3), doubleArrayOf(255.0, 255.0, 255.0, 0.06)),
        ThemeName.Light to Treatment(1.0, 1.02, doubleArrayOf(244.0, 243.0, 240.0, 0.62), doubleArrayOf(0.0, 0.0, 0.0, 0.06)),
    )

    const val DOMINANT_TWEEN_MS = 600
    private const val TARGET_CONTRAST = 4.6
    private const val LIGHT_TRACK = "#d2d1cf"
    private const val GRID = 6
    private const val SIZE = 48
    private const val BINS = 24

    private fun clamp(n: Double, lo: Double, hi: Double) = min(hi, max(lo, n))


    fun treatBackdrop(r: Double, g: Double, b: Double, t: Treatment): DoubleArray {
        val s = t.saturate
        val nr = (0.213 + 0.787 * s) * r + (0.715 - 0.715 * s) * g + (0.072 - 0.072 * s) * b
        val ng = (0.213 - 0.213 * s) * r + (0.715 + 0.285 * s) * g + (0.072 - 0.072 * s) * b
        val nb = (0.213 - 0.213 * s) * r + (0.715 - 0.715 * s) * g + (0.072 + 0.928 * s) * b
        return doubleArrayOf(clamp(nr * t.brightness, 0.0, 255.0), clamp(ng * t.brightness, 0.0, 255.0), clamp(nb * t.brightness, 0.0, 255.0))
    }


    fun groundFromPixels(data: IntArray, stride: Int = 4): Map<ThemeName, String> {
        val n = data.size / stride
        class Blk { var r = 0.0; var g = 0.0; var b = 0.0; var n = 0 }
        val blocks = HashMap<Int, Blk>()
        fun px(i: Int): DoubleArray? {
            if (stride == 4 && data[i * 4 + 3] < 128) return null
            return doubleArrayOf(data[i * stride].toDouble(), data[i * stride + 1].toDouble(), data[i * stride + 2].toDouble())
        }
        fun add(k: Int, c: DoubleArray) {
            val o = blocks.getOrPut(k) { Blk() }
            o.r += c[0]; o.g += c[1]; o.b += c[2]; o.n++
        }
        if (n == SIZE * SIZE) {
            val tile = SIZE / GRID
            for (i in 0 until n) {
                val c = px(i) ?: continue
                add(((i / SIZE) / tile) * GRID + (i % SIZE) / tile, c)
            }
        } else {
            val count = max(1, min(GRID * GRID, n))
            for (i in 0 until n) {
                val c = px(i) ?: continue
                add(min(count - 1, floor(i.toDouble() * count / n).toInt()), c)
            }
        }
        val ordered = blocks.keys.sorted().map { blocks.getValue(it) }.filter { it.n > 0 }
        val out = HashMap<ThemeName, String>()
        for (theme in listOf(ThemeName.Dark, ThemeName.Light)) {
            val t = BACKDROP.getValue(theme)
            val grounds = ordered.map { b ->
                val treated = treatBackdrop(b.r / b.n, b.g / b.n, b.b / b.n, t)
                compositeOver(t.glass, compositeOver(t.dim, treated))
            }.sortedBy { luminance(it) }
            if (grounds.isEmpty()) {
                out[theme] = DEFAULT_GROUND.getValue(theme)
                continue
            }
            val g = if (theme == ThemeName.Dark) grounds[max(0, grounds.size - 2)] else grounds[min(grounds.size - 1, 1)]
            out[theme] = rgbToHex(g[0], g[1], g[2])
        }
        return out
    }

    fun dominantGround(bg: String, theme: ThemeName): String {
        val c = compositeOver(BACKDROP.getValue(theme).glass, hexToRgb(bg))
        return rgbToHex(c[0], c[1], c[2])
    }

    fun dominantRgbFromPixels(data: IntArray, stride: Int = 4): DoubleArray {
        val w = DoubleArray(BINS); val br = DoubleArray(BINS); val bg = DoubleArray(BINS); val bb = DoubleArray(BINS)
        var mr = 0.0; var mg = 0.0; var mb = 0.0; var mn = 0
        var i = 0
        while (i + 2 < data.size) {
            if (stride == 4 && data[i + 3] < 128) { i += stride; continue }
            val r = data[i].toDouble(); val g = data[i + 1].toDouble(); val b = data[i + 2].toDouble()
            mr += r; mg += g; mb += b; mn++
            val hsl = rgbToHsl(r, g, b)
            val (h, s, l) = Triple(hsl[0], hsl[1], hsl[2])
            if (!(s < 0.18 || l < 0.14 || l > 0.88)) {
                val wt = s.pow(1.4) * (1 - abs(2 * l - 1)).pow(1.1)
                val k = floor(h / (360.0 / BINS)).toInt() % BINS
                w[k] += wt; br[k] += wt * r; bg[k] += wt * g; bb[k] += wt * b
            }
            i += stride
        }
        var best = 0
        var bestW = -1.0
        for (k in 0 until BINS) {
            val ww = w[k] + 0.5 * w[(k + BINS - 1) % BINS] + 0.5 * w[(k + 1) % BINS]
            if (ww > bestW) { bestW = ww; best = k }
        }
        if (w[best] > 0) return doubleArrayOf(br[best] / w[best], bg[best] / w[best], bb[best] / w[best])
        return if (mn > 0) doubleArrayOf(mr / mn, mg / mn, mb / mn) else doubleArrayOf(128.0, 128.0, 128.0)
    }


    fun dominantBackground(rgb: DoubleArray, theme: ThemeName): String {
        val hsl = rgbToHsl(rgb[0], rgb[1], rgb[2])
        val h = hsl[0]
        val s = min(hsl[1], DOMINANT_MAX_SATURATION.getValue(theme))
        val l0 = hsl[2]
        val (_, dim, faint) = TEXT_TOKENS.getValue(theme)
        val text = if (theme == ThemeName.Dark) "#f5f5f7" else TEXT_TOKENS.getValue(theme).first
        fun ok(hex: String): Boolean {
            val g = dominantGround(hex, theme)
            return contrastRatio(text, hex) >= 6 && contrastRatio(dim, hex) >= 4.5 && contrastRatio(faint, hex) >= 3 &&
                contrastRatio(text, g) >= 4.5 && contrastRatio(dim, g) >= 3
        }
        if (theme == ThemeName.Dark) {
            var l = clamp(l0, 0.35, 0.5)
            while (l >= 0.12) {
                val hex = hslToHex(h, s, l)
                if (ok(hex)) return hex
                l -= 0.01
            }
            return hslToHex(h, s, 0.12)
        }
        var l = 0.9
        while (l >= 0.6) {
            val hex = hslToHex(h, s, l)
            if (ok(hex)) return hex
            l -= 0.01
        }
        return hslToHex(h, s, 0.6)
    }

    fun dominantFromPixels(data: IntArray, stride: Int = 4): Map<ThemeName, String> {
        val rgb = dominantRgbFromPixels(data, stride)
        return mapOf(ThemeName.Dark to dominantBackground(rgb, ThemeName.Dark), ThemeName.Light to dominantBackground(rgb, ThemeName.Light))
    }

    fun safeSetFor(h: Double, s: Double, theme: ThemeName, ground: String): SafeSet {
        val start = hslToHex(h, min(0.9, s + 0.05), if (theme == ThemeName.Dark) 0.72 else 0.4)
        val prefer = if (theme == ThemeName.Dark) ColorMath.Polarity.Lighter else ColorMath.Polarity.Darker
        val g = hexToRgb(ground)
        val safe = ensureContrast(start, g, 3.0, prefer, accept = { hex -> pickReadable(hex, 4.5).ok })
        return SafeSet(safe, pickReadable(safe, 4.5).color, ensureContrast(start, g, 4.5, prefer), ground)
    }

    fun domSafeFor(h: Double, s: Double, dominant: Map<ThemeName, String>): Map<ThemeName, SafeSet> = mapOf(
        ThemeName.Dark to safeSetFor(h, s, ThemeName.Dark, dominantGround(dominant.getValue(ThemeName.Dark), ThemeName.Dark)),
        ThemeName.Light to safeSetFor(h, s, ThemeName.Light, dominantGround(dominant.getValue(ThemeName.Light), ThemeName.Light)),
    )


    fun neutralPalette(ground: Map<ThemeName, String> = DEFAULT_GROUND, dominant: Map<ThemeName, String> = DEFAULT_DOMINANT): AccentPalette {
        val (accent, hi, lo) = NEUTRAL_ACCENT_HEX
        val acc = hexToRgb(accent)
        val s = clamp(rgbToHsl(acc[0], acc[1], acc[2])[1], 0.0, 0.85)
        val hue = 40.0
        return AccentPalette(
            accent = accent, hi = hi, lo = lo, onAccent = INK, hue = 40,
            safe = mapOf(ThemeName.Dark to safeSetFor(hue, s, ThemeName.Dark, ground.getValue(ThemeName.Dark)), ThemeName.Light to safeSetFor(hue, s, ThemeName.Light, ground.getValue(ThemeName.Light))),
            dominant = dominant,
            domSafe = domSafeFor(hue, s, dominant),
            onArt = ensureContrast(hi, ART_DARK, 4.5),
        )
    }


    val NEUTRAL: AccentPalette by lazy { neutralPalette() }

    private fun paletteFor(h: Double, s: Double, ground: Map<ThemeName, String>, dominant: Map<ThemeName, String>): AccentPalette {
        val steps = doubleArrayOf(0.0, 0.01, -0.01, 0.02, -0.02, 0.03, -0.03, 0.04, -0.04, 0.05, -0.05, 0.06, -0.06, 0.07, -0.07, 0.08, -0.08)
        var bestD = 0.0; var bestOn = INK; var bestRatio = -1.0; var found = false
        for (d in steps) {
            val accent = hslToHex(h, s, 0.58 + d)
            val white = contrastRatio(WHITE, accent)
            val ink = contrastRatio(INK, accent)
            val on = if (white >= ink) WHITE else INK
            val ratio = max(white, ink)
            if (!found || ratio > bestRatio) { bestD = d; bestOn = on; bestRatio = ratio; found = true }
            if (ratio >= TARGET_CONTRAST) { bestD = d; bestOn = on; bestRatio = ratio; break }
        }
        val d = bestD
        val accent = hslToHex(h, s, 0.58 + d)
        val loS = min(0.85, s + 0.05)
        var loL = 0.4 + d
        while (loL > 0.2 && contrastRatio(hslToHex(h, loS, loL), LIGHT_TRACK) < 3.1) loL -= 0.01
        val hi = hslToHex(h, min(0.9, s + 0.05), 0.72 + d)
        return AccentPalette(
            accent = accent, hi = hi, lo = hslToHex(h, loS, loL), onAccent = bestOn,
            hue = ColorMath.jsRound(h) % 360,
            safe = mapOf(ThemeName.Dark to safeSetFor(h, s, ThemeName.Dark, ground.getValue(ThemeName.Dark)), ThemeName.Light to safeSetFor(h, s, ThemeName.Light, ground.getValue(ThemeName.Light))),
            dominant = dominant,
            domSafe = domSafeFor(h, s, dominant),
            onArt = ensureContrast(hi, ART_DARK, 4.5),
        )
    }


    fun accentFromPixels(data: IntArray, stride: Int = 4): AccentPalette? {
        val w = DoubleArray(BINS); val hs = DoubleArray(BINS); val ss = DoubleArray(BINS)
        var i = 0
        while (i + 2 < data.size) {
            if (stride == 4 && data[i + 3] < 128) { i += stride; continue }
            val hsl = rgbToHsl(data[i].toDouble(), data[i + 1].toDouble(), data[i + 2].toDouble())
            val (h, s, l) = Triple(hsl[0], hsl[1], hsl[2])
            if (!(s < 0.18 || l < 0.14 || l > 0.88)) {
                val wt = s.pow(1.4) * (1 - abs(2 * l - 1)).pow(1.1)
                val k = floor(h / (360.0 / BINS)).toInt() % BINS
                w[k] += wt; hs[k] += wt * h; ss[k] += wt * s
            }
            i += stride
        }
        var best = 0
        var bestW = -1.0
        for (k in 0 until BINS) {
            val ww = w[k] + 0.5 * w[(k + BINS - 1) % BINS] + 0.5 * w[(k + 1) % BINS]
            if (ww > bestW) { bestW = ww; best = k }
        }
        if (w[best] == 0.0) return null
        return paletteFor(hs[best] / w[best], clamp(ss[best] / w[best], 0.55, 0.82), groundFromPixels(data, stride), dominantFromPixels(data, stride))
    }


    fun paletteFromPixels(data: IntArray, stride: Int = 4): AccentPalette =
        accentFromPixels(data, stride) ?: neutralPalette(groundFromPixels(data, stride), dominantFromPixels(data, stride))
}
