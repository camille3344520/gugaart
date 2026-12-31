package com.gugaart.ios

import com.gugaart.ui.theme.Distribution
import com.gugaart.ui.theme.HapticStyle
import com.gugaart.ui.theme.PhoneHost
import com.gugugaga.app.platform.CommentBlobStore
import com.gugugaga.app.platform.FileBlobCache
import com.gugugaga.app.platform.LocalKeys
import com.gugugaga.app.platform.PlatformDeps
import com.gugugaga.app.update.DownloadTarget
import com.gugugaga.app.update.InstallOutcome
import com.gugugaga.app.update.RangeResult
import com.gugugaga.app.update.RangeSource
import com.gugugaga.app.update.ReleaseAsset
import com.gugugaga.app.update.UpdateHost
import com.gugugaga.core.ClientInfo
import com.gugugaga.ds.theme.UiMode
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import kotlinx.coroutines.flow.Flow
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSUUID
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIDevice
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UIPasteboard
import platform.UIKit.UISelectionFeedbackGenerator
import platform.posix.uname
import platform.posix.utsname







@OptIn(ExperimentalForeignApi::class)
internal fun machineId(): String {
    NSProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"]?.let { return it.toString() }
    return memScoped {
        val u = alloc<utsname>()
        uname(u.ptr)
        u.machine.toKString()
    }
}

internal fun iosDeps(player: com.gugugaga.app.player.PlayerPlatform?): PlatformDeps {
    val support = appSupportDir()
    val caches = cachesDir()
    val local = FileLocalStore("$support/local.json")
    val secure = KeychainStore("com.gugugaga.art", "$support/secure-fallback.json")

    val danmakuSecure = com.gugaart.ui.danmaku.withDanmakuRelay(secure, local, null)

    com.gugaart.ui.cast.Cast.host = com.gugaart.ui.cast.IosDlnaCastHost()

    com.gugaart.ui.cast.AirPlayVideo.host = IosAirPlay.also { it.start() }

    if (com.gugaart.ui.download.Downloads.host == null) com.gugaart.ui.download.Downloads.host = com.gugaart.ui.download.IosDownloadHost(downloadsDir())

    com.gugaart.ui.trakt.TraktService.install(BuildInfo.TRAKT_CLIENT_ID, BuildInfo.TRAKT_CLIENT_SECRET)

    val deviceId = local.get(LocalKeys.DEVICE_ID) ?: "gugaart-${NSUUID().UUIDString.lowercase()}".also { local.set(LocalKeys.DEVICE_ID, it) }
    val machine = machineId()
    val system = UIDevice.currentDevice.systemVersion

    com.gugaart.ui.search.SearchIndexStore.disk = FileBlobCache("$caches/search-index", maxEntries = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.search.SearchIndexStore.DISK_MAX_BYTES)

    com.gugaart.ui.screens.home.HomeStore.disk = FileBlobCache("$caches/home", maxEntries = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_ENTRIES, maxBytes = com.gugaart.ui.screens.home.HomeStore.DISK_MAX_BYTES)

    com.gugaart.ui.data.ExtraStore.install(com.gugaart.ui.data.extraPlaceOf("$support/extras/data.json") { FileLocalStore("$support/extras/data.json") })
    return PlatformDeps(
        uiMode = UiMode.Phone,
        identity = ClientInfo(device = "iPhone · $machine", deviceId = deviceId, version = BuildInfo.APP_VERSION),
        local = local,
        secure = danmakuSecure,
        secureMode = { secure.mode },
        appVersion = BuildInfo.APP_VERSION,
        platformLabel = "iOS $system · $machine",
        copyText = { text -> UIPasteboard.generalPasteboard.string = text },
        player = player,

        debug = Accept.debugOptions(),

        transport = com.gugaart.ui.servers.serverTransport(),
        blobCache = FileBlobCache("$caches/tmdb-logos"),
        imageCache = FileBlobCache(
            "$caches/images",
            maxEntries = com.gugugaga.app.data.ImageDiskCache.MAX_ENTRIES,
            maxBytes = com.gugugaga.app.data.ImageDiskCache.MAX_BYTES,
        ),
        danmakuComments = CommentBlobStore(
            FileBlobCache("$caches/danmaku-comments", maxEntries = Int.MAX_VALUE, maxBytes = com.gugugaga.danmaku.match.COMMENT_CACHE_MAX_BYTES),
        ),
        reducedMotion = { UIAccessibilityIsReduceMotionEnabled() },
        productName = "gugaart",
        updateHost = IosUpdateHost(),
        updateConfig = iosUpdateConfig(),

        updateTransport = com.gugaart.ui.update.UpdateCheckTransport(com.gugugaga.core.KtorTransport(com.gugugaga.core.platformHttpClient())),
    )
}






internal fun iosUpdateConfig(): com.gugugaga.app.update.UpdateConfig {
    val (name, code) = Accept.updateVersion() ?: (BuildInfo.APP_VERSION to BuildInfo.VERSION_CODE)
    return com.gugaart.ui.update.GithubUpdate.config(name, code, IosUpdateHost.ASSET_KEY)
}






internal class IosUpdateHost : UpdateHost {
    override val assetKey: String = ASSET_KEY
    override val rangeSource: RangeSource = RangeSource { _, _, _ -> RangeResult(0, null, null, problem = NO_INSTALL) }
    override suspend fun createTarget(asset: ReleaseAsset): DownloadTarget? = null
    override fun canInstall(): Boolean = false
    override fun requestInstallPermission(): Boolean = false
    override suspend fun install(asset: ReleaseAsset, target: DownloadTarget): InstallOutcome = InstallOutcome.Failed(NO_INSTALL)

    companion object {

        const val ASSET_KEY = "ios-ipa"
        const val NO_INSTALL = "在 GitHub 发布页下载 .ipa，使用自签工具覆盖安装"
    }
}


internal fun iosHost(statusBarTaps: Flow<Unit>): PhoneHost = PhoneHost(
    systemBack = false,
    edgeBack = true,
    haptic = ::feel,

    airPlay = AirPlayPicker::show,
    pipInPage = true,
    distribution = Distribution.Sideload,
    platformName = "iPhone",
    statusBarTaps = statusBarTaps,
)


private fun feel(style: HapticStyle) {
    when (style) {
        HapticStyle.Selection -> UISelectionFeedbackGenerator().selectionChanged()
        HapticStyle.Light -> UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleLight).impactOccurred()
        HapticStyle.Medium -> UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium).impactOccurred()
        HapticStyle.Success -> UINotificationFeedbackGenerator().notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
    }
}
