package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.Rule
import com.gugaart.ui.data.Rules
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.media.ImagePurpose
import com.gugugaga.app.media.ImageSizes
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.rememberChapterThumb
import com.gugugaga.core.ChapterEntry
import com.gugugaga.core.chapterImageUrl
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState


private object ChapterSpec {
    val NARROW = 220.dp
    val SHOT = 88.dp
    val SHOT_NARROW = 72.dp
    val ROW = 58.dp


    val NUMBER = 20.dp
}


@Composable
internal fun rememberChapters(snap: PlayerSnapshot): List<ChapterEntry> {
    val leaving = changingItem(snap)
    val runtime = snap.resolved?.durationMs?.toDouble() ?: 0.0
    return remember(snap.markers.chapters, leaving, runtime) { if (leaving) emptyList() else realChapters(snap.markers.chapters, runtime) }
}


@Composable
internal fun WhenChaptersGone(chapters: List<ChapterEntry>, then: () -> Unit) {
    val had = remember { booleanArrayOf(false) }
    val thenNow by rememberUpdatedState(then)
    LaunchedEffect(chapters.isEmpty()) {
        if (chapters.isEmpty() && had[0]) thenNow()
        had[0] = chapters.isNotEmpty()
    }
}


@Composable
internal fun rememberChapterPicture(play: PlaySession, itemId: String): (ChapterEntry) -> String? {
    val home = rememberChapterThumb(itemId)
    val remote = play.remote
    return remember(home, remote, itemId) {
        if (remote == null) home ?: { null }
        else { c -> c.imageTag?.takeIf { it.isNotEmpty() }?.let { chapterImageUrl(remote.client.urlContext, itemId, c.sourceIndex, it, ImageSizes.options(ImagePurpose.Chapter)) } }
    }
}





@Composable
internal fun ChapterList(play: PlaySession, snap: PlayerSnapshot, chapters: List<ChapterEntry>, positionMs: () -> Double) {
    if (chapters.isEmpty()) return
    val t = Guga.player
    val picture = rememberChapterPicture(play, snap.itemId)
    val shots = remember(chapters, picture) { chapters.map(picture) }

    val pictured = shots.any { it != null }
    val named = chaptersNamed(chapters)
    val position by rememberUpdatedState(positionMs)

    val now by remember(chapters) { derivedStateOf { chapterIndexAt(chapters, play.chapterMs(position())) } }
    val state = rememberLazyListState((now - 1).coerceAtLeast(0))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < ChapterSpec.NARROW * t.k
        LazyColumn(Modifier.fillMaxSize().softEnds(state).testTag("panel-chapter-list"), state = state) {
            items(chapters.size, key = { chapters[it].startMs }) { i ->
                val name = chapterName(chapters, i)
                val from = Rules.clock(chapters[i].startMs)
                val number = Rules.episodeNo(i + 1).takeIf { named }
                val jump = { play.seekToChapter(chapters[i].startMs) }
                if (pictured) ChapterShotRow(number, name, from, shots[i], i == now, narrow, jump)
                else PanelOption(name, i == now, jump, note = from.takeIf { !narrow }, number = number, sub = from.takeIf { narrow })
            }
        }
    }
}


@Composable
private fun ChapterShotRow(number: String?, name: String, from: String, shot: String?, current: Boolean, narrow: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val t = Guga.player
    val press = rememberPressState()
    val no: @Composable () -> Unit = { if (number != null) BasicText(number, Modifier.widthIn(min = ChapterSpec.NUMBER * t.k), style = Guga.numeral(t.number, if (current) colors.spot else colors.dim), maxLines = 1) }
    val title: @Composable (Modifier) -> Unit = { m ->
        BasicText(name, m, style = Guga.song(t.option, if (current) FontWeight.Bold else FontWeight.Normal, if (current) colors.spot else colors.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    val w = (if (narrow) ChapterSpec.SHOT_NARROW else ChapterSpec.SHOT) * t.k
    Column {
        Column(
            Modifier.fillMaxWidth().heightIn(min = ChapterSpec.ROW * t.k).pressGraphics(press).pressable(press, label = "$name $from", onClick = onClick)
                .padding(vertical = 6.dp * t.k).testTag(if (current) "panel-chapter-on" else "panel-chapter"),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp * t.k)) {
                Box(Modifier.size(w, w * 9 / 16).background(colors.inkWell).then(if (current) Modifier.border(2.dp, colors.spot) else Modifier)) {
                    if (shot != null) CoverImage(shot, Modifier.fillMaxSize())
                }
                Column(Modifier.weight(1f)) {
                    if (narrow) no()
                    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp * t.k)) {
                        no()
                        title(Modifier)
                    }
                    BasicText(from, Modifier.padding(top = 2.dp), style = Guga.note(t.note, if (current) colors.spot else colors.faint), maxLines = 1)
                }
            }
            if (narrow) title(Modifier.padding(top = 5.dp * t.k))
        }
        Rule()
    }
}
