package com.gugaart.ui.tv.system

import com.gugaart.ui.screens.me.Specials
import com.gugaart.ui.screens.me.RankBoard
import com.gugaart.ui.screens.me.RankBadge
import com.gugaart.ui.screens.me.countWatched
import com.gugaart.ui.screens.me.Ranks
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.favs.loadFavs
import com.gugaart.ui.screens.history.loadHistory
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvErrorView
import com.gugaart.ui.tv.TvGrid
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvPosterCard
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugugaga.core.FAVORITE_SORTS
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon


object TvMeSpec {
    val CARD_W = 400.dp
    const val COLUMNS = 5
    val WALL_X = 1920.dp - TvSpec.RIGHT - TvBrowseSpec.wallWidth(COLUMNS)
}


private const val TAB_YEAR = "tab-year"


private const val TAB_PRIVATE = "tab-private"


private const val TAB_ALBUMS = "tab-albums"


fun meFavorites(items: List<Title>): List<Title> = items.sortedBy {
    when (it.kind) {
        Kind.Movie, Kind.Series, Kind.BoxSet -> 0
        Kind.Episode -> 1
        else -> 2
    }
}





fun meEdge(from: String, dir: TvDir, wall: Boolean): String? = when {
    from == "wall" -> if (dir == TvDir.Left) "tabs" else TvGroups.STAY
    from != "tabs" -> null
    dir == TvDir.Left -> null
    dir == TvDir.Right && wall -> "wall"
    else -> TvGroups.STAY
}


fun meLine(t: Title, favorites: Boolean, played: Boolean = t.played): String {
    val ep = if (t.kind == Kind.Episode) t.episodeNo?.let { "第 $it 集" } else null
    val rest = when {
        t.kind == Kind.Person -> "人物"
        t.kind == Kind.BoxSet -> "合集"
        !favorites -> if (t.progress > 0f) t.pct?.let { "已看 $it%" } else if (played) "已看" else "未看"
        else -> t.year?.toString()
    }
    return listOfNotNull(ep, rest).joinToString(" · ")
}







@Composable
fun TvMe(today: Today, tab: String?) {
    val g = LocalGraph.current

    androidx.compose.runtime.LaunchedEffect(Unit) { com.gugaart.ui.screens.me.RankBoard.seen() }
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val groups = remember { TvGroups() }
    var favorites by remember { mutableStateOf(tab == "favorites") }
    val session by g.session.session.collectAsState()
    val history = rememberLoad("tv-history") { c -> loadHistory(c).map { it.title } }
    val favs = rememberLoad("tv-favs") { c -> loadFavs(c, FAVORITE_SORTS.first().key).items }

    val watched = rememberLoad("tv-watched", session?.userId) { c -> countWatched(c).total }
    LaunchedEffect(Unit) { chrome.spot = null }
    val load = if (favorites) favs else history
    val isFavorite: (Title) -> Boolean = { chrome.isFavorite(it) }
    val items = load.value.orEmpty().let { list -> if (favorites) meFavorites(list.filter(isFavorite)) else list }
    val failed = load.error.takeIf { load.value == null }
    groups.edge = { from, dir -> meEdge(from, dir, items.isNotEmpty() || failed != null) }

    val historyGrid = rememberLazyGridState()
    val favGrid = rememberLazyGridState()
    val stops = remember { arrayOfNulls<String>(2) }
    val side = if (favorites) 1 else 0
    val prefix = "me-$side-"

    val opened = remember { g.focus.keyPresses }
    val cur = groups.current
    LaunchedEffect(cur) {
        if (cur == "tab-history" && favorites) favorites = false
        if (cur == "tab-favorites" && !favorites) favorites = true
    }

    TvGroupsRoot(groups, Modifier.testTag(if (favorites) "tv-me-fav" else "tv-me")) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader(if (favorites) "收藏" else "记录", today = today, trailing = "${items.size} 条".takeIf { items.isNotEmpty() })
            Box(Modifier.fillMaxSize()) {

                Column(Modifier.padding(start = TvSpec.LEFT, top = TvBrowseSpec.WALL_TOP).width(TvMeSpec.CARD_W)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 22.dp).drawBehind { drawLine(colors.ink, Offset(0f, size.height + 22.dp.toPx()), Offset(size.width, size.height + 22.dp.toPx()), 2.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
                        if (LocalGugaPrefs.current.showMascot) Byline(120.dp, live = false)
                        Column(Modifier.padding(start = 22.dp)) {
                            BasicText("账号", style = Guga.song(46.sp, FontWeight.Black, letterSpacing = 0.14.em), maxLines = 1)
                            BasicText(session?.userName.orEmpty(), style = Guga.song(25.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(30.dp))
                    val rank = watched.value?.let { n -> listOf("称号" to (Ranks.of(Ranks.levelOf(n))?.let { "第 ${it.level} 级 · ${it.title}" } ?: "暂无"), "已看" to "$n 部", "特别称号" to "${RankBoard.owned.size} / ${Specials.COUNT}") }.orEmpty()

                    val hours = com.gugaart.ui.screens.me.rememberWatchStats()?.let { "观影时长" to "${it.hours} 小时" }
                    for ((k, v) in listOfNotNull(session?.serverName?.let { "服务器" to it }) + rank + listOfNotNull(hours)) {
                        Row(Modifier.fillMaxWidth().height(52.dp).drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
                            BasicText(k, Modifier.weight(1f), style = Guga.song(25.sp, color = colors.dim), maxLines = 1)

                            if (k == "称号") watched.value?.let { RankBadge(Ranks.levelOf(it), 44.dp, Modifier.padding(end = 10.dp)) }
                            BasicText(v, style = Guga.song(25.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.height(20.dp))

                    val secret = com.gugaart.ui.data.Privacy.any

                    val year = com.gugaart.ui.screens.me.rememberEntryYear()
                    TvGroup("tabs", listOfNotNull("tab-history", "tab-favorites", TAB_ALBUMS, TAB_PRIVATE.takeIf { secret }, TAB_YEAR.takeIf { year != null }), horizontal = false, default = if (favorites) "tab-favorites" else "tab-history")
                    for ((key, label, icon) in listOfNotNull(Triple("tab-history", "记录", GuguIcon.History), Triple("tab-favorites", "收藏", GuguIcon.Heart), Triple(TAB_ALBUMS, com.gugaart.ui.screens.albums.AlbumCopy.TITLE, GuguIcon.FolderOpen), Triple(TAB_PRIVATE, com.gugaart.ui.lock.PrivateSettingsCopy.TITLE, GuguIcon.Lock).takeIf { secret }, year?.let { Triple(TAB_YEAR, com.gugaart.ui.screens.me.yearEntryLabel(it), GuguIcon.CalendarDays) })) {
                        val apart = key == TAB_PRIVATE || key == TAB_ALBUMS || key == TAB_YEAR
                        val on = !apart && (key == "tab-favorites") == favorites
                        val count = if (key == TAB_ALBUMS) com.gugaart.ui.data.Albums.all().size.takeIf { it > 0 } else if (apart) null else if (key == "tab-favorites") favs.value?.count(isFavorite) else history.value?.size
                        TvBlockFocus(key, { if (apart) g.nav.navigate(com.gugugaga.app.nav.Route.History(if (key == TAB_YEAR) com.gugaart.ui.screens.me.YEAR_TAB else if (key == TAB_ALBUMS) com.gugaart.ui.screens.albums.ALBUMS_TAB else com.gugaart.ui.lock.PRIVATE_TAB)) else groups.enter("wall", g.focus) }, Modifier.focusProperties { canFocus = on || g.focus.keyPresses != opened }.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, label = label) { focused ->
                            val ink = if (focused) colors.onInk else if (on) colors.spot else colors.ink
                            Row(Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, ink, 30.dp)
                                BasicText(label, Modifier.padding(start = 20.dp).weight(1f), style = Guga.song(28.sp, FontWeight.Bold, ink), maxLines = 1)
                                if (count != null) BasicText("$count", style = Guga.numeral(28.sp, ink), maxLines = 1)
                            }
                        }
                    }
                }

                when {
                    failed != null -> TvErrorView("tv-me-error", failed, load::retry, Modifier.padding(start = TvMeSpec.WALL_X - TvSpec.LEFT, top = TvBrowseSpec.WALL_TOP), group = "wall", default = true)
                    load.value == null -> Unit
                    items.isEmpty() -> Row(Modifier.padding(start = TvMeSpec.WALL_X, top = 180.dp, end = TvSpec.RIGHT).testTag("tv-me-empty"), verticalAlignment = Alignment.CenterVertically) {
                        if (LocalGugaPrefs.current.showMascot) MascotPose("G10", 150.dp, label = "捧白纸")
                        Column(Modifier.padding(start = 26.dp)) {
                            BasicText(if (favorites) "暂无收藏" else "暂无观看记录", style = Guga.song(38.sp, FontWeight.Black), maxLines = 1)
                        }
                    }
                    else -> {
                        val stop = stops[side]?.takeIf { k -> items.any { prefix + it.id == k } } ?: (prefix + items.first().id)
                        TvGroup("wall", listOf(stop), default = stop)
                        TvGrid(
                            items, TvMeSpec.COLUMNS, prefix, tag = "tv-me-wall", state = if (favorites) favGrid else historyGrid, wall = side,
                            start = TvMeSpec.WALL_X, onStart = { groups.enter("tabs", g.focus) },
                        ) { i, t ->
                            TvPosterCard(
                                t,
                                { if (t.kind == Kind.Episode || (t.kind == Kind.Movie && t.progress > 0f)) g.play(t.id, t.positionSec?.times(1000)) else g.open(t.id) },
                                key = prefix + t.id,
                                name = AnnotatedString(t.displayName),
                                sub = meLine(t, favorites, chrome.isPlayed(t.id, t.played)),
                                progress = t.progress,
                                onLongClick = { TvLongPressMenu.open(t) },
                                onFocus = { stops[side] = prefix + t.id },
                                default = i == 0,
                            )
                        }
                    }
                }
            }
        }
    }
}
