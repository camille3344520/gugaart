package com.gugaart.ios

import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.showsPaused
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.timeIntervalSince1970
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemArtwork
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyArtwork
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoMediaTypeVideo
import platform.MediaPlayer.MPNowPlayingInfoPropertyDefaultPlaybackRate
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyMediaType
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.UIKit.UIImage
import kotlin.math.abs
import kotlin.math.floor








internal data class IosNowPlayingState(
    val itemId: String,
    val title: String,
    val subtitle: String,
    val durationMs: Double,
    val positionMs: Double,
    val paused: Boolean,
    val buffering: Boolean,
    val rate: Double,
    val canNext: Boolean,
    val canPrev: Boolean,
) {

    val effectiveRate: Double get() = if (paused || buffering) 0.0 else rate

    companion object {
        const val DRIFT_MS = 1_500.0


        fun of(snap: PlayerSnapshot, clock: ClockSnapshot): IosNowPlayingState? {
            if (snap.itemId.isEmpty() || snap.title.isEmpty() || snap.phase == PlayPhase.Error) return null
            return IosNowPlayingState(snap.itemId, snap.title, snap.subtitle, clock.durationMs, clock.positionMs, showsPaused(snap, clock), clock.buffering, clock.rate, snap.next != null, snap.prev != null)
        }


        fun needsPublish(last: IosNowPlayingState?, lastAtMs: Long, now: IosNowPlayingState, nowMs: Long): Boolean {
            if (last == null) return true
            if (last.copy(positionMs = 0.0) != now.copy(positionMs = 0.0)) return true
            val expected = last.positionMs + (nowMs - lastAtMs) * last.effectiveRate
            return abs(now.positionMs - expected) > DRIFT_MS
        }
    }
}

internal object IosNowPlaying {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var attached: PlayController? = null
    private var job: Job? = null


    var artworkUrl: ((com.gugugaga.app.player.PlayerSnapshot) -> String?)? = null


    var artwork: MPMediaItemArtwork? = null
        private set

    private fun nowMs(): Long = (NSDate().timeIntervalSince1970 * 1000).toLong()





    fun attach(play: PlaySession) {
        val controller = play.controller
        if (attached === controller) return
        detach()
        attached = controller
        val cc = MPRemoteCommandCenter.sharedCommandCenter()
        fun mine(block: () -> Unit): Long {
            if (attached === controller) block()
            return MPRemoteCommandHandlerStatusSuccess
        }
        cc.playCommand.addTargetWithHandler { mine { play.play() } }
        cc.pauseCommand.addTargetWithHandler { mine { play.pause() } }
        cc.togglePlayPauseCommand.addTargetWithHandler { mine { play.togglePlay() } }
        cc.nextTrackCommand.addTargetWithHandler { mine { play.next() } }
        cc.previousTrackCommand.addTargetWithHandler { mine { play.prev() } }
        cc.changePlaybackPositionCommand.addTargetWithHandler { ev ->
            mine { (ev as? MPChangePlaybackPositionCommandEvent)?.let { play.seekTo(it.positionTime * 1000.0) } }
        }
        job = scope.launch {
            var last: IosNowPlayingState? = null
            var lastAt = 0L
            var artFor: String? = null
            var artJob: Job? = null
            combine(controller.snapshot, controller.clock, play.haltedNow) { s, c, h -> Triple(s, c, h) }.conflate().collect { (snap, clock, halted) ->

                val secret = com.gugaart.ui.player.PrivatePlay.covers(snap)
                val state = IosNowPlayingState.of(play.withQueue(snap), clock)?.let { if (halted) it.copy(paused = true) else it }
                    ?.let { if (secret) it.copy(title = com.gugaart.ui.player.PRIVATE_VIDEO, subtitle = "") else it } ?: return@collect

                val cover = if (secret) com.gugaart.ui.player.PRIVATE_VIDEO else state.itemId
                if (artFor != cover) {

                    artFor = cover
                    artwork = null
                    artJob?.cancel()
                    val url = runCatching { artworkUrl?.invoke(snap) }.getOrNull()
                    if (url != null) artJob = launch {
                        val image = withContext(Dispatchers.Default) {
                            NSURL.URLWithString(url)?.let { NSData.dataWithContentsOfURL(it) }?.let { UIImage.imageWithData(it) }
                        } ?: return@launch
                        if (artFor != cover) return@launch
                        artwork = MPMediaItemArtwork(boundsSize = image.size, requestHandler = { _ -> image })
                        last?.let {
                            val again = it.copy(positionMs = controller.clock.value.positionMs)
                            last = again
                            lastAt = nowMs()
                            publish(again)
                        }
                    }
                }
                val t = nowMs()
                if (IosNowPlayingState.needsPublish(last, lastAt, state, t)) {
                    last = state
                    lastAt = t
                    publish(state)
                }
            }
        }
    }

    private fun publish(s: IosNowPlayingState) {
        val cc = MPRemoteCommandCenter.sharedCommandCenter()
        cc.nextTrackCommand.enabled = s.canNext
        cc.previousTrackCommand.enabled = s.canPrev
        val info = HashMap<Any?, Any?>()
        info[MPMediaItemPropertyTitle] = s.title
        if (s.subtitle.isNotEmpty()) info[MPMediaItemPropertyArtist] = s.subtitle
        if (s.durationMs > 0) info[MPMediaItemPropertyPlaybackDuration] = NSNumber(s.durationMs / 1000.0)
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = NSNumber(floor(s.positionMs.coerceAtLeast(0.0) / 1000.0))
        info[MPNowPlayingInfoPropertyPlaybackRate] = NSNumber(s.effectiveRate)
        info[MPNowPlayingInfoPropertyDefaultPlaybackRate] = NSNumber(s.rate)
        info[MPNowPlayingInfoPropertyMediaType] = NSNumber(unsignedInteger = MPNowPlayingInfoMediaTypeVideo)
        artwork?.let { info[MPMediaItemPropertyArtwork] = it }
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info
    }


    fun detach() {
        if (attached == null) return
        attached = null
        job?.cancel()
        job = null
        artwork = null
        val cc = MPRemoteCommandCenter.sharedCommandCenter()
        for (c in listOf(cc.playCommand, cc.pauseCommand, cc.togglePlayPauseCommand, cc.nextTrackCommand, cc.previousTrackCommand, cc.changePlaybackPositionCommand)) c.removeTarget(null)
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = null
    }
}
