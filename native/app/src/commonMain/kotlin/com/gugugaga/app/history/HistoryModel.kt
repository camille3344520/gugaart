package com.gugugaga.app.history

import com.gugugaga.app.login.civilFromMillis
import com.gugugaga.app.platform.localUtcOffsetMs
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.lastPlayedMs
import com.gugugaga.core.premiereMs








typealias ZoneOffset = (epochMs: Long) -> Long

private const val DAY_MS = 86_400_000L


internal fun localDay(ms: Long, zone: ZoneOffset): Long = (ms + zone(ms)).floorDiv(DAY_MS)

enum class HistoryGroupId(val label: String) { Today("今天"), Yesterday("昨天"), Week("本周"), Earlier("更早") }


fun historyGroupFor(playedMs: Long, now: Long, zone: ZoneOffset = ::localUtcOffsetMs): HistoryGroupId {
    if (playedMs <= 0) return HistoryGroupId.Earlier
    val today = localDay(now, zone)
    val day = localDay(playedMs, zone)
    return when {
        day >= today -> HistoryGroupId.Today
        day >= today - 1 -> HistoryGroupId.Yesterday
        day >= today - 6 -> HistoryGroupId.Week
        else -> HistoryGroupId.Earlier
    }
}

class HistoryGroup(val id: HistoryGroupId, val label: String, val items: List<BaseItemDto>)


fun groupHistory(items: List<BaseItemDto>, now: Long, zone: ZoneOffset = ::localUtcOffsetMs): List<HistoryGroup> {
    val buckets = LinkedHashMap<HistoryGroupId, MutableList<BaseItemDto>>()
    for (item in items) buckets.getOrPut(historyGroupFor(lastPlayedMs(item), now, zone)) { ArrayList() }.add(item)
    return HistoryGroupId.entries.filter { it in buckets }.map { HistoryGroup(it, it.label, buckets.getValue(it)) }
}

private fun pad2(n: Int) = n.toString().padStart(2, '0')


fun playedAtLabel(playedMs: Long, now: Long, zone: ZoneOffset = ::localUtcOffsetMs): String {
    if (playedMs <= 0) return ""
    val (_, month, day) = civilFromMillis(playedMs + zone(playedMs))
    val local = (playedMs + zone(playedMs)).mod(DAY_MS)
    val hm = "${pad2((local / 3_600_000).toInt())}:${pad2(((local / 60_000) % 60).toInt())}"
    val g = historyGroupFor(playedMs, now, zone)
    return if (g == HistoryGroupId.Today || g == HistoryGroupId.Yesterday) hm else "${month}月${day}日 $hm"
}



enum class HistoryTab(val id: String, val label: String) {
    History("history", "观看历史"), Favorites("favorites", "收藏"), Calendar("calendar", "日历");

    companion object {

        fun parse(v: String?): HistoryTab = entries.firstOrNull { it.id == v } ?: History
    }
}

enum class FavoriteView(val id: String) {
    Grid("grid"), Rows("list");

    companion object {
        fun parse(v: String?): FavoriteView? = entries.firstOrNull { it.id == v }
    }
}



class UpcomingGroup(

    val day: String,
    val label: String,
    val items: List<BaseItemDto>,
)

private val WEEKDAYS = listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

private fun dayKey(ms: Long, zone: ZoneOffset): String {
    val (y, m, d) = civilFromMillis(ms + zone(ms))
    return "$y-${pad2(m)}-${pad2(d)}"
}


fun upcomingLabel(ms: Long, now: Long, zone: ZoneOffset = ::localUtcOffsetMs): String {
    val days = localDay(ms, zone) - localDay(now, zone)
    if (days == 0L) return "今天"
    if (days == 1L) return "明天"
    if (days == 2L) return "后天"
    val (_, month, day) = civilFromMillis(ms + zone(ms))

    val weekday = (localDay(ms, zone) + 4).mod(7L).toInt()
    return "${WEEKDAYS[weekday]} ${month}月${day}日"
}





fun groupUpcoming(items: List<BaseItemDto>, now: Long, zone: ZoneOffset = ::localUtcOffsetMs): List<UpcomingGroup> {
    val dated = items.map { it to premiereMs(it) }.filter { it.second > 0 }.sortedBy { it.second }
    val groups = ArrayList<Pair<String, MutableList<BaseItemDto>>>()
    val labels = ArrayList<String>()
    for ((item, t) in dated) {
        val key = dayKey(t, zone)
        val last = groups.lastOrNull()
        if (last != null && last.first == key) last.second.add(item)
        else {
            groups.add(key to arrayListOf(item))
            labels.add(upcomingLabel(t, now, zone))
        }
    }
    return groups.mapIndexed { i, (k, list) -> UpcomingGroup(k, labels[i], list) }
}
