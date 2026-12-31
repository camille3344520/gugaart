package com.gugaart.ui.desktop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.Today
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugaart.ui.presswork.IssuePage
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.WhileOnTop
import com.gugaart.ui.wide.WidePages
import com.gugaart.ui.wide.widePages
import com.gugaart.ui.wide.wideTabOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager







object DesktopSpec {

    const val MASTHEAD_TOP = 0.6f


    const val MASTHEAD = 3.8f
    const val NAV_GAP = 1.2f
    const val NAV = 4.4f

    const val CONTENT_TOP = 13.2f

    const val WINDOW_KEY = 4.6f
    const val WINDOW_KEY_H = 3.4f


    const val MASTHEAD_END = 15.4f


    const val SHEET_MS = 260


    const val VOL_HIT = 9f


    const val MAC_LEADING_PX = 85f


    const val INACTIVE_ALPHA = 0.55f





    val FULLSCREEN_BLACK = androidx.compose.ui.graphics.Color(0xFF000000)
}


@Stable
class DesktopShellState {
    var reprints: Int by mutableIntStateOf(0)


    internal var stage: com.gugaart.ui.presswork.IssueStage? = null
}


object DesktopProbe {
    var nav: com.gugaart.ui.wide.WideNav? = null
        internal set
    internal var stage: com.gugaart.ui.presswork.IssueStage? = null
}

val LocalDesktopShell = staticCompositionLocalOf { DesktopShellState() }





@Composable
fun DesktopPages(route: Route, today: Today) {
    val nav = LocalWideNav.current
    val shell = remember { DesktopShellState() }
    DisposableEffect(Unit) { onDispose { DesktopFocus.pages = false } }

    com.gugaart.ui.wide.WatchSessionExpiry()

    val navController = com.gugugaga.app.ui.LocalGraph.current.nav
    val shared = com.gugaart.ui.screens.LocalChrome.current
    val stage = remember(shared) { com.gugaart.ui.presswork.IssueStage(shared) }
    shell.stage = stage
    val wide = LocalWideNav.current
    DisposableEffect(stage, wide) {
        DesktopProbe.nav = wide
        DesktopProbe.stage = stage
        onDispose {
            DesktopProbe.nav = null
            DesktopProbe.stage = null
        }
    }

    val graphNow = com.gugugaga.app.ui.LocalGraph.current
    remember(graphNow) { com.gugaart.ui.tvbox.TvBoxHub.bind(graphNow) }
    val sessionNow by graphNow.session.session.collectAsState()
    CompositionLocalProvider(LocalDesktopShell provides shell) {
        Box(Modifier.fillMaxSize().deafWhilePlaying().onFocusChanged { DesktopFocus.pages = it.hasFocus }.desktopKeys()) {

            val tvbox = com.gugaart.ui.tvbox.TvBoxHub.active != null
            WidePages(stage, widePages(navController.routes(), navController.entryKeys(), nav.tab, pinHome = false), afterPlay = true) { page ->
                DeskPageFocus { DesktopPageOf(page, today, tvbox, sessionNow != null) }
            }
            DesktopMasthead(today.copy(volume = today.volume + shell.reprints))

            com.gugaart.ui.tvbox.PanLoginHost()
            com.gugaart.ui.tvbox.TvBoxDesktopDialogsHost()
            com.gugaart.ui.tvbox.TvBoxDesktopActionHost()
            com.gugaart.ui.tvbox.TvBoxActionToastHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp), tv = false)
            com.gugaart.ui.components.AppTipHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp))
        }
    }
}


private const val RESTORE_FRAMES = 6


@Composable
private fun DesktopPageOf(page: IssuePage, today: Today, tvbox: Boolean, signedIn: Boolean) {
    when (val route = page.route) {
        Route.Home -> when (wideTabOf(page) ?: WideTab.Home) {
            WideTab.Home -> if (tvbox) com.gugaart.ui.tvbox.TvBoxDesktopHome(today) else DesktopHomeScreen(today)
            WideTab.Discover -> if (tvbox) com.gugaart.ui.tvbox.TvBoxDesktopLive(today) else DesktopDiscoverScreen(today)
            WideTab.Libs -> if (tvbox) com.gugaart.ui.tvbox.TvBoxDesktopSites(today) else DesktopLibsScreen(today)
            WideTab.Me -> if (tvbox && !signedIn) com.gugaart.ui.tvbox.TvBoxDesktopMe(today) else DesktopMeScreen(today, null)
        }
        Route.Discover -> DesktopDiscoverScreen(today)
        is Route.Library -> com.gugaart.ui.lock.PrivateGuard(route.id, library = true) { DesktopLibraryScreen(route.id, today) }
        is Route.Search -> if (tvbox) com.gugaart.ui.tvbox.TvBoxDesktopSearch(route.q, today) else DesktopSearchScreen(route.q, today)
        is Route.Item -> com.gugaart.ui.lock.PrivateGuard(route.id) { DesktopItemScreen(route.id, today) }
        is Route.History -> if (route.tab == com.gugaart.ui.download.DOWNLOADS_TAB) com.gugaart.ui.download.DesktopDownloads() else if (route.tab == com.gugaart.ui.lock.PRIVATE_TAB) com.gugaart.ui.screens.me.PrivatePage() else if (route.tab == com.gugaart.ui.screens.me.YEAR_TAB) com.gugaart.ui.screens.me.WatchYearPage() else if (com.gugaart.ui.screens.albums.isAlbumsTab(route.tab)) com.gugaart.ui.screens.albums.AlbumsPage(route.tab.orEmpty()) else if (tvbox && (!signedIn || route.tab == "favorites")) com.gugaart.ui.tvbox.TvBoxDesktopMe(today, favorites = route.tab == "favorites") else DesktopMeScreen(today, route.tab)
        is Route.Settings -> if (com.gugaart.ui.tvbox.TvBoxHub.active != null && route.section == com.gugaart.ui.screens.settings.SETTINGS_SITES) com.gugaart.ui.tvbox.TvBoxDesktopSites(today) else DesktopSettingsScreen(route.section, today)
        Route.Servers, is Route.Login -> DesktopLoginScreen(today, chrome = true)
        else -> DesktopComing(today, "此页面")
    }
}





@Composable
private fun DeskPageFocus(content: @Composable () -> Unit) {
    val on = LocalOnTop.current
    val group = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val input = LocalInputModeManager.current
    val memory = remember { DeskFocusMemory() }
    var inside by remember { mutableStateOf(false) }
    val saved = remember { arrayOfNulls<FocusRequester>(1) }
    DisposableEffect(on) {
        if (!on && inside) {
            saved[0] = memory.last
            manager.clearFocus()
        }
        onDispose { }
    }
    DisposableEffect(on) {
        if (on) DesktopFocus.page = group
        onDispose { if (DesktopFocus.page === group) DesktopFocus.page = null }
    }
    LaunchedEffect(on) {
        val back = saved[0]
        if (!on || back == null) return@LaunchedEffect
        saved[0] = null

        if (input.inputMode == InputMode.Keyboard) repeat(RESTORE_FRAMES) {
            withFrameNanos { }
            if (!inside) runCatching { back.requestFocus() }
            if (inside) return@LaunchedEffect
        }
    }
    Box(
        Modifier.fillMaxSize().focusRequester(group).onFocusChanged { inside = it.hasFocus }

            .focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Previous) DesktopFocus.navEnd.requestFocus() } }
            .focusGroup(),
    ) { CompositionLocalProvider(LocalDeskFocusMemory provides memory, content = content) }
}






internal fun Modifier.deafWhilePlaying(): Modifier = composed {
    val nav = LocalGraph.current.nav
    onPreviewKeyEvent { e ->
        if (nav.route !is Route.Play) return@onPreviewKeyEvent false
        if (e.type == KeyEventType.KeyUp && (e.key == Key.Escape || e.key == Key.Back)) nav.handleBack()
        true
    }
}






@Composable
fun DesktopMasthead(today: Today, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val nav = LocalWideNav.current
    val controls = LocalGraph.current.deps.windowControls
    val host = LocalDesktopHost.current
    val systemLeft = host.windowKeys == WindowKeysStyle.SystemLeft

    val solid = androidx.compose.runtime.remember(nav) { androidx.compose.runtime.derivedStateOf { !nav.bleed || nav.scrollPx > 2f } }.value

    val stage = LocalDesktopShell.current.stage
    val sheet = animateFloatAsState(if (solid) 1f else 0f, if (stage?.moving == true) tween(DesktopSpec.SHEET_MS) else snap(), label = "masthead-sheet")
    val band: @Composable () -> Unit = {
        Box(
            Modifier
                .fillMaxWidth()
                .height(Guga.rem(DesktopSpec.MASTHEAD_TOP + DesktopSpec.MASTHEAD))
                .drawBehind { if (sheet.value > 0f) drawRect(colors.paper, alpha = sheet.value) }
                .testTag(if (solid) "desktop-masthead-solid" else "desktop-masthead"),
        ) {

            Box(Modifier.padding(start = Guga.dimens.margin, end = if (systemLeft) Guga.dimens.margin else Guga.rem(DesktopSpec.MASTHEAD_END), top = Guga.rem(DesktopSpec.MASTHEAD_TOP)).fillMaxWidth().height(Guga.rem(DesktopSpec.MASTHEAD))) {
                Masthead(
                    volume = "VOL. ${today.volume}", date = today.date, issue = today.volume,
                    dateSlot = { com.gugaart.ui.screens.me.RankChip(today.date, it) },
                    leadingInset = if (systemLeft) maxOf(0.dp, host.leadingInsetPx.dp - Guga.dimens.margin) else 0.dp,
                    contentAlpha = if (host.active) 1f else DesktopSpec.INACTIVE_ALPHA,
                )

                val press = rememberPressState()
                val reprint = nav.onReprint
                if (reprint != null) {
                    Box(Modifier.padding(start = if (systemLeft) maxOf(0.dp, host.leadingInsetPx.dp - Guga.dimens.margin) else 0.dp).width(Guga.rem(DesktopSpec.VOL_HIT)).fillMaxHeight().deskFocusRing(press).pressable(press, label = "刷新首页", onClick = reprint).testTag("desktop-reprint"))
                }
            }

            if (!systemLeft) WindowKeys(Modifier.align(Alignment.TopEnd))
        }
    }
    Box(modifier.fillMaxWidth()) {
        if (controls != null) controls.DragArea(Modifier.fillMaxWidth()) { band() } else band()
    }
}


@Composable
fun WindowKeys(modifier: Modifier = Modifier) {
    val controls = LocalGraph.current.deps.windowControls
    Row(modifier.testTag("window-keys")) {
        WindowKey(0, "最小化") { controls?.minimize() }
        WindowKey(1, if (controls?.maximized == true) "还原" else "最大化") { controls?.toggleMaximize() }
        WindowKey(2, "关闭") { controls?.close() }
    }
}


private val CLOSE_HOVER = Color(0xFFC42B1C)

@Composable
private fun WindowKey(kind: Int, label: String, onClick: () -> Unit) {
    val close = kind == 2
    val colors = Guga.colors
    val press = rememberPressState()
    var hover by remember { mutableStateOf(false) }
    Box(
        Modifier
            .width(Guga.rem(DesktopSpec.WINDOW_KEY))
            .height(Guga.rem(DesktopSpec.WINDOW_KEY_H))
            .background(if (!hover) Color.Transparent else if (close) CLOSE_HOVER else colors.ink.copy(alpha = 0.14f))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.type == PointerEventType.Enter) hover = true
                        if (e.type == PointerEventType.Exit) hover = false
                    }
                }
            }
            .pressable(press, label = label, focusable = false, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {

        Box(
            Modifier.width(Guga.rem(1f)).height(Guga.rem(1f)).drawBehind {
                val w = 1.dp.toPx()
                val ink = colors.ink
                when (kind) {
                    0 -> drawLine(ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w)
                    1 -> drawRect(ink, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
                    else -> {
                        drawLine(ink, Offset(0f, 0f), Offset(size.width, size.height), w)
                        drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), w)
                    }
                }
            },
        )
    }
}







@Composable
fun DesktopPage(
    modifier: Modifier = Modifier,
    bleed: Boolean = false,
    scroll: ScrollState = rememberScrollState(LocalPreset.current.scroll),
    bottom: Dp = 64.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val nav = LocalWideNav.current
    val on = LocalOnTop.current
    WhileOnTop(bleed) {
        nav.bleed = bleed
        onDispose { nav.bleed = false }
    }

    LaunchedEffect(scroll, nav, on) { if (on) androidx.compose.runtime.snapshotFlow { scroll.value }.collect { nav.scrollPx = it.toFloat() } }
    WhileOnTop {
        nav.scrollPx = scroll.value.toFloat()
        onDispose { nav.scrollPx = 0f }
    }
    Column(modifier.fillMaxSize().verticalScroll(scroll).testTag("desktop-page")) {
        if (!bleed) Spacer(Modifier.height(Guga.rem(DesktopSpec.CONTENT_TOP)))
        content()
        Spacer(Modifier.height(bottom))
    }
}


@Composable
fun DesktopComing(today: Today, name: String) {
    DesktopPage {
        com.gugaart.ui.components.StateView("state-coming", "摆稿纸", "功能开发中", "「$name」暂未开放")
    }
}
