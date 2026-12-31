package com.gugaart.desktop

import com.gugaart.desktop.upstream.StageOptions
import com.gugaart.desktop.upstream.StageSession
import com.gugaart.desktop.upstream.windowsReducedMotion
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.parseRoute
import com.gugugaga.app.platform.CommentBlobStore
import com.gugugaga.app.platform.DebugOptions
import com.gugugaga.app.platform.DpapiKeyValueStore
import com.gugugaga.app.platform.FileBlobCache
import com.gugugaga.app.platform.FileLocalStore
import com.gugugaga.app.platform.LocalKeys
import com.gugugaga.app.platform.PlatformDeps
import com.gugugaga.app.platform.WindowControls
import com.gugugaga.app.platform.parseMockAccount
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.core.ClientInfo
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.theme.UiMode
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.util.UUID






















internal fun backupFileHost(): com.gugaart.ui.backup.BackupFileHost {
    fun dialog(title: String, mode: Int, name: String?): File? {
        var chosen: File? = null
        java.awt.EventQueue.invokeAndWait {
            val d = java.awt.FileDialog(null as java.awt.Frame?, title, mode)
            if (name != null) d.file = name else d.file = "*.json"
            d.setFilenameFilter { _, n -> n.endsWith(".json", true) }
            d.isVisible = true
            chosen = d.files.firstOrNull()
        }
        return chosen
    }
    return com.gugaart.ui.backup.BackupFileHost(
        save = { name, text ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val f = dialog("导出配置备份", java.awt.FileDialog.SAVE, name) ?: return@withContext false
                val target = if (f.name.endsWith(".json", true)) f else File(f.parentFile, f.name + ".json")
                target.writeText(text, Charsets.UTF_8)
                true
            }
        },
        open = {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val f = dialog("从备份恢复", java.awt.FileDialog.LOAD, null) ?: return@withContext null

                if (f.length() > 4L * 1024 * 1024) "" else f.readText(Charsets.UTF_8)
            }
        },
    )
}

internal fun fontImportHost(dataDir: File): com.gugaart.ui.data.FontImportHost {
    val dir = File(dataDir, "fonts")
    return com.gugaart.ui.data.FontImportHost(
        pick = {
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var chosen: File? = null
                java.awt.EventQueue.invokeAndWait {
                    val d = java.awt.FileDialog(null as java.awt.Frame?, "导入弹幕字体", java.awt.FileDialog.LOAD)
                    d.file = "*.ttf;*.otf"
                    d.setFilenameFilter { _, name -> name.endsWith(".ttf", true) || name.endsWith(".otf", true) }
                    d.isVisible = true
                    chosen = d.files.firstOrNull()
                }
                chosen
            }
            if (file == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {

                if (file.length() > com.gugaart.ui.data.ImportedFontStore.MAX_BYTES) com.gugaart.ui.data.PickedFont(file.name, ByteArray(0), tooLarge = true)
                else com.gugaart.ui.data.PickedFont(file.name, file.readBytes())
            }
        },
        write = { name, bytes ->
            dir.mkdirs()
            File(dir, name).also { it.writeBytes(bytes) }.absolutePath
        },
        delete = { path -> File(path).takeIf { it.parentFile == dir }?.delete() },
        exists = { path -> File(path).isFile },
        pickSubtitle = {
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var chosen: File? = null
                java.awt.EventQueue.invokeAndWait {
                    val d = java.awt.FileDialog(null as java.awt.Frame?, "选择字幕文件", java.awt.FileDialog.LOAD)
                    d.file = "*.srt;*.ass;*.ssa;*.zip"
                    d.setFilenameFilter { _, name -> listOf(".srt", ".ass", ".ssa", ".zip").any { name.endsWith(it, true) } }
                    d.isVisible = true
                    chosen = d.files.firstOrNull()
                }
                chosen
            }
            if (file == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (file.length() > com.gugaart.ui.subtitle.LocalSubtitleFile.MAX_BYTES) com.gugaart.ui.data.PickedFont(file.name, ByteArray(0), tooLarge = true)
                else com.gugaart.ui.data.PickedFont(file.name, file.readBytes())
            }
        },
    )
}

fun main(args: Array<String>) {

    com.gugaart.ui.data.BootPerf.startMs = com.gugugaga.core.currentTimeMillis()

    com.gugaart.desktop.mac.PerfMarks.mark("main")

    com.gugugaga.core.SystemProxySelector.install()
    val opt = args.mapNotNull { a -> a.removePrefix("--").split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

    com.gugaart.ui.servers.ServerImport.openLink(opt["add-server"])
    val dev = System.getProperty("gugaart.dev") == "true"
    if (dev) println("GuguPlayer [perf] args ${args.joinToString(" ")}")
    val dataDir = opt["data-dir"]?.let(::File) ?: defaultDataDir()

    IconRefresh.runOnce(dataDir, BuildInfo.APP_VERSION, dev)
    val backend = opt["backend"]?.let { b -> GlassBackend.entries.firstOrNull { it.name.equals(b, ignoreCase = true) } }
    val uiMode = when (opt["ui"]?.lowercase()) {
        "phone" -> UiMode.Phone
        "tv" -> UiMode.Tv
        else -> UiMode.Desktop
    }
    val route = opt["route"]?.let(::parseRoute) ?: Route.Home
    val bounds = opt["bounds"]?.split(",")?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 4 }?.let { Rectangle(it[0], it[1], it[2], it[3]) }
        ?: if (uiMode == UiMode.Phone) Rectangle(60, 60, 905, 412) else null


    val mock = System.getProperty("gugaart.mockAccount")?.takeIf { dev && Regex("""^https?://[^\s"\\]+$""").matches(it) }
    val debug = if (mock != null) DebugOptions(mockAccount = parseMockAccount("""{"server":"$mock","username":"demo","password":"demo"}"""), defaultSecrets = System.getenv("GUGAART_DMJIT_DANMAKU")?.let { com.gugugaga.app.platform.DefaultSecrets(danmakuApiUrl = it) }) else DebugOptions.None

    if (dev) com.gugaart.ui.data.DevMockServers.urls = com.gugaart.ui.data.DevMockServers.parseArg(opt["mock-servers"])

    if (System.getProperty("os.name").startsWith("Mac")) {

        com.gugaart.desktop.mac.macSystemProperties().forEach { (k, v) -> System.setProperty(k, v) }

        com.gugaart.ui.download.Downloads.host = DesktopDownloadHost(opt["data-dir"]?.let(::File) ?: com.gugaart.desktop.mac.macDataDir(null))
        com.gugaart.desktop.mac.MacSession.start(
            com.gugaart.desktop.mac.MacOptions(
                dataDir = opt["data-dir"]?.let(::File) ?: com.gugaart.desktop.mac.macDataDir(null),
                route = route,
                backend = backend,
                uiMode = uiMode,
                bounds = bounds,
                debug = debug,
                probeDir = opt["probe"]?.takeIf { dev }?.let(::File),
                probeRounds = opt["probe-rounds"]?.toIntOrNull()?.coerceIn(1, 20) ?: 1,
                probeExtras = opt["probe-extras"] == "true",
                probeSearch = opt["probe-search"],
                probeSecs = opt["probe-secs"]?.toIntOrNull()?.coerceIn(5, 600) ?: 40,
                probeStrm = opt["probe-strm"]?.takeIf { it in setOf("auto", "direct", "proxy") },

                acceptScenarios = opt["accept"]?.takeIf { dev }?.let { com.gugaart.desktop.mac.accept.parseScenarioList(it, com.gugaart.desktop.mac.accept.AcceptScenarios.NAMES) },
                acceptOut = opt["accept-out"]?.takeIf { dev && opt["accept"] != null }?.let(::File),
                acceptMerge = opt["accept-merge"] == "true",

                perfOut = opt["perf"]?.takeIf { com.gugaart.desktop.mac.PerfMarks.enabled }?.let(::File),
                perfSteps = opt["perf-steps"]?.split(",", "+")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: listOf("cold", "idle", "play", "switch"),
            ),
        )
        return
    }


    com.gugaart.tvbox.TvBoxFeature.enabled = DesktopEdition.current.tvbox

    com.gugaart.ui.download.Downloads.host = DesktopDownloadHost(dataDir)
    val probe = opt["probe"]?.takeIf { dev }?.let { ViewportProbe(File(it), opt["engine"], route) }

    val drive = opt["perf-drive"]?.takeIf { dev }?.let { com.gugaart.desktop.perf.PerfDrive(com.gugaart.desktop.perf.PerfDrive.parse(it)) }
    val session = StageSession.start(
        StageOptions(
            dataDir = dataDir,

            route = if (probe != null) Route.Home else route,
            backend = backend,
            debug = debug,
            bounds = bounds,
            persistWindow = bounds == null,
            uiMode = uiMode,


            wrap = { content ->
                androidx.compose.runtime.CompositionLocalProvider(
                    com.gugaart.ui.data.LocalFontImport provides fontImportHost(dataDir),
                    com.gugaart.ui.backup.LocalBackupFiles provides backupFileHost(),
                    com.gugaart.ui.desktop.LocalFileDrop provides ::fileDrop,
                ) {
                    (drive?.wrap ?: { it() }) { (probe?.wrap ?: { it() })(content) }
                }
            },
        ),
    )

    com.gugaart.ui.data.BootPerf.elapsedMs().takeIf { it >= 0 }?.let { println("GuguPlayer [perf] boot window-shown +$it ms") }
    if (dev) com.gugaart.desktop.perf.UiStallWatch.start()
    probe?.run(session)
    drive?.run(session)
}

private fun defaultDataDir(): File {
    val base = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let(::File) ?: File(System.getProperty("user.home"), ".config")
    return File(base, DesktopEdition.current.dataFolder)
}





internal fun desktopDeps(
    dataDir: File,
    uiMode: UiMode,
    backend: GlassBackend?,
    controls: WindowControls? = null,
    player: PlayerPlatform? = null,
    debug: DebugOptions? = null,
    onQuit: () -> Unit = { kotlin.system.exitProcess(0) },
    edition: DesktopEdition = DesktopEdition.current,
): PlatformDeps {
    val local = FileLocalStore(File(dataDir, "local.json"))
    val secure = DpapiKeyValueStore(File(dataDir, "gugu-secure-store.json"))

    val secureForApp = com.gugaart.ui.danmaku.withDanmakuRelay(secure, local, debug?.defaultSecrets?.danmakuApiUrl)

    com.gugaart.ui.trakt.TraktService.install(BuildInfo.TRAKT_CLIENT_ID, BuildInfo.TRAKT_CLIENT_SECRET)

    com.gugaart.ui.cast.Cast.host = com.gugaart.ui.cast.DlnaCastHost()

    val deviceId = local.get(LocalKeys.DEVICE_ID) ?: "gugaart-${UUID.randomUUID()}".also { local.set(LocalKeys.DEVICE_ID, it) }
    val computer = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() }

    val dev = System.getProperty("gugaart.dev") == "true"
    val updater = if (dev) null else com.gugugaga.app.update.DesktopUpdateHost(
        updateDir = File(dataDir, "cache/update"),
        appExe = { com.gugugaga.app.update.DesktopUpdateHost.launcherExe() },
        onQuit = onQuit,
    )

    com.gugaart.ui.search.SearchIndexStore.disk = FileBlobCache(File(dataDir, "cache/search-index"), maxEntries = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_BYTES)

    com.gugaart.ui.screens.home.HomeStore.disk = FileBlobCache(File(dataDir, "cache/home"), maxEntries = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_BYTES)

    com.gugaart.ui.search.SearchIndexStore.perf = { println("GuguPlayer [perf] $it") }

    com.gugaart.ui.data.ExtraStore.install(com.gugaart.ui.data.extraPlaceOf(File(dataDir, "extras/data.json")))
    return PlatformDeps(
        uiMode = uiMode,
        identity = ClientInfo(device = if (computer != null) "Windows · $computer" else "Windows PC", deviceId = deviceId, version = BuildInfo.APP_VERSION),
        local = local,
        secure = secureForApp,
        secureMode = { secure.mode },
        appVersion = BuildInfo.APP_VERSION,
        platformLabel = "${System.getProperty("os.name")} ${System.getProperty("os.version")} · JVM ${System.getProperty("java.version")}",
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

        fetchImageBytes = if (edition.tvbox) com.gugaart.tvbox.tvboxPicFetcher() else null,
        danmakuComments = CommentBlobStore(
            FileBlobCache(File(dataDir, "cache/danmaku-comments"), maxEntries = Int.MAX_VALUE, maxBytes = com.gugugaga.danmaku.match.COMMENT_CACHE_MAX_BYTES),
        ),
        reducedMotion = { windowsReducedMotion() },

        productName = edition.appName,

        updateHost = updater?.let { com.gugaart.ui.update.GithubUpdate.wrap(it, edition.updateAssetKey) },
        updateInstallProblem = updater?.let { u -> { u.readLastResultAndClear() } },
        updateConfig = if (updater == null) com.gugugaga.app.update.UpdateConfig(versionName = BuildInfo.APP_VERSION, versionCode = BuildInfo.VERSION_CODE)
        else com.gugaart.ui.update.GithubUpdate.config(BuildInfo.APP_VERSION, BuildInfo.VERSION_CODE, edition.updateAssetKey),

        updateTransport = updater?.let { com.gugaart.ui.update.UpdateCheckTransport(com.gugugaga.core.KtorTransport(com.gugugaga.core.platformHttpClient())) },
    )
}
