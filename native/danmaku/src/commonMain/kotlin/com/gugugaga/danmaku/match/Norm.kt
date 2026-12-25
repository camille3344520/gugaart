package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.jsTrim
import com.gugugaga.danmaku.nfkc







private fun codePointStrings(s: String): List<String> {
    val out = ArrayList<String>(s.length)
    var i = 0
    while (i < s.length) {
        val n = if (s[i].isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()) 2 else 1
        out.add(s.substring(i, i + n))
        i += n
    }
    return out
}

private val t2sMap: Map<Char, String> by lazy {


    val trad = codePointStrings(T2S_TRAD)
    val simp = codePointStrings(T2S_SIMP)
    check(trad.size == simp.size) { "t2s table strings are not index-aligned" }
    HashMap<Char, String>(trad.size * 2).also { m -> for (i in trad.indices) { check(trad[i].length == 1); m[trad[i][0]] = simp[i] } }
}


fun t2s(input: String): String {
    val map = t2sMap
    var changed = false
    val sb = StringBuilder(input.length)
    for (ch in input) {
        val s = map[ch]
        if (s != null) {
            sb.append(s)
            changed = true
        } else sb.append(ch)
    }
    return if (changed) sb.toString() else input
}

private val CN_DIGIT: Map<Char, Int> = mapOf('零' to 0, '〇' to 0, '一' to 1, '二' to 2, '两' to 2, '兩' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)

private val ASCII_DIGITS = Regex("^[0-9]+\\z")
private val CN_NUMERAL = Regex("^[零〇一二两兩三四五六七八九十百]+\\z")


fun cnToInt(input: String): Long? {
    val s = jsTrim(input)
    if (s.isEmpty()) return null
    if (ASCII_DIGITS.matches(s)) return s.toLongOrNull() ?: Long.MAX_VALUE
    if (!CN_NUMERAL.matches(s)) return null
    var total = 0L
    var current = 0L
    for (ch in s) {
        when (ch) {
            '百' -> {
                total += (if (current != 0L) current else 1L) * 100
                current = 0
            }
            '十' -> {
                total += (if (current != 0L) current else 1L) * 10
                current = 0
            }
            else -> {
                val d = CN_DIGIT[ch] ?: return null
                current = current * 10 + d
            }
        }
    }
    return total + current
}

private val ROMAN: Map<String, Int> = mapOf("i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5, "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9, "x" to 10)


fun romanToInt(input: String): Int? = ROMAN[input.lowercase()]


private const val SEPARATOR_CHARS = ":：;；,，.。·・•-‐‑–—―_/\\|!！?？~～…\"'`´‘’“”「」『』《》〈〉<>()（）[]【】{}、+＋=*&^%$#@"

private fun isJsSpace(c: Char): Boolean =
    c == ' ' || c == '\t' || c == '\n' || c == '\u000B' || c == '\u000C' || c == '\r' || c == ' ' || c == ' ' ||
        (c in ' '..' ') || c == ' ' || c == ' ' || c == ' ' || c == ' ' || c == '　' || c == '﻿'

private fun isSeparator(c: Char): Boolean = isJsSpace(c) || SEPARATOR_CHARS.indexOf(c) >= 0





fun foldTitle(input: String): String {
    val s = t2s(nfkc(input).lowercase())
    val sb = StringBuilder(s.length)
    var inSep = false
    for (c in s) {
        if (isSeparator(c)) {
            inSep = true
        } else {
            if (inSep) sb.append(' ')
            inSep = false
            sb.append(c)
        }
    }
    if (inSep) sb.append(' ')
    return jsTrim(sb.toString())
}


fun norm(input: String): String = foldTitle(input).filterNot { isJsSpace(it) }

fun hasCjk(s: String): Boolean {
    for (c in s) if (c in '㐀'..'䶿' || c in '一'..'鿿' || c in '぀'..'ヿ' || c in '가'..'힯') return true
    return false
}


fun dice(a: String, b: String): Double {
    if (a == b) return 1.0
    if (a.length < 2 || b.length < 2) return 0.0
    val grams = HashMap<String, Int>()
    for (i in 0 until a.length - 1) {
        val g = a.substring(i, i + 2)
        grams[g] = (grams[g] ?: 0) + 1
    }
    var overlap = 0
    for (i in 0 until b.length - 1) {
        val g = b.substring(i, i + 2)
        val n = grams[g]
        if (n != null && n != 0) {
            overlap++
            grams[g] = n - 1
        }
    }
    return (2.0 * overlap) / ((a.length - 1) + (b.length - 1)).toDouble()
}
