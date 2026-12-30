package com.gugaart.ui.player

import com.gugaart.ui.data.TrackName
import com.gugaart.ui.data.numberTracks
import com.gugaart.ui.data.trackNames
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.TrackOption
import com.gugugaga.core.ExternalSubtitleTrack
import com.gugugaga.core.MediaStream







fun trackLabel(snap: PlayerSnapshot, option: TrackOption, type: String): TrackName {
    val base = labelsOf(snap, type)[option.index] ?: TrackName(plainLabel(option, type), emptyList())
    return option.badge?.let { b -> base.copy(tags = base.tags + b) } ?: base
}

private fun plainLabel(option: TrackOption, type: String): String = if (type == "Subtitle") releaseSubtitleName(option.label) else option.label


private class LabelTable(val streams: List<MediaStream>?, val options: List<TrackOption>, val quiet: List<ExternalSubtitleTrack>?, val names: Map<Int?, TrackName>)

private var subtitleTable: LabelTable? = null
private var audioTable: LabelTable? = null


private fun labelsOf(snap: PlayerSnapshot, type: String): Map<Int?, TrackName> {
    val subtitle = type == "Subtitle"
    val streams = snap.resolved?.mediaSource?.mediaStreams
    val options = if (subtitle) snap.subtitles else snap.audio
    val quiet = snap.resolved?.externalSubtitles.takeIf { subtitle }
    (if (subtitle) subtitleTable else audioTable)?.let { if (it.streams === streams && it.options === options && it.quiet === quiet) return it.names }
    val own = streams.orEmpty().filter { it.type == type }
    val named = own.zip(trackNames(own)).associate { (s, n) -> s.index to n }

    val rest = (if (subtitle) options + quietOptions(snap) else options).filter { it.index != null && it.index !in named }.distinctBy { it.index }
    val names = HashMap<Int?, TrackName>(named)
    rest.zip(numberTracks(rest.map { TrackName(plainLabel(it, type), emptyList()) })).forEach { (o, n) -> names[o.index] = n }
    val table = LabelTable(streams, options, quiet, names)
    if (subtitle) subtitleTable = table else audioTable = table
    return names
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


private fun subtitleInUse(snap: PlayerSnapshot): TrackName? =
    (snap.subtitles + quietOptions(snap)).firstOrNull { it.index != null && (it.selected || it.index == snap.subtitleIndex) }?.takeIf { snap.subtitleIndex != null }
        ?.let { trackLabel(snap, it, "Subtitle") }


private fun audioInUse(snap: PlayerSnapshot): TrackName? = snap.audio.firstOrNull { it.selected }?.let { trackLabel(snap, it, "Audio") }


fun subtitleWordValue(snap: PlayerSnapshot, brief: Boolean = false): String = subtitleInUse(snap)?.word(brief) ?: "关"


fun audioWordValue(snap: PlayerSnapshot, brief: Boolean = false): String? = audioInUse(snap)?.word(brief)

private fun TrackName.word(short: Boolean): String = brief?.takeIf { short } ?: text
