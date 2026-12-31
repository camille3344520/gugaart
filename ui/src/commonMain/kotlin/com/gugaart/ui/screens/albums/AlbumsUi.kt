package com.gugaart.ui.screens.albums

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.MenuRow
import com.gugaart.ui.components.MoveKeys
import com.gugaart.ui.components.PosterCard
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.Album
import com.gugaart.ui.data.AlbumItem
import com.gugaart.ui.data.Albums
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.RemoteBrowse
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.desktop.DeskPageHead
import com.gugaart.ui.desktop.DesktopContextMenu
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.onRightClick
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.screens.home.HOME_FIELDS
import com.gugaart.ui.screens.open
import com.gugaart.ui.search.SearchIndexStore
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.UiMode






const val ALBUMS_TAB = "albums"
private const val ONE_ALBUM = "albums:"

fun albumTab(id: String): String = ONE_ALBUM + id
fun isAlbumsTab(tab: String?): Boolean = tab == ALBUMS_TAB || tab?.startsWith(ONE_ALBUM) == true
fun albumIdOf(tab: String?): String? = tab?.takeIf { it.startsWith(ONE_ALBUM) }?.removePrefix(ONE_ALBUM)

object AlbumCopy {
    const val TITLE = "专辑"
    const val ADD = "加入专辑…"
    const val NEW = "新建专辑"
    const val EMPTY = "暂无专辑"
    const val EMPTY_LINE = "在影片的菜单里选择「加入专辑」"
    const val EMPTY_ALBUM = "专辑里还没有影片"
    const val LOCAL = "专辑只保存在这台设备上。"
    const val FULL = "这个专辑已经满了（${Albums.MAX_ITEMS} 部）"
    const val TOO_MANY = "最多 ${Albums.MAX_ALBUMS} 个专辑"
    const val ELSEWHERE = "来自其他服务器"
    const val MISSING = "服务器上找不到"
    const val DELETE = "删除专辑"
    const val DELETE_ASK = "确定删除这个专辑？只删除专辑，不删除影片。"
}


class AlbumShelf(val mine: List<AlbumItem>, val missing: List<AlbumItem>, val other: List<AlbumItem>) {
    val size: Int get() = mine.size + missing.size + other.size
}





fun albumShelf(items: List<AlbumItem>, account: String, found: Set<String>?, hidePrivate: Boolean): AlbumShelf {
    val (mine, other) = items.partition { it.account == account }
    val shown = when {
        found != null -> mine.filter { it.id in found }
        hidePrivate -> emptyList()
        else -> mine
    }
    return AlbumShelf(
        mine = shown,
        missing = if (hidePrivate || found == null) emptyList() else mine.filter { it.id !in found },
        other = if (hidePrivate) emptyList() else other,
    )
}


private const val IDS_PER_REQUEST = 60


@Composable
fun rememberAlbumTitles(ids: List<String>): Map<String, Title>? =
    rememberLoad("albums", ids, Privacy.stamp()) { c ->
        ids.chunked(IDS_PER_REQUEST).flatMap { part -> c.publicOnly(c.getItemsByIds(part, HOME_FIELDS)) }.associate { it.id to c.titleOf(it) }
    }.value

@Composable
fun currentAlbumAccount(): String {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    return (RemoteBrowse.contentClient(g) ?: session?.client)?.let(SearchIndexStore::accountOf).orEmpty()
}


@Composable
fun AlbumNameField(initial: String, confirm: String, onCancel: () -> Unit, onDone: (String) -> Unit) {
    val colors = Guga.colors
    val size = Guga.type.row
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).border(1.dp, colors.dim).padding(horizontal = 12.dp, vertical = 10.dp)) {
            BasicTextField(
                value,
                { if (it.text.length <= Albums.NAME_MAX) value = it },
                Modifier.fillMaxWidth().testTag("album-name").typingTarget(),
                textStyle = Guga.song(size, FontWeight.Bold),
                singleLine = true,
                cursorBrush = SolidColor(colors.spot),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone(value.text) }),
            )
        }
        TextLink(confirm, { onDone(value.text) }, Modifier.padding(start = 14.dp).testTag("album-name-ok"))
        TextLink("取消", onCancel, Modifier.padding(start = 14.dp), color = colors.dim)
    }
}


@Composable
fun AlbumPicker(item: AlbumItem, onDone: () -> Unit) {
    val colors = Guga.colors
    val albums = Albums.all()
    var naming by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().testTag("album-picker")) {
        if (naming) {
            AlbumNameField(Albums.defaultName(albums), "创建", { naming = false }) { name ->
                val made = Albums.create(name)
                if (made == null) note = AlbumCopy.TOO_MANY else Albums.add(made.id, item)
                naming = false
            }
        } else {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                albums.forEachIndexed { i, a ->
                    val inside = a.has(item)
                    MenuRow(a.name, {
                        note = null
                        if (inside) Albums.remove(a.id, item.key) else if (!Albums.add(a.id, item)) note = AlbumCopy.FULL
                    }, Modifier.testTag("album-pick-$i"), icon = if (inside) GuguIcon.Check else GuguIcon.Plus, trailing = "${a.items.size} 部")
                }
            }
            MenuRow("${AlbumCopy.NEW}…", { if (albums.size >= Albums.MAX_ALBUMS) note = AlbumCopy.TOO_MANY else naming = true }, Modifier.testTag("album-pick-new"), icon = GuguIcon.FolderOpen)
            MenuRow("完成", onDone, Modifier.testTag("album-pick-done"), icon = GuguIcon.X)
        }
        note?.let { BasicText(it, Modifier.padding(top = 10.dp), style = Guga.note(Guga.type.caption, colors.ink), maxLines = 2) }
    }
}


@Composable
fun AlbumsPage(tab: String) {
    val g = LocalGraph.current
    val id = albumIdOf(tab)
    val album = id?.let(Albums::byId)
    val title = album?.name ?: AlbumCopy.TITLE
    val body: @Composable () -> Unit = { if (id == null) AlbumList() else if (album != null) OneAlbum(album) else StateView("state-album-gone", "捧白纸", AlbumCopy.EMPTY, null) }
    if (Guga.uiMode == UiMode.Desktop) DesktopPage(Modifier.testTag("albums-page")) {
        DeskPageHead(title)
        body()
    } else TitlePage("我的 · ALBUMS", title, onBack = { g.nav.backOrHome() }, barTitle = title, tag = "albums-page") {
        body()
        Spacer(Modifier.height(60.dp))
    }
}


@Composable
private fun AlbumList() {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val albums = Albums.all()
    val account = currentAlbumAccount()
    var naming by remember { mutableStateOf(false) }
    val ids = remember(albums, account) { albums.flatMap { a -> a.items.filter { it.account == account }.map { it.id } }.distinct() }
    val titles = rememberAlbumTitles(ids)
    Column(Modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin)) {
        if (naming) AlbumNameField(Albums.defaultName(albums), "创建", { naming = false }) { name ->
            naming = false
            Albums.create(name)?.let { g.nav.navigate(Route.History(albumTab(it.id))) }
        } else if (albums.size < Albums.MAX_ALBUMS) {
            TextLink(AlbumCopy.NEW, { naming = true }, Modifier.padding(vertical = 14.dp).testTag("album-new"), icon = GuguIcon.Plus)
        }
        Rule()
        if (albums.isEmpty()) StateView("state-albums-empty", "捧白纸", AlbumCopy.EMPTY, AlbumCopy.EMPTY_LINE)
        albums.forEachIndexed { i, a ->
            val shelf = albumShelf(a.items, account, titles?.keys, Privacy.any)
            val press = rememberPressState()
            Row(
                Modifier.fillMaxWidth().pressGraphics(press).pressable(press, label = a.name) { g.nav.navigate(Route.History(albumTab(a.id))) }.padding(vertical = 14.dp).testTag("album-row-$i"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val pictures = shelf.mine.mapNotNull { titles?.get(it.id) }.take(4)
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (n in 0 until 4) {
                        val t = pictures.getOrNull(n)
                        Box(Modifier.width(40.dp).aspectRatio(2f / 3f).border(1.dp, colors.line)) {
                            if (t != null) CoverImage(t.art.poster, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                        }
                    }
                }
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    BasicText(a.name, style = Guga.song(type.row, FontWeight.Black), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    BasicText("${shelf.size} 部", Modifier.padding(top = 4.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 1)
                }
            }
            Rule()
        }
        BasicText(AlbumCopy.LOCAL, Modifier.padding(top = 18.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 2)
    }
}


@Composable
private fun OneAlbum(album: Album) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val account = currentAlbumAccount()
    val ids = remember(album.items, account) { album.items.filter { it.account == account }.map { it.id } }
    val titles = rememberAlbumTitles(ids)
    val shelf = albumShelf(album.items, account, titles?.keys, Privacy.any)
    var editing by remember(album.id) { mutableStateOf(false) }
    var renaming by remember(album.id) { mutableStateOf(false) }
    var deleting by remember(album.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("${shelf.size} 部", Modifier.weight(1f), style = Guga.song(type.row, color = colors.dim), maxLines = 1)
            if (album.items.isNotEmpty()) TextLink(if (editing) "完成" else "编辑", { editing = !editing }, Modifier.padding(start = 18.dp).testTag("album-edit"))
            TextLink("改名", { renaming = true; deleting = false }, Modifier.padding(start = 18.dp).testTag("album-rename"))
            TextLink(AlbumCopy.DELETE, { deleting = true; renaming = false }, Modifier.padding(start = 18.dp).testTag("album-delete"), color = colors.dim)
        }
        Rule()
        if (renaming) AlbumNameField(album.name, "保存", { renaming = false }) { Albums.rename(album.id, it); renaming = false }
        if (deleting) Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            BasicText(AlbumCopy.DELETE_ASK, style = Guga.song(type.row, FontWeight.Bold), maxLines = 3)
            Row(Modifier.padding(top = 10.dp)) {
                TextLink("删除", {
                    g.nav.backOrHome()
                    Albums.delete(album.id)
                }, Modifier.testTag("album-delete-ok"), color = colors.seal)
                TextLink("取消", { deleting = false }, Modifier.padding(start = 24.dp))
            }
        }
        if (album.items.isEmpty()) {
            StateView("state-album-empty", "捧白纸", AlbumCopy.EMPTY_ALBUM, AlbumCopy.EMPTY_LINE)
        } else if (editing) {
            val listed = (shelf.mine + shelf.missing + shelf.other).map { it.key }.toSet()
            val rows = album.items.filter { it.key in listed }
            val keys = rows.map { it.key }
            rows.forEachIndexed { i, item ->
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp).testTag("album-item-$i"), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(titles?.get(item.id)?.takeIf { item.account == account }?.name ?: item.title, Modifier.weight(1f).padding(end = 12.dp), style = Guga.song(type.row, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    MoveKeys(i > 0, i < rows.lastIndex, { Albums.move(album.id, item.key, -1, keys) }, { Albums.move(album.id, item.key, 1, keys) })
                    BoxButton(GuguIcon.X, "移出专辑", { Albums.remove(album.id, item.key) }, Modifier.padding(start = 8.dp).testTag("album-remove-$i"))
                }
                Rule()
            }
        } else {
            val cards = shelf.mine.mapNotNull { titles?.get(it.id) }
            val desktop = Guga.uiMode == UiMode.Desktop
            val gap = 14.dp
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                val columns = if (desktop) ((maxWidth + gap) / (150.dp + gap)).toInt().coerceAtLeast(3) else 3
                val width = (maxWidth - gap * (columns - 1)) / columns
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    for (row in cards.chunked(columns)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (t in row) PosterCard(t, width, { g.open(t.id) }, if (desktop) Modifier.onRightClick { DesktopContextMenu.open(t, it) } else Modifier, evenTitle = true)
                        }
                    }
                }
            }
            for ((word, list) in listOf(AlbumCopy.ELSEWHERE to shelf.other, AlbumCopy.MISSING to shelf.missing)) {
                for (item in list) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("album-away"), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(item.title, Modifier.weight(1f).padding(end = 12.dp), style = Guga.song(type.row, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(word, style = Guga.song(type.caption, color = colors.faint), maxLines = 1)
                    }
                    Rule()
                }
            }
        }
    }
}
