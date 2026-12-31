package com.gugaart.ui.screens.settings

import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.OnOff
import com.gugaart.ui.components.OutlineTag
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SettingGroup
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.components.ValueChevron
import com.gugaart.ui.data.OtherServersPrefs
import com.gugaart.ui.servers.ServerEntry
import com.gugaart.ui.servers.currentOtherServersPrefs
import com.gugaart.ui.servers.currentServerSwitcher
import com.gugaart.ui.servers.serverHost
import com.gugaart.ui.servers.serverTitle
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState








object OtherServersCopy {
    const val GROUP = "多台服务器"
    const val TOGGLE = "跨服务器查找片源"
    const val TOGGLE_NOTE = "显示其他服务器上的同一影片"
    const val LIST = "参与的服务器"
    const val LIST_OFF = "未开启"
    const val CURRENT = "当前服务器"


    fun summary(others: List<ServerEntry>, prefs: OtherServersPrefs): String {
        val n = others.count { included(it, prefs) }
        return if (n == others.size) "全部 ${others.size} 台" else "$n / ${others.size} 台"
    }


    fun included(e: ServerEntry, prefs: OtherServersPrefs): Boolean = prefs.servers?.contains(e.serverId) ?: true
}


@Composable
internal fun OtherServersGroup(startOpen: Boolean = false) {
    val switcher = currentServerSwitcher()
    val store = currentOtherServersPrefs(switcher)
    val prefs by store.prefs.collectAsState()
    val entries by switcher.entries.collectAsState()

    val servers = remember(entries) { entries.distinctBy { it.serverId } }

    SettingGroup(OtherServersCopy.GROUP, "SERVERS")
    SettingRow(OtherServersCopy.TOGGLE, note = OtherServersCopy.TOGGLE_NOTE, tag = "set-otherServers") { OnOff(prefs.enabled, { store.setEnabled(it) }) }
    if (servers.size < 2) return

    val others = servers.filterNot { it.isCurrent || com.gugaart.ui.data.Privacy.privateServer(it.serverId) }

    var open by remember { mutableStateOf(startOpen || servers.size <= 6) }
    Column {
        SettingRow(
            OtherServersCopy.LIST,
            note = if (prefs.enabled) null else OtherServersCopy.LIST_OFF,
            tag = "set-otherServers-list",
            onClick = { open = !open },
        ) { ValueChevron(OtherServersCopy.summary(others, prefs), open) }
        AnimatedVisibility(open, enter = unfoldIn(), exit = unfoldOut()) {
            ServerChecklist(servers, prefs, enabled = prefs.enabled) { e, on -> store.setIncluded(e.serverId, on) }
        }
    }
}


@Composable
private fun ServerChecklist(servers: List<ServerEntry>, prefs: OtherServersPrefs, enabled: Boolean, onToggle: (ServerEntry, Boolean) -> Unit) {
    val colors = Guga.colors
    val type = Guga.type
    val ported = com.gugaart.ui.servers.hostsNeedingPort(servers)
    Column(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f)
            .drawBehind { drawLine(colors.seal, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 2.dp.toPx()) }
            .padding(start = 20.dp)
            .testTag("other-servers-checklist"),
    ) {
        for (e in servers) {
            val current = e.isCurrent
            val on = current || OtherServersCopy.included(e, prefs)
            val press = rememberPressState()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    .then(if (!current && enabled) Modifier.pressGraphics(press).pressable(press, label = serverTitle(e), onClick = { onToggle(e, !on) }) else Modifier)
                    .padding(vertical = 8.dp)
                    .testTag(if (current) "other-server-current" else if (on) "other-server-on" else "other-server-off"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioMark(on, Modifier.alpha(if (current) 0.45f else 1f))
                Column(Modifier.weight(1f).padding(start = 18.dp, end = 10.dp).alpha(if (current) 0.45f else 1f)) {
                    BasicText(serverTitle(e), style = Guga.song(type.row, if (on) FontWeight.Bold else FontWeight.Normal, if (on) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(if (serverHost(e.address) in ported) com.gugaart.ui.servers.serverHostPort(e.address) else serverHost(e.address), Modifier.padding(top = 2.dp), style = Guga.song(type.caption, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (current) OutlineTag(OtherServersCopy.CURRENT, type.kicker, 1.dp, colors.dim)
            }
            Rule()
        }
    }
}
