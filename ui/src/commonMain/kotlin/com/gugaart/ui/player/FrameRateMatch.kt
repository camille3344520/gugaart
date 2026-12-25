package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerSnapshot
import kotlin.math.abs
import kotlin.math.roundToInt


data class DisplayModeInfo(val id: Int, val width: Int, val height: Int, val refreshRate: Float)





object FrameRateMatch {

    var host: ((fps: Double?, minHz: Float) -> Unit)? = null

    private var last: Pair<Double?, Float>? = null


    fun request(fps: Double?, minHz: Float = 0f) {
        val h = host ?: return
        val ask = fps to (if (fps == null) 0f else minHz)
        if (last == ask) return
        last = ask
        h(ask.first, ask.second)
    }


    fun reset() {
        last = null
    }
}





const val DANMAKU_MIN_HZ = 47.5f


fun sourceFrameRate(snap: PlayerSnapshot): Double? {
    val v = snap.resolved?.mediaSource?.mediaStreams?.firstOrNull { it.type == "Video" }
    return (v?.realFrameRate ?: v?.averageFrameRate ?: snap.videoSize?.fps)?.takeIf { it.isFinite() && it in 5.0..300.0 }
}








fun pickDisplayMode(modes: List<DisplayModeInfo>, current: DisplayModeInfo, fps: Double, minHz: Float = 0f): Int? {
    if (fps <= 0.0) return null
    val same = modes.filter { it.width == current.width && it.height == current.height && it.refreshRate >= minHz }
    fun err(m: DisplayModeInfo): Double {
        val k = (m.refreshRate / fps).roundToInt()
        if (k < 1) return Double.MAX_VALUE
        return abs(m.refreshRate - k * fps) / (k * fps)
    }
    val best = same.filter { err(it) < 0.0005 }.maxByOrNull { it.refreshRate }
        ?: same.filter { err(it) < 0.002 }.maxByOrNull { it.refreshRate }
        ?: return null
    return best.id
}





@Composable
fun RememberFrameRateMatch(play: PlaySession, danmaku: PlayerDanmaku) {
    val on = com.gugaart.ui.mascot.LocalGugaPrefs.current.matchFrameRate
    val snap by play.controller.snapshot.collectAsState()
    val fps = sourceFrameRate(snap)
    val settings by danmaku.settingsState.collectAsState()
    val danmakuOn = remember(settings) { danmaku.prefsNow().render.enabled } && com.gugaart.ui.danmaku.rememberDanmakuConfigured()
    val minHz = if (danmakuOn) DANMAKU_MIN_HZ else 0f
    LaunchedEffect(on, fps, minHz) { FrameRateMatch.request(if (on) fps else null, minHz) }
    DisposableEffect(Unit) { onDispose { FrameRateMatch.request(null) } }
}
