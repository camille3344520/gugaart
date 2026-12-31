package com.gugaart.desktop.mac

import com.gugaart.desktop.BuildInfo
import com.gugugaga.app.platform.DebugOptions
import com.gugugaga.app.platform.CommentBlobStore
import com.gugugaga.app.platform.FileBlobCache
import com.gugugaga.app.platform.FileLocalStore
import com.gugugaga.app.platform.DpapiKeyValueStore
import com.gugugaga.app.platform.PlainProtector
import com.gugugaga.app.platform.LocalKeys
import com.gugugaga.app.platform.PlatformDeps
import com.gugugaga.app.platform.WindowControls
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.app.update.UpdateConfig
import com.gugugaga.core.ClientInfo
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.theme.UiMode
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.InetAddress
import java.util.UUID





internal fun macDataDir(override: String?, home: String = System.getProperty("user.home")): File =
    override?.let(::File) ?: File(home, "Library/Application Support/GugaArt")










internal fun macDeps(
    dataDir: File,
    uiMode: UiMode,
    backend: GlassBackend?,
    controls: WindowControls? = null,
    player: PlayerPlatform? = null,
    debug: DebugOptions? = null,
    onQuit: () -> Unit = { kotlin.system.exitProcess(0) },
    reduceMotion: Boolean = readReduceMotion(),
    log: (String) -> Unit = { println("GuguPlayer [secure] $it") },
    dev: Boolean = System.getProperty("gugaart.dev") == "true",
    updateDir: File = MacUpdateHost.defaultDir(),
): PlatformDeps {
    val local = FileLocalStore(File(dataDir, "local.json"))



    val secure = DpapiKeyValueStore(File(dataDir, MacSecureStore.PLAIN_FILE), PlainProtector)

    val secureForApp = com.gugaart.ui.danmaku.withDanmakuRelay(secure, local, debug?.defaultSecrets?.danmakuApiUrl)
    com.gugaart.ui.trakt.TraktService.install(BuildInfo.TRAKT_CLIENT_ID, BuildInfo.TRAKT_CLIENT_SECRET)

    com.gugaart.ui.cast.Cast.host = com.gugaart.ui.cast.DlnaCastHost()
    val deviceId = local.get(LocalKeys.DEVICE_ID) ?: "gugaart-${UUID.randomUUID()}".also { local.set(LocalKeys.DEVICE_ID, it) }
    val host = runCatching { InetAddress.getLocalHost().hostName }.getOrNull()?.takeIf { it.isNotBlank() }
    val updater = if (dev) null else MacUpdateHost(updateDir, onQuit)

    com.gugaart.ui.search.SearchIndexStore.disk = FileBlobCache(File(dataDir, "cache/search-index"), maxEntries = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_BYTES)

    com.gugaart.ui.screens.home.HomeStore.disk = FileBlobCache(File(dataDir, "cache/home"), maxEntries = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_BYTES)

    com.gugaart.ui.data.ExtraStore.install(com.gugaart.ui.data.extraPlaceOf(File(dataDir, "extras/data.json")))
    return PlatformDeps(
        uiMode = uiMode,
        identity = ClientInfo(device = "Mac · " + (host ?: "Mac"), deviceId = deviceId, version = BuildInfo.APP_VERSION),
        local = local,
        secure = secureForApp,
        secureMode = { secure.mode },
        appVersion = BuildInfo.APP_VERSION,
        platformLabel = "macOS ${System.getProperty("os.version")} · JVM ${System.getProperty("java.version")}",
        debug = debug ?: DebugOptions.None,

        transport = com.gugaart.ui.servers.serverTransport(debug?.defaultSecrets?.tmdbBaseUrl),
        windowControls = controls,
        glassBackendOverride = backend,
        copyText = { text -> Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) },
        player = player,
        blobCache = FileBlobCache(File(dataDir, "cache/tmdb-logos")),
        imageCache = FileBlobCache(
            File(dataDir, "cache/images"),
            maxEntries = com.gugugaga.app.data.ImageDiskCache.MAX_ENTRIES,
            maxBytes = com.gugugaga.app.data.ImageDiskCache.MAX_BYTES,
        ),
        danmakuComments = CommentBlobStore(
            FileBlobCache(File(dataDir, "cache/danmaku-comments"), maxEntries = Int.MAX_VALUE, maxBytes = com.gugugaga.danmaku.match.COMMENT_CACHE_MAX_BYTES),
        ),

        reducedMotion = { reduceMotion },
        productName = "gugaart",

        updateHost = updater?.let { com.gugaart.ui.update.GithubUpdate.wrap(it) },
        updateInstallProblem = null,
        updateConfig = if (updater == null) UpdateConfig(versionName = BuildInfo.APP_VERSION, versionCode = BuildInfo.VERSION_CODE)
        else com.gugaart.ui.update.GithubUpdate.config(BuildInfo.APP_VERSION, BuildInfo.VERSION_CODE, MacUpdateHost.ASSET_KEY),

        updateTransport = updater?.let { com.gugaart.ui.update.UpdateCheckTransport(com.gugugaga.core.KtorTransport(com.gugugaga.core.platformHttpClient())) },
    )
}





internal fun readReduceMotion(run: (List<String>) -> String? = ::runQuiet): Boolean =
    run(listOf("defaults", "read", "com.apple.universalaccess", "reduceMotion"))?.trim() == "1"


private fun runQuiet(cmd: List<String>): String? = runCatching {
    val p = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    val out = p.inputStream.bufferedReader().readText()
    if (!p.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) {
        p.destroy()
        return@runCatching null
    }
    if (p.exitValue() == 0) out else null
}.getOrNull()






internal fun macSystemProperties(): Map<String, String> = mapOf(
    "apple.awt.application.appearance" to "NSAppearanceNameDarkAqua",
    "apple.awt.application.name" to "gugaart",
)