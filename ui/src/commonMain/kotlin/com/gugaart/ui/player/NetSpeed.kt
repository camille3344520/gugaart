package com.gugaart.ui.player

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.State
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugugaga.app.player.PlayController
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.TimeSource












object NetTraffic {
    var rxBytes: (() -> Long?)? = null
}


fun netSpeedLabel(bytesPerSecond: Double?): String? {
    val v = bytesPerSecond?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
    return if (v >= 1_000_000) {
        val tenths = (v / 100_000).roundToInt()
        "${tenths / 10}.${tenths % 10} MB/s"
    } else "${(v / 1_000).roundToInt()} KB/s"
}




fun multiConnectionLabel(connections: Int, bytesPerSecond: Double, node: String? = null): String =
    "多连接 $connections 条 · " + (node?.let { "节点 $it · " } ?: "") + (netSpeedLabel(bytesPerSecond) ?: "0 KB/s")


fun speedCellText(label: String): String = if (label.startsWith("多连接")) label else "网速 $label"


fun averageRate(samples: List<Pair<Long, Double>>): Double? {
    if (samples.size < 2) return null
    val (b0, t0) = samples.first()
    val (b1, t1) = samples.last()
    val dt = t1 - t0
    if (dt <= 0.0 || b1 < b0) return null
    return (b1 - b0) / dt
}


val LocalNetSpeedPreview = staticCompositionLocalOf<String?> { null }





@Composable
fun rememberNetSpeed(controller: PlayController): State<String?> {
    LocalNetSpeedPreview.current?.let { preview -> return remember(preview) { mutableStateOf(preview) } }
    val engine by controller.engineFlow.collectAsState()
    val engineFlow = remember(engine) { engine?.throughput }
    val fromEngine = (engineFlow ?: kotlinx.coroutines.flow.MutableStateFlow<Double?>(null)).collectAsState()

    val multi = remember(controller) { mutableStateOf<com.gugugaga.app.player.MultiConnection?>(null) }
    LaunchedEffect(controller) {
        while (true) {
            multi.value = runCatching { controller.multiConnection() }.getOrNull()
            delay(1_000)
        }
    }
    val sampler = NetTraffic.rxBytes
    val fromApp = remember { mutableStateOf<Double?>(null) }
    val appWorks = remember { mutableStateOf(sampler != null) }
    LaunchedEffect(sampler) {
        if (sampler == null) return@LaunchedEffect
        val clock = TimeSource.Monotonic.markNow()
        val window = ArrayDeque<Pair<Long, Double>>()
        while (true) {
            val bytes = runCatching { sampler() }.getOrNull()
            if (bytes == null || bytes < 0) {
                appWorks.value = false
                fromApp.value = null
                return@LaunchedEffect
            }
            window.addLast(bytes to clock.elapsedNow().inWholeMilliseconds / 1000.0)
            while (window.size > 4) window.removeFirst()
            fromApp.value = averageRate(window)
            delay(1_000)
        }
    }
    return remember(fromEngine, fromApp, appWorks, multi) {
        derivedStateOf {
            multi.value?.let { m -> multiConnectionLabel(m.connections, m.bytesPerSecond, m.node) }
                ?: netSpeedLabel(if (appWorks.value) fromApp.value else fromEngine.value)
        }
    }
}


@Composable
fun NetSpeedText(speed: State<String?>, modifier: Modifier, style: TextStyle) {
    speed.value?.let { BasicText(speedCellText(it), modifier, style = style, maxLines = 1) }
}
