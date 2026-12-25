package com.gugugaga.player.apple

import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.gugugaga.app.player.FrameSnapshot
import com.gugugaga.app.player.NativeEngine
import com.gugugaga.app.player.PlayerEngine
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.io.File











class AppleMpvEngines(

    private val window: () -> ComposeWindow?,
    private val defaultUserAgent: String? = null,

    background: String = "#000000",

    logFile: String? = null,
    env: MacMpvLocate.Env = MacMpvLocate.SystemEnv,
    private val log: (String) -> Unit = {},
) {

    val libraryPath: String? = if (isMac()) MacMpvLocate.locate(env) else null

    private val host = MacLayerHost(window)


    private val extraOptions: List<Pair<String, String>> = System.getProperty("gugu.mpv.opts").orEmpty().split(',')
        .mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 && it[0].isNotBlank() }?.let { it[0].trim() to it[1] } }

    private val core: MpvAppleCore by lazy {
        val lib = libraryPath ?: error("libmpv is not installed")
        MpvAppleCore(
            newClient = { JnaMpvClient(lib) },
            layer = host,
            options = MpvAppleOptions.base(MpvAppleCache.forMemory(totalMemoryBytes()), background = background, logFile = logFile) + extraOptions,
            defaultUserAgent = defaultUserAgent,
            toSnapshot = ::toSnapshot,
            log = log,
            forceHwdec = System.getProperty("gugu.mpv.hwdec")?.takeIf { it.isNotBlank() },
            idleQuitMs = IDLE_QUIT_MS,
        )
    }


    fun available(): Boolean = libraryPath != null


    fun create(): PlayerEngine? = if (available()) NativeEngine(MpvAppleBackend(core)) else null


    fun prewarm() {
        if (available()) runCatching { core.prewarm() }
    }






    val pictureInPicture: MacPictureInPicture? by lazy {
        val lib = libraryPath ?: return@lazy null
        if (!MacPictureInPicture.supported(lib)) return@lazy null
        MacPictureInPicture(core, lib, window, log)
    }


    val displayHdr: StateFlow<Boolean> get() = host.displayHdr







    fun refreshDisplay() {
        if (available()) runCatching { host.refreshDisplay() }
    }





    suspend fun saveScreenshot(file: File) {
        check(available()) { "libmpv is not installed" }
        core.screenshotToFile(file.path)
        check(file.isFile && file.length() > 0L) { "mpv did not write the screenshot" }
    }


    suspend fun property(name: String): String? = if (available()) core.property(name) else null


    suspend fun audioReconfigs(): Int? = if (available()) core.audioReconfigCount() else null


    suspend fun shutdown() {
        if (available()) core.shutdown()
    }

    companion object {

        const val BLENDING_PROPERTY = "compose.interop.blending"


















        const val IDLE_QUIT_MS = 10_000L

        private fun isMac(): Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac")

        private fun totalMemoryBytes(): Long = runCatching {
            (java.lang.management.ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean).totalMemorySize
        }.getOrDefault(8L shl 30)


        internal fun toSnapshot(still: MpvStill): FrameSnapshot? = runCatching {
            val info = ImageInfo(still.width, still.height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
            FrameSnapshot(Image.makeRaster(info, still.bgrx, still.width * 4).toComposeImageBitmap(), still.width, still.height)
        }.getOrNull()
    }
}






fun Modifier.videoUnderlay(): Modifier = drawBehind { drawRect(Color.Transparent, blendMode = BlendMode.Clear) }
