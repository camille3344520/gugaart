package com.gugugaga.app.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToLong








class StartupTimeline(private val now: () -> Double, val itemId: String, val kind: String) {
    private val t0 = now()
    private val spans = ArrayList<StartupSpan>()
    private var attempts = 0


    fun elapsed(): Long = (now() - t0).roundToLong()


    fun begin(name: String, note: String? = null) {
        spans += StartupSpan(name, elapsed(), null, note)
    }

    fun end(name: String, note: String? = null) {
        val i = spans.indexOfLast { it.name == name && it.endMs == null }
        val at = elapsed()
        if (i < 0) {
            spans += StartupSpan(name, at, at, note)
            return
        }
        val s = spans[i]
        spans[i] = s.copy(endMs = at, note = listOfNotNull(s.note, note).joinToString("，").ifEmpty { null })
    }


    fun mark(name: String, note: String? = null) {
        val at = elapsed()
        spans += StartupSpan(name, at, at, note)
    }

    fun has(name: String): Boolean = spans.any { it.name == name }


    fun markOnce(name: String, note: String? = null) {
        if (!has(name)) mark(name, note)
    }


    fun attemptStarted() {
        attempts++
    }

    fun snapshot(): List<StartupSpan> = spans.toList()

    fun report(firstFrame: Boolean, engine: String?, route: String?, net: String? = null): StartupReport =
        StartupReport(itemId, kind, elapsed(), firstFrame, spans.toList(), engine, route, net, switched = (attempts - 1).coerceAtLeast(0))
}


data class StartupSpan(val name: String, val startMs: Long, val endMs: Long?, val note: String? = null) {
    val durationMs: Long? get() = endMs?.let { it - startMs }
}


data class StartupReport(
    val itemId: String,

    val kind: String,

    val totalMs: Long,

    val firstFrame: Boolean,
    val spans: List<StartupSpan>,
    val engine: String?,

    val route: String?,

    val net: String? = null,

    val switched: Int = 0,
) {
    fun span(name: String): StartupSpan? = spans.lastOrNull { it.name == name }


















    fun timingLine(): String {
        fun total(name: String) = spans.filter { it.name == name }.sumOf { it.durationMs ?: 0L }
        val playbackInfo = spans.filter { it.name == "playbackInfo" }
        val open = total("load")
        val loadEnd = spans.lastOrNull { it.name == "load" && it.endMs != null }?.endMs
        val frameAt = span("firstFrame")?.startMs
        val firstFrame = if (firstFrame && frameAt != null && loadEnd != null) (frameAt - loadEnd).coerceAtLeast(0) else 0L
        val covered = coveredMs()
        val at = { name: String -> span(name)?.let { "@${it.startMs}" } ?: "-" }
        return buildString {
            append("timing item=").append(itemId.take(6))
            append(" engine=").append(engine ?: "-")
            append(" playbackInfo=").append(playbackInfo.sumOf { it.durationMs ?: 0L }).append("x").append(playbackInfo.size)
            append(" engineInit=").append(total("engine"))
            append(" open=").append(open)
            append(" firstFrame=").append(firstFrame)
            append(" total=").append(totalMs)
            append(" switched=").append(switched)
            append(" covered=").append(covered)
            append(" other=").append((totalMs - covered).coerceAtLeast(0))
            append(" bytes=").append(at("bytes"))
            append(" seek=").append(at("seeked"))
        }
    }


    private fun coveredMs(): Long {
        val ranges = spans.mapNotNull { s -> s.endMs?.let { e -> if (e > s.startMs) s.startMs to e else null } }.sortedBy { it.first }
        var covered = 0L
        var start = -1L
        var end = -1L
        for ((a, b) in ranges) {
            if (start < 0) {
                start = a
                end = b
                continue
            }
            if (a > end) {
                covered += end - start
                start = a
                end = b
            } else if (b > end) {
                end = b
            }
        }
        if (start >= 0) covered += end - start
        return covered
    }


    fun line(): String {
        val parts = spans.joinToString(" · ") { s ->
            val label = LABELS[s.name] ?: s.name
            val time = if (s.endMs == null) "${s.startMs}–?" else if (s.endMs == s.startMs) "@${s.startMs}" else "${s.startMs}–${s.endMs}"
            "$label $time${s.note?.let { "（$it）" } ?: ""}"
        }
        val head = "播放启动耗时 $itemId $kind ${if (firstFrame) "$totalMs ms" else "未出画面（$totalMs ms）"}"
        val tail = listOfNotNull(engine, route, net?.let { "线路 $it" }).joinToString(" · ")
        return listOfNotNull(head + "：" + parts, tail.ifEmpty { null }).joinToString(" | ")
    }

    companion object {

        val LABELS: Map<String, String> = linkedMapOf(
            "item" to "条目",
            "playbackInfo" to "PlaybackInfo",
            "decide" to "决策",
            "engine" to "引擎",
            "load" to "打开媒体",

            "bytes" to "首个字节",
            "seeked" to "seek 完成",
            "firstFrame" to "首帧",
        )
    }
}


class StartupLog(private val max: Int = 20) {
    private val _reports = MutableStateFlow<List<StartupReport>>(emptyList())
    val reports: StateFlow<List<StartupReport>> = _reports.asStateFlow()

    fun add(r: StartupReport) {
        _reports.value = (_reports.value + r).takeLast(max)
    }

    fun clear() {
        _reports.value = emptyList()
    }


    fun table(list: List<StartupReport> = _reports.value): String {
        if (list.isEmpty()) return ""
        val cols = StartupReport.LABELS.keys.toList()
        val header = listOf("条目", "类型", "总计", "线路") + cols.map { StartupReport.LABELS.getValue(it) }
        val rows = list.map { r ->
            listOf(r.itemId, r.kind, if (r.firstFrame) "${r.totalMs}" else "×${r.totalMs}", r.net ?: "-") + cols.map { c ->
                val s = r.span(c)
                when {
                    s == null -> "-"
                    c == "firstFrame" -> "@${s.startMs}"
                    s.durationMs == null -> "?"
                    else -> "${s.durationMs}"
                }
            }
        }
        val widths = header.indices.map { i -> maxOf(width(header[i]), rows.maxOf { width(it[i]) }) }
        fun fmt(cells: List<String>) = cells.mapIndexed { i, c -> c + " ".repeat(widths[i] - width(c)) }.joinToString("  ").trimEnd()
        return (listOf(fmt(header)) + rows.map(::fmt)).joinToString("\n")
    }


    private fun width(s: String): Int = s.sumOf { ch -> if (ch.code >= 0x2E80) 2 else 1 }.toInt()
}
