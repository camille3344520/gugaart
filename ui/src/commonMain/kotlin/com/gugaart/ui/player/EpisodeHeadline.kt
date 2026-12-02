package com.gugaart.ui.player

/** 只有集号的集名：「第1集」「第 01 集」「1话」「E01」「EP.01」「01」。 */
private val BARE_EPISODE = Regex("""^(?:第\s*)?0*(\d{1,4})\s*[集话話期]?$|^[Ee][Pp]?\s*\.?\s*0*(\d{1,4})$""")

/**
 * 播放器报头「第 N 集　集名」。集名本身就只是这一集的集号（TVBox 合成选集「第 1 集」、有的库「E01」）时只写一遍，
 * 不出「第 1 集　第 1 集」（12-02 电视上谷雨的报头）。没有集号 = 集名。
 */
fun episodeHeadline(index: Int?, name: String): String {
    if (index == null) return name
    val m = BARE_EPISODE.matchEntire(name.trim())
    val n = m?.let { it.groupValues[1].ifEmpty { it.groupValues[2] }.toIntOrNull() }
    return if (n == index || name.isBlank()) "第 $index 集" else "第 $index 集　$name"
}
