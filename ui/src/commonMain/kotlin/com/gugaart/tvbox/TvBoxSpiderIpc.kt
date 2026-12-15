package com.gugaart.tvbox

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlin.time.TimeSource
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
/*
 * 主进程 ↔ 爬虫进程的信封（docs/tvbox-spider.md §2）：一次调用 = 方法名 + 站点 + JSON 参数，回一段 JSON 字符串。
 * 信封里**只有**站点信息（key / api / ext / spider 包地址）和这次调用的参数：
 * 没有 Emby 令牌、没有网盘凭据、没有设置——爬虫进程拿不到它们。
 */

/** 爬虫进程认的方法名。 */
object SpiderMethod {
    /** 下载 / 核对 / 载入 spider 包，建出站点的 Spider 并 init（第一次慢：下载 + 本地库）。 */
    const val LOAD = "load"
    const val HOME = "home"
    const val HOME_VIDEO = "homeVideo"
    const val CATEGORY = "category"
    const val DETAIL = "detail"
    const val SEARCH = "search"
    const val PLAYER = "player"
    const val ACTION = "action"
}

/**
 * 一个 jar 站点在爬虫进程里需要知道的全部。[jar] = 订阅里的写法 `<地址>[;md5;<md5>]`。
 * [configUrl] = 这份订阅自己的地址（爬虫按 FongMi 的约定从宿主数据库读它，例如饭太硬的「点我切源」拿它算相对地址）；不是凭据。
 */
data class SpiderSpec(val siteKey: String, val api: String, val ext: String?, val jar: String, val configUrl: String? = null)

data class SpiderCall(val method: String, val spec: SpiderSpec, val args: JsonObject = JsonObject(emptyMap())) {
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
    }.toString()

    companion object {
        fun decode(text: String): SpiderCall {
            val o = tvBoxJson.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("信封不是 JSON 对象")
            val m = o.rawStr("m") ?: throw IllegalArgumentException("信封没有方法名")
            val s = o["site"] as? JsonObject ?: throw IllegalArgumentException("信封没有站点")
            val spec = SpiderSpec(
                siteKey = s.rawStr("key") ?: throw IllegalArgumentException("站点没有 key"),
                api = s.rawStr("api") ?: throw IllegalArgumentException("站点没有 api"),
                ext = s.rawStr("ext"),
                jar = s.rawStr("jar") ?: throw IllegalArgumentException("站点没有 spider 包"),
                configUrl = s.rawStr("cfg"),
            )
            return SpiderCall(m, spec, o["a"] as? JsonObject ?: JsonObject(emptyMap()))
        }
    }
}

/**
 * 爬虫进程的回答。[result] = 爬虫原样返回的字符串（CatVod JSON）；[proxy] = 爬虫进程里本地代理的地址
 * （`http://127.0.0.1:<端口>/proxy`，没起 = null），播放地址里的 `proxy://` 换成它。
 */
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
            val o = runCatching { tvBoxJson.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return failure("回答不是 JSON 对象")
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

/** 主进程这边怎么把信封送到爬虫进程（安卓 = 绑定的 Service；测试 = 假的）。超时 / 进程崩了 = 抛 [TvBoxSpiderException]。 */
fun interface TvBoxSpiderTransport {
    suspend fun call(call: SpiderCall, timeoutMs: Long): SpiderReply
}

class TvBoxSpiderException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** `csp_WoGGGuard` → `com.github.catvod.spider.WoGGGuard`；不是 `csp_` 开头 / 名字不合法 = null。 */
fun spiderClassName(api: String): String? {
    val t = api.trim()
    if (!t.startsWith("csp_")) return null
    val name = t.removePrefix("csp_")
    if (name.isEmpty()) return null
    // Java 类名（允许 `$` 和 `.` 分的子包，例如 csp_sub.Xxx）；不认带斜杠、空格的
    val ok = name.split('.').all { part ->
        part.isNotEmpty() && (part[0].isLetter() || part[0] == '_' || part[0] == '$') &&
            part.all { it.isLetterOrDigit() || it == '_' || it == '$' }
    }
    return if (ok) "com.github.catvod.spider.$name" else null
}

/**
 * 订阅里的 spider 写法：`<地址>;md5;<32 位十六进制>`（md5 那段可以没有）。
 * 也见过 `img+<地址>`（包藏在图片后面）——前缀去掉，地址照下。
 */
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

/**
 * 一个 jar 站点：每个动作 = 一次 [SpiderCall]，结果（CatVod JSON）在主进程里转成 [TvHome] 等。
 * 第一次用先 [SpiderMethod.LOAD]（下载 + 载入 + init，给得久一点），之后每次调用 [callTimeoutMs]。
 */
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

    /** 只载入（下载 + 载入 + init），不调别的；已经载入过就立刻回。自测拿它单独量 init。 */
    suspend fun load() {
        if (!TvBoxSpiders.enabled && TvBoxSpiders.host != null) throw TvBoxSpiderException("爬虫已在设置里关闭")
        ensureLoaded()
    }

    private suspend fun ensureLoaded(retryInit: Boolean = false) {
        if (loaded) return
        val call = SpiderCall(SpiderMethod.LOAD, spec)
        val r = transport.call(call, loadTimeoutMs)
        // 只补一次已返回的初始化失败。IPC 超时的调用可能仍在执行，不叠加请求。
        if (!r.ok && retryInit) {
            delay(350)
            load()
            return
        }
        if (!r.ok) throw TvBoxSpiderException(r.error ?: "载入爬虫失败")
        loaded = true
    }

    private suspend fun invoke(
        method: String,
        args: JsonObject = JsonObject(emptyMap()),
        timeoutMs: Long = callTimeoutMs,
    ): Pair<String, String?> {
        if (!TvBoxSpiders.enabled && TvBoxSpiders.host != null) throw TvBoxSpiderException("爬虫已在设置里关闭")
        ensureLoaded()
        val r = try {
            transport.call(SpiderCall(method, spec, args), timeoutMs)
        } catch (e: TvBoxSpiderException) {
            // 超时 / 爬虫进程崩了：进程可能重启过，下次先重新 LOAD（已经载入的话 LOAD 立刻回）
            loaded = false
            throw e
        }
        if (!r.ok) throw TvBoxSpiderException(r.error ?: "爬虫调用失败")
        return (r.result ?: "") to r.proxy
    }

    private fun json(text: String): JsonObject {
        val t = text.trim()
        if (t.isEmpty()) return JsonObject(emptyMap())
        return runCatching { parseCatVodJson(t) }.getOrElse { throw TvBoxSpiderException("爬虫返回的不是 JSON：${t.take(80)}") }
    }

    override suspend fun home(): TvHome {
        // 首页给得久一点：有的爬虫首页要先试一圈线路（2026-12-02 电视上豆瓣站这时要 43 秒），15 秒就判失败、晚到的结果白丢，再试也一样
        val (text, proxy) = invoke(SpiderMethod.HOME, buildJsonObject { put("filter", true) }, timeoutMs = maxOf(callTimeoutMs, HOME_TIMEOUT_MS))
        val root = json(text)
        var list = parseCatVodList(root, site.key)
        if (list.isEmpty()) {
            // FongMi 的做法：首页推荐另取一次（homeVideoContent）；失败不影响分类
            list = runCatching { parseCatVodList(json(invoke(SpiderMethod.HOME_VIDEO).first), site.key) }.getOrDefault(emptyList())
        }
        return TvHome(
            categories = filterCategories(parseCatVodCategories(root), site.categories),
            filters = parseCatVodFilters(root),
            list = list.map { it.withProxy(proxy) },
        )
    }

    override suspend fun category(tid: String, page: Int, filters: Map<String, String>): TvPage {
        val (text, proxy) = invoke(SpiderMethod.CATEGORY, buildJsonObject {
            put("tid", tid)
            put("pg", page.toString())
            put("filter", true)
            put("extend", buildJsonObject { for ((k, v) in filters) if (v.isNotBlank()) put(k, v) })
        })
        return parseCatVodPage(json(text), site.key, page).withProxy(proxy)
    }

    override suspend fun detail(id: String): TvVodDetail? {
        val (text, proxy) = invoke(SpiderMethod.DETAIL, buildJsonObject { put("ids", buildJsonArray { add(JsonPrimitive(id)) }) })
        return withContext(Dispatchers.Default) {
            parseCatVodDetail(json(text), site.key, fallbackId = id)?.let { it.copy(pic = rewriteProxy(it.pic, proxy)) }
        }
    }

    override suspend fun search(keyword: String, quick: Boolean, page: Int): TvPage = searchCall(keyword, quick, page, callTimeoutMs)

    /**
     * 全站搜索：这一次搜索调用只等 [timeoutMs]（传给 IPC；[SpiderTimeoutGuard] 不把搜索超时算进「连续超时」）。
     * 还没载入的先载入，载入照 [loadTimeoutMs]——不在外面套时限：外面的时限一到会把正在等的载入一起取消，
     * 客户端把它当成载入超时记进「连续超时」，两次就把 :spider 结束了。
     */
    override suspend fun searchWithin(keyword: String, timeoutMs: Long): TvPage? {
        if (!TvBoxSpiders.enabled && TvBoxSpiders.host != null) throw TvBoxSpiderException("爬虫已在设置里关闭")
        ensureLoaded(retryInit = true)
        val start = TimeSource.Monotonic.markNow()
        val args = searchArgs(keyword, true, 1)
        var reply = invoke(SpiderMethod.SEARCH, args, timeoutMs)
        // 有些站点初始化时吞掉网络错误，之后每次搜索都立即返回空串。宿主已丢弃坏实例。
        // 同一轮只补一次短时空响应，不延长搜索预算，不重试站点明确返回的空列表。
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
        // 同时搜几个由传输层（安卓 SpiderClient 的 searchGate）和全站搜索各自管。这里以前又套了一层同一个 searchGate：
        // 外层占着名额再去等内层的名额，名额占满时互相等死（全站搜索的 jar 站点全部等到超时）。
        val (text, proxy) = invoke(SpiderMethod.SEARCH, searchArgs(keyword, quick, page), timeoutMs)
        return parseCatVodPage(json(text), site.key, page).withProxy(proxy)
    }

    override suspend fun play(flag: String, id: String): TvPlay {
        val (text, proxy) = invoke(SpiderMethod.PLAYER, buildJsonObject {
            put("flag", flag)
            put("id", id)
            put("vipFlags", buildJsonArray { for (f in config.flags) add(JsonPrimitive(f)) })
        })
        val p = parseCatVodPlay(json(text), site, config, flag)
        return p.copy(url = rewriteProxy(p.url, proxy) ?: "")
    }

    /** 爬虫自定义的动作（网盘扫码之类）；解析为提示或弹窗规格。 */
    override suspend fun action(action: String): TvBoxActionResult? {
        val (raw, proxy) = invoke(
            SpiderMethod.ACTION,
            buildJsonObject { put("action", action) },
            timeoutMs = maxOf(callTimeoutMs, ACTION_TIMEOUT_MS),
        )
        return TvBoxAction.parseResult(raw, proxyBase = proxy)
    }

    /** 原样调用（自测 / 调试用）。 */
    suspend fun actionRaw(action: String): String =
        invoke(SpiderMethod.ACTION, buildJsonObject { put("action", action) }, timeoutMs = maxOf(callTimeoutMs, ACTION_TIMEOUT_MS)).first
    private fun TvVod.withProxy(proxy: String?) = copy(pic = rewriteProxy(pic, proxy))
    private fun TvPage.withProxy(proxy: String?) = copy(list = list.map { it.withProxy(proxy) })

    companion object {
        const val CALL_TIMEOUT_MS = 15_000L
        const val LOAD_TIMEOUT_MS = 45_000L
        const val HOME_TIMEOUT_MS = 60_000L
        const val ACTION_TIMEOUT_MS = 60_000L
        /** 站点的 `timeout`（秒）比 15 秒长就用它，最多 60 秒。 */
        fun callTimeoutFor(site: TvBoxSite): Long =
            ((site.timeoutSec ?: 0) * 1000L).coerceIn(CALL_TIMEOUT_MS, 60_000L)
    }
}

/** 已超过普通调用时限。弹窗还在时等用户操作，关窗后留一秒收尾，整个等待有上限。 */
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

/** `proxy://do=xxx&…` → `<本地代理>?do=xxx&…`（TVBox 的写法）；别的原样。 */
internal fun rewriteProxy(url: String?, proxy: String?): String? {
    if (url == null || proxy == null) return url
    if (!url.startsWith("proxy://", ignoreCase = true)) return url
    val rest = url.substring("proxy://".length).removePrefix("?")
    return "$proxy?$rest"
}

/**
 * 连续超时才重启 :spider 的守卫（FIX3）：
 *  - 搜索调用（[SpiderMethod.SEARCH]）的超时不计入连续超时，避免全站并发搜误杀进程；
 *  - 最近 [recentSuccessWindowMs] 内有其他调用正常返回时也不杀进程。
 */
internal class SpiderTimeoutGuard(
    private val killAfterTimeouts: Int = 2,
    private val recentSuccessWindowMs: Long = 5_000L,
    private val nowMs: () -> Long = { com.gugugaga.core.currentTimeMillis() },
) {
    private var consecutiveTimeouts = 0
    private var lastSuccessAtMs = 0L

    fun onSuccess() {
        consecutiveTimeouts = 0
        lastSuccessAtMs = nowMs()
    }

    fun onTimeout(method: String): Boolean {
        if (method == SpiderMethod.SEARCH) return false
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
