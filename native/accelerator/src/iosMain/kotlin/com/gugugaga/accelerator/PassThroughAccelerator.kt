package com.gugugaga.accelerator

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow





internal actual fun createAcceleratorHandle(settings: AcceleratorSettings, log: AcceleratorLog?, proxy: () -> AccelProxy?): AcceleratorHandle =
    PassThroughAccelerator(settings)

private class PassThroughAccelerator(initial: AcceleratorSettings) : AcceleratorHandle {
    private val _settings = MutableStateFlow(initial)
    override val settings: StateFlow<AcceleratorSettings> = _settings.asStateFlow()
    override val stats: StateFlow<AcceleratorStats> = MutableStateFlow(AcceleratorStats()).asStateFlow()
    override val origin: String? get() = null

    override fun update(settings: AcceleratorSettings) {
        _settings.value = settings
    }

    override suspend fun open(url: String, headers: Map<String, String>, cdnHeaders: Map<String, String>, hints: OpenHints): AcceleratedSource =
        AcceleratedSource(url = url, accelerated = false, sessionId = "")

    override fun sessionStats(sessionId: String): AcceleratorSessionStats? = null
    override fun release(sessionId: String) {}
    override fun close() {}
}
