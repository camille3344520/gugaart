package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.Today
import com.gugaart.ui.components.StateView
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.resetToHome
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.theme.LocalWindowDp






internal const val FAVORITES_EMPTY = "暂无收藏"
internal const val FAVORITES_HINT = "在详情页收藏的影片显示在此处"


internal fun favoriteNote(f: TvBoxFavorite): String? {
    val w = TvBoxRef.parse(f.item)?.let(TvBoxHistory::of)
    return if (w != null) tvboxSeenWords(w) else f.year?.toString()
}


internal fun openFavorite(g: AppGraph, f: TvBoxFavorite) {
    TvBoxRef.parse(f.item)?.let { TvBoxDetails.rememberName(it, f.name) }
    g.nav.navigate(Route.Item(f.item))
}

@Composable
fun TvBoxTvFavorites(today: Today) {
    val g = LocalGraph.current
    val wide = LocalWideNav.current
    val kept = TvBoxFavorites.entries
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-favorites")) {
        TvPageHeader("收藏", "FAVORITES", today, trailing = "${kept.size} 部".takeIf { kept.isNotEmpty() })
        if (kept.isEmpty()) {
            TvStateView("tvbox-favorites-empty", "捧白纸", FAVORITES_EMPTY, FAVORITES_HINT, action = "返回首页", onAction = {
                wide.tab = WideTab.Home
                resetToHome(g)
            })
        } else {
            val seen = TvBoxHistory.entries
            TvBoxWall(remember(kept) { kept.map { it.asTitle() } }, remember(kept, seen) { kept.associate { it.item to favoriteNote(it) } }, onNearEnd = {}, keys = "kept-")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxPhoneFavorites() {
    val g = LocalGraph.current
    val kept = TvBoxFavorites.entries
    TitlePage("收藏 · FAVORITES", "收藏", onBack = { g.nav.backOrHome() }, barTitle = "收藏", tag = "tvbox-phone-favorites") {
        if (kept.isEmpty()) {
            StateView("tvbox-favorites-empty", "捧白纸", FAVORITES_EMPTY, FAVORITES_HINT, action = "返回首页", onAction = { g.nav.reset(Route.Home) })
        } else {
            val cardW = ((LocalWindowDp.current.width - Guga.dimens.margin * 2 - 24.dp) / 3) - 0.5.dp
            FlowRow(Modifier.padding(horizontal = Guga.dimens.margin).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                for (f in kept) PhonePoster(f.name, f.pic, favoriteNote(f), cardW, item = f.item) { openFavorite(g, f) }
            }
        }
    }
}
