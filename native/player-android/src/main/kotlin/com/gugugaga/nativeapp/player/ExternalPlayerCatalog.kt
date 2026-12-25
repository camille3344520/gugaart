package com.gugugaga.nativeapp.player


enum class ExtraStyle {

    MX,


    VLC,


    PLAIN,
}

data class KnownPlayer(val id: String, val name: String, val pkg: String?, val activity: String?, val style: ExtraStyle)


object ExternalPlayerCatalog {
    val known = listOf(
        KnownPlayer("mx", "MX Player", "com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.ad.ActivityScreen", ExtraStyle.MX),
        KnownPlayer("mx-pro", "MX Player Pro", "com.mxtech.videoplayer.pro", "com.mxtech.videoplayer.ad.ActivityScreen", ExtraStyle.MX),
        KnownPlayer("vlc", "VLC", "org.videolan.vlc", "org.videolan.vlc.gui.video.VideoPlayerActivity", ExtraStyle.VLC),
        KnownPlayer("mpv-android", "mpv-android", "is.xyz.mpv", "is.xyz.mpv.MPVActivity", ExtraStyle.MX),
        KnownPlayer("mpvkt", "mpvKt", "live.mehiz.mpvkt", null, ExtraStyle.MX),
        KnownPlayer("just", "Just Player", "com.brouken.player", null, ExtraStyle.MX),
        KnownPlayer("kodi", "Kodi", "org.xbmc.kodi", null, ExtraStyle.PLAIN),
        KnownPlayer("nplayer", "nPlayer", "com.newin.nplayer.pro", null, ExtraStyle.PLAIN),
    )


    val system = KnownPlayer("system", "系统选择", null, null, ExtraStyle.PLAIN)

    fun byId(id: String): KnownPlayer? = if (id == system.id) system else known.firstOrNull { it.id == id }


    fun available(installed: (String) -> Boolean): List<KnownPlayer> = known.filter { p -> p.pkg != null && installed(p.pkg) } + system


    fun extras(style: ExtraStyle, title: String?, startMs: Long?, headers: Map<String, String>?): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        if (!title.isNullOrBlank()) out["title"] = title
        when (style) {
            ExtraStyle.MX -> {
                out["return_result"] = false
                out["secure_uri"] = true
                if (startMs != null && startMs > 0) out["position"] = startMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                if (!headers.isNullOrEmpty()) out["headers"] = headers.entries.flatMap { listOf(it.key, it.value) }.toTypedArray()
            }
            ExtraStyle.VLC -> {
                if (startMs != null && startMs > 0) out["position"] = startMs else out["from_start"] = true
            }
            ExtraStyle.PLAIN -> Unit
        }
        return out
    }
}
