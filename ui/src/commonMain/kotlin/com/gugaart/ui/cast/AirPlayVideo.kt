package com.gugaart.ui.cast

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.player.HandOffSource
import com.gugugaga.app.player.HandOffTarget
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext















interface AirPlayHost {

    val route: StateFlow<String?>


    fun open(source: HandOffSource, startMs: Long, title: String): AirPlayPlayer
}


interface AirPlayPlayer : HandOffTarget {
    fun status(): AirPlayStatus

    fun close()
}


data class AirPlayStatus(
    val ready: Boolean = false,
    val failed: Boolean = false,
    val ended: Boolean = false,
    val external: Boolean = false,

    val detail: String? = null,
)


enum class AirPlayPhase { Connecting, Playing }

data class AirPlayCast(val device: String, val title: String, val phase: AirPlayPhase)


enum class AirPlayAction { None, Start, Stop, Ended, Failed, AudioOnly }







fun airPlayStep(
    route: String?,
    declined: String?,
    active: Boolean,
    ready: Boolean,
    status: AirPlayStatus?,
    playingForMs: Long,
    trustRoute: Boolean,
): AirPlayAction = when {
    !active -> if (route != null && route != declined && ready) AirPlayAction.Start else AirPlayAction.None
    route == null -> AirPlayAction.Stop
    status == null -> AirPlayAction.None
    status.failed -> AirPlayAction.Failed
    status.ended -> AirPlayAction.Ended
    !status.external && !trustRoute && playingForMs >= AIRPLAY_EXTERNAL_WAIT_MS -> AirPlayAction.AudioOnly
    else -> AirPlayAction.None
}


fun airPlayDeclined(route: String?, declined: String?): String? = declined?.takeIf { it == route }


fun airPlayWord(cast: AirPlayCast): String = when (cast.phase) {
    AirPlayPhase.Connecting -> "正在连接"
    AirPlayPhase.Playing -> "正在投屏"
}





fun avPlayerPaused(timeControlStatus: Long, rate: Float): Boolean = when (timeControlStatus) {
    0L -> true
    1L, 2L -> false
    else -> rate == 0f
}


const val AIRPLAY_EXTERNAL_WAIT_MS = 8_000L


const val AIRPLAY_OPEN_WAIT_MS = 15_000L

object AirPlayVideo {

    var host: AirPlayHost? = null


    var trustRoute = false


    var cast by mutableStateOf<AirPlayCast?>(null)
        private set


    var lastProblem: String? = null
        private set

    private var owner: PlayController? = null
    private var player: AirPlayPlayer? = null
    private var opening: AirPlayPlayer? = null
    private var declined: String? = null


    private var endedItem: String? = null
    private var playingSince = 0L
    private var now: () -> Long = { 0L }


    fun castFor(controller: PlayController): AirPlayCast? = cast?.takeIf { owner === controller }





    suspend fun watch(controller: PlayController, clock: () -> Long) {
        val h = host ?: return
        now = clock
        try {
            while (true) {
                step(h, controller)
                delay(POLL_MS)
            }
        } finally {
            withContext(NonCancellable) {
                if (owner === controller || owner == null) drop()
            }
        }
    }


    fun pickerClosed() {
        declined = null
    }


    fun stop(controller: PlayController) {
        if (owner !== controller) return
        declined = host?.route?.value
        end(controller, play = null)
    }

    private suspend fun step(h: AirPlayHost, c: PlayController) {
        val route = h.route.value
        declined = airPlayDeclined(route, declined)
        val active = owner === c && player != null
        val snap = c.value
        val ready = snap.phase == PlayPhase.Ready && snap.switching == null && !c.handingOff
        val status = if (active) runCatching { player?.status() }.getOrNull() else null
        if (endedItem != null && endedItem != c.currentItemId) endedItem = null
        val skip = if (endedItem != null) route else declined
        when (airPlayStep(route, skip, active, ready, status, now() - playingSince, trustRoute)) {
            AirPlayAction.None -> Unit
            AirPlayAction.Start -> start(h, c, route!!)
            AirPlayAction.Stop -> end(c, play = null)
            AirPlayAction.Ended -> {

                endedItem = c.currentItemId
                end(c, play = true)
            }
            AirPlayAction.Failed -> {
                lastProblem = "the AVPlayer broke off"
                declined = route
                end(c, play = null)
            }
            AirPlayAction.AudioOnly -> {
                lastProblem = "a sound-only AirPlay route (no external playback)"
                declined = route
                end(c, play = null)
            }
        }
    }

    private suspend fun start(h: AirPlayHost, c: PlayController, route: String) {
        lastProblem = null
        owner = c
        cast = AirPlayCast(route, c.value.title, AirPlayPhase.Connecting)
        val stream = try {
            c.prepareHandOff()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastProblem = "no stream for the hand-off: ${e.message}"
            declined = route
            owner = null
            cast = null
            c.endHandOff(play = true)
            return
        }

        if (owner !== c) {
            c.endHandOff(play = true)
            return
        }
        var picked: AirPlayPlayer? = null
        val tried = ArrayList<String>()
        for (src in stream.sources) {
            val p = h.open(src, stream.startMs, stream.title)
            opening = p
            var seen: AirPlayStatus? = null
            val ok = kotlinx.coroutines.withTimeoutOrNull(AIRPLAY_OPEN_WAIT_MS) {
                while (true) {
                    val s = p.status()
                    seen = s
                    if (s.ready) return@withTimeoutOrNull true
                    if (s.failed) return@withTimeoutOrNull false
                    delay(100)
                }
                @Suppress("UNREACHABLE_CODE")
                false
            } == true
            opening = null

            if (owner !== c) {
                p.close()
                return
            }
            if (ok) {
                picked = p
                break
            }
            tried += "${src.kind}: ${seen?.detail ?: "no answer"}"
            p.close()
        }
        if (picked == null) {
            lastProblem = "the AVPlayer cannot open the stream (${tried.joinToString("; ")})"
            declined = route
            owner = null
            cast = null
            c.endHandOff(play = true)
            return
        }
        player = picked
        playingSince = now()
        c.beginHandOff(picked)
        picked.play()
        cast = AirPlayCast(route, stream.title, AirPlayPhase.Playing)
    }

    private fun end(c: PlayController, play: Boolean?) {
        val p = player
        player = null
        owner = null
        cast = null
        c.endHandOff(play)
        p?.close()
    }


    private fun drop() {
        opening?.close()
        opening = null
        player?.close()
        player = null
        owner = null
        cast = null
    }

    private const val POLL_MS = 500L
}
