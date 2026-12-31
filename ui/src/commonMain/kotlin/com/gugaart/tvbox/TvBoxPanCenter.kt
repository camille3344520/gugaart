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

        private val N189 = Regex("(?<![0-9])189(?![0-9])")
        private val N139 = Regex("(?<![0-9])139(?![0-9])")
        private val N115 = Regex("(?<![0-9])115(?![0-9])")
        private val N123 = Regex("(?<![0-9])123(?![0-9])")
        private val UC_WORD = Regex("(?<![a-z])uc(?![a-z])")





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


data class SpiderPanTask(val taskId: String, val qr: String, val message: String?)


data class SpiderPanPoll(val success: Boolean, val terminal: Boolean, val message: String?)

object TvBoxPanCenter {

    private val ports = intArrayOf(9978, 9979)

    private var lastPort: Int = 9978

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun base(port: Int) = "http://127.0.0.1:$port/proxy?do=pan"


    fun pageUrl(lanHost: String?): String? = lanHost?.takeIf { it.isNotBlank() }?.let { "http://$it:$lastPort/proxy?do=pan&action=config" }

    private suspend fun call(http: TvBoxHttp, query: String): JsonObject? {

        if (TvBoxSpiders.host == null) return null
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


    suspend fun status(http: TvBoxHttp): Map<SpiderPan, Boolean>? {
        val o = call(http, "action=status") ?: return null
        if (SpiderPan.entries.none { p -> p.keys.any { o.containsKey(it) } }) return null
        return SpiderPan.entries.associateWith { p -> p.keys.any { truthy(o[it]) } }
    }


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
