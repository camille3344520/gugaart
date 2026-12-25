package com.gugugaga.player.apple

import com.gugugaga.app.player.NativeEngine
import com.gugugaga.app.player.PlayerEngine
import kotlinx.coroutines.flow.StateFlow
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationState
import platform.UIKit.UIView










class AppleMpvEngines(

    private val hostView: () -> UIView?,
    private val defaultUserAgent: String? = null,

    background: String = "#000000",

    logFile: String? = null,

    subFontsDir: String? = null,




    private val localFiles: List<String> = emptyList(),
    private val log: (String) -> Unit = {},
) {
    private val host = IosLayerHost(hostView)

    private val core: MpvAppleCore by lazy {
        MpvAppleCore(
            newClient = { CinteropMpvClient() },
            layer = host,
            options = MpvAppleOptions.base(MpvAppleCache.forMemory(NSProcessInfo.processInfo.physicalMemory.toLong()), background = background, subFont = if (subFontsDir != null) "Noto Sans SC" else "PingFang SC", logFile = logFile, ao = "audiounit", subFontsDir = subFontsDir),
            defaultUserAgent = defaultUserAgent,
            localFileRoots = localFiles,
            log = log,
        )
    }


    fun available(): Boolean = true


    fun create(): PlayerEngine? = NativeEngine(MpvAppleBackend(core, audioOnly = true))


    fun prewarm() {
        runCatching { core.prewarm() }
    }


    val displayHdr: StateFlow<Boolean> get() = host.displayHdr


    fun refreshDisplay() {
        runCatching { host.refreshDisplay() }.onFailure { log("refreshDisplay: ${it.message}") }
    }


    val videoFrame: List<Double> get() = host.frame


    suspend fun property(name: String): String? = core.property(name)






    val pictureInPicture: IosPip? by lazy {
        if (!IosPictureInPicture.supported()) return@lazy null
        IosPictureInPicture(core, hostView, inBackground = { IosPipHost.onMain { UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateBackground } }, log = log)
    }





    suspend fun background(on: Boolean) = core.background(on)


    suspend fun videoOffForBackground(): Boolean = core.videoOffForBackground()





    suspend fun pipFrameProbe(ms: Long): PipReport? = if (core.hasPicture()) probePipFrames(core, hostView, ms) else null


    suspend fun shutdown() = core.shutdown()
}
