package com.gugaart.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.platform.LocalStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf













interface TvBoxSpiderHost {

    fun source(site: TvBoxSite, config: TvBoxConfig): TvBoxSource?


    fun stop() {}


    val dialogOpen: StateFlow<Boolean> get() = NO_DIALOG
}

private val NO_DIALOG = MutableStateFlow(false)

object TvBoxSpiders {

    const val KEY_ENABLED = "gugaart.tvbox.spiders.enabled"

    const val MAX_CONCURRENT_SEARCHES = 6


    val searchGate = kotlinx.coroutines.sync.Semaphore(MAX_CONCURRENT_SEARCHES)

    private val hostFlow = MutableStateFlow<TvBoxSpiderHost?>(null)


    var host: TvBoxSpiderHost?
        get() = hostFlow.value
        set(value) { hostFlow.value = value }

    @OptIn(ExperimentalCoroutinesApi::class)
    val dialogOpen: Flow<Boolean> = hostFlow.flatMapLatest { it?.dialogOpen ?: flowOf(false) }


    val isDialogOpen: Boolean get() = host?.dialogOpen?.value == true

    private var local: LocalStore? = null

    private var on: Boolean by mutableStateOf(false)


    val enabled: Boolean get() = on


    val supported: Boolean get() = TvBoxFeature.enabled && host != null


    val active: Boolean get() = TvBoxFeature.enabled && host != null && enabled


    fun bind(store: LocalStore) {
        if (!TvBoxFeature.enabled) return
        if (local != null) return
        local = store
        on = store.get(KEY_ENABLED) == "1"
    }

    fun setEnabled(value: Boolean) {
        on = value
        local?.let { if (value) it.set(KEY_ENABLED, "1") else it.remove(KEY_ENABLED) }
        if (!value) host?.stop()
    }


    fun source(site: TvBoxSite, config: TvBoxConfig): TvBoxSource? {
        if (!TvBoxFeature.enabled) return null
        if (site.kind != TvBoxSiteKind.SpiderJar && site.kind != TvBoxSiteKind.MyDrive) return null
        val h = host ?: return null
        if (!enabled) return null
        return h.source(site, config)
    }
}


fun TvBoxSite.runsHere(): Boolean =
    runsOnDesktop() || (kind == TvBoxSiteKind.SpiderJar && TvBoxSpiders.active)


fun TvBoxSite.spiderJar(config: TvBoxConfig): String? =
    jar?.trim()?.takeIf { it.isNotEmpty() } ?: config.spider?.trim()?.takeIf { it.isNotEmpty() }
