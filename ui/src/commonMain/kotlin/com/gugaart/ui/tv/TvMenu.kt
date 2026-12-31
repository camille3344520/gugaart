package com.gugaart.ui.tv

import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.canHideFromResume
import com.gugaart.ui.screens.hideFromResume
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.data.ItemManage
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt


object TvMenuSpec {

    val WIDTH = 540.dp
    val EDGE = 10.dp
    val GAP = 54.dp
    val ROW = 72.dp

    val LABEL = com.gugaart.ui.theme.GugaColors.SEAL_ON_INK
    const val HINT_ALPHA = 0.55f
    const val LINE_ALPHA = 0.18f
}





class TvMenuAction(val key: String, val label: String, val icon: GuguIcon, val stay: Boolean = false, val closes: Boolean = true, val danger: Boolean = false, val run: () -> Unit)












object TvLongPressMenu {
    var target: Title? by mutableStateOf(null)
        private set
    internal var more: List<TvMenuAction> = emptyList()
        private set


    internal var only: List<TvMenuAction>? = null
        private set

    fun open(title: Title) = open(title, emptyList())

    fun open(title: Title, more: List<TvMenuAction>) {
        this.more = more
        only = null
        target = title
    }

    fun openOnly(title: Title, actions: List<TvMenuAction>) {
        more = emptyList()
        only = actions
        target = title
    }

    fun close() {
        target = null
    }

    @Composable
    fun Host() {
        val t = target
        val g = LocalGraph.current
        val nav = LocalWideNav.current
        val tv = nav.tv

        var from by remember { mutableStateOf<PressState?>(null) }
        var held by remember { mutableStateOf<Rect?>(null) }
        var restore by remember { mutableStateOf(true) }
        LaunchedEffect(t) {
            if (t != null) {
                from = g.focus.lastFocusedPress
                held = tv.focusedPicture
                restore = true
                repeat(30) {
                    val first = g.focus.attachedKeys().firstOrNull { it == "$TV_MENU_ZONE/play" } ?: "$TV_MENU_ZONE/detail"
                    if (g.focus.request(first)) return@LaunchedEffect
                    delay(16)
                }
            } else {
                val back = from
                from = null
                if (back != null && restore && !runCatching { back.focusRequester.requestFocus() }.getOrDefault(false)) tvRescueFocus(g, tv)
            }
        }
        if (t == null) return
        HostOpen(t, held, onSkipRestore = { restore = false })
    }

    @Composable
    private fun HostOpen(t: Title, held: Rect?, onSkipRestore: () -> Unit) {
        val g = LocalGraph.current
        val tv = LocalWideNav.current.tv
        val chrome = LocalChrome.current
        val colors = Guga.colors

        var stage by remember(t) { mutableStateOf("menu") }
        var status by remember(t) { mutableStateOf<String?>(null) }
        var busy by remember(t) { mutableStateOf(false) }
        var from by remember(t) { mutableStateOf<String?>(null) }

        val secret = if (only != null) null else com.gugaart.ui.lock.rememberPrivateMenu(t)

        val album = remember(t) { if (only != null) null else com.gugaart.ui.data.RemoteBrowse.contentClient(g)?.let { com.gugaart.ui.data.Albums.itemOf(it, t) } }
        var page by remember(t) { mutableStateOf(0) }
        LaunchedEffect(secret?.asking != null) { if (secret?.asking != null) stage = "private" else if (stage == "private") stage = "menu" }

        LaunchedEffect(t, stage) {
            if (stage != "menu") from = stage else if (from == null) return@LaunchedEffect
            val key = when {
                stage == "del" -> "$TV_MENU_ZONE/del-cancel"
                stage == "album" -> "$TV_MENU_ZONE/" + if (com.gugaart.ui.data.Albums.all().isEmpty()) "album-new" else "album-0"
                stage == "private" -> "$TV_MENU_ZONE/private-here"
                else -> if (from == "del") "$TV_MENU_ZONE/delete" else if (from == "album") "$TV_MENU_ZONE/album" else "$TV_MENU_ZONE/private"
            }
            repeat(30) {
                if (g.focus.request(key)) return@LaunchedEffect
                delay(16)
            }
        }
        val own = remember(t) { only }
        val manage = own == null && ItemManage.canManage() && t.kind != Kind.Person
        TvModal()
        TvBack { if (stage == "private") secret?.back() else if (stage == "del" && !busy || stage == "album") stage = "menu" else if (!busy) close() }
        val favId = if (t.kind == Kind.Episode) t.seriesId ?: t.id else t.id
        val fav = chrome.isFavorite(favId, t.favorite && t.kind != Kind.Episode)
        val played = chrome.isPlayed(t.id, t.played)
        val playable = t.kind == Kind.Movie || t.kind == Kind.Episode
        val actions = own ?: buildList {
            if (playable) add(TvMenuAction("play", if (t.kind == Kind.Episode) "播放本集" else "播放", GuguIcon.Play) { tv.playCard(g, t) })
            if (playable && t.progress > 0f) add(TvMenuAction("restart", "从头播放", GuguIcon.RotateCcw) { g.play(t.id, 0L) })
            if (t.kind == Kind.Series) add(TvMenuAction("shuffle", "随机播放", GuguIcon.Shuffle) { com.gugaart.ui.data.shuffleSeries(g, t) })
            add(TvMenuAction("detail", if (t.kind == Kind.Episode) "查看剧集" else "查看详情", GuguIcon.Info) { g.open(if (t.kind == Kind.Episode) t.seriesId ?: t.id else t.id) })

            if (playable) add(TvMenuAction("subs", "搜索字幕…", GuguIcon.Captions) {
                com.gugaart.ui.subtitle.SubtitleSearchBoard.openOnPlay = t.id
                tv.playCard(g, t)
            })
            if (t.kind != Kind.Person) {
                add(TvMenuAction("fav", if (fav) "取消收藏" else "收藏", GuguIcon.Heart, stay = true) { g.toggleFavorite(chrome, favId, fav) })
                if (t.kind != Kind.BoxSet) add(TvMenuAction("played", if (played) "标记未看" else "标记已看", GuguIcon.Check, stay = true) { g.togglePlayed(chrome, t.id, played) })

                if (playable && t.progress > 0f && !played && g.canHideFromResume()) add(TvMenuAction("hide-resume", "从继续观看移除", GuguIcon.X) { g.hideFromResume(chrome, t.id) })
            }
            if (secret != null) add(TvMenuAction("private", secret.label, GuguIcon.Lock, closes = false) { secret.press { onSkipRestore(); close(); g.scope.launch { delay(120); tvRescueFocus(g, tv) } } })
            if (album != null) add(TvMenuAction("album", com.gugaart.ui.screens.albums.AlbumCopy.ADD, GuguIcon.FolderOpen, stay = true, closes = false) { status = null; page = 0; stage = "album" })
            addAll(more)
            if (manage) {
                add(TvMenuAction("refresh", "刷新元数据", GuguIcon.RefreshCw, closes = false) {
                    status = "正在请求…"
                    g.scope.launch { status = ItemManage.refresh(g, t.id) }
                })
                add(TvMenuAction("scan", "扫描文件", GuguIcon.Radio, closes = false) {
                    status = "正在请求…"
                    g.scope.launch { status = ItemManage.scan(g, t.id) }
                })
                add(TvMenuAction("delete", "删除…", GuguIcon.Trash, closes = false, danger = true) { status = null; stage = "del" })
            }
        }.let { menu ->
            val done = { onSkipRestore(); close(); g.scope.launch { delay(120); tvRescueFocus(g, tv) }; Unit }
            if (stage == "album" && album != null) albumActions(album, page, { page = it }, { status = it }, { stage = "menu" })
            else if (stage == "private" && secret != null) listOf(
                TvMenuAction("private-here", com.gugaart.ui.lock.PrivateCopy.HERE, GuguIcon.Lock, closes = false) { secret.hide(false, done) },
                TvMenuAction("private-all", com.gugaart.ui.lock.PrivateCopy.EVERYWHERE, GuguIcon.Lock, closes = false) { secret.hide(true, done) },
                TvMenuAction("private-back", "取消", GuguIcon.X, closes = false) { secret.back() },
            ) else if (stage != "del") menu else listOf(
                TvMenuAction("del-cancel", "取消", GuguIcon.X, closes = false) { if (!busy) stage = "menu" },
                TvMenuAction("del-confirm", if (busy) "正在删除…" else "删除文件", GuguIcon.Trash, closes = false, danger = true) {
                    if (!busy) {
                        busy = true
                        status = null
                        g.scope.launch {
                            val err = ItemManage.delete(g, t)
                            busy = false
                            if (err == null) {

                                onSkipRestore()
                                close()
                                delay(120)
                                tvRescueFocus(g, tv)
                            } else {
                                status = err
                            }
                        }
                    }
                },
            )
        }

        val density = LocalDensity.current
        var menuH by remember { mutableStateOf(0) }
        Box(Modifier.fillMaxSize().testTag("tv-menu-layer")) {

            val h = held
            if (h != null) {
                Box(Modifier.offset { IntOffset(h.left.roundToInt(), h.top.roundToInt()) }.size(with(density) { h.width.toDp() }, with(density) { h.height.toDp() }).focusFrame(true, colors.ink)) {
                    CoverImage(if (h.width > h.height) t.art.thumb ?: t.art.backdrop ?: t.art.poster else t.art.poster, Modifier.fillMaxSize())
                }
            }

            val place: (IntOffset) = with(density) {
                val w = TvMenuSpec.WIDTH.toPx()
                val gap = TvMenuSpec.GAP.toPx()
                val screenW = 1920.dp.toPx()
                val screenH = 1080.dp.toPx()
                val x = when {
                    h == null -> (screenW - w) / 2
                    h.right + gap + w <= screenW - TvSpec.RIGHT.toPx() -> h.right + gap
                    else -> (h.left - gap - w).coerceAtLeast(TvSpec.LEFT.toPx())
                }
                val y = ((h?.top ?: (screenH / 2 - menuH / 2)) + 35.dp.toPx()).coerceIn(TvSpec.TOP.toPx(), (screenH - TvSpec.BOTTOM.toPx() - menuH).coerceAtLeast(TvSpec.TOP.toPx()))
                IntOffset(x.roundToInt(), y.roundToInt())
            }
            FocusZoneScope(TV_MENU_ZONE) {
                Column(
                    Modifier
                        .offset { place }
                        .width(TvMenuSpec.WIDTH)
                        .onSizeChanged { menuH = it.height }
                        .drawBehind {
                            drawRect(colors.ink)
                            drawRect(colors.seal, size = Size(TvMenuSpec.EDGE.toPx(), size.height))

                            val a = 12.dp.toPx()
                            if (h != null) drawPath(Path().apply { moveTo(0f, 60.dp.toPx()); lineTo(-a, 60.dp.toPx() + a); lineTo(0f, 60.dp.toPx() + 2 * a); close() }, colors.seal)
                        }
                        .tvTrap(TV_MENU_ZONE) { target != null }
                        .padding(start = 26.dp + TvMenuSpec.EDGE, end = 26.dp, top = 24.dp, bottom = 14.dp)
                        .testTag("tv-menu"),
                ) {
                    BasicText("选项 · OPTIONS", style = Guga.numeral(18.sp, TvMenuSpec.LABEL, letterSpacing = 0.22.em), maxLines = 1)

                    BasicText(
                        if (t.kind == Kind.Episode && t.seriesName != null) "${t.seriesName} · ${t.episodeNo?.let { "第 $it 集 " }.orEmpty()}${t.name}" else t.name,
                        Modifier.padding(top = 6.dp).testTag("tv-menu-title"),
                        style = Guga.song(30.sp, FontWeight.Black, colors.onInk, lineHeight = 39.sp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Box(Modifier.padding(top = 14.dp, bottom = 4.dp).fillMaxWidth().height(2.dp).background(colors.onInk))
                    if (stage == "private") BasicText(com.gugaart.ui.lock.PrivateCopy.ASK, Modifier.padding(top = 12.dp, bottom = 20.dp), style = Guga.song(27.sp, FontWeight.Black, colors.onInk), maxLines = 1)
                    if (stage == "album") BasicText("加入专辑", Modifier.padding(top = 12.dp, bottom = 10.dp), style = Guga.song(27.sp, FontWeight.Black, colors.onInk), maxLines = 1)
                    if (stage == "del") {
                        BasicText("确定删除？", Modifier.padding(top = 12.dp), style = Guga.song(27.sp, FontWeight.Black, TvMenuSpec.LABEL), maxLines = 1)
                        BasicText("将从服务器删除媒体文件，且无法恢复", Modifier.padding(top = 6.dp, bottom = 10.dp).testTag("tv-menu-del-note"), style = Guga.song(22.sp, color = colors.onInk.copy(alpha = 0.8f)), maxLines = 2)
                    }
                    for (a in actions) {
                        TvFocusable(
                            onClick = {
                                if (!a.stay) onSkipRestore()
                                a.run()
                                if (a.closes) close()
                            },
                            modifier = Modifier.fillMaxWidth().height(TvMenuSpec.ROW),
                            kind = TvFocusKind.OnPaper,
                            key = a.key,
                            label = a.label,
                        ) { focused ->

                            val ink = if (a.danger) (if (focused) colors.seal else TvMenuSpec.LABEL) else if (focused) colors.ink else colors.onInk
                            Row(
                                Modifier.fillMaxSize().drawBehind {
                                    if (!focused) drawLine(colors.onInk.copy(alpha = TvMenuSpec.LINE_ALPHA), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                                }.padding(horizontal = 18.dp).testTag("tv-menu-${a.key}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                Icon(a.icon, ink, 28.dp, filled = a.icon == GuguIcon.Play)
                                BasicText(a.label, style = Guga.song(27.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    val note = status
                    if (note != null) BasicText(note, Modifier.padding(top = 12.dp).testTag("tv-menu-status"), style = Guga.song(21.sp, color = colors.onInk), maxLines = 3)
                }
            }
        }
    }
}


private const val ALBUM_PAGE = 6

private fun albumActions(item: com.gugaart.ui.data.AlbumItem, page: Int, turn: (Int) -> Unit, say: (String?) -> Unit, back: () -> Unit): List<TvMenuAction> {
    val albums = com.gugaart.ui.data.Albums.all()
    val pages = ((albums.size + ALBUM_PAGE - 1) / ALBUM_PAGE).coerceAtLeast(1)
    val at = page % pages
    return buildList {
        albums.drop(at * ALBUM_PAGE).take(ALBUM_PAGE).forEachIndexed { i, a ->
            val inside = a.has(item)
            add(TvMenuAction("album-$i", a.name, if (inside) GuguIcon.Check else GuguIcon.Plus, stay = true, closes = false) {
                say(null)
                if (inside) com.gugaart.ui.data.Albums.remove(a.id, item.key)
                else if (!com.gugaart.ui.data.Albums.add(a.id, item)) say(com.gugaart.ui.screens.albums.AlbumCopy.FULL)
            })
        }
        if (pages > 1) add(TvMenuAction("album-more", "更多专辑（${at + 1} / $pages）", GuguIcon.ChevronDown, stay = true, closes = false) { turn(at + 1) })
        add(TvMenuAction("album-new", com.gugaart.ui.screens.albums.AlbumCopy.NEW, GuguIcon.FolderOpen, stay = true, closes = false) {
            val made = com.gugaart.ui.data.Albums.create("")
            if (made == null) say(com.gugaart.ui.screens.albums.AlbumCopy.TOO_MANY) else {
                com.gugaart.ui.data.Albums.add(made.id, item)
                say("已加入「${made.name}」")
            }
        })
        add(TvMenuAction("album-back", "完成", GuguIcon.X, stay = true, closes = false) { back() })
    }
}





@Composable
fun Modifier.tvHeldPicture(focused: Boolean): Modifier = tvHeldPicture { focused }

@Composable
fun Modifier.tvHeldPicture(focused: () -> Boolean): Modifier {
    val tv = LocalWideNav.current.tv
    val coords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    LaunchedEffect(tv) {
        androidx.compose.runtime.snapshotFlow(focused).collect { on ->
            if (on) tv.focusedPicture = coords[0]?.takeIf { it.isAttached }?.boundsInRoot()
        }
    }
    return onGloballyPositioned { c ->
        coords[0] = c
        if (focused()) tv.focusedPicture = c.boundsInRoot()
    }
}
