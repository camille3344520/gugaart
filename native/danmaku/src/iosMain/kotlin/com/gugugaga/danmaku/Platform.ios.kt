package com.gugugaga.danmaku

import platform.Foundation.NSDate
import platform.Foundation.NSString
import platform.Foundation.precomposedStringWithCompatibilityMapping
import platform.Foundation.timeIntervalSince1970




@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun nfkc(s: String): String = (s as NSString).precomposedStringWithCompatibilityMapping


internal actual fun currentTimeMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()






internal actual fun jsToFixed(x: Double, digits: Int): String {
    if (x.isNaN()) return "NaN"
    if (x.isInfinite()) return if (x > 0) "Infinity" else "-Infinity"
    require(digits >= 0) { "digits must be >= 0" }

    val neg = x < 0
    val bits = kotlin.math.abs(x).toRawBits()
    val biased = ((bits ushr 52) and 0x7FF).toInt()
    val fraction = bits and ((1L shl 52) - 1)
    val m = if (biased == 0) fraction else fraction or (1L shl 52)
    val e = if (biased == 0) -1074 else biased - 1075
    val n = BigNat.of(m)
    repeat(digits) { n.mulSmall(10) }
    if (e >= 0) {
        n.shiftLeft(e)
    } else {
        val roundUp = n.testBit(-e - 1)
        n.shiftRight(-e)
        if (roundUp) n.addOne()
    }
    val plain = n.toDecimal().padStart(digits + 1, '0')
    val body = if (digits == 0) plain else plain.substring(0, plain.length - digits) + "." + plain.substring(plain.length - digits)
    return if (neg) "-$body" else body
}


private class BigNat private constructor(private val limbs: ArrayList<Long>) {
    fun mulSmall(k: Int) {
        var carry = 0L
        for (i in limbs.indices) {
            val v = limbs[i] * k + carry
            limbs[i] = v and MASK
            carry = v ushr 32
        }
        if (carry != 0L) limbs.add(carry)
    }

    fun shiftLeft(bitCount: Int) {
        val words = bitCount / 32
        val rest = bitCount % 32
        if (rest != 0) {
            var carry = 0L
            for (i in limbs.indices) {
                val v = (limbs[i] shl rest) or carry
                limbs[i] = v and MASK
                carry = v ushr 32
            }
            if (carry != 0L) limbs.add(carry)
        }
        repeat(words) { limbs.add(0, 0L) }
    }

    fun shiftRight(bitCount: Int) {
        val words = bitCount / 32
        val rest = bitCount % 32
        if (words >= limbs.size) {
            limbs.clear()
            return
        }
        repeat(words) { limbs.removeAt(0) }
        if (rest != 0) {
            for (i in limbs.indices) {
                val high = if (i + 1 < limbs.size) (limbs[i + 1] shl (32 - rest)) and MASK else 0L
                limbs[i] = (limbs[i] ushr rest) or high
            }
        }
        trim()
    }

    fun testBit(bit: Int): Boolean {
        val word = bit / 32
        return word < limbs.size && (limbs[word] ushr (bit % 32)) and 1L == 1L
    }

    fun addOne() {
        for (i in limbs.indices) {
            val v = limbs[i] + 1
            if (v <= MASK) {
                limbs[i] = v
                return
            }
            limbs[i] = 0L
        }
        limbs.add(1L)
    }


    fun toDecimal(): String {
        trim()
        if (limbs.isEmpty()) return "0"
        val chunks = ArrayList<Int>()
        while (limbs.isNotEmpty()) {
            var rem = 0L
            for (i in limbs.indices.reversed()) {
                val cur = (rem shl 32) or limbs[i]
                limbs[i] = cur / BILLION
                rem = cur % BILLION
            }
            chunks.add(rem.toInt())
            trim()
        }
        val sb = StringBuilder(chunks.last().toString())
        for (i in chunks.size - 2 downTo 0) sb.append(chunks[i].toString().padStart(9, '0'))
        return sb.toString()
    }

    private fun trim() {
        while (limbs.isNotEmpty() && limbs.last() == 0L) limbs.removeAt(limbs.size - 1)
    }

    companion object {
        private const val MASK = 0xFFFFFFFFL
        private const val BILLION = 1_000_000_000L

        fun of(v: Long): BigNat = BigNat(arrayListOf(v and MASK, v ushr 32)).also { it.trim() }
    }
}
