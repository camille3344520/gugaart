package com.gugugaga.ds.icons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlin.concurrent.Volatile
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt


internal expect fun imageBitmapOfArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap








internal expect fun readPremultiplied(src: ImageBitmap, out: IntArray): Boolean






























internal object IconRaster : SynchronizedObject() {

    const val CACHE_LIMIT = 300

    private class Key(val src: ImageBitmap, val px: Int) {
        override fun equals(other: Any?) = other is Key && other.src === src && other.px == px
        override fun hashCode() = src.hashCode() * 31 + px
    }

    private val cache = LinkedHashMap<Key, ImageBitmap>()


    fun scaled(src: ImageBitmap, px: Int): ImageBitmap? {
        if (px <= 0 || src.width <= 0 || src.height <= 0) return null
        val key = Key(src, px)
        cached(key)?.let { return it }
        val out = render(src, px) ?: return null
        store(key, out)
        return out
    }











    fun snapOffset(origin: Offset, box: Size, bitmapPx: Int): Offset = Offset(
        snap(origin.x, (box.width - bitmapPx) / 2f),
        snap(origin.y, (box.height - bitmapPx) / 2f),
    )


    const val FRAC_STEPS = 4096f


    private fun snap(origin: Float, centreShift: Float): Float {
        val frac = round((origin - floor(origin)) * FRAC_STEPS) / FRAC_STEPS
        return floor(frac + centreShift + 0.5f) - frac
    }





    @Volatile
    var rasterizations: Int = 0
        private set


    fun resetCache() = synchronized(this) {
        cache.clear()
        rasterizations = 0
    }

    private fun cached(key: Key): ImageBitmap? = synchronized(this) {
        val hit = cache.remove(key) ?: return null
        cache[key] = hit
        hit
    }

    private fun store(key: Key, bitmap: ImageBitmap) = synchronized(this) {
        cache.remove(key)
        cache[key] = bitmap
        rasterizations++
        while (cache.size > CACHE_LIMIT) {
            val eldest = cache.keys.iterator()
            eldest.next()
            eldest.remove()
        }
    }

    private fun render(src: ImageBitmap, px: Int): ImageBitmap? {
        val pixels = source(src) ?: return null
        val exact = if (src.width == px && src.height == px) pixels else areaAverage(pixels, src.width, src.height, px)
        return imageBitmapOfArgb(exact, px, px)
    }


    private fun source(src: ImageBitmap): IntArray? {
        val argb = IntArray(src.width * src.height)
        return if (readPremultiplied(src, argb)) argb else null
    }





    private fun areaAverage(src: IntArray, sw: Int, sh: Int, px: Int): IntArray {
        val tx = taps(sw, px)
        val ty = taps(sh, px)


        val mid = IntArray(px * sh)
        var o = 0
        for (y in 0 until sh) {
            val row = y * sw
            for (x in 0 until px) {
                val start = tx.start[x]
                val n = tx.count[x]
                val w = tx.weights[x]
                var span = 0
                for (k in 0 until n) span = span or src[row + start + k]
                if (span == 0) {
                    mid[o++] = 0
                    continue
                }
                var a = 0
                var r = 0
                var g = 0
                var b = 0
                for (k in 0 until n) {
                    val p = src[row + start + k]
                    val wt = w[k]
                    a += (p ushr 24) * wt
                    r += ((p ushr 16) and 255) * wt
                    g += ((p ushr 8) and 255) * wt
                    b += (p and 255) * wt
                }
                mid[o++] = pack(a, r, g, b)
            }
        }

        val out = IntArray(px * px)
        o = 0
        for (y in 0 until px) {
            val start = ty.start[y]
            val n = ty.count[y]
            val w = ty.weights[y]
            for (x in 0 until px) {
                var span = 0
                for (k in 0 until n) span = span or mid[(start + k) * px + x]
                if (span == 0) {
                    out[o++] = 0
                    continue
                }
                var a = 0
                var r = 0
                var g = 0
                var b = 0
                for (k in 0 until n) {
                    val p = mid[(start + k) * px + x]
                    val wt = w[k]
                    a += (p ushr 24) * wt
                    r += ((p ushr 16) and 255) * wt
                    g += ((p ushr 8) and 255) * wt
                    b += (p and 255) * wt
                }
                out[o++] = pack(a, r, g, b)
            }
        }
        return out
    }


    private fun pack(a: Int, r: Int, g: Int, b: Int): Int {
        val av = (a + HALF) shr SHIFT
        val rr = minOf((r + HALF) shr SHIFT, av)
        val gg = minOf((g + HALF) shr SHIFT, av)
        val bb = minOf((b + HALF) shr SHIFT, av)
        return (av shl 24) or (rr shl 16) or (gg shl 8) or bb
    }


    private const val SHIFT = 14
    private const val ONE = 1 shl SHIFT
    private const val HALF = 1 shl (SHIFT - 1)


    private class Taps(val start: IntArray, val count: IntArray, val weights: Array<IntArray>)

    private val tapsCache = HashMap<Long, Taps>()

    private fun taps(srcN: Int, dstN: Int): Taps = synchronized(this) {
        val key = (srcN.toLong() shl 32) or dstN.toLong()
        tapsCache[key]?.let { return it }
        buildTaps(srcN, dstN).also { tapsCache[key] = it }
    }

    private fun buildTaps(srcN: Int, dstN: Int): Taps {
        val scale = srcN.toFloat() / dstN
        val start = IntArray(dstN)
        val count = IntArray(dstN)
        val weights = Array(dstN) { IntArray(0) }
        for (i in 0 until dstN) {
            val from = i * scale
            val to = (i + 1) * scale
            val lo = max(0, floor(from).toInt())
            val hi = min(srcN - 1, ceil(to).toInt() - 1)
            val n = hi - lo + 1
            val w = IntArray(n)
            var sum = 0
            var largest = 0
            for (j in 0 until n) {
                val index = lo + j
                val overlap = min(to, (index + 1).toFloat()) - max(from, index.toFloat())
                val v = max(0f, overlap) / scale * ONE
                w[j] = v.roundToInt()
                sum += w[j]
                if (w[j] > w[largest]) largest = j
            }

            w[largest] += ONE - sum
            start[i] = lo
            count[i] = n
            weights[i] = w
        }
        return Taps(start, count, weights)
    }
}