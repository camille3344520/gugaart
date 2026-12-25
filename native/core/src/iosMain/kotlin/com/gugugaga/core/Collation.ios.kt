package com.gugugaga.core

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCaseInsensitiveSearch
import platform.Foundation.NSDiacriticInsensitiveSearch
import platform.Foundation.NSLocale
import platform.Foundation.NSMakeRange
import platform.Foundation.NSString
import platform.Foundation.NSWidthInsensitiveSearch
import platform.Foundation.compare







private val zhHans = NSLocale(localeIdentifier = "zh_Hans_CN")

private val BASE = NSCaseInsensitiveSearch or NSDiacriticInsensitiveSearch or NSWidthInsensitiveSearch





private fun isHan(c: Char): Boolean = when (c.code) {
    in 0x2E80..0x2E99, in 0x2E9B..0x2EF3, in 0x2F00..0x2FD5, 0x3005, 0x3007, in 0x3021..0x3029, in 0x3038..0x303B,
    in 0x3400..0x4DBF, in 0x4E00..0x9FFF, in 0xF900..0xFA6D, in 0xFA70..0xFAD9 -> true
    else -> false
}

private fun runClass(c: Char): Int = when {
    c in '0'..'9' -> 0
    isHan(c) -> 1
    else -> 2
}

private fun runs(s: String): List<String> {
    val out = ArrayList<String>()
    var start = 0
    for (i in 1..s.length) {
        if (i == s.length || runClass(s[i]) != runClass(s[start])) {
            out.add(s.substring(start, i))
            start = i
        }
    }
    return if (s.isEmpty()) emptyList() else out
}

@OptIn(ExperimentalForeignApi::class)
private fun collate(x: String, y: String): Int {
    @Suppress("CAST_NEVER_SUCCEEDS")
    val r = (x as NSString).compare(y, options = BASE, range = NSMakeRange(0u, x.length.toULong()), locale = zhHans)
    return r.toInt().coerceIn(-1, 1)
}

actual fun collateLabels(a: String, b: String): Int {
    val ra = runs(a)
    val rb = runs(b)
    for (i in 0 until minOf(ra.size, rb.size)) {
        val x = ra[i]
        val y = rb[i]
        val cx = runClass(x[0])
        val cy = runClass(y[0])
        val c = when {
            cx != cy -> cx.compareTo(cy)
            cx == 0 -> compareNumeric(x, y)
            else -> collate(x, y)
        }
        if (c != 0) return c
    }
    return ra.size.compareTo(rb.size)
}

private fun compareNumeric(x: String, y: String): Int {
    val a = x.trimStart('0')
    val b = y.trimStart('0')
    if (a.length != b.length) return a.length.compareTo(b.length)
    return a.compareTo(b)
}
