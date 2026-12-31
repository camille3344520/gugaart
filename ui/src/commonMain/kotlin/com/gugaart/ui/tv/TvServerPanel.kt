package com.gugaart.ui.tv

import com.gugaart.ui.lock.PrivateGate
import com.gugaart.ui.lock.listedServers
import com.gugaart.ui.lock.listedSubs
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.lock.PrivateCopy
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.servers.ManageStage
import com.gugaart.ui.servers.SEARCH_FROM
import com.gugaart.ui.servers.ServerEntry
import com.gugaart.ui.servers.ServerListLook
import com.gugaart.ui.servers.ServerListProbe
import com.gugaart.ui.servers.ServerListState
import com.gugaart.ui.servers.ServerRowText
import com.gugaart.ui.servers.ServerSwitchCopy
import com.gugaart.ui.servers.currentServerSwitcher
import com.gugaart.ui.servers.key
import com.gugaart.ui.servers.rememberServerListState
import com.gugaart.ui.servers.serverLookSpec
import com.gugaart.ui.servers.serverTitle
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.tvMember
import com.gugaart.ui.tv.system.TvEditText
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressState
import kotlinx.coroutines.delay


const val TV_SERVERS_ZONE = "tv-servers"


object TvServerSpec {

    val PANEL = Color(0xFF14120E)
    val TOP = 120.dp
    val PAD = 48.dp

    val MANAGE_ROW = 72.dp

    val MANAGE_NOTE = 20.sp


    val FIELD_H = 44.dp
    val FIELD_TEXT = 27.sp
}








object TvServerPanel {
    var open: Boolean by mutableStateOf(false)
        private set


    private var returnTo: PressState? = null

    fun show(returnTo: PressState? = null) {
        if (open) return
        this.returnTo = returnTo
        open = true
    }

    fun close() {
        open = false
    }

    @Composable
    fun Host() {
        val g = LocalGraph.current
        val tv = LocalWideNav.current.tv
        val colors = Guga.colors
        val isOpen = open
        val switcher = currentServerSwitcher()
        val state = rememberServerListState(switcher)
        state.onClose = { close() }

        state.onPicked = { com.gugaart.ui.tvbox.TvBoxHub.setActive(null) }
        state.otherSourceActive = com.gugaart.ui.tvbox.TvBoxHub.active != null
        val entries by switcher.entries.collectAsState()
        val rows = state.visible(entries)

        val subs = remember { com.gugaart.ui.tvbox.TvBoxTvSubsState() }
        subs.onOpen = {
            lastManaged = null
            state.closeManage()
        }

        var editing by remember { mutableStateOf<String?>(null) }
        var typed by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(editing) {
            val from = typed
            typed = editing
            if (editing != null || from == null || !isOpen) return@LaunchedEffect
            repeat(30) {
                if (g.focus.request("$TV_SERVERS_ZONE/$from")) return@LaunchedEffect
                delay(16)
            }
        }
        var from by remember { mutableStateOf<PressState?>(null) }
        var wasOpen by remember { mutableStateOf(false) }


        LaunchedEffect(isOpen) {
            if (isOpen) {
                wasOpen = true
                from = returnTo ?: g.focus.lastFocusedPress?.takeIf { g.focus.lastFocusedKey?.startsWith("$TV_RAIL_ZONE/") != true }
                returnTo = null
                editing = null
                lastManaged = null
                state.query = ""
                state.closeManage()
                subs.reset()
                val want = "$TV_SERVERS_ZONE/" + openingRow(rows.indexOfFirst { it.isCurrent }, rows.size)
                var steady = 0
                repeat(80) {
                    if (g.focus.lastFocusedKey?.startsWith("$TV_SERVERS_ZONE/") == true) {
                        if (++steady >= 4) return@LaunchedEffect
                    } else {
                        steady = 0
                        g.focus.request(want)
                    }
                    delay(16)
                }
            } else if (wasOpen) {
                wasOpen = false
                val back = from
                from = null
                if (back == null || !runCatching { back.focusRequester.requestFocus() }.getOrDefault(false)) {
                    delay(60)
                    tvRescueFocus(g, tv)
                }
            }
        }

        val managing = state.managing
        val stage = state.stage
        var fromLines by remember { mutableStateOf(false) }
        LaunchedEffect(managing, stage) {
            if (!isOpen) return@LaunchedEffect
            if (managing != null) subs.reset()
            val want = when {
                managing == null -> rows.indexOfFirst { it.key == lastManaged }.takeIf { it >= 0 }?.let { "$TV_SERVERS_ZONE/srv-$it" } ?: return@LaunchedEffect

                stage == ManageStage.Lines -> {
                    fromLines = true
                    return@LaunchedEffect
                }
                stage == ManageStage.Menu -> "$TV_SERVERS_ZONE/" + (if (fromLines) "mng-lines" else "mng-rename").also { fromLines = false }
                stage == ManageStage.Rename -> "$TV_SERVERS_ZONE/mng-note"
                else -> "$TV_SERVERS_ZONE/mng-cancel"
            }
            repeat(30) {
                if (g.focus.request(want)) return@LaunchedEffect
                delay(16)
            }
        }
        if (managing != null) lastManaged = managing
        if (isOpen) {
            ServerListProbe.last = state
            TvModal()
            TvBack {
                when {
                    editing != null -> editing = null
                    state.managing != null && state.stage == ManageStage.Lines -> tvLinesBack(state)
                    state.managing != null -> state.closeManage()
                    else -> close()
                }
            }

            LaunchedEffect(Unit) { switcher.refreshPings() }
        }
        val spec = serverLookSpec(ServerListLook.Tv)


        Box(Modifier.fillMaxSize().then(if (isOpen) Modifier.testTag("tv-server-layer") else Modifier)) {
            TvSidePanel(isOpen, scrim = true) { FocusZoneScope(TV_SERVERS_ZONE) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .tvTrap(TV_SERVERS_ZONE) { open }

                        .onPreviewKeyEvent { e ->
                            if (e.key != Key.DirectionLeft || editing != null) return@onPreviewKeyEvent false
                            if (e.type == KeyEventType.KeyDown) {
                                if (state.managing != null) state.closeManage() else if (subs.open) subs.close() else close()
                            }
                            true
                        }
                        .padding(start = TvServerSpec.PAD, end = TvSpec.RIGHT, top = TvServerSpec.TOP, bottom = TvSpec.BOTTOM)
                        .testTag("tv-server-panel"),
                ) {
                    TvSecHead("服务器", "SERVERS", trailing = if (entries.isEmpty()) null else "${entries.listedServers().size} 台")
                    Spacer(Modifier.height(18.dp))
                    if (entries.size > SEARCH_FROM) {
                        TvLineField("search", "搜索", state.query, ServerSwitchCopy.SEARCH_HINT, editing == "search", { editing = if (editing == "search") null else "search" }, { state.query = it }) { editing = null }
                    }
                    TvScrollColumn(Modifier.weight(1f, fill = false)) {
                        if (rows.isEmpty() && entries.isNotEmpty()) BasicText(ServerSwitchCopy.NO_MATCH, Modifier.padding(vertical = 24.dp), style = Guga.song(23.sp, color = colors.faint), maxLines = 1)
                        val ported = com.gugaart.ui.servers.hostsNeedingPort(entries)
                        rows.forEachIndexed { i, e ->
                            TvServerRow("srv-$i", e, state, spec, com.gugaart.ui.servers.serverHost(e.address) in ported)
                            if (state.managing == e.key) TvManage(e, state, editing, { editing = it })
                        }
                        if (state.lines != null && state.someHidden(entries)) {
                            val prefs by rememberGugaStore().prefs.collectAsState()
                            TvManageRow("show-private", GuguIcon.Lock, PrivateCopy.SHOW_HIDDEN) { PrivateGate.ask(prefs.appLock) }
                        }

                        TvAddRow {
                            tv.addsServer = true
                            state.add()
                        }
                        if (com.gugaart.tvbox.TvBoxFeature.enabled) {
                            Spacer(Modifier.height(30.dp))

                            com.gugaart.ui.tvbox.TvBoxTvSubs(subs, editing, { editing = it }, onEnter = { close() })
                        }
                    }
                }
            } }
        }
    }


    private fun openingRow(current: Int, count: Int): String {
        val hub = com.gugaart.ui.tvbox.TvBoxHub
        val sub = hub.active?.let { a -> hub.subs.listedSubs().indexOfFirst { it.id == a.id } } ?: -1
        return when {
            sub >= 0 -> "tvbox-sub-$sub"
            count > 0 -> "srv-${current.coerceAtLeast(0)}"
            else -> "add"
        }
    }


    private var lastManaged: String? = null
}


@Composable
private fun TvServerRow(key: String, e: ServerEntry, state: ServerListState, spec: com.gugaart.ui.servers.ServerLookSpec, withPort: Boolean) {
    val colors = Guga.colors
    val busy = state.busy == e.key
    Column(Modifier.fillMaxWidth().testTag(if (e.isCurrent) "tv-server-current" else "tv-server-row")) {
        TvFocusable(
            onClick = { state.pick(e) },
            modifier = Modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
            key = key,
            label = serverTitle(e),
            onLongClick = { state.manage(e) },
        ) { focused ->
            val ink = if (focused) colors.onInk else colors.ink
            Row(Modifier.fillMaxWidth().heightIn(min = spec.rowMin).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(18.dp).then(
                        if (e.isCurrent) Modifier.background(if (focused) GugaColors.SEAL_ON_INK else colors.spot) else Modifier.border(2.dp, ink.copy(alpha = 0.6f)),
                    ),
                )
                ServerRowText(e, spec, Modifier.padding(start = spec.markGap).weight(1f), onInk = focused, dim = busy, withPort = withPort)
            }
        }
        val note = if (busy) "切换中…" else state.noteOf(e)
        if (note != null) {
            BasicText(note, Modifier.padding(start = 60.dp, top = 8.dp, bottom = 6.dp).testTag(if (busy) "tv-server-busy" else "tv-server-note"), style = Guga.song(22.sp, color = if (busy) colors.dim else colors.seal), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
private fun TvManage(e: ServerEntry, state: ServerListState, editing: String?, onEditing: (String?) -> Unit) {
    val colors = Guga.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, top = 10.dp, bottom = 14.dp)
            .drawBehind { drawLine(colors.spot, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 3.dp.toPx()) }
            .padding(start = 22.dp)
            .testTag("tv-server-manage"),
    ) {
        when (state.stage) {
            ManageStage.Menu -> {
                TvManageRow("mng-rename", GuguIcon.Pencil, "编辑备注") {
                    state.draft = e.note.orEmpty()
                    state.stage = ManageStage.Rename
                }
                state.lines?.let { l ->
                    TvManageRow("mng-lines", GuguIcon.Globe, "线路", note = com.gugaart.ui.servers.lineCountText(l.count)) {
                        l.open(e.serverId)
                        state.stage = ManageStage.Lines
                    }
                }
                TvManageRow("mng-code", GuguIcon.MonitorSmartphone, "生成添加码") { state.stage = ManageStage.AddCode }
                TvManageRow("mng-login", GuguIcon.LogIn, "使用其他账号登录") { state.loginOther(e) }
                if (state.lines != null) {
                    val prefs by rememberGugaStore().prefs.collectAsState()
                    TvManageRow("mng-private", GuguIcon.Lock, if (Privacy.privateServer(e.serverId)) PrivateCopy.SHOW else PrivateCopy.HIDE) { state.togglePrivate(e, prefs.appLock) }
                }
                TvManageRow("mng-delete", GuguIcon.Trash, "移除此服务器", danger = true, enabled = !e.isCurrent, hint = if (e.isCurrent) ServerSwitchCopy.CURRENT_CANNOT_DELETE else null) {
                    if (!e.isCurrent) state.stage = ManageStage.Delete
                }
            }
            ManageStage.Rename -> {
                TvLineField("mng-note", "备注", state.draft, e.name, editing == "mng-note", { onEditing(if (editing == "mng-note") null else "mng-note") }, { state.draft = it }) {
                    onEditing(null)
                    state.saveNote(e)
                }
                TvManageRow("mng-save", GuguIcon.Check, "保存") { state.saveNote(e) }
                TvManageRow("mng-cancel", GuguIcon.X, "取消") { state.closeManage() }
            }
            ManageStage.AddCode -> {
                com.gugaart.ui.servers.AddCode(state, e, 300.dp, 21.sp)
                TvManageRow("mng-cancel", GuguIcon.ChevronLeft, "返回") { state.stage = ManageStage.Menu }
            }
            ManageStage.Lines -> state.lines?.let { TvServerLines(it, editing, onEditing) { state.stage = ManageStage.Menu } }
            ManageStage.Delete -> {
                BasicText(ServerSwitchCopy.deleteTitle(), Modifier.padding(top = 4.dp), style = Guga.song(26.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
                TvManageRow("mng-cancel", GuguIcon.X, "取消") { state.closeManage() }
                TvManageRow("mng-del-ok", GuguIcon.Trash, "移除", danger = true) { state.delete(e) }
            }
        }
    }
}


@Composable
internal fun TvManageRow(key: String, icon: GuguIcon?, text: String, danger: Boolean = false, enabled: Boolean = true, hint: String? = null, note: String? = null, failed: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onClick = onClick, modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(LocalTvGroups.current, key)), key = key, label = text, onLongClick = onLongClick) { focused ->
        val ink = when {
            !enabled -> if (focused) colors.onInk.copy(alpha = 0.5f) else colors.faint
            danger -> if (focused) GugaColors.SEAL_ON_INK else colors.seal
            focused -> colors.onInk
            else -> colors.ink
        }
        Row(Modifier.fillMaxWidth().heightIn(min = TvServerSpec.MANAGE_ROW).padding(horizontal = 18.dp, vertical = 6.dp).testTag("tv-$key"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (icon != null) Icon(icon, ink, 26.dp) else Spacer(Modifier.width(26.dp))
            Column(Modifier.weight(1f)) {
                BasicText(text, style = Guga.song(25.sp, FontWeight.Bold, ink), maxLines = 1)
                if (hint != null) BasicText(hint, style = Guga.song(19.sp, color = if (focused) colors.onInk.copy(alpha = 0.7f) else colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (note != null) {
                val tone = if (failed) (if (focused) GugaColors.SEAL_ON_INK else colors.seal) else if (focused) colors.onInk.copy(alpha = 0.7f) else colors.dim
                BasicText(note, style = Guga.song(TvServerSpec.MANAGE_NOTE, color = tone), maxLines = 1)
            }
        }
    }
}


@Composable
internal fun TvLineField(key: String, label: String, value: String, placeholder: String, editing: Boolean, onEdit: () -> Unit, onChange: (String) -> Unit, onLeave: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null, onDone: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(
        onClick = onEdit,
        onLongClick = onLongClick,
        modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(LocalTvGroups.current, key)).then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier).drawBehind { if (!editing) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx()) },
        key = key,
        label = label,
    ) { focused ->
        val ink = if (focused && !editing) colors.onInk else colors.ink
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp).testTag(if (editing) "tv-$key-editing" else "tv-$key")) {
            BasicText(label, style = Guga.song(19.sp, color = if (focused && !editing) colors.onInk.copy(alpha = 0.75f) else colors.spot), maxLines = 1)
            Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(TvServerSpec.FIELD_H), contentAlignment = Alignment.CenterStart) {
                val style = Guga.song(TvServerSpec.FIELD_TEXT, FontWeight.Bold, ink)
                if (editing) {
                    TvEditText(value, onChange, false, KeyboardType.Text, ImeAction.Done, onDone, style) { (onLeave ?: onDone)() }
                } else if (value.isEmpty()) {
                    BasicText(placeholder, style = Guga.song(22.sp, color = if (focused) colors.onInk.copy(alpha = 0.55f) else colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    BasicText(value, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun TvAddRow(onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onClick = onClick, modifier = Modifier.fillMaxWidth(), key = "add", label = ServerSwitchCopy.ADD) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 20.dp).testTag("tv-server-add"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Icon(GuguIcon.Plus, ink, 22.dp)
            BasicText(ServerSwitchCopy.ADD, style = Guga.song(26.sp, FontWeight.Bold, ink), maxLines = 1)
        }
    }
}
