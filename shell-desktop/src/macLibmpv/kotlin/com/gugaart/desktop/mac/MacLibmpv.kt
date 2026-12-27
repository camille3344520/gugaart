package com.gugaart.desktop.mac

import androidx.compose.ui.awt.ComposeWindow
import com.gugugaga.app.player.PlatformKind
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.player.apple.AppleMpvEngines
import com.gugugaga.player.apple.PipPlayback
import java.io.File







internal fun enableVideoUnderCompose() {
    System.setProperty(AppleMpvEngines.BLENDING_PROPERTY, "true")
}


internal fun macEngines(window: () -> ComposeWindow?, userAgent: String?, log: (String) -> Unit): MacEngines =
    object : MacEngines {
        private val mpv = AppleMpvEngines(
            window = window,
            defaultUserAgent = userAgent,

            background = "#0a0a12",

            logFile = System.getProperty("gugu.mpv.log")?.takeIf { it.isNotBlank() },
            log = log,
        )
        override val available: Boolean get() = mpv.available()
        override val libraryPath: String? get() = mpv.libraryPath
        override val kind: PlatformKind get() = PlatformKind.MacOS
        override fun create(): PlayerEngine? = mpv.create()
        override fun prewarm() = mpv.prewarm()
        override suspend fun saveScreenshot(file: File) = mpv.saveScreenshot(file)
        override suspend fun property(name: String): String? = mpv.property(name)
        override val displayHdr get() = mpv.displayHdr
        override fun refreshDisplay() = mpv.refreshDisplay()
        override suspend fun shutdown() = mpv.shutdown()
        override val pictureInPicture get() = mpv.pictureInPicture

        private val pipBinder = BindOnce<com.gugaart.ui.player.PlaySession> { session ->
            val controller = session.controller

            fun ui(block: () -> Unit) = javax.swing.SwingUtilities.invokeLater(block)
            mpv.pictureInPicture?.playback = object : PipPlayback {
                override val paused: Boolean get() = controller.snapshot.value.paused
                override fun play() = ui { session.play() }
                override fun pause() = controller.pause()
                override val positionMs: Double get() = controller.clock.value.positionMs
                override val durationMs: Double? get() = controller.clock.value.durationMs.takeIf { it > 0 }
                override val rate: Double get() = controller.clock.value.rate
                override fun seekTo(ms: Double) = ui { session.seekTo(ms) }
            }
        }
        override fun bindPipPlayback(play: com.gugaart.ui.player.PlaySession) = pipBinder.call(play)
        override fun pipReport(): Map<String, Any?>? = mpv.pictureInPicture?.report()?.let { r ->
            mapOf(
                "active" to r.active, "enterMs" to r.enterMs, "frames" to r.frames, "maxGapMs" to r.maxGapMs,
                "hitches" to r.hitches, "renderErrors" to r.renderErrors, "lastEnd" to r.lastEnd?.name, "error" to r.error,
            )
        }
        override fun pipResetStats() { mpv.pictureInPicture?.resetStats() }
        override suspend fun audioReconfigs(): Int? = mpv.audioReconfigs()
    }
