package com.gugaart.ui.tv.system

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
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.data.Albums
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.albums.AlbumCopy
import com.gugaart.ui.screens.albums.albumIdOf
import com.gugaart.ui.screens.albums.albumShelf
import com.gugaart.ui.screens.albums.currentAlbumAccount
import com.gugaart.ui.screens.albums.rememberAlbumTitles
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvGrid
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvMenuAction
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvPosterCard
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugaart.ui.tv.tv
import com.gugaart.ui.tv.tvRescueFocus
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val NEW = "album-new"
private const val DELETE = "album-delete"
private const val ROW = "album-row-"





@Composable
fun TvAlbumsScreen(tab: String, today: Today) {
    val g = LocalGraph.current
    val tv = LocalWideNav.current.tv
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val groups = remember { TvGroups() }
    LaunchedEffect(Unit) { chrome.spot = null }
    val albums = Albums.all()
    val account = currentAlbumAccount()
    var picked by remember { mutableStateOf(albumIdOf(tab)) }
    val shown = albums.firstOrNull { it.id == picked } ?: albums.firstOrNull()
    val ids = remember(shown, account) { shown?.items.orEmpty().filter { it.account == account }.map { it.id } }
    val titles = rememberAlbumTitles(ids)
    val shelf = shown?.let { albumShelf(it.items, account, titles?.keys, Privacy.any) }
    val items = shelf?.mine.orEmpty().mapNotNull { titles?.get(it.id) }
    val opened = remember { g.focus.keyPresses }

    var asking by remember(shown?.id) { mutableStateOf(false) }
    LaunchedEffect(groups.current) { groups.current?.let { k -> if (k.startsWith(ROW)) picked = k.removePrefix(ROW) } }
    groups.edge = { from, dir -> meEdge(from, dir, items.isNotEmpty()) }
    val keys = albums.map { ROW + it.id } + listOfNotNull(NEW.takeIf { albums.size < Albums.MAX_ALBUMS }, DELETE.takeIf { shown != null })
    val home = shown?.let { ROW + it.id } ?: NEW
    val rescue: () -> Unit = { g.scope.launch { delay(120); tvRescueFocus(g, tv) } }

    TvGroupsRoot(groups, Modifier.testTag("tv-albums")) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader(shown?.name ?: AlbumCopy.TITLE, "ALBUMS", today = today, trailing = shelf?.let { "${it.size} 部" })
            Box(Modifier.fillMaxSize()) {
                TvGroup("tabs", keys, horizontal = false, default = home)
                TvScrollColumn(Modifier.padding(start = TvSpec.LEFT, bottom = TvSpec.BOTTOM).width(TvMeSpec.CARD_W)) {
                    Spacer(Modifier.height(TvBrowseSpec.WALL_TOP))
                    @Composable
                    fun line(key: String, label: String, icon: GuguIcon, count: Int?, on: Boolean, onClick: () -> Unit) {
                        TvBlockFocus(
                            key, onClick,

                            Modifier.focusProperties { canFocus = key == home || g.focus.keyPresses != opened }.fillMaxWidth()
                                .drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
                            label = label,

                            default = key == home,
                        ) { focused ->
                            val ink = if (focused) colors.onInk else if (on) colors.spot else colors.ink
                            Row(Modifier.fillMaxWidth().height(76.dp).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, ink, 30.dp)
                                BasicText(label, Modifier.padding(start = 20.dp).weight(1f), style = Guga.song(28.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (count != null) BasicText("$count", Modifier.padding(start = 12.dp), style = Guga.numeral(28.sp, ink), maxLines = 1)
                            }
                        }
                    }
                    for (a in albums) {
                        line(ROW + a.id, a.name, GuguIcon.FolderOpen, a.items.size, a.id == shown?.id) {
                            picked = a.id
                            if (items.isNotEmpty() && a.id == shown?.id) groups.enter("wall", g.focus)
                        }
                    }
                    if (albums.size < Albums.MAX_ALBUMS) line(NEW, AlbumCopy.NEW, GuguIcon.Plus, null, false) { Albums.create("")?.let { picked = it.id } }
                    if (shown != null) line(DELETE, if (asking) "确认删除「${shown.name}」" else AlbumCopy.DELETE, GuguIcon.Trash, null, false) {
                        if (!asking) asking = true else {
                            Albums.delete(shown.id)
                            picked = null
                            rescue()
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    BasicText(AlbumCopy.LOCAL, style = Guga.song(20.sp, color = colors.dim), maxLines = 2)
                }
                when {
                    shown == null || items.isEmpty() && (ids.isEmpty() || titles != null) -> Box(Modifier.padding(start = TvMeSpec.WALL_X - TvSpec.LEFT, top = TvBrowseSpec.WALL_TOP)) {
                        TvStateView("tv-albums-empty", "捧白纸", if (shown == null) AlbumCopy.EMPTY else AlbumCopy.EMPTY_ALBUM, AlbumCopy.EMPTY_LINE, default = false)
                    }
                    items.isEmpty() -> Unit
                    else -> androidx.compose.runtime.key(shown.id) {
                        val prefix = "album-${shown.id}-"
                        val stops = remember { mutableStateOf(prefix + items.first().id) }
                        val stop = stops.value.takeIf { k -> items.any { prefix + it.id == k } } ?: (prefix + items.first().id)
                        TvGroup("wall", listOf(stop), default = stop)
                        val shownKeys = shelf!!.mine.map { it.key }
                        TvGrid(
                            items, TvMeSpec.COLUMNS, prefix, tag = "tv-albums-wall", state = rememberLazyGridState(),
                            start = TvMeSpec.WALL_X, onStart = { groups.enter("tabs", g.focus) },
                        ) { i, t ->
                            val key = "$account|${t.id}"
                            val at = shownKeys.indexOf(key)
                            TvPosterCard(
                                t,
                                { if (t.kind == Kind.Movie && t.progress > 0f) g.play(t.id, t.positionSec?.times(1000)) else g.open(t.id) },
                                key = prefix + t.id,
                                name = AnnotatedString(t.displayName),
                                sub = listOfNotNull(if (t.kind == Kind.Series) "剧集" else "电影", t.year?.toString()).joinToString(" · "),
                                progress = t.progress,
                                onLongClick = {
                                    TvLongPressMenu.open(
                                        t,
                                        listOfNotNull(
                                            TvMenuAction("album-out", "移出专辑", GuguIcon.X) {

                                                val next = (items.getOrNull(i + 1) ?: items.getOrNull(i - 1))?.id
                                                Albums.remove(shown.id, key)
                                                g.scope.launch {
                                                    delay(120)
                                                    if (next == null || !g.focus.request(prefix + next)) tvRescueFocus(g, tv)
                                                }
                                            },
                                            TvMenuAction("album-left", "往前移", GuguIcon.ChevronUp, stay = true) { Albums.move(shown.id, key, -1, shownKeys) }.takeIf { at > 0 },
                                            TvMenuAction("album-right", "往后移", GuguIcon.ChevronDown, stay = true) { Albums.move(shown.id, key, 1, shownKeys) }.takeIf { at >= 0 && at < shownKeys.lastIndex },
                                        ),
                                    )
                                },
                                onFocus = { stops.value = prefix + t.id },
                            )
                        }
                    }
                }
            }
        }
    }
}
