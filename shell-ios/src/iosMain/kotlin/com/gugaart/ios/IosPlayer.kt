package com.gugaart.ios

import com.gugaart.ui.player.AvCaps
import com.gugugaga.app.player.PlatformFacts
import com.gugugaga.app.player.PlatformKind
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.app.player.SystemLevel
import com.gugugaga.core.EngineId
import com.gugugaga.player.apple.AppleMpvEngines
import kotlinx.cinterop.ExperimentalForeignApi
import platform.CoreGraphics.CGRectMake
import platform.MediaPlayer.MPVolumeView
import platform.Foundation.NSNumber
import platform.Foundation.numberWithLong
import platform.Foundation.setValue
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIInterfaceOrientationLandscapeRight
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationMaskLandscape
import platform.UIKit.UIInterfaceOrientationMaskPortrait
import platform.UIKit.UIScreen
import platform.UIKit.UISlider
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.UIWindowSceneGeometryPreferencesIOS
import platform.UIKit.setNeedsUpdateOfHomeIndicatorAutoHidden
import platform.UIKit.setNeedsUpdateOfSupportedInterfaceOrientations
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue







object IosChrome {

    var player = false
        private set


    var portrait = false
        private set

    fun setPlayer(on: Boolean) {
        if (player == on) return
        player = on
        if (!on) portrait = false
        dispatch_async(dispatch_get_main_queue()) {

            videoHost?.hidden = !player
            apply()
        }
    }

    fun setPortrait(on: Boolean) {
        if (portrait == on) return
        portrait = on
        dispatch_async(dispatch_get_main_queue()) { apply() }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun apply() {
        @Suppress("DEPRECATION")
        val root: UIViewController? = UIApplication.sharedApplication.keyWindow?.rootViewController
        root?.setNeedsStatusBarAppearanceUpdate()
        root?.setNeedsUpdateOfHomeIndicatorAutoHidden()
        val landscape = player && !portrait
        if (iosMajor() < 16) {



            val o = if (landscape) UIInterfaceOrientationLandscapeRight else UIInterfaceOrientationPortrait
            UIDevice.currentDevice.setValue(NSNumber.numberWithLong(o), forKey = "orientation")
            return
        }
        root?.setNeedsUpdateOfSupportedInterfaceOrientations()
        val scene = UIApplication.sharedApplication.connectedScenes.firstOrNull { it is UIWindowScene } as? UIWindowScene ?: return
        val mask = if (landscape) UIInterfaceOrientationMaskLandscape else UIInterfaceOrientationMaskPortrait
        scene.requestGeometryUpdateWithPreferences(UIWindowSceneGeometryPreferencesIOS(interfaceOrientations = mask), errorHandler = null)
    }

    private fun iosMajor(): Int = UIDevice.currentDevice.systemVersion.substringBefore('.').toIntOrNull() ?: 0
}


fun supportedOrientationsMask(): ULong = if (IosChrome.player && !IosChrome.portrait) UIInterfaceOrientationMaskLandscape else UIInterfaceOrientationMaskPortrait


fun hideSystemBars(): Boolean = IosChrome.player





internal class IosPlayerPlatform(private val engines: AppleMpvEngines) : PlayerPlatform {
    private val found: Boolean get() = engines.available()
    private var brightnessBefore: Double? = null


    var visible = false
        private set

    override fun platformFacts(): PlatformFacts {
        val listed = if (found) listOf(EngineId.Mpv) else emptyList()
        return PlatformFacts(kind = PlatformKind.Ios, listed = listed, present = listed, mpvMode = null, web = false)
    }

    override fun createEngine(id: EngineId): PlayerEngine? = if (id == EngineId.Mpv && found) engines.create() else null

    override fun prewarm(id: EngineId) {
        if (id == EngineId.Mpv && found) engines.prewarm()
    }

    override val videoUnderUi: Boolean get() = true


    override fun keepAwake(on: Boolean) {
        dispatch_async(dispatch_get_main_queue()) {
            UIApplication.sharedApplication.idleTimerDisabled = on

            if (on) IosMedia.activateAudio()
        }
    }


    override val pictureInPicture: com.gugugaga.app.player.PictureInPicture? get() = engines.pictureInPicture


    override val canRotate: Boolean get() = true

    override fun rotate() = IosChrome.setPortrait(!IosChrome.portrait)


    override fun playerVisible(visible: Boolean) {
        this.visible = visible
        IosChrome.setPlayer(visible)
        if (!visible) IosMedia.detach(engines)
        if (!visible) brightnessBefore?.let { b ->
            brightnessBefore = null
            dispatch_async(dispatch_get_main_queue()) { UIScreen.mainScreen.brightness = b }
        }
    }


    override val systemVolume: SystemLevel = SystemVolume


    override val brightness: SystemLevel = object : SystemLevel {
        override fun get(): Double = UIScreen.mainScreen.brightness

        override fun set(value01: Double) {
            if (brightnessBefore == null) brightnessBefore = UIScreen.mainScreen.brightness
            UIScreen.mainScreen.brightness = value01.coerceIn(0.0, 1.0)
        }
    }
}





@OptIn(ExperimentalForeignApi::class)
internal object SystemVolume : SystemLevel {
    private var view: MPVolumeView? = null

    private fun slider(): UISlider? {
        val v = view ?: MPVolumeView(frame = CGRectMake(-200.0, -200.0, 10.0, 10.0)).also { mv ->
            mv.alpha = 0.01
            @Suppress("DEPRECATION")
            UIApplication.sharedApplication.keyWindow?.addSubview(mv)
            view = mv
        }
        return v.subviews.firstOrNull { it is UISlider } as? UISlider
    }

    override fun get(): Double = slider()?.value?.toDouble() ?: 0.5

    override fun set(value01: Double) {
        val s = slider() ?: return
        s.setValue(value01.coerceIn(0.0, 1.0).toFloat(), animated = false)
        s.sendActionsForControlEvents(platform.UIKit.UIControlEventValueChanged)
    }
}


internal fun iosAvCaps(displayHdr: Boolean): AvCaps =
    AvCaps(hdr10 = displayHdr, hdr10Plus = displayHdr, hlg = displayHdr, dolbyVision = displayHdr, dolbyVisionDualLayer = false)


internal var videoHost: UIView? = null
