package com.gugaart.tvbox

/*
 * 清晰度排名（主理人 2026-12-02：「你要播放比如夸克的、百度的，按清晰度排名，比如标了 4K 的、臻彩、真彩的，这种才是用户需要的」）。
 * 看的是站点 / 网盘自己写在名字里的字：线路名（「夸克原画」「4K 臻彩」）、分享名（「谷雨 (2026) 4K HQ HDR 60帧率 高码率」）、备注（「4K EDR 60帧」）。
 * 搜索挑主来源、详情 / 播放挑线路都按它排。纯函数，有单测。
 */
object TvBoxQuality {
    /** 档次：4 = 4K / 臻彩 / 真彩 / HDR / 杜比 / 60 帧 / 高码率；3 = 原画 / 1080P / 蓝光；2 = 超清 / 720P / 高清；1 = 不知道；0 = 标清 / 流畅。 */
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

    /** 档次的说法（卡片 / 线路旁边那一个小字）；不知道 = null。 */
    fun label(tier: Int): String? = when (tier) {
        4 -> "4K"
        3 -> "原画"
        2 -> "高清"
        0 -> "标清"
        else -> null
    }

    // 先编好（每一集都要算一次档次）
    private val RE_4K = Regex("(?<![0-9])(4k|2160p?)(?![0-9])")
    private val RE_1080 = Regex("(?<![0-9])1080[pi]?(?![0-9])")
    private val RE_720 = Regex("(?<![0-9])720p?(?![0-9])")
    private val RE_LOW = Regex("(?<![0-9])(480|360)p?(?![0-9])")
    private val TOP = listOf("臻彩", "真彩", "uhd", "hdr", "edr", "杜比", "dolby", "60帧", "60fps", "60 fps", "高码率", "原盘", "remux", "10bit", "hq")
    private val HIGH = listOf("原画", "蓝光", "blu-ray", "bluray", "fhd", "全高清")
    private val MID = listOf("超清", "高清", "hd")
    private val LOW = listOf("标清", "流畅", "sd")
}
