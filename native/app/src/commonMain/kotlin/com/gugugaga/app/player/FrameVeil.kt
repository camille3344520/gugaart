package com.gugugaga.app.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


enum class VeilStatus { Idle, Holding, Fading }

enum class VeilEvent { Hold, Release, Faded, Drop }


fun veilNext(s: VeilStatus, e: VeilEvent): VeilStatus = when (e) {
    VeilEvent.Hold -> VeilStatus.Holding
    VeilEvent.Release -> if (s == VeilStatus.Holding) VeilStatus.Fading else s
    VeilEvent.Faded -> if (s == VeilStatus.Fading) VeilStatus.Idle else s
    VeilEvent.Drop -> VeilStatus.Idle
}










@Stable
class FrameVeil(
    private val scope: CoroutineScope,
    fadeMs: Long = 160,
    private val maxHoldMs: Long = 30_000,
) {
    val fadeMs: Long = fadeMs.coerceIn(0, 200)
    var status by mutableStateOf(VeilStatus.Idle)
        private set
    var still by mutableStateOf<FrameSnapshot?>(null)
        private set
    private var fadeJob: Job? = null
    private var watchdog: Job? = null


    val active: Boolean get() = status != VeilStatus.Idle





    suspend fun hold(engine: PlayerEngine?): Boolean {
        if (status == VeilStatus.Holding) return true
        if (status == VeilStatus.Fading) drop()
        val cap = try {
            engine?.captureFrame()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return false
        if (status == VeilStatus.Holding) return true
        still = cap
        status = veilNext(status, VeilEvent.Hold)
        watchdog = scope.launch {
            delay(maxHoldMs)
            release()
        }
        return true
    }


    fun release() {
        if (status != VeilStatus.Holding) return
        status = veilNext(status, VeilEvent.Release)
        watchdog?.cancel()
        watchdog = null

        fadeJob = scope.launch {
            delay(fadeMs + 20)
            status = veilNext(status, VeilEvent.Faded)
            still = null
            fadeJob = null
        }
    }


    fun drop() {
        fadeJob?.cancel()
        watchdog?.cancel()
        fadeJob = null
        watchdog = null
        status = veilNext(status, VeilEvent.Drop)
        still = null
    }
}


@Composable
fun VeilLayer(veil: FrameVeil, modifier: Modifier = Modifier) {
    val s = veil.still ?: return
    val status = veil.status
    if (status == VeilStatus.Idle) return
    val a = remember(s) { Animatable(1f) }
    LaunchedEffect(s, status) {
        if (status == VeilStatus.Holding) a.snapTo(1f)
        else a.animateTo(0f, tween(veil.fadeMs.toInt(), easing = LinearOutSlowInEasing))
    }
    Box(modifier.fillMaxSize().testTag("player-veil").alpha(a.value)) {
        Image(s.image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}
