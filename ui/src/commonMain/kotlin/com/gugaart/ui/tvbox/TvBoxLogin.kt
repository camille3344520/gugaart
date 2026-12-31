package com.gugaart.ui.tvbox

import com.gugaart.ui.lock.listedSubs
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.gugaart.ui.Today
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.desktop.DeskButton
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DeskPageHead
import com.gugaart.ui.desktop.DesktopKeys
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.PaperDialog
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon








fun enterTvBox(id: String, nav: com.gugugaga.app.nav.NavController, wide: com.gugaart.ui.wide.WideNav) {
    TvBoxHub.setActive(id)
    wide.tab = WideTab.Home
    nav.reset(Route.Home)
}

@Composable
fun TvBoxLoginEntry() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val colors = Guga.colors
    val graph = LocalGraph.current
    val wide = LocalWideNav.current
    remember(graph) { TvBoxHub.bind(graph) }
    var adding by remember { mutableStateOf(false) }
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
        adding = false
        enterTvBox(sub.id, graph.nav, wide)
    }
    Column(Modifier.padding(top = Guga.rem(4.4f)).testTag("tvbox-login")) {
        BasicText("TVBOX · 无需媒体服务器", style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
        Spacer(Modifier.height(Guga.rem(0.8f)))
        for ((i, sub) in TvBoxHub.subs.listedSubs().withIndex()) {
            TvRow(com.gugaart.ui.data.Rules.episodeNo(i + 1), sub.name, stateNote(sub.id), onClick = { enterTvBox(sub.id, graph.nav, wide) })
        }
        if (adding) {
            val field = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
            Row(Modifier.padding(top = Guga.rem(1.2f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                Box(Modifier.widthIn(max = Guga.rem(48f)).weight(1f).border(1.dp, colors.ink.copy(alpha = 0.5f)).padding(horizontal = Guga.rem(1.2f), vertical = Guga.rem(1f)), contentAlignment = Alignment.CenterStart) {
                    if (url.isEmpty()) BasicText("订阅、直播列表或采集站地址", style = Guga.song(rsp(1.4f), color = colors.faint), maxLines = 1)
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
                            .testTag("tvbox-login-url"),
                        textStyle = Guga.song(rsp(1.4f)),
                        singleLine = true,
                        cursorBrush = SolidColor(colors.spot),
                    )
                }
                DeskChip("进入", { submit() }, solid = true, tag = "tvbox-login-go")
            }
            problem?.let { BasicText(it, Modifier.padding(top = Guga.rem(0.8f)), style = Guga.note(rsp(1.2f), colors.seal), maxLines = 2) }
        } else {
            Row(Modifier.padding(top = Guga.rem(1.6f))) {
                DeskButton("使用 TVBox 订阅", { adding = true }, Modifier.testTag("tvbox-login-add"), icon = GuguIcon.Plus, outline = true)
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxDesktopMe(today: Today, favorites: Boolean = false) {
    var kept by remember(favorites) { mutableStateOf(favorites) }
    var clearing by remember { mutableStateOf(false) }
    val colors = Guga.colors
    val dimens = Guga.dimens
    val graph = LocalGraph.current
    val signedIn = graph.session.session.collectAsState().value != null
    Box(Modifier.fillMaxSize()) {
    DesktopPage(Modifier.testTag("tvbox-me")) {
        DeskPageHead("我的", "MINE")
        Row(Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(2f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
            DeskChip("设置", { graph.nav.navigate(Route.Settings()) }, icon = GuguIcon.Settings, tag = "tvbox-me-settings")

            DeskChip(if (signedIn) "返回媒体服务器" else "登录媒体服务器", { TvBoxHub.setActive(null); graph.nav.reset(Route.Home) }, tag = "tvbox-me-emby")
        }
        val seen = TvBoxHistory.entries
        val favs = TvBoxFavorites.entries
        Spacer(Modifier.height(Guga.rem(3f)))
        Row(Modifier.padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(2.2f)), verticalAlignment = Alignment.CenterVertically) {
            TvTab("观看记录", !kept) { kept = false }
            TvTab("收藏", kept) { kept = true }
            BasicText("${if (kept) favs.size else seen.size} 部", style = Guga.note(rsp(1.2f), colors.faint))
            if (!kept && seen.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                DeskChip("清空", { clearing = true }, tag = "tvbox-seen-clear")
            }
        }
        if (kept) {
            if (favs.isEmpty()) {
                BasicText("$FAVORITES_EMPTY。$FAVORITES_HINT。", Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(1.2f)).testTag("tvbox-favorites-empty"), style = Guga.note(rsp(1.3f), colors.faint))
            } else {
                FlowRow(
                    Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(1.6f)).testTag("tvbox-favorites"),
                    horizontalArrangement = Arrangement.spacedBy(dimens.gutter), verticalArrangement = Arrangement.spacedBy(Guga.rem(2.4f)),
                ) {
                    for (f in favs) TvPoster(f.name, f.pic, favoriteNote(f), Guga.rem(14f), api = phoneSiteApi(TvBoxRef.parse(f.item))) { openFavorite(graph, f) }
                }
            }
        } else if (seen.isEmpty()) {
            BasicText("暂无观看记录", Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(1.2f)), style = Guga.note(rsp(1.3f), colors.faint))
        } else {
            FlowRow(Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(1.6f)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter), verticalArrangement = Arrangement.spacedBy(Guga.rem(2.4f))) {
                for (w in seen.take(60)) {
                    TvPoster(w.name, w.pic, tvboxSeenWords(w), Guga.rem(14f), api = phoneSiteApi(TvBoxRef.parse(w.item)), onRemove = { TvBoxHistory.remove(w.item) }) {

                        w.route?.let { graph.nav.navigate(it) }
                    }
                }
            }
        }
    }
    if (clearing) ClearSeenDialog(onDismiss = { clearing = false }) {
        clearing = false
        TvBoxHistory.removeAll()
    }
    }
}


@Composable
private fun ClearSeenDialog(onDismiss: () -> Unit, onClear: () -> Unit) {
    DialogEscape(onDismiss)
    PaperDialog("tvbox-desktop-seen-clear", onDismiss = onDismiss, width = 44f) {
        DialogTitle("清空观看记录？")
        val cancel = rememberDialogFocus()
        DialogButtons {
            DeskButton("取消", onDismiss, Modifier.focusRequester(cancel).testTag("tvbox-seen-clear-cancel"), icon = null, small = true, outline = true)
            DeskButton("清空", onClear, Modifier.testTag("tvbox-seen-clear-go"), icon = null, small = true, danger = true)
        }
    }
}
