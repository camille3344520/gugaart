package com.gugaart.ios

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.window.ComposeUIViewController
import com.gugaart.ui.GugaartApp
import com.gugaart.ui.theme.LocalPhoneHost
import com.gugaart.ui.theme.LocalPhoneInsets
import com.gugaart.ui.theme.PhoneInsets
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.UIKit.UIViewAutoresizingFlexibleHeight
import platform.UIKit.UIViewAutoresizingFlexibleWidth
import platform.UIKit.UIViewController
import platform.UIKit.addChildViewController
import platform.UIKit.colorNamed
import platform.UIKit.didMoveToParentViewController







private val statusBarTaps = MutableSharedFlow<Unit>(extraBufferCapacity = 8)


fun openAddLink(url: String) {
    com.gugaart.ui.servers.ServerImport.openLink(url)
}


fun onStatusBarTap() {
    statusBarTaps.tryEmit(Unit)
}


fun registerBackgroundWork() {
    com.gugaart.ui.download.IosDownloadHost.registerBackgroundTask()
}


private val engines by lazy { com.gugugaga.player.apple.AppleMpvEngines(hostView = { videoHost }, background = "#000000", subFontsDir = subFontsDir(), localFiles = listOf(downloadsDir())) }


private val graph: AppGraph by lazy {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val g = AppGraph(iosDeps(playerPlatform), scope, Route.Home)

    com.gugaart.ui.update.OwnVerifier.install(g)

    engines.refreshDisplay()
    scope.launch { engines.displayHdr.collect { hdr -> com.gugaart.ui.player.DeviceAv.caps = iosAvCaps(hdr) } }

    IosMedia.start(engines, playerPlatform)

    IosNowPlaying.artworkUrl = { snap ->
        val item = snap.item
        val client = g.session.session.value?.client
        if (item == null || client == null || com.gugaart.ui.player.PrivatePlay.covers(snap)) null
        else client.itemImage(item, com.gugugaga.core.ImageKind.Poster, com.gugugaga.core.ImageUrlOptions(maxWidth = 600, format = com.gugugaga.core.ImageFormat.Jpg))
    }

    Accept.start(g, engines, playerPlatform)
    g
}

private val playerPlatform by lazy { IosPlayerPlatform(engines) }

private val host by lazy { iosHost(statusBarTaps) }








fun MainViewController(): UIViewController {
    val compose = composeController()
    val container = UIViewController()
    val root = container.view
    root.backgroundColor = UIColor.colorNamed("LaunchBackground") ?: UIColor.blackColor
    val pictures = UIView(frame = root.bounds)
    pictures.backgroundColor = UIColor.blackColor
    pictures.userInteractionEnabled = false
    pictures.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
    pictures.hidden = !IosChrome.player
    root.addSubview(pictures)
    container.addChildViewController(compose)
    compose.view.setFrame(root.bounds)
    compose.view.autoresizingMask = UIViewAutoresizingFlexibleWidth or UIViewAutoresizingFlexibleHeight
    compose.view.backgroundColor = UIColor.clearColor
    compose.view.opaque = false
    root.addSubview(compose.view)
    compose.didMoveToParentViewController(container)
    videoHost = pictures
    return container
}


@OptIn(ExperimentalComposeUiApi::class)
private fun composeController(): UIViewController = ComposeUIViewController(configure = { opaque = false }) {
    val app = remember { graph }
    val density = LocalDensity.current
    val dir = LocalLayoutDirection.current

    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val insets = with(density) {
        PhoneInsets(
            top = bars.getTop(this).toDp(),
            bottom = bars.getBottom(this).toDp(),
            left = bars.getLeft(this, dir).toDp(),
            right = bars.getRight(this, dir).toDp(),
        )
    }
    val files = remember { iosBackupFileHost() }
    val fonts = remember { iosFontImportHost() }
    val biometric = remember { iosBiometricHost() }

    val onPlayer = app.nav.pathname.startsWith("/play")
    LaunchedEffect(onPlayer) { if (!onPlayer) IosNowPlaying.detach() }
    CompositionLocalProvider(
        LocalPhoneHost provides host,
        LocalPhoneInsets provides insets,
        com.gugaart.ui.backup.LocalBackupFiles provides files,
        com.gugaart.ui.data.LocalFontImport provides fonts,
        com.gugaart.ui.lock.LocalBiometric provides biometric,

        com.gugaart.ui.player.LocalPlaySessionSink provides {
            IosNowPlaying.attach(it)
            IosMedia.attach(it, engines)
            Accept.onController(it.controller)
            Accept.onPlaySession(it)
        },
    ) {
        Accept.Content { GugaartApp(app) }
    }
}
