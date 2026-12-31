package com.gugaart.ui.screens.me

import com.gugaart.ui.components.civilFromEpochDay
import com.gugaart.ui.data.Rules








const val YEAR_TAB = "year"


const val YEAR_FEW = 5

data class YearGenre(val name: String, val count: Int)

data class WatchYear(
    val year: Int,

    val count: Int,

    val minutes: Int,
    val films: Int,
    val episodes: Int,

    val months: List<Int>,

    val busiestDay: Pair<Long, Int>?,

    val streak: Int,

    val genres: List<YearGenre>,

    val best: List<PlayedRecord>,
    val first: PlayedRecord?,
    val last: PlayedRecord?,

    val firstDay: Long?,
    val lastDay: Long?,
) {
    val hours: Int get() = minutes / 60


    val topMonth: Int? get() = months.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0 }?.let { it.index + 1 }


    val shownIds: List<String> get() = (best + listOfNotNull(first, last)).map { it.shownId }.distinct()
}


fun watchYears(f: WatchFacts): List<Int> = f.records.mapNotNull { r -> r.lastPlayedMs?.let(f::localYear) }.distinct().sortedDescending()




fun defaultYear(years: List<Int>, today: Int, month: Int): Int =
    if (month == 1 && (today - 1) in years) today - 1 else years.firstOrNull() ?: today

fun watchYear(f: WatchFacts, year: Int): WatchYear {
    val records = f.records.filter { r -> r.lastPlayedMs?.let(f::localYear) == year }
        .sortedWith(compareBy<PlayedRecord> { it.lastPlayedMs }.thenBy { it.id })
    val perDay = records.groupingBy { f.localDay(it.lastPlayedMs!!) }.eachCount()
    val months = IntArray(12)
    for (r in records) months[civilFromEpochDay(f.localDay(r.lastPlayedMs!!)).second - 1]++

    val genres = records.distinctBy { it.seriesId ?: it.id }
        .flatMap { r -> r.genres.map { Rules.genreZh(it) }.filter { it.isNotEmpty() }.distinct() }
        .groupingBy { it }.eachCount()
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(5).map { YearGenre(it.key, it.value) }
    return WatchYear(
        year = year,
        count = records.size,
        minutes = records.sumOf { it.runtimeMin ?: 0 },
        films = records.count { it.movie },
        episodes = records.count { !it.movie },
        months = months.toList(),
        busiestDay = perDay.entries.sortedWith(compareByDescending<Map.Entry<Long, Int>> { it.value }.thenBy { it.key }).firstOrNull()?.let { it.key to it.value },
        streak = longestRun(perDay.keys),
        genres = genres,
        best = records.filter { it.movie && (it.rating ?: 0.0) > 0.0 }.sortedByDescending { it.rating }.take(3),
        first = records.firstOrNull(),
        last = records.lastOrNull(),
        firstDay = records.firstOrNull()?.lastPlayedMs?.let(f::localDay),
        lastDay = records.lastOrNull()?.lastPlayedMs?.let(f::localDay),
    )
}

private fun longestRun(days: Set<Long>): Int {
    var best = 0
    for (d in days) {
        if (d - 1 in days) continue
        var n = 1
        while (d + n in days) n++
        if (n > best) best = n
    }
    return best
}


fun yearDayWords(day: Long): String = civilFromEpochDay(day).let { (_, m, d) -> "$m 月 $d 日" }


fun yearFootnote(tvbox: Boolean): String =
    "按每部影片最后一次播放的日期统计；只标记已看、没有播放时间的不计入" + if (tvbox) "；不含 TVBox" else ""


fun yearEntryLabel(year: Int): String = "$year 年度总结"


val PlayedRecord.shownId: String get() = seriesId ?: id
