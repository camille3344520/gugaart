package com.gugaart.ui.subtitle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.core.KeyValueStore
import com.gugugaga.core.platformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/*
 * AI 字幕翻译（2.2）的接口这一半：用户在 设置 › 字幕 填一个 OpenAI 兼容的接口（地址 / 密钥 / 模型，存系统安全存储），
 * 一次发一批字幕（「编号|原文」一行一句），要回同样编号的译文。不带任何别的东西（不发文件名、服务器、账号）。
 */

/** 接口设置。[url] 可以是 `…/v1`，也可以是完整的 `…/chat/completions`。 */
data class AiConfig(val url: String, val key: String, val model: String) {
    val complete: Boolean get() = url.isNotBlank() && model.isNotBlank()

    /** 真正发请求的地址。 */
    val endpoint: String
        get() {
            val u = url.trim().trimEnd('/')
            return if (u.endsWith("/chat/completions")) u else "$u/chat/completions"
        }

    companion object {
        const val KEY = "gugaart.ai.v1"

        fun parse(raw: String?): AiConfig? {
            val o = GugaPrefs.parseObject(raw) ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            return AiConfig(s("url"), s("key"), s("model"))
        }

        suspend fun load(secure: KeyValueStore): AiConfig = parse(secure.get(KEY)) ?: AiConfig("", "", "")

        suspend fun save(secure: KeyValueStore, c: AiConfig) {
            secure.set(KEY, buildJsonObject { put("url", c.url.trim()); put("key", c.key.trim()); put("model", c.model.trim()) }.toString())
        }
    }
}

/** 设置页 / 电视设置读的那一份（进设置时从安全存储读一次；保存时一起改）。 */
object AiConfigState {
    var config: AiConfig? by mutableStateOf(null)
        private set

    suspend fun ensure(secure: KeyValueStore): AiConfig = config ?: AiConfig.load(secure).also { config = it }

    suspend fun save(secure: KeyValueStore, c: AiConfig) {
        AiConfig.save(secure, c)
        config = c
    }
}

/** 发请求的缝（测试换成假的）。 */
fun interface AiNet {
    suspend fun postJson(url: String, headers: Map<String, String>, body: String, timeoutMs: Long): NetText
}

class KtorAiNet(private val http: HttpClient = platformHttpClient()) : AiNet {
    override suspend fun postJson(url: String, headers: Map<String, String>, body: String, timeoutMs: Long): NetText = try {
        withTimeout(timeoutMs) {
            val r = http.post(url) {
                header(HttpHeaders.UserAgent, SUBTITLE_USER_AGENT)
                for ((k, v) in headers) header(k, v)
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            NetText(r.status.value, r.bodyAsText(), r.headers[HttpHeaders.ContentType]?.lowercase())
        }
    } catch (e: TimeoutCancellationException) {
        NetText(0, "", failed = "超时了")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        NetText(0, "", failed = "连不上")
    }
}

class AiTranslateException(message: String) : Exception(message)

/** 接口回的状态 → 给人看的一句（不带地址和密钥）。 */
fun aiFailure(status: Int, failed: String?): String = when {
    failed != null -> "AI 接口$failed"
    status == 401 || status == 403 -> "AI 接口的密钥不对"
    status == 404 -> "AI 接口的地址或模型不对"
    status == 429 -> "AI 接口请求太多，稍后再试"
    else -> "AI 接口出错（HTTP $status）"
}

object AiTranslator {
    private const val NEWLINE = "⏎"
    private val LINE = Regex("""^\s*(\d+)\s*[|｜]\s?(.*)$""")
    private val json = Json { ignoreUnknownKeys = true }

    const val SYSTEM_PROMPT = "你是影视字幕翻译。把每一行字幕翻成简体中文：口语、简洁，像中文字幕那样；人名、地名用通行译法；原文已经是中文的照抄。" +
        "输入每行是「编号|原文」，原文里的 $NEWLINE 是换行。只输出同样格式的「编号|译文」，一个编号一行，编号一个不少，不合并、不拆行，不要任何解释。"

    /** 一批要发的正文。[context]：前面几句原文（只供参考）。 */
    fun userPrompt(lines: List<String>, title: String?, context: List<String>): String = buildString {
        if (!title.isNullOrBlank()) append("片名：").append(title).append('\n')
        if (context.isNotEmpty()) {
            append("前文（只供参考，不要输出）：\n")
            context.forEach { append(it.replace("\n", NEWLINE)).append('\n') }
        }
        append("要翻译的：\n")
        lines.forEachIndexed { i, l -> append(i + 1).append('|').append(l.replace("\n", NEWLINE)).append('\n') }
    }

    fun requestBody(model: String, user: String): String = buildJsonObject {
        put("model", model)
        put("temperature", 0.3)
        put("messages", buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", SYSTEM_PROMPT) })
            add(buildJsonObject { put("role", "user"); put("content", user) })
        })
    }.toString()

    /** 回答 → 第 i 句的译文（没回的 = null）。纯函数，有单测。 */
    fun parseAnswer(body: String, count: Int): List<String?> {
        val content = runCatching {
            val o = json.parseToJsonElement(body).jsonObject
            ((o["choices"] as? JsonArray)?.firstOrNull() as? JsonObject)?.get("message")?.let { it as? JsonObject }?.get("content")
                ?.let { (it as? JsonPrimitive)?.contentOrNull }
        }.getOrNull() ?: return List(count) { null }
        val out = arrayOfNulls<String>(count)
        for (line in content.lineSequence()) {
            val m = LINE.matchEntire(line) ?: continue
            val n = m.groupValues[1].toIntOrNull() ?: continue
            if (n !in 1..count) continue
            val t = m.groupValues[2].replace(NEWLINE, "\n").trim()
            if (t.isNotEmpty()) out[n - 1] = t
        }
        return out.toList()
    }

    /** 翻一批；接口失败抛 [AiTranslateException]（一句给人看的话）。 */
    suspend fun translate(net: AiNet, cfg: AiConfig, lines: List<String>, title: String?, context: List<String>): List<String?> {
        val headers = if (cfg.key.isNotBlank()) mapOf(HttpHeaders.Authorization to "Bearer ${cfg.key.trim()}") else emptyMap()
        val r = net.postJson(cfg.endpoint, headers, requestBody(cfg.model.trim(), userPrompt(lines, title, context)), 90_000)
        if (!r.ok) throw AiTranslateException(aiFailure(r.status, r.failed))
        return parseAnswer(r.text, lines.size)
    }
}
