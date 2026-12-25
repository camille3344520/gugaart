package com.gugugaga.danmaku

import kotlin.math.floor







internal const val JS_WS = "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"


internal const val S = "[$JS_WS]"

private val WS_EDGE = Regex("^$S+|$S+\\z")

internal fun jsTrim(s: String): String = s.replace(WS_EDGE, "")


internal fun jsRound(x: Double): Double = floor(x + 0.5)

private val PARSE_INT = Regex("^$S*[+-]?\\d+")
private val PARSE_FLOAT = Regex("^$S*([+-]?(?:\\d+\\.?\\d*(?:[eE][+-]?\\d+)?|\\.\\d+(?:[eE][+-]?\\d+)?))")


internal fun jsParseLong(s: String?): Long? {
    if (s == null) return null
    val m = PARSE_INT.find(s) ?: return null
    val digits = jsTrim(m.value)
    return digits.toLongOrNull() ?: if (digits.startsWith("-")) Long.MIN_VALUE else Long.MAX_VALUE
}


internal fun jsParseInt(s: String?): Int? = jsParseLong(s)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()


internal fun jsParseFloat(s: String?): Double? {
    if (s == null) return null
    val m = PARSE_FLOAT.find(s) ?: return null
    return m.groupValues[1].toDoubleOrNull()
}


internal fun num(d: Double): String = com.gugugaga.core.jsNumberToString(d)


internal fun pad2(n: Int): String = n.toString().padStart(2, '0')


internal fun sgn(n: Double): String = if (n > 0) "+${num(n)}" else num(n)
