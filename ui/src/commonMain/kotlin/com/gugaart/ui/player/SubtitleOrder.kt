package com.gugaart.ui.player

import com.gugaart.ui.subtitle.quietSubtitles
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.TrackOption
import com.gugugaga.core.MediaStream









private val SIMPLIFIED = Regex("""(^|[^a-z])(chs|zhs|zh-hans|zh_hans|zh-cn|zh_cn|zh-sg|gb|gbk|gb2312|sc)([^a-z]|$)""")
private val TRADITIONAL = Regex("""(^|[^a-z])(cht|zht|zh-hant|zh_hant|zh-tw|zh_tw|zh-hk|zh_hk|big5|tc)([^a-z]|$)""")
private val CHINESE = Regex("""(^|[^a-z])(chi|zho|zh|chinese|mandarin|cmn|cantonese|yue)([^a-z]|$)""")


fun chineseRank(language: String?, title: String?): Int {
    val s = listOfNotNull(language, title).joinToString(" ").lowercase()
    if (s.isBlank()) return 3
    return when {
        '简' in s || SIMPLIFIED.containsMatchIn(s) -> 0
        '繁' in s || TRADITIONAL.containsMatchIn(s) -> 2
        "中文" in s || "中字" in s || "国语" in s || "粤语" in s || "汉语" in s || CHINESE.containsMatchIn(s) -> 1
        else -> 3
    }
}


fun <T> chineseFirst(items: List<T>, language: (T) -> String?, title: (T) -> String?): List<T> =
    items.withIndex().sortedWith(compareBy({ chineseRank(language(it.value), title(it.value)) }, { it.index })).map { it.value }


fun chineseSubtitlesFirst(streams: List<MediaStream>): List<MediaStream> =
    chineseFirst(streams, { it.language }, { listOfNotNull(it.title, it.displayTitle).joinToString(" ") })


fun quietOptions(snap: PlayerSnapshot): List<TrackOption> =
    quietSubtitles(snap.resolved).map { TrackOption(it.index, it.label ?: "搜到的字幕", it.index == snap.subtitleIndex) }


fun orderedSubtitles(snap: PlayerSnapshot): List<TrackOption> {
    val streams = snap.resolved?.mediaSource?.mediaStreams.orEmpty().associateBy { it.index }
    return chineseFirst(
        snap.subtitles.filter { it.index != null } + quietOptions(snap),
        { t -> streams[t.index]?.language },
        { t -> listOfNotNull(t.label, streams[t.index]?.title, streams[t.index]?.displayTitle).joinToString(" ") },
    )
}
