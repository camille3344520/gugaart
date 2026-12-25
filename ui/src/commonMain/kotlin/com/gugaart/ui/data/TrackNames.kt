package com.gugaart.ui.data

import com.gugugaga.core.MediaStream









data class TrackName(val text: String, val tags: List<String>) {

    val line: String get() = (listOf(text) + tags).let { joinTrackParts(it) }
}

private val SIMPLIFIED_HINT = Regex("""(^|[^a-z])(chs|zhs|zh-hans|zh_hans|zh-cn|zh_cn|zh-sg|gb|gbk|gb2312|sc|simplified)([^a-z]|$)""")
private val TRADITIONAL_HINT = Regex("""(^|[^a-z])(cht|zht|zh-hant|zh_hant|zh-tw|zh_tw|zh-hk|zh_hk|big5|tc|traditional)([^a-z]|$)""")


fun languageName(code: String?): String? = when (code?.trim()?.lowercase()?.replace('_', '-')) {
    null, "", "und", "unknown", "mul", "zxx" -> null
    "chi", "zho", "zh", "cmn", "chs", "cht" -> "中文"
    "zh-hans", "zh-cn", "zh-sg" -> "中文（简体）"
    "zh-hant", "zh-tw", "zh-hk" -> "中文（繁体）"
    "yue" -> "粤语"
    "eng", "en" -> "英语"
    "jpn", "ja" -> "日语"
    "kor", "ko" -> "韩语"
    "fre", "fra", "fr" -> "法语"
    "ger", "deu", "de" -> "德语"
    "rus", "ru" -> "俄语"
    "spa", "es" -> "西班牙语"
    "por", "pt" -> "葡萄牙语"
    "ita", "it" -> "意大利语"
    "tha", "th" -> "泰语"
    "vie", "vi" -> "越南语"
    "ind", "id" -> "印尼语"
    "may", "msa", "ms" -> "马来语"
    "ara", "ar" -> "阿拉伯语"
    "hin", "hi" -> "印地语"
    "tur", "tr" -> "土耳其语"
    "dut", "nld", "nl" -> "荷兰语"
    "pol", "pl" -> "波兰语"
    "swe", "sv" -> "瑞典语"
    "ukr", "uk" -> "乌克兰语"
    "heb", "he" -> "希伯来语"
    else -> null
}


fun codecName(codec: String?): String? = when (val c = codec?.trim()?.lowercase()) {
    null, "" -> null
    "subrip", "srt" -> "SRT"
    "ass" -> "ASS"
    "ssa" -> "SSA"
    "pgssub", "hdmv_pgs_subtitle", "pgs" -> "PGS"
    "dvdsub", "dvd_subtitle", "vobsub" -> "VobSub"
    "webvtt", "vtt" -> "VTT"
    "mov_text", "tx3g" -> "TX3G"
    "truehd" -> "TrueHD"
    "eac3" -> "EAC3"
    "opus" -> "Opus"
    "vorbis" -> "Vorbis"
    else -> if (c.startsWith("pcm")) "PCM" else c.uppercase()
}


fun channelsName(channels: Int?): String? = when (channels) {
    null, 0 -> null
    1 -> "单声道"
    2 -> "2.0"
    6 -> "5.1"
    8 -> "7.1"
    else -> "$channels 声道"
}


fun joinTrackParts(parts: List<String>): String {
    val sb = StringBuilder()
    for ((i, p) in parts.withIndex()) {
        if (i > 0) sb.append(if (parts[i - 1].endsWith("）")) "· " else " · ")
        sb.append(p)
    }
    return sb.toString()
}


private fun trackLanguage(s: MediaStream): String? {
    val base = languageName(s.language) ?: return null
    val title = listOfNotNull(s.title, s.displayTitle).joinToString(" ").lowercase()
    if (base != "中文") return base
    if (s.type == "Audio") return if ('粤' in title || "cantonese" in title) "粤语" else "国语"
    return when {
        '简' in title || '簡' in title || SIMPLIFIED_HINT.containsMatchIn(title) || s.language.equals("chs", true) -> "中文（简体）"
        '繁' in title || TRADITIONAL_HINT.containsMatchIn(title) || s.language.equals("cht", true) -> "中文（繁体）"
        else -> "中文"
    }
}


private val CHANNEL_WORDS = mapOf<Int?, String>(1 to "mono", 2 to "stereo")


fun trackName(s: MediaStream): TrackName {
    val lang = trackLanguage(s) ?: (s.displayTitle ?: s.title)?.trim()?.takeIf { it.isNotEmpty() && it != "und" } ?: "未命名"

    fun said(v: String?) = v != null && lang.contains(v, ignoreCase = true)
    val codec = codecName(s.codec)?.takeIf { !said(it) && !said(s.codec) }
    val channels = channelsName(s.channels)?.takeIf { s.type == "Audio" && !said(it) && !said(CHANNEL_WORDS[s.channels]) }
    val parts = listOfNotNull(lang, listOfNotNull(codec, channels).joinToString(" ").takeIf { it.isNotEmpty() })
    val tags = listOfNotNull(
        "默认".takeIf { s.isDefault == true },
        "外挂".takeIf { s.type == "Subtitle" && s.isExternal == true },
        "强制".takeIf { s.isForced == true },
    )
    return TrackName(joinTrackParts(parts), tags)
}
