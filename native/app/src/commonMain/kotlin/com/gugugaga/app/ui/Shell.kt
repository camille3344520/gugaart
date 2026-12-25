package com.gugugaga.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.AuthStep
import com.gugugaga.app.nav.CHORD_MS
import com.gugugaga.app.nav.KeyLike
import com.gugugaga.app.nav.MobileTab
import com.gugugaga.app.nav.NavKeys
import com.gugugaga.app.nav.NavLayout
import com.gugugaga.app.nav.NavLibrary
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.ShortcutAction
import com.gugugaga.app.nav.TargetLike
import com.gugugaga.app.nav.authStep
import com.gugugaga.app.nav.holdLaunchLink
import com.gugugaga.app.nav.isDetailPath
import com.gugugaga.app.nav.isDiscoverPath
import com.gugugaga.app.nav.isRootPath
import com.gugugaga.app.nav.showsBack
import com.gugugaga.app.nav.isSearchPath
import com.gugugaga.app.nav.libraryIconKind
import com.gugugaga.app.nav.navLayoutFor
import com.gugugaga.app.nav.pageTransitionKey
import com.gugugaga.app.nav.pathForMobileTab
import com.gugugaga.app.nav.pathForNavKey
import com.gugugaga.app.nav.resolveMobileTab
import com.gugugaga.app.nav.resolveShortcut
import com.gugugaga.app.nav.shortcutHint
import com.gugugaga.app.nav.tabDirection
import com.gugugaga.app.nav.topMenuEntries
import com.gugugaga.app.nav.MOBILE_TABS
import com.gugugaga.app.nav.mobileTabForPath
import com.gugugaga.app.session.SessionStatus
import com.gugugaga.ds.components.BottomTabBar
import com.gugugaga.ds.components.TabItem
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.delay
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.gugugaga.ds.focus.BandBringIntoViewSpec
import com.gugugaga.ds.focus.ENTRY_SETTLE_MS
import com.gugugaga.ds.focus.EntryFocus
import com.gugugaga.ds.focus.ROUTE_DEFAULT_KEY
import com.gugugaga.ds.focus.RemoteKey
import com.gugugaga.ds.focus.decideEntryFocus
import com.gugugaga.ds.focus.remoteKeyOf
import kotlinx.coroutines.launch
import kotlin.math.abs






@Stable
class ShellState {
    var scrolled by mutableStateOf(false)
        private set
    var collapsed by mutableStateOf(false)
    private var last = 0


    var scrollPx by mutableStateOf(0)
        private set

    fun onScroll(valuePx: Int, thresholdPx: Int, collapsePx: Int) {
        scrolled = valuePx > thresholdPx
        scrollPx = valuePx
        val delta = valuePx - last
        last = valuePx
        if (valuePx <= 0) collapsed = false
        else if (delta > 0 && valuePx > collapsePx) collapsed = true
        else if (delta < -2) collapsed = false
    }

    fun reset() {
        scrolled = false
        scrollPx = 0
        collapsed = false
        last = 0
    }
}

val LocalShell = compositionLocalOf { ShellState() }


@Stable
data class PageInsets(val top: Dp = 0.dp, val bottom: Dp = 0.dp)

val LocalPageInsets = compositionLocalOf { PageInsets() }





@Composable
fun Page(
    modifier: Modifier = Modifier,
    maxWidth: Dp? = null,
    scroll: ScrollState = rememberScrollState(),
    padTop: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shell = LocalShell.current
    val ins = LocalPageInsets.current
    val d = GuguTheme.dimens
    val density = LocalDensity.current
    LaunchedEffect(scroll) {
        val th = with(density) { 8.dp.roundToPx() }
        val col = with(density) { 64.dp.roundToPx() }
        snapshotFlow { scroll.value }.collect { shell.onScroll(it, th, col); ScrollProbe.report(it) }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { shell.reset() } }
    Box(Modifier.fillMaxSize().verticalScroll(scroll), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier
                .then(if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier)
                .fillMaxWidth()
                .padding(top = if (padTop) ins.top else 0.dp, bottom = ins.bottom, start = d.pagePad + d.safeX, end = d.pagePad + d.safeX),
            content = content,
        )
    }
}


@Composable
fun Splash(label: String = "正在加载…") {
    val c = GuguTheme.colors
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        com.gugugaga.ds.components.Spinner(GuguTheme.dimens.r(1.75f), c.textDim)
    }
}


internal fun isFocusEntryKey(key: Key): Boolean =
    key == Key.DirectionUp || key == Key.DirectionDown || key == Key.DirectionLeft || key == Key.DirectionRight







internal fun Modifier.arrowsEnterThePage(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    var self by remember { mutableStateOf(false) }
    this
        .onPreviewKeyEvent { e ->
            if (self && e.type == KeyEventType.KeyDown && isFocusEntryKey(e.key)) focusManager.moveFocus(FocusDirection.Next) else false
        }
        .onFocusChanged { self = it.isFocused }
}








internal fun Modifier.arrowsMoveFocus(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    this.onKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return@onKeyEvent false
        val direction = when (e.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            else -> return@onKeyEvent false
        }
        focusManager.moveFocus(direction)
    }
}





internal fun sessionInFlux(status: SessionStatus, signedIn: Boolean): Boolean =
    status == SessionStatus.Restoring || (status == SessionStatus.SignedIn) != signedIn









@Composable
fun Shell() {
    val g = LocalGraph.current
    val deps = g.deps
    val status by g.session.status.collectAsState()
    val session by g.session.session.collectAsState()
    val route = g.nav.route
    val pathname = g.nav.pathname
    val signedIn = session != null



    val restoring = sessionInFlux(status, signedIn)
    val discover = isDiscoverPath(pathname)



    var heldLink by remember { mutableStateOf(holdLaunchLink(g.launchPath)) }


    val step = authStep(route, g.nav.path, status, signedIn, discover, g.returnTo, heldLink)
    LaunchedEffect(step) {
        when (step) {
            is AuthStep.Hold, is AuthStep.Stay -> Unit
            is AuthStep.ToDiscover -> {
                g.returnTo = step.remember
                g.nav.replace(Route.Discover)
            }
            is AuthStep.ResumeLink -> {
                heldLink = null
                if (g.nav.path != step.path) g.nav.replace(step.path)
            }
            is AuthStep.LeaveLogin -> g.nav.replace(step.path).also { g.returnTo = null }
        }
    }

    LaunchedEffect(route, signedIn) {
        if (signedIn && heldLink != null && g.nav.path == heldLink) heldLink = null
    }

    val keys = Modifier.onPreviewKeyEvent { e ->

        if (e.type == KeyEventType.KeyDown) g.focus.keyPresses++
        false
    }.onKeyEvent { e ->


        if (e.type == KeyEventType.KeyUp && remoteKeyOf(e.key) == RemoteKey.Back && e.key != Key.Backspace) g.nav.handleBack() else false
    }.arrowsMoveFocus()

    DisposableEffect(g) {
        g.focus.onKeyFocused = { k -> if (!k.startsWith("$CORNER_ZONE/")) g.focusMemory.remember(g.nav.current.key, k) }
        onDispose { g.focus.onKeyFocused = null }
    }

    val pages = rememberSaveableStateHolder()
    val provided = remember { HashSet<Long>() }
    val stackKeys = g.nav.entryKeys()
    LaunchedEffect(stackKeys) {
        val live = stackKeys.toSet()
        provided.filter { it !in live }.forEach { pages.removeState(it); provided.remove(it) }
        g.focusMemory.retain(live)
    }

    val shellFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { shellFocus.requestFocus() } }


    var rootHasFocus by remember { mutableStateOf(false) }
    val tvShell = deps.uiMode == com.gugugaga.ds.theme.UiMode.Tv
    val rootFocusManager = LocalFocusManager.current
    LaunchedEffect(tvShell) {
        if (!tvShell) return@LaunchedEffect
        snapshotFlow { rootHasFocus }.collect { has ->
            if (has) return@collect
            delay(RESCUE_DELAY_MS)
            if (rootHasFocus || g.back.size > 0) return@collect
            if (runCatching { shellFocus.requestFocus() }.getOrDefault(false)) rootFocusManager.moveFocus(FocusDirection.Next)
        }
    }
    val contextMenuState = rememberItemContextMenuState()
    CompositionLocalProvider(LocalItemContextMenu provides contextMenuState) {
        Box(Modifier.fillMaxSize().then(keys).trackRightClicks(contextMenuState).onFocusChanged { rootHasFocus = it.hasFocus }.focusRequester(shellFocus).arrowsEnterThePage().focusable()) {
        val controls = deps.windowControls

        val player = route is Route.Play && signedIn && !restoring


        val framed = !restoring && route !is Route.Login && (signedIn || discover) && !player
        val ownBar = deps.uiMode == com.gugugaga.ds.theme.UiMode.Desktop && (framed || player)

        Box(Modifier.fillMaxSize().padding(top = if (controls != null && !player && !ownBar) 36.dp else 0.dp)) {
            when {
                restoring -> Splash()


                route is Route.Login -> if (signedIn && !route.switch) Splash() else PageCrashGuard(g.nav.current.key) { LoginPage(route) }
                !signedIn && !discover -> Splash()
                route is Route.Play -> PageCrashGuard(g.nav.current.key) { com.gugugaga.app.player.PlayPage(route) }
                else -> Frame(signedOut = !signedIn) { content ->
                    val key = g.nav.current.key
                    provided.add(key)
                    pages.SaveableStateProvider(key) { PageCrashGuard(key) { content() } }
                }
            }
        }

        if (controls != null && !controls.fullscreen && !ownBar) {
            if (player) HoverReveal(Modifier.align(Alignment.TopStart)) { TitleBar(controls) } else TitleBar(controls, Modifier.align(Alignment.TopStart))
        }
            ItemContextMenuHost(contextMenuState)
        }
    }
}


@Composable
private fun HoverReveal(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val a by animateFloatAsState(if (hovered) 1f else 0f, tween(160), label = "titleReveal")
    Box(
        modifier.fillMaxWidth().height(36.dp)
            .hoverable(source)
            .graphicsLayer { alpha = a }
            .background(Color.Black.copy(alpha = 0.6f)),
    ) { content() }
}

@Composable
internal fun rememberLibraryViews(): List<NavLibrary> {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val views by produceState(emptyList<NavLibrary>(), session?.serverId, session?.userId) {
        val s = session
        if (s == null) {
            value = emptyList()
            return@produceState
        }

        try {
            value = s.client.getViewList().map { NavLibrary(it.id, it.name, it.collectionType) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }
    return views
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Frame(signedOut: Boolean, pageState: @Composable (content: @Composable () -> Unit) -> Unit) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val uiMode = g.deps.uiMode
    val layout = navLayoutFor(uiMode)
    val nav = g.nav
    val pathname = nav.pathname
    val session by g.session.session.collectAsState()
    val shell = remember { ShellState() }
    val views = rememberLibraryViews()
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    val titleBar = if (g.deps.windowControls != null) 0.dp else 0.dp
    val immersive = com.gugugaga.app.nav.isImmersiveRoute(nav.route)


    val libraryKeys = remember(views) { topMenuEntries(views).filter { it.key.startsWith("lib:") }.map { it.key } }
    val shortcutsOn = uiMode == com.gugugaga.ds.theme.UiMode.Desktop && !signedOut
    var armed by remember { mutableStateOf(false) }
    var armSeq by remember { mutableStateOf(0) }
    LaunchedEffect(armSeq) { if (armed) { delay(CHORD_MS); armed = false } }
    val run: (ShortcutAction) -> Unit = { a ->
        when (a) {
            ShortcutAction.Search -> {
                if (!isSearchPath(pathname)) nav.navigate(Route.Search())
                g.requestSearchFocus()
            }
            is ShortcutAction.Goto -> if (pathForNavKey(a.key) != nav.path) nav.navigate(pathForNavKey(a.key))
        }
    }
    val shortcuts = if (!shortcutsOn) Modifier else Modifier.onKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
        val like = e.toKeyLike() ?: return@onKeyEvent false
        val r = resolveShortcut(like, if (g.isTyping) TargetLike(tagName = "INPUT", type = "text") else null, armed, libraryKeys)
        if (r.armed != armed) { armed = r.armed; if (r.armed) armSeq++ }
        r.action?.let(run)
        r.consume
    }


    val tab: MobileTab? = resolveMobileTab(pathname, nav.lastTab)
    val searching = isSearchPath(pathname)


    val transKey = pageTransitionKey(pathname)
    var prev by remember { mutableStateOf(Triple(transKey, mobileTabForPath(pathname), 0)) }
    val dir = if (prev.first != transKey) tabDirection(prev.second, mobileTabForPath(pathname)) else prev.third
    LaunchedEffect(transKey) { prev = Triple(transKey, mobileTabForPath(pathname) ?: prev.second, dir) }

    val chromeHeight = when (layout) {
        NavLayout.Top -> if (d.isTv) d.safeY + d.space3 + d.r(3f) + d.space2 else d.space3 + d.r(2.5f) + d.space2
        NavLayout.Bottom -> topInset + d.r(3.75f)
    }
    val insets = when (layout) {
        NavLayout.Top -> PageInsets(
            top = if (immersive && !d.isTv) 0.dp else chromeHeight,
            bottom = if (d.isTv) d.safeY else 0.dp,
        )
        NavLayout.Bottom -> PageInsets(
            top = if (immersive) 0.dp else chromeHeight,
            bottom = bottomInset + d.r(8f),
        )
    }

    val fadeScrollDp = with(androidx.compose.ui.platform.LocalDensity.current) { shell.scrollPx.toDp() }
    val chromeFade by animateFloatAsState(
        if (chromeFadeActive(shell.scrolled, uiMode, immersive, fadeScrollDp)) 1f else 0f,
        tween(180), label = "chromeFade",
    )

    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        .let { if (it > 0.dp) it else ChromeFade.STATUS_PHONE_FALLBACK }



    val frameFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var frameHasFocus by remember { mutableStateOf(false) }
    var frameSelf by remember { mutableStateOf(false) }
    LaunchedEffect(nav.path) { if (!frameHasFocus) runCatching { frameFocus.requestFocus() } }


    val tv = uiMode == com.gugugaga.ds.theme.UiMode.Tv
    val pageFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    DisposableEffect(g, pageFocus) {
        g.enterPage = { runCatching { pageFocus.requestFocus() }.getOrDefault(false) }
        onDispose { g.enterPage = null }
    }
    var pageHasFocus by remember { mutableStateOf(false) }
    val menuOpen = remember { mutableStateOf(false) }
    val entryKey = nav.current.key
    LaunchedEffect(entryKey, tv) {
        if (!tv) return@LaunchedEffect
        runEntryFocus(g, entryKey, { pageHasFocus }) { runCatching { pageFocus.requestFocus() } }
    }
    LaunchedEffect(tv) {
        if (!tv) return@LaunchedEffect

        snapshotFlow { frameHasFocus && !frameSelf }.collect { inside ->
            if (inside) return@collect
            delay(RESCUE_DELAY_MS)
            if ((frameHasFocus && !frameSelf) || g.back.size > 0) return@collect
            rescueFocus(g) { runCatching { pageFocus.requestFocus() } }
        }
    }
    val remote = if (!tv || signedOut) Modifier else Modifier.onKeyEvent { e ->

        if (remoteKeyOf(e.key) != RemoteKey.Menu) return@onKeyEvent false
        if (e.type == KeyEventType.KeyUp) menuOpen.value = !menuOpen.value
        true
    }


    val desktop = uiMode == com.gugugaga.ds.theme.UiMode.Desktop

    val imeSwitch = remember(g) { ImeShortcutSwitch { on -> g.deps.player?.shortcutKeys(on) } }
    LaunchedEffect(shortcutsOn, g.isTyping) { imeSwitch.set(wantsShortcutKeys(shortcutsOn, g.isTyping)) }
    DisposableEffect(imeSwitch) { onDispose { imeSwitch.release() } }
    val desktopBar = remember { DesktopBarState() }

    val cornerSlots = remember { CornerSlots() }
    val host = com.gugugaga.ds.glass.LocalGlassHost.current



    val contentBackdrop = com.gugugaga.ds.glass.rememberContentBackdrop()
    Box(
        Modifier.fillMaxSize().then(shortcuts).then(remote)
            .onFocusChanged { frameHasFocus = it.hasFocus; frameSelf = it.isFocused }
            .focusRequester(frameFocus).arrowsEnterThePage().focusable(),
    ) {
        val bring = if (tv) BandBringIntoViewSpec(TV_SCROLL_BAND) else LocalBringIntoViewSpec.current
        CompositionLocalProvider(com.gugugaga.ds.physics.LocalSecondaryClickIsLongClick provides desktop, LocalShell provides shell, LocalPageInsets provides insets, LocalBringIntoViewSpec provides bring, LocalDesktopBar provides if (desktop) desktopBar else null, LocalCornerSlots provides if (tv || uiMode == com.gugugaga.ds.theme.UiMode.Phone) cornerSlots else null) {
            com.gugugaga.ds.glass.ContentBackdropBox(contentBackdrop, Modifier.fillMaxSize()) {





                com.gugugaga.ds.glass.GlassUnderlay(contentBackdrop, Modifier.fillMaxSize()) {

                    PageWashLayer(LocalBackdrop.current, Modifier.fillMaxSize())
                    AtmosphereLayer(LocalAtmosphere.current, Modifier.fillMaxSize())
                }
                PageEnter(transKey, dir) {

                    Box(
                        Modifier.fillMaxSize().onFocusChanged { pageHasFocus = it.hasFocus }.focusRequester(pageFocus).focusGroup()


                            .then(if (uiMode == com.gugugaga.ds.theme.UiMode.Phone) Modifier.fadeUnderStatusBar(statusInset, chromeFade) else Modifier)
                            .then(ChromeFade.desktopBarFadeForTest?.let { Modifier.fadeUnderDesktopBar(it) } ?: Modifier),
                    ) {

                        com.gugugaga.ds.glass.PageGlassArea(contentBackdrop) { pageState { RoutePage(signedOut) } }
                    }
                }
            }
        }



        when {
            desktop -> {
                val entries = remember(views, signedOut) {
                    topMenuEntries(if (signedOut) emptyList() else views).filter { !signedOut || it.key == NavKeys.HOME }.map { e ->
                        NavMenuEntry(
                            key = e.key, label = e.label, icon = navIcon(e.key, e.kind),
                            hint = if (shortcutsOn) shortcutHint(e.key, libraryKeys) else null,
                            onSelect = { nav.navigate(com.gugugaga.app.nav.parseRoute(pathForNavKey(e.key))) },
                        )
                    }
                }

                val title = when {
                    nav.route is Route.Home -> session?.serverName ?: if (signedOut) "发现" else null
                    else -> null
                }
                DesktopTopBar(
                    nav = nav,
                    root = !showsBack(pathname, nav.canGoBack, NavLayout.Top),
                    signedOut = signedOut,
                    scrolled = shell.scrolled,
                    immersive = immersive,
                    title = title,
                    entries = entries,
                    session = session,
                    controls = g.deps.windowControls,
                    contentBackdrop = contentBackdrop,
                    sideOpen = menuOpen,
                    pageActions = desktopBar.pageActions,
                    barCenter = desktopBar.center,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
            layout == NavLayout.Top -> {
                val entries = remember(views, signedOut, uiMode) {
                    topMenuEntries(if (signedOut) emptyList() else views).filter { !signedOut || it.key == NavKeys.HOME }.map { e ->
                        NavMenuEntry(
                            key = e.key,
                            label = if (e.key == NavKeys.HOME && signedOut) "发现" else e.label,
                            icon = navIcon(e.key, e.kind),
                            hint = if (shortcutsOn) shortcutHint(e.key, libraryKeys) else null,
                            onSelect = { nav.navigate(if (e.key == NavKeys.HOME && signedOut) Route.Discover else com.gugugaga.app.nav.parseRoute(pathForNavKey(e.key))) },
                        )
                    }
                }

                CompositionLocalProvider(com.gugugaga.ds.glass.LocalContentBackdrop provides (if (tv) contentBackdrop else null)) {
                CornerNav(
                    nav = nav,
                    root = !showsBack(pathname, nav.canGoBack, NavLayout.Top),
                    signedOut = signedOut,
                    scrolled = shell.scrolled,
                    menu = entries,
                    session = session,
                    menuOpen = menuOpen,
                    center = if (tv) cornerSlots.center else null,
                    trailing = if (tv) cornerSlots.trailing else null,
                    modifier = Modifier.align(Alignment.TopStart).padding(
                        top = d.safeY + d.space3,
                        start = d.safeX + if (uiMode == com.gugugaga.ds.theme.UiMode.Desktop) d.space3 else 0.dp,
                        end = d.safeX + if (uiMode == com.gugugaga.ds.theme.UiMode.Desktop) d.space3 else 0.dp,
                    ),
                )
                }
            }
            else -> {




                CompositionLocalProvider(com.gugugaga.ds.glass.LocalContentBackdrop provides contentBackdrop) {
                    if (!signedOut && !isDetailPath(pathname)) MobileFloat(nav, !showsBack(pathname, nav.canGoBack, NavLayout.Bottom), session, topInset, Modifier.align(Alignment.TopStart), center = cornerSlots.center, trailing = cornerSlots.trailing)
                    if (!(isDetailPath(pathname) && immersive)) {
                        val tabs = remember(signedOut) {
                            (if (signedOut) listOf(MobileTab.Home) else MOBILE_TABS).map { TabItem(it.key, if (it == MobileTab.Home && signedOut) "发现" else it.label, it.icon) }
                        }



                        var searchOpen by remember { mutableStateOf(false) }
                        var searchText by remember { mutableStateOf("") }
                        val collapseSearch = { searchOpen = false; searchText = "" }

                        val backDispatcher = com.gugugaga.ds.focus.LocalBackDispatcher.current
                        DisposableEffect(searchOpen, backDispatcher) {
                            val pop = if (searchOpen) backDispatcher.push { collapseSearch(); true } else null
                            onDispose { pop?.invoke() }
                        }
                        LaunchedEffect(pathname) { if (searchOpen) collapseSearch() }
                        BottomTabBar(
                            items = tabs,
                            activeKey = tab?.key,
                            onSelect = { k -> collapseSearch(); MobileTab.entries.firstOrNull { it.key == k }?.let { nav.navigate(pathForMobileTab(it)) } },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + d.space3),
                            onSearch = if (signedOut) null else ({ if (searching) g.requestSearchFocus() else searchOpen = true }),
                            collapsed = if (searching) false else shell.collapsed,
                            onExpand = { shell.collapsed = false },
                            searchSelected = searching,
                            searchExpanded = searchOpen && !searching,
                            searchQuery = searchText,
                            onSearchQueryChange = if (signedOut) null else ({ q -> searchText = q }),
                            onSearchCollapse = { collapseSearch() },
                            onSearchSubmit = { q ->
                                val term = q.trim()
                                collapseSearch()
                                if (term.isNotEmpty()) nav.navigate(Route.Search(term)) else nav.navigate(Route.Search())
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun navIcon(key: String, kind: com.gugugaga.app.nav.LibraryIconKind?): GuguIcon = when {
    key == NavKeys.HOME -> GuguIcon.House
    key == NavKeys.FAVORITES -> GuguIcon.Heart
    key == NavKeys.SEARCH -> GuguIcon.Search
    key == NavKeys.HISTORY -> GuguIcon.History
    key == NavKeys.SETTINGS -> GuguIcon.Settings
    kind != null -> libraryGlyph(kind)
    else -> GuguIcon.FolderOpen
}


fun libraryGlyph(kind: com.gugugaga.app.nav.LibraryIconKind): GuguIcon = when (kind) {
    com.gugugaga.app.nav.LibraryIconKind.Movies -> GuguIcon.Film
    com.gugugaga.app.nav.LibraryIconKind.TvShows -> GuguIcon.Tv
    com.gugugaga.app.nav.LibraryIconKind.Music -> GuguIcon.Music
    com.gugugaga.app.nav.LibraryIconKind.MusicVideos -> GuguIcon.ListVideo
    com.gugugaga.app.nav.LibraryIconKind.HomeVideos -> GuguIcon.Video
    com.gugugaga.app.nav.LibraryIconKind.BoxSets -> GuguIcon.Layers
    com.gugugaga.app.nav.LibraryIconKind.Playlists -> GuguIcon.ListVideo
    com.gugugaga.app.nav.LibraryIconKind.Photos -> GuguIcon.Image
    com.gugugaga.app.nav.LibraryIconKind.Books -> GuguIcon.ScrollText
    com.gugugaga.app.nav.LibraryIconKind.Folder -> GuguIcon.FolderOpen
}


@Composable
private fun PageEnter(key: String, dir: Int, content: @Composable () -> Unit) {
    val reduce = GuguTheme.current.motion.reducedMotion
    var first by remember { mutableStateOf(true) }
    val a = remember(key) { Animatable(if (first || reduce) 1f else 0f) }
    LaunchedEffect(key) {
        first = false
        a.animateTo(1f, tween(320, easing = PressConfig.EaseSpring))
    }
    val shift = with(LocalDensity.current) { 28.dp.toPx() }



    Box(
        Modifier.fillMaxSize()
            .offset { androidx.compose.ui.unit.IntOffset(kotlin.math.round(dir * shift * (1f - a.value)).toInt(), 0) }
            .graphicsLayer { alpha = a.value },
    ) { content() }
}


@Composable
private fun RoutePage(signedOut: Boolean) {
    val g = LocalGraph.current


    if (!signedOut) when (g.nav.route) {
        is Route.Search, is Route.Settings, is Route.Servers, is Route.History, is Route.Browse -> UsePageWash()
        else -> Unit
    }
    when (val r = g.nav.route) {
        is Route.Home -> HomePage()
        is Route.Discover -> DiscoverPage()
        is Route.Search -> SearchPage(r)
        is Route.Settings -> SettingsPage(r.section)
        is Route.Servers -> ServersPage()
        is Route.History -> HistoryPage(r)
        is Route.Library -> LibraryPage(r)
        is Route.Browse -> BrowsePage(r)
        is Route.Item -> ItemPage(r.id)
        is Route.Play -> com.gugugaga.app.player.PlayPage(r)
        is Route.Login -> Splash()
        is Route.NotFound -> NotFoundPage()
    }
}


internal const val CORNER_ZONE = "corner"


internal fun chromeFadeActive(scrolled: Boolean, uiMode: com.gugugaga.ds.theme.UiMode, immersive: Boolean, scrollDp: androidx.compose.ui.unit.Dp = androidx.compose.ui.unit.Dp.Infinity): Boolean {

    return scrolled && uiMode == com.gugugaga.ds.theme.UiMode.Phone
}


internal const val TV_SCROLL_BAND = 0.16f


private const val ENTRY_POLL_MS = 40L


private const val RESCUE_DELAY_MS = 120L






private suspend fun runEntryFocus(g: AppGraph, entry: Long, pageHasFocus: () -> Boolean, enterPage: () -> Unit) {
    val presses = g.focus.keyPresses
    var elapsed = 0L
    var fellBack = false
    while (true) {
        val mem = g.focusMemory.recall(entry)
        val decision = if (g.back.size > 0) EntryFocus.Wait else decideEntryFocus(
            moved = g.focus.keyPresses != presses,
            elapsedMs = elapsed,
            memoryKey = mem,
            memoryReady = mem != null && g.focus.isAttached(mem),
            defaultReady = g.focus.isAttached(ROUTE_DEFAULT_KEY),
            focusInPage = pageHasFocus(),
            alreadyFellBack = fellBack,
        )
        when (decision) {
            EntryFocus.Done -> return
            EntryFocus.Memory -> if (g.focus.request(mem!!)) return
            EntryFocus.Default -> if (g.focus.request(ROUTE_DEFAULT_KEY)) return
            EntryFocus.FirstInPage -> { fellBack = true; if (!pageHasFocus()) enterPage() }
            EntryFocus.Wait -> {}
        }
        if (elapsed > ENTRY_SETTLE_MS) return
        delay(ENTRY_POLL_MS)
        elapsed += ENTRY_POLL_MS
    }
}


private fun rescueFocus(g: AppGraph, enterPage: () -> Unit) {
    val last = g.focus.lastFocusedKey
    if (last != null && !last.startsWith("$CORNER_ZONE/") && g.focus.request(last)) return
    if (g.focus.request(ROUTE_DEFAULT_KEY)) return
    enterPage()
}


private fun KeyEvent.toKeyLike(): KeyLike? {
    val name = keyName(key) ?: return null
    return KeyLike(name, ctrlKey = isCtrlPressed, metaKey = isMetaPressed, altKey = isAltPressed, shiftKey = isShiftPressed, repeat = false)
}

private val LETTERS = ("abcdefghijklmnopqrstuvwxyz").toList().zip(
    listOf(Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M, Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z),
).associate { (ch, k) -> k to ch.toString() }

private val DIGITS = mapOf(
    Key.Zero to "0", Key.One to "1", Key.Two to "2", Key.Three to "3", Key.Four to "4", Key.Five to "5", Key.Six to "6", Key.Seven to "7", Key.Eight to "8", Key.Nine to "9",
    Key.NumPad0 to "0", Key.NumPad1 to "1", Key.NumPad2 to "2", Key.NumPad3 to "3", Key.NumPad4 to "4", Key.NumPad5 to "5", Key.NumPad6 to "6", Key.NumPad7 to "7", Key.NumPad8 to "8", Key.NumPad9 to "9",
)


fun keyName(k: Key): String? = LETTERS[k] ?: DIGITS[k] ?: when (k) {
    Key.Slash, Key.NumPadDivide -> "/"
    Key.ShiftLeft, Key.ShiftRight -> "Shift"
    else -> null
}
