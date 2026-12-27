package com.gugaart.ui.player

import com.gugaart.tvbox.SpiderPan
import com.gugaart.ui.data.upstreamText
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.TvBoxTries
import com.gugaart.ui.tvbox.tvboxTriesReason
import com.gugugaga.app.player.ErrorActionId
import com.gugugaga.app.player.ErrorState
import com.gugugaga.app.player.FailureStage
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayerSnapshot








const val PLAY_ERROR_TITLE = "播放失败"





fun playErrorReason(snap: PlayerSnapshot): String = when {
    snap.error == PlayController.NO_ENGINE_MESSAGE -> upstreamText(PlayController.NO_ENGINE_MESSAGE)
    TvBoxRef.isTvBox(snap.itemId) -> tvboxErrorReason(TvBoxTries.reasonOf(snap.itemId), TvBoxTries.lines.size)
    snap.failure?.stage == FailureStage.Prepare -> "无法获取播放信息"
    snap.failure?.code != null -> upstreamText(ErrorState.describeCode(snap.failure?.code).title)
    else -> snap.errorView?.title?.let(::upstreamText) ?: "无法播放此视频"
}

private const val NOTHING_HERE = "暂无可播放资源"
private const val JUST_NO = "无法播放"
private const val NO_ANSWER = "无响应"
private const val NOT_SIGNED_IN = "未登录"
private val ALL_TRIED = Regex("""^已尝试 \d+ 条线路，均?无法播放$""")


private const val SITE_NAME_MAX = 16


private val NOTHING = setOf(NOTHING_HERE, "站点未收录此影片", "站点未提供可播放线路")





internal fun tvboxErrorReason(own: String?, tried: Int = 0): String {
    val t = own?.trim().orEmpty()
    return when {
        t.isEmpty() -> tvboxTriesReason(tried, missing = false, pan = null)
        ALL_TRIED.matches(t) -> t
        t in NOTHING -> NOTHING_HERE
        panNotSignedIn(t) != null -> t
        t.endsWith(NO_ANSWER) -> plainWords(t.removeSuffix(NO_ANSWER)).let { n ->
            if (n.isEmpty()) JUST_NO else (if (n.length > SITE_NAME_MAX) n.take(SITE_NAME_MAX - 1) + "…" else n) + NO_ANSWER
        }
        else -> JUST_NO
    }
}


internal fun panNotSignedIn(reason: String): SpiderPan? = SpiderPan.entries.firstOrNull { reason == it.label + NOT_SIGNED_IN }


fun playErrorActions(snap: PlayerSnapshot): List<ErrorActionId> =
    (snap.errorView?.actions ?: listOf(ErrorActionId.Retry, ErrorActionId.Exit)).filter { it != ErrorActionId.UseWeb }.take(4)




private const val REST = """[^\s"'<>，。；、）】」]*"""


private const val HEAD = """(?<![a-z0-9_])"""
private const val KEY = """[a-z0-9_.\-\[\]%]+"""


private val ADDRESS = Regex(
    listOf(

        """[a-z][a-z0-9+.\-]*(?:://|%3A%2F%2F)$REST""",
        """magnet:$REST""",
        """www\.$REST""",

        """(?<![\d.])\d{1,3}(?:\.\d{1,3}){3}(?![\d.])(?::\d+)?(?:/$REST)?""",
        """\[[0-9a-f:]*:[0-9a-f:]*(?:%[a-z0-9]+)?\](?::\d+)?(?:/$REST)?""",
        """$HEAD(?:[0-9a-f]{1,4}:{1,2}){3,7}[0-9a-f]{1,4}(?![a-z0-9:])""",

        """${HEAD}localhost(?![a-z0-9_])(?::\d+)?(?:/$REST)?""",
        """$HEAD[a-z][a-z0-9\-]*:\d{2,5}/$REST""",
        """$HEAD(?:[a-z0-9\-]+\.)+[a-z]{2,}(?::\d+(?:/$REST)?|/$REST)""",

        """[?&]$KEY=$REST""",
        """$HEAD$KEY=[^\s&"'<>，。；、）】」]*&$KEY=$REST""",
    ).joinToString("|"),
    RegexOption.IGNORE_CASE,
)


private val HOST = Regex(
    """$HEAD(?:[a-z0-9\-]+\.)+(?:com|cn|net|org|top|xyz|cc|tv|io|me|vip|site|club|info|app|cloud|live|fun|link|pro|co|test|dev|icu|work|online|shop|space)(?!\.?[a-z0-9_])""",
    RegexOption.IGNORE_CASE,
)


private val SECRET = Regex(
    listOf(
        """$HEAD(?:set-)?cookie["']?\s*[:=][^\r\n]*""",
        """$HEAD(?:proxy-)?authorization["']?\s*[:=][^\r\n]*""",
        """${HEAD}bearer\s+[^\s，。；、）】」]+""",
        """["']?$HEAD[a-z0-9_\-]*(?:token|sign|signature|sig|secret|password|passwd|pwd|api_?key|auth|session|sessionid|bduss)["']?\s*[:=]\s*(?:"[^"]*"|'[^']*'|[^\s,;，。；、）】」]+)""",
        """(?<![a-z0-9_.+/\-])(?=[a-z_+/\-]*\d)(?=[\d_+/\-]*[a-z])[a-z0-9_+/\-]{32,}={0,2}""",
    ).joinToString("|"),
    RegexOption.IGNORE_CASE,
)

private const val REMOVED = "（地址）"
private const val HIDDEN = "（令牌）"


fun withoutAddresses(raw: String): String = raw.replace(ADDRESS, REMOVED).replace(HOST, REMOVED).replace(SECRET, HIDDEN)


fun plainWords(raw: String): String {
    val s = raw.replace(ADDRESS, " ").replace(HOST, " ")
    val out = StringBuilder(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {

            c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate() -> {
                if (c !in '\uD83C'..'\uD83E') out.append(c).append(s[i + 1])
                i++
            }
            c.isHighSurrogate() || c.isLowSurrogate() -> {}
            c in '\u2600'..'\u27BF' || c in '\u2B00'..'\u2BFF' || c == '\uFE0F' || c == '\u200D' || c == '\u20E3' -> {}
            else -> out.append(c)
        }
        i++
    }
    return out.toString().replace(BLANKS, " ").trim { it.isWhitespace() || it in "|｜┃丨·-_" }
}

private val BLANKS = Regex("""\s+""")
