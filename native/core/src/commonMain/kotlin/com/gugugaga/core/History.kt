package com.gugugaga.core









fun lastPlayedMs(item: BaseItemDto): Long = parseIsoDateMs(item.userData?.lastPlayedDate) ?: 0


fun premiereMs(item: BaseItemDto): Long = parseIsoDateMs(item.premiereDate) ?: 0





fun mergeHistory(resume: List<BaseItemDto>, played: List<BaseItemDto>): List<BaseItemDto> {
    val seen = HashSet<String>()
    class Entry(val item: BaseItemDto, val t: Long, val i: Int)
    val out = ArrayList<Entry>()
    var i = 0
    for (item in resume + played) {
        if (!seen.add(item.id)) continue
        out.add(Entry(item, lastPlayedMs(item), i++))
    }
    return out.sortedWith(compareByDescending<Entry> { it.t }.thenBy { it.i }).map { it.item }
}


data class FavoriteSortSpec(val key: String, val label: String, val sortBy: List<String>, val order: String)

val FAVORITE_SORTS: List<FavoriteSortSpec> = listOf(
    FavoriteSortSpec("added", "最近添加", listOf("DateCreated"), DESCENDING),
    FavoriteSortSpec("name", "名称", listOf("SortName"), ASCENDING),
    FavoriteSortSpec("rating", "评分", listOf("CommunityRating"), DESCENDING),
    FavoriteSortSpec("year", "年份", listOf("PremiereDate"), DESCENDING),
)






internal fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = floorDivL(y.toLong(), 400).toInt()
    val yoe = y - era * 400
    val mp = (month + 9) % 12
    val doy = (153 * mp + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era.toLong() * 146097 + doe - 719468
}

private fun floorDivL(a: Long, b: Long): Long {
    val q = a / b
    return if (a % b != 0L && ((a < 0) != (b < 0))) q - 1 else q
}

internal class CivilDate(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val second: Int)


internal fun civilFromMillis(ms: Long): CivilDate {
    val days = floorDivL(ms, 86_400_000L)
    val rem = (ms - days * 86_400_000L).toInt()
    val z = days + 719468
    val era = floorDivL(z, 146097L)
    val doe = (z - era * 146097).toInt()
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    return CivilDate((if (m <= 2) y + 1 else y).toInt(), m, d, rem / 3_600_000, (rem / 60_000) % 60, (rem / 1000) % 60)
}

private val ISO_RE = Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:[T ](\\d{2}):(\\d{2})(?::(\\d{2})(?:[.,](\\d+))?)?)?\\s*(Z|[+-]\\d{2}(?::?\\d{2})?)?$", RegexOption.IGNORE_CASE)





fun parseIsoDateMs(text: String?): Long? {
    if (text.isNullOrEmpty()) return null
    val m = ISO_RE.find(jsTrim(text)) ?: return null
    val g = m.groupValues
    val year = g[1].toInt()
    val month = g[2].toInt()
    val day = g[3].toInt()
    if (month !in 1..12 || day !in 1..31) return null
    val hour = g[4].ifEmpty { "0" }.toInt()
    val minute = g[5].ifEmpty { "0" }.toInt()
    val second = g[6].ifEmpty { "0" }.toInt()
    if (hour > 24 || minute > 59 || second > 59) return null
    val fraction = g[7]
    val millis = if (fraction.isEmpty()) 0 else (fraction + "00").substring(0, 3).toInt()
    var offsetMin = 0
    val zone = g[8]
    if (zone.isNotEmpty() && !zone.equals("Z", ignoreCase = true)) {
        val sign = if (zone[0] == '-') -1 else 1
        val digits = zone.substring(1).replace(":", "")
        offsetMin = sign * (digits.substring(0, 2).toInt() * 60 + (if (digits.length >= 4) digits.substring(2, 4).toInt() else 0))
    }
    val days = daysFromCivil(year, month, day)
    return ((days * 24 + hour) * 60 + minute - offsetMin) * 60_000L + second * 1000L + millis
}


fun formatEmbyDate(epochMs: Long): String {
    val c = civilFromMillis(epochMs)
    fun p(n: Int, w: Int = 2) = n.toString().padStart(w, '0')
    return "${p(c.year, 4)}${p(c.month)}${p(c.day)}${p(c.hour)}${p(c.minute)}${p(c.second)}"
}
