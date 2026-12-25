package com.gugaart.ui.tv

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch







@Stable
internal class TvLitChip(val row: LazyListState, private val focus: FocusRegistry, private val scope: CoroutineScope) {
    private var job: Job? = null


    fun go(index: Int, key: String): Boolean {
        job?.cancel()
        if (focus.request(key)) return true
        if (index < 0) return false
        job = scope.launch {
            val pressed = focus.keyPresses
            val scroll = launch { row.animateScrollToItem(index) }
            repeat(FRAMES) {
                withFrameNanos { }
                if (focus.keyPresses != pressed) {
                    scroll.cancel()
                    return@launch
                }
                if (focus.request(key)) return@launch
            }
        }
        return true
    }

    private companion object {

        const val FRAMES = 60
    }
}

@Composable
internal fun rememberTvLitChip(row: LazyListState): TvLitChip {
    val g = LocalGraph.current
    val scope = rememberCoroutineScope()
    return remember(row, g, scope) { TvLitChip(row, g.focus, scope) }
}
