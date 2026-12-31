package com.gugaart.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.LIVE_SITE
import com.gugaart.ui.tvbox.TvBoxLives
import com.gugaart.ui.tvbox.rememberTvGuide
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph


@Composable
internal fun LiveWord(style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    BasicText("直播", modifier.testTag("player-live-word"), style = style, maxLines = 1)
}


internal fun goToChannel(g: AppGraph, play: PlaySession, itemId: String, to: TvBoxLives.Place) {
    TvBoxLives.pick(to)
    val id = to.ref.routeId
    if (id != itemId) g.nav.replace(Route.Play(id)) else play.retry()
}


internal fun stepChannel(g: AppGraph, play: PlaySession, itemId: String, by: Int) {
    val here = TvBoxLives.placeOf(itemId) ?: return
    val to = TvBoxLives.step(here, by)
    if (to.name != here.name) goToChannel(g, play, itemId, to)
}


@Composable
internal fun LiveChannelPanel(play: PlaySession, itemId: String) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val t = Guga.player
    val here = TvBoxLives.placeOf(itemId)
    val index = here?.ref?.site?.removePrefix(LIVE_SITE)?.toIntOrNull()
    val groups = if (here != null && index != null) TvBoxLives.cached(here.ref.sub, index).orEmpty() else emptyList()
    var picked by remember(here?.ref?.sub, index) { mutableStateOf<String?>(null) }
    val group = groups.firstOrNull { it.name == (picked ?: here?.group) } ?: groups.firstOrNull()
    val numbers = remember(groups) { TvBoxLives.numbers(groups) }
    Column(Modifier.fillMaxSize().panelScroll().testTag("panel-channels")) {
        PanelHeader(PlayerPanel.Channels)
        if (here == null || index == null) return@Column
        val guide = rememberTvGuide(here.ref.sub, index, here.name)?.takeIf { it.channel == here.name }
        for (line in listOfNotNull(guide?.nowLine, guide?.nextLine)) {
            BasicText(line, Modifier.padding(bottom = 4.dp * t.k).testTag("panel-guide"), style = Guga.note(t.note, colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        TvBoxLives.previousPlace()?.takeIf { it.name != here.name }?.let { back ->
            PanelOption("返回上一个频道", false, { goToChannel(g, play, itemId, back) }, note = back.name)
        }
        if (here.lines > 1) {
            PanelSection("线路")
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp * t.k), horizontalArrangement = Arrangement.spacedBy(6.dp * t.k)) {
                for (l in 0 until here.lines) PanelChip("${l + 1}", l == here.line, "live-line-$l") {
                    if (l != here.line) goToChannel(g, play, itemId, TvBoxLives.otherLine(here, l - here.line))
                }
            }
        }
        if (groups.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp * t.k), horizontalArrangement = Arrangement.spacedBy(6.dp * t.k)) {
                for ((i, x) in groups.withIndex()) PanelChip(x.name, x === group, "live-group-$i") { picked = x.name }
            }
        }
        for (ch in group?.channels.orEmpty()) {
            val no = numbers[ch.name] ?: continue
            PanelOption(ch.name, ch.name == here.name, {
                if (ch.name != here.name) TvBoxLives.byNumber(here, no)?.let { goToChannel(g, play, itemId, it) }
            }, number = no.toString())
        }
    }
}
