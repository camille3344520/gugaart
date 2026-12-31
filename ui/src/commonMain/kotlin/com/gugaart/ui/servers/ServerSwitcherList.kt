package com.gugaart.ui.servers

import com.gugaart.ui.lock.PrivateGate
import com.gugaart.ui.lock.listedServers
import com.gugaart.ui.lock.listedSubs
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.lock.PrivateCopy
import com.gugaart.ui.lock.PrivateSource
import com.gugugaga.core.assembleUrl
import com.gugaart.ui.qr.QrImage
import com.gugaart.ui.qr.QrCode
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.InputLine
import com.gugaart.ui.components.OutlineTag
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.data.FakeOtherServersSettings
import com.gugaart.ui.data.OtherServersPrefsStore
import com.gugaart.ui.data.rememberOtherServersPrefs
import com.gugaart.ui.desktop.DeskButton
import com.gugaart.ui.desktop.deskFocusRing
import com.gugaart.ui.desktop.hover
import com.gugaart.ui.desktop.onRightClick
import com.gugaart.ui.desktop.rememberHover
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.platformHttpClient
import com.gugugaga.app.ui.LocalOptionalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
















const val SEARCH_FROM = 6


enum class ServerListLook { Phone, Desktop, Tv }


val ServerEntry.key: String get() = "$serverId/$userId"





fun serverHost(address: String): String {
    val trimmed = address.trim()
    val noScheme = if ("://" in trimmed) trimmed.substringAfter("://") else trimmed
    val authority = noScheme.takeWhile { it != '/' && it != '?' && it != '#' }
    val hostPort = authority.substringAfterLast('@')
    val host = if (hostPort.startsWith("[")) hostPort.removePrefix("[").substringBefore(']') else hostPort.substringBefore(':')
    return host.ifEmpty { trimmed }
}


fun serverHostPort(address: String): String {
    val host = serverHost(address)
    val trimmed = address.trim()
    val noScheme = if ("://" in trimmed) trimmed.substringAfter("://") else trimmed
    val authority = noScheme.takeWhile { it != '/' && it != '?' && it != '#' }.substringAfterLast('@')
    val port = authority.substringAfterLast(']').substringAfter(':', "").takeIf { p -> p.isNotEmpty() && p.all { it.isDigit() } }
    return if (port != null) "$host:$port" else host
}




fun hostsNeedingPort(entries: List<ServerEntry>): Set<String> =
    entries.groupBy { serverHost(it.address) }.filterValues { list -> list.map { it.serverId }.distinct().size > 1 }.keys


fun serverTitle(e: ServerEntry): String = e.note?.trim()?.takeIf { it.isNotEmpty() } ?: e.name.trim().ifEmpty { serverHost(e.address) }


fun serverSubtitle(e: ServerEntry, withPort: Boolean = false): String =
    listOf(e.userName.trim(), if (withPort) serverHostPort(e.address) else serverHost(e.address)).filter { it.isNotEmpty() }.joinToString(" · ")


fun pingText(p: PingState): String? = when (p) {
    is PingState.Online -> if (p.ms < 1000) "${p.ms} ms" else "${(p.ms / 100) / 10.0} s"
    PingState.Checking -> "…"
    PingState.Offline -> "无法连接"
    PingState.Unknown -> null
}


object ServerSwitchCopy {
    const val OFFLINE = "无法连接，未切换"
    fun failed(reason: String) = "未切换：$reason"
    const val NEEDS_LOGIN = "需重新登录"
    const val CURRENT_CANNOT_DELETE = "使用中，无法移除"
    const val SEARCH_HINT = "名称、备注、地址"
    const val NO_MATCH = "无结果"
    const val ADD = "添加服务器"
    fun deleteTitle() = "移除此服务器？"
}





object ServerLoginMarks {
    private val marks = mutableStateMapOf<String, Boolean>()
    fun has(key: String): Boolean = marks[key] == true
    fun mark(key: String) { marks[key] = true }
    fun clear(key: String) { marks.remove(key) }
    fun clearAll() = marks.clear()
}


val LocalServerSwitcher = staticCompositionLocalOf<ServerSwitcher?> { null }


val LocalOtherServersPrefs = staticCompositionLocalOf<OtherServersPrefsStore?> { null }

private var sharedFor: AppGraph? = null
private var sharedSwitcher: ServerSwitcher? = null





fun sharedServerSwitcher(graph: AppGraph): ServerSwitcher {
    val cached = sharedSwitcher
    if (sharedFor === graph && cached != null) return cached
    return ServerDirectory(graph.session, graph.deps.local, graph.scope, transport = graph.deps.transport).also {
        sharedFor = graph
        sharedSwitcher = it
    }
}


@Composable
fun currentServerSwitcher(): ServerSwitcher {
    LocalServerSwitcher.current?.let { return it }
    val graph = LocalGraph.current
    return remember(graph) { sharedServerSwitcher(graph) }
}


@Composable
fun currentOtherServersPrefs(switcher: ServerSwitcher = currentServerSwitcher()): OtherServersPrefsStore =
    LocalOtherServersPrefs.current ?: rememberOtherServersPrefs(switcher)


enum class ManageStage { Menu, Rename, Delete, Lines, AddCode }






@Stable
class ServerListState(val switcher: ServerSwitcher, private val graph: AppGraph?, private val scope: CoroutineScope, private val ui: CoroutineScope = scope) {
    var query by mutableStateOf("")
    var busy by mutableStateOf<String?>(null)
        private set
    private val notes = mutableStateMapOf<String, String>()
    var managing by mutableStateOf<String?>(null)
        private set
    var stage by mutableStateOf(ManageStage.Menu)
    var draft by mutableStateOf("")


    val lines: ServerLinesState? = graph?.let { g ->
        ServerLinesState(g.session, g.deps.transport ?: KtorTransport(platformHttpClient()), scope)
    }


    suspend fun addLink(e: ServerEntry): String {
        val lines = graph?.session?.lines?.load(e.serverId).orEmpty()
        return serverAddLink(listOf(e.address) + lines.map { assembleUrl(it.address) }, serverTitle(e), e.userName)
    }


    var onClose: () -> Unit = {}


    var onPicked: (ServerEntry) -> Unit = {}


    var otherSourceActive: Boolean by mutableStateOf(false)


    var onProblem: () -> Unit = {}

    fun noteOf(e: ServerEntry): String? = notes[e.key]


    fun visible(entries: List<ServerEntry>): List<ServerEntry> =
        (if (entries.size > SEARCH_FROM && query.isNotBlank()) switcher.search(query) else entries).listedServers()


    fun someHidden(entries: List<ServerEntry>): Boolean =
        entries.listedServers().size != entries.size || com.gugaart.ui.tvbox.TvBoxHub.subs.let { it.listedSubs().size != it.size }


    fun togglePrivate(e: ServerEntry, lockOn: Boolean) {
        closeManage()
        PrivateSource.toggle(Privacy.privateServer(e.serverId), lockOn) { Privacy.setServer(e.serverId, it) }
    }


    fun pick(e: ServerEntry) {
        if (busy != null) return
        onPicked(e)
        if (e.isCurrent) {
            onClose()
            return
        }
        val k = e.key
        busy = k
        notes.remove(k)
        managing = null
        val work = scope.async {
            try {
                switcher.switchTo(e.serverId, e.userId)
            } catch (c: CancellationException) {
                throw c
            } catch (x: Exception) {
                SwitchResult.Failed(x.message ?: "切换失败")
            }
        }
        ui.launch {
            val r = try {
                work.await()
            } catch (c: CancellationException) {
                busy = null
                throw c
            }
            busy = null
            when (r) {
                SwitchResult.Ok -> {
                    ServerLoginMarks.clear(k)
                    onClose()
                }
                SwitchResult.Offline -> {
                    notes[k] = ServerSwitchCopy.OFFLINE
                    onProblem()
                }
                SwitchResult.NeedsLogin -> {

                    ServerLoginMarks.mark(k)
                    onClose()
                    graph?.nav?.navigate(Route.Login(switch = true, server = e.address, user = e.userName))
                }
                is SwitchResult.Failed -> {
                    notes[k] = ServerSwitchCopy.failed(r.reason)
                    onProblem()
                }
            }
        }
    }


    fun manage(e: ServerEntry) {
        if (managing == e.key) {
            closeManage()
            return
        }
        managing = e.key
        stage = ManageStage.Menu
        draft = e.note.orEmpty()
        lines?.open(e.serverId)
    }

    fun closeManage() {
        managing = null
        stage = ManageStage.Menu
    }

    fun saveNote(e: ServerEntry) {
        val note = draft.trim().ifEmpty { null }
        closeManage()
        scope.launch { runCatching { switcher.rename(e.serverId, note) } }
    }

    fun delete(e: ServerEntry) {
        if (e.isCurrent) return
        closeManage()
        notes.remove(e.key)
        ServerLoginMarks.clear(e.key)
        scope.launch { runCatching { switcher.remove(e.serverId) } }
    }


    fun loginOther(e: ServerEntry) {
        closeManage()
        onClose()
        graph?.nav?.navigate(Route.Login(switch = true, server = e.address))
    }

    fun add() {
        closeManage()
        onClose()
        graph?.nav?.navigate(Route.Servers)
    }
}


@Composable
fun rememberServerListState(switcher: ServerSwitcher = currentServerSwitcher()): ServerListState {
    val graph = LocalOptionalGraph.current
    val ui = androidx.compose.runtime.rememberCoroutineScope()
    return remember(switcher, graph) { ServerListState(switcher, graph, graph?.scope ?: ui, ui) }
}


object ServerListProbe {
    var last: ServerListState? = null
        internal set
}


internal class ServerLookSpec(
    val title: TextUnit,
    val sub: TextUnit,
    val ping: TextUnit,
    val tag: TextUnit,
    val tagLine: Dp,
    val dot: Dp,
    val rowMin: Dp,
    val rowPad: Dp,
    val markGap: Dp,
    val icon: Dp,
)

@Composable
internal fun serverLookSpec(look: ServerListLook): ServerLookSpec = when (look) {
    ServerListLook.Phone -> ServerLookSpec(Guga.type.row, Guga.type.caption, Guga.type.caption, 11.sp, 1.dp, 7.dp, 62.dp, 10.dp, 16.dp, 14.dp)
    ServerListLook.Desktop -> ServerLookSpec(rsp(1.55f), rsp(1.2f), rsp(1.2f), rsp(1.05f), 1.dp, Guga.rem(0.7f), Guga.rem(5.6f), Guga.rem(0.9f), Guga.rem(1.2f), Guga.rem(1.4f))
    ServerListLook.Tv -> ServerLookSpec(27.sp, 21.sp, 21.sp, 18.sp, 2.dp, 12.dp, 96.dp, 10.dp, 22.dp, 26.dp)
}





@Composable
fun ServerPingMark(ping: PingState, dot: Dp, text: TextUnit, modifier: Modifier = Modifier, onInk: Boolean = false) {
    val label = pingText(ping) ?: return
    val colors = Guga.colors
    val ink = if (onInk) colors.onInk else colors.ink
    val dotColor = when (ping) {
        is PingState.Online -> colors.online
        PingState.Offline -> ink.copy(alpha = 0.32f)
        else -> ink.copy(alpha = 0.5f)
    }
    val breathing = ping == PingState.Checking && !LocalMotionPrefs.current.reducedMotion
    val pulse = if (breathing) {
        val t = rememberInfiniteTransition(label = "ping-pulse")
        t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "ping-alpha").value
    } else 1f
    Row(modifier.testTag("server-ping"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dot * 0.9f)) {
        Box(Modifier.size(dot).alpha(pulse).background(dotColor, CircleShape))
        BasicText(
            label,
            style = if (ping is PingState.Online || ping == PingState.Checking) Guga.numeral(text, ink.copy(alpha = if (onInk) 0.75f else 0.64f)) else Guga.song(text, color = ink.copy(alpha = if (onInk) 0.75f else 0.64f)),
            maxLines = 1,
        )
    }
}


@Composable
internal fun ServerRowText(e: ServerEntry, spec: ServerLookSpec, modifier: Modifier = Modifier, onInk: Boolean = false, dim: Boolean = false, withPort: Boolean = false) {
    val colors = Guga.colors
    val ink = if (onInk) colors.onInk else colors.ink
    val soft = if (onInk) colors.onInk.copy(alpha = 0.7f) else colors.dim
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).alpha(if (dim) 0.5f else 1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(serverTitle(e), Modifier.weight(1f, fill = false).testTag("server-title"), style = Guga.song(spec.title, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ServerLoginMarks.has(e.key)) {
                    OutlineTag(ServerSwitchCopy.NEEDS_LOGIN, spec.tag, spec.tagLine, ink, Modifier.padding(start = spec.markGap * 0.6f).testTag("server-needs-login"))
                }
            }
            BasicText(serverSubtitle(e, withPort), Modifier.padding(top = spec.rowPad * 0.3f), style = Guga.song(spec.sub, color = soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ServerPingMark(e.ping, spec.dot, spec.ping, Modifier.padding(start = spec.markGap), onInk = onInk)
    }
}





@Composable
fun ServerSwitcherList(state: ServerListState, look: ServerListLook, modifier: Modifier = Modifier, maxHeight: Dp = Dp.Unspecified) {
    val colors = Guga.colors
    val spec = serverLookSpec(look)
    val entries by state.switcher.entries.collectAsState()

    LaunchedEffect(state) { state.switcher.refreshPings() }
    ServerListProbe.last = state
    Column(modifier.testTag("server-list")) {
        val side = if (look == ServerListLook.Desktop) Guga.rem(1.6f) else 0.dp
        if (entries.size > SEARCH_FROM) {
            Row(Modifier.fillMaxWidth().padding(start = side, end = side, bottom = spec.rowPad), verticalAlignment = Alignment.CenterVertically) {
                Icon(GuguIcon.Search, colors.dim, spec.icon)
                Spacer(Modifier.width(spec.markGap * 0.75f))
                InputLine(state.query, { state.query = it }, ServerSwitchCopy.SEARCH_HINT, Modifier.weight(1f), tag = "server-search")
            }
        }
        val rows = state.visible(entries)
        val ported = hostsNeedingPort(entries)
        Column(Modifier.fillMaxWidth().then(if (maxHeight != Dp.Unspecified) Modifier.heightIn(max = maxHeight) else Modifier).verticalScroll(rememberScrollState())) {
            if (rows.isEmpty() && entries.isNotEmpty()) {
                BasicText(ServerSwitchCopy.NO_MATCH, Modifier.padding(horizontal = side, vertical = spec.rowPad * 2).testTag("server-no-match"), style = Guga.song(spec.sub, color = colors.faint), maxLines = 1)
            }
            rows.forEachIndexed { i, e ->
                ServerRow(state, e, i, look, spec, serverHost(e.address) in ported)
                if (state.managing == e.key) ManageStrip(state, e, look, spec)
                Rule()
            }
        }

        if (state.lines != null && state.someHidden(entries)) {
            val prefs by rememberGugaStore().prefs.collectAsState()
            Box(Modifier.padding(horizontal = side)) {
                ManageRow(GuguIcon.Lock, PrivateCopy.SHOW_HIDDEN, spec, look, tag = "server-show-private") { PrivateGate.ask(prefs.appLock) }
            }
        }
        AddRow(state, look, spec)
    }
}

@Composable
private fun ServerRow(state: ServerListState, e: ServerEntry, index: Int, look: ServerListLook, spec: ServerLookSpec, withPort: Boolean) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val desktop = look == ServerListLook.Desktop
    val busy = state.busy == e.key
    Column(Modifier.fillMaxWidth().testTag(if (e.isCurrent) "server-row-current" else "server-row")) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spec.rowMin)
                .then(
                    if (desktop) {
                        Modifier.hover(hover)
                            .drawBehind { if (hover.over || press.focused || state.managing == e.key) drawRect(colors.ink.copy(alpha = 0.08f)) }
                            .deskFocusRing(press)
                            .onRightClick { state.manage(e) }
                    } else Modifier.pressGraphics(press),
                )
                .pressable(press, label = serverTitle(e), onLongClick = if (desktop) null else ({ state.manage(e) }), onClick = { state.pick(e) })
                .padding(horizontal = if (desktop) Guga.rem(1.6f) else 0.dp, vertical = spec.rowPad),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (look) {

                ServerListLook.Desktop -> Box(Modifier.width(Guga.rem(2.4f)), contentAlignment = Alignment.CenterStart) {

                    if (e.isCurrent && !state.otherSourceActive) ProofTick(true, size = Guga.rem(1.1f), box = false)
                    else if (index < 9) BasicText("${index + 1}", style = Guga.numeral(rsp(1.25f), colors.faint), maxLines = 1)
                }

                else -> RadioMark(e.isCurrent, Modifier.padding(end = spec.markGap))
            }
            ServerRowText(e, spec, Modifier.weight(1f), dim = busy, withPort = withPort)
        }
        val note = if (busy) "切换中…" else state.noteOf(e)
        if (note != null) {
            BasicText(
                note,
                Modifier.padding(start = if (desktop) Guga.rem(4f) else 9.dp + spec.markGap, bottom = spec.rowPad, end = if (desktop) Guga.rem(1.6f) else 0.dp).testTag(if (busy) "server-busy" else "server-note"),
                style = Guga.song(spec.sub, color = if (busy) colors.dim else colors.seal),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


@Composable
internal fun AddCode(state: ServerListState, e: ServerEntry, side: Dp, text: TextUnit) {
    val colors = Guga.colors
    var link by remember(e.key) { mutableStateOf<String?>(null) }
    LaunchedEffect(e.key) { link = state.addLink(e) }
    val code = link
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp).testTag("server-add-code")) {
        if (code != null) {
            if (runCatching { QrCode.encode(code) }.isSuccess) QrImage(code, Modifier.size(side))
            else BasicText("地址过长，无法生成添加码", style = Guga.song(text, color = colors.seal), maxLines = 2)
        }
        BasicText("用手机相机扫描，可添加此服务器。不含密码。", Modifier.padding(top = 10.dp), style = Guga.song(text, color = colors.dim), maxLines = 3)
    }
}


@Composable
private fun ManageStrip(state: ServerListState, e: ServerEntry, look: ServerListLook, spec: ServerLookSpec) {
    val colors = Guga.colors
    val desktop = look == ServerListLook.Desktop
    val inset = if (desktop) Guga.rem(4f) else 9.dp + spec.markGap
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = inset - (if (desktop) Guga.rem(1.2f) else 10.dp), end = if (desktop) Guga.rem(1.6f) else 0.dp, bottom = spec.rowPad)
            .drawBehind { drawLine(colors.spot, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 2.dp.toPx()) }
            .padding(start = if (desktop) Guga.rem(1.2f) else 10.dp)
            .testTag("server-manage"),
    ) {
        when (state.stage) {
            ManageStage.Menu -> {
                ManageRow(GuguIcon.Pencil, "编辑备注", spec, look, tag = "server-manage-rename") {
                    state.draft = e.note.orEmpty()
                    state.stage = ManageStage.Rename
                }
                state.lines?.let { l ->
                    ManageRow(GuguIcon.Globe, "线路", spec, look, hint = lineCountText(l.count), tag = "server-manage-lines") {
                        l.open(e.serverId)
                        state.stage = ManageStage.Lines
                    }
                }
                ManageRow(GuguIcon.MonitorSmartphone, "生成添加码", spec, look, tag = "server-manage-code") { state.stage = ManageStage.AddCode }
                ManageRow(GuguIcon.LogIn, "使用其他账号登录", spec, look, tag = "server-manage-login") { state.loginOther(e) }
                if (state.lines != null) {
                    val prefs by rememberGugaStore().prefs.collectAsState()
                    ManageRow(GuguIcon.Lock, if (Privacy.privateServer(e.serverId)) PrivateCopy.SHOW else PrivateCopy.HIDE, spec, look, tag = "server-manage-private") { state.togglePrivate(e, prefs.appLock) }
                }
                ManageRow(GuguIcon.Trash, "移除此服务器", spec, look, enabled = !e.isCurrent, danger = true, hint = if (e.isCurrent) ServerSwitchCopy.CURRENT_CANNOT_DELETE else null, tag = "server-manage-delete") {
                    state.stage = ManageStage.Delete
                }
            }
            ManageStage.Rename -> {
                BasicText("备注 · 留空则显示「${e.name}」", Modifier.padding(top = spec.rowPad * 0.6f), style = Guga.song(spec.sub, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                InputLine(state.draft, { state.draft = it }, e.name, Modifier.padding(top = spec.rowPad * 0.4f), tag = "server-note-input")
                ManageButtons(look, "保存", { state.saveNote(e) }, danger = false) { state.closeManage() }
            }
            ManageStage.AddCode -> {
                AddCode(state, e, if (desktop) Guga.rem(18f) else 200.dp, spec.sub)
                ManageRow(GuguIcon.ChevronLeft, "返回", spec, look, tag = "server-code-back") { state.stage = ManageStage.Menu }
            }
            ManageStage.Lines -> state.lines?.let { ServerLinesPanel(it, spec, look) { state.stage = ManageStage.Menu } }
            ManageStage.Delete -> {
                BasicText(ServerSwitchCopy.deleteTitle(), Modifier.padding(top = spec.rowPad * 0.6f), style = Guga.song(spec.title * 0.94f, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
                ManageButtons(look, "移除", { state.delete(e) }, danger = true) { state.closeManage() }
            }
        }
    }
}

@Composable
internal fun ManageRow(icon: GuguIcon, text: String, spec: ServerLookSpec, look: ServerListLook, enabled: Boolean = true, danger: Boolean = false, hint: String? = null, tag: String, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val desktop = look == ServerListLook.Desktop
    val ink = when {
        !enabled -> colors.faint
        danger -> colors.seal
        else -> colors.ink
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (desktop) Guga.rem(3.8f) else Guga.dimens.minTarget)
            .then(if (desktop) Modifier.hover(hover).drawBehind { if (enabled && (hover.over || press.focused)) drawRect(colors.ink.copy(alpha = 0.08f)) }.deskFocusRing(press) else Modifier.pressGraphics(press))
            .pressable(press, enabled = enabled, label = text, onClick = onClick)
            .padding(horizontal = if (desktop) Guga.rem(0.8f) else 0.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spec.markGap * 0.75f),
    ) {
        Icon(icon, ink, spec.icon)
        Column(Modifier.weight(1f)) {
            BasicText(text, style = Guga.song(spec.title * 0.9f, FontWeight.Bold, ink), maxLines = 1)
            if (hint != null) BasicText(hint, style = Guga.song(spec.sub * 0.92f, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
internal fun ManageButtons(look: ServerListLook, confirm: String, onConfirm: () -> Unit, danger: Boolean, onCancel: () -> Unit) {
    val colors = Guga.colors
    if (look == ServerListLook.Desktop) {
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(1.2f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f), Alignment.End)) {
            DeskButton("取消", onCancel, icon = null, small = true, outline = true)
            DeskButton(confirm, onConfirm, Modifier.testTag("server-manage-confirm"), icon = null, small = true, danger = danger)
        }
    } else {
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            TextLink(confirm, onConfirm, Modifier.testTag("server-manage-confirm"), color = if (danger) colors.seal else colors.ink)
            TextLink("取消", onCancel, color = colors.dim)
        }
    }
}

@Composable
private fun AddRow(state: ServerListState, look: ServerListLook, spec: ServerLookSpec) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val desktop = look == ServerListLook.Desktop
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (desktop) Guga.rem(4.4f) else 52.dp)
            .then(if (desktop) Modifier.hover(hover).drawBehind { if (hover.over || press.focused) drawRect(colors.ink.copy(alpha = 0.08f)) }.deskFocusRing(press) else Modifier.pressGraphics(press))
            .pressable(press, label = ServerSwitchCopy.ADD, onClick = { state.add() })
            .padding(horizontal = if (desktop) Guga.rem(1.6f) else 0.dp)
            .testTag("server-add"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(if (desktop) Guga.rem(2.4f) else 9.dp + spec.markGap), contentAlignment = Alignment.CenterStart) { Icon(GuguIcon.Plus, colors.ink, spec.icon * 0.9f) }
        BasicText(ServerSwitchCopy.ADD, style = Guga.song(spec.title * 0.94f, FontWeight.Bold), maxLines = 1)
    }
}


@Composable
fun currentServerTitle(switcher: ServerSwitcher = currentServerSwitcher()): String? {
    val entries by switcher.entries.collectAsState()
    entries.firstOrNull { it.isCurrent }?.let { return serverTitle(it) }
    val graph = LocalOptionalGraph.current ?: return null
    val session by graph.session.session.collectAsState()
    return session?.serverName?.takeIf { it.isNotBlank() }
}


@Composable
fun currentServerEntry(switcher: ServerSwitcher = currentServerSwitcher()): ServerEntry? {
    val entries by switcher.entries.collectAsState()
    return entries.firstOrNull { it.isCurrent }
}
