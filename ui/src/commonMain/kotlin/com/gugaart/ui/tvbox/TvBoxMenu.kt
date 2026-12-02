package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DesktopKeys
import com.gugaart.ui.desktop.deskFocusRing
import com.gugaart.ui.desktop.hover
import com.gugaart.ui.desktop.rememberHover
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState

/*
 * 换服务器的下拉里，Emby 服务器下面一块「TVBox 订阅」（plan-tvbox.md：两种来源并列在一处切换）。
 * 点一个订阅 = 进 TVBox 模式；点上面任何一台 Emby = 回 Emby 模式（DesktopServerMenu 里接）。「加订阅」= 就地展开一个输入框。
 */

/** 一个订阅现在的一句话状态。 */
fun stateNote(id: String): String = when (val st = TvBoxHub.states[id]) {
    null -> "没读"
    TvBoxState.Loading -> "正在读"
    is TvBoxState.Ready -> {
        val all = st.config.sites.size
        val run = TvBoxHub.runnable(st.config).size
        if (run == all) "$all 个站点" else "$all 个站点 · 这台能用 $run 个"
    }
    is TvBoxState.Depot -> "多仓 · ${st.entries.size} 仓"
    is TvBoxState.Failed -> "没读出来"
}

@Composable
fun TvBoxMenuSection(onDone: () -> Unit) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val colors = Guga.colors
    val graph = LocalGraph.current
    val nav = LocalWideNav.current
    var adding by remember { mutableStateOf(TvBoxHub.subs.isEmpty()) }
    var url by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    fun open(id: String) {
        enterTvBox(id, graph.nav, nav)
        onDone()
    }
    fun submit() {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) {
            problem = "要 http:// 或 https:// 开头的地址"
            return
        }
        problem = null
        val sub = TvBoxHub.add(u, null)
        url = ""
        adding = false
        open(sub.id)
    }
    Column(Modifier.fillMaxWidth().padding(vertical = Guga.rem(1f)).testTag("tvbox-menu")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.6f)), verticalAlignment = Alignment.CenterVertically) {
            BasicText("TVBox 订阅", style = Guga.song(rsp(1.6f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
            BasicText("TVBOX", Modifier.padding(start = Guga.rem(1f)), style = Guga.numeral(rsp(1f), colors.spot, letterSpacing = 0.2.em), maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (!adding) DeskChip("加订阅", { adding = true }, tag = "tvbox-add")
        }
        for (sub in TvBoxHub.subs) SubRow(sub, current = sub.id == TvBoxHub.activeId, onOpen = { open(sub.id) }, onRemove = { TvBoxHub.remove(sub.id) })
        if (adding) {
            val field = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.8f)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
            ) {
                Box(Modifier.weight(1f).border(1.dp, colors.ink.copy(alpha = 0.5f)).padding(horizontal = Guga.rem(1f), vertical = Guga.rem(0.8f)), contentAlignment = Alignment.CenterStart) {
                    if (url.isEmpty()) BasicText("订阅地址", style = Guga.song(rsp(1.35f), color = colors.faint), maxLines = 1)
                    BasicTextField(
                        url,
                        { url = it; problem = null },
                        Modifier
                            .fillMaxWidth()
                            .focusRequester(field)
                            .onFocusChanged { DesktopKeys.typing = it.isFocused }
                            .typingTarget()
                            .onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                                    submit()
                                    true
                                } else false
                            }
                            .testTag("tvbox-url-field"),
                        textStyle = Guga.song(rsp(1.35f)),
                        singleLine = true,
                        cursorBrush = SolidColor(colors.spot),
                    )
                }
                DeskChip("加", { submit() }, solid = true, tag = "tvbox-add-go")
                if (TvBoxHub.subs.isNotEmpty()) DeskChip("取消", { adding = false; url = ""; problem = null }, tag = "tvbox-add-cancel")
            }
            problem?.let {
                BasicText(
                    it,
                    Modifier.padding(horizontal = Guga.rem(1.6f)).padding(bottom = Guga.rem(0.6f)),
                    style = Guga.note(rsp(1.1f), colors.seal),
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun SubRow(sub: TvBoxSub, current: Boolean, onOpen: () -> Unit, onRemove: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Row(
        Modifier
            .fillMaxWidth()
            .hover(hover)
            .then(if (hover.over) Modifier.background(colors.ink.copy(alpha = 0.05f)) else Modifier)
            .deskFocusRing(press, inside = true)
            .pressable(press, label = sub.name, onClick = onOpen)
            .padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(1f))
            .testTag(if (current) "tvbox-sub-on" else "tvbox-sub"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Guga.rem(0.7f)).then(if (current) Modifier.background(colors.spot, CircleShape) else Modifier))
        Column(Modifier.weight(1f).padding(start = Guga.rem(1f))) {
            BasicText(sub.name, style = Guga.song(rsp(1.5f), if (current) FontWeight.Black else FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(stateNote(sub.id), Modifier.padding(top = Guga.rem(0.2f)), style = Guga.note(rsp(1.1f), colors.faint), maxLines = 1)
        }
        if (hover.over) {
            val del = rememberPressState()
            BasicText("删除", Modifier.pressable(del, label = "删除订阅 ${sub.name}", onClick = onRemove).padding(Guga.rem(0.4f)).testTag("tvbox-sub-remove"), style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.seal), maxLines = 1)
        }
    }
}
