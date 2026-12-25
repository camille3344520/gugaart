package com.gugugaga.ds.glass

/*
 * The weighted frost cloud (weightedBlur) follows liquid_glass_layer.dart:907-921 of liquid_glass_widgets (MIT, Copyright (c) 2024-2026
 * Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets @ 62cca469; see native/NOTICE.
 */

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt







const val FROST_DOWNSCALE = 4












fun blurredCopy(src: ImageBitmap, sigmaPx: Float, downscale: Int = 1, weight: Float = 1f): ImageBitmap {
    val w = src.width
    val h = src.height
    val px = IntArray(w * h)
    src.readPixels(px, 0, 0, w, h)
    val factor = downscale.coerceAtLeast(1)
    val (small, sw, sh) = if (factor > 1) downsampleArgb(px, w, h, factor) else Triple(px, w, h)
    val sigma = frostSigma(sigmaPx, factor)
    if (weight != 1f && weight > 0f) {
        weightedBlur(small, sw, sh, sigma, weight)
    } else if (sigma >= 0.5f) {
        for (r in boxRadii(sigma)) {
            boxH(small, sw, sh, r)
            boxV(small, sw, sh, r)
        }
    }
    return imageBitmapFromArgb(sw, sh, small)
}





internal fun weightedBlur(px: IntArray, w: Int, h: Int, sigma: Float, weight: Float) {
    val n = w * h
    val cr = FloatArray(n)
    val cg = FloatArray(n)
    val cb = FloatArray(n)
    val cw = FloatArray(n)
    for (i in 0 until n) {
        val c = px[i]
        val r = ((c shr 16) and 255) / 255f
        val g = ((c shr 8) and 255) / 255f
        val b = (c and 255) / 255f
        val luma = GlassModel.luma(r, g, b)
        val wt = 1f + (weight - 1f) * luma
        cr[i] = r * wt; cg[i] = g * wt; cb[i] = b * wt; cw[i] = wt
    }
    if (sigma >= 0.5f) {
        for (r in boxRadii(sigma)) {
            for (ch in arrayOf(cr, cg, cb, cw)) { boxHF(ch, w, h, r); boxVF(ch, w, h, r) }
        }
    }
    for (i in 0 until n) {
        val wt = max(cw[i], 1e-5f)
        px[i] = pack(255f, cr[i] / wt * 255f, cg[i] / wt * 255f, cb[i] / wt * 255f)
    }
}

private fun boxHF(a: FloatArray, w: Int, h: Int, r: Int) {
    if (r <= 0) return
    val line = FloatArray(w)
    val norm = 1f / (2 * r + 1)
    for (y in 0 until h) {
        val o = y * w
        var s = 0f
        for (k in -r..r) s += a[o + k.coerceIn(0, w - 1)]
        for (x in 0 until w) {
            line[x] = s * norm
            s += a[o + (x + r + 1).coerceIn(0, w - 1)] - a[o + (x - r).coerceIn(0, w - 1)]
        }
        line.copyInto(a, o)
    }
}

private fun boxVF(a: FloatArray, w: Int, h: Int, r: Int) {
    if (r <= 0) return
    val col = FloatArray(h)
    val norm = 1f / (2 * r + 1)
    for (x in 0 until w) {
        var s = 0f
        for (k in -r..r) s += a[k.coerceIn(0, h - 1) * w + x]
        for (y in 0 until h) {
            col[y] = s * norm
            s += a[(y + r + 1).coerceIn(0, h - 1) * w + x] - a[(y - r).coerceIn(0, h - 1) * w + x]
        }
        for (y in 0 until h) a[y * w + x] = col[y]
    }
}


internal fun frostSigma(sigmaPx: Float, downscale: Int): Float = sigmaPx / downscale.coerceAtLeast(1)






internal fun downsampleArgb(px: IntArray, w: Int, h: Int, factor: Int): Triple<IntArray, Int, Int> {
    val f = factor.coerceAtLeast(1)
    if (f == 1 || w <= 0 || h <= 0) return Triple(px, w, h)
    val sw = maxOf(1, w / f)
    val sh = maxOf(1, h / f)
    val out = IntArray(sw * sh)
    for (y in 0 until sh) {
        val y0 = y * f
        val y1 = minOf(h, y0 + f)
        for (x in 0 until sw) {
            val x0 = x * f
            val x1 = minOf(w, x0 + f)
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            var n = 0
            for (yy in y0 until y1) {
                val o = yy * w
                for (xx in x0 until x1) {
                    val c = px[o + xx]
                    a += c ushr 24
                    r += (c shr 16) and 255
                    g += (c shr 8) and 255
                    b += c and 255
                    n++
                }
            }
            if (n == 0) n = 1
            out[y * sw + x] = pack(a.toFloat() / n, r.toFloat() / n, g.toFloat() / n, b.toFloat() / n)
        }
    }
    return Triple(out, sw, sh)
}


expect fun imageBitmapFromArgb(width: Int, height: Int, argb: IntArray): ImageBitmap


internal fun boxRadii(sigma: Float, n: Int = 3): IntArray {
    val wIdeal = sqrt(12f * sigma * sigma / n + 1f)
    var wl = wIdeal.toInt()
    if (wl % 2 == 0) wl--
    val wu = wl + 2
    val mIdeal = (12f * sigma * sigma - n * wl * wl - 4f * n * wl - 3f * n) / (-4f * wl - 4f)
    val m = mIdeal.roundToInt()
    return IntArray(n) { i -> ((if (i < m) wl else wu) - 1) / 2 }
}

private fun boxH(px: IntArray, w: Int, h: Int, r: Int) {
    if (r <= 0) return
    val line = IntArray(w)
    val norm = 1f / (2 * r + 1)
    for (y in 0 until h) {
        val o = y * w
        var sa = 0; var sr = 0; var sg = 0; var sb = 0
        for (k in -r..r) {
            val c = px[o + k.coerceIn(0, w - 1)]
            sa += c ushr 24; sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255
        }
        for (x in 0 until w) {
            line[x] = pack(sa * norm, sr * norm, sg * norm, sb * norm)
            val cOut = px[o + (x - r).coerceIn(0, w - 1)]
            val cIn = px[o + (x + r + 1).coerceIn(0, w - 1)]
            sa += (cIn ushr 24) - (cOut ushr 24)
            sr += ((cIn shr 16) and 255) - ((cOut shr 16) and 255)
            sg += ((cIn shr 8) and 255) - ((cOut shr 8) and 255)
            sb += (cIn and 255) - (cOut and 255)
        }
        line.copyInto(px, o)
    }
}

private fun boxV(px: IntArray, w: Int, h: Int, r: Int) {
    if (r <= 0) return
    val col = IntArray(h)
    val norm = 1f / (2 * r + 1)
    for (x in 0 until w) {
        var sa = 0; var sr = 0; var sg = 0; var sb = 0
        for (k in -r..r) {
            val c = px[k.coerceIn(0, h - 1) * w + x]
            sa += c ushr 24; sr += (c shr 16) and 255; sg += (c shr 8) and 255; sb += c and 255
        }
        for (y in 0 until h) {
            col[y] = pack(sa * norm, sr * norm, sg * norm, sb * norm)
            val cOut = px[(y - r).coerceIn(0, h - 1) * w + x]
            val cIn = px[(y + r + 1).coerceIn(0, h - 1) * w + x]
            sa += (cIn ushr 24) - (cOut ushr 24)
            sr += ((cIn shr 16) and 255) - ((cOut shr 16) and 255)
            sg += ((cIn shr 8) and 255) - ((cOut shr 8) and 255)
            sb += (cIn and 255) - (cOut and 255)
        }
        for (y in 0 until h) px[y * w + x] = col[y]
    }
}

private fun pack(a: Float, r: Float, g: Float, b: Float): Int =
    (max(0, a.roundToInt().coerceAtMost(255)) shl 24) or (r.roundToInt().coerceIn(0, 255) shl 16) or
        (g.roundToInt().coerceIn(0, 255) shl 8) or b.roundToInt().coerceIn(0, 255)
