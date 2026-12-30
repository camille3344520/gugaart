package com.gugaart.ui.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Title
import com.gugaart.ui.player.openSimilar
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvNoPicture
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugaart.ui.tv.detail.TvCardFocus
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugugaga.app.ui.LocalGraph
import com.gugaart.ui.tv.detail.TvDir


internal object TvEndedSimilarSpec {

    const val KEYS = "next"
    const val ROW = "next-similar"

    val POSTER_W = 160.dp
    val POSTER_H = 240.dp
    val BOTTOM = 48.dp


    val HER_AIR = 40.dp


    val HEAD_H = 36.dp
    val HEAD_GAP = 28.dp
    val NAME_MOST = 760.dp
    val TICK = 24.dp


    const val MOST = 6
    const val MOST_BESIDE = 5
}


internal fun tvEndedEdge(from: String, dir: TvDir, has: (String) -> Boolean): String = when {
    from == TvEndedSimilarSpec.KEYS && dir == TvDir.Down && has(TvEndedSimilarSpec.ROW) -> TvEndedSimilarSpec.ROW
    from == TvEndedSimilarSpec.ROW && dir == TvDir.Up -> TvEndedSimilarSpec.KEYS
    else -> TvGroups.STAY
}





@Composable
internal fun TvEndedSimilar(titles: List<Title>, beside: Boolean, modifier: Modifier = Modifier) {
    val s = TvEndedSimilarSpec
    val g = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val shown = titles.take(if (beside) s.MOST_BESIDE else s.MOST)
    fun keyOf(t: Title) = "next-sim-${t.id}"
    TvGroup(s.ROW, shown.map(::keyOf))
    DisposableEffect(groups) {
        onDispose {
            groups.remove(s.ROW)
            groups.forget(s.ROW)
        }
    }

    LaunchedEffect(shown.size) {
        if (groups.currentGroup == s.ROW && shown.none { keyOf(it) == groups.current }) groups.enterWhenReady(s.ROW, g.focus)
    }
    val at = shown.firstOrNull { keyOf(it) == groups.current }
    Column(modifier.width(s.POSTER_W * shown.size + TvSpec.POSTER_GAP * (shown.size - 1)).testTag("tv-ended-similar")) {
        Row(Modifier.height(s.HEAD_H), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            BasicText("相似", style = Guga.song(26.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
            if (at != null) BasicText(at.name, Modifier.widthIn(max = s.NAME_MOST).testTag("tv-ended-similar-name"), style = Guga.song(24.sp, FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.weight(1f).height(1.dp).background(colors.line))
        }
        Row(Modifier.padding(top = s.HEAD_GAP), horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP)) {
            val px = with(LocalDensity.current) { IntSize(s.POSTER_W.roundToPx(), s.POSTER_H.roundToPx()) }
            for (t in shown) androidx.compose.runtime.key(t.id) {
                TvCardFocus(keyOf(t), { g.openSimilar(t) }, label = t.name) {
                    Box(Modifier.size(s.POSTER_W, s.POSTER_H).border(1.dp, colors.ink.copy(alpha = 0.16f))) {
                        CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f), knownSize = px) { Box(Modifier.fillMaxSize()) { TvNoPicture(t.name, null) } }
                        if (chrome.isPlayed(t.id, t.played)) ProofTick(true, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp), size = s.TICK, box = false)
                    }
                }
            }
        }
    }
}
