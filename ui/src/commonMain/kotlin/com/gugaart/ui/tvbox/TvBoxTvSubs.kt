package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.gugaart.ui.tv.detail.tvMember
import com.gugaart.ui.tv.system.TvEditText
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph




@Composable
fun TvBoxTvSubs(onEnter: () -> Unit) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val wide = LocalWideNav.current
    val colors = Guga.colors
    remember(g) { TvBoxHub.bind(g) }
    var editing by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    fun submit() {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) {
            problem = "要 http:// 或 https:// 开头的地址"
            return
        }
        val sub = TvBoxHub.add(u, null)
        url = ""
        editing = false
        enterTvBox(sub.id, g.nav, wide)
        onEnter()
    }
    Column(Modifier.fillMaxWidth().testTag("tvbox-tv-subs")) {
        val none = TvBoxHub.subs.isEmpty()
        if (!none) TvSecHead("TVBox 订阅", "TVBOX", small = true)
        for ((i, s) in TvBoxHub.subs.withIndex()) {
            TvLineRow("tvbox-sub-$i", Rules.episodeNo(i + 1), s.name, if (s.id == TvBoxHub.activeId) "正在用" else stateNote(s.id), spotNote = s.id == TvBoxHub.activeId) {
                enterTvBox(s.id, g.nav, wide)
                onEnter()
            }
        }
        val groups = com.gugaart.ui.tv.detail.LocalTvGroups.current

        val addLabel = if (none) "TVBox 订阅" else "＋ 加 TVBox 订阅"
        TvFocusable(onClick = { editing = !editing }, modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(groups, "tvbox-add")).then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier), key = "tvbox-add", label = addLabel) { focused ->
            Box(Modifier.fillMaxWidth().heightIn(min = if (none) 136.dp else 84.dp).padding(horizontal = if (none) 30.dp else 20.dp), contentAlignment = Alignment.CenterStart) {
                when {
                    editing -> TvEditText(url, { url = it; problem = null }, false, KeyboardType.Uri, ImeAction.Done, { submit() }) { editing = false }
                    else -> BasicText(addLabel, style = Guga.song(if (none) 54.sp else 26.sp, FontWeight.Black, if (focused) colors.onInk else colors.ink, letterSpacing = 0.06.em), maxLines = 1)
                }
            }
        }
        problem?.let { BasicText(it, Modifier.padding(start = 20.dp, top = 8.dp), style = Guga.song(22.sp, color = colors.seal)) }
    }
}
