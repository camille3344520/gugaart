package com.gugaart.ios

import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.showsPaused
import com.gugugaga.app.player.PlayController
import com.gugugaga.player.apple.AppleMpvEngines
import com.gugugaga.player.apple.PipPlayback
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionModeMoviePlayback
import platform.AVFAudio.setActive
import platform.AVKit.AVRoutePickerView
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import kotlinx.cinterop.useContents
import platform.UIKit.UIControl
import platform.UIKit.UIControlEventPrimaryActionTriggered
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIView








internal object IosMedia {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false


    var controller: PlayController? = null
        private set


    var autoPip = true


    var backgroundedAt: Double? = null
        private set

    fun start(engines: AppleMpvEngines, player: IosPlayerPlatform) {
        if (started) return
        started = true

        runCatching {
            val s = AVAudioSession.sharedInstance()
            s.setCategory(AVAudioSessionCategoryPlayback, mode = AVAudioSessionModeMoviePlayback, options = 0u, error = null)
        }
        val center = NSNotificationCenter.defaultCenter
        val main = NSOperationQueue.mainQueue

        center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, main) { _ -> com.gugaart.ui.lock.PrivateGate.veiled = false }
        center.addObserverForName(UIApplicationWillResignActiveNotification, null, main) { _ ->

            com.gugaart.ui.lock.PrivateGate.veiled = true

            if (player.visible && autoPip && !(com.gugaart.ui.data.Privacy.any && com.gugaart.ui.player.PrivatePlay.playing()) && com.gugaart.ui.cast.AirPlayVideo.cast == null && !com.gugaart.ui.player.AudioOnly.on) engines.pictureInPicture?.enterIfPlaying()
        }
        center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, main) { _ ->
            backgroundedAt = platform.Foundation.NSDate().timeIntervalSince1970
            com.gugaart.ui.lock.AppLock.onHidden()
            scope.launch { runCatching { engines.background(true) } }
        }
        center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, main) { _ ->
            backgroundedAt = null
            com.gugaart.ui.lock.AppLock.onShown()
            scope.launch { runCatching { engines.background(false) } }
        }
    }


    fun activateAudio() {
        runCatching { AVAudioSession.sharedInstance().setActive(true, error = null) }
    }


    fun attach(play: PlaySession, engines: AppleMpvEngines) {
        if (controller === play.controller) return
        controller = play.controller
        engines.pictureInPicture?.playback = pipPlayback(play)
    }


    fun pipPlayback(play: PlaySession): PipPlayback = object : PipPlayback {
        private val c = play.controller
        override val paused: Boolean get() = showsPaused(c.snapshot.value, c.clock.value)

        override fun play() { scope.launch { play.play() } }
        override fun pause() = c.pause()


        override val positionMs: Double get() = c.clock.value.positionMs
        override val durationMs: Double? get() = c.clock.value.durationMs.takeIf { it > 0 }
        override val rate: Double get() = c.clock.value.rate
        override fun seekTo(ms: Double) { scope.launch { play.seekTo(ms) } }
    }


    fun detach(engines: AppleMpvEngines) {
        controller = null
        engines.pictureInPicture?.playback = null
    }
}







@OptIn(ExperimentalForeignApi::class)
internal object AirPlayPicker {
    private var picker: AVRoutePickerView? = null

    private val delegate = object : platform.darwin.NSObject(), platform.AVKit.AVRoutePickerViewDelegateProtocol {
        override fun routePickerViewDidEndPresentingRoutes(routePickerView: AVRoutePickerView) {
            com.gugaart.ui.cast.AirPlayVideo.pickerClosed()
        }
    }


    var lastProblem: String? = null
        private set

    fun show() {
        lastProblem = null
        @Suppress("DEPRECATION")
        val window = UIApplication.sharedApplication.keyWindow ?: run {
            lastProblem = "没有 keyWindow"
            return
        }

        val p = picker ?: AVRoutePickerView(frame = CGRectMake(0.0, 0.0, 44.0, 44.0)).also {
            it.alpha = 0.02
            it.userInteractionEnabled = false
            it.prioritizesVideoDevices = true
            it.delegate = delegate
            picker = it
        }
        val w = window.bounds.useContents { size.width }
        p.setFrame(CGRectMake(w - 60.0, 16.0, 44.0, 44.0))
        if (p.superview != window) window.addSubview(p)
        p.layoutIfNeeded()
        val button = findControl(p) ?: run {
            lastProblem = "AVRoutePickerView 里找不到 UIControl（子视图 ${p.subviews.size} 个）"
            return
        }
        button.sendActionsForControlEvents(UIControlEventTouchUpInside)
        button.sendActionsForControlEvents(UIControlEventPrimaryActionTriggered)
    }

    private fun findControl(v: UIView): UIControl? {
        if (v is UIControl) return v
        for (s in v.subviews) (s as? UIView)?.let { findControl(it) }?.let { return it }
        return null
    }
}
