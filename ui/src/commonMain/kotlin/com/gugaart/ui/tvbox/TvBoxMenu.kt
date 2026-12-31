package com.gugaart.ui.tvbox

import com.gugaart.ui.lock.listedSubs
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.lock.PrivateCopy
import com.gugaart.ui.lock.PrivateSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.desktop.DeskButton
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







fun stateNote(id: String): String = when (val st = TvBoxHub.states[id]) {
    null -> if (TvBoxHub.subs.any { it.id == id && it.liveOnly }) "直播" else "未加载"
    TvBoxState.Loading -> "正在加载"
    is TvBoxState.Ready -> {
        val all = st.config.sites.size
        val run = TvBoxHub.runnable(st.config).size
        when {
            all == 0 && st.config.lives.isNotEmpty() -> "直播"
            run == all -> "$all 个站点"
            else -> "$all 个站点 · 可用 $run 个"
        }
    }
    is TvBoxState.Depot -> "多仓订阅 · ${st.entries.size} 个"
    is TvBoxState.Failed -> "加载失败"
}

@Composable
fun TvBoxMenuSection(onDone: () -> Unit, modifier: Modifier = Modifier) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val colors = Guga.colors
    val graph = LocalGraph.current
    val nav = LocalWideNav.current
    val session by graph.session.session.collectAsState()
    var renaming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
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
            problem = "地址需以 http:// 或 https:// 开头"
            return
        }
        problem = null
        val sub = TvBoxHub.add(u, null)
        url = ""
        adding = false
        open(sub.id)
    }
    Column(modifier.fillMaxWidth().padding(vertical = Guga.rem(1f)).testTag("tvbox-menu")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.6f)), verticalAlignment = Alignment.CenterVertically) {
            BasicText("TVBox 订阅", style = Guga.song(rsp(1.6f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
            BasicText("TVBOX", Modifier.padding(start = Guga.rem(1f)), style = Guga.numeral(rsp(1f), colors.spot, letterSpacing = 0.2.em), maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (!adding) DeskChip("添加订阅", { adding = true }, tag = "tvbox-add")
        }

        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).testTag("tvbox-subs")) {
            for (sub in TvBoxHub.subs.listedSubs()) {
                val using = sub.id == TvBoxHub.activeId
                when (sub.id) {
                    renaming -> SubRename(sub) { renaming = null }
                    removing -> SubRemove(sub, TvBoxManageCopy.removeNotes(using, emby = session != null), onCancel = { removing = null }) {
                        removing = null
                        removeTvBox(sub.id, graph.nav, nav)

                        if (using && session == null) onDone()
                    }
                    else -> SubRow(
                        sub, using, onOpen = { open(sub.id) }, onRename = { removing = null; renaming = sub.id }, onRemove = { renaming = null; removing = sub.id },

                        onDepot = if (sub.pick == null) null else ({
                            onDone()
                            TvBoxDesktopDepot.open(sub.id)
                        }),
                    )
                }
            }
        }

        if (adding) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.8f)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
            ) {
                SubField(url, "订阅、直播列表或采集站地址", "tvbox-url-field",
 Modifier.weight(1f), onChange = { url = it; problem = null }, onEnter = ::submit)
                DeskChip("添加", { submit() }, solid = true, tag = "tvbox-add-go")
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
internal fun SubField(value: String, hint: String, tag: String, modifier: Modifier, onChange: (String) -> Unit, onEnter: () -> Unit) {
    val colors = Guga.colors
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    Box(modifier.border(1.dp, colors.ink.copy(alpha = 0.5f)).padding(horizontal = Guga.rem(1f), vertical = Guga.rem(0.8f)), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) BasicText(hint, style = Guga.song(rsp(1.35f), color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value,
            onChange,
            Modifier
                .fillMaxWidth()
                .focusRequester(field)
                .onFocusChanged { DesktopKeys.typing = it.isFocused }
                .typingTarget()
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                        onEnter()
                        true
                    } else false
                }
                .testTag(tag),
            textStyle = Guga.song(rsp(1.35f)),
            singleLine = true,
            cursorBrush = SolidColor(colors.spot),
        )
    }
}


@Composable
private fun SubRename(sub: TvBoxSub, onDone: () -> Unit) {
    var name by remember { mutableStateOf(sub.name) }
    fun save() {
        TvBoxHub.rename(sub.id, name)
        onDone()
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.8f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
    ) {
        SubField(name, sub.name, "tvbox-name-field", Modifier.weight(1f), onChange = { name = it }, onEnter = ::save)
        DeskChip("保存", ::save, solid = true, tag = "tvbox-rename-go")
        DeskChip("取消", onDone, tag = "tvbox-rename-cancel")
    }
}


@Composable
private fun SubRemove(sub: TvBoxSub, notes: List<String>, onCancel: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.8f)).testTag("tvbox-sub-removing"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(TvBoxManageCopy.removeTitle(sub.name), style = Guga.song(rsp(1.5f), FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
            for (n in notes) BasicText(n, Modifier.padding(top = Guga.rem(0.2f)), style = Guga.note(rsp(1.1f), Guga.colors.dim), maxLines = 2)
        }
        DeskButton("取消", onCancel, Modifier.testTag("tvbox-remove-cancel"), icon = null, small = true, outline = true)
        DeskButton(TvBoxManageCopy.REMOVE_OK, onRemove, Modifier.testTag("tvbox-remove-go"), icon = null, small = true, danger = true)
    }
}

@Composable
private fun SubRow(sub: TvBoxSub, current: Boolean, onOpen: () -> Unit, onRename: () -> Unit, onRemove: () -> Unit, onDepot: (() -> Unit)?) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()

    var focused by remember { mutableStateOf(false) }
    val acting = hover.over || focused
    Row(
        Modifier
            .fillMaxWidth()
            .hover(hover)
            .onFocusChanged { focused = it.hasFocus }
            .then(if (acting) Modifier.background(colors.ink.copy(alpha = 0.05f)) else Modifier)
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
        if (acting) {
            if (onDepot != null) {
                val depot = rememberPressState()
                BasicText(TvBoxManageCopy.DEPOT, Modifier.deskFocusRing(depot).pressable(depot, label = "更换仓库：${sub.name}", onClick = onDepot).padding(Guga.rem(0.4f)).testTag("tvbox-sub-depot"), style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.dim), maxLines = 1)
            }
            val name = rememberPressState()
            BasicText(TvBoxManageCopy.RENAME, Modifier.padding(start = if (onDepot != null) Guga.rem(1.2f) else 0.dp).deskFocusRing(name).pressable(name, label = "重命名订阅 ${sub.name}", onClick = onRename).padding(Guga.rem(0.4f)).testTag("tvbox-sub-rename"), style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.dim), maxLines = 1)
            val secret = rememberPressState()
            val prefs by rememberGugaStore().prefs.collectAsState()
            val privateLabel = if (Privacy.privateSub(sub.id)) PrivateCopy.SHOW else PrivateCopy.HIDE
            val toggle = { PrivateSource.toggle(Privacy.privateSub(sub.id), prefs.appLock) { Privacy.setSub(sub.id, it) } }
            BasicText(privateLabel, Modifier.padding(start = Guga.rem(1.2f)).deskFocusRing(secret).pressable(secret, label = "$privateLabel：${sub.name}", onClick = toggle).padding(Guga.rem(0.4f)).testTag("tvbox-sub-private"), style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.dim), maxLines = 1)
            val del = rememberPressState()
            BasicText(TvBoxManageCopy.REMOVE_OK, Modifier.padding(start = Guga.rem(1.2f)).deskFocusRing(del).pressable(del, label = "移除订阅 ${sub.name}", onClick = onRemove).padding(Guga.rem(0.4f)).testTag("tvbox-sub-remove"), style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.seal), maxLines = 1)
        }
    }
}
