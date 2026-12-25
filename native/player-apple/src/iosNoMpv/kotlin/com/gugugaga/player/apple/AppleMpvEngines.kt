package com.gugugaga.player.apple

import com.gugugaga.app.player.PlayerEngine
import kotlinx.coroutines.flow.StateFlow
import platform.UIKit.UIView






class AppleMpvEngines(

    hostView: () -> UIView?,
    @Suppress("unused") private val defaultUserAgent: String? = null,
    @Suppress("unused") background: String = "#000000",
    @Suppress("unused") logFile: String? = null,
    @Suppress("unused") subFontsDir: String? = null,
    @Suppress("unused") localFiles: List<String> = emptyList(),
    private val log: (String) -> Unit = {},
) {
    private val host = IosLayerHost(hostView)


    fun available(): Boolean = false


    fun create(): PlayerEngine? = null


    fun prewarm() {}


    val displayHdr: StateFlow<Boolean> get() = host.displayHdr


    fun refreshDisplay() {
        runCatching { host.refreshDisplay() }.onFailure { log("refreshDisplay: ${it.message}") }
    }


    val videoFrame: List<Double> get() = emptyList()


    suspend fun property(@Suppress("UNUSED_PARAMETER") name: String): String? = null


    val pictureInPicture: IosPip? get() = null


    suspend fun background(@Suppress("UNUSED_PARAMETER") on: Boolean) {}


    suspend fun videoOffForBackground(): Boolean = false


    suspend fun pipFrameProbe(@Suppress("UNUSED_PARAMETER") ms: Long): PipReport? = null


    suspend fun shutdown() {}
}
