package com.gugaart.ui.player

import com.gugugaga.core.BaseItemDto


private val BARE_EPISODE = Regex("""^(?:第\s*)?0*(\d{1,4})\s*[集话話期]?$|^[Ee][Pp]?\s*\.?\s*0*(\d{1,4})$""")


private val DATED_EPISODE = Regex("""^20\d{2}-\d{2}-\d{2} 期$""")


private val DATE_HEAD = Regex("""^(20\d{2})[-./年]?(0[1-9]|1[0-2])[-./月]?(0[1-9]|[12]\d|3[01])(?!\d)""")


private fun dateWord(index: Int, name: String?): String? {
    val own = name?.trim() ?: return null
    if (DATED_EPISODE.matches(own)) return own
    val (y, m, d) = DATE_HEAD.find(own)?.destructured ?: return null
    if (m.toInt() * 100 + d.toInt() != index) return null
    return "$y-$m-$d 期" + com.gugaart.ui.tvbox.tvboxPartWritten(own, index)?.let { " ${"上中下"[it]}" }.orEmpty()
}


internal fun episodeRowNumber(index: Int?, name: String, at: Int): String? =
    if (index != null && dateWord(index, name) != null) null else com.gugaart.ui.data.Rules.episodeNo(index ?: at)


private val PARTED_EPISODE = Regex("""^第 (\d{1,4}) [集话期] [上中下]$""")

private fun parted(index: Int, name: String): Boolean = PARTED_EPISODE.matchEntire(name.trim())?.groupValues?.get(1)?.toIntOrNull() == index





fun episodeHeadline(index: Int?, name: String): String {
    if (index == null || dateWord(index, name) != null || parted(index, name)) return name
    return if (bareNumber(name) == index || name.isBlank()) episodeWord(index, name) else "第 $index 集　$name"
}


fun episodeWord(index: Int, name: String?): String {
    dateWord(index, name)?.let { return it }
    if (name != null && parted(index, name)) return name.trim()
    val unit = name?.trim()?.takeIf { bareNumber(it) == index }?.last()
    return "第 $index " + when (unit) {
        '期' -> "期"
        '话', '話' -> "话"
        else -> "集"
    }
}


internal data class EpisodeLines(val number: String?, val title: String) {

    val line: String get() = listOfNotNull(number, title.takeIf { it.isNotEmpty() }).joinToString(" · ")
}





internal fun episodeLines(index: Int?, name: String?): EpisodeLines {
    val own = name?.trim().orEmpty()
    if (index == null) return EpisodeLines(null, own)
    val word = episodeWord(index, name)
    if (dateWord(index, own) != null) return EpisodeLines(null, own)
    return if (own.isEmpty() || bareNumber(own) == index || parted(index, own)) EpisodeLines(null, word) else EpisodeLines(word, own)
}


internal fun episodeCaption(item: BaseItemDto?, title: String): String {
    if (item == null) return title
    val lines = episodeLines(item.indexNumber.takeIf { item.seriesName != null }, item.name)
    val named = if (item.seriesName != null && item.indexNumber != null && lines.number == null) lines.title else "《${lines.title}》"
    return listOfNotNull(item.parentIndexNumber?.let { "第 $it 季" }, lines.number, named).joinToString(" · ")
}

private fun bareNumber(name: String): Int? =
    BARE_EPISODE.matchEntire(name.trim())?.let { it.groupValues[1].ifEmpty { it.groupValues[2] }.toIntOrNull() }
