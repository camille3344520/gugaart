package com.gugaart.ui.desktop

import com.gugaart.ui.screens.canHideFromResume
import com.gugaart.ui.screens.hideFromResume
import com.gugaart.ui.update.updater
import com.gugaart.ui.data.ItemManage
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.Today
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.components.GlassMorph
import com.gugugaga.ds.components.PopoverAlign
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalOnGlass
import kotlinx.coroutines.launch


object DeskMenuSpec {

    const val ACCOUNT_W = 28f
    const val ACCOUNT_R = 1.8f
    const val ACCOUNT_ROW = 4f


    const val CTX_W = 23.2f
    const val CTX_ROW = 3.6f

}








object DesktopAccountMenu {
    var open: Boolean by mutableStateOf(false)


    var leaving: Boolean by mutableStateOf(false)


    val anchor = SceneAnchor()

    fun toggle() {
        open = !open
    }

    fun closeAll() {
        open = false
        leaving = false
    }

    @Composable
    fun Host(today: Today) {
        val g = LocalGraph.current
        val session by g.session.session.collectAsState()
        val s = session ?: return
        val onGlass = Color.White
        GlassMorph(
            open = open,
            anchor = anchor,
            onOutsideTap = { open = false },
            modifier = Modifier.testTag("desktop-account-menu"),
            align = PopoverAlign.End,
            radius = Guga.rem(DeskMenuSpec.ACCOUNT_R),
            material = MaterialName.Pop,
            minWidth = Guga.rem(DeskMenuSpec.ACCOUNT_W),
            maxWidth = Guga.rem(DeskMenuSpec.ACCOUNT_W),
        ) {
            Column(Modifier.width(Guga.rem(DeskMenuSpec.ACCOUNT_W)).padding(vertical = Guga.rem(1.2f))) {

                Row(Modifier.padding(start = Guga.rem(2f), end = Guga.rem(2f), top = Guga.rem(0.8f), bottom = Guga.rem(1.4f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
                    Box(Modifier.size(Guga.rem(4f)).background(onGlass.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                        BasicText(Rules.monogram(s.userName, person = true), style = Guga.song(rsp(1.7f), FontWeight.Black, onGlass), maxLines = 1)
                    }
                    Column(Modifier.weight(1f)) {
                        BasicText(s.userName, style = Guga.song(rsp(1.6f), FontWeight.Bold, onGlass), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText("${s.serverName} · 已连接", style = Guga.song(rsp(1.15f), color = onGlass.copy(alpha = 0.66f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                AccountRow(GuguIcon.History, "观看记录") {
                    open = false
                    g.nav.navigate(Route.History())
                }
                AccountRow(GuguIcon.Heart, "我的收藏") {
                    open = false
                    g.nav.navigate(Route.History("favorites"))
                }
                com.gugaart.ui.download.rememberDownloads()?.takeIf { it.allowed || it.mine.isNotEmpty() }?.let {
                    AccountRow(GuguIcon.Download, "下载", tag = "account-downloads") {
                        open = false
                        g.nav.navigate(Route.History(com.gugaart.ui.download.DOWNLOADS_TAB))
                    }
                }


                AccountRow(GuguIcon.UserRound, "切换服务器", if (LocalDesktopHost.current.modifier == ModifierGlyph.Cmd) DesktopCommand.Servers.cmdHint else null, tag = "account-switch") {
                    open = false
                    DesktopServerMenu.open = true
                }
                AccountRule()
                AccountRow(GuguIcon.SlidersHorizontal, "设置", DesktopCommand.Settings.hint(LocalDesktopHost.current.modifier) ?: "Ctrl ,") {
                    open = false
                    g.nav.navigate(Route.Settings())
                }
                AccountRow(GuguIcon.Download, "检查更新", "v${g.deps.appVersion}") {
                    open = false
                    g.updater.checkNow()
                    g.nav.navigate(Route.Settings("about"))
                }
                AccountRule()
                AccountRow(GuguIcon.X, "退出登录", tag = "account-leave") {
                    open = false
                    leaving = true
                }
            }
        }
        if (leaving) {
            PaperDialog("desktop-leave", onDismiss = { leaving = false }, width = 44f) {
                BasicText("退出登录？", style = Guga.song(rsp(2.6f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.fillMaxWidth().padding(top = Guga.rem(2.8f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f), Alignment.End)) {
                    DeskButton("取消", { leaving = false }, icon = null, small = true, outline = true)
                    DeskButton(
                        "退出登录",
                        {
                            leaving = false

                            g.scope.launch { g.session.signOut() }
                        },
                        icon = null,
                        small = true,
                        danger = true,
                    )
                }
            }
        }
    }

    @Composable
    private fun AccountRow(icon: GuguIcon, text: String, hint: String? = null, tag: String = "account-row", onClick: () -> Unit) {
        val press = rememberPressState()
        val hover = rememberHover()
        val ink = Color.White
        Row(
            Modifier
                .fillMaxWidth()
                .height(Guga.rem(DeskMenuSpec.ACCOUNT_ROW))
                .hover(hover)
                .drawBehind { if (hover.over || press.focused) drawRect(ink.copy(alpha = 0.10f)) }
                .deskFocusRing(press).pressable(press, label = text, onClick = onClick)
                .padding(horizontal = Guga.rem(2f))
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)),
        ) {
            CompositionLocalProvider(LocalOnGlass provides true) { Icon(icon, ink, Guga.rem(1.7f)) }
            BasicText(text, Modifier.weight(1f), style = Guga.song(rsp(1.4f), FontWeight.SemiBold, ink), maxLines = 1)
            if (hint != null) BasicText(hint, style = Guga.numeral(rsp(1.15f), ink.copy(alpha = 0.6f)), maxLines = 1)
        }
    }

    @Composable
    private fun AccountRule() {
        Box(Modifier.padding(horizontal = Guga.rem(2f), vertical = Guga.rem(0.6f)).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.16f)))
    }
}




@Composable
fun PaperDialog(tag: String, onDismiss: () -> Unit, width: Float, closable: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val colors = Guga.colors
    Box(
        Modifier.fillMaxSize().background(colors.paper.copy(alpha = 0.62f)).pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.type == PointerEventType.Press && e.changes.none { it.isConsumed }) onDismiss()
                    e.changes.forEach { it.consume() }
                }
            }
        }.testTag("$tag-scrim"),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(Guga.rem(width))
                .background(slipColor())
                .border(1.dp, colors.ink)

                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
                .testTag(tag),
        ) {
            Column(Modifier.padding(horizontal = Guga.rem(3.6f), vertical = Guga.rem(3.2f)), content = content)
            if (closable) {
                val press = rememberPressState()
                Box(Modifier.align(Alignment.TopEnd).padding(Guga.rem(1f)).size(Guga.rem(3.2f)).pressGraphics(press).deskFocusRing(press).pressable(press, label = "关闭", onClick = onDismiss), contentAlignment = Alignment.Center) {
                    Icon(GuguIcon.X, colors.ink, Guga.rem(1.8f))
                }
            }
        }
    }
}













object DesktopContextMenu {
    var target: Title? by mutableStateOf(null)
        private set
    var at: Offset by mutableStateOf(Offset.Zero)
        private set


    var stage: String by mutableStateOf("ctx")


    private var notice: String? by mutableStateOf(null)


    fun open(title: Title, windowPos: Offset) {
        target = title
        at = windowPos
        stage = "ctx"
        notice = null
    }

    fun close() {
        target = null
        stage = "ctx"
        notice = null
    }


    private var busy: Boolean by mutableStateOf(false)


    private fun confirmDelete(g: com.gugugaga.app.AppGraph, title: Title) {
        if (busy) return
        busy = true
        g.scope.launch {
            val err = ItemManage.delete(g, title)
            busy = false
            if (err == null) close() else {
                notice = err
                stage = "ctx"
            }
        }
    }

    @Composable
    fun Host() {
        val t = target ?: return
        val g = LocalGraph.current

        val album = remember(t) { com.gugaart.ui.data.RemoteBrowse.contentClient(g)?.let { com.gugaart.ui.data.Albums.itemOf(it, t) } }
        if (stage == "album" && album != null) {
            PaperDialog("desktop-album", onDismiss = ::close, width = 44f) {
                BasicText(t.displayName, Modifier.padding(bottom = Guga.rem(1.2f)), style = Guga.song(rsp(2f), FontWeight.Black), maxLines = 2, overflow = TextOverflow.Ellipsis)
                SlipRule()
                com.gugaart.ui.screens.albums.AlbumPicker(album, ::close)
            }
            return
        }
        val chrome = LocalChrome.current
        val colors = Guga.colors
        val density = LocalDensity.current
        var mainSize by remember { mutableStateOf(IntSize.Zero) }
        val favId = if (t.kind == Kind.Episode) t.seriesId ?: t.id else t.id
        val fav = chrome.isFavorite(favId, t.favorite && t.kind != Kind.Episode)
        val seen = chrome.isPlayed(t.id, t.played)
        val playable = t.kind == Kind.Movie || t.kind == Kind.Episode

        val seriesPlay = key(t.id) { rememberSeriesPlay() }
        val manage = ItemManage.canManage() && t.kind != Kind.Person
        BoxWithConstraints(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type == PointerEventType.Press && e.changes.none { it.isConsumed }) close()
                        e.changes.forEach { it.consume() }
                    }
                }
            }.testTag("desktop-context-scrim"),
        ) {
            val edge = with(density) { 8.dp.toPx() }
            val maxW = constraints.maxWidth.toFloat()
            val maxH = constraints.maxHeight.toFloat()
            val x = at.x.coerceAtMost(maxW - mainSize.width - edge).coerceAtLeast(edge)
            val y = at.y.coerceAtMost(maxH - mainSize.height - edge).coerceAtLeast(edge)
            Slip(Modifier.offset { IntOffset(x.toInt(), y.toInt()) }.width(Guga.rem(DeskMenuSpec.CTX_W)).onSizeChanged { mainSize = it }.testTag("desktop-context")) {
                Column(Modifier.padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(1.4f))) {
                    BasicText(t.displayName, style = Guga.song(rsp(1.5f), FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(headLine(t), Modifier.padding(top = Guga.rem(0.3f)), style = Guga.note(rsp(1.15f), colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SlipRule()
                Spacer(Modifier.height(Guga.rem(0.6f)))
                if (playable) {
                    CtxRow(GuguIcon.Play, if (t.progress > 0f) "续看" else "播放", "Enter", tag = "ctx-play") {
                        close()
                        g.play(t.id, t.positionSec?.times(1000))
                    }
                    if (t.progress > 0f) {
                        CtxRow(GuguIcon.RotateCcw, "从头播放") {
                            close()
                            g.play(t.id, 0L)
                        }
                    }
                } else if (t.kind == Kind.Series) {
                    CtxRow(GuguIcon.Play, if (seriesPlay.looking) LOOKING_FOR_NEXT else "播放", tag = "ctx-play") { seriesPlay.start(t) }
                    CtxRow(GuguIcon.Shuffle, "随机播放", tag = "ctx-shuffle") { close(); com.gugaart.ui.data.shuffleSeries(g, t) }
                }
                CtxRow(GuguIcon.Heart, if (fav) "取消收藏" else "收藏", "V") {
                    g.toggleFavorite(chrome, favId, fav)
                    close()
                }
                if (album != null) CtxRow(GuguIcon.FolderOpen, com.gugaart.ui.screens.albums.AlbumCopy.ADD, tag = "ctx-album") { stage = "album" }
                CtxRow(GuguIcon.Check, if (seen) "标记未看" else "标记已看", "W") {
                    g.togglePlayed(chrome, t.id, seen)
                    close()
                }

                if (playable && t.progress > 0f && !seen && g.canHideFromResume()) CtxRow(GuguIcon.X, "从继续观看移除", tag = "ctx-hide-resume") {
                    g.hideFromResume(chrome, t.id)
                    close()
                }
                CtxRow(GuguIcon.Info, "查看详情") {
                    close()
                    g.open(if (t.kind == Kind.Episode) t.seriesId ?: t.id else t.id)
                }
                com.gugaart.ui.lock.rememberPrivateMenu(t)?.let { secret ->
                    if (secret.asking == null) CtxRow(GuguIcon.Lock, secret.label, tag = "ctx-private") { secret.press(::close) }
                    else Column(
                        Modifier.fillMaxWidth().drawBehind { drawRect(colors.ink, size = Size(3.dp.toPx(), size.height)) }.padding(vertical = Guga.rem(0.8f)).testTag("ctx-private-ask"),
                    ) {
                        BasicText(com.gugaart.ui.lock.PrivateCopy.ASK, Modifier.padding(start = Guga.rem(1.8f), top = Guga.rem(0.4f), bottom = Guga.rem(0.4f)), style = Guga.song(rsp(1.5f), FontWeight.Bold), maxLines = 1)
                        CtxRow(GuguIcon.Lock, com.gugaart.ui.lock.PrivateCopy.HERE, tag = "ctx-private-here") { secret.hide(false, ::close) }
                        CtxRow(GuguIcon.Lock, com.gugaart.ui.lock.PrivateCopy.EVERYWHERE, tag = "ctx-private-all") { secret.hide(true, ::close) }
                        CtxRow(GuguIcon.X, "取消", tag = "ctx-private-back") { secret.back() }
                    }
                }

                if (playable) com.gugaart.ui.download.rememberDownloads()?.let { dl ->
                    val row = dl.rowOf(t.id)
                    if (row != null || dl.allowed) {
                        val label = when {
                            row == null -> "下载"
                            row.entry.status == com.gugaart.ui.download.DlStatus.Failed -> "重新下载"
                            row.entry.paused -> "继续下载"
                            row.entry.status == com.gugaart.ui.download.DlStatus.Done -> "删除下载…"
                            else -> "取消下载…"
                        }
                        CtxRow(GuguIcon.Download, label, tag = "ctx-download") {
                            close()
                            com.gugaart.ui.download.downloadFromDesktop(dl, row, t, null)
                        }
                    }
                }

                if (playable) CtxRow(GuguIcon.Captions, "搜索字幕…", tag = "ctx-subs") {
                    close()
                    com.gugaart.ui.subtitle.SubtitleSearchBoard.openForItem(t.id, t.displayName, g)
                }
                Spacer(Modifier.height(Guga.rem(0.6f)))
                SlipRule()
                if (manage) {

                    CtxRow(GuguIcon.RefreshCw, "刷新元数据", tag = "ctx-refresh") {
                        notice = "正在请求…"
                        g.scope.launch { notice = ItemManage.refresh(g, t.id) }
                    }
                    CtxRow(GuguIcon.Radio, "扫描文件", tag = "ctx-scan") {
                        notice = "正在请求…"
                        g.scope.launch { notice = ItemManage.scan(g, t.id) }
                    }
                    if (stage == "del") {

                        Column(
                            Modifier
                                .fillMaxWidth()
                                .drawBehind { drawRect(colors.seal, size = Size(3.dp.toPx(), size.height)) }
                                .padding(start = Guga.rem(1.8f), end = Guga.rem(1.6f), top = Guga.rem(1.6f), bottom = Guga.rem(1.6f))
                                .testTag("ctx-delete-confirm"),
                        ) {
                            BasicText("确定删除「${t.displayName}」？", style = Guga.song(rsp(1.5f), FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            BasicText("将从服务器删除媒体文件，且无法恢复", Modifier.padding(top = Guga.rem(0.6f)), style = Guga.song(rsp(1.25f), color = colors.dim), maxLines = 2)
                            Row(Modifier.fillMaxWidth().padding(top = Guga.rem(1.4f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f), Alignment.End)) {
                                DeskButton("取消", { stage = "ctx" }, icon = null, small = true, outline = true)
                                DeskButton(if (busy) "正在删除…" else "删除文件", { confirmDelete(g, t) }, icon = null, small = true, danger = true)
                            }
                        }
                    } else {
                        CtxRow(GuguIcon.Trash, "删除…", danger = true, tag = "ctx-delete", height = 4.6f) { stage = "del" }
                    }
                }
                notice?.let {
                    BasicText(
                        it,
                        Modifier.padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(1.0f)).testTag("ctx-notice"),
                        style = Guga.note(rsp(1.15f), colors.ink),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    private fun headLine(t: Title): String = listOfNotNull(
        when (t.kind) {
            Kind.Movie -> "电影"
            Kind.Series -> "剧集"
            Kind.Episode -> t.episodeNo?.let { "第 $it 集" } ?: "单集"
            Kind.BoxSet -> "合集"
            Kind.Person -> "人物"
            else -> null
        },
        t.year?.toString(),
    ).joinToString(" · ")


    @Composable
    private fun Slip(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
        Column(
            modifier
                .background(slipColor())
                .border(1.dp, Guga.colors.ink.copy(alpha = 0.7f))
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
            content = content,
        )
    }

    @Composable
    private fun SlipRule() {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Guga.colors.line))
    }

    @Composable
    private fun CtxRow(icon: GuguIcon, text: String, hint: String? = null, trailingIcon: GuguIcon? = null, selected: Boolean = false, danger: Boolean = false, tag: String = "ctx-row", height: Float = DeskMenuSpec.CTX_ROW, onClick: () -> Unit) {
        val colors = Guga.colors
        val press = rememberPressState()
        val hover = rememberHover()
        val ink = if (selected) colors.onInk else if (danger) colors.seal else colors.ink
        Row(
            Modifier
                .fillMaxWidth()
                .height(Guga.rem(height))
                .hover(hover)
                .drawBehind { if (selected) drawRect(colors.ink) else if (hover.over || press.focused) drawRect(colors.ink.copy(alpha = 0.08f)) }
                .deskFocusRing(press).pressable(press, label = text, onClick = onClick)
                .padding(horizontal = Guga.rem(1.6f))
                .testTag(tag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)),
        ) {
            Icon(icon, ink.copy(alpha = if (selected || danger) 1f else 0.8f), Guga.rem(1.4f), filled = icon == GuguIcon.Play)
            BasicText(text, Modifier.weight(1f), style = Guga.song(rsp(1.4f), FontWeight.SemiBold, ink), maxLines = 1)
            if (hint != null) BasicText(hint, style = Guga.numeral(rsp(1.1f), colors.faint), maxLines = 1)
            if (trailingIcon != null) Icon(trailingIcon, ink, Guga.rem(1.4f))
        }
    }
}
