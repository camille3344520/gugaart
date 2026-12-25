package com.gugugaga.app.login




private val RESERVED = setOf("x-emby-token", "x-emby-authorization", "content-length", "host")
private val TOKEN_CHARS = Regex("^[A-Za-z0-9!#$%&'*+.^_`|~-]+$")

data class ParsedHeaders(
    val headers: Map<String, String>,

    val errors: List<String>,
)

fun parseHeaderLines(text: String): ParsedHeaders {
    val headers = LinkedHashMap<String, String>()
    val errors = ArrayList<String>()
    text.split(Regex("\r?\n")).forEachIndexed { i, raw ->
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
        val colon = line.indexOf(':')
        if (colon <= 0) {
            errors += "第 ${i + 1} 行：缺少冒号，格式应为「名称: 值」"
            return@forEachIndexed
        }
        val name = line.substring(0, colon).trim()
        val value = line.substring(colon + 1).trim()
        if (!TOKEN_CHARS.matches(name)) {
            errors += "第 ${i + 1} 行：请求头名称「${name.take(24)}」含有非法字符"
            return@forEachIndexed
        }
        if (name.lowercase() in RESERVED) {
            errors += "第 ${i + 1} 行：「$name」由应用自动设置，不能自定义"
            return@forEachIndexed
        }
        if (value.any { it == '\r' || it == '\n' || it == '\u0000' }) {
            errors += "第 ${i + 1} 行：值含有非法字符"
            return@forEachIndexed
        }
        headers[name] = value
    }
    return ParsedHeaders(headers, errors)
}

fun formatHeaderLines(headers: Map<String, String>?): String = headers.orEmpty().entries.joinToString("\n") { "${it.key}: ${it.value}" }


fun formatRelativeTime(ts: Long?, now: Long): String {
    if (ts == null || ts <= 0) return "从未"
    val diff = maxOf(0L, now - ts)
    val min = diff / 60_000
    if (min < 1) return "刚刚"
    if (min < 60) return "$min 分钟前"
    val hour = min / 60
    if (hour < 24) return "$hour 小时前"
    val day = hour / 24
    if (day == 1L) return "昨天"
    if (day < 30) return "$day 天前"
    val (y, m, d) = civilFromMillis(ts)
    return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}


internal fun civilFromMillis(ms: Long): Triple<Int, Int, Int> {
    val z = ms.floorDiv(86_400_000L) + 719_468
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    return Triple((if (m <= 2) y + 1 else y).toInt(), m, d)
}
