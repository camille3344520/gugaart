package com.gugaart.tvbox

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/*
 * 爬虫自己的网盘登录（主理人 2026-12-01：「点进去需要什么网盘你弹出来对应网盘的扫码就行了」）。
 *
 * 王二小这类 jar 的网盘 Cookie 存在爬虫自己那里，不是我们「站点 › 网盘」的登录。它有一个网页版配置中心，挂在我们 :spider 进程的
 * 本地代理下面（`http://127.0.0.1:9978/proxy?do=pan&action=config`），页面的脚本调这几个接口（同一个 `?do=pan` 底下）：
 *  - `action=status`                              → 各家登没登（`quarkCookie` / `baiduCookie` / … 有值 = 登了；我们只看有没有，不碰值）；
 *  - `action=loginStart&provider=<p>`              → `{code, taskId, qrUrl, msg}`（`qrUrl` 是 `data:image…` 或者要编成二维码的文字）；
 *  - `action=loginPoll&provider=<p>&taskId=<t>`    → `{status:"success"|…, terminal, msg}`；
 *  - `action=loginCancel&provider=<p>&taskId=<t>`。
 * 只有夸克 / UC / 百度 / 115 / 哔哩是扫码；天翼、移动、123、迅雷是账号或短信——这几家给配置中心的二维码，用手机打开去登。
 * 不是这类 jar（接口不在 / 不是 JSON）= [status] 返回 null，调用方当「不知道」处理。
 */

/** 爬虫那边的一家网盘：[provider] = 配置中心扫码登录用的名字（null = 不是扫码，去配置中心登）；[keys] = status 里「登了」看哪几个字段。 */
enum class SpiderPan(val label: String, val app: String, val provider: String?, val keys: List<String>) {
    Quark("夸克网盘", "夸克 App", "quark", listOf("quarkCookie")),
    UC("UC 网盘", "UC 浏览器", "ucCookie", listOf("ucCookie", "ucTvToken")),
    Baidu("百度网盘", "百度网盘 App", "baidu", listOf("baiduCookie")),
    Pan115("115 网盘", "115 App", "pan115", listOf("pan115Cookie")),
    Tianyi("天翼云盘", "天翼云盘 App", null, listOf("pan189Cookie")),
    Yidong("移动云盘", "中国移动云盘 App", null, listOf("pan139Cookie")),
    Pan123("123 网盘", "123 云盘 App", null, listOf("pan123Configured")),
    Thunder("迅雷云盘", "迅雷 App", null, listOf("thunderConfigured")),
    GuangYa("光鸭云盘", "光鸭 App", null, listOf("guangYaToken")),
    ;

    val scans: Boolean get() = provider != null

    companion object {
        // 先编好：选集按「线路 × 集」逐条认，现编正则在电视上几千次就是几秒（12-02 宝珠点播放 ANR）
        private val N189 = Regex("(?<![0-9])189(?![0-9])")
        private val N139 = Regex("(?<![0-9])139(?![0-9])")
        private val N115 = Regex("(?<![0-9])115(?![0-9])")
        private val N123 = Regex("(?<![0-9])123(?![0-9])")
        private val UC_WORD = Regex("(?<![a-z])uc(?![a-z])")

        /**
         * 一条线路要哪家网盘：看线路名（站点常写「夸克原画」「百度原画(无限)」「UC 4K」「115」「天翼」）、地址的域名、爬虫回的话。
         * 认不出 = null（不是网盘线路，或者不知道是哪家）。纯函数，有单测。
         */
        fun detect(flag: String?, url: String? = null, message: String? = null): SpiderPan? =
            fromText(flag) ?: fromUrl(url) ?: fromText(message)

        private fun fromText(text: String?): SpiderPan? {
            val t = text?.trim()?.lowercase() ?: return null
            if (t.isEmpty()) return null
            return when {
                "夸克" in t || "夸父" in t || "quark" in t -> Quark
                "百度" in t || "baidu" in t || "度盘" in t -> Baidu
                "天翼" in t || "189云" in t || N189.containsMatchIn(t) && ("盘" in t || "云" in t) -> Tianyi
                "移动云" in t || "和彩云" in t || "移动网盘" in t || N139.containsMatchIn(t) && ("盘" in t || "云" in t) -> Yidong
                "迅雷" in t || "thunder" in t || "xunlei" in t -> Thunder
                "光鸭" in t || "guangya" in t -> GuangYa
                N115.containsMatchIn(t) && ("盘" in t || "原画" in t || t.startsWith("115")) -> Pan115
                N123.containsMatchIn(t) && ("盘" in t || "pan" in t || t.startsWith("123")) -> Pan123
                "优汐" in t || UC_WORD.containsMatchIn(t) -> UC
                else -> null
            }
        }

        private fun fromUrl(url: String?): SpiderPan? {
            val host = url?.substringAfter("://", "")?.substringBefore('/')?.substringBefore('?')?.lowercase() ?: return null
            if (host.isEmpty()) return null
            return when {
                host.endsWith("quark.cn") -> Quark
                host.endsWith("uc.cn") -> UC
                host.endsWith("baidu.com") && host.startsWith("pan.") -> Baidu
                host.endsWith("115.com") || host.endsWith("115cdn.com") || host.endsWith("anxia.com") -> Pan115
                host.endsWith("189.cn") -> Tianyi
                host.endsWith("139.com") -> Yidong
                host.startsWith("www.123") || host.endsWith("123pan.com") || host.endsWith("123pan.cn") -> Pan123
                host.endsWith("xunlei.com") -> Thunder
                else -> null
            }
        }
    }
}

/** 开始扫码：[qr] = 要画成二维码的文字，或者 `data:image/…;base64,…` 现成的图。 */
data class SpiderPanTask(val taskId: String, val qr: String, val message: String?)

/** 问了一次扫码状态。 */
data class SpiderPanPoll(val success: Boolean, val terminal: Boolean, val message: String?)

object TvBoxPanCenter {
    /** 本地代理的端口（SpiderProxyServer 先试这两个）。 */
    private val ports = intArrayOf(9978, 9979)

    private var lastPort: Int = 9978

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun base(port: Int) = "http://127.0.0.1:$port/proxy?do=pan"

    /** 配置中心网页（给手机扫的那个，用电视的局域网地址）；拿不到地址 = null。 */
    fun pageUrl(lanHost: String?): String? = lanHost?.takeIf { it.isNotBlank() }?.let { "http://$it:$lastPort/proxy?do=pan&action=config" }

    private suspend fun call(http: TvBoxHttp, query: String): JsonObject? {
        for (p in listOf(lastPort) + ports.filter { it != lastPort }) {
            val r = try {
                http.get("${base(p)}&$query", emptyMap())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            if (r.status !in 200..299) continue
            val o = runCatching { json.parseToJsonElement(r.body.decodeToString()).jsonObject }.getOrNull() ?: continue
            lastPort = p
            return o
        }
        return null
    }

    /** 各家登没登；不是这类 jar / 爬虫没开 = null。 */
    suspend fun status(http: TvBoxHttp): Map<SpiderPan, Boolean>? {
        val o = call(http, "action=status") ?: return null
        if (SpiderPan.entries.none { p -> p.keys.any { o.containsKey(it) } }) return null
        return SpiderPan.entries.associateWith { p -> p.keys.any { truthy(o[it]) } }
    }

    /** 这家登没登；不知道 = null。 */
    suspend fun signedIn(http: TvBoxHttp, pan: SpiderPan): Boolean? = status(http)?.get(pan)

    suspend fun loginStart(http: TvBoxHttp, pan: SpiderPan): SpiderPanTask? {
        val provider = pan.provider ?: return null
        val o = call(http, "action=loginStart&provider=${enc(provider)}") ?: return null
        if ((o["code"] as? JsonPrimitive)?.intOrNull?.let { it != 0 } == true) return null
        val task = str(o["taskId"]) ?: return null
        val qr = str(o["qrUrl"]) ?: return null
        return SpiderPanTask(task, qr, str(o["msg"]))
    }

    suspend fun loginPoll(http: TvBoxHttp, pan: SpiderPan, taskId: String): SpiderPanPoll? {
        val provider = pan.provider ?: return null
        val o = call(http, "action=loginPoll&provider=${enc(provider)}&taskId=${enc(taskId)}") ?: return null
        return SpiderPanPoll(
            success = str(o["status"]) == "success",
            terminal = (o["terminal"] as? JsonPrimitive)?.booleanOrNull == true,
            message = str(o["msg"]),
        )
    }

    suspend fun loginCancel(http: TvBoxHttp, pan: SpiderPan, taskId: String) {
        val provider = pan.provider ?: return
        runCatching { call(http, "action=loginCancel&provider=${enc(provider)}&taskId=${enc(taskId)}") }
    }

    internal fun truthy(e: JsonElement?): Boolean = when (e) {
        null, JsonNull -> false
        is JsonPrimitive -> e.booleanOrNull ?: e.contentOrNull?.let { it.isNotBlank() && it != "0" && it != "false" } ?: false
        is JsonObject -> e.isNotEmpty()
        else -> true
    }

    private fun str(e: JsonElement?): String? = (e as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun enc(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xff
            if (c.toChar().isLetterOrDigit() && c < 0x80 || c.toChar() in "-_.~") append(c.toChar()) else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 0xf])
        }
    }
}
