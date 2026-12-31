package com.gugaart.tvbox

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull


data class TvProgramme(val start: Int, val end: Int, val title: String)


object TvBoxEpg {

    const val MAX_BYTES = 6 * 1024 * 1024

    private const val DAY = 24 * 60

    fun isTemplate(address: String): Boolean = "{name}" in address || "{id}" in address || "{epg}" in address


    fun usable(address: String): Boolean =
        (address.startsWith("http://", true) || address.startsWith("https://", true)) &&
            (isTemplate(address) || !address.substringBefore('?').endsWith(".gz", true))

    private val BRACKETS = Regex("\\[[^\\]]*]|\\([^)]*\\)|（[^）]*）|【[^】]*】")
    private val QUALITY = Regex("高清|超清|标清|(?i)\\bFHD\\b|\\bHD\\b|(?<=\\s)4K\\b")
    private val CCTV = Regex("^CCTV[- ]?(\\d+\\+?)", RegexOption.IGNORE_CASE)


    fun epgName(name: String): String {
        val plain = name.replace(BRACKETS, " ").replace(QUALITY, " ").trim()
        CCTV.find(plain)?.let { return "CCTV" + it.groupValues[1] }
        return plain.replace(" ", "").trimEnd('-').ifEmpty { name.trim() }
    }

    fun fill(template: String, name: String, id: String?, date: String): String {
        val cleaned = encodeUrlComponent(epgName(name))
        val own = id?.takeIf { it.isNotBlank() }?.let(::encodeUrlComponent) ?: cleaned
        return template.replace("{name}", cleaned).replace("{id}", own).replace("{epg}", own).replace("{date}", date)
    }


    fun fromJson(body: String): List<TvProgramme> {
        val root = runCatching { Json.parseToJsonElement(body.trim().removePrefix("\uFEFF")) }.getOrNull() as? JsonObject ?: return emptyList()
        val data = root["epg_data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun text(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim()
            val start = minuteOf(text("start")) ?: return@mapNotNull null
            val end = minuteOf(text("end")) ?: return@mapNotNull null
            val title = text("title")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            TvProgramme(start, if (end <= start) end + DAY else end, title)
        }.sortedBy { it.start }
    }

    private fun minuteOf(hhmm: String?): Int? {
        val parts = hhmm?.split(':') ?: return null
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull()?.takeIf { it in 0..24 } ?: return null
        val m = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        return h * 60 + m
    }

    private val CHANNEL = Regex("<channel\\s+[^>]*?id=\"([^\"]*)\"[^>]*>(.*?)</channel>", RegexOption.DOT_MATCHES_ALL)
    private val DISPLAY = Regex("<display-name[^>]*>([^<]*)</display-name>")
    private val TITLE = Regex("<title[^>]*>([^<]*)</title>")
    private val ATTRIBUTE = Regex("(start|stop|channel)=\"([^\"]*)\"")





    fun fromXmltv(text: String, epochDay: Long, offsetMs: Long, wanted: Set<String>): Map<String, List<TvProgramme>> {
        val keys = HashMap<String, MutableList<String>>()
        for (m in CHANNEL.findAll(text)) {
            val id = m.groupValues[1]
            for (d in DISPLAY.findAll(m.groupValues[2])) {
                val name = epgName(unescape(d.groupValues[1]))
                if (name in wanted) keys.getOrPut(id) { mutableListOf() }.add(name)
            }
        }
        val out = HashMap<String, MutableList<TvProgramme>>()
        val midnight = epochDay * DAY * 60_000L
        var from = 0
        while (true) {
            val open = text.indexOf("<programme", from)
            if (open < 0) break
            val close = text.indexOf("</programme>", open)
            if (close < 0) break
            from = close + 1
            val head = text.substring(open, text.indexOf('>', open).takeIf { it in open..close } ?: continue)
            val attrs = ATTRIBUTE.findAll(head).associate { it.groupValues[1] to it.groupValues[2] }
            val id = attrs["channel"] ?: continue
            val names = keys[id].orEmpty() + listOfNotNull(id.takeIf { it in wanted })
            if (names.isEmpty()) continue
            val start = instantOf(attrs["start"], offsetMs) ?: continue
            val end = instantOf(attrs["stop"], offsetMs) ?: continue
            val a = ((start + offsetMs - midnight) / 60_000L)
            val b = ((end + offsetMs - midnight) / 60_000L)
            if (b <= 0 || a >= 2 * DAY || b <= a) continue
            val title = TITLE.find(text.substring(open, close))?.let { unescape(it.groupValues[1]).trim() }?.takeIf { it.isNotEmpty() } ?: continue
            for (name in names.distinct()) out.getOrPut(name) { mutableListOf() }.add(TvProgramme(a.toInt(), b.toInt(), title))
        }
        return out.mapValues { (_, v) -> v.sortedBy { it.start } }
    }


    private fun instantOf(s: String?, offsetMs: Long): Long? {
        val t = s?.trim() ?: return null
        if (t.length < 12) return null
        fun num(a: Int, b: Int) = t.substring(a, b).toIntOrNull()
        val y = num(0, 4) ?: return null
        val mo = num(4, 6) ?: return null
        val d = num(6, 8) ?: return null
        val h = num(8, 10) ?: return null
        val mi = num(10, 12) ?: return null
        val wall = epochDayOf(y, mo, d) * DAY * 60_000L + (h * 60L + mi) * 60_000L
        val zone = t.substringAfter(' ', "").trim()
        if (zone.length < 5 || zone[0] != '+' && zone[0] != '-') return wall - offsetMs
        val zh = zone.substring(1, 3).toIntOrNull() ?: return null
        val zm = zone.substring(3, 5).toIntOrNull() ?: return null
        val shift = (zh * 60L + zm) * 60_000L
        return if (zone[0] == '+') wall - shift else wall + shift
    }


    private fun epochDayOf(year: Int, month: Int, day: Int): Long {
        val y = if (month <= 2) year - 1L else year.toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146_097 + doe - 719_468
    }

    private fun unescape(s: String): String =
        s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")


    fun nowNext(list: List<TvProgramme>, minute: Int): Pair<TvProgramme?, TvProgramme?> {
        val now = list.lastOrNull { minute >= it.start && minute < it.end }
        val next = list.firstOrNull { it.start > minute && it.start >= (now?.end ?: minute) }
        return now to next
    }

    fun clock(minute: Int): String {
        val m = minute.mod(DAY)
        fun two(v: Int) = if (v < 10) "0$v" else v.toString()
        return "${two(m / 60)}:${two(m % 60)}"
    }
}
