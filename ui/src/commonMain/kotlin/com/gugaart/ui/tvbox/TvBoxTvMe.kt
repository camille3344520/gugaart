package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.Today
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvMenuAction
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.tv
import com.gugaart.ui.tv.tvRescueFocus
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.launch



private const val SEEN = "seen-"
private const val ME_FIRST = "me-settings"


@Composable
fun TvBoxTvMe(today: Today) {
    val g = LocalGraph.current
    val tv = LocalWideNav.current.tv
    val scope = rememberCoroutineScope()
    val seen = TvBoxHistory.entries
    var clearing by remember { mutableStateOf(false) }
    TvBack(clearing) { clearing = false }
    fun focus(key: String) {
        scope.launch {
            repeat(20) {
                if (g.focus.request(key)) return@launch
                withFrameNanos { }
            }
            tvRescueFocus(g, tv)
        }
    }

    fun forget(item: String) {
        val i = seen.indexOfFirst { it.item == item }
        val next = seen.getOrNull(i + 1) ?: seen.getOrNull(i - 1)
        TvBoxHistory.remove(item)
        focus(if (next != null) SEEN + next.item else ME_FIRST)
    }
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-me")) {
        TvPageHeader("观看记录", "WATCHED", today, trailing = "${seen.size} 部")
        Row(Modifier.padding(start = TvSpec.LEFT, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
            TvButton("设置", { g.nav.navigate(Route.Settings()) }, key = ME_FIRST, icon = GuguIcon.SlidersHorizontal, default = seen.isEmpty())
            TvButton("登录媒体服务器", { TvBoxHub.setActive(null); g.nav.reset(Route.Home) }, key = "me-emby")
            if (seen.isNotEmpty()) TvButton(if (clearing) "确认清空" else "清空记录", {
                if (clearing) {
                    TvBoxHistory.removeAll()
                    focus(ME_FIRST)
                }
                clearing = !clearing
            }, Modifier.onFocusChanged { if (!it.hasFocus) clearing = false }, key = "me-clear", icon = GuguIcon.Trash)
        }
        if (seen.isEmpty()) TvStateView("tvbox-me-empty", "摊手", "暂无观看记录", null)
        else TvBoxWall(seen.map { it.asTitle() }, seen.associate { it.item to tvboxSeenWords(it) }, onNearEnd = {}, keys = SEEN, onLong = { t ->
            TvLongPressMenu.openOnly(t, listOf(
                TvMenuAction("detail", "查看详情", GuguIcon.Info) { g.nav.navigate(Route.Item(t.id)) },
                TvMenuAction("forget", FORGET_SEEN, GuguIcon.X) { forget(t.id) },
            ))
        })
    }
}
