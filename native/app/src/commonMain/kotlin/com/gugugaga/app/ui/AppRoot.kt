package com.gugugaga.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import com.gugugaga.app.AppGraph
import com.gugugaga.app.model.deskUiScale
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.isImmersiveRoute
import com.gugugaga.app.nav.isPlayerRoute
import com.gugugaga.app.session.SessionEvent
import com.gugugaga.app.settings.PerfPref
import com.gugugaga.app.settings.ThemePref
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.ds.components.ToastHost
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassCaps
import com.gugugaga.ds.glass.GlassScene
import com.gugugaga.ds.glass.LocalGlassStrength
import com.gugugaga.ds.glass.chooseGlassBackend
import com.gugugaga.ds.glass.platformGlassCaps
import com.gugugaga.ds.physics.MotionPrefs
import com.gugugaga.app.ui.mascot.LocalMascotPointer
import com.gugugaga.app.ui.mascot.installMascotPointerTracking
import com.gugugaga.app.ui.mascot.rememberMascotPointerState
import com.gugugaga.ds.theme.Accent
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.ThemeName
import com.gugugaga.ds.theme.UiMode

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided: wrap the screen in GuguApp") }
val LocalOptionalGraph = staticCompositionLocalOf<AppGraph?> { null }


private val clearBackdrop: ImageBitmap by lazy { com.gugugaga.ds.components.PageBackdrops.solid(androidx.compose.ui.graphics.Color.Transparent) }






fun glassBackendFor(perf: PerfPref, caps: GlassCaps, override: GlassBackend? = null): GlassBackend {
    if (override != null) return chooseGlassBackend(caps, override)
    val best = chooseGlassBackend(caps)
    return when (perf) {
        PerfPref.Auto, PerfPref.High -> best
        PerfPref.Mid -> if (best == GlassBackend.Solid) GlassBackend.Solid else GlassBackend.Plates
        PerfPref.Low -> GlassBackend.Solid
    }
}






@Suppress("UNUSED_PARAMETER")
fun effectiveTheme(pref: ThemePref, systemDark: Boolean, immersive: Boolean): ThemeName = ThemeName.Dark


@Stable
class BackdropState {
    var cover by mutableStateOf<ImageBitmap?>(null)


    var look by mutableStateOf(WashLook.Hero)


    var wash by mutableStateOf<ImageBitmap?>(null)


    var homeCover by mutableStateOf<ImageBitmap?>(null)


    var washSource by mutableStateOf(WashSource.None)
}

val LocalBackdrop = staticCompositionLocalOf { BackdropState() }

@Composable
fun UseBackdropCover(cover: ImageBitmap?) {
    val s = LocalBackdrop.current

    val home = LocalOptionalGraph.current?.nav?.route is Route.Home
    DisposableEffect(cover) {
        s.cover = cover
        s.look = WashLook.Hero
        if (home && cover != null) s.homeCover = cover
        onDispose { if (s.cover === cover) s.cover = null }
    }
}






@Composable
fun GuguApp(graph: AppGraph, windowSize: DpSize? = null) {
    val deps = graph.deps
    val settings by graph.settings.state.collectAsState()
    val ui = settings.uiSettings
    val route = graph.nav.route

    val immersive = isImmersiveRoute(route) || (deps.uiMode == UiMode.Tv && route is Route.Login)

    val player = isPlayerRoute(route)
    val systemDark = isSystemInDarkTheme() || deps.uiMode == UiMode.Tv
    val theme = effectiveTheme(ui.theme, systemDark, immersive || player)
    val look = ui.backdropLook
    val backdropState = remember { BackdropState() }

    val atmosphereState = remember { AtmosphereState() }
    val caps = remember { platformGlassCaps() }

    var glFailed by remember { mutableStateOf<String?>(null) }
    val backend = glassBackendFor(ui.perf, caps, deps.glassBackendOverride).let { if (glFailed != null && it == GlassBackend.ControlledGl) GlassBackend.Plates else it }


    LaunchedEffect(graph) { graph.session.restore() }

    LaunchedEffect(graph) {
        graph.update.startAutoCheck()

        graph.deps.updateInstallProblem?.invoke()?.let { graph.update.reportInstallProblem(it) }
    }
    LaunchedEffect(graph) {
        graph.session.events.collect { e ->
            when (e) {
                SessionEvent.Expired -> graph.toasts.show("登录已失效", "请重新登录", ToastTone.Warning)
                is SessionEvent.FailedOver -> graph.toasts.show("已切换到备用线路", e.remark.ifEmpty { e.url }, ToastTone.Info, durationMs = 4000)
            }
        }
    }






    val baseDensity = LocalDensity.current
    val realWin = windowSize ?: with(baseDensity) {
        val px = LocalWindowInfo.current.containerSize
        DpSize(px.width.toDp(), px.height.toDp())
    }
    val k = if (deps.uiMode == UiMode.Desktop) deskUiScale(realWin.width.value.toDouble()) else 1.0
    val uiDensity = if (k == 1.0) baseDensity else Density(baseDensity.density * k.toFloat(), baseDensity.fontScale * k.toFloat())
    val layoutWin = if (k == 1.0) realWin else DpSize(realWin.width / k.toFloat(), realWin.height / k.toFloat())
    CompositionLocalProvider(LocalDensity provides uiDensity) {
    GuguTheme(
        theme = theme,
        uiMode = deps.uiMode,
        palette = Accent.NEUTRAL,
        look = look,
        motion = MotionPrefs(tv = deps.uiMode == UiMode.Tv, reducedMotion = deps.reducedMotion(), lowPerf = ui.perf == PerfPref.Low),
        windowSize = layoutWin,
    ) {
        var scene by remember { mutableStateOf(IntSize.Zero) }
        val page = rememberAppBackdrop(backdropState, scene)

        val backdrop = if (player && deps.player?.videoUnderUi == true) clearBackdrop else page
        val mascotPointer = rememberMascotPointerState()
        CompositionLocalProvider(
            LocalGraph provides graph, LocalOptionalGraph provides graph, LocalBackdrop provides backdropState, LocalGlassStrength provides ui.glassStrength.toFloat(),
            com.gugugaga.ds.focus.LocalFocusRegistry provides graph.focus, com.gugugaga.ds.focus.LocalBackDispatcher provides graph.back,
            LocalMascotPointer provides mascotPointer, LocalAtmosphere provides atmosphereState,
        ) {
            GlassScene(
                backend = backend,
                backdrop = backdrop,
                modifier = Modifier.fillMaxSize().onSizeChanged { scene = it },

                liveBudget = com.gugugaga.ds.glass.GlassBudget.MAX_LIVE_PAGE,


                glLayer = deps.glLayer?.takeIf { !(player && deps.player?.videoUnderUi == true) }
                    ?.let { f -> { host: com.gugugaga.ds.glass.GlassHost, mod: Modifier -> f(host, mod) { msg -> glFailed = msg } } },
            ) {


                Box(Modifier.fillMaxSize().installMascotPointerTracking(mascotPointer)) {



                    Shell()
                    ToastHost(graph.toasts)

                    ForcedUpdateDialog()
                }
            }
        }
    }
    }
}
