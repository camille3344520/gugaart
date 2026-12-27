package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.Today
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvSpec
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon



@Composable
fun TvBoxTvMe(today: Today) {
    val g = LocalGraph.current
    val seen = TvBoxHistory.entries
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-me")) {
        TvPageHeader("观看记录", "WATCHED", today, trailing = "${seen.size} 部")
        Row(Modifier.padding(start = TvSpec.LEFT, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
            TvButton("设置", { g.nav.navigate(Route.Settings()) }, key = "me-settings", icon = GuguIcon.SlidersHorizontal, default = seen.isEmpty())
            TvButton("登录 Emby 服务器", { TvBoxHub.setActive(null); g.nav.reset(Route.Home) }, key = "me-emby")
        }
        if (seen.isNotEmpty()) TvBoxWall(seen.map { it.asTitle() }, seen.associate { it.item to tvboxSeenWords(it) }, onNearEnd = {}, keys = "seen-")
    }
}
