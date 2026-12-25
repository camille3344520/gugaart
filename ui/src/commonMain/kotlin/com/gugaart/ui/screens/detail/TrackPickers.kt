package com.gugaart.ui.screens.detail

import com.gugaart.ui.components.SheetSpec
import com.gugaart.ui.presswork.columnMelt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.components.ValueChevron
import com.gugaart.ui.components.ValueText
import com.gugaart.ui.desktop.detail.PickOption
import com.gugaart.ui.desktop.detail.audioOption
import com.gugaart.ui.desktop.detail.subtitleOption
import com.gugaart.ui.player.chineseSubtitlesFirst
import com.gugugaga.core.MediaSourceInfo










@Stable
class TrackPicks(source: MediaSourceInfo?) {
    private val audioStreams = source?.mediaStreams.orEmpty().filter { it.type == "Audio" }

    val audios: List<PickOption> = audioStreams.map(::audioOption)


    val subs: List<PickOption> = listOf(PickOption("关闭", "")) + chineseSubtitlesFirst(source?.mediaStreams.orEmpty().filter { it.type == "Subtitle" }).map(::subtitleOption)


    val hasSubtitles: Boolean get() = subs.size > 1

    private var audioAt by mutableIntStateOf(audioStreams.indexOfFirst { it.isDefault == true }.coerceAtLeast(0))
    private var subAt by mutableIntStateOf(if (subs.size > 1) 1 else 0)


    var audioPicked: Boolean by mutableStateOf(false)
        private set
    var subPicked: Boolean by mutableStateOf(false)
        private set


    var audio: Int
        get() = audioAt
        set(v) {
            audioAt = v
            audioPicked = true
        }


    var sub: Int
        get() = subAt
        set(v) {
            subAt = v
            subPicked = true
        }


    val audioIndex: Int? get() = if (audioPicked) audios.getOrNull(audio)?.index else null





    val subtitleIndex: Int? get() = if (subPicked && hasSubtitles) subs.getOrNull(sub)?.index else null
}


@Composable
fun rememberTrackPicks(source: MediaSourceInfo?): TrackPicks = remember(source) { TrackPicks(source) }


class DetailPickerDriver(val picks: TrackPicks, val sheet: (String?) -> Unit)

val LocalDetailPickerSink = androidx.compose.runtime.staticCompositionLocalOf<((DetailPickerDriver) -> Unit)?> { null }


@Composable
fun TrackRow(label: String, options: List<PickOption>, selected: Int, tag: String, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    if (options.isEmpty()) return
    val cur = options[selected.coerceIn(0, options.lastIndex)]
    val many = options.size > 1
    SettingRow(label, modifier, tag = tag, onClick = if (many) onOpen else null) { if (many) ValueChevron(cur.name) else ValueText(cur.name) }
}


@Composable
fun TrackPickerGroup(sources: SourcesState, picks: TrackPicks, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val ver = sources.sources.size > 1
    if (!ver && picks.audios.isEmpty() && !picks.hasSubtitles) return
    Column(modifier.testTag("phone-pickers")) {
        Rule()
        if (ver) VersionRow(sources, { onOpen("ver") })
        TrackRow("音轨", picks.audios, picks.audio, "phone-audio-row") { onOpen("audio") }
        if (picks.hasSubtitles) TrackRow("字幕", picks.subs, picks.sub, "phone-sub-row") { onOpen("sub") }
    }
}


@Composable
fun TrackPickerSheets(open: String?, sources: SourcesState, picks: TrackPicks, onDismiss: () -> Unit) {
    when (open) {
        "ver" -> if (sources.sources.size > 1) VersionSheet(sources, onDismiss)
        "audio" -> if (picks.audios.size > 1) TrackSheet("音轨", "AUDIO", picks.audios, picks.audio, "${picks.audios.size} 条", "audio", { picks.audio = it }, onDismiss)
        "sub" -> if (picks.subs.size > 1) TrackSheet("字幕", "SUBTITLES", picks.subs, picks.sub, "${picks.subs.size - 1} 条", "sub", { picks.sub = it }, onDismiss)
    }
}


@Composable
fun TrackSheet(title: String, english: String, options: List<PickOption>, selected: Int, trailing: String, tag: String, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    SheetHost(onDismiss, tag = "$tag-sheet", bottom = true) {
        SlipHeader(title, english, trailing = trailing)
        val list = rememberScrollState()
        Column(Modifier.padding(top = 4.dp).heightIn(max = 520.dp).columnMelt(list, SheetSpec.SLIP).verticalScroll(list)) {
            options.forEachIndexed { i, o ->
                SheetOptionRow(o.name, o.note, i == selected, "$tag-option", onClick = {
                    onPick(i)
                    onDismiss()
                })
            }
        }
    }
}
