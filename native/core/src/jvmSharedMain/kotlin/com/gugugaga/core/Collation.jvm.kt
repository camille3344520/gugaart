package com.gugugaga.core

import java.text.Collator
import java.util.Locale









private val collator: Collator = Collator.getInstance(Locale.forLanguageTag("zh-Hans-CN")).apply { strength = Collator.PRIMARY }

private fun runClass(c: Char): Int = when {
    c in '0'..'9' -> 0
    Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN -> 1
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
            else -> collator.compare(x, y)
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
