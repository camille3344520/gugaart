package com.gugaart.tvbox

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.concurrent.Volatile
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put







object SpiderMethod {

    const val LOAD = "load"
    const val HOME = "home"
    const val HOME_VIDEO = "homeVideo"
    const val CATEGORY = "category"
    const val DETAIL = "detail"
    const val SEARCH = "search"
    const val PLAYER = "player"
    const val ACTION = "action"
}





data class SpiderSpec(val siteKey: String, val api: String, val ext: String?, val jar: String, val configUrl: String? = null)


data class SpiderCall(val method: String, val spec: SpiderSpec, val args: JsonObject = JsonObject(emptyMap()), val fresh: Boolean = false) {
    fun encode(): String = buildJsonObject {
        put("v", 1)
        put("m", method)
        put("site", buildJsonObject {
            put("key", spec.siteKey)
            put("api", spec.api)
            spec.ext?.let { put("ext", it) }
            put("jar", spec.jar)
            spec.configUrl?.let { put("cfg", it) }
        })
        put("a", args)
        if (fresh) put("f", true)
    }.toString()

    companion object {
        fun decode(text: String): SpiderCall {
            val o = tvBoxJson.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("请求数据不是 JSON 对象")
            val m = o.rawStr("m") ?: throw IllegalArgumentException("请求缺少方法名")
            val s = o["site"] as? JsonObject ?: throw IllegalArgumentException("请求缺少站点")
            val spec = SpiderSpec(
                siteKey = s.rawStr("key") ?: throw IllegalArgumentException("站点缺少 key"),
                api = s.rawStr("api") ?: throw IllegalArgumentException("站点缺少 api"),
                ext = s.rawStr("ext"),
                jar = s.rawStr("jar") ?: throw IllegalArgumentException("站点缺少 spider 包"),
                configUrl = s.rawStr("cfg"),
            )
            return SpiderCall(m, spec, o["a"] as? JsonObject ?: JsonObject(emptyMap()), o.boolVal("f", default = false))
        }
    }
}





data class SpiderReply(
    val ok: Boolean,
    val result: String? = null,
    val error: String? = null,
    val proxy: String? = null,
    val dialogOpen: Boolean = false,
) {
    fun encode(): String = buildJsonObject {
        put("ok", ok)
        result?.let { put("r", it) }
        error?.let { put("err", it) }
        proxy?.let { put("proxy", it) }
        if (dialogOpen) put("dlg", true)
    }.toString()

    companion object {
        fun success(result: String?, proxy: String?, dialogOpen: Boolean = false) =
            SpiderReply(true, result ?: "", null, proxy, dialogOpen)
        fun failure(error: String, dialogOpen: Boolean = false) =
            SpiderReply(false, null, error, null, dialogOpen)

        fun decode(text: String): SpiderReply {
            val o = runCatching { tvBoxJson.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return failure("返回数据不是 JSON 对象")
            return SpiderReply(
                ok = o.boolVal("ok", default = false),
                result = o.rawStr("r"),
                error = o.rawStr("err"),
                proxy = o.rawStr("proxy"),
                dialogOpen = o.boolVal("dlg", default = false),
            )
        }
    }
}


fun interface TvBoxSpiderTransport {
    suspend fun call(call: SpiderCall, timeoutMs: Long): SpiderReply
}

class TvBoxSpiderException(message: String, cause: Throwable? = null) : Exception(message, cause)


fun spiderClassName(api: String): String? {
    val t = api.trim()
    if (!t.startsWith("csp_")) return null
    val name = t.removePrefix("csp_")
    if (name.isEmpty()) return null

    val ok = name.split('.').all { part ->
        part.isNotEmpty() && (part[0].isLetter() || part[0] == '_' || part[0] == '$') &&
            part.all { it.isLetterOrDigit() || it == '_' || it == '$' }
    }
    return if (ok) "com.github.catvod.spider.$name" else null
}





data class SpiderJarRef(val url: String, val md5: String?) {
    companion object {
        fun parse(raw: String): SpiderJarRef {
            val parts = raw.trim().split(";md5;", ignoreCase = true)
            val url = parts[0].trim().removePrefix("img+")
            val md5 = parts.getOrNull(1)?.trim()?.lowercase()?.takeIf { it.length == 32 && isHexString(it) }
            return SpiderJarRef(url, md5)
        }
    }
}






internal class SpiderCallLimit(val ms: Long, private val onBegin: () -> Unit = {}) : AbstractCoroutineContextElement(SpiderCallLimit) {
    companion object Key : CoroutineContext.Key<SpiderCallLimit>

    private var began: TimeMark? = null

    internal fun begin() {
        if (began != null) return
        began = TimeSource.Monotonic.markNow()
        onBegin()
    }


    fun leftMs(): Long = began?.let { (ms - it.elapsedNow().inWholeMilliseconds).coerceAtLeast(0) } ?: ms
}






internal class SpiderFresh : AbstractCoroutineContextElement(SpiderFresh) {
    companion object Key : CoroutineContext.Key<SpiderFresh>

    private var left = true

    fun take(): Boolean = left.also { left = false }
}





class SpiderJarSource(
    override val site: TvBoxSite,
    private val config: TvBoxConfig,
    jar: String,
    private val transport: TvBoxSpiderTransport,
    private val callTimeoutMs: Long = callTimeoutFor(site),
    private val loadTimeoutMs: Long = LOAD_TIMEOUT_MS,
) : TvBoxSource {
    private val spec = SpiderSpec(site.key, site.api, site.ext, jar, config.sourceUrl.takeIf { it.isNotBlank() })
    private var loaded = false


    private val renewable = site.api.removeSuffix("Guard") != "csp_MyDrive"


    suspend fun load() {
        if (!TvBoxSpiders.enabled && TvBoxSpiders.host != null) throw TvBoxSpiderException("爬虫已在设置中关闭")
        ensureLoaded()
    }

    private suspend fun ensureLoaded(retryInit: Boolean = false) {
        val fresh = renewable && currentCoroutineContext()[SpiderFresh]?.take() == true
        if (loaded && !fresh) return
        loaded = false
        val call = SpiderCall(SpiderMethod.LOAD, spec, fresh = fresh)
        val r = transport.call(call, loadTimeoutMs)

        if (!r.ok && retryInit) {
            delay(350)
            load()
            return
        }
        if (!r.ok) throw TvBoxSpiderException(r.error ?: "加载爬虫失败")
        loaded = true
    }

    private suspend fun invoke(
        method: String,
        args: JsonObject = JsonObject(emptyMap()),
        timeoutMs: Long = callTimeoutMs,
    ): Pair<String, String?> {
        if (!TvBoxSpiders.enabled && TvBoxSpiders.host != null) throw TvBoxSpiderException("爬虫已在设置中关闭")
        ensureLoaded()
        val r = try {
            transport.call(SpiderCall(method, spec, args), timeoutMs)
        } catch (e: TvBoxSpiderException) {

            loaded = false
            throw e
        }
        if (!r.ok) throw TvBoxSpiderException(r.error ?: "爬虫调用失败")
        return (r.result ?: "") to r.proxy
    }

    private fun json(text: String): JsonObject {
        val t = text.trim()
        if (t.isEmpty()) return JsonObject(emptyMap())
        return runCatching { parseCatVodJson(t) }.getOrElse { throw TvBoxSpiderException("爬虫返回数据不是 JSON：${t.take(80)}") }
    }

    override suspend fun home(): TvHome {

        val (text, proxy) = invoke(SpiderMethod.HOME, buildJsonObject { put("filter", true) }, timeoutMs = maxOf(callTimeoutMs, HOME_TIMEOUT_MS))
        val root = json(text)
        var list = parseCatVodList(root, site.key)
        if (list.isEmpty()) {

            list = runCatching { parseCatVodList(json(invoke(SpiderMethod.HOME_VIDEO).first), site.key) }.getOrDefault(emptyList())
        }
        return TvHome(
            categories = filterCategories(parseCatVodCategories(root), site.categories),
            filters = parseCatVodFilters(root),
            list = list.map { it.withProxy(proxy) },
        )
    }

    override suspend fun category(tid: String, page: Int, filters: Map<String, String>): TvPage {
        val args = buildJsonObject {
            put("tid", tid)
            put("pg", page.toString())
            put("filter", true)
            put("extend", buildJsonObject { for ((k, v) in filters) if (v.isNotBlank()) put(k, v) })
        }
        suspend fun ask(): TvPage {
            val (text, proxy) = invoke(SpiderMethod.CATEGORY, args)
            return parseCatVodPage(json(text), site.key, page).withProxy(proxy)
        }
        val start = TimeSource.Monotonic.markNow()
        val got = ask()

        val remembered = renewable && page == 1 && got.list.isEmpty() && filters.values.all { it.isBlank() } &&
            currentCoroutineContext()[SpiderFresh] == null && start.elapsedNow().inWholeMilliseconds < FROM_MEMORY_MS
        return if (remembered) withContext(SpiderFresh()) { ask() } else got
    }

    override suspend fun detail(id: String): TvVodDetail? {
        val (text, proxy) = invoke(SpiderMethod.DETAIL, buildJsonObject { put("ids", buildJsonArray { add(JsonPrimitive(id)) }) })
        return withContext(Dispatchers.Default) {
            parseCatVodDetail(json(text), site.key, fallbackId = id)?.let { it.copy(pic = rewriteProxy(it.pic, proxy)) }
        }
    }

    override suspend fun search(keyword: String, quick: Boolean, page: Int): TvPage = searchCall(keyword, quick, page, callTimeoutMs)






    override suspend fun searchWithin(keyword: String, timeoutMs: Long): TvPage? {
        if (!TvBoxSpiders.enabled && TvBoxSpiders.host != null) throw TvBoxSpiderException("爬虫已在设置中关闭")
        ensureLoaded(retryInit = true)
        val start = TimeSource.Monotonic.markNow()
        val args = searchArgs(keyword, true, 1)
        var reply = invoke(SpiderMethod.SEARCH, args, timeoutMs)


        if (reply.first.isBlank() && start.elapsedNow().inWholeMilliseconds < 1_500 && timeoutMs > 500) {
            delay(350)
            val left = timeoutMs - start.elapsedNow().inWholeMilliseconds
            if (left > 0) reply = invoke(SpiderMethod.SEARCH, args, left)
        }
        if (reply.first.isBlank()) return null
        val root = json(reply.first)
        if (root["list"] !is JsonArray) return null
        return parseCatVodPage(root, site.key, 1).withProxy(reply.second)
    }

    private fun searchArgs(keyword: String, quick: Boolean, page: Int) = buildJsonObject {
        put("key", keyword)
        put("quick", quick)
        put("pg", page.toString())
    }

    private suspend fun searchCall(keyword: String, quick: Boolean, page: Int, timeoutMs: Long): TvPage {


        val (text, proxy) = invoke(SpiderMethod.SEARCH, searchArgs(keyword, quick, page), timeoutMs)
        return parseCatVodPage(json(text), site.key, page).withProxy(proxy)
    }

    override suspend fun play(flag: String, id: String): TvPlay {
        val limit = currentCoroutineContext()[SpiderCallLimit]
        if (limit != null) {
            if (!TvBoxSpiders.enabled && TvBoxSpiders.host != null) throw TvBoxSpiderException("爬虫已在设置中关闭")
            ensureLoaded()
            limit.begin()
        }
        val (text, proxy) = invoke(SpiderMethod.PLAYER, buildJsonObject {
            put("flag", flag)
            put("id", id)
            put("vipFlags", buildJsonArray { for (f in config.flags) add(JsonPrimitive(f)) })
        }, timeoutMs = minOf(callTimeoutMs, limit?.ms ?: Long.MAX_VALUE))
        val p = parseCatVodPlay(json(text), site, config, flag)
        return p.copy(url = rewriteProxy(p.url, proxy) ?: "")
    }


    override suspend fun action(action: String): TvBoxActionResult? {
        val (raw, proxy) = invoke(
            SpiderMethod.ACTION,
            buildJsonObject { put("action", action) },
            timeoutMs = maxOf(callTimeoutMs, ACTION_TIMEOUT_MS),
        )
        return TvBoxAction.parseResult(raw, proxyBase = proxy)
    }


    suspend fun actionRaw(action: String): String =
        invoke(SpiderMethod.ACTION, buildJsonObject { put("action", action) }, timeoutMs = maxOf(callTimeoutMs, ACTION_TIMEOUT_MS)).first
    private fun TvVod.withProxy(proxy: String?) = copy(pic = rewriteProxy(pic, proxy))
    private fun TvPage.withProxy(proxy: String?) = copy(list = list.map { it.withProxy(proxy) })

    companion object {
        const val CALL_TIMEOUT_MS = 15_000L
        const val LOAD_TIMEOUT_MS = 45_000L
        const val HOME_TIMEOUT_MS = 60_000L
        const val ACTION_TIMEOUT_MS = 60_000L


        const val FROM_MEMORY_MS = 1_000L


        fun callTimeoutFor(site: TvBoxSite): Long =
            ((site.timeoutSec ?: 0) * 1000L).coerceIn(CALL_TIMEOUT_MS, 60_000L)
    }
}


internal suspend fun awaitSpiderDialogReply(
    reply: kotlinx.coroutines.Deferred<SpiderReply>,
    open: () -> Boolean,
): SpiderReply? = kotlinx.coroutines.withTimeoutOrNull(120_000L) {
    while (open()) {
        val result = kotlinx.coroutines.withTimeoutOrNull(500L) { reply.await() }
        if (result != null) return@withTimeoutOrNull result
    }
    kotlinx.coroutines.withTimeoutOrNull(1_000L) { reply.await() }
}


internal fun rewriteProxy(url: String?, proxy: String?): String? {
    if (url == null || proxy == null) return url
    if (!url.startsWith("proxy://", ignoreCase = true)) return url
    val rest = url.substring("proxy://".length).removePrefix("?")
    return "$proxy?$rest"
}


internal object SpiderPlayback {
    @Volatile
    var on = false
}







internal class SpiderTimeoutGuard(
    private val killAfterTimeouts: Int = 2,
    private val recentSuccessWindowMs: Long = 5_000L,
    private val nowMs: () -> Long = { com.gugugaga.core.currentTimeMillis() },
    private val playing: () -> Boolean = { SpiderPlayback.on },
) {
    private var consecutiveTimeouts = 0
    private var lastSuccessAtMs = 0L

    fun onSuccess() {
        consecutiveTimeouts = 0
        lastSuccessAtMs = nowMs()
    }

    fun onTimeout(method: String): Boolean {
        if (method == SpiderMethod.SEARCH) return false
        if (method != SpiderMethod.PLAYER && playing()) return false
        consecutiveTimeouts++
        if (consecutiveTimeouts < killAfterTimeouts) return false
        if (lastSuccessAtMs > 0L && nowMs() - lastSuccessAtMs < recentSuccessWindowMs) return false
        consecutiveTimeouts = 0
        return true
    }

    fun reset() {
        consecutiveTimeouts = 0
    }
}
