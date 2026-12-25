package com.gugaart.ui.player

import com.gugaart.ui.data.TrackName
import com.gugaart.ui.data.trackName
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.TrackOption







fun trackLabel(snap: PlayerSnapshot, option: TrackOption, type: String): TrackName {
    val stream = option.index?.let { i -> snap.resolved?.mediaSource?.mediaStreams?.firstOrNull { it.type == type && it.index == i } }
    val base = stream?.let(::trackName) ?: TrackName(if (type == "Subtitle") releaseSubtitleName(option.label) else option.label, emptyList())
    return option.badge?.let { b -> base.copy(tags = base.tags + b) } ?: base
}

private val CHS = setOf("chs", "sc", "gb", "gbk", "jpsc", "zhs", "hans")
private val CHT = setOf("cht", "tc", "big5", "jptc", "zht", "hant")
private val JPN = setOf("jpn", "jp", "ja", "jpsc", "jptc")
private val ENG = setOf("eng", "en")


internal fun releaseSubtitleName(label: String): String {
    val words = label.trim().lowercase().split(Regex("[\\s_&+/.,\\-]+")).filter { it.isNotEmpty() }
    if (words.isEmpty() || words.any { it !in CHS && it !in CHT && it !in JPN && it !in ENG }) return label
    val simple = words.any { it in CHS }
    if (simple == words.any { it in CHT }) return label
    val other = if (words.any { it in JPN }) "日" else if (words.any { it in ENG }) "英" else return if (simple) "中文（简体）" else "中文（繁体）"
    return (if (simple) "简" else "繁") + other + "双语"
}


fun subtitleWordValue(snap: PlayerSnapshot): String =
    (snap.subtitles + quietOptions(snap)).firstOrNull { it.index != null && (it.selected || it.index == snap.subtitleIndex) }?.takeIf { snap.subtitleIndex != null }
        ?.let { trackLabel(snap, it, "Subtitle").text } ?: "关"


fun audioWordValue(snap: PlayerSnapshot): String? = snap.audio.firstOrNull { it.selected }?.let { trackLabel(snap, it, "Audio").text }
