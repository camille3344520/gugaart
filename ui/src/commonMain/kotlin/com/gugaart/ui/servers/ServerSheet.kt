package com.gugaart.ui.servers

import com.gugaart.ui.lock.listedServers
import com.gugaart.ui.components.SheetSpec
import com.gugaart.ui.presswork.columnMelt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState





object ServerSheet {
    var open: Boolean by mutableStateOf(false)

    fun show() {
        open = true
    }

    fun close() {
        open = false
    }

    @Composable
    fun Host() {
        if (!open) return
        val switcher = currentServerSwitcher()
        val state = rememberServerListState(switcher)
        state.onClose = { open = false }

        state.onPicked = { com.gugaart.ui.tvbox.TvBoxHub.setActive(null) }
        state.otherSourceActive = com.gugaart.ui.tvbox.TvBoxHub.active != null
        val entries by switcher.entries.collectAsState()

        SheetHost({ if (state.managing != null) state.closeManage() else open = false }, tag = "server-sheet", bottom = true) {
            SlipHeader("服务器", "SERVERS", trailing = "${entries.listedServers().size} 台")
            val list = rememberScrollState()
            Column(Modifier.heightIn(max = 580.dp).columnMelt(list, SheetSpec.SLIP).verticalScroll(list)) {
                BasicText("切换服务器", Modifier.padding(top = 14.dp, bottom = 6.dp), style = Guga.song(Guga.type.section, FontWeight.Black, letterSpacing = 0.04.em), maxLines = 1)

                ServerSwitcherList(state, ServerListLook.Phone, maxHeight = if (com.gugaart.tvbox.TvBoxFeature.enabled && com.gugaart.ui.tvbox.TvBoxHub.subs.isNotEmpty()) 240.dp else 360.dp)

                if (com.gugaart.tvbox.TvBoxFeature.enabled) com.gugaart.ui.tvbox.TvBoxPhoneSubs(onEnter = { open = false })
            }
        }
    }
}







@Composable
fun MastheadServerLine(modifier: Modifier = Modifier) {
    val name = currentServerTitle() ?: return
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        modifier
            .layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val h = SERVER_LINE_TEXT.roundToPx()
                layout(p.width, h) { p.place(0, (h - p.height) / 2) }
            }
            .height(Guga.dimens.minTarget)
            .pressGraphics(press)
            .pressable(press, label = "切换服务器，当前：$name") { ServerSheet.show() }
            .testTag("masthead-server"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            name,
            Modifier.widthIn(max = 200.dp),
            style = Guga.song(Guga.type.kicker, FontWeight.Normal, colors.dim, letterSpacing = 0.14.em),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(GuguIcon.ChevronDown, colors.dim, 9.dp, Modifier.padding(start = 4.dp))
    }
}


val SERVER_LINE_TEXT = 22.dp


val SERVER_LINE_TOUCH_EXTRA: androidx.compose.ui.unit.Dp @Composable get() = (Guga.dimens.minTarget - SERVER_LINE_TEXT) / 2
