package com.gugaart.tvbox






object TvBoxQuality {

    fun tier(vararg texts: String?): Int {
        val t = texts.filterNotNull().joinToString(" ").lowercase()
        if (t.isBlank()) return 1
        return when {
            TOP.any { it in t } || RE_4K.containsMatchIn(t) -> 4
            HIGH.any { it in t } || RE_1080.containsMatchIn(t) -> 3
            MID.any { it in t } || RE_720.containsMatchIn(t) -> 2
            LOW.any { it in t } || RE_LOW.containsMatchIn(t) -> 0
            else -> 1
        }
    }


    fun label(tier: Int): String? = when (tier) {
        4 -> "4K"
        3 -> "原画"
        2 -> "高清"
        0 -> "标清"
        else -> null
    }


    private val RE_4K = Regex("(?<![0-9])(4k|2160p?)(?![0-9])")
    private val RE_1080 = Regex("(?<![0-9])1080[pi]?(?![0-9])")
    private val RE_720 = Regex("(?<![0-9])720p?(?![0-9])")
    private val RE_LOW = Regex("(?<![0-9])(480|360)p?(?![0-9])")
    private val TOP = listOf("臻彩", "真彩", "uhd", "hdr", "edr", "杜比", "dolby", "60帧", "60fps", "60 fps", "高码率", "原盘", "remux", "10bit", "hq")
    private val HIGH = listOf("原画", "蓝光", "blu-ray", "bluray", "fhd", "全高清")
    private val MID = listOf("超清", "高清", "hd")
    private val LOW = listOf("标清", "流畅", "sd")
}
