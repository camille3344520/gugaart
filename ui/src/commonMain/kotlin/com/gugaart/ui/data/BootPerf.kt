package com.gugaart.ui.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.currentTimeMillis





object BootPerf {
    @kotlin.concurrent.Volatile
    var startMs: Long = 0L


    fun elapsedMs(): Long = if (startMs == 0L) -1L else currentTimeMillis() - startMs
}





@Composable
fun BootContentMark(content: Boolean) {
    val graph = LocalGraph.current

    val logged = remember { booleanArrayOf(false) }
    LaunchedEffect(content) {
        if (content && !logged[0]) {
            logged[0] = true
            if (BootPerf.startMs != 0L) {
                withFrameNanos { }
                graph.log.add("perf", "boot home-content +${BootPerf.elapsedMs()} ms")
            }
        }
    }
}
