package com.gugaart.ui.tv.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.detail.Extra
import com.gugaart.ui.screens.detail.extraNote
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvSpec
import com.gugugaga.app.ui.LocalGraph

/*
 * 电视详情页的预告与花絮（2.2）：最后一屏（剧照之后），一排 640 × 360 的卡，确定 = 直接播。没有就没有这一屏。
 */

const val TV_EXTRAS = "extras"

object TvExtrasSpec {
    val W = 640.dp
    val H = 360.dp
    val GAP = 48.dp
    val CAPTION_H = 96.dp
}

@Composable
fun TvExtrasScreen(title: Title, extras: List<Extra>, today: Today) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    Column(Modifier.fillMaxSize().testTag("tv-extras-screen")) {
        TvSectionTop(title, "预告与花絮 ${extras.size} 个", today)
        TvSecHead("预告与花絮", "EXTRAS", Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 72.dp), trailing = "${extras.size} 个")
        Spacer(Modifier.height(36.dp))
        TvLeadRow(TV_EXTRAS, extras, { "extra-${it.id}" }, TvExtrasSpec.W, TvExtrasSpec.H + TvExtrasSpec.CAPTION_H, gap = TvExtrasSpec.GAP, visible = 4) { e, key, focused ->
            Column(Modifier.width(TvExtrasSpec.W)) {
                TvCardFocus(key, { graph.play(e.id) }, label = e.name) {
                    Box(Modifier.width(TvExtrasSpec.W).height(TvExtrasSpec.H).background(colors.inkWell).border(1.dp, colors.ink.copy(alpha = 0.16f))) {
                        CoverImage(e.image, Modifier.fillMaxSize())
                    }
                }
                BasicText(e.name, Modifier.padding(top = 16.dp), style = Guga.song(25.sp, FontWeight.SemiBold, if (focused) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(extraNote(e), Modifier.padding(top = 4.dp), style = Guga.numeral(21.sp, if (focused) colors.spot else colors.faint), maxLines = 1)
            }
        }
    }
}
