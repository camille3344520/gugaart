package com.gugaart.ui

import com.gugaart.ui.presswork.SheetGhosts
import com.gugaart.ui.presswork.PlayerDoor
import com.gugaart.ui.presswork.PageFoot
import com.gugaart.ui.presswork.DoorPlayer
import com.gugaart.ui.presswork.DoorPage
import com.gugaart.ui.subtitle.SubtitleSearchPageHost
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import com.gugaart.ui.input.isBackButtonRelease
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.gugaart.ui.chrome.PhoneTab
import com.gugaart.ui.chrome.PhoneTabBar
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.civilFromEpochDay
import com.gugaart.ui.components.cnMonthDayOf
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.desktop.DesktopChrome
import com.gugaart.ui.desktop.DesktopContextMenu
import com.gugaart.ui.desktop.DesktopLoginScreen
import com.gugaart.ui.desktop.DesktopPages
import com.gugaart.ui.desktop.DesktopUpdateExtra
import com.gugaart.ui.tv.TvChrome
import com.gugaart.ui.tv.TvLoginScreen
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvPages
import com.gugaart.ui.tv.tvRoot
import com.gugaart.ui.tv.TvUpdateExtra
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideNav
import com.gugaart.ui.wide.WideTab
import com.gugaart.ui.data.GugaSettingsStore
import com.gugugaga.app.settings.playbackPrefs
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.player.GugaPlayerScreen
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.PageChrome
import com.gugaart.ui.screens.ScreenPreset
import com.gugaart.ui.screens.detail.ItemScreen
import com.gugaart.ui.screens.discover.DiscoverScreen
import com.gugaart.ui.screens.favs.FavsScreen
import com.gugaart.ui.screens.history.HistoryScreen
import com.gugaart.ui.screens.settings.SettingsScreen
import com.gugaart.ui.screens.sets.LibraryScreen
import com.gugaart.ui.screens.home.ExitBar
import com.gugaart.ui.screens.home.HomeScreen
import com.gugaart.ui.screens.login.ColdStartPage
import com.gugaart.ui.screens.login.LoginScreen
import com.gugaart.ui.screens.login.rememberSessionPending
import com.gugaart.ui.screens.me.MeScreen
import com.gugaart.ui.screens.search.SearchScreen
import com.gugaart.ui.screens.update.UpdateExtra
import com.gugaart.ui.screens.wall.WallScreen
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.theme.GugaFonts
import com.gugaart.ui.theme.GugaTheme
import com.gugaart.ui.theme.HapticStyle
import com.gugaart.ui.theme.LocalPhoneHost
import com.gugaart.ui.theme.feel
import com.gugaart.ui.components.EdgeBackState
import com.gugaart.ui.presswork.IssueHost
import com.gugaart.ui.presswork.IssuePage
import com.gugaart.ui.presswork.IssueStage
import com.gugaart.ui.components.edgeBackGesture
import androidx.compose.runtime.rememberCoroutineScope
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.platform.localUtcOffsetMs
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.ui.LocalOptionalGraph
import com.gugugaga.app.settings.PerfPref
import com.gugugaga.app.ui.glassBackendFor
import com.gugugaga.ds.components.PageBackdrops
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.focus.LocalFocusRegistry
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassCaps
import com.gugugaga.ds.glass.GlassScene
import com.gugugaga.ds.glass.chooseGlassBackend
import com.gugugaga.ds.glass.LocalGlassStrength
import com.gugugaga.ds.glass.platformGlassCaps
import com.gugugaga.ds.physics.MotionPrefs
import com.gugugaga.ds.theme.Accent
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.ThemeName
import com.gugugaga.ds.theme.UiMode
import kotlin.time.Clock
import kotlin.time.ExperimentalTime


data class Today(
    val date: String,
    val volume: Int,
    val hour: Int,
    val day: Int,

    val minute: Int = 47,
    val weekday: String = "星期六",

    val live: Boolean = false,
) {

    val clock: String get() = "$hour:${if (minute < 10) "0$minute" else minute.toString()}"

    companion object {

        val SAMPLE = Today("十一月十四日", 318, 21, 20771)
    }
}







@Composable
fun GugaartApp(graph: AppGraph, windowSize: DpSize? = null) {



    val px = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    if (graph.deps.uiMode == UiMode.Tv && windowSize == null && px.width > 0) {
        val density = androidx.compose.ui.unit.Density(tvDesignDensity(px.width), fontScale = 1f)

        val host = androidx.compose.ui.platform.LocalDensity.current
        CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides density,
            com.gugaart.ui.player.LocalHostDensity provides host,
        ) { GugaartRoot(graph, null) }
    } else {
        GugaartRoot(graph, windowSize)
    }
}


const val TV_DESIGN_WIDTH = 1920f


fun tvDesignDensity(windowWidthPx: Int): Float = windowWidthPx / TV_DESIGN_WIDTH





fun tvGlassBackend(perf: PerfPref, caps: GlassCaps, override: GlassBackend? = null, degraded: Boolean = false, glFailed: Boolean = false): GlassBackend {
    if (override != null) return chooseGlassBackend(caps, override)
    if (caps.reduceTransparency || perf == PerfPref.Low) return GlassBackend.Solid
    if (degraded || glFailed || caps.lowEnd || perf == PerfPref.Mid) return GlassBackend.Plates
    return if (caps.gles2) GlassBackend.ControlledGl else GlassBackend.Plates
}





fun phoneGlassBackend(perf: PerfPref, caps: GlassCaps, override: GlassBackend? = null): GlassBackend {
    val best = glassBackendFor(perf, caps, override)
    return if (override == null && best == GlassBackend.ControlledGl) GlassBackend.Plates else best
}

@OptIn(ExperimentalTime::class)
@Composable
private fun GugaartRoot(graph: AppGraph, windowSize: DpSize?) {
    val deps = graph.deps
    val settings by graph.settings.state.collectAsState()
    val ui = settings.uiSettings
    val caps = remember { platformGlassCaps() }
    val backend = if (deps.uiMode == UiMode.Tv) tvGlassBackend(ui.perf, caps, deps.glassBackendOverride) else phoneGlassBackend(ui.perf, caps, deps.glassBackendOverride)

    LaunchedEffect(graph) {
        restoreSessionOffMain(

            seed = { com.gugaart.ui.data.DevMockServers.seed(graph) },
            restore = { graph.session.restore() },
        )
    }

    LaunchedEffect(graph) { com.gugaart.ui.servers.repairJellyfinAddresses(graph) }

    LaunchedEffect(graph) { com.gugaart.ui.download.Downloads.bind(graph) }

    LaunchedEffect(graph) {
        com.gugaart.ui.screens.update.UpdateConsent.disableAutoDownload(graph)
        com.gugaart.ui.screens.update.UpdateConsent.load(graph.deps.local)
    }

    com.gugaart.ui.screens.home.KeepHomesOfSavedAccounts(graph)

    val traktSession by graph.session.session.collectAsState()
    LaunchedEffect(traktSession?.serverId, traktSession?.userId) {
        val s = traktSession ?: return@LaunchedEffect
        kotlinx.coroutines.delay(20_000)
        com.gugaart.ui.trakt.TraktService.bind(graph)
        if (com.gugaart.ui.trakt.TraktService.prefs.value.autoSync && com.gugaart.ui.trakt.TraktService.state.value is com.gugaart.ui.trakt.TraktState.Connected) {
            com.gugaart.ui.trakt.TraktService.syncToEmby(s.client)
        }
    }

    LaunchedEffect(Unit) { GugaFonts.ensureLoaded() }

    remember { com.gugaart.ui.screens.home.CoverDeck.live = true }

    remember { com.gugaart.ui.screens.discover.DiscoverDice.live = true }


    val store = remember(graph) { GugaSettingsStore(deps.local) }

    val settingsSink = com.gugaart.ui.screens.settings.LocalGugaSettingsSink.current
    androidx.compose.runtime.SideEffect { settingsSink?.invoke(store) }
    val prefs by store.prefs.collectAsState()

    LaunchedEffect(store) {
        if (!store.prefs.value.danmakuSeeded) {
            val stored = (graph.settings.value["danmaku"] as? kotlinx.serialization.json.JsonObject)?.get("render") as? kotlinx.serialization.json.JsonObject
            com.gugaart.ui.data.DanmakuDefaults.seed(stored, tv = graph.deps.uiMode == UiMode.Tv)?.let { graph.settings.patch("danmaku", "render" to it) }
            store.update { it.copy(danmakuSeeded = true) }
        }
        if (!store.prefs.value.subLangsSeeded) {
            val cur = graph.settings.value.playbackPrefs.subtitleLangs
            if (cur == com.gugaart.ui.data.UPSTREAM_DEFAULT_SUBTITLE_LANGS) {
                graph.settings.patch("playback", "subtitleLangs" to com.gugugaga.app.settings.jsonStrings(com.gugaart.ui.data.DEFAULT_GUGA_SUBTITLE_LANGS))
            }
            store.update { it.copy(subLangsSeeded = true) }
        }
    }
    val today = remember {
        val now = Clock.System.now().toEpochMilliseconds()
        val local = now + localUtcOffsetMs(now)
        val epochDay = local.floorDiv(86_400_000L)
        val (y, m, d) = civilFromEpochDay(epochDay)
        fun two(v: Int) = if (v < 10) "0$v" else v.toString()
        Today(
            date = cnMonthDayOf(now, localUtcOffsetMs(now)),
            volume = store.issue("$y-${two(m)}-${two(d)}").volume,
            hour = (local.mod(86_400_000L) / 3_600_000L).toInt(),
            day = epochDay.toInt(),
            minute = (local.mod(3_600_000L) / 60_000L).toInt(),

            weekday = "星期" + "四五六日一二三"[epochDay.mod(7L).toInt()],
            live = true,
        )
    }

    GuguTheme(
        theme = ThemeName.Dark,
        uiMode = deps.uiMode,
        palette = Accent.NEUTRAL,
        motion = MotionPrefs(tv = deps.uiMode == UiMode.Tv, reducedMotion = deps.reducedMotion()),
        windowSize = windowSize,
    ) {
        CompositionLocalProvider(
            LocalGraph provides graph,
            LocalOptionalGraph provides graph,
            LocalGlassStrength provides ui.glassStrength.toFloat(),
            LocalFocusRegistry provides graph.focus,
            LocalBackDispatcher provides graph.back,

            com.gugaart.ui.screens.settings.LocalGugaSettings provides store,
        ) {
            GugaartFrame(backend = backend, today = today, prefs = prefs)
        }
    }
}





@Composable
fun GugaartFrame(backend: GlassBackend, today: Today, prefs: GugaPrefs = GugaPrefs(), startTab: PhoneTab = PhoneTab.Home, preset: ScreenPreset = LocalPreset.current) {
    val graph = LocalGraph.current
    val chrome = remember { PageChrome() }

    val paper = remember { PageBackdrops.solid(GugaColors().paper) }

    val stage = remember { IssueStage(chrome) }
    var tab by remember { mutableStateOf(startTab) }

    val wide = remember { WideNav(WideTab.of(preset.wideTab)) }
    val route = graph.nav.route
    val session by graph.session.session.collectAsState()

    remember(graph) { com.gugaart.ui.tvbox.TvBoxHub.bind(graph) }

    LaunchedEffect(graph) { com.gugaart.ui.tvbox.keepTvBox(graph) }
    LaunchedEffect(route, tab) { chrome.resetScroll() }

    val phoneHost = LocalPhoneHost.current

    LaunchedEffect(phoneHost.statusBarTaps) { phoneHost.statusBarTaps?.collect { (stage.top?.chrome ?: chrome).requestScrollTop() } }
    val edge = remember { EdgeBackState() }
    val edgeScope = rememberCoroutineScope()

    val outerClock = com.gugaart.ui.idle.LocalIdleClock.current
    val idle = remember(outerClock, today.live) { outerClock ?: if (today.live) com.gugaart.ui.idle.IdleClock() else null }
    val idleHome = androidx.compose.runtime.rememberUpdatedState(prefs.idleHomeFor(graph.deps.uiMode))


    if (idle != null) LaunchedEffect(route) { idle.touch() }
    if (idle != null && graph.deps.uiMode != UiMode.Phone) LaunchedEffect(idle) {
        while (true) {
            idle.sleep(com.gugaart.ui.idle.IdleRules.homeCheckIn(idle.idleMs()))
            val r = graph.nav.route
            if (r is Route.Play) {
                idle.stay()
                continue
            }
            val atHome = r == Route.Home && wide.tab == WideTab.Home
            if (com.gugaart.ui.idle.IdleRules.shouldGoHome(idle.idleMs(), idleHome.value, graph.session.session.value != null, atHome, r is Route.Play)) {

                DesktopContextMenu.close()
                TvLongPressMenu.close()
                com.gugaart.ui.desktop.DesktopServerMenu.close()
                com.gugaart.ui.tv.TvServerPanel.close()
                com.gugaart.ui.screens.detail.StillsOverlay.close()
                wide.railOpen = false
                wide.tab = WideTab.Home
                graph.nav.reset(Route.Home)
                idle.touch()
            }
        }
    }

    val prevRouteForSpot = remember { arrayOf<Route>(route) }
    val routeChanged = prevRouteForSpot[0]::class != route::class
    val suppressSpotAnim = remember { booleanArrayOf(false) }
    if (routeChanged) suppressSpotAnim[0] = true
    val animateSpot = !routeChanged && !suppressSpotAnim[0]
    androidx.compose.runtime.SideEffect {
        prevRouteForSpot[0] = route
        if (!routeChanged) suppressSpotAnim[0] = false
    }

    val issue = if (graph.deps.uiMode == UiMode.Phone) stage.top else null
    GugaTheme(spot = (issue?.chrome ?: chrome).spot.takeIf { prefs.spotColorFollowsCover }, animateSpot = issue != null || animateSpot) {
        CompositionLocalProvider(LocalChrome provides chrome, LocalGugaPrefs provides prefs, LocalHour provides today.hour, LocalPreset provides preset, LocalWideNav provides wide, com.gugaart.ui.idle.LocalIdleClock provides idle) {

            androidx.compose.runtime.DisposableEffect(graph, wide, chrome, idle) {
                com.gugaart.ui.desktop.DesktopCommandSink.sink = { cmd -> com.gugaart.ui.desktop.DesktopCommands.run(cmd, graph, wide, chrome, idle) }
                com.gugaart.ui.desktop.DesktopCommandSink.reprintReady = { wide.onReprint != null }
                onDispose {
                    com.gugaart.ui.desktop.DesktopCommandSink.sink = null
                    com.gugaart.ui.desktop.DesktopCommandSink.reprintReady = null
                }
            }
            val mode = Guga.uiMode
            val phone = mode == UiMode.Phone
            val playing = route is Route.Play
            Box(

                Modifier.fillMaxSize()
                    .then(com.gugaart.ui.tv.rememberTvPerfModifier(mode == UiMode.Tv))

                    .then(
                        if (idle == null) Modifier else Modifier
                            .onPreviewKeyEvent {
                                idle.touch()
                                false
                            }
                            .pointerInput(idle) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                        idle.touch()
                                    }
                                }
                            },
                    )



                    .pointerInput(graph) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)

                                if (e.isBackButtonRelease()) {
                                    if (graph.nav.handleBack()) e.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
                    .then(if (mode == UiMode.Tv) Modifier.tvRoot(graph, wide) else Modifier)
                    .focusable().onKeyEvent { e ->

                    if (e.type == KeyEventType.KeyUp && (e.key == Key.Back || e.key == Key.Escape)) graph.nav.handleBack() else false
                },
            ) {






                val tvboxIn = com.gugaart.tvbox.TvBoxFeature.enabled && com.gugaart.ui.tvbox.TvBoxHub.active != null

                com.gugaart.ui.tvbox.TvBoxPhoneNav.goHome = { tab = PhoneTab.Home }
                com.gugaart.ui.tvbox.TvBoxPhoneNav.goLive = { tab = PhoneTab.Discover }
                val signedIn = session != null || tvboxIn
                val inPlayer = playing && (session != null || (tvboxIn && com.gugaart.ui.tvbox.TvBoxRef.isTvBox((route as? Route.Play)?.id)))
                val lastPage = remember { arrayOf<Route>(Route.Home) }
                if (route !is Route.Play) lastPage[0] = route
                val pageRoute = if (playing) lastPage[0] else route
                var pagesKept by remember { mutableStateOf(!inPlayer) }
                var wasInPlayer by remember { mutableStateOf(inPlayer) }
                LaunchedEffect(inPlayer) {
                    if (!inPlayer) {
                        pagesKept = true
                        if (wasInPlayer && mode == UiMode.Tv) {
                            com.gugaart.ui.tv.TvPerfTiming.onBackRouteChanged(pageRoute.toString(), graph.focus.lastFocusedKey)
                        }
                    }
                    wasInPlayer = inPlayer
                }
                var glFailed by remember { mutableStateOf(false) }
                val sceneBackend = if (mode == UiMode.Tv && graph.deps.glassBackendOverride == null && backend == GlassBackend.ControlledGl && ((com.gugaart.ui.tv.TvPerfGovernor.degraded && com.gugaart.ui.tv.TvFlipProbe.govGlass) || glFailed)) GlassBackend.Plates else backend
                val tvPagesSlot = remember(today) { androidx.compose.runtime.movableContentOf<Route> { r -> TvPages(r, today) } }

                val door = remember { if (phone) PlayerDoor() else null }
                door?.sync((route as? Route.Play)?.takeIf { inPlayer }, com.gugaart.ui.presswork.windowPx()) { stage.top?.print }
                val playRoute = if (inPlayer) route as Route.Play else door?.route?.takeIf { door.lingering }
                if (playRoute != null) DoorPlayer(door) { com.gugaart.ui.lock.PrivateGuard(playRoute.id, player = true) { GugaPlayerScreen(playRoute) } }
                if (!inPlayer || pagesKept) PageLayer(door, inPlayer, { if (graph.nav.canGoBack) graph.nav.backOrHome() }) { CompositionLocalProvider(com.gugaart.ui.idle.LocalPageShown provides (!inPlayer && door?.lingering != true)) { GlassScene(
                    backend = sceneBackend,

                    backdrop = if (mode == UiMode.Tv) wide.bleedBackdrop ?: paper else paper,
                    modifier = Modifier.fillMaxSize(),
                    glLayer = graph.deps.glLayer?.takeIf { mode == UiMode.Tv && !inPlayer && !glFailed && sceneBackend == GlassBackend.ControlledGl }?.let { f -> { host, mod -> f(host, mod) { glFailed = true } } },

                    backdropContent = {
                        Box(Modifier.fillMaxSize().background(Guga.colors.paper)) {
                            when {

                                !signedIn && rememberSessionPending() -> ColdStartPage(today)

                                mode == UiMode.Desktop -> if (!signedIn) DesktopLoginScreen(today) else DesktopPages(pageRoute, today)
                                mode == UiMode.Tv -> if (!signedIn) TvLoginScreen(today) else tvPagesSlot(pageRoute)
                                !signedIn -> LoginScreen(today)
                                else -> {




                                    val pages = phonePages(graph.nav.routes(), graph.nav.entryKeys(), tab)

                                    val edgeOn = phoneHost.edgeBack && graph.nav.canGoBack && !inPlayer

                                    val still = inPlayer || wasInPlayer

                                    val playing = androidx.compose.runtime.rememberUpdatedState(inPlayer)
                                    androidx.compose.runtime.DisposableEffect(stage) {
                                        com.gugaart.ui.presswork.IssueBack.attach(stage) { graph.nav.canGoBack && !playing.value && graph.back.size == 0 }
                                        onDispose { com.gugaart.ui.presswork.IssueBack.detach(stage) }
                                    }
                                    IssueHost(
                                        stage,
                                        pages,
                                        Modifier.edgeBackGesture(edge, edgeOn, edgeScope, stage) { graph.nav.handleBack() },
                                        animate = !still,
                                        slide = edge,
                                        heroOf = { size -> androidx.compose.ui.geometry.Rect(0f, 0f, size.width, minOf(size.width * 1.5f, size.height * com.gugaart.ui.components.BleedSpec.POSTER_MAX_SCREEN)) },
                                    ) { page -> PhonePage(page, today, tvboxIn, session != null) }
                                    PageFoot({ 1f - stage.chromeOut(::hasTabBar) }, Modifier.align(Alignment.BottomCenter))
                                }
                            }
                        }
                    },
                ) {

                    val tabPage = hasTabBar(pageRoute)

                    if (phone && signedIn && (tabPage || stage.chromeNeeded(::hasTabBar))) {
                        PhoneTabBar(
                            active = when (pageRoute) {
                                is Route.Library -> PhoneTab.Library
                                is Route.Search -> null
                                else -> tab
                            },
                            onSelect = {
                                phoneHost.feel(HapticStyle.Selection)
                                tab = it
                                if (route != Route.Home) graph.nav.reset(Route.Home)
                            },
                            onSearch = { if (route !is Route.Search) graph.nav.navigate(Route.Search()) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                            sunk = (stage.chromeOwner(::hasTabBar)?.chrome ?: chrome).tabBarSunk,
                            searchSelected = route is Route.Search,
                            out = { stage.chromeOut(::hasTabBar) },
                        )
                    }

                    if (mode == UiMode.Desktop && signedIn) DesktopChrome(pageRoute, today)
                    if (mode == UiMode.Tv && signedIn) TvChrome(pageRoute)
                } } }


                if (!playing && phone && phoneHost.systemBack) ExitBar(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
                if (!playing) when (mode) {
                    UiMode.Phone -> UpdateExtra()
                    UiMode.Desktop -> DesktopUpdateExtra()
                    UiMode.Tv -> TvUpdateExtra()
                }

                if (!playing) com.gugaart.ui.screens.me.RankHost(live = today.live, tv = mode == UiMode.Tv)

                if (mode == UiMode.Desktop) DesktopContextMenu.Host()
                if (mode == UiMode.Tv) TvLongPressMenu.Host()
                if (mode == UiMode.Phone) com.gugaart.ui.screens.PhoneItemMenu.Host()

                if (mode != UiMode.Tv) com.gugaart.ui.download.DownloadSheet.Host()

                if (!playing && (session != null || com.gugaart.ui.tvbox.TvBoxHub.active != null) && mode == UiMode.Phone) com.gugaart.ui.servers.ServerSheet.Host()

                if (!playing && com.gugaart.tvbox.TvBoxFeature.enabled && mode == UiMode.Phone) {
                    com.gugaart.ui.tvbox.PhonePanLoginHost()
                    com.gugaart.ui.tvbox.PhoneTmdbPromptHost()
                    com.gugaart.ui.tvbox.TvBoxPhoneManage.Host()
                    com.gugaart.ui.tvbox.TvBoxPhoneActionHost()
                    com.gugaart.ui.tvbox.TvBoxActionToastHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp), tv = false)
                }

                if (!playing && mode == UiMode.Phone) com.gugaart.ui.components.AppTipHost(Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))

                if (playing && com.gugaart.tvbox.TvBoxFeature.enabled && mode == UiMode.Phone) com.gugaart.ui.tvbox.TvBoxPlayNoticeHost(Modifier.align(Alignment.TopCenter).padding(top = 56.dp), tv = false)
                if (!playing && (session != null || tvboxIn) && mode == UiMode.Tv) com.gugaart.ui.tv.TvServerPanel.Host()

                if (mode == UiMode.Tv) LaunchedEffect(playing) { if (playing) com.gugaart.ui.tv.TvServerPanel.close() }

                if (!playing && mode != UiMode.Tv) SubtitleSearchPageHost()

                if (!playing && !phone) com.gugaart.ui.screens.detail.StillsOverlay.Host()

                LaunchedEffect(graph) {
                    graph.session.events.collect { e ->
                        if (e is com.gugugaga.app.session.SessionEvent.FailedOver) com.gugaart.ui.components.AppTip.show("已切换到线路：" + e.remark.ifEmpty { "备用" })
                    }
                }

                val incoming = com.gugaart.ui.servers.ServerImport.pending
                LaunchedEffect(incoming, playing, session != null) {
                    if (incoming == null) return@LaunchedEffect
                    if (playing) com.gugaart.ui.components.AppTip.show("离开播放后打开添加服务器")
                    else if (session != null && graph.nav.route !is Route.Servers) graph.nav.navigate(Route.Servers)
                }

                if (phone) SheetGhosts.Host()

                com.gugaart.ui.lock.PrivateRoot(mode)
                com.gugaart.ui.lock.PrivateSourceGate(tv = mode == UiMode.Tv, playing = playing)
                com.gugaart.ui.lock.AppLockHost(tv = mode == UiMode.Tv)
            }
        }
    }
}


private fun hasTabBar(route: Route): Boolean = route == Route.Home || route is Route.Search || route is Route.Library


private const val HOME_PAGE = -1L





internal fun phonePages(routes: List<Route>, keys: List<Long>, tab: PhoneTab): List<IssuePage> =
    routes.zip(keys).filter { (r, _) -> r !is Route.Play }.map { (r, k) ->
        when {
            r != Route.Home -> IssuePage(k * 8L + 7L, r, entry = k)
            tab == PhoneTab.Home -> IssuePage(HOME_PAGE, r, pinned = true, entry = k)
            else -> IssuePage(k * 8L + tab.ordinal, r, side = tab.ordinal, entry = k)
        }
    }.ifEmpty { listOf(IssuePage(HOME_PAGE, Route.Home, pinned = true)) }


@Composable
private fun PhonePage(page: IssuePage, today: Today, tvboxIn: Boolean, emby: Boolean) {
    when (val r = page.route) {
        Route.Home -> when (if (page.pinned) PhoneTab.Home else PhoneTab.entries[(page.id.mod(8L)).toInt()]) {

            PhoneTab.Home -> if (tvboxIn) com.gugaart.ui.tvbox.TvBoxPhoneHome(today) else HomeScreen(today.volume, today.date, today.day)
            PhoneTab.Library -> if (tvboxIn) com.gugaart.ui.tvbox.TvBoxPhoneSites(today) else WallScreen(null)
            PhoneTab.Discover -> if (tvboxIn) com.gugaart.ui.tvbox.TvBoxPhoneLive(today) else DiscoverScreen(today)
            PhoneTab.Me -> if (tvboxIn && !emby) com.gugaart.ui.tvbox.TvBoxPhoneMe(today) else MeScreen(today)
        }
        is Route.Library -> com.gugaart.ui.lock.PrivateGuard(r.id, library = true) { LibraryScreen(r.id) }
        is Route.Search -> if (tvboxIn) com.gugaart.ui.tvbox.TvBoxPhoneSearch(r.q, today) else SearchScreen(r.q)
        is Route.Item -> com.gugaart.ui.tvbox.TvBoxRef.parse(r.id)?.let { com.gugaart.ui.tvbox.TvBoxPhoneDetail(it, today) } ?: com.gugaart.ui.lock.PrivateGuard(r.id) { ItemScreen(r.id, today.day) }
        is Route.History -> when (r.tab) {
            "favorites" -> if (tvboxIn) com.gugaart.ui.tvbox.TvBoxPhoneFavorites() else FavsScreen()
            com.gugaart.ui.lock.PRIVATE_TAB -> com.gugaart.ui.screens.me.PrivatePage()
            com.gugaart.ui.screens.me.YEAR_TAB -> com.gugaart.ui.screens.me.WatchYearPage()
            com.gugaart.ui.download.DOWNLOADS_TAB -> com.gugaart.ui.download.DownloadsScreen()
            else -> if (com.gugaart.ui.screens.albums.isAlbumsTab(r.tab)) com.gugaart.ui.screens.albums.AlbumsPage(r.tab.orEmpty()) else HistoryScreen()
        }

        is Route.Browse -> if (r.kind == com.gugugaga.app.nav.BrowseKind.Favorites) FavsScreen() else ComingPage(today, "此页面")
        is Route.Settings -> if (tvboxIn && r.section == com.gugaart.ui.screens.settings.SETTINGS_SITES) {
            val graph = LocalGraph.current
            com.gugaart.ui.tvbox.TvBoxPhoneSites(today, onBack = { graph.nav.backOrHome() })
        } else SettingsScreen(r.section)
        Route.Discover -> DiscoverScreen(today)
        Route.Servers, is Route.Login -> LoginScreen(today)
        else -> ComingPage(today, "此页面")
    }
}


@Composable
private fun ComingPage(today: Today, name: String) {
    Column(Modifier.fillMaxSize().padding(horizontal = Guga.dimens.margin)) {
        Spacer(Modifier.height(Guga.dimens.statusBar + 8.dp))
        Masthead(volume = "VOL. ${today.volume}", date = today.date, title = name.takeIf { it.length <= 4 })
        StateView("state-coming", "摆稿纸", "功能开发中", "「$name」暂未开放")
    }
}


@Composable
private fun PageLayer(door: PlayerDoor?, inPlayer: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    if (door != null) DoorPage(door, inPlayer, onBack, content) else KeptPage(!inPlayer, content)
}





@Composable
fun KeptPage(shown: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { if (shown) placeable.place(0, 0) }
        },
    ) { content() }
}
