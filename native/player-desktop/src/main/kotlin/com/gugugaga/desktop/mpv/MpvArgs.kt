package com.gugugaga.desktop.mpv

import java.net.URI
import java.security.SecureRandom








fun newPipePath(pid: Long = ProcessHandle.current().pid(), rand: String = randomHex(4)): String = "\\\\.\\pipe\\gugu-mpv-$pid-$rand"

private val rng = SecureRandom()
internal fun randomHex(bytes: Int): String = ByteArray(bytes).also(rng::nextBytes).joinToString("") { "%02x".format(it) }


data class MpvCache(
    val demuxerMaxMiB: Int,
    val demuxerBackMiB: Int,
    val readaheadSecs: Int,
    val cacheSecs: Int,
    val pauseWaitSecs: Double,
    val cacheWait: Boolean,
) {
    companion object {

        fun forMemory(totalMemBytes: Long): MpvCache {
            val gib = totalMemBytes / (1024.0 * 1024 * 1024)
            val max = when {
                gib >= 32 -> 1024
                gib >= 16 -> 512
                gib >= 8 -> 256
                else -> 128
            }










            return MpvCache(max, minOf(256, max / 2), if (gib >= 8) 180 else 60, 300, 0.3, false)
        }
    }
}

fun cacheArgs(c: MpvCache): List<String> = listOf(
    "--cache=yes",
    "--cache-secs=${c.cacheSecs}",
    "--demuxer-max-bytes=${c.demuxerMaxMiB}MiB",
    "--demuxer-max-back-bytes=${c.demuxerBackMiB}MiB",
    "--demuxer-readahead-secs=${c.readaheadSecs}",
    "--demuxer-cache-wait=${if (c.cacheWait) "yes" else "no"}",
    "--cache-pause-wait=${mpvSeconds(c.pauseWaitSecs)}",
    "--demuxer-lavf-buffersize=10485760",
)


internal fun mpvSeconds(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()


const val LAVF_RECONNECT =
    "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_on_http_error=500,reconnect_max_retries=2,reconnect_delay_max=30"

private val HEX_COLOR = Regex("^#[0-9a-fA-F]{6}$")

data class MpvArgsInput(

    val wid: Long,
    val extraArgs: List<String> = emptyList(),
    val windowTitle: String,
    val cache: MpvCache,

    val background: String,
    val logFile: String? = null,
)


const val MPV_DEFAULT_SUB_FONT = "Microsoft YaHei"






fun buildMpvArgs(o: MpvArgsInput, pipe: String): List<String> {
    require(HEX_COLOR.matches(o.background)) { "invalid background colour: ${o.background}" }
    val args = mutableListOf(
        "--no-config",
        "--load-scripts=no",
        "--save-position-on-quit=no",
        "--resume-playback=no",
        "--idle=yes",
        "--force-window=yes",
        "--keep-open=yes",
        "--no-terminal",
        "--input-ipc-server=$pipe",
        "--vo=gpu-next,gpu",
        "--gpu-api=d3d11",
        "--hwdec=auto-safe",



        "--ao=wasapi,openal",
        "--ytdl=no",
        "--audio-display=no",
        "--sub-auto=no",
        "--sub-font=$MPV_DEFAULT_SUB_FONT",
        "--screenshot-format=jpg",
        "--screenshot-jpeg-quality=80",
        "--http-proxy=",
        "--network-timeout=30",


        "--stream-lavf-o=$LAVF_RECONNECT",
        "--stream-buffer-size=8MiB",
    )
    args += cacheArgs(o.cache)
    args += listOf(
        "--msg-level=all=warn",
        "--title=${o.windowTitle}",
        "--wid=${o.wid}",
        "--osc=no",
        "--osd-level=0",
        "--input-default-bindings=no",
        "--input-vo-keyboard=no",
        "--input-cursor=no",
        "--input-media-keys=no",
        "--stop-screensaver=no",
        "--no-border",
        "--background=color",
        "--background-color=${o.background}",
    )
    if (o.logFile != null) args += listOf("--log-file=${o.logFile}", "--msg-level=all=v")
    args += o.extraArgs
    return args
}





private val STRIP_ENV = setOf("electron_run_as_node", "http_proxy", "https_proxy", "all_proxy", "ftp_proxy", "no_proxy")

fun cleanChildEnv(base: Map<String, String>): Map<String, String> = base.filterKeys { it.lowercase() !in STRIP_ENV }


fun cleanChildEnvInPlace(env: MutableMap<String, String>) {
    env.keys.filter { it.lowercase() in STRIP_ENV }.forEach(env::remove)
}


fun normalizeMediaUrl(raw: String?, allowedSchemes: Collection<String>): String {
    if (raw == null) throw MpvException(MpvErrorCode.InvalidUrl, "invalid media url")
    val scheme = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):").find(raw)?.groupValues?.get(1)?.lowercase()
    if (scheme == null || "$scheme:" !in allowedSchemes) throw MpvException(MpvErrorCode.InvalidUrl, "unsupported url scheme: ${scheme ?: "(none)"}")
    if (scheme != "http" && scheme != "https") return raw
    return try {
        val u = URI(raw)
        if (u.host.isNullOrEmpty()) throw MpvException(MpvErrorCode.InvalidUrl, "invalid media url")
        u.normalize().toASCIIString()
    } catch (e: MpvException) {
        throw e
    } catch (_: Exception) {
        throw MpvException(MpvErrorCode.InvalidUrl, "invalid media url")
    }
}


data class MpvLoadOptions(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val startMs: Long? = null,
    val title: String? = null,

    val aid: String? = null,
    val sid: String? = null,

    val volume: Double? = null,
    val speed: Double? = null,
    val mute: Boolean? = null,
    val externalSubtitles: List<ExternalSubtitle> = emptyList(),




    val httpProxy: String? = null,




    val audioSpdif: String? = null,




    val cacheMiB: Int? = null,

    val prebufferSec: Int? = null,
)


const val MPV_SPDIF_CODECS = "ac3,eac3,dts,dts-hd,truehd"

data class ExternalSubtitle(val url: String, val label: String? = null, val lang: String? = null)

data class LoadSpec(
    val url: String,

    val fileOptions: Map<String, String>,

    val headerFields: List<String>,
    val afterVolume: Int? = null,
    val afterSpeed: Double? = null,
    val afterMute: Boolean? = null,
)

private fun cleanValue(v: String): String = v.replace(Regex("[\\r\\n\\u0000]+"), " ").trim()

private fun trackOption(v: String?): String? {
    if (v == "auto" || v == "no") return v
    val n = v?.toIntOrNull() ?: return null
    return if (n in 1..4096) n.toString() else null
}


fun buildLoadSpec(opts: MpvLoadOptions, allowedSchemes: Collection<String>, defaultUserAgent: String? = null): LoadSpec {
    val url = normalizeMediaUrl(opts.url, allowedSchemes)
    val fileOptions = LinkedHashMap<String, String>()
    val headerFields = mutableListOf<String>()
    var ua = defaultUserAgent ?: ""
    var referrer = ""
    for ((k, v) in opts.headers) {
        if (!Regex("^[\\w-]+$").matches(k)) continue
        val clean = cleanValue(v)
        when (k.lowercase()) {
            "user-agent" -> ua = clean
            "referer", "referrer" -> referrer = clean
            else -> headerFields += "$k: $clean"
        }
    }
    if (ua.isNotEmpty()) fileOptions["user-agent"] = ua
    if (referrer.isNotEmpty()) fileOptions["referrer"] = referrer
    val start = opts.startMs
    if (start != null && start >= 1) fileOptions["start"] = formatSeconds(start)
    val title = opts.title?.let(::cleanValue).orEmpty()
    if (title.isNotEmpty()) fileOptions["force-media-title"] = title
    trackOption(opts.aid)?.let { fileOptions["aid"] = it }
    trackOption(opts.sid)?.let { fileOptions["sid"] = it }
    opts.httpProxy?.takeIf { url.startsWith("http") && Regex("^http://[^\\s/@]+$").matches(it) }?.let { fileOptions["http-proxy"] = it }
    opts.audioSpdif?.let { s -> fileOptions["audio-spdif"] = s.split(',').map { it.trim() }.filter { Regex("^[\\w-]+$").matches(it) }.joinToString(",") }

    opts.cacheMiB?.takeIf { it > 0 }?.let { mib ->
        fileOptions["demuxer-max-bytes"] = "${mib}MiB"
        fileOptions["demuxer-max-back-bytes"] = "${maxOf(16, mib / 2)}MiB"
    }
    opts.prebufferSec?.takeIf { it > 0 }?.let { sec ->
        fileOptions["cache-secs"] = sec.toString()
        fileOptions["demuxer-readahead-secs"] = sec.toString()
    }
    fileOptions["pause"] = "no"
    return LoadSpec(
        url = url,
        fileOptions = fileOptions,
        headerFields = headerFields,
        afterVolume = opts.volume?.takeIf { it.isFinite() }?.let { Math.round(it.coerceIn(0.0, 1.0) * 100).toInt() },
        afterSpeed = opts.speed?.takeIf { it.isFinite() }?.coerceIn(0.1, 8.0),
        afterMute = opts.mute,
    )
}


internal fun formatSeconds(ms: Long): String {
    val whole = ms / 1000
    val frac = ms % 1000
    return if (frac == 0L) whole.toString() else "$whole.${"%03d".format(frac).trimEnd('0')}"
}


fun jpegSize(buf: ByteArray): Pair<Int, Int>? {
    fun u(i: Int) = buf[i].toInt() and 0xff
    if (buf.size < 4 || u(0) != 0xff || u(1) != 0xd8) return null
    var i = 2
    while (i + 9 < buf.size) {
        if (u(i) != 0xff) return null
        val marker = u(i + 1)
        if (marker == 0xff) {
            i++
            continue
        }
        val len = (u(i + 2) shl 8) or u(i + 3)
        if (marker in 0xc0..0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc) {
            return ((u(i + 7) shl 8) or u(i + 8)) to ((u(i + 5) shl 8) or u(i + 6))
        }
        i += 2 + len
    }
    return null
}
