package com.gugugaga.danmaku

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer

internal actual fun nfkc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)

internal actual fun currentTimeMillis(): Long = System.currentTimeMillis()

internal actual fun jsToFixed(x: Double, digits: Int): String {
    if (x.isNaN()) return "NaN"
    if (x.isInfinite()) return if (x > 0) "Infinity" else "-Infinity"

    val neg = x < 0
    val body = BigDecimal(kotlin.math.abs(x)).setScale(digits, RoundingMode.HALF_UP).toPlainString()
    return if (neg) "-$body" else body
}
