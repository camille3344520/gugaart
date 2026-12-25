package com.gugugaga.player.apple





const val LAVF_RECONNECT =
    "reconnect=1,reconnect_streamed=1,reconnect_on_network_error=1,reconnect_on_http_error=500,reconnect_max_retries=2,reconnect_delay_max=30"


data class MpvAppleCache(val demuxerMaxMiB: Int, val demuxerBackMiB: Int, val readaheadSecs: Int, val cacheSecs: Int) {
    companion object {
        fun forMemory(totalMemBytes: Long): MpvAppleCache {
            val gib = totalMemBytes / (1024.0 * 1024 * 1024)
            val max = when {
                gib >= 32 -> 1024
                gib >= 16 -> 512
                gib >= 8 -> 256
                else -> 128
            }
            return MpvAppleCache(max, minOf(256, max / 2), if (gib >= 8) 180 else 60, 300)
        }
    }
}







object MpvAppleOptions {
    fun base(
        cache: MpvAppleCache,

        background: String = "#000000",
        subFont: String = "PingFang SC",
        logFile: String? = null,






        ao: String = "coreaudio,avfoundation",

        subFontsDir: String? = null,
    ): List<Pair<String, String>> {
        require(Regex("^#[0-9a-fA-F]{6}$").matches(background)) { "invalid background colour: $background" }
        val o = ArrayList<Pair<String, String>>()
        fun opt(k: String, v: String) { o += k to v }

        opt("config", "no")
        opt("load-scripts", "no")
        opt("load-auto-profiles", "no")
        opt("load-stats-overlay", "no")
        opt("load-console", "no")
        opt("load-commands", "no")
        opt("load-select", "no")
        opt("load-positioning", "no")
        opt("load-context-menu", "no")
        opt("ytdl", "no")
        opt("terminal", "no")
        opt("save-position-on-quit", "no")
        opt("resume-playback", "no")

        opt("idle", "yes")
        opt("keep-open", "yes")
        opt("force-window", "immediate")

        opt("vo", "gpu-next")
        opt("hwdec", MpvApplePlan.HW)
        opt("ao", ao)
        opt("audio-display", "no")
        opt("tone-mapping", "bt.2446a")
        opt("hdr-compute-peak", "auto")
        opt("gamut-mapping-mode", "auto")
        opt("background", "color")
        opt("background-color", background)

        opt("sub-auto", "no")
        opt("sid", "no")
        opt("sub-font", subFont)


        if (subFontsDir != null) {
            opt("sub-fonts-dir", subFontsDir)
            opt("sub-ass-force-style", "Fontname=$subFont")
        }

        opt("osc", "no")
        opt("osd-level", "0")
        opt("osd-bar", "no")
        opt("input-default-bindings", "no")
        opt("input-builtin-bindings", "no")
        opt("input-vo-keyboard", "no")
        opt("input-cursor", "no")
        opt("input-media-keys", "no")
        opt("cursor-autohide", "no")
        opt("stop-screensaver", "no")

        opt("http-proxy", "")
        opt("network-timeout", "30")
        opt("stream-lavf-o", LAVF_RECONNECT)
        opt("stream-buffer-size", "8MiB")
        opt("cache", "yes")
        opt("cache-secs", cache.cacheSecs.toString())
        opt("demuxer-max-bytes", "${cache.demuxerMaxMiB}MiB")
        opt("demuxer-max-back-bytes", "${cache.demuxerBackMiB}MiB")
        opt("demuxer-readahead-secs", cache.readaheadSecs.toString())
        opt("cache-pause-wait", "0.3")
        opt("screenshot-format", "jpg")
        opt("screenshot-jpeg-quality", "90")
        opt("msg-level", "all=warn")
        if (logFile != null) {
            opt("log-file", logFile)
            opt("msg-level", "all=v")
        }
        return o
    }


    val observed: List<Pair<String, MpvFormat>> = listOf(
        "time-pos" to MpvFormat.Double,
        "duration" to MpvFormat.Double,
        "speed" to MpvFormat.Double,
        "pause" to MpvFormat.Flag,
        "paused-for-cache" to MpvFormat.Flag,
        "eof-reached" to MpvFormat.Flag,
        "demuxer-cache-time" to MpvFormat.Double,
        "track-list/count" to MpvFormat.Int64,
        "aid" to MpvFormat.String,
        "sid" to MpvFormat.String,
    )
}
