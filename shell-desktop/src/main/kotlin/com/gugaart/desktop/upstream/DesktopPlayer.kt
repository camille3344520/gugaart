








package com.gugaart.desktop.upstream

import androidx.compose.ui.graphics.toComposeImageBitmap
import com.gugugaga.app.player.ExternalPlayerInfo
import com.gugugaga.app.player.ExternalPlayers
import com.gugugaga.app.player.FrameSnapshot
import com.gugugaga.app.player.MPV_SUB_DEFAULT_QUERIES
import com.gugugaga.app.player.MpvSubBase
import com.gugugaga.app.player.NativeCommand
import com.gugugaga.app.player.NativeCommandException
import com.gugugaga.app.player.NativeEngine
import com.gugugaga.app.player.NativePlayerBackend
import com.gugugaga.app.player.PlatformFacts
import com.gugugaga.app.player.PlatformKind
import com.gugugaga.app.player.PlayerClock
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.app.player.PlayerTrack
import com.gugugaga.app.player.PlayerTracks
import com.gugugaga.app.player.VideoSize
import com.gugugaga.app.player.mpvSubBase
import com.gugugaga.app.player.mpvSubtitleProperties
import com.gugugaga.app.player.vlcSubtitleOptions
import com.gugugaga.core.EngineId
import com.gugugaga.desktop.mpv.DefaultMpvLocateEnv
import com.gugugaga.desktop.mpv.ExternalSubtitle
import com.gugugaga.desktop.mpv.MPV_DEFAULT_SUB_FONT
import com.gugugaga.desktop.mpv.MPV_SPDIF_CODECS
import com.gugugaga.desktop.mpv.MpvEngineConfig
import com.gugugaga.desktop.mpv.MpvEvent
import com.gugugaga.desktop.mpv.MpvException
import com.gugugaga.desktop.mpv.MpvLoadOptions
import com.gugugaga.desktop.mpv.MpvTrack
import com.gugugaga.desktop.mpv.MpvTransportCommand
import com.gugugaga.desktop.mpv.MpvWindowsEngine
import com.gugugaga.desktop.mpv.VideoHostLike
import com.gugugaga.desktop.mpv.Viewport
import com.gugugaga.desktop.mpv.locateMpv
import com.gugugaga.desktop.vlc.VLC_NO_PASSTHROUGH
import com.gugugaga.desktop.vlc.VlcEngineConfig
import com.gugugaga.desktop.vlc.VlcLocation
import com.gugugaga.desktop.vlc.VlcWindowsEngine
import com.gugugaga.desktop.vlc.locateVlc
import com.sun.jna.Native
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinDef.HWND
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArrayList
import javax.swing.SwingUtilities
import kotlin.math.roundToInt





const val DEFAULT_MPV_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"






class MpvHost(host: () -> VideoHostLike?, mpvPath: String? = null, extraArgs: List<String> = emptyList()) {
    private val listeners = CopyOnWriteArrayList<(MpvEvent) -> Unit>()
    @Volatile var background: String = "#0a0a12"
        private set


    val tap = CopyOnWriteArrayList<(MpvEvent) -> Unit>()

    val engine = MpvWindowsEngine(
        MpvEngineConfig(
            host = host,
            locate = { locateMpv(mpvPath, DefaultMpvLocateEnv) },
            background = { background },
            emit = { e ->
                for (t in tap) t(e)
                for (l in listeners) l(e)
            },
            extraArgs = extraArgs,
            defaultUserAgent = DEFAULT_MPV_USER_AGENT,
            wallClock = { PlayerTime.now().toLong() },

            logFile = System.getProperty("gugu.mpv.log")?.takeIf { it.isNotBlank() },
        ),
    )


    fun available(): Boolean = locateMpv(null, DefaultMpvLocateEnv) != null

    fun subscribe(l: (MpvEvent) -> Unit): () -> Unit {
        listeners += l
        return { listeners -= l }
    }


    suspend fun setBackground(hex: String) {
        if (hex == background) return
        background = hex
        engine.setBackground(hex)
    }


    suspend fun shutdown() = engine.shutdown()
}


class VlcHost(
    host: () -> VideoHostLike?,
    vlcPath: String? = null,
) {
    private val listeners = CopyOnWriteArrayList<(MpvEvent) -> Unit>()
    val tap = CopyOnWriteArrayList<(MpvEvent) -> Unit>()

    val engine = VlcWindowsEngine(
        VlcEngineConfig(
            host = host,
            locate = { locateVlc(vlcPath) },
            emit = { e ->
                for (t in tap) t(e)
                for (l in listeners) l(e)
            },
            wallClock = { PlayerTime.now().toLong() },
        )
    )

    fun available(): Boolean = engine.isAvailable

    fun subscribe(l: (MpvEvent) -> Unit): () -> Unit {
        listeners += l
        return { listeners -= l }
    }

    suspend fun shutdown() = engine.shutdown()
}


class VlcBackend(
    private val host: VlcHost,

    private val passthrough: (() -> Boolean)? = null,
) : NativePlayerBackend {
    override val engineId: EngineId get() = EngineId.Vlc
    override val sampleIntervalMs: Long get() = 500L

    override fun onEvent(listener: (PlayerEvent) -> Unit): () -> Unit =
        host.subscribe { e -> MpvBackend.toPlayerEvent(e)?.let(listener) }

    override suspend fun sampleThroughput(): Double? = null

    override suspend fun invoke(cmd: NativeCommand): Any? = try {
        val e = host.engine
        when (cmd) {
            is NativeCommand.Load -> {
                val o = cmd.opts
                passthrough?.let { on -> e.audioOptions = if (on()) emptyList() else VLC_NO_PASSTHROUGH }
                e.load(
                    MpvLoadOptions(
                        url = o.url,
                        headers = o.headers ?: emptyMap(),
                        startMs = o.startMs,
                        title = o.title,
                    )
                )
            }
            NativeCommand.Play -> e.play()
            NativeCommand.Pause -> e.pause()
            is NativeCommand.Seek -> e.seek(cmd.ms.toLong())
            is NativeCommand.Rate -> e.setRate(cmd.rate)
            is NativeCommand.Volume -> e.setVolume(cmd.volume)
            is NativeCommand.Mute -> e.setMuted(cmd.muted)
            is NativeCommand.Audio -> e.selectAudio(cmd.id)
            is NativeCommand.Subtitle -> e.selectSubtitle(cmd.id)
            is NativeCommand.SubDelay -> e.setSubtitleDelay(cmd.ms.toLong())
            is NativeCommand.Shaders -> Unit
            is NativeCommand.SecondarySubtitle -> Unit

            is NativeCommand.SubStyle -> e.subtitleOptions = vlcSubtitleOptions(cmd.style)
            is NativeCommand.AudioFx -> Unit
            is NativeCommand.VideoOff -> Unit
            is NativeCommand.Aspect -> e.setAspect(cmd.mode.id)
            is NativeCommand.Viewport -> e.setViewport(cmd.rect?.let { Viewport.Rect(it.x, it.y, it.w, it.h) } ?: Viewport.Fullscreen)
            NativeCommand.Snapshot, is NativeCommand.FrameSample -> null
            NativeCommand.Destroy -> e.destroy()
        }
    } catch (x: MpvException) {
        throw NativeCommandException(x.code.wire, x.reason)
    }
}



class MpvBackend(
    private val host: MpvHost,

    private val passthrough: (() -> Boolean)? = null,
) : NativePlayerBackend {
    override val engineId: EngineId get() = EngineId.Mpv


    override val sampleIntervalMs: Long get() = 500L

    override fun onEvent(listener: (PlayerEvent) -> Unit): () -> Unit = host.subscribe { e -> toPlayerEvent(e)?.let(listener) }


    override val secondarySubtitles: Boolean get() = true
    override val audioEffects: Boolean get() = true


    override suspend fun sampleThroughput(): Double? = host.engine.cacheSpeed()


    override suspend fun sampleStats(): com.gugugaga.app.player.EngineStats? {
        suspend fun p(name: String): String? = try {
            (host.engine.getProperty(name) as? kotlinx.serialization.json.JsonPrimitive)?.content
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val s = com.gugugaga.app.player.mpvStats(p("hwdec-current"), p("frame-drop-count"), p("decoder-frame-drop-count"), p("display-fps"))
        return s.takeIf { it != com.gugugaga.app.player.EngineStats() }
    }


    private var subBase: MpvSubBase? = null


    private var lastSubStyle: com.gugugaga.app.player.SubtitleStyle? = null

    private suspend fun subBase(e: MpvWindowsEngine): MpvSubBase = subBase ?: run {
        val answers = MPV_SUB_DEFAULT_QUERIES.associateWith { q ->
            runCatching { (e.getProperty(q) as? kotlinx.serialization.json.JsonPrimitive)?.content }.getOrNull()
        }
        mpvSubBase(MPV_DEFAULT_SUB_FONT, null, answers).also { if (answers.values.any { it != null }) subBase = it }
    }

    override suspend fun invoke(cmd: NativeCommand): Any? = try {
        val e = host.engine
        when (cmd) {
            is NativeCommand.Load -> {
                val o = cmd.opts
                e.load(
                    MpvLoadOptions(
                        url = o.url,
                        headers = o.headers ?: emptyMap(),
                        startMs = o.startMs,
                        title = o.title,
                        externalSubtitles = o.externalSubtitles.orEmpty().map { ExternalSubtitle(it.url, it.label, it.lang) },
                        httpProxy = o.httpProxy,
                        audioSpdif = passthrough?.let { on -> if (on()) MPV_SPDIF_CODECS else "" },
                        cacheMiB = o.cacheMiB,
                        prebufferSec = o.prebufferSec,
                    ),
                )
            }
            NativeCommand.Play -> e.command(MpvTransportCommand.Play)
            NativeCommand.Pause -> e.command(MpvTransportCommand.Pause)
            is NativeCommand.Seek -> e.command(MpvTransportCommand.Seek(cmd.ms))
            is NativeCommand.Rate -> e.command(MpvTransportCommand.Rate(cmd.rate))
            is NativeCommand.Volume -> e.command(MpvTransportCommand.Volume(cmd.volume))
            is NativeCommand.Mute -> e.command(MpvTransportCommand.Mute(cmd.muted))
            is NativeCommand.Audio -> e.command(MpvTransportCommand.Audio(cmd.id))
            is NativeCommand.Subtitle -> e.command(MpvTransportCommand.Subtitle(cmd.id))
            is NativeCommand.SubDelay -> e.command(MpvTransportCommand.SubDelay(cmd.ms))
            is NativeCommand.Shaders -> e.command(MpvTransportCommand.Shaders(cmd.paths))
            is NativeCommand.SecondarySubtitle -> e.command(MpvTransportCommand.SecondarySubtitle(cmd.id))

            is NativeCommand.AudioFx -> e.command(MpvTransportCommand.AudioFilter(com.gugugaga.app.player.mpvAudioPlan(cmd.boost, com.gugugaga.app.player.MpvAudioFilters.FULL).af))
            is NativeCommand.VideoOff -> Unit
            is NativeCommand.SubStyle -> {
                e.command(MpvTransportCommand.SubStyle(mpvSubtitleProperties(cmd.style, subBase(e), lastSubStyle)))
                lastSubStyle = cmd.style
            }
            is NativeCommand.Aspect -> e.command(MpvTransportCommand.Aspect(cmd.mode.id))
            is NativeCommand.Viewport -> e.setViewport(cmd.rect?.let { Viewport.Rect(it.x, it.y, it.w, it.h) } ?: Viewport.Fullscreen)
            NativeCommand.Snapshot -> {
                val s = e.snapshot()
                val img = org.jetbrains.skia.Image.makeFromEncoded(s.jpeg).toComposeImageBitmap()
                FrameSnapshot(img, s.width, s.height)
            }

            is NativeCommand.FrameSample -> {
                val s = e.snapshot()
                val img = downscaled(s.jpeg, cmd.maxWidth)
                FrameSnapshot(img, img.width, img.height)
            }
            NativeCommand.Destroy -> e.destroy()
        }
    } catch (x: MpvException) {
        throw NativeCommandException(x.code.wire, x.reason)
    }

    companion object {
        private fun track(t: MpvTrack) = PlayerTrack(t.id, t.type, t.label, t.lang, t.codec, t.channels, t.isDefault, t.selected, t.external)





        private suspend fun downscaled(jpeg: ByteArray, maxWidth: Int): androidx.compose.ui.graphics.ImageBitmap =
            withContext(Dispatchers.IO) {
                val src = org.jetbrains.skia.Image.makeFromEncoded(jpeg)
                val w = src.width
                val h = src.height
                val tw = maxWidth.coerceIn(1, maxOf(1, w))
                val th = maxOf(1, (h.toFloat() * tw / maxOf(1, w)).roundToInt())
                if (tw == w && th == h) return@withContext src.toComposeImageBitmap()
                val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(tw, th)
                try {
                    surface.canvas.drawImageRect(src, org.jetbrains.skia.Rect.makeWH(tw.toFloat(), th.toFloat()))
                    surface.makeImageSnapshot().toComposeImageBitmap()
                } finally {
                    surface.close()
                }
            }


        fun toPlayerEvent(e: MpvEvent): PlayerEvent? = when (e) {
            is MpvEvent.Ready -> PlayerEvent.Ready(e.durationMs.toDouble())
            MpvEvent.Play -> PlayerEvent.Play
            MpvEvent.Pause -> PlayerEvent.Pause
            is MpvEvent.Buffering -> PlayerEvent.Buffering(e.buffering)
            MpvEvent.Ended -> PlayerEvent.Ended
            is MpvEvent.Error -> PlayerEvent.Error(e.code.wire, e.message, e.fatal)
            is MpvEvent.Clock -> PlayerEvent.Clock(PlayerClock(e.positionMs.toDouble(), e.durationMs.toDouble(), e.rate, e.paused, e.buffering, e.wallClockMs.toDouble()))
            is MpvEvent.Tracks -> PlayerEvent.Tracks(PlayerTracks(e.audio.map(::track), e.subtitle.map(::track), e.video.map(::track)))
            is MpvEvent.Seeked -> PlayerEvent.Seeked(e.positionMs.toDouble())
            is MpvEvent.VideoSize -> PlayerEvent.VideoSizeChanged(VideoSize(e.width, e.height, e.fps))
            is MpvEvent.SourceSwitching -> PlayerEvent.SourceSwitching(e.generation, e.positionMs.toDouble())
            is MpvEvent.FirstFrame -> PlayerEvent.FirstFrame(e.generation, e.positionMs.toDouble(), e.width, e.height, e.switched)
        }
    }
}


class DesktopPlayerPlatform(
    private val mpv: MpvHost,
    private val vlc: VlcHost? = null,

    private val keyWindow: () -> java.awt.Window? = { null },
    private val hasWindow: () -> Boolean,

    private val externalPlayersImpl: DesktopExternalPlayers = DesktopExternalPlayers(),

    private val passthrough: (() -> Boolean)? = null,
) : PlayerPlatform {
    private val mpvFound: Boolean by lazy { mpv.available() }
    private val vlcFound: Boolean by lazy { vlc?.available() == true }
    private var compositionBefore: Boolean? = null


    override val screenshots: com.gugugaga.app.player.Screenshots = MpvScreenshots(mpv)

    override fun platformFacts(): PlatformFacts {
        val engines = buildList {
            if (mpvFound) add(EngineId.Mpv)
            if (vlcFound) add(EngineId.Vlc)
        }

        val external = externalPlayersImpl.installed()
        return PlatformFacts(
            kind = PlatformKind.Windows,
            listed = engines,
            present = engines,
            mpvMode = if (hasWindow()) "overlay" else "unavailable",
            externalBridge = external.isNotEmpty(),
            externalCapability = external.isNotEmpty(),
            web = false,
        )
    }


    override val externalPlayers: ExternalPlayers = com.gugaart.desktop.win.QuotelessExternalPlayers(externalPlayersImpl)

    override fun createEngine(id: EngineId): PlayerEngine? = when (id) {
        EngineId.Mpv -> NativeEngine(MpvBackend(mpv, passthrough))
        EngineId.Vlc -> vlc?.let { NativeEngine(VlcBackend(it, passthrough)) }
        else -> null
    }


    override fun prewarm(id: EngineId) {
        if (id == EngineId.Mpv && mpvFound && hasWindow()) mpv.engine.prewarm()
        else if (id == EngineId.Vlc && vlcFound && hasWindow()) vlc?.engine?.prewarm()
    }
















    override fun shortcutKeys(on: Boolean) {
        if (!com.sun.jna.Platform.isWindows()) return
        SwingUtilities.invokeLater {
            val w = keyWindow() ?: return@invokeLater
            val focused = w.focusOwner ?: w
            val ic = w.focusOwner?.inputContext
            if (on) {
                runCatching {
                    if (ic != null) {
                        if (compositionBefore == null) compositionBefore = ic.isCompositionEnabled
                        ic.setCompositionEnabled(false)
                    }
                }
                forEachComponent(w) { it.enableInputMethods(false) }
                imeAttached(focused, false)
            } else {
                forEachComponent(w) { it.enableInputMethods(true) }
                imeAttached(focused, true)
                val before = compositionBefore
                compositionBefore = null
                if (before != null && ic != null) runCatching { ic.setCompositionEnabled(before) }
            }
        }
    }


    private fun imeAttached(target: java.awt.Component, attach: Boolean) {
        runCatching {
            val hwnd = HWND(Native.getComponentPointer(target))
            Imm32.INSTANCE.ImmAssociateContextEx(hwnd, null, if (attach) Imm32.IACE_DEFAULT else 0)
        }
    }

    private fun forEachComponent(c: java.awt.Component, f: (java.awt.Component) -> Unit) {
        f(c)
        if (c is java.awt.Container) for (child in c.components) forEachComponent(child, f)
    }


    override fun keepAwake(on: Boolean) {
        if (!com.sun.jna.Platform.isWindows()) return
        SwingUtilities.invokeLater {
            runCatching {
                val flags = if (on) WinBase.ES_CONTINUOUS or WinBase.ES_DISPLAY_REQUIRED or WinBase.ES_SYSTEM_REQUIRED else WinBase.ES_CONTINUOUS
                Kernel32.INSTANCE.SetThreadExecutionState(flags)
            }
        }
    }
}








class MpvScreenshots(
    private val mpv: MpvHost,
    private val now: () -> Long = System::currentTimeMillis,
    private val home: String = System.getProperty("user.home") ?: ".",
) : com.gugugaga.app.player.Screenshots {
    override suspend fun save(): String {
        val (file, shown) = targetFile()
        file.parentFile?.mkdirs()
        mpv.engine.saveScreenshot(file.path)
        return shown
    }


    internal fun targetFile(nowMs: Long = now()): Pair<java.io.File, String> = target(home, nowMs)

    companion object {

        internal fun picturesDir(home: String): java.io.File {
            val homeDir = java.io.File(home)
            val existing = listOf("Pictures", "OneDrive/Pictures", "OneDrive/图片").map { java.io.File(homeDir, it) }.firstOrNull { it.isDirectory }
            return existing ?: java.io.File(homeDir, "Pictures")
        }


        internal fun target(home: String, nowMs: Long, exists: (java.io.File) -> Boolean = { it.exists() }): Pair<java.io.File, String> {
            val dir = java.io.File(picturesDir(home), "gugaart")
            val name = stamp(nowMs)
            var file = java.io.File(dir, "$name.jpg")
            var n = 2
            while (exists(file)) file = java.io.File(dir, "$name ($n).jpg").also { n++ }
            return file to "图片\\gugaart\\${file.name}"
        }


        fun stamp(epochMs: Long): String {
            val d = java.time.Instant.ofEpochMilli(epochMs).atZone(java.time.ZoneId.systemDefault())
            fun p(n: Int) = n.toString().padStart(2, '0')
            return "${p(d.year)}-${p(d.monthValue)}-${p(d.dayOfMonth)} ${p(d.hour)}-${p(d.minute)}-${p(d.second)}"
        }
    }
}
