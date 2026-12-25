package com.gugaart.ui.tvbox

import com.gugaart.tvbox.TvBoxFeature
import com.gugugaga.app.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch












fun startTvBox(g: AppGraph) {
    if (!TvBoxFeature.enabled) return
    TvBoxHub.bind(g)
    PanAccounts.bind(g)

    TvBoxActionState.toastTick.let { }
    TvBoxHub.resumeLoads(g.scope)
    TvBoxHub.activeId?.let { id -> if (TvBoxHub.states[id] == null) TvBoxHub.load(id) }
}






internal suspend fun keepTvBox(g: AppGraph) {
    if (!TvBoxFeature.enabled) return
    while (g.scope.isActive) {
        startTvBox(g)
        (TvBoxHub.scopeJob ?: return).untilCancelled()
    }
}


private suspend fun Job.untilCancelled() {
    val watch = CoroutineScope(this + Dispatchers.Unconfined).launch { awaitCancellation() }
    try {
        watch.join()
    } finally {
        watch.cancel()
    }
}
