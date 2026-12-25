package com.gugugaga.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt


data class PlaybackState(
    val positionMs: Long,
    val paused: Boolean? = null,
    val muted: Boolean? = null,

    val volume01: Double? = null,
    val rate: Double? = null,

    val audioStreamIndex: Int? = null,

    val subtitleStreamIndex: Int? = null,

    val repeatMode: String? = null,
)


fun buildProgressInfo(r: ResolvedPlayback, s: PlaybackState, eventName: String? = null, canSeek: Boolean = true): PlaybackProgressInfo {

    val sub = s.subtitleStreamIndex ?: (r.subtitleStreamIndex ?: -1)
    val audio = s.audioStreamIndex ?: r.audioStreamIndex
    val runTicks: Long? = r.mediaSource.runTimeTicks?.takeIf { it != 0L } ?: r.durationMs.takeIf { it != 0L }?.let { msToTicks(it) }
    return PlaybackProgressInfo(
        itemId = r.itemId,
        mediaSourceId = r.mediaSource.id,
        positionTicks = msToTicks(s.positionMs),
        isPaused = s.paused == true,
        isMuted = s.muted == true,
        canSeek = canSeek,
        playMethod = r.playMethod,
        playSessionId = r.playSessionId?.takeIf { it.isNotEmpty() },
        liveStreamId = r.mediaSource.liveStreamId?.takeIf { it.isNotEmpty() },
        runTimeTicks = runTicks,
        audioStreamIndex = audio,
        subtitleStreamIndex = sub,
        volumeLevel = s.volume01?.let { kotlin.math.floor(it.coerceIn(0.0, 1.0) * 100 + 0.5).roundToInt() },
        playbackRate = s.rate,
        repeatMode = s.repeatMode,
        eventName = eventName,
    )
}


fun buildStopInfo(r: ResolvedPlayback, positionMs: Long, failed: Boolean = false): PlaybackStopInfo = PlaybackStopInfo(
    itemId = r.itemId,
    mediaSourceId = r.mediaSource.id,
    positionTicks = msToTicks(positionMs),
    playSessionId = r.playSessionId?.takeIf { it.isNotEmpty() },
    liveStreamId = r.mediaSource.liveStreamId?.takeIf { it.isNotEmpty() },
    failed = if (failed) true else null,
)


class ReportTransport(
    val reportStart: suspend (PlaybackProgressInfo) -> Unit,
    val reportProgress: suspend (PlaybackProgressInfo) -> Unit,
    val reportStopped: suspend (PlaybackStopInfo) -> Unit,

    val stopTranscoding: (suspend (playSessionId: String) -> Unit)? = null,
)

enum class ReportPhase { Start, Progress, Stop }










class PlaybackReporter(
    private val scope: CoroutineScope,
    private val transport: ReportTransport,
    private val resolved: ResolvedPlayback,
    private val getState: () -> PlaybackState,
    private val intervalMs: Long = 10_000,
    private val pausedIntervalMs: Long = 60_000,
    private val canSeek: Boolean = true,
    private val onError: ((error: Throwable, phase: ReportPhase) -> Unit)? = null,
) {
    private var heartbeat: Job? = null
    @kotlin.concurrent.Volatile
    private var started = false

    @kotlin.concurrent.Volatile
    private var stopped = false
    private val queue = Mutex()
    private var lastPositionMs = 0L

    val isActive: Boolean get() = started && !stopped


    suspend fun start() {
        if (started) {
            queue.withLock { }
            return
        }
        started = true
        val state = getState()
        lastPositionMs = state.positionMs
        restartHeartbeat(intervalMs)
        enqueue(ReportPhase.Start) { transport.reportStart(buildProgressInfo(resolved, state, null, canSeek)) }
    }


    suspend fun progress(eventName: String = "TimeUpdate") {
        if (!isActive) {
            queue.withLock { }
            return
        }
        val state = getState()
        lastPositionMs = state.positionMs
        enqueue(ReportPhase.Progress) { transport.reportProgress(buildProgressInfo(resolved, state, eventName, canSeek)) }
    }


    suspend fun pause() {
        progress("Pause")
        restartHeartbeat(pausedIntervalMs)
    }


    suspend fun resume() {
        restartHeartbeat(intervalMs)
        progress("Unpause")
    }


    private fun restartHeartbeat(periodMs: Long) {
        heartbeat?.cancel()
        heartbeat = if (started && !stopped) {
            scope.launch {
                while (true) {
                    delay(periodMs)
                    progress("TimeUpdate")
                }
            }
        } else null
    }


    suspend fun stop(failed: Boolean = false, positionMs: Long? = null) {
        if (!started || stopped) {
            queue.withLock { }
            return
        }
        stopped = true
        heartbeat?.cancel()
        heartbeat = null
        var position = positionMs ?: lastPositionMs
        if (positionMs == null) {
            try {
                position = getState().positionMs
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
        enqueue(ReportPhase.Stop) {
            transport.reportStopped(buildStopInfo(resolved, position, failed))
            val ps = resolved.playSessionId
            val kill = transport.stopTranscoding
            if (resolved.mode != PlaybackMode.Direct && !ps.isNullOrEmpty() && kill != null) {
                try {
                    kill(ps)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {

                }
            }
        }
    }

    private suspend fun enqueue(phase: ReportPhase, fn: suspend () -> Unit) {
        queue.withLock {
            try {
                fn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!(e is EmbyException && e.kind == EmbyException.Kind.Aborted)) onError?.invoke(e, phase)
            }
        }
    }
}
