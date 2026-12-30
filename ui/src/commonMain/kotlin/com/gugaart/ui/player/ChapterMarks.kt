package com.gugaart.ui.player

import com.gugugaga.app.model.chapterTitle
import com.gugugaga.core.ChapterEntry
import kotlin.math.abs







private const val CHAPTER_APART_MS = 1_000L


const val CHAPTER_TICKS_MAX = 40


const val CHAPTER_BACK_MS = 3_000.0


private const val CHAPTER_SLACK_MS = 500.0


private const val CHAPTER_EARLY_MS = 15_000.0


private const val CHAPTER_EXACT_MS = 60_000.0


private val NUMBER_ONLY = Regex("""^\s*(?:chapter|章节|章節|第)\s*\d+\s*章?\s*$""", RegexOption.IGNORE_CASE)


private val TIME_ONLY = Regex("""^\s*\d{1,2}:\d{2}(?::\d{2})?(?:[.,]\d+)?\s*$""")





fun realChapters(all: List<ChapterEntry>, durationMs: Double): List<ChapterEntry> {
    val out = ArrayList<ChapterEntry>(all.size)
    for (c in all.sortedBy { it.startMs }) {
        if (c.startMs < 0 || durationMs > 0 && c.startMs >= durationMs) continue
        if (out.isEmpty() || c.startMs - out.last().startMs >= CHAPTER_APART_MS) out += c
    }
    return if (out.size < 2 || evenlyCut(out)) emptyList() else out
}


private fun evenlyCut(list: List<ChapterEntry>): Boolean {
    if (list.any(::chapterNamed)) return false
    val gaps = list.zipWithNext { a, b -> b.startMs - a.startMs }
    if (gaps.any { abs(it - gaps[0]) > CHAPTER_APART_MS }) return false
    return gaps.size > 1 || (gaps[0] + CHAPTER_APART_MS) % 60_000 <= CHAPTER_APART_MS * 2
}


fun chapterNamed(c: ChapterEntry): Boolean = c.name.isNotBlank() && !NUMBER_ONLY.matches(c.name) && !TIME_ONLY.matches(c.name)


fun chaptersNamed(list: List<ChapterEntry>): Boolean = list.any(::chapterNamed)


fun chapterName(list: List<ChapterEntry>, at: Int): String = chapterTitle(list[at].name.takeIf { chapterNamed(list[at]) } ?: "Chapter ${at + 1}")


fun chapterCount(list: List<ChapterEntry>, at: Int): String = "${at + 1} / ${list.size}"


fun chapterLine(list: List<ChapterEntry>, at: Int): String =
    "章节 ${chapterCount(list, at)}" + if (chapterNamed(list[at])) " · ${chapterName(list, at)}" else ""


fun chapterReached(list: List<ChapterEntry>, ms: Double): Int = list.indexOfLast { it.startMs <= ms + CHAPTER_SLACK_MS }


fun chapterIndexAt(list: List<ChapterEntry>, ms: Double): Int = chapterReached(list, ms).coerceAtLeast(0)


fun chapterJump(list: List<ChapterEntry>, ms: Double, dir: Int): Int? {
    if (dir > 0) return list.indexOfFirst { it.startMs > ms + CHAPTER_SLACK_MS }.takeIf { it >= 0 }
    val at = chapterReached(list, ms)
    return if (at < 0) null else if (ms - list[at].startMs > CHAPTER_BACK_MS) at else (at - 1).coerceAtLeast(0)
}





internal class ChapterGoal(val itemId: String, val startMs: Double) {

    private var early: Double? = null

    private fun before(ms: Double) = ms >= startMs - CHAPTER_EARLY_MS && ms < startMs

    fun at(ms: Double): Double = if (before(ms)) startMs else ms

    fun holds(ms: Double): Boolean {
        val last = early
        if (before(ms)) {
            early = ms
            return last == null || ms >= last - CHAPTER_APART_MS
        }
        if (ms >= startMs && ms < startMs + CHAPTER_BACK_MS) return true
        return last == null && (ms < startMs || ms > startMs + CHAPTER_EXACT_MS)
    }
}


fun chapterTicks(list: List<ChapterEntry>, durationMs: Double): List<Float> =
    if (durationMs <= 0 || list.size - 1 > CHAPTER_TICKS_MAX) emptyList() else list.drop(1).map { (it.startMs / durationMs).toFloat().coerceIn(0f, 1f) }
