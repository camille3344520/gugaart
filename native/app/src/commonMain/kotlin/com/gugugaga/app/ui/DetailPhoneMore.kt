package com.gugugaga.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.TrackKind
import com.gugugaga.app.model.applyChoice
import com.gugugaga.app.model.audioChoices
import com.gugugaga.app.model.hasTrackChoice
import com.gugugaga.app.model.subtitleChoices
import com.gugugaga.app.model.versionRows
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuEntry
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.PopoverAlign
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon






@Composable
internal fun DetailPhoneMore(act: DetailActions, sources: List<MediaSourceInfo>, selection: PlaySelection, onSelection: (PlaySelection) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    val user = act.user
    val source = com.gugugaga.core.pickMediaSource(sources, selection.mediaSourceId)
    val items: List<MenuEntry> = buildList {
        add(MenuItem("从头播放", { act.play(0L) }, icon = GuguIcon.RotateCcw, enabled = act.target != null, testTag = "detail-restart"))
        if (sources.size > 1) add(MenuItem("视频", {}, icon = GuguIcon.Film, testTag = "detail-video", submenu = versionRows(sources).map { r -> MenuItem(r.title, { onSelection(PlaySelection(mediaSourceId = r.id)) }, checked = r.id == source?.id, hint = r.detail.takeIf { it.isNotEmpty() }) }))
        if (hasTrackChoice(source, TrackKind.Audio)) add(MenuItem("音频", {}, icon = GuguIcon.AudioLines, testTag = "detail-audio", submenu = audioChoices(source, selection).map { ch -> MenuItem(ch.label, { onSelection(applyChoice(selection, TrackKind.Audio, ch)) }, checked = ch.checked) }))
        if (hasTrackChoice(source, TrackKind.Subtitle)) add(MenuItem("字幕", {}, icon = GuguIcon.Captions, testTag = "detail-subtitle", submenu = subtitleChoices(source, selection).map { ch -> MenuItem(ch.label, { onSelection(applyChoice(selection, TrackKind.Subtitle, ch)) }, checked = ch.checked) }))
        if (act.hasTrailer) add(MenuItem("预告片", { act.openTrailer() }, icon = GuguIcon.Clapperboard, testTag = "detail-trailer"))
        add(MenuSeparator)
        add(MenuItem("喜欢", { user.setLike(if (user.likes == true) null else true) }, icon = GuguIcon.ThumbsUp, checked = user.likes == true, enabled = !user.busy, testTag = "detail-like"))
        add(MenuItem("不喜欢", { user.setLike(if (user.likes == false) null else false) }, icon = GuguIcon.ThumbsDown, checked = user.likes == false, enabled = !user.busy, testTag = "detail-dislike"))
    }
    GlassCircleButton(GuguIcon.Ellipsis, "更多选项", { open = !open }, modifier.sceneAnchor(anchor).testTag("detail-more"), size = 40.dp, pressed = open)
    Menu(open, anchor, { open = false }, items, align = PopoverAlign.End)
}
