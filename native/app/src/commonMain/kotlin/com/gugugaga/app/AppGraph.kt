package com.gugugaga.app

import com.gugugaga.app.danmaku.DanmakuService
import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.navLayoutFor
import com.gugugaga.app.data.ImageLoader
import com.gugugaga.app.data.QueryClient
import com.gugugaga.app.platform.AppLog
import com.gugugaga.app.platform.DefaultPlaybackLauncher
import com.gugugaga.app.platform.LocalKeyValueStore
import com.gugugaga.app.platform.PlatformDeps
import com.gugugaga.app.platform.PlaybackLauncher
import com.gugugaga.app.session.SessionManager
import com.gugugaga.app.settings.SecretsStore
import com.gugugaga.app.settings.SettingsStore
import com.gugugaga.app.settings.updateAutoDownload
import com.gugugaga.ds.components.ToastState
import com.gugugaga.ds.focus.BackDispatcher
import com.gugugaga.ds.focus.FocusRegistry
import com.gugugaga.ds.focus.RouteFocusMemory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope








class AppGraph(
    val deps: PlatformDeps,

    val scope: CoroutineScope,
    initialRoute: Route = Route.Home,
) {




    val launchPath: String = initialRoute.path
    val settings: SettingsStore by lazy { SettingsStore(deps.local) }
    val session: SessionManager by lazy { SessionManager(deps, scope) }
    val nav: NavController = NavController(initialRoute) { navLayoutFor(deps.uiMode) }


    val focus: FocusRegistry = FocusRegistry()
    val back: BackDispatcher = BackDispatcher().also { b -> nav.overlayBack = { b.dispatch() } }


    val focusMemory: RouteFocusMemory = RouteFocusMemory()


    var enterPage: (() -> Boolean)? = null
    val toasts: ToastState = ToastState()


    val log: AppLog = AppLog()

    init {


        com.gugugaga.core.TmdbHosts.log = { line -> log.warn(line) }


        com.gugugaga.app.media.RemoteImages.disk = deps.imageCache?.let { com.gugugaga.app.data.ImageDiskCache(it) }
    }


    val startupLog: com.gugugaga.app.player.StartupLog = com.gugugaga.app.player.StartupLog()


    var playerParallelStart: Boolean = true


    val secrets: SecretsStore by lazy { SecretsStore(deps.secure, deps.debug.defaultSecrets) }





    val accelerator: com.gugugaga.app.accel.AcceleratorController by lazy { com.gugugaga.app.accel.AcceleratorController(settings, log, scope) }


    val danmaku: DanmakuService by lazy {
        DanmakuService(
            secrets,
            LocalKeyValueStore(deps.local),


            tmdbTransport = deps.transport?.let { lazyOf(it) } ?: lazy { com.gugugaga.core.KtorTransport(com.gugugaga.core.platformTmdbHttpClient()) },

            tmdbBaseUrl = deps.debug.defaultSecrets?.tmdbBaseUrl,


            userAgent = danmakuUserAgent(deps),
            diag = { line -> log.warn(line) },

            commentStore = deps.danmakuComments,
            note = { line -> log.warn(line) },
        )
    }


    val queries: QueryClient = QueryClient()


    private val imageFetcher = com.gugugaga.app.data.HttpFetcher()
    private val fetchImageBytes: suspend (String) -> ByteArray? = { url -> deps.fetchImageBytes?.invoke(url) ?: imageFetcher.fetch(url) }

    val images: ImageLoader by lazy { ImageLoader(scope, disk = com.gugugaga.app.data.ImageDiskCache(deps.imageCache), fetch = fetchImageBytes) }





    val logos: com.gugugaga.app.data.TmdbLogoCache by lazy {
        com.gugugaga.app.data.TmdbLogoCache(deps.local, deps.blobCache, { kind, id -> danmaku.tmdbLogos(kind, id) }, fetchImageBytes)
    }





    val tmdbTargets: com.gugugaga.app.data.TmdbTargetResolver by lazy {
        com.gugugaga.app.data.TmdbTargetResolver { session.session.value?.client }
    }






    val playbackPrefetch: com.gugugaga.app.player.PlaybackInfoPrefetchCache by lazy { com.gugugaga.app.player.PlaybackInfoPrefetchCache(scope) }


    var playbackPrefetchEnabled: Boolean = true





    val strmRedirects: com.gugugaga.app.net.StrmRedirectCache by lazy { com.gugugaga.app.net.StrmRedirectCache() }





    val mediaPreloads: com.gugugaga.app.player.MediaPreloads by lazy {
        com.gugugaga.app.player.MediaPreloads(scope, { if (mediaPreloadEnabled) deps.player?.preloader else null }, log = { line -> log.add("perf", line) })
    }


    var mediaPreloadEnabled: Boolean = true





    var scrubDwellMs: Long = com.gugugaga.app.player.SCRUB_DWELL_MS


    val playback: PlaybackLauncher by lazy { deps.playbackLauncher ?: DefaultPlaybackLauncher(nav) }





    val update: com.gugugaga.app.update.UpdateController by lazy {
        com.gugugaga.app.update.UpdateController(
            config = deps.updateConfig,
            transport = deps.updateTransport ?: deps.transport ?: com.gugugaga.core.KtorTransport(com.gugugaga.core.platformHttpClient()),
            host = deps.updateHost,
            local = deps.local,
            log = log,
            scope = scope,


            autoDownloadEnabled = { settings.value.updateAutoDownload },
            meteredNetwork = { deps.meteredNetwork?.invoke() == true },
        )
    }





    val queue: com.gugugaga.app.player.PlayQueueStore = com.gugugaga.app.player.PlayQueueStore()





    var returnTo: String? = null

    private var typingFields by mutableIntStateOf(0)


    val isTyping: Boolean get() = typingFields > 0

    fun typingFocusChanged(focused: Boolean) {
        typingFields = (typingFields + if (focused) 1 else -1).coerceAtLeast(0)
    }


    var searchFocusTick by mutableIntStateOf(0)
        private set

    fun requestSearchFocus() {
        searchFocusTick++
    }
}





fun danmakuUserAgent(deps: PlatformDeps): String {
    val platform = when (deps.uiMode) {
        com.gugugaga.ds.theme.UiMode.Phone -> "Android"
        com.gugugaga.ds.theme.UiMode.Tv -> "Android TV"
        com.gugugaga.ds.theme.UiMode.Desktop -> "Windows"
    }
    return "GuguGaga/${deps.appVersion} ($platform)"
}
