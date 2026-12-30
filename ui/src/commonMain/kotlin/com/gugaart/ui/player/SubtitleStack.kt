package com.gugaart.ui.player

import com.gugaart.ui.subtitle.isChineseLine









fun subtitleStackOrder(texts: List<String>, bottom: Boolean, before: Set<String> = emptySet()): List<Int> {
    val seen = HashSet<String>()
    val kept = texts.indices.filter { i -> texts[i].trim().let { it.isNotEmpty() && seen.add(it) } }
    fun chinese(i: Int) = texts[i].lines().any(::isChineseLine)
    if (kept.any(::chinese) && !kept.all(::chinese)) return kept.sortedBy { if (chinese(it)) 0 else 1 }
    if (kept.none { texts[it].trim() in before } || kept.all { texts[it].trim() in before }) return kept
    return kept.sortedBy { i -> (texts[i].trim() in before) == bottom }
}





fun subtitleShift(bottoms: List<Float>, lift: Float): Float =
    if (lift <= 0f) 0f else ((bottoms.filter { it > 0.5f }.maxOrNull() ?: 0f) - (1f - lift)).coerceAtLeast(0f)


fun subtitleInset(picture: Int, window: Int): Int = if (window <= 0) 0 else ((picture - window) / 2).coerceAtLeast(0)
