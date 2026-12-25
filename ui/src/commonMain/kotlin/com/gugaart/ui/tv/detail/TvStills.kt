package com.gugaart.ui.tv.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.detail.StillsOverlay
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvSpec
import com.gugugaga.app.model.Still
import com.gugugaga.app.ui.LocalGraph












const val TV_STILLS = "stills"

object TvStillsSpec {

    val W = 880.dp
    val H = 495.dp

    val GAP = 64.dp

    val CAPTION_TOP = 40.dp
    val CAPTION_H = 116.dp
}


fun tvStillNumber(index: Int, count: Int): String =
    "${(index + 1).toString().padStart(2, '0')} / ${count.toString().padStart(2, '0')}"

@Composable
fun TvStillsScreen(title: Title, stills: List<Still>, today: Today) {
    val graph = LocalGraph.current
    val groups = LocalTvGroups.current
    val colors = Guga.colors

    val viewing = StillsOverlay.start != null
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(viewing) {
        if (viewing) {
            opened = true
        } else if (opened) {
            opened = false
            groups.enterWhenReady(TV_STILLS, graph.focus)
        }
    }
    Column(Modifier.fillMaxSize().testTag("tv-stills-screen")) {
        TvSectionTop(title, "剧照 ${stills.size} 张", today)
        TvSecHead("剧照", modifier = Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 72.dp), trailing = "${stills.size} 张")
        Spacer(Modifier.height(36.dp))
        val indexed = remember(stills) { stills.withIndex().toList() }
        TvLeadRow(TV_STILLS, indexed, { "still-${it.index}" }, TvStillsSpec.W, TvStillsSpec.H + TvStillsSpec.CAPTION_H, gap = TvStillsSpec.GAP, visible = 3) { (i, s), key, focused ->
            Column(Modifier.width(TvStillsSpec.W)) {
                TvCardFocus(key, { StillsOverlay.open(stills, i) }, label = "剧照 ${i + 1}") {
                    Box(Modifier.width(TvStillsSpec.W).height(TvStillsSpec.H).background(colors.inkWell).border(1.dp, colors.ink.copy(alpha = 0.16f)).testTag("tv-still-$i")) {
                        CoverImage(s.thumb, Modifier.fillMaxSize())
                    }
                }
                BasicText(
                    tvStillNumber(i, stills.size),
                    Modifier.padding(top = TvStillsSpec.CAPTION_TOP),
                    style = Guga.numeral(24.sp, if (focused) colors.spot else colors.dim),
                    maxLines = 1,
                )
                s.caption?.takeIf { it.isNotBlank() }?.let {
                    BasicText(it, Modifier.padding(top = 4.dp), style = Guga.song(23.sp, FontWeight.SemiBold, if (focused) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
