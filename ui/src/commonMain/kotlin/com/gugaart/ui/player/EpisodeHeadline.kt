package com.gugaart.ui.player

import com.gugugaga.core.BaseItemDto


private val BARE_EPISODE = Regex("""^(?:第\s*)?0*(\d{1,4})\s*[集话話期]?$|^[Ee][Pp]?\s*\.?\s*0*(\d{1,4})$""")


private val DATED_EPISODE = Regex("""^20\d{2}-\d{2}-\d{2} 期$""")





fun episodeHeadline(index: Int?, name: String): String {
    if (index == null || DATED_EPISODE.matches(name.trim())) return name
    return if (bareNumber(name) == index || name.isBlank()) episodeWord(index, name) else "第 $index 集　$name"
}


fun episodeWord(index: Int, name: String?): String {
    if (name != null && DATED_EPISODE.matches(name.trim())) return name.trim()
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
    return if (own.isEmpty() || bareNumber(own) == index || DATED_EPISODE.matches(own)) EpisodeLines(null, word) else EpisodeLines(word, own)
}


internal fun episodeCaption(item: BaseItemDto?, title: String): String {
    if (item == null) return title
    val lines = episodeLines(item.indexNumber.takeIf { item.seriesName != null }, item.name)
    val named = if (item.seriesName != null && item.indexNumber != null && lines.number == null) lines.title else "《${lines.title}》"
    return listOfNotNull(item.parentIndexNumber?.let { "第 $it 季" }, lines.number, named).joinToString(" · ")
}

private fun bareNumber(name: String): Int? =
    BARE_EPISODE.matchEntire(name.trim())?.let { it.groupValues[1].ifEmpty { it.groupValues[2] }.toIntOrNull() }
