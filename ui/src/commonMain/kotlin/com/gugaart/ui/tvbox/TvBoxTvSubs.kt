package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.Rules
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.tv.detail.tvMember
import com.gugaart.ui.tv.system.TvEditText
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon




const val TVBOX_ADD_KEY = "tvbox-add"


private object TvBoxTvSubsSpec {
    val ROW = 84.dp
    val ROW_BIG = 136.dp
    val PAD = 20.dp
    val PAD_BIG = 30.dp

    val PLUS = 22.dp
    val PLUS_AIR = 22.dp


    val FIELD_PAD = 10.dp
    val FIELD_AIR = 4.dp
    val FIELD_H = 44.dp
    val LABEL = 19.sp
    val HINT = 30.sp
}





@Composable
fun TvBoxTvSubs(editing: Boolean, onEdit: (Boolean) -> Unit, big: Boolean = false, onEnter: () -> Unit) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val wide = LocalWideNav.current
    val colors = Guga.colors
    remember(g) { TvBoxHub.bind(g) }
    var url by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    fun submit() {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) {
            problem = "地址需以 http:// 或 https:// 开头"
            return
        }
        val sub = TvBoxHub.add(u, null)
        url = ""
        onEdit(false)
        enterTvBox(sub.id, g.nav, wide)
        onEnter()
    }
    Column(Modifier.fillMaxWidth().testTag("tvbox-tv-subs")) {
        val none = TvBoxHub.subs.isEmpty()
        if (!none) TvSecHead("TVBox 订阅", "TVBOX", Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR), small = true)
        for ((i, s) in TvBoxHub.subs.withIndex()) {
            TvLineRow("tvbox-sub-$i", Rules.episodeNo(i + 1), s.name, if (s.id == TvBoxHub.activeId) "使用中" else stateNote(s.id), spotNote = s.id == TvBoxHub.activeId) {

                val stuck = s.id == TvBoxHub.activeId && TvBoxHub.states[s.id] == TvBoxState.Loading
                enterTvBox(s.id, g.nav, wide)
                if (stuck) TvBoxHub.load(s.id, force = true)
                onEnter()
            }
        }
        val groups = com.gugaart.ui.tv.detail.LocalTvGroups.current

        val large = big && none
        val addLabel = if (large) "TVBox 订阅" else "添加 TVBox 订阅"
        TvFocusable(onClick = { onEdit(!editing) }, modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(groups, TVBOX_ADD_KEY)).then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier), key = TVBOX_ADD_KEY, label = addLabel) { focused ->
            Box(Modifier.fillMaxWidth().heightIn(min = if (large) TvBoxTvSubsSpec.ROW_BIG else TvBoxTvSubsSpec.ROW).padding(horizontal = if (large) TvBoxTvSubsSpec.PAD_BIG else TvBoxTvSubsSpec.PAD), contentAlignment = Alignment.CenterStart) {
                if (editing) Column(Modifier.fillMaxWidth().padding(vertical = TvBoxTvSubsSpec.FIELD_PAD).testTag("tvbox-add-editing")) {
                    BasicText("订阅地址", style = Guga.song(TvBoxTvSubsSpec.LABEL, color = colors.spot), maxLines = 1)
                    Box(Modifier.padding(top = TvBoxTvSubsSpec.FIELD_AIR).fillMaxWidth().height(TvBoxTvSubsSpec.FIELD_H), contentAlignment = Alignment.CenterStart) {
                        if (url.isEmpty()) BasicText("https://…", style = Guga.numeral(TvBoxTvSubsSpec.HINT, colors.faint), maxLines = 1)
                        TvEditText(url, { url = it; problem = null }, false, KeyboardType.Uri, ImeAction.Done, { submit() }) { onEdit(false) }
                    }
                } else {
                    val ink = if (focused) colors.onInk else colors.ink
                    if (large) BasicText(addLabel, style = Guga.song(54.sp, FontWeight.Black, ink, letterSpacing = 0.06.em), maxLines = 1)
                    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TvBoxTvSubsSpec.PLUS_AIR)) {
                        Icon(GuguIcon.Plus, ink, TvBoxTvSubsSpec.PLUS)
                        BasicText(addLabel, style = Guga.song(26.sp, FontWeight.Bold, ink), maxLines = 1)
                    }
                }
            }
        }
        problem?.let { BasicText(it, Modifier.padding(start = 20.dp, top = 8.dp), style = Guga.song(22.sp, color = colors.seal)) }
    }
}
