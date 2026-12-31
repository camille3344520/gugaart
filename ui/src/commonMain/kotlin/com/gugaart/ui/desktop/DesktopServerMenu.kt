package com.gugaart.ui.desktop

import com.gugaart.ui.lock.listedServers
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.components.Rule
import com.gugaart.ui.servers.PingState
import com.gugaart.ui.servers.ServerListLook
import com.gugaart.ui.servers.ServerListState
import com.gugaart.ui.servers.ServerSwitcherList
import com.gugaart.ui.servers.currentServerEntry
import com.gugaart.ui.servers.currentServerSwitcher
import com.gugaart.ui.servers.currentServerTitle
import com.gugaart.ui.servers.key
import com.gugaart.ui.servers.rememberServerListState
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlin.math.roundToInt


object DeskServerSpec {

    const val PILL_NAME_MAX = 16f


    const val MENU_W = 40f
    const val MENU_GAP = 0.8f
}









object DesktopServerMenu {
    var open: Boolean by mutableStateOf(false)


    internal var anchor: Rect? by mutableStateOf(null)


    internal var pendingIndex: Int? by mutableStateOf(null)


    internal var pendingKey: String? by mutableStateOf(null)


    internal var live: ServerListState? = null

    fun toggle() {
        open = !open
        if (!open) live?.closeManage()
    }

    fun close() {
        open = false
        live?.closeManage()
    }


    fun escape(): Boolean {
        if (!open) return false
        val s = live
        if (s?.managing != null) s.closeManage() else open = false
        return true
    }


    fun pickNth(n: Int): Boolean {
        if (!open || n !in 1..9) return false
        pendingIndex = n
        return true
    }


    fun switchTo(serverId: String, userId: String) {
        pendingKey = "$serverId/$userId"
    }


    fun switchToKey(key: String) {
        pendingKey = key
    }


    fun reset() {
        open = false
        pendingIndex = null
        pendingKey = null
        live = null
    }


    @Composable
    fun Pill(modifier: Modifier = Modifier) {
        val colors = Guga.colors
        val g = LocalGraph.current
        val switcher = currentServerSwitcher()
        val session by g.session.session.collectAsState()

        LaunchedEffect(switcher, session?.serverId, session?.userId) { switcher.refreshPings() }

        val tvbox = com.gugaart.ui.tvbox.TvBoxHub.active
        val name = tvbox?.name ?: currentServerTitle(switcher) ?: "服务器"
        val ping = if (tvbox != null) PingState.Unknown else currentServerEntry(switcher)?.ping ?: PingState.Unknown
        val press = rememberPressState()
        Row(
            modifier
                .fillMaxHeight()
                .onGloballyPositioned { anchor = it.boundsInRoot() }
                .deskFocusRing(press, inside = true)
                .glass(MaterialName.Bar, Guga.rem(2.2f), press)
                .pressable(press, label = "切换服务器，当前：$name") { toggle() }
                .padding(start = Guga.rem(1.4f), end = Guga.rem(1.3f))
                .testTag("desktop-server-pill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f)),
        ) {
            val dot = when (ping) {
                is PingState.Online -> colors.online
                PingState.Offline -> colors.ink.copy(alpha = 0.32f)
                else -> null
            }
            if (dot != null) androidx.compose.foundation.layout.Box(Modifier.size(Guga.rem(0.7f)).background(dot, CircleShape).testTag("desktop-server-pill-dot"))
            BasicText(name, Modifier.widthIn(max = Guga.rem(DeskServerSpec.PILL_NAME_MAX)), style = Guga.song(rsp(1.4f), FontWeight.SemiBold, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, colors.ink.copy(alpha = 0.7f), Guga.rem(1.2f))
        }
    }


    @Composable
    fun Host() {
        val colors = Guga.colors
        val density = LocalDensity.current
        val switcher = currentServerSwitcher()
        val state = rememberServerListState(switcher)
        live = state
        state.onClose = { close() }

        state.onPicked = { com.gugaart.ui.tvbox.TvBoxHub.setActive(null) }
        state.otherSourceActive = com.gugaart.ui.tvbox.TvBoxHub.active != null
        state.onProblem = { open = true }
        val entries by switcher.entries.collectAsState()

        LaunchedEffect(pendingKey) {
            val k = pendingKey ?: return@LaunchedEffect
            pendingKey = null
            switcher.entries.value.firstOrNull { it.key == k }?.let(state::pick)
        }

        LaunchedEffect(pendingIndex) {
            val n = pendingIndex ?: return@LaunchedEffect
            pendingIndex = null
            state.visible(switcher.entries.value).getOrNull(n - 1)?.let(state::pick)
        }
        if (!open) return
        var origin by androidx.compose.runtime.remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { origin = it.positionInRoot() }

                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (e.type == PointerEventType.Press && e.changes.none { it.isConsumed }) close()
                            e.changes.forEach { it.consume() }
                        }
                    }
                }
                .testTag("desktop-server-scrim"),
        ) {
            val a = anchor
            val w = with(density) { Guga.rem(DeskServerSpec.MENU_W).toPx() }
            val edge = with(density) { Guga.dimens.margin.toPx() }
            val maxW = constraints.maxWidth.toFloat()

            val x = ((a?.right ?: (maxW - edge)) - origin.x - w).coerceIn(edge.coerceAtMost(maxW - w), (maxW - edge - w).coerceAtLeast(0f))
            val y = (a?.bottom ?: 0f) - origin.y + with(density) { Guga.rem(DeskServerSpec.MENU_GAP).toPx() }
            val room = with(density) { (constraints.maxHeight - y).toDp() } - Guga.rem(2.4f)
            Column(
                Modifier
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .width(Guga.rem(DeskServerSpec.MENU_W))

                    .heightIn(max = room.coerceAtLeast(Guga.rem(30f)))
                    .background(slipColor())
                    .border(1.dp, colors.ink.copy(alpha = 0.7f))

                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
                    .testTag("desktop-server-menu"),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = Guga.rem(1.6f), end = Guga.rem(1.6f), top = Guga.rem(1.6f), bottom = Guga.rem(1.2f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
                    BasicText("切换服务器", Modifier.alignByBaseline(), style = Guga.song(rsp(2f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                    BasicText("SERVERS", Modifier.alignByBaseline(), style = Guga.numeral(rsp(1.1f), colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    BasicText("${entries.listedServers().size} 台", Modifier.alignByBaseline(), style = Guga.note(rsp(1.2f), colors.faint), maxLines = 1)
                }
                Rule()
                val searchH = if (entries.size > com.gugaart.ui.servers.SEARCH_FROM) Guga.rem(5f) else 0.dp
                ServerSwitcherList(
                    state,
                    ServerListLook.Desktop,
                    Modifier.padding(top = Guga.rem(0.6f)),
                    maxHeight = (room - Guga.rem(14f) - searchH - if (com.gugaart.tvbox.TvBoxFeature.enabled) Guga.rem(6f + 5f * com.gugaart.ui.tvbox.TvBoxHub.subs.size.coerceAtMost(4)) else 0.dp).coerceAtLeast(Guga.rem(12f)),
                )
                if (com.gugaart.tvbox.TvBoxFeature.enabled) {
                    Rule()
                    com.gugaart.ui.tvbox.TvBoxMenuSection(onDone = { close() }, Modifier.weight(1f, fill = false))

                }
                Rule()
                val mod = LocalDesktopHost.current.modifier
                BasicText(
                    "${DesktopCommand.Servers.hint(mod) ?: "Ctrl Shift S"} 开 / 关 · 1–9 切换 · 右键 编辑备注 / 移除",
                    Modifier.padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(1.1f)).testTag("desktop-server-hint"),
                    style = Guga.note(rsp(1.1f), colors.faint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
