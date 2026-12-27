package com.gugaart.ui.screens.me

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay


object RankChipSpec {

    const val GAIN_MS = 4_000L
}








@Composable
fun RankChip(fallback: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val count = RankBoard.count
    if (count == null) {
        BasicText(fallback, modifier, style = style, maxLines = 1)
        return
    }
    val tv = Guga.uiMode == UiMode.Tv
    val colors = Guga.colors
    val level = Ranks.levelOf(count)
    val featured = RankBoard.featured
    val specialId = featured?.let(::specialOfKey)
    val special = specialId?.let(Specials::of)

    val shownLevel = featured?.let(::levelOfKey)?.takeIf { it in 1..level } ?: level
    val rank = Ranks.of(shownLevel)
    val title = special?.title ?: rank?.title ?: "暂无称号"
    val badge: Dp = if (tv) 40.dp else 24.dp
    val progress by animateFloatAsState(Ranks.progress(count), tween(1200), label = "rank-progress")

    var gainShown by remember { mutableStateOf(0) }
    val gain = RankBoard.gained
    LaunchedEffect(RankBoard.gainToken) {
        if (gain > 0) {
            gainShown = gain
            delay(RankChipSpec.GAIN_MS)
            gainShown = 0
        }
    }
    val gainAlpha by animateFloatAsState(if (gainShown > 0) 1f else 0f, tween(400), label = "rank-gain")

    val gainKept = com.gugaart.ui.components.rememberLast(gainShown.takeIf { it > 0 }) ?: 1
    val press = rememberPressState()
    val label = if (special != null) "特别称号 ${special.title}，已看 $count 部" else "称号 ${Ranks.badge(count)}，已看 $count 部"
    val click = if (tv) Modifier else Modifier.pressGraphics(press).pressable(press, label = label, onClick = {
        if (special != null) RankBoard.special = SpecialNews(listOf(special.id), browse = true) else RankBoard.open(RankNews(level, count, browse = true))
    })
    Row(modifier.heightIn(min = if (tv) 48.dp else 32.dp).then(click).testTag("rank-chip"), verticalAlignment = Alignment.CenterVertically) {
        if (gainAlpha > 0f) {
            BasicText("+$gainKept 部", Modifier.padding(end = 6.dp).alpha(gainAlpha).testTag("rank-gain"), style = style.copy(color = colors.spot, fontWeight = FontWeight.Bold), maxLines = 1)
        }
        if (special != null) SpecialBadge(special.id, badge) else RankBadge(shownLevel, badge)
        Column(Modifier.padding(start = if (tv) 10.dp else 6.dp)) {
            BasicText(title, Modifier.testTag("rank-chip-title"), style = style.copy(color = colors.ink, letterSpacing = 0.08.em), maxLines = 1)

            Box(Modifier.padding(top = 3.dp).width(textWidthOf(style.fontSize, title.length)).height(if (tv) 3.dp else 2.dp).background(colors.line)) {
                Box(Modifier.fillMaxWidth(progress).height(if (tv) 3.dp else 2.dp).background(colors.spot))
            }
        }
    }
}


private fun textWidthOf(size: TextUnit, chars: Int): Dp = (size.value * 1.08f * chars).dp
