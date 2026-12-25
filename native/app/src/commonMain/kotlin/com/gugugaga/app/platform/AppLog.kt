package com.gugugaga.app.platform

import com.gugugaga.core.Redact
import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow


data class LogEntry(val atMs: Long, val level: String, val message: String)






class AppLog(private val now: () -> Long = { currentTimeMillis() }) {
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()





    var sink: ((level: String, message: String) -> Unit)? = null





    fun add(level: String, message: String) {
        val lvl = when (level) {
            "warn", "warning" -> "warn"
            "error" -> "error"
            "perf" -> "perf"
            else -> return
        }
        val entry = LogEntry(now(), lvl, mask(message).take(2000))
        _entries.value = (_entries.value + entry).takeLast(MAX)
        sink?.invoke(lvl, entry.message)
    }

    fun warn(message: String) = add("warn", message)
    fun error(message: String) = add("error", message)
    fun clear() {
        _entries.value = emptyList()
    }


    fun format(list: List<LogEntry> = _entries.value): String = list.joinToString("\n") { "${isoUtc(it.atMs)} [${it.level}] ${it.message}" }

    companion object {
        const val MAX = 200

        private val danmakuToken = Regex("(https?://[^/\\s]+/)[A-Za-z0-9_-]{6,}(/api/v2)", RegexOption.IGNORE_CASE)
        private val bearer = Regex("(Bearer\\s+)[A-Za-z0-9._~+/=-]{8,}", RegexOption.IGNORE_CASE)
        private val tmdbV4 = Regex("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}")


        fun mask(text: String): String = Redact.text(text).replace(bearer, "$1***").replace(danmakuToken, "$1***$2").replace(tmdbV4, "***")


        fun isoUtc(ms: Long): String {
            val secs = ms.floorDiv(1000L)
            var days = secs.floorDiv(86400L)
            val rem = secs - days * 86400L

            days += 719468
            val era = days.floorDiv(146097L)
            val doe = days - era * 146097
            val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
            val y = yoe + era * 400
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = if (mp < 10) mp + 3 else mp - 9
            val year = if (m <= 2) y + 1 else y
            fun p(n: Long) = n.toString().padStart(2, '0')
            return "$year-${p(m)}-${p(d)}T${p(rem / 3600)}:${p(rem % 3600 / 60)}:${p(rem % 60)}Z"
        }
    }
}
