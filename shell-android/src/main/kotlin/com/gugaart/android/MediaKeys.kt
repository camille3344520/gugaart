package com.gugaart.android

import android.content.Context
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import com.gugaart.ui.cast.Cast
import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.player.AudioOnly
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.showsPaused
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch








internal class MediaKeys(private val context: Context, private val graph: AppGraph) {
    private data class Keys(val play: PlaySession, val paused: Boolean, val rate: Float, val next: Boolean, val prev: Boolean)

    private val play = MutableStateFlow<PlaySession?>(null)
    private val front = MutableStateFlow(false)
    private var session: MediaSession? = null

    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.Main) { keys().collect { if (it == null) rest() else publish(it) } }
    }

    fun stop() {
        rest()
        runCatching { session?.release() }
        session = null
    }


    fun playing(session: PlaySession) {
        play.value = session
    }


    fun shown(on: Boolean) {
        front.value = on
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun keys(): Flow<Keys?> =
        combine(play, front, snapshotFlow { graph.nav.route is Route.Play && !AudioOnly.on && Cast.active == null }) { p, f, open -> p.takeIf { f && open } }
            .distinctUntilChanged()
            .flatMapLatest { p ->
                if (p == null) {
                    flowOf(null)
                } else {
                    combine(p.controller.snapshot, p.controller.clock, p.haltedNow) { snap, clock, halted ->
                        Keys(p, halted || showsPaused(snap, clock), clock.rate.toFloat(), snap.next != null, snap.prev != null)
                    }
                }
            }.distinctUntilChanged()

    private fun publish(k: Keys) {
        val s = session ?: MediaSession(context, "gugaart-keys").also {
            it.setCallback(presses)
            session = it
        }
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (k.next) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (k.prev) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(if (k.paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING, k.play.controller.clock.value.positionMs.toLong(), if (k.paused) 0f else k.rate)
                .build(),
        )
        if (!s.isActive) s.isActive = true
    }

    private fun rest() {
        val s = session ?: return
        if (s.isActive) runCatching { s.isActive = false }
    }

    private val presses = object : MediaSession.Callback() {
        override fun onPlay() = press("play") {

            if (!AppLock.shown && AppLock.task == null) it.carryOn()
        }

        override fun onPause() = press("pause") { it.pause() }
        override fun onStop() = press("stop") { it.pause() }
        override fun onSkipToNext() = press("next") { it.next() }
        override fun onSkipToPrevious() = press("prev") { it.prev() }
    }

    private fun press(what: String, act: (PlaySession) -> Unit) {
        val p = play.value?.takeIf { session?.isActive == true && graph.nav.route is Route.Play } ?: return
        if (BuildConfig.DEBUG) Log.i("GugaArt", "[keys] $what")
        act(p)
    }
}
