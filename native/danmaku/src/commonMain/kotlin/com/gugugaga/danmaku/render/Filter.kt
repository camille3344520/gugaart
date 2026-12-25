package com.gugugaga.danmaku.render

import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.DanmakuMode
import com.gugugaga.danmaku.JS_WS
import com.gugugaga.danmaku.S
import com.gugugaga.danmaku.jsTrim
import androidx.compose.ui.graphics.FilterQuality
import kotlin.math.pow


internal fun parseRegexWord(w: String): Regex? {
    val m = SLASHED.matchEntire(w) ?: return null


    val raw = m.groupValues[2].filter { it != 'g' && it != 'y' }
    if (raw.any { it !in "dimsuv" } || raw.toSet().size != raw.length || ('u' in raw && 'v' in raw)) return null
    val options = HashSet<RegexOption>()
    for (f in raw) {
        when (f) {
            'i' -> options.add(RegexOption.IGNORE_CASE)
            'm' -> options.add(RegexOption.MULTILINE)
            's' -> options.add(RegexOption.DOT_MATCHES_ALL)

        }
    }
    return try {
        Regex(jsPatternToJava(m.groupValues[1], 'm' in raw), options)
    } catch (_: Exception) {
        null
    }
}






internal fun jsPatternToJava(src: String, multiline: Boolean): String {
    val sb = StringBuilder(src.length + 8)
    var i = 0
    var inClass = false
    while (i < src.length) {
        val c = src[i]
        if (c == '\\' && i + 1 < src.length) {
            val n = src[i + 1]
            when {
                n == 's' -> sb.append(if (inClass) JS_WS else S)
                n == 'S' && !inClass -> sb.append("[^").append(JS_WS).append(']')
                else -> sb.append(c).append(n)
            }
            i += 2
            continue
        }
        if (inClass) {
            when (c) {
                ']' -> { inClass = false; sb.append(c) }
                '[' -> sb.append("\\[")
                '&' -> sb.append("\\&")
                else -> sb.append(c)
            }
        } else when {
            c == '[' -> { inClass = true; sb.append(c) }
            c == '$' && !multiline -> sb.append("\\z")
            else -> sb.append(c)
        }
        i++
    }
    return sb.toString()
}

private val SLASHED = Regex("^/(.+)/([a-z]*)\\z")





class BlockMatcher {
    private var literals: List<String> = emptyList()
    private var patterns: List<Regex> = emptyList()
    private var key = ""

    fun set(words: List<String>) {
        val k = words.joinToString("\u0000")
        if (k == key) return
        key = k
        val lits = ArrayList<String>()
        val pats = ArrayList<Regex>()
        for (raw in words) {
            val w = jsTrim(raw)
            if (w.isEmpty()) continue
            val re = parseRegexWord(w)
            if (re != null) {
                pats.add(re)
                continue
            }
            lits.add(w.lowercase())
        }
        literals = lits
        patterns = pats
    }

    val empty: Boolean get() = literals.isEmpty() && patterns.isEmpty()

    fun blocks(text: String): Boolean {
        if (empty) return false
        if (literals.isNotEmpty()) {
            val lower = text.lowercase()
            for (w in literals) if (lower.contains(w)) return true
        }
        for (re in patterns) if (re.containsMatchIn(text)) return true
        return false
    }
}





fun priorityOf(item: DanmakuItem): Int {
    var p = 0
    if (item.mode != DanmakuMode.Scroll) p += 2
    if ((item.color and 0xffffff) != 0xffffff) p += 1
    if ((item.size ?: 1.0) > 1.2) p += 1
    return p
}


fun dedupeKey(item: DanmakuItem): String = jsTrim(item.text)

private fun lin(c: Int): Double {
    val v = c / 255.0
    return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
}


fun luminance(color: Int): Double = 0.2126 * lin((color shr 16) and 255) + 0.7152 * lin((color shr 8) and 255) + 0.0722 * lin(color and 255)






fun needsLightOutline(color: Int): Boolean = luminance(color) < 0.179

fun cssColor(color: Int): String = "#" + (color and 0xffffff).toString(16).padStart(6, '0')


fun outlinePx(fontPx: Double): Double {
    val o = com.gugugaga.danmaku.jsRound(fontPx / 22)
    return if (o < 1) 1.0 else if (o > 3) 3.0 else o
}


fun glyphPad(fontPx: Double): Double = outlinePx(fontPx) * 3 + 2










fun spriteDpr(devicePixelRatio: Double, cap: Double, factor: Double): Double {
    val d = if (devicePixelRatio.isNaN() || devicePixelRatio <= 0.0) 1.0 else devicePixelRatio
    val c = if (cap.isNaN() || cap <= 0.0) d else cap
    val f = if (factor.isNaN() || factor <= 0.0) 1.0 else factor
    return maxOf(0.5, minOf(d, c) * f)
}


fun spriteFilterQuality(k: Float): FilterQuality = if (kotlin.math.abs(k - 1f) < 1e-4f) FilterQuality.Low else FilterQuality.Medium
