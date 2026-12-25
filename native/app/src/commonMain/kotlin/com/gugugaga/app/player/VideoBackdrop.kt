package com.gugugaga.app.player

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt









interface VideoFrameSource {




    val sampleIntervalMs: Long


    suspend fun sample(maxWidth: Int): ImageBitmap?
}






@Immutable
data class VideoBackdropFrame(
    val image: ImageBitmap,
    val previous: ImageBitmap? = null,
    val blend: Float = 1f,
)















@Stable
class VideoBackdropController(

    private val source: () -> VideoFrameSource?,
    private val scope: CoroutineScope,

    val maxWidth: Int = 128,

    private val lingerMs: Long = 400,

    private val failLimit: Int = 5,

    private val log: (String) -> Unit = {},
    private val now: () -> Double = PlayerTime::now,
) {
    private val _frame = MutableStateFlow<VideoBackdropFrame?>(null)


    val frame: StateFlow<VideoBackdropFrame?> = _frame.asStateFlow()

    var active: Boolean = false
        private set
    var paused: Boolean = true
        private set


    var sampleMsAvg: Double = 0.0
        private set
    var sampleCount: Int = 0
        private set

    private var loop: Job? = null
    private var fade: Job? = null
    private var disposed = false
    private val timings = ArrayDeque<Double>()


    fun update(active: Boolean, paused: Boolean) {
        if (disposed) return
        if (active == this.active && paused == this.paused) return
        this.active = active
        this.paused = paused
        restart()
    }

    private fun restart() {
        loop?.cancel()
        loop = null
        if (disposed) return
        loop = when {

            paused && active -> scope.launch { sampleOnce() }
            paused -> null
            active -> scope.launch { sampleLoop(linger = false) }

            else -> scope.launch { sampleLoop(linger = true) }
        }
    }

    private suspend fun sampleLoop(linger: Boolean) {

        var laps = if (linger) maxOf(1, (lingerMs / interval()).toInt()) else Int.MAX_VALUE
        var failures = 0
        while (scope.isActive && !disposed) {
            when (sampleOnce()) {
                Sample.Ok -> failures = 0
                Sample.Failed -> {
                    failures++
                    if (failures >= failLimit) _frame.value = null
                }
                Sample.None -> Unit
            }
            if (!linger && (!active || paused)) return
            if (laps <= 1) return
            laps--
            delay(interval())
        }
    }

    private enum class Sample { Ok, Failed, None }

    private suspend fun sampleOnce(): Sample {
        val src = source() ?: return Sample.None
        val t0 = now()
        val img = try {
            src.sample(maxWidth)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        recordTiming(now() - t0)
        if (img == null) return Sample.Failed
        publish(img)
        return Sample.Ok
    }

    private fun interval(): Long = (source()?.sampleIntervalMs ?: DEFAULT_INTERVAL_MS).coerceAtLeast(MIN_INTERVAL_MS)

    private fun publish(image: ImageBitmap) {
        val prev = _frame.value?.image
        fade?.cancel()
        fade = null
        val fading = prev != null && prev !== image
        _frame.value = VideoBackdropFrame(image, if (fading) prev else null, if (fading) 0f else 1f)
        if (!fading) return
        val total = interval().coerceAtLeast(1)
        fade = scope.launch {
            for (i in 1..FADE_STEPS) {
                delay(total / FADE_STEPS)
                val cur = _frame.value ?: return@launch
                if (cur.image !== image) return@launch
                _frame.value = cur.copy(blend = i.toFloat() / FADE_STEPS)
            }
            val last = _frame.value
            if (last != null && last.image === image) _frame.value = last.copy(previous = null, blend = 1f)
        }
    }

    private fun recordTiming(ms: Double) {
        if (ms < 0 || ms.isNaN()) return
        sampleCount++
        timings.addLast(ms)
        while (timings.size > TIMING_WINDOW) timings.removeFirst()
        sampleMsAvg = timings.average()
        if (sampleCount % LOG_EVERY == 0) log(sampleBudgetLine(this))
    }


    fun dispose() {
        disposed = true
        loop?.cancel()
        fade?.cancel()
        loop = null
        fade = null
    }

    companion object {

        const val DEFAULT_INTERVAL_MS = 250L
        const val MIN_INTERVAL_MS = 50L

        const val FADE_STEPS = 6
        const val TIMING_WINDOW = 20

        const val LOG_EVERY = 20
    }
}


fun sampleBudgetLine(c: VideoBackdropController): String =
    "video glass sample ${c.sampleMsAvg.roundToInt()} ms avg over ${c.sampleCount}"