package com.gugaart.desktop.mac

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.gugaart.desktop.AppIcon
import com.gugaart.desktop.backupFileHost
import com.gugaart.desktop.fileDrop
import com.gugaart.desktop.fontImportHost
import com.gugaart.desktop.upstream.WindowStateStore
import com.gugaart.desktop.upstream.installDesktopCrashGuard
import com.gugaart.ui.GugaartApp
import com.gugaart.ui.backup.LocalBackupFiles
import com.gugaart.ui.data.LocalFontImport
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.roomFor
import com.gugaart.ui.desktop.DesktopHost
import com.gugaart.ui.desktop.LocalDesktopHost
import com.gugaart.ui.desktop.ModifierGlyph
import com.gugaart.ui.desktop.SelfUpdate
import com.gugaart.ui.desktop.WindowKeysStyle
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.pageTitleForPath
import com.gugugaga.app.player.PlayerKeyRouter
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.launch
import java.awt.Dimension
import java.awt.Rectangle
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File


internal data class MacOptions(
    val dataDir: File,
    val route: Route = Route.Home,
    val backend: GlassBackend? = null,
    val uiMode: UiMode = UiMode.Desktop,

    val bounds: Rectangle? = null,

    val debug: com.gugugaga.app.platform.DebugOptions = com.gugugaga.app.platform.DebugOptions.None,

    val probeDir: File? = null,
    val probeRounds: Int = 1,

    val probeExtras: Boolean = false,
    val probeSearch: String? = null,
    val probeSecs: Int = 40,
    val probeStrm: String? = null,

    val acceptScenarios: List<String>? = null,

    val acceptOut: File? = null,

    val acceptMerge: Boolean = false,

    val perfOut: File? = null,
    val perfSteps: List<String> = listOf("cold", "idle", "play", "switch"),
)








internal class MacSession private constructor(val options: MacOptions) {
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    val controls = MacWindowControls(::quit)
    @Volatile private var composeWindow: androidx.compose.ui.awt.ComposeWindow? = null
    private val engines: MacEngines? = macEngines(
        window = { composeWindow },
        userAgent = com.gugaart.desktop.upstream.DEFAULT_MPV_USER_AGENT,
        log = { println("GuguPlayer [mpv] $it") },
    )
    private val playerPlatform = MacPlayerPlatform(engines)





    val pictureInPicture: com.gugugaga.app.player.PictureInPicture? get() = playerPlatform.pictureInPicture
    val graph: AppGraph = AppGraph(
        macDeps(options.dataDir, options.uiMode, options.backend, controls, player = playerPlatform, debug = options.debug, onQuit = ::quit),
        scope,

        if (options.probeDir != null || options.acceptOut != null) Route.Home else options.route,
    )
    private val probe = options.probeDir?.let { MacViewportProbe(it, options.route, options.probeRounds, options.probeExtras, options.probeSearch, options.probeSecs, options.probeStrm, engines) }


    private val accept = options.acceptOut?.let { com.gugaart.desktop.mac.accept.AcceptRunner(options.acceptScenarios.orEmpty(), it, options.acceptMerge) }


    @Volatile private var perfController: com.gugugaga.app.player.PlayController? = null
    @Volatile private var perfSettings: com.gugaart.ui.data.GugaSettingsStore? = null
    private val perf = options.perfOut?.let {
        MacPerfProbe(
            out = it,
            steps = options.perfSteps,
            host = com.gugaart.desktop.mac.accept.AcceptHost(
                graph = graph,
                window = { composeWindow },
                mpv = { name -> kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(2_000) { engines?.property(name) } } },
                engineAvailable = engines?.available == true,
                quit = ::quit,
                engines = engines,
                dataDir = options.dataDir,
            ),
            controllerOf = { perfController },
            settingsOf = { perfSettings },
        )
    }


    private val nowPlaying = MacNowPlaying(
        scope = scope,
        center = SystemNowPlayingCenter,
        artworkUrl = { snap ->
            val item = snap.item
            val client = graph.session.session.value?.client
            if (item == null || client == null || com.gugaart.ui.player.PrivatePlay.covers(snap)) null
            else client.itemImage(item, com.gugugaga.core.ImageKind.Poster, com.gugugaga.core.ImageUrlOptions(maxWidth = 600, format = com.gugugaga.core.ImageFormat.Jpg))
        },
        fetch = com.gugugaga.app.data.HttpFetcher()::fetch,
    )

    private val windowState = WindowStateStore(File(options.dataDir, "window-state.properties"))

    private val persistWindow = options.bounds == null && options.acceptOut == null
    @Volatile private var quitting = false
    @Volatile private var awtWindow: java.awt.Window? = null
    private var exitApp: (() -> Unit)? = null

    init {
        PerfMarks.mark("graph")
        graph.log.sink = { level, message -> println("GuguPlayer [$level] $message") }

        println("GuguPlayer [mpv] libmpv: ${engines?.libraryPath ?: "none"}")
    }


    fun run() {
        PerfMarks.mark("run")
        enableVideoUnderCompose()
        installAppHandlers()
        installDesktopCrashGuard(graph)

        if (MacPersonSegmenter.systemSupports()) com.gugaart.ui.player.PersonMasking.segmenter = MacPersonSegmenter
        val saved = if (persistWindow) windowState.load() else null
        application {
        PerfMarks.mark("appLoop")
            exitApp = { exitApplication() }
            val state = rememberWindowState(
                placement = if (saved?.maximized == true) WindowPlacement.Maximized else WindowPlacement.Floating,
                position = saved?.bounds?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition(Alignment.Center),
                size = saved?.bounds?.let { DpSize(it.width.dp, it.height.dp) } ?: DpSize(1280.dp, 800.dp),
            )
            var active by remember { mutableStateOf(true) }
            Window(
                onCloseRequest = ::userQuit,
                state = state,
                title = "${pageTitleForPath(graph.nav.pathname)} · gugaart",
                undecorated = false,
                onPreviewKeyEvent = { PlayerKeyRouter.dispatch(it) },
            ) {
                PerfMarks.mark("compose")

                val savedServers by androidx.compose.runtime.remember(graph) { com.gugaart.ui.servers.sharedServerSwitcher(graph) }.entries.collectAsState()

                MacMenuBar(
                    route = graph.nav.route,
                    tab = null,
                    playing = graph.nav.route is com.gugugaga.app.nav.Route.Play,
                    onAction = ::macMenuAction,

                    pip = pictureInPicture != null,
                    pipActive = pictureInPicture?.active == true,
                    servers = savedServers,
                )

                LaunchedEffect(Unit) {
                    graph.session.session.collect { refreshDockMenu() }
                }

                LaunchedEffect(graph.nav.route) {
                    if (graph.nav.route !is com.gugugaga.app.nav.Route.Play) refreshDockMenu()
                }

                LaunchedEffect(Unit) {
                    snapshotFlow { com.gugaart.ui.desktop.DesktopCommandSink.reprintReady?.invoke() == true }
                        .collect { refreshDockMenu() }
                }

                LaunchedEffect(Unit) {
                    var lastNotified: String? = null
                    graph.update.state.collect { st ->
                        if (st is com.gugugaga.app.update.UpdateState.Available && awtWindow?.isActive == false && st.release.version != lastNotified) {
                            lastNotified = st.release.version
                            runCatching { ProcessBuilder(notificationCommand("gugaart", "有新版本 ${st.release.version}")).start() }
                        }
                    }
                }
                LaunchedEffect(Unit) {
                    PerfMarks.mark("window")
                    val w = window
                    awtWindow = w
                    composeWindow = w
                    perf?.start()
                    probe?.run(graph, { awtWindow }, ::quit)
                    accept?.start(
                        com.gugaart.desktop.mac.accept.AcceptHost(
                            graph = graph,
                            window = { composeWindow },
                            mpv = { name -> kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(2_000) { engines?.property(name) } } },
                            engineAvailable = engines?.available == true,
                            quit = ::quit,
                            engines = engines,
                            dataDir = options.dataDir,
                        ),
                    )

                    w.background = WINDOW_INK

                    w.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    w.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    w.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                    w.minimumSize = Dimension(1100, 720)
                    AppIcon.apply(w)


                    if (System.getProperty("jpackage.app-path") == null) runCatching {
                        val tb = java.awt.Taskbar.getTaskbar()
                        if (java.awt.Taskbar.isTaskbarSupported() && tb.isSupported(java.awt.Taskbar.Feature.ICON_IMAGE)) {
                            AppIcon.source?.let { tb.iconImage = it }
                        }
                    }
                    controls.attach(w, state, this@Window)

                    engines?.takeIf { it.available }?.let { e ->


                        val ask = TrailingRefresh(scope) { e.refreshDisplay() }
                        e.displayHdr?.let { flow -> scope.launch { flow.collect { hdr -> com.gugaart.ui.player.DeviceAv.caps = macAvCaps(hdr) } } }
                        ask.request()
                        w.addComponentListener(object : java.awt.event.ComponentAdapter() {
                            override fun componentMoved(ev: java.awt.event.ComponentEvent?) { ask.request() }
                        })
                    }
                    w.addWindowFocusListener(object : WindowAdapter() {
                        override fun windowGainedFocus(e: WindowEvent?) {
                            active = true

                            if (e?.oppositeWindow == null) com.gugaart.ui.lock.AppLock.onShown()
                        }
                        override fun windowLostFocus(e: WindowEvent?) {
                            active = false
                            if (e?.oppositeWindow == null) com.gugaart.ui.lock.AppLock.onHidden()
                        }
                    })
                }

                val pathOnly = graph.nav.pathname.substringBefore('?')
                LaunchedEffect(pathOnly) { println("GuguPlayer [nav] $pathOnly") }

                LaunchedEffect(graph) { graph.session.status.collect { println("GuguPlayer [session] $it") } }




                LaunchedEffect(Unit) { scope.launch(kotlinx.coroutines.Dispatchers.IO) { kotlinx.coroutines.delay(4_000); localizeSystemAppMenu(); logMenuBar() } }

                LaunchedEffect(graph.nav.route) { scope.launch(kotlinx.coroutines.Dispatchers.IO) { kotlinx.coroutines.delay(300); localizeSystemAppMenu() } }

                val onPlayer = graph.nav.pathname.startsWith("/play")
                LaunchedEffect(onPlayer) { if (!onPlayer) nowPlaying.detach() }

                LaunchedEffect(state) {
                    snapshotFlow { state.placement }.collect { controls.sync() }
                }


                LaunchedEffect(Unit) {
                    snapshotFlow { controls.fullscreen }.collect { fs -> awtWindow?.background = if (fs) java.awt.Color.BLACK else WINDOW_INK }
                }
                CompositionLocalProvider(
                    LocalDesktopHost provides DesktopHost(
                        windowKeys = WindowKeysStyle.SystemLeft,
                        leadingInsetPx = 85f,
                        active = active,
                        modifier = ModifierGlyph.Cmd,
                        platformName = "macOS",
                        selfUpdate = SelfUpdate.OpenDmg,
                    ),
                    LocalFontImport provides fontImportHost(options.dataDir),
                    com.gugaart.ui.lock.LocalBiometric provides remember { MacBiometric.host() },
                    LocalBackupFiles provides backupFileHost(),
                    com.gugaart.ui.desktop.LocalFileDrop provides ::fileDrop,

                    com.gugaart.ui.player.LocalPlaySessionSink provides {
                        nowPlaying.attach(it.controller, it::play, it::togglePlay, it::seekTo, it::pause, it::next, it::prev, it.haltedNow, it::withQueue)
                        accept?.onController(it.controller)
                        perfController = it.controller

                        engines?.bindPipPlayback(it)
                    },

                    com.gugaart.ui.screens.settings.LocalGugaSettingsSink provides { s -> accept?.onSettingsStore(s); perfSettings = s },
                ) {


                    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Transparent, blendMode = BlendMode.Clear) }) {
                        val p = probe
                        if (p != null) p.wrap { GugaartApp(graph) } else GugaartApp(graph)
                    }
                }
            }
        }
        kotlin.system.exitProcess(0)
    }






    private fun installAppHandlers() {
        runCatching {
            if (!java.awt.Desktop.isDesktopSupported()) return
            val d = java.awt.Desktop.getDesktop()
            if (d.isSupported(java.awt.Desktop.Action.APP_QUIT_HANDLER)) d.setQuitHandler { _, response ->
                userQuit()
                response.cancelQuit()
            }
            if (d.isSupported(java.awt.Desktop.Action.APP_ABOUT)) d.setAboutHandler { graph.nav.navigate(com.gugugaga.app.nav.Route.Settings("about")) }


            if (d.isSupported(java.awt.Desktop.Action.APP_PREFERENCES)) d.setPreferencesHandler {
                val sink = com.gugaart.ui.desktop.DesktopCommandSink.sink
                if (sink != null) sink(com.gugaart.ui.desktop.DesktopCommand.Settings)
                else if (graph.nav.route !is com.gugugaga.app.nav.Route.Settings) graph.nav.navigate(com.gugugaga.app.nav.Route.Settings())
            }
        }
    }


    private fun logMenuBar() {
        runCatching {
            val line = com.gugaart.desktop.mac.accept.Objc.onMain {
                val o = com.gugaart.desktop.mac.accept.Objc
                val app = o.msg(o.cls("NSApplication"), "sharedApplication") ?: return@onMain null
                val main = o.msg(app, "mainMenu") ?: return@onMain null
                val items = o.array(o.msg(main, "itemArray"))
                val titles = items.map { o.string(o.msg(it, "title")) ?: "?" }
                val appMenu = items.firstOrNull()?.let { o.msg(it, "submenu") }?.let { o.array(o.msg(it, "itemArray")) }.orEmpty()
                    .map { (o.string(o.msg(it, "title")) ?: "") to o.msgBool(it, "isEnabled") }
                    .filter { it.first.isNotBlank() }
                titles.joinToString(" | ") + " ‖ " + appMenu.joinToString(" | ") { "${it.first}=${it.second}" }
            }
            if (line != null) println("GuguPlayer [menu] $line")
        }.onFailure { println("GuguPlayer [menu] 读不到：${it.message}") }
    }


    private fun userQuit() {
        if (!quitting && com.gugaart.ui.download.DownloadSheet.holdQuit(::quit)) return
        quit()
    }


    fun quit() {
        if (quitting) return
        quitting = true
        val w = awtWindow
        if (w != null && persistWindow) {
            val b = w.bounds
            windowState.save(WindowStateStore.Saved(Rectangle(b.x, b.y, b.width, b.height), controls.maximized))
        }
        w?.isVisible = false
        nowPlaying.detach()
        Thread({

            runCatching { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(4_000) { engines?.shutdown() } } }
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            javax.swing.SwingUtilities.invokeLater {
                val exit = exitApp
                if (exit != null) exit() else kotlin.system.exitProcess(0)
            }
        }, "gugu-quit").start()
    }


    private fun macMenuAction(action: String) {
        when (action) {
            "about", "help" -> graph.nav.navigate(com.gugugaga.app.nav.Route.Settings("about"))

            "licenses" -> graph.nav.navigate(com.gugugaga.app.nav.Route.Settings(com.gugaart.ui.screens.settings.OpenSourceLicenses.KEY))
            "shortcuts" -> graph.nav.navigate(com.gugugaga.app.nav.Route.Settings("playback"))

            "switch-server" -> com.gugaart.ui.desktop.DesktopServerMenu.open = true
            "add-server" -> graph.nav.navigate(com.gugugaga.app.nav.Route.Servers)
            "check-update" -> graph.update.checkNow()
            "quit", "close-window" -> userQuit()

            "logout" -> com.gugaart.ui.desktop.DesktopAccountMenu.leaving = true
            "cast" -> com.gugaart.ui.desktop.PlayerCommandSink.castPanelRequested = true
            "minimize" -> controls.minimize()
            "always-on-top" -> controls.setAlwaysOnTop(!controls.alwaysOnTop)

            "pip" -> pictureInPicture?.toggle()

            else -> if (action.startsWith(MacMenuModel.SERVER_ACTION)) com.gugaart.ui.desktop.DesktopServerMenu.switchToKey(action.removePrefix(MacMenuModel.SERVER_ACTION))
        }
    }


    private fun refreshDockMenu() {
        scope.launch {
            val resume = runCatching {
                graph.session.session.value?.client?.let { c -> c.publicOnly(c.getResume(limit = c.roomFor(3, 30)).items).take(3) }.orEmpty()
            }.getOrNull().orEmpty()
            val reprintReady = com.gugaart.ui.desktop.DesktopCommandSink.reprintReady?.invoke() == true
            val entries = dockMenuItems(resumeTitlesOf(resume), reprintReady)
            javax.swing.SwingUtilities.invokeLater {
                runCatching {
                    val tb = java.awt.Taskbar.getTaskbar()
                    if (!java.awt.Taskbar.isTaskbarSupported() || !tb.isSupported(java.awt.Taskbar.Feature.MENU)) return@runCatching
                    val menu = java.awt.PopupMenu()
                    entries.forEachIndexed { i, entry ->
                        val item = java.awt.MenuItem(entry.label)

                        item.isEnabled = entry.enabled
                        item.addActionListener {
                            when {
                                i < resume.size -> resume.getOrNull(i)?.let { graph.nav.navigate(com.gugugaga.app.nav.Route.Play(it.id)) }
                                entry.label == "搜索…" -> com.gugaart.ui.desktop.DesktopCommandSink.sink?.invoke(com.gugaart.ui.desktop.DesktopCommand.Search)
                                else -> com.gugaart.ui.desktop.DesktopCommandSink.sink?.invoke(com.gugaart.ui.desktop.DesktopCommand.Reprint)
                            }
                        }
                        menu.add(item)
                    }
                    tb.menu = menu
                }
            }
        }
    }

    companion object {

        private val WINDOW_INK = java.awt.Color(0x0A, 0x0A, 0x12)


        fun start(o: MacOptions) {
            MacSession(o).run()
        }
    }
}