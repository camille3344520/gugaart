package com.gugaart.ui.tv

import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.StateView
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.platform.localUtcOffsetMs
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.ENTRY_SETTLE_MS
import com.gugugaga.ds.focus.EntryFocus
import com.gugugaga.ds.focus.ROUTE_DEFAULT_KEY
import com.gugugaga.ds.focus.RemoteKey
import com.gugugaga.ds.focus.decideEntryFocus
import com.gugugaga.ds.focus.remoteKeyOf
import com.gugugaga.ds.physics.PressState
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.ExperimentalTime







object TvSpec {
    val LEFT = 136.dp
    val RIGHT = 96.dp
    val TOP = 40.dp
    val BOTTOM = 48.dp

    val RAIL_LEFT = 28.dp
    val RAIL_WIDTH = 76.dp

    val RAIL_OPEN_WIDTH = 404.dp
    val RAIL_OPEN_HEIGHT = 836.dp

    val POSTER = 214.dp
    val POSTER_GAP = 32.dp
    val ROW_GAP = 36.dp

    val RESUME_W = 312.dp
    val EPISODE_W = 400.dp
    val PERSON_W = 170.dp

    const val SCRIM_ALPHA = 0.62f
}


const val TV_RAIL_ZONE = "tv-rail"
const val TV_MENU_ZONE = "tv-menu"


private const val ENTRY_POLL_MS = 40L
private const val RESCUE_DELAY_MS = 120L





@Stable
class TvShellState {

    var rootHasFocus by mutableStateOf(false)
    var rootSelf by mutableStateOf(false)
    val rootFocus = FocusRequester()


    var pageHasFocus by mutableStateOf(false)
    val pageFocus = FocusRequester()


    var railPresent by mutableStateOf(false)

    var homeActive: Boolean = true

    var skipNextLift: Boolean = false


    internal var stage: com.gugaart.ui.presswork.IssueStage? = null


    internal var pageArt: com.gugaart.ui.tv.detail.TvPageArt? = null

    internal var playedCard: com.gugaart.ui.data.Title? = null


    fun playCard(g: AppGraph, t: com.gugaart.ui.data.Title) {
        playedCard = t
        g.play(t.id, t.positionSec?.times(1000))
    }


    internal var addsServer by mutableStateOf(false)

    var sideTone: androidx.compose.ui.graphics.Color? by mutableStateOf(null)

    internal var pagesPicture: androidx.compose.ui.graphics.layer.GraphicsLayer? = null





    private var stopgap = false
    private var stopgapKey: String? = null


    internal val onStopgap: Boolean get() = stopgap || stopgapKey != null


    internal fun focusFirst(): Boolean {
        stopgap = true
        return runCatching { pageFocus.requestFocus() }.getOrDefault(false).also { if (!it) stopgap = false }
    }


    internal fun leaveStopgap() {
        stopgap = false
        stopgapKey = null
    }


    internal fun remembers(key: String): Boolean {
        if (!stopgap) {
            stopgapKey = null
            return true
        }
        stopgap = false
        stopgapKey = key
        return false
    }


    internal fun settleFocus(graph: AppGraph) {
        stopgap = false
        stopgapKey?.let { if (graph.focus.lastFocusedKey == it) graph.focusMemory.remember(entry, it) }
        stopgapKey = null
    }


    var railReturn: PressState? = null


    var onMenu: (() -> Boolean)? = null
    var focusedLongClick: (() -> Unit)? = null


    val okHold = TvOkHold()


    var focusedPicture: androidx.compose.ui.geometry.Rect? = null


    var modals by mutableIntStateOf(0)


    var entry: Long = 0L


    var presetUsed = false


    fun menuKey() {
        if (!TvServerPanel.open && onMenu?.invoke() == true) return
        focusedLongClick?.invoke()
    }
}









class TvOkHold {
    private var key: Key? = null
    private var origin: PressState? = null
    private var longFired = false
    private var swallowAll = false


    fun onKey(k: Key, down: Boolean): Boolean {
        if (down) {
            if (key == null) {
                key = k
                origin = null
                longFired = false
                swallowAll = false
                return false
            }
            return k == key && spent()
        }
        if (k != key) return false
        val eat = spent()
        reset()
        return eat
    }


    fun longPressFired(from: PressState, pressedKey: Key? = null, swallowRemaining: Boolean = false) {
        if (key == null) {
            if (pressedKey != null) key = pressedKey else return
        }
        longFired = true
        origin = from
        if (swallowRemaining) swallowAll = true
    }


    fun reset() {
        key = null
        origin = null
        longFired = false
        swallowAll = false
    }

    private fun spent() = longFired && (swallowAll || origin?.focused != true)
}


internal fun isOkKey(k: Key) = k == Key.Enter || k == Key.NumPadEnter || k == Key.DirectionCenter || k == Key.Spacebar




object TvProbe {
    var nav: WideNav? = null
        internal set
}


val WideNav.tv: TvShellState
    get() = (shell as? TvShellState) ?: TvShellState().also { shell = it }


fun WideNav.openRail(from: PressState?) {
    if (railOpen || !tv.railPresent || tv.modals > 0) return
    tv.railReturn = from
    railOpen = true
}


fun WideNav.closeRail(restore: Boolean = true) {
    if (!restore) tv.railReturn = null
    railOpen = false
}













fun Modifier.tvRoot(graph: AppGraph, wide: WideNav): Modifier = composed {
    val tv = wide.tv
    val fm = LocalFocusManager.current

    LaunchedEffect(tv) { if (!tv.rootHasFocus) runCatching { tv.rootFocus.requestFocus() } }

    val window = LocalWindowInfo.current
    LaunchedEffect(tv, window) { snapshotFlow { window.isWindowFocused }.collect { if (!it) tv.okHold.reset() } }
    this
        .onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown) {
                graph.focus.keyPresses++
                tv.settleFocus(graph)
            }
            if (isOkKey(e.key) && (e.type == KeyEventType.KeyDown || e.type == KeyEventType.KeyUp) &&
                tv.okHold.onKey(e.key, e.type == KeyEventType.KeyDown)
            ) return@onPreviewKeyEvent true

            val menu = remoteKeyOf(e.key) == RemoteKey.Menu || (e.key == Key.M && !graph.isTyping && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed)
            if (!menu) return@onPreviewKeyEvent false
            if (com.gugaart.ui.lock.AppLock.shown) return@onPreviewKeyEvent true
            if (e.type == KeyEventType.KeyUp) tv.menuKey()
            true
        }
        .onKeyEvent { e ->

            if (e.type == KeyEventType.KeyUp && tv.rootSelf && remoteKeyOf(e.key) == RemoteKey.Back && e.key != Key.Backspace) return@onKeyEvent graph.nav.handleBack()
            if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return@onKeyEvent false
            val direction = when (remoteKeyOf(e.key)) {
                RemoteKey.Up -> FocusDirection.Up
                RemoteKey.Down -> FocusDirection.Down
                RemoteKey.Left -> FocusDirection.Left
                RemoteKey.Right -> FocusDirection.Right
                else -> return@onKeyEvent false
            }
            when {

                wide.railOpen -> {
                    if (direction == FocusDirection.Right) wide.closeRail() else if (direction != FocusDirection.Left) fm.moveFocus(direction)
                    true
                }

                tv.rootSelf || !tv.rootHasFocus -> {
                    tvRescueFocus(graph, tv)
                    if ((tv.rootSelf || !tv.rootHasFocus) && direction == FocusDirection.Left) wide.openRail(null)
                    true
                }
                else -> {
                    val from = graph.focus.lastFocusedPress
                    val moved = fm.moveFocus(direction)

                    if (!moved && direction == FocusDirection.Left) wide.openRail(from)
                    true
                }
            }
        }
        .onFocusChanged {
            tv.rootHasFocus = it.hasFocus
            tv.rootSelf = it.isFocused
        }
        .focusRequester(tv.rootFocus)
}








internal fun tvRescueFocus(graph: AppGraph, tv: TvShellState) {

    if (TvServerPanel.open) return
    val last = graph.focusMemory.recall(tv.entry)
    if (last != null && graph.focus.request(last)) return
    if (graph.focus.request(ROUTE_DEFAULT_KEY)) return
    if (tv.focusFirst()) return
    runCatching { tv.rootFocus.requestFocus() }
}


internal fun moveHomeFocus(g: AppGraph, from: String, to: String) {
    val home = homeFocusEntry(g) ?: return
    if (g.focusMemory.recall(home) == from) g.focusMemory.remember(home, to)
}


private fun homeFocusEntry(g: AppGraph, tab: WideTab = WideTab.Home): Long? {
    val at = g.nav.routes().lastIndexOf(Route.Home)
    return if (at < 0) null else g.nav.entryKeys()[at] * 8L + tab.ordinal
}


internal fun setLiveFocus(g: AppGraph, key: String) {
    homeFocusEntry(g, WideTab.Discover)?.let { g.focusMemory.remember(it, key) }
}






internal fun resetToHome(g: AppGraph) {
    val key = if (com.gugaart.ui.tvbox.TvBoxHub.active == null) null else homeFocusEntry(g)?.let(g.focusMemory::recall)?.takeIf(g.focus::isAttached)
    g.nav.reset(Route.Home)
    if (key != null) homeFocusEntry(g)?.let { g.focusMemory.remember(it, key) }
}





private suspend fun runTvEntryFocus(g: AppGraph, wide: WideNav, entry: Long, preset: String?) {
    val tv = wide.tv
    val presses = g.focus.keyPresses
    var elapsed = 0L
    var fellBack = false
    if (preset != null) {
        if (preset.startsWith("$TV_RAIL_ZONE/")) {

            while (elapsed < ENTRY_SETTLE_MS && !tv.railPresent) { delay(ENTRY_POLL_MS); elapsed += ENTRY_POLL_MS }
            if (!g.focus.request(ROUTE_DEFAULT_KEY)) runCatching { tv.pageFocus.requestFocus() }
            wide.openRail(g.focus.lastFocusedPress)
            return
        }
        while (elapsed < ENTRY_SETTLE_MS && g.focus.keyPresses == presses) {
            if (g.focus.isAttached(preset) && g.focus.request(preset)) return
            delay(ENTRY_POLL_MS)
            elapsed += ENTRY_POLL_MS
        }
        elapsed = 0L
    }
    var frameTries = 0
    while (true) {
        val mem = g.focusMemory.recall(entry)
        val decision = if (tv.modals > 0 || wide.railOpen) EntryFocus.Wait else decideEntryFocus(
            moved = g.focus.keyPresses != presses,
            elapsedMs = elapsed,
            memoryKey = mem,
            memoryReady = mem != null && g.focus.isAttached(mem),
            defaultReady = g.focus.isAttached(ROUTE_DEFAULT_KEY),
            focusInPage = tv.pageHasFocus,
            alreadyFellBack = fellBack,
        )
        when (decision) {
            EntryFocus.Done -> return
            EntryFocus.Memory -> {
                tv.leaveStopgap()
                if (g.focus.request(mem!!)) return
            }
            EntryFocus.Default -> {
                tv.leaveStopgap()
                if (g.focus.request(ROUTE_DEFAULT_KEY)) return
            }
            EntryFocus.FirstInPage -> {
                fellBack = true
                if (!tv.pageHasFocus) tv.focusFirst()
            }
            EntryFocus.Wait -> {}
        }
        if (elapsed > ENTRY_SETTLE_MS) return
        if (frameTries < 3) {
            frameTries++
            withFrameNanos { }
        } else {
            delay(ENTRY_POLL_MS)
            elapsed += ENTRY_POLL_MS
        }
    }
}











@Composable
fun TvPages(route: Route, today: Today) {
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val tv = nav.tv
    val preset = LocalPreset.current
    val shared = com.gugaart.ui.screens.LocalChrome.current
    val stage = remember(shared) { com.gugaart.ui.presswork.IssueStage(shared) }
    tv.stage = stage
    val entry = g.nav.current.key * 8L + if (route == Route.Home) nav.tab.ordinal.toLong() else 7L
    tv.entry = entry
    var prevEntry by remember { mutableStateOf(entry) }
    val entryChanged = prevEntry != entry
    androidx.compose.runtime.SideEffect {
        if (prevEntry != entry) {
            prevEntry = entry
            TvPerfTiming.onBackRouteChanged(if (route == Route.Home) "Home/${nav.tab}" else route.toString())
        }
    }
    DisposableEffect(nav) {
        TvProbe.nav = nav
        onDispose { }
    }
    DisposableEffect(g, tv) {
        g.focus.onKeyFocused = { k -> if (!k.startsWith("$TV_RAIL_ZONE/") && !k.startsWith("$TV_MENU_ZONE/") && !k.startsWith("$TV_SERVERS_ZONE/") && !k.startsWith("${com.gugaart.ui.tv.phone.TV_PHONE_ZONE}/") && !k.startsWith("${com.gugaart.ui.tvbox.TV_SITES_ZONE}/") && !k.startsWith("${com.gugaart.ui.tvbox.TV_ACTION_ZONE}/")) if (tv.remembers(k)) g.focusMemory.remember(tv.entry, k) }
        onDispose { g.focus.onKeyFocused = null }
    }

    val stackKeys = g.nav.entryKeys()
    LaunchedEffect(stackKeys) { g.focusMemory.retain(stackKeys.flatMap { k -> (0L..7L).map { k * 8L + it } }) }

    DisposableEffect(entry) {
        if (tv.pageHasFocus) runCatching { tv.rootFocus.requestFocus() }
        onDispose { }
    }
    LaunchedEffect(entry) {
        val want = preset.focus?.takeIf { !tv.presetUsed }
        tv.presetUsed = true
        runTvEntryFocus(g, nav, entry, want)
    }

    LaunchedEffect(tv) {
        snapshotFlow { tv.rootHasFocus && !tv.rootSelf }.collect { inside ->
            if (inside) return@collect
            delay(RESCUE_DELAY_MS)
            if ((tv.rootHasFocus && !tv.rootSelf) || tv.modals > 0 || nav.railOpen) return@collect
            tvRescueFocus(g, tv)

            var waited = 0L
            while (tv.onStopgap && waited < ENTRY_SETTLE_MS) {
                delay(ENTRY_POLL_MS)
                waited += ENTRY_POLL_MS
                if (!tv.onStopgap || tv.modals > 0 || nav.railOpen) continue
                val to = g.focusMemory.recall(tv.entry)?.takeIf { g.focus.isAttached(it) } ?: ROUTE_DEFAULT_KEY.takeIf { g.focus.isAttached(it) } ?: continue
                tv.leaveStopgap()
                g.focus.request(to)
            }
        }
    }

    TvBack(route == Route.Home && nav.tab != WideTab.Home) { nav.tab = WideTab.Home }

    val tvbox = com.gugaart.ui.tvbox.TvBoxHub.active != null
    val sessionNow by g.session.session.collectAsState()

    com.gugaart.ui.wide.WatchSessionExpiry()



    val homeShown = route == Route.Home && nav.tab == WideTab.Home
    tv.homeActive = homeShown
    var pendingHomeRestore by remember { mutableStateOf<Long?>(null) }
    if (homeShown && entryChanged) pendingHomeRestore = entry
    if (!homeShown) pendingHomeRestore = null
    val pages = com.gugaart.ui.wide.widePages(g.nav.routes(), g.nav.entryKeys(), nav.tab)

    val picture = androidx.compose.ui.graphics.rememberGraphicsLayer()
    DisposableEffect(tv, picture) {
        tv.pagesPicture = picture
        onDispose { if (tv.pagesPicture === picture) tv.pagesPicture = null }
    }
    val sheet = Guga.colors.paper
    Box(
        Modifier.fillMaxSize().drawWithContent {
            picture.record { this@drawWithContent.drawContent() }
            drawLayer(picture)
        },
    ) {
        Box(Modifier.fillMaxSize().onFocusChanged { tv.pageHasFocus = it.hasFocus }.focusGroup().testTag("tv-pages")) {
            com.gugaart.ui.wide.WidePages(
                stage, pages, animate = !TvPerfGovernor.degraded, afterPlay = true,
                returning = { work -> tv.pageArt?.takeIf { it.work == work && it.ready(g.images, sheet) }?.let { a -> { com.gugaart.ui.tv.detail.TvBackdrop(a.art, deep = false, heavy = a.heavy, framing = a.framing) } } },
            ) { page ->
                val onTop = com.gugaart.ui.wide.LocalOnTop.current
                Box(
                    Modifier.fillMaxSize()
                        .then(if (onTop) Modifier.focusRequester(tv.pageFocus) else Modifier)
                        .then(
                            if (!page.pinned) Modifier else Modifier.onGloballyPositioned {
                                if (homeShown && pendingHomeRestore == entry && tv.modals == 0 && !nav.railOpen) {
                                    val mem = g.focusMemory.recall(entry)
                                    if (mem != null) {
                                        tv.skipNextLift = true
                                        if (g.focus.isAttached(mem) && g.focus.request(mem)) {
                                            pendingHomeRestore = null
                                        } else {
                                            tv.skipNextLift = false
                                        }
                                    }
                                }
                            },
                        ),
                ) { TvPageOf(page, today, tvbox, sessionNow != null) }
            }
        }



        val scrim = animateFloatAsState(if (nav.railOpen || TvLongPressMenu.target != null) TvSpec.SCRIM_ALPHA else 0f, tween(300), label = "tv-scrim")
        val scrimOn = androidx.compose.runtime.remember(scrim) { androidx.compose.runtime.derivedStateOf { scrim.value > 0f } }
        if (scrimOn.value) {
            val paper = Guga.colors.paper
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = scrim.value }.background(paper).testTag("tv-scrim"))
        }

        com.gugaart.ui.tvbox.TvPanLoginHost()

        com.gugaart.ui.tvbox.TvBoxTmdbPromptHost()

        com.gugaart.ui.tvbox.TvBoxTvActionHost()
        com.gugaart.ui.tvbox.TvBoxActionToastHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp), tv = true)
        com.gugaart.ui.components.AppTipHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp), tv = true)
    }
}


@Composable
private fun TvPageOf(page: com.gugaart.ui.presswork.IssuePage, today: Today, tvbox: Boolean, signedIn: Boolean) {
    when (val route = page.route) {
        Route.Home -> when (com.gugaart.ui.wide.wideTabOf(page)) {
            null -> Box(Modifier.fillMaxSize())

            WideTab.Home -> if (tvbox) com.gugaart.ui.tvbox.TvBoxTvHome(today) else TvHomeScreen(today)
            WideTab.Discover -> if (tvbox) com.gugaart.ui.tvbox.TvBoxTvLive(today) else TvDiscoverScreen(today)
            WideTab.Libs -> if (tvbox) com.gugaart.ui.tvbox.TvBoxTvSites(today) else TvLibsScreen(today)
            WideTab.Me -> if (tvbox && !signedIn) com.gugaart.ui.tvbox.TvBoxTvMe(today) else TvMeScreen(today, null)
        }
        Route.Discover -> TvDiscoverScreen(today)
        is Route.Library -> com.gugaart.ui.lock.PrivateGuard(route.id, library = true) { TvLibraryScreen(route.id, today) }
        is Route.Search -> if (tvbox) com.gugaart.ui.tvbox.TvBoxTvSearch(route.q, today) else TvSearchScreen(route.q, today)
        is Route.Item -> com.gugaart.ui.tvbox.TvBoxRef.parse(route.id)?.let { com.gugaart.ui.tvbox.TvBoxTvDetail(it, today) } ?: com.gugaart.ui.lock.PrivateGuard(route.id) { TvItemScreen(route.id, today) }
        is Route.History -> when {
            route.tab == com.gugaart.ui.lock.PRIVATE_TAB -> com.gugaart.ui.tv.system.TvPrivateScreen(today)
            route.tab == com.gugaart.ui.screens.me.YEAR_TAB -> com.gugaart.ui.tv.system.TvYear(today)
            com.gugaart.ui.screens.albums.isAlbumsTab(route.tab) -> com.gugaart.ui.tv.system.TvAlbumsScreen(route.tab.orEmpty(), today)
            tvbox && route.tab == "favorites" -> com.gugaart.ui.tvbox.TvBoxTvFavorites(today)
            tvbox && !signedIn -> com.gugaart.ui.tvbox.TvBoxTvMe(today)
            else -> TvMeScreen(today, route.tab)
        }
        is Route.Settings -> if (tvbox && route.section == com.gugaart.ui.screens.settings.SETTINGS_SITES) com.gugaart.ui.tvbox.TvBoxTvSites(today) else TvSettingsScreen(route.section, today)
        Route.Servers, is Route.Login -> TvLoginScreen(today)
        else -> TvComing(today, "此页面")
    }
}





@OptIn(ExperimentalTime::class)
@Composable
fun TvClock(today: Today, size: androidx.compose.ui.unit.TextUnit = 27.sp) {
    var text by remember(today) { mutableStateOf(today.clock) }
    if (today.live) {
        LaunchedEffect(today) {
            while (true) {
                val now = Clock.System.now().toEpochMilliseconds()
                val local = now + localUtcOffsetMs(now)
                text = tvClockText(local)

                delay(60_000L - local.mod(60_000L) + 50L)
            }
        }
    }
    BasicText(text, Modifier.testTag("tv-clock"), style = Guga.numeral(size, Guga.colors.ink, letterSpacing = 0.04.em).copy(fontWeight = FontWeight.Bold), maxLines = 1)
}


fun tvClockText(localMs: Long): String {
    val h = (localMs.mod(86_400_000L) / 3_600_000L).toInt()
    val m = (localMs.mod(3_600_000L) / 60_000L).toInt()
    return "$h:${if (m < 10) "0$m" else m.toString()}"
}


@Composable
fun TvMasthead(today: Today, modifier: Modifier = Modifier) {
    Masthead(volume = "VOL. ${today.volume}", date = today.date, modifier = modifier, issue = today.volume, dateSlot = { com.gugaart.ui.screens.me.RankChip(today.date, it) }, trailing = {
        BasicText(today.weekday, style = Guga.song(Guga.type.kicker, FontWeight.Normal, Guga.colors.dim, letterSpacing = 0.14.em), maxLines = 1)
        TvClock(today)
    })
}





@Composable
fun TvPageHeader(title: String, english: String = "", today: Today, modifier: Modifier = Modifier, trailing: String? = null, hints: List<Pair<String, String>> = emptyList()) {
    val colors = Guga.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.paper)
            .padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvSpec.TOP)
            .height(84.dp)
            .drawBehind { drawLine(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
            .testTag("tv-page-header"),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        BasicText(title, Modifier.alignByBaseline(), style = Guga.song(56.sp, FontWeight.Black, letterSpacing = 0.12.em), maxLines = 1)
        if (english.isNotEmpty()) BasicText(english, Modifier.alignByBaseline(), style = Guga.numeral(21.sp, colors.spot, letterSpacing = 0.26.em), maxLines = 1)

        for ((key, what) in hints) {
            Row(Modifier.alignByBaseline().padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BasicText(key, Modifier.alignByBaseline().border(1.dp, colors.faint).padding(horizontal = 10.dp, vertical = 2.dp), style = Guga.song(20.sp, FontWeight.Bold, colors.dim), maxLines = 1)
                BasicText(what, Modifier.alignByBaseline(), style = Guga.song(22.sp, color = colors.dim), maxLines = 1)
            }
        }
        Box(Modifier.weight(1f))
        if (trailing != null) BasicText(trailing, Modifier.alignByBaseline(), style = Guga.note(24.sp, colors.dim), maxLines = 1)
        Box(Modifier.alignByBaseline()) { TvClock(today) }
    }
}


@Composable
fun TvPage(title: String, english: String, today: Today, modifier: Modifier = Modifier, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxSize().testTag("tv-page")) {
        TvPageHeader(title, english, today, trailing = trailing)
        Column(Modifier.fillMaxSize().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, bottom = TvSpec.BOTTOM), content = content)
    }
}


@Composable
fun TvComing(today: Today, name: String) {
    TvPage(name, "COMING", today) { StateView("state-coming", "摆稿纸", "功能开发中", "「$name」暂未开放") }
}
