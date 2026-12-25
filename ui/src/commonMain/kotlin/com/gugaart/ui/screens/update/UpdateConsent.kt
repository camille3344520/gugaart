package com.gugaart.ui.screens.update

import com.gugaart.ui.update.updater
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.AppGraph
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.settings.UPDATE_AUTO_DOWNLOAD_KEY
import com.gugugaga.app.settings.updateAutoDownload
import com.gugugaga.app.update.ReleaseInfo
import com.gugugaga.app.update.UpdateState
import kotlinx.serialization.json.JsonPrimitive











object UpdateConsent {

    var ignored by mutableIntStateOf(0)
        private set

    const val IGNORE_KEY = "gugaart.update.ignore.v1"


    fun load(local: LocalStore) {
        ignored = local.get(IGNORE_KEY)?.trim()?.toIntOrNull() ?: 0
    }


    fun ignore(graph: AppGraph, versionCode: Int) {
        ignored = versionCode
        graph.deps.local.set(IGNORE_KEY, versionCode.toString())
        hideAgain()
        graph.updater.dismiss()
    }





    var reshown by mutableIntStateOf(0)
        private set


    var reshowTick by mutableIntStateOf(0)
        private set

    fun reshow(versionCode: Int) {
        reshown = versionCode
        reshowTick++
    }


    fun hideAgain() {
        reshown = 0
    }


    fun dismissedFor(dismissed: Int, reshown: Int = this.reshown): Int = if (dismissed != 0 && dismissed == reshown) 0 else dismissed


    fun busyRelease(state: UpdateState): ReleaseInfo? = when (state) {
        is UpdateState.Downloading -> state.release
        is UpdateState.Downloaded -> state.release
        is UpdateState.Installing -> state.release
        is UpdateState.NeedsPermission -> state.release
        else -> null
    }


    fun checkByHand(graph: AppGraph) {
        if (ignored != 0) {
            ignored = 0
            graph.deps.local.remove(IGNORE_KEY)
        }
        val busy = busyRelease(graph.updater.state.value)
        if (busy != null) {
            reshow(busy.versionCode)
            com.gugaart.ui.update.UpdateStall.check(graph)
            return
        }
        graph.updater.checkNow()
    }


    fun downloadAndInstall(graph: AppGraph) {
        graph.updater.downloadAndInstall()
    }


    fun disableAutoDownload(graph: AppGraph) {
        if (graph.settings.value.updateAutoDownload) graph.settings.patch("update", UPDATE_AUTO_DOWNLOAD_KEY to JsonPrimitive(false))
    }
}
