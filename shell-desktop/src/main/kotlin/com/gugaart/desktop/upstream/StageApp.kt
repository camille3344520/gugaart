










package com.gugaart.desktop.upstream

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.isImmersiveRoute
import com.gugugaga.app.nav.isPlayerRoute
import com.gugugaga.app.nav.pageTitleForPath
import com.gugugaga.app.platform.WindowControls
import com.gugugaga.app.platform.installCrashReporting
import com.gugugaga.app.settings.uiSettings
import com.gugaart.desktop.desktopDeps
import com.gugaart.ui.GugaartApp
import com.gugugaga.app.ui.effectiveTheme
import com.gugugaga.desktop.player.VideoStage
import com.gugugaga.ds.theme.ThemeName
import java.awt.Cursor
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.io.File
import java.util.Properties


val NEUTRAL_DARK = java.awt.Color(0x0a, 0x0a, 0x12)
val NEUTRAL_LIGHT = java.awt.Color(0xef, 0xee, 0xec)
fun hexOf(c: java.awt.Color) = "#%02x%02x%02x".format(c.red, c.green, c.blue)






class StageWindowControls(private val stage: () -> VideoStage?, private val onClose: () -> Unit) : WindowControls {
    private var max by mutableStateOf(false)
    private var fs by mutableStateOf(false)

    private var pinned by mutableStateOf(false)
    override val maximized: Boolean get() = max
    override val fullscreen: Boolean get() = fs
    override val alwaysOnTop: Boolean get() = pinned

    fun sync() {
        val s = stage() ?: return
        max = s.isMaximized
        fs = s.isFullscreen
        pinned = s.alwaysOnTop
    }

    override fun minimize() {
        stage()?.minimize()
    }

    override fun toggleMaximize() {
        stage()?.toggleMaximized()
        sync()
    }

    override fun close() = onClose()

    override fun setFullscreen(on: Boolean) {
        stage()?.setFullscreen(on)
        sync()
    }

    override fun setAlwaysOnTop(on: Boolean) {
        pinned = on
        stage()?.setAlwaysOnTop(on)
    }

    @Composable
    override fun DragArea(modifier: Modifier, content: @Composable () -> Unit) {
        Box(
            modifier.pointerInput(Unit) {
                var lastDownAt = 0L
                awaitEachGesture {

                    val down = awaitFirstDown(requireUnconsumed = true)
                    val s = stage() ?: return@awaitEachGesture
                    val t = down.uptimeMillis
                    if (t - lastDownAt < 450) {
                        lastDownAt = 0L
                        toggleMaximize()
                        return@awaitEachGesture
                    }
                    lastDownAt = t
                    s.dragBegin()
                    while (true) {
                        val e = awaitPointerEvent()
                        if (e.changes.none { it.pressed }) break
                        s.dragUpdate()
                    }
                    s.dragEnd()
                    sync()
                }
            },
        ) { content() }
    }
}


@Composable
fun StageContent(stage: VideoStage, graph: AppGraph, controls: StageWindowControls, mpv: MpvHost, onPlayer: (Boolean) -> Unit = {}, wrap: @Composable (@Composable () -> Unit) -> Unit = { it() }) {
    val settings by graph.settings.state.collectAsState()
    val route = graph.nav.route

    val inPlayer = isPlayerRoute(route)
    LaunchedEffect(inPlayer) { onPlayer(inPlayer) }
    val dark = effectiveTheme(settings.uiSettings.theme, isSystemInDarkTheme(), isImmersiveRoute(route) || isPlayerRoute(route)) == ThemeName.Dark
    LaunchedEffect(dark) {
        val c = if (dark) NEUTRAL_DARK else NEUTRAL_LIGHT
        stage.setNeutral(c)
        mpv.setBackground(hexOf(c))
    }
    val title = "${pageTitleForPath(graph.nav.pathname)} · ${graph.deps.productName}"
    LaunchedEffect(title) {
        stage.frame.title = title
        stage.ui.title = title
    }

    androidx.compose.runtime.DisposableEffect(stage) {
        val l = object : java.awt.event.WindowAdapter() {
            override fun windowLostFocus(e: java.awt.event.WindowEvent?) { if (e?.oppositeWindow == null) com.gugaart.ui.lock.AppLock.onHidden() }
            override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { if (e?.oppositeWindow == null) com.gugaart.ui.lock.AppLock.onShown() }
        }


        stage.ui.addWindowFocusListener(l)
        stage.frame.addWindowFocusListener(l)
        onDispose {
            stage.ui.removeWindowFocusListener(l)
            stage.frame.removeWindowFocusListener(l)
        }
    }
    Box(Modifier.fillMaxSize()) {
        wrap { GugaartApp(graph) }
        if (!controls.fullscreen && !controls.maximized) ResizeBorder(stage)
    }
}


@Composable
private fun BoxScope.ResizeBorder(stage: VideoStage) {
    val e = 5.dp
    val c = 12.dp
    val L = VideoStage.Edge.LEFT
    val T = VideoStage.Edge.TOP
    val R = VideoStage.Edge.RIGHT
    val B = VideoStage.Edge.BOTTOM
    Grip(stage, L, Cursor.W_RESIZE_CURSOR, Modifier.align(Alignment.CenterStart).width(e).fillMaxHeight())
    Grip(stage, R, Cursor.E_RESIZE_CURSOR, Modifier.align(Alignment.CenterEnd).width(e).fillMaxHeight())
    Grip(stage, T, Cursor.N_RESIZE_CURSOR, Modifier.align(Alignment.TopCenter).height(e).fillMaxWidth())
    Grip(stage, B, Cursor.S_RESIZE_CURSOR, Modifier.align(Alignment.BottomCenter).height(e).fillMaxWidth())
    Grip(stage, L or T, Cursor.NW_RESIZE_CURSOR, Modifier.align(Alignment.TopStart).size(c))
    Grip(stage, R or T, Cursor.NE_RESIZE_CURSOR, Modifier.align(Alignment.TopEnd).size(c))
    Grip(stage, L or B, Cursor.SW_RESIZE_CURSOR, Modifier.align(Alignment.BottomStart).size(c))
    Grip(stage, R or B, Cursor.SE_RESIZE_CURSOR, Modifier.align(Alignment.BottomEnd).size(c))
}

@Composable
private fun Grip(stage: VideoStage, edges: Int, cursor: Int, modifier: Modifier) {
    Box(
        modifier
            .pointerHoverIcon(PointerIcon(Cursor.getPredefinedCursor(cursor)))
            .pointerInput(edges) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    stage.resizeBegin(edges)
                    while (true) {
                        val ev = awaitPointerEvent()
                        ev.changes.forEach { it.consume() }
                        if (ev.changes.none { it.pressed }) break
                        stage.resizeUpdate()
                    }
                    stage.resizeEnd()
                }
            },
    )
}





class WindowStateStore(private val file: File) {
    data class Saved(val bounds: Rectangle, val maximized: Boolean)

    fun load(): Saved? = runCatching {
        if (!file.isFile) return null
        val p = Properties().apply { file.inputStream().use(::load) }
        val r = Rectangle(p.getProperty("x").toInt(), p.getProperty("y").toInt(), p.getProperty("w").toInt(), p.getProperty("h").toInt())
        Saved(r, p.getProperty("maximized") == "true")
    }.getOrNull()

    fun save(s: Saved) {
        runCatching {
            file.parentFile?.mkdirs()
            val p = Properties()
            p["x"] = s.bounds.x.toString()
            p["y"] = s.bounds.y.toString()
            p["w"] = s.bounds.width.toString()
            p["h"] = s.bounds.height.toString()
            p["maximized"] = s.maximized.toString()
            file.outputStream().use { p.store(it, "gugaart window state") }
        }
    }

    companion object {

        fun initialBounds(saved: Rectangle?, default: java.awt.Dimension = java.awt.Dimension(1280, 800)): Rectangle {
            val ge = GraphicsEnvironment.getLocalGraphicsEnvironment()
            if (saved != null && saved.width >= 320 && saved.height >= 240) {
                val visible = ge.screenDevices.any { d ->
                    val i = d.defaultConfiguration.bounds.intersection(saved)
                    !i.isEmpty && i.width >= 120 && i.height >= 80
                }
                if (visible) return saved
            }
            val b = ge.maximumWindowBounds
            val w = minOf(default.width, (b.width * 0.92).toInt())
            val h = minOf(default.height, (b.height * 0.92).toInt())
            return Rectangle(b.x + (b.width - w) / 2, b.y + (b.height - h) / 2, w, h)
        }
    }
}


data class StageOptions(
    val dataDir: File,
    val route: com.gugugaga.app.nav.Route,
    val backend: com.gugugaga.ds.glass.GlassBackend? = null,

    val debug: com.gugugaga.app.platform.DebugOptions? = null,

    val bounds: Rectangle? = null,
    val persistWindow: Boolean = true,
    val alwaysOnTop: Boolean = false,

    val onExit: () -> Unit = { kotlin.system.exitProcess(0) },

    val uiMode: com.gugugaga.ds.theme.UiMode = com.gugugaga.ds.theme.UiMode.Desktop,

    val wrap: @Composable (@Composable () -> Unit) -> Unit = { it() },
)






class StageSession private constructor(val options: StageOptions) {
    val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    @Volatile var stage: VideoStage? = null
        private set
    val controls = StageWindowControls({ stage }, ::userQuit)
    val mpv = MpvHost(
        host = { stage?.takeIf { it.canvasHwnd != 0L } },
        extraArgs = listOf(
            "--gpu-shader-cache-dir=" + File(options.dataDir, "cache/mpv-shader").apply { mkdirs() }.absolutePath,
            "--vd-lavc-threads=0",

            "--force-media-title=gugaart",

            "--media-controls=no",
        ),
    )
    val vlc = VlcHost(
        host = { stage?.takeIf { it.canvasHwnd != 0L } },
    )
    val graph: AppGraph = AppGraph(
        desktopDeps(options.dataDir, options.uiMode, options.backend, controls, DesktopPlayerPlatform(mpv, vlc, keyWindow = { stage?.ui }, hasWindow = { stage != null }, passthrough = { com.gugaart.ui.data.audioPassthroughOf(graph.deps.local, graph.deps.platformLabel) }), options.debug, onQuit = ::quit),
        scope,
        options.route,
    )

    init {


        graph.log.sink = { level, message -> println("GuguPlayer [$level] $message") }
    }


    private val nowPlaying = com.gugaart.desktop.win.WindowsNowPlaying(graph) { stage?.frame }
    private val windowState = WindowStateStore(File(options.dataDir, "window-state.properties"))
    @Volatile private var quitting = false
    private var minimum: com.gugaart.desktop.StageMinimum? = null

    private fun open() {
        val saved = if (options.persistWindow) windowState.load() else null
        val bounds = options.bounds ?: com.gugaart.desktop.openOnItsScreen(WindowStateStore.initialBounds(saved?.bounds))


        val s = VideoStage(graph.deps.productName, NEUTRAL_DARK, bounds, alwaysOnTop = options.alwaysOnTop, onKey = { e -> com.gugugaga.app.player.PlayerKeyRouter.dispatch(e) }, onCloseRequest = ::userQuit) { st ->
            StageContent(st, graph, controls, mpv, { minimum?.player = it; if (!it) nowPlaying.detach() }) { app -> options.wrap { nowPlaying.Provide(app) } }
        }
        stage = s

        if (options.bounds == null && options.uiMode == com.gugugaga.ds.theme.UiMode.Desktop) minimum = com.gugaart.desktop.StageMinimum(s)

        com.gugaart.desktop.AppIcon.apply(s.frame, s.ui)
        s.onStateChange = {
            controls.sync()
            minimum?.apply()
        }
        s.show()
        minimum?.apply()
        if (options.bounds == null && saved?.maximized == true) s.setMaximized(true)
        s.ui.toFront()
        s.focusUiContent()
        controls.sync()
    }


    private fun userQuit() {
        if (!quitting && com.gugaart.ui.download.DownloadSheet.holdQuit(::quit)) return
        quit()
    }


    fun quit() {
        if (quitting) return
        quitting = true
        nowPlaying.close()
        val s = stage
        if (s != null && options.persistWindow) {
            val r = s.normalDeviceRect
            val k = s.scale
            if (r != null) windowState.save(WindowStateStore.Saved(Rectangle((r.left / k).toInt(), (r.top / k).toInt(), (r.width / k).toInt(), (r.height / k).toInt()), s.isMaximized))
        }
        s?.ui?.isVisible = false
        s?.frame?.isVisible = false
        Thread({
            runCatching { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(4_000) { mpv.shutdown(); vlc.shutdown() } } }
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            javax.swing.SwingUtilities.invokeLater {
                runCatching { s?.dispose() }
                options.onExit()
            }
        }, "gugu-quit").start()
    }

    companion object {

        fun start(o: StageOptions): StageSession {
            val session = StageSession(o)
            installDesktopCrashGuard(session.graph)

            val open = {
                com.gugaart.ui.tvbox.startTvBox(session.graph)
                session.open()
            }
            if (javax.swing.SwingUtilities.isEventDispatchThread()) open() else javax.swing.SwingUtilities.invokeAndWait { open() }
            return session
        }
    }
}







internal fun installDesktopCrashGuard(graph: AppGraph) {
    installCrashReporting(graph)
    Thread.setDefaultUncaughtExceptionHandler { thread, t ->
        if (!com.gugugaga.app.platform.CrashGuard.report(t)) {
            System.err.println("未捕获的异常（${thread.name}）：$t")
            t.printStackTrace()
        }
    }
}
