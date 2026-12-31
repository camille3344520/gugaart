package com.gugaart.ui.data

import com.gugaart.ui.player.releaseSubtitleName
import com.gugugaga.core.MediaStream












data class TrackName(val text: String, val tags: List<String>, val plain: String = text) {

    val line: String get() = (listOf(text) + tags).let { joinTrackParts(it) }


    val apart: String? get() = text.removePrefix(plain).trimStart(' ', '·').ifEmpty { null }


    val language: String get() = plain.substringBefore(" · ").let { s -> s.indexOf("）· ").let { if (it < 0) s else s.take(it + 1) } }





    val brief: String? get() = apart?.let { a ->
        val (numbers, words) = a.split(" · ").partition(NUMBERED::matches)
        joinTrackParts(listOf(language.removePrefix("中文（").removeSuffix("）")) + numbers + words)
    }


    val below: String? get() = joinTrackParts(listOfNotNull(apart) + tags).ifEmpty { null }
}


private val NUMBERED = Regex("""第 \d+ 条""")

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
        DEFAULT.takeIf { s.isDefault == true },
        "外挂".takeIf { s.type == "Subtitle" && s.isExternal == true },
        FORCED.takeIf { s.isForced == true },
        IMPAIRED.takeIf { s.isHearingImpaired == true },

        s.bitRate?.takeIf { s.type == "Audio" }?.let(::bitRateName),
    )
    return TrackName(joinTrackParts(parts), tags)
}


fun bitRateName(bitsPerSecond: Long): String? = when {
    bitsPerSecond <= 0 -> null
    bitsPerSecond < 1_000_000 -> "${(bitsPerSecond + 500) / 1000} kbps"
    else -> "${(bitsPerSecond + 50_000) / 1_000_000}.${(bitsPerSecond + 50_000) / 100_000 % 10} Mbps"
}

private const val DEFAULT = "默认"
private const val FORCED = "强制"
private const val IMPAIRED = "听障"





fun trackNames(streams: List<MediaStream>): List<TrackName> {
    val plain = streams.map(::trackName)
    val extras = arrayOfNulls<List<String>>(streams.size)
    for (same in plain.indices.groupBy { plain[it].text }.values) {
        if (same.size < 2) continue
        val each = same.map { trackExtras(streams[it], plain[it]) }

        val shared = each.reduce { a, b -> a.filter { it in b } }.filter { s -> KNOWN_WORDS.none { it.second == s } }
        same.forEachIndexed { n, i -> extras[i] = each[n] - shared.toSet() }
    }
    val told = plain.mapIndexed { i, n -> extras[i]?.takeIf { it.isNotEmpty() }?.let { n.copy(text = joinTrackParts(listOf(n.text) + it)) } ?: n }
    return numberTracks(told) { streams[it].index }
}





fun numberTracks(names: List<TrackName>, order: (Int) -> Int = { it }): List<TrackName> {
    val out = names.toMutableList()
    fun whole(i: Int) = joinTrackParts(listOf(names[i].text) + names[i].tags.filter { it != DEFAULT })
    for ((line, same) in names.indices.groupBy(::whole)) {
        if (same.size < 2) continue
        val texts = same.map { names[it].text }.toSet()
        val mixed = texts.size > 1 || names.indices.any { names[it].text in texts && it !in same }
        same.sortedBy(order).forEachIndexed { n, i ->
            val number = "第 ${n + 1} 条"
            out[i] = if (mixed) TrackName(joinTrackParts(listOf(line, number)), names[i].tags.filter { it == DEFAULT }, names[i].plain) else names[i].copy(text = joinTrackParts(listOf(names[i].text, number)))
        }
    }
    return out
}


private val KNOWN_WORDS = listOf(
    Regex("""(^|[^a-zA-Z])(sdh|cc|closed captions?|hearing[ -]?impaired)(?![a-zA-Z])""", RegexOption.IGNORE_CASE) to IMPAIRED,
    Regex("""(^|[^a-zA-Z])(commentary|commentaries)(?![a-zA-Z])""", RegexOption.IGNORE_CASE) to "评论",
    Regex("""(^|[^a-zA-Z])(signs?(\s*(&|and|\+|/|,)\s*songs?)?|songs?)(?![a-zA-Z])""", RegexOption.IGNORE_CASE) to "标识与歌词",
    Regex("""(^|[^a-zA-Z])(dubtitles?)(?![a-zA-Z])""", RegexOption.IGNORE_CASE) to "配音字幕",
    Regex("""(^|[^a-zA-Z])(forced)(?![a-zA-Z])""", RegexOption.IGNORE_CASE) to FORCED,
)


private val LANGUAGE_WORDS: Map<String, Set<String>> = mapOf(
    "国语" to setOf("chinese", "mandarin", "putonghua", "chi", "zho", "zh", "cmn", "中文", "国语", "國語", "普通话", "汉语"),
    "粤语" to setOf("cantonese", "yue", "chinese", "chi", "zho", "zh", "粤语", "粵語", "广东话"),
    "中文" to setOf("chinese", "mandarin", "chi", "zho", "zh", "中文", "中字", "汉语"),
    "中文（简体）" to setOf("chinese", "simplified", "chi", "zho", "zh", "chs", "zhs", "sc", "gb", "zh-hans", "zh-cn", "hans", "中文", "中字", "简体", "简中", "简体中文", "中文简体", "简"),
    "中文（繁体）" to setOf("chinese", "traditional", "chi", "zho", "zh", "cht", "zht", "tc", "big5", "zh-hant", "zh-tw", "zh-hk", "hant", "中文", "中字", "繁体", "繁體", "繁中", "繁体中文", "繁體中文", "中文繁体", "繁"),
    "英语" to setOf("english", "eng", "en", "英语", "英文", "英字"),
    "日语" to setOf("japanese", "jpn", "jp", "ja", "日语", "日文", "日本語"),
    "韩语" to setOf("korean", "kor", "ko", "kr", "韩语", "韩文", "한국어"),
    "法语" to setOf("french", "fre", "fra", "fr", "français", "法语", "法文"),
    "德语" to setOf("german", "ger", "deu", "de", "deutsch", "德语", "德文"),
    "俄语" to setOf("russian", "rus", "ru", "русский", "俄语", "俄文"),
    "西班牙语" to setOf("spanish", "spa", "es", "español", "西班牙语"),
    "葡萄牙语" to setOf("portuguese", "por", "pt", "português", "葡萄牙语"),
    "意大利语" to setOf("italian", "ita", "it", "italiano", "意大利语"),
    "泰语" to setOf("thai", "tha", "th", "泰语", "泰文"),
    "越南语" to setOf("vietnamese", "vie", "vi", "越南语"),
    "印尼语" to setOf("indonesian", "ind", "id", "印尼语"),
    "马来语" to setOf("malay", "may", "msa", "ms", "马来语"),
    "阿拉伯语" to setOf("arabic", "ara", "ar", "阿拉伯语"),
    "印地语" to setOf("hindi", "hin", "hi", "印地语"),
    "土耳其语" to setOf("turkish", "tur", "tr", "土耳其语"),
    "荷兰语" to setOf("dutch", "dut", "nld", "nl", "荷兰语"),
    "波兰语" to setOf("polish", "pol", "pl", "波兰语"),
    "瑞典语" to setOf("swedish", "swe", "sv", "瑞典语"),
    "乌克兰语" to setOf("ukrainian", "ukr", "uk", "乌克兰语"),
    "希伯来语" to setOf("hebrew", "heb", "he", "希伯来语"),
)


private val CODEC_WORDS: Map<String, Set<String>> = mapOf(
    "SRT" to setOf("srt", "subrip"), "PGS" to setOf("pgs", "pgssub", "sup", "hdmv", "hdmv_pgs_subtitle"), "VobSub" to setOf("vobsub", "dvdsub", "dvd_subtitle"),
    "VTT" to setOf("vtt", "webvtt"), "TX3G" to setOf("tx3g", "mov_text"), "AC3" to setOf("ac3", "ac-3", "dd"), "EAC3" to setOf("eac3", "e-ac-3", "e-ac3", "ddp", "dd+"),
    "TrueHD" to setOf("truehd"), "PCM" to setOf("pcm", "lpcm"),
)


private val BARE_NUMBER = Regex("""#?\d+""")


private val CHANNEL_WORD = Regex("""\d(\.\d)?(ch)?|stereo|mono|surround|side""")


private val EMPTY_WORDS = setOf("subtitle", "subtitles", "sub", "subs", "track", "audio", "default", "full", "external", "und", "undefined", "unknown", "字幕", "音轨", "默认", "外挂")


private val JOINING_WORDS = setOf("by", "with", "and", "the", "for", "of", "&", "+", "-", "–", "—")

private val DOLBY = Regex("""dolby\s+(digital(\s*(plus|\+))?|truehd)""", RegexOption.IGNORE_CASE)
private val MEASURES = Regex("""@?\s*\d+([.,]\d+)?\s*-?(kbps|kb/s|mbps|khz|bits?)(?![a-zA-Z])""", RegexOption.IGNORE_CASE)
private val SEGMENTS = Regex("""[\[\]()（）【】{}|/,，;；·•:：]|\s[-–—]\s""")


private val FILE_REMAINS = Regex("""\.(srt|ass|ssa|sup|sub|idx|vtt|mk[vas]|mp4|m2ts|ts)$|^[^\s.]+(\.[^\s.]+){2,}$|\b(\d{3,4}[pi]|blu-?ray|bdrip|web-?dl|webrip|remux|[xh]\.?26[45]|hevc|avc)\b""", RegexOption.IGNORE_CASE)


internal fun namedAfterFile(s: MediaStream): Boolean =
    languageName(s.language) == null && listOfNotNull(s.title, s.displayTitle).any { t -> t.split(' ').any(FILE_REMAINS::containsMatchIn) }


private const val EXTRA_MAX = 16





private fun trackExtras(s: MediaStream, name: TrackName): List<String> =
    listOf(s.title, s.displayTitle).firstNotNullOfOrNull { raw -> raw?.let { extrasOf(it, s, name) }?.takeIf { it.isNotEmpty() } }.orEmpty()

private fun extrasOf(raw: String, s: MediaStream, name: TrackName): List<String> {
    var text = raw.trim()
    if (text.isEmpty()) return emptyList()
    val out = ArrayList<String>()
    for ((word, label) in KNOWN_WORDS) {
        val found = word.find(text)?.groupValues?.get(2) ?: continue
        text = word.replace(text, "$1|")

        if (label !in name.tags && !name.text.contains(found, ignoreCase = true)) out += label
    }
    text = MEASURES.replace(DOLBY.replace(text, " "), " ")
    val codec = codecName(s.codec)
    val said = LANGUAGE_WORDS[trackLanguage(s)].orEmpty() + CODEC_WORDS[codec].orEmpty() + listOfNotNull(codec?.lowercase(), s.codec?.lowercase()) + EMPTY_WORDS
    var left = EXTRA_MAX
    for (segment in SEGMENTS.split(text).map { it.trim() }) {

        val code = releaseSubtitleName(segment)
        val words = if (code != segment) listOf(code) else segment.split(Regex("""\s+""")).filter { w ->
            val bare = w.trim('"', '\'', '.', '_').lowercase()
            bare.isNotEmpty() && bare !in said && !BARE_NUMBER.matches(bare) && bare.removeSuffix("字幕").removeSuffix("音轨") !in said && !(s.type == "Audio" && CHANNEL_WORD.matches(bare)) && !FILE_REMAINS.containsMatchIn(w)
        }.dropWhile { it.lowercase() in JOINING_WORDS }.dropLastWhile { it.lowercase() in JOINING_WORDS }
        val rest = words.joinToString(" ")
        if (rest.isEmpty() || rest.length > left || name.text.contains(rest, ignoreCase = true) || rest in out) continue
        out += rest
        left -= rest.length
    }
    return out
}
