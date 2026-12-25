package com.gugugaga.app.accel

import com.gugugaga.accelerator.AccelProxy
import com.gugugaga.accelerator.AcceleratedSource
import com.gugugaga.accelerator.Accelerator
import com.gugugaga.accelerator.AcceleratorHandle
import com.gugugaga.accelerator.AcceleratorLog
import com.gugugaga.accelerator.AcceleratorSettings
import com.gugugaga.accelerator.AcceleratorStats
import com.gugugaga.accelerator.OpenHints
import com.gugugaga.app.net.detectSystemProxy
import com.gugugaga.app.platform.AppLog
import com.gugugaga.app.settings.SettingsStore
import com.gugugaga.app.settings.acceleratorSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch










class AcceleratorController(
    private val settings: SettingsStore,
    log: AppLog,
    scope: CoroutineScope,
    start: (AcceleratorSettings, AcceleratorLog?) -> AcceleratorHandle = { s, l -> Accelerator.start(s, l, ::systemProxyForAccelerator) },
) {
    val handle: AcceleratorHandle = start(settings.value.acceleratorSettings, { level, message -> log.add(level, message) })


    val stats: StateFlow<AcceleratorStats> get() = handle.stats


    val current: StateFlow<AcceleratorSettings> get() = handle.settings


    val preferStrmTarget: Boolean get() = current.value.preferStrmTarget

    private val sync: Job = scope.launch {
        settings.state.map { it.acceleratorSettings }.distinctUntilChanged().collect { handle.update(it) }
    }

    init {
        scope.coroutineContext[Job]?.invokeOnCompletion { handle.close() }
    }

    suspend fun open(
        url: String,
        headers: Map<String, String> = emptyMap(),
        cdnHeaders: Map<String, String> = emptyMap(),
        hints: OpenHints = OpenHints(),
    ): AcceleratedSource = handle.open(url, headers, cdnHeaders, hints)

    suspend fun wrap(url: String, headers: Map<String, String> = emptyMap(), cdnHeaders: Map<String, String> = emptyMap()): String = handle.wrap(url, headers, cdnHeaders)

    fun release(sessionId: String) = handle.release(sessionId)

    fun close() {
        sync.cancel()
        handle.close()
    }
}





internal fun systemProxyForAccelerator(): AccelProxy? =
    detectSystemProxy()?.let { p -> AccelProxy(p.type, p.host, p.port, p.source) { host -> p.bypasses(host) } }
