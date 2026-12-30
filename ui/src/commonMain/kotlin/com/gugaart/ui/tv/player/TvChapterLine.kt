package com.gugaart.ui.tv.player

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.player.Fading
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayerSpec
import com.gugaart.ui.player.chapterCount
import com.gugaart.ui.player.chapterIndexAt
import com.gugaart.ui.player.chapterLine
import com.gugaart.ui.player.chapterName
import com.gugaart.ui.player.chapterNamed
import com.gugaart.ui.player.chapterReached
import com.gugaart.ui.player.rememberChapterPicture
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvGroup
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.core.ChapterEntry
import kotlinx.coroutines.flow.StateFlow


internal object TvChapterSpec {
    const val KEY = "osd-chap"
    const val GROUP = "chap"
    val H = 52.dp
    val ARROW_W = 52.dp
    val ARROW = 34.sp
    val WORD = 24.sp
    val COUNT = 26.sp
    val NAME = 26.sp


    val HEAD_W = TvOsdSpec.NOW_W + TvOsdSpec.BAR_GAP - ARROW_W


    val MIN = 480.dp
    val MAX = 960.dp
}


@Stable
internal class TvChapterPick {
    var at: Int? by mutableStateOf(null)


    fun step(dir: Int, now: Int, count: Int) {
        val to = (at ?: now) + dir
        if (to in 0 until count) at = to
    }
}





@Composable
internal fun BoxScope.TvChapterLine(
    play: PlaySession, snap: PlayerSnapshot, chapters: List<ChapterEntry>, pick: TvChapterPick, clock: StateFlow<ClockSnapshot>, duration: Double,
    pictured: Boolean, lift: (Double) -> Unit, bump: () -> Unit,
) {
    val colors = Guga.colors
    val time = clock.collectAsState()

    val now by remember(chapters, time) { derivedStateOf { chapterIndexAt(chapters, play.chapterMs(time.value.positionMs)) } }
    val at = (pick.at ?: now).coerceIn(chapters.indices)

    val url = if (pick.at == null || !pictured) null else rememberChapterPicture(play, snap.itemId)(chapters[at])

    val image = key(url != null) { rememberImage(url, keepPrevious = true) }
    val frac = if (duration > 0) (chapters[at].startMs / duration).toFloat() else 0f
    val last = remember { arrayOfNulls<Pair<ImageBitmap, Float>>(1) }
    if (image != null) last[0] = image to frac
    SideEffect { lift(if (image != null) TvOsdSpec.LIFT_PREVIEW else TvOsdSpec.LIFT_SEEK) }

    DisposableEffect(Unit) { onDispose { lift(TvOsdSpec.LIFT_SEEK) } }
    Fading(image != null, Modifier.matchParentSize()) { last[0]?.let { (img, f) -> TvPreviewFrame(img, f) } }

    val nameStyle = Guga.song(TvChapterSpec.NAME, FontWeight.Bold)
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val density = LocalDensity.current
    val width = remember(chapters, nameStyle, density) {
        val fixed = TvChapterSpec.ARROW_W * 2 + TvChapterSpec.HEAD_W
        val names = chapters.indices.filter { chapterNamed(chapters[it]) }.map { chapterName(chapters, it) }
        if (names.isEmpty()) fixed

        else (fixed + with(density) { names.maxOf { measurer.measure(it, nameStyle, softWrap = false, maxLines = 1).size.width }.toDp() } + 1.dp).coerceIn(TvChapterSpec.MIN, TvChapterSpec.MAX)
    }

    TvGroup(TvChapterSpec.GROUP, listOf(TvChapterSpec.KEY))
    TvBlockFocus(
        TvChapterSpec.KEY,
        {
            if (pick.at != null || chapterReached(chapters, play.chapterMs(time.value.positionMs)) >= 0) play.seekToChapter(chapters[at].startMs)
            pick.at = null
            bump()
        },
        Modifier.align(Alignment.BottomStart).padding(start = TvOsdSpec.EDGE, bottom = TvOsdSpec.READOUT_BOTTOM).width(width).height(TvChapterSpec.H),
        label = chapterLine(chapters, at), kind = TvFocusKind.Row,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink.copy(alpha = PlayerSpec.SOFT_INK)
        val named = chapterNamed(chapters[at])

        val soft = if (!named) ink else if (focused) colors.onInk.copy(alpha = 0.65f) else colors.dim
        @Composable
        fun arrow(text: String, on: Boolean) = BasicText(
            if (focused) text else "", Modifier.width(TvChapterSpec.ARROW_W),
            style = Guga.numeral(TvChapterSpec.ARROW, colors.onInk.copy(alpha = if (on) 1f else 0.22f)).copy(fontStyle = FontStyle.Normal, textAlign = TextAlign.Center), maxLines = 1,
        )
        Row(Modifier.fillMaxSize().testTag(if (focused) "tv-chapter-line-focused" else "tv-chapter-line"), verticalAlignment = Alignment.CenterVertically) {
            arrow("‹", at > 0)
            Row(Modifier.widthIn(min = TvChapterSpec.HEAD_W), verticalAlignment = Alignment.CenterVertically) {
                BasicText("章节", Modifier.padding(end = 10.dp), style = Guga.note(TvChapterSpec.WORD, soft), maxLines = 1)
                BasicText(chapterCount(chapters, at), Modifier.testTag("tv-chapter-count"), style = Guga.numeral(TvChapterSpec.COUNT, soft), maxLines = 1, softWrap = false)
            }
            BasicText(if (named) chapterName(chapters, at) else "", Modifier.weight(1f).testTag("tv-chapter-name"), style = nameStyle.copy(color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            arrow("›", at < chapters.lastIndex)
        }
    }
}
