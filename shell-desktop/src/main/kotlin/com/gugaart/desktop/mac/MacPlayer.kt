package com.gugaart.desktop.mac

import com.gugugaga.app.player.ExternalPlayerInfo
import com.gugugaga.app.player.ExternalPlayers
import com.gugugaga.app.player.PlatformFacts
import com.gugugaga.app.player.PlatformKind
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.app.player.Screenshots
import com.gugugaga.core.EngineId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URLEncoder






internal interface MacEngines {

    val available: Boolean


    val libraryPath: String? get() = null


    val kind: PlatformKind


    fun create(): PlayerEngine?
    fun prewarm()


    suspend fun saveScreenshot(file: File)


    suspend fun property(name: String): String? = null


    val displayHdr: kotlinx.coroutines.flow.StateFlow<Boolean>? get() = null


    fun refreshDisplay() {}




    val pictureInPicture: com.gugugaga.app.player.PictureInPicture? get() = null





    fun bindPipPlayback(controller: com.gugugaga.app.player.PlayController) {}


    fun pipReport(): Map<String, Any?>? = null


    fun pipResetStats() {}


    suspend fun audioReconfigs(): Int? = null


    suspend fun shutdown()
}






internal class MacPlayerPlatform(
    private val engines: MacEngines?,
    private val home: String = System.getProperty("user.home") ?: ".",
) : PlayerPlatform {
    private var caffeinate: Process? = null
    private val found: Boolean get() = engines?.available == true

    override fun platformFacts(): PlatformFacts {
        val listed = if (found) listOf(EngineId.Mpv) else emptyList()
        val external = runCatching { kotlinx.coroutines.runBlocking { MacExternalPlayers.list() } }.getOrDefault(emptyList())
        return PlatformFacts(
            kind = engines?.kind ?: PlatformKind.Windows,
            listed = listed,
            present = listed,

            mpvMode = null,
            externalBridge = external.isNotEmpty(),
            externalCapability = external.isNotEmpty(),
            web = false,
        )
    }

    override fun createEngine(id: EngineId): PlayerEngine? = if (id == EngineId.Mpv && found) engines?.create() else null

    override fun prewarm(id: EngineId) {
        if (id == EngineId.Mpv && found) engines?.prewarm()
    }

    override val videoUnderUi: Boolean get() = true

    override fun keepAwake(on: Boolean) {
        if (on) {
            if (caffeinate == null) {
                caffeinate = runCatching {
                    ProcessBuilder("caffeinate", "-d", "-w", ProcessHandle.current().pid().toString())
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start()
                }.getOrNull()
            }
        } else {
            caffeinate?.destroy()
            caffeinate = null
        }
    }

    override fun shortcutKeys(on: Boolean) {

    }

    override val externalPlayers: ExternalPlayers = MacExternalPlayers


    override val pictureInPicture: com.gugugaga.app.player.PictureInPicture? = engines?.takeIf { it.available }?.pictureInPicture


    override val screenshots: Screenshots? = engines?.takeIf { it.available }?.let { MacScreenshots(it, home) }
}





internal class MacScreenshots(
    private val engines: MacEngines,
    private val home: String,
    private val now: () -> Long = System::currentTimeMillis,
) : Screenshots {
    override suspend fun save(): String {
        val (file, shown) = target(home, now())
        withContext(Dispatchers.IO) { file.parentFile?.mkdirs() }
        engines.saveScreenshot(file)
        return shown
    }

    companion object {

        internal fun target(home: String, nowMs: Long, exists: (File) -> Boolean = { it.exists() }): Pair<File, String> {
            val dir = File(File(home, "Pictures"), "咕咕嘎嘎播放器")
            val name = stamp(nowMs)
            var file = File(dir, "$name.jpg")
            var n = 2
            while (exists(file)) file = File(dir, "$name ($n).jpg").also { n++ }
            return file to "图片/咕咕嘎嘎播放器/${file.name}"
        }


        internal fun stamp(epochMs: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
            val d = java.time.Instant.ofEpochMilli(epochMs).atZone(zone)
            fun p(n: Int) = n.toString().padStart(2, '0')
            return "${d.year}-${p(d.monthValue)}-${p(d.dayOfMonth)} ${p(d.hour)}-${p(d.minute)}-${p(d.second)}"
        }
    }
}


internal object MacExternalPlayers : ExternalPlayers {
    private val candidates = listOf(
        Triple("senplayer", "SenPlayer", "/Applications/SenPlayer.app"),
        Triple("iina", "IINA", "/Applications/IINA.app"),
        Triple("vlc", "VLC", "/Applications/VLC.app"),
        Triple("mpv", "mpv", "/opt/homebrew/bin/mpv"),
    )

    override suspend fun list(): List<ExternalPlayerInfo> = withContext(Dispatchers.IO) {
        candidates.filter { File(it.third).exists() }.map { ExternalPlayerInfo(it.first, it.second) }
    }

    override suspend fun open(playerId: String, url: String, title: String?, startMs: Long?, headers: Map<String, String>?) {
        val cmd = buildExternalCommand(playerId, url, startMs) ?: throw IOException("unknown external player: $playerId")
        withContext(Dispatchers.IO) {
            ProcessBuilder(cmd).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        }
    }


    internal fun buildExternalCommand(playerId: String, url: String, startMs: Long?): List<String>? {
        val sec = (startMs ?: 0L) / 1000
        return when (playerId) {
            "senplayer" -> listOf("open", "senplayer://x-callback-url/play?url=" + URLEncoder.encode(url, Charsets.UTF_8) + "&position=$sec")
            "iina" -> listOf("open", "-a", "IINA", "--args", "--mpv-start=$sec", url)
            "vlc" -> listOf("open", "-a", "VLC", "--args", "--start-time=$sec", url)
            "mpv" -> listOf("/opt/homebrew/bin/mpv", "--start=$sec", url)
            else -> null
        }
    }
}






internal fun macAvCaps(displayHdr: Boolean): com.gugaart.ui.player.AvCaps =
    com.gugaart.ui.player.AvCaps(hdr10 = displayHdr, hdr10Plus = displayHdr, hlg = displayHdr, dolbyVision = displayHdr, dolbyVisionDualLayer = false)
