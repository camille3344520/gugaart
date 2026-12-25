package com.gugugaga.player.apple

import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.PlayerEvent







internal object AppleTrackIds {
    fun of(prefix: Char, mpvId: Long): String = "$prefix$mpvId"


    fun parse(id: String, prefix: Char): Long? {
        if (id.length < 2 || id[0] != prefix) return null
        return id.substring(1).toLongOrNull()?.takeIf { it >= 0 }
    }
}


internal fun appleLang(lang: String?): String? {
    val l = lang?.trim()?.lowercase()
    return if (l.isNullOrEmpty() || l == "und" || l == "unk" || l == "zxx") null else l
}

private fun channelLabel(channels: Int?): String? = when {
    channels == null || channels <= 0 -> null
    channels == 1 -> "1.0"
    channels == 2 -> "2.0"
    channels == 6 -> "5.1"
    channels == 8 -> "7.1"
    else -> "${channels}ch"
}


internal fun appleTrackLabel(lang: String?, codec: String?, channels: Int?): String =
    listOfNotNull(lang, codec?.uppercase(), channelLabel(channels)).joinToString(" ").ifBlank { "Track" }


internal fun secondsToMs(s: Double?): Double = if (s == null || s.isNaN() || s < 0) 0.0 else s * 1000.0


internal fun mpvSeconds(ms: Long): String {
    val whole = ms / 1000
    val frac = ms % 1000
    return if (frac == 0L) whole.toString() else "$whole.${frac.toString().padStart(3, '0').trimEnd('0')}"
}


internal fun appleAspect(mode: AspectMode): Triple<Boolean, Double, String> = when (mode) {
    AspectMode.Contain -> Triple(true, 0.0, "no")
    AspectMode.Cover -> Triple(true, 1.0, "no")
    AspectMode.Fill -> Triple(false, 0.0, "no")
    AspectMode.Ratio16x9 -> Triple(true, 0.0, "16:9")
    AspectMode.Ratio4x3 -> Triple(true, 0.0, "4:3")
}


internal fun seekFlags(fromMs: Double, toMs: Double): String = if (kotlin.math.abs(toMs - fromMs) > 60_000.0) "absolute+keyframes" else "absolute"


internal object MpvErrors {
    const val LOADING_FAILED = -13
    const val AO_INIT_FAILED = -14
    const val VO_INIT_FAILED = -15
    const val NOTHING_TO_PLAY = -16
    const val UNKNOWN_FORMAT = -17
    const val UNSUPPORTED = -18
}






internal fun loadFailure(error: Int): Pair<String, String> = when (error) {
    MpvErrors.UNKNOWN_FORMAT, MpvErrors.NOTHING_TO_PLAY, MpvErrors.UNSUPPORTED -> "unsupported_codec" to "mpv found nothing it can play in the stream"
    MpvErrors.VO_INIT_FAILED -> "engine_unavailable" to "mpv could not start its video output"
    else -> "load_failed" to "mpv could not open the stream"
}






internal class FrameGate {
    var generation: Int = 0
        private set
    private var rendered = false
    private var pictureOnScreen = false
    private var switched = false

    fun onLoad(startMs: Double): PlayerEvent.SourceSwitching? {
        generation++
        switched = pictureOnScreen
        rendered = false
        return if (switched) PlayerEvent.SourceSwitching(generation, startMs) else null
    }

    fun onRendered(positionMs: Double, width: Int?, height: Int?): PlayerEvent.FirstFrame? {
        if (generation == 0 || rendered) return null
        rendered = true
        pictureOnScreen = true
        return PlayerEvent.FirstFrame(generation, positionMs, width, height, switched)
    }


    fun reset() {
        pictureOnScreen = false
        rendered = false
    }

    val hasPicture: Boolean get() = pictureOnScreen
}


private val HEADER_NAME = Regex("^[\\w-]+$")

private fun cleanHeaderValue(v: String): String = v.replace(Regex("[\\r\\n\\u0000]+"), " ").trim()


internal class LoadHeaders(val userAgent: String?, val referrer: String?, val fields: List<String>) {
    companion object {
        fun of(headers: Map<String, String>?, defaultUserAgent: String?): LoadHeaders {
            var ua = defaultUserAgent
            var ref: String? = null
            val fields = ArrayList<String>()
            for ((k, v) in headers.orEmpty()) {
                if (!HEADER_NAME.matches(k)) continue
                val clean = cleanHeaderValue(v)
                when (k.lowercase()) {
                    "user-agent" -> ua = clean
                    "referer", "referrer" -> ref = clean
                    else -> fields += "$k: $clean"
                }
            }
            return LoadHeaders(ua?.takeIf { it.isNotEmpty() }, ref?.takeIf { it.isNotEmpty() }, fields)
        }
    }


    val fieldsProperty: String get() = fields.joinToString(",") { it.replace(",", "\\,") }
}






internal fun localFileAllowed(url: String, roots: List<String>): Boolean {
    if (roots.isEmpty()) return false
    val m = Regex("^file://(?:localhost)?(/[^?#]*)$", RegexOption.IGNORE_CASE).find(url) ?: return false
    val path = percentDecode(m.groupValues[1]) ?: return false
    if (path.any { it == '\u0000' }) return false
    val segments = path.removePrefix("/").split('/')
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) return false
    return roots.any { r ->
        val root = r.trimEnd('/')
        root.startsWith("/") && root.length > 1 && path.startsWith("$root/")
    }
}


private fun percentDecode(s: String): String? {
    if ('%' !in s) return s
    val out = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        if (s[i] == '%') {
            if (i + 2 >= s.length) return null
            val hex = s.substring(i + 1, i + 3)
            if (!hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
            out += hex.toInt(16).toByte()
            i += 3
        } else {
            val next = s.indexOf('%', i).let { if (it < 0) s.length else it }
            s.substring(i, next).encodeToByteArray().forEach { out += it }
            i = next
        }
    }
    return try {
        out.toByteArray().decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        null
    }
}


internal fun safeProxy(url: String, proxy: String?): String? =
    proxy?.takeIf { url.startsWith("http") && Regex("^http://[^\\s/@]+$").matches(it) }
