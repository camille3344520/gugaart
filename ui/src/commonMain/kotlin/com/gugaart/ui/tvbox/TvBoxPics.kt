package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugugaga.app.AppGraph
import com.gugugaga.app.model.TMDB_IMAGE_BASE
import com.gugugaga.app.settings.SecretsStore
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.platformHttpClient
import com.gugugaga.danmaku.match.TmdbClient
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * 批次 LPD：TVBox 海报。
 *  1) vod_pic 规整：拆 `@Referer=…@User-Agent=…@Cookie=…` 头后缀、相对路径按站点 api 补全、data: 原样（抓取器解码）。
 *  2) 站点没给图的条目：用清洗后的片名（+年份）走现有 TMDB 客户端查一张图补上，按条目缓存；查不到用占位。
 * 请求头经 [TvBoxPicHeaders] 侧表交给壳里的 fetchImageBytes（上游 ImageLoader 的缝）。
 */

/** 规整结果：可显示地址（http/https/data:/回环代理）+ 要带的请求头。 */
internal data class TvBoxPic(val url: String?, val headers: Map<String, String>)

/** 头名归一（订阅里 ua / user-agent / referer / cookie 各种写法）。 */
private fun headerName(k: String): String = when (k.trim().lowercase()) {
    "ua", "user-agent", "useragent" -> "User-Agent"
    "referer", "referrer" -> "Referer"
    "cookie" -> "Cookie"
    else -> k.trim()
}

/** 相对路径按站点 api 补全（协议相对 / 根相对 / 目录相对）。 */
private fun resolveRelative(url: String, base: String?): String {
    if (base.isNullOrBlank()) return url
    val origin = base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/')
    return when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("/") -> origin + url
        else -> base.substringBeforeLast('/') + "/" + url
    }
}

/**
 * 规整 vod_pic：拆头后缀、补全相对路径；data: / proxy:// / 回环原样。纯函数，可单测。
 * [base] = 站点 api 地址（相对路径用）。
 */
internal fun tvboxNormalizePic(raw: String?, base: String?): TvBoxPic {
    val s = raw?.trim().orEmpty()
    if (s.isEmpty()) return TvBoxPic(null, emptyMap())
    if (s.startsWith("data:image/", true)) return TvBoxPic(s, emptyMap())
    // 头后缀：url@Referer=…@User-Agent=…@Cookie=…（第一个 @ 前是地址，后面 Key=Value 是头）
    val parts = s.split("@")
    val headers = LinkedHashMap<String, String>()
    for (p in parts.drop(1)) {
        val eq = p.indexOf('=')
        if (eq > 0) {
            val k = p.substring(0, eq).trim()
            if (k.isNotEmpty()) headers[headerName(k)] = p.substring(eq + 1)
        }
    }
    var url = parts[0].trim()
    val lower = url.lowercase()
    val absolute = lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("proxy://") ||
        lower.startsWith("data:") || url.startsWith("127.0.0.1") || url.startsWith("localhost")
    if (!absolute) url = resolveRelative(url, base)
    return TvBoxPic(url.takeIf { it.isNotEmpty() }, headers)
}

/**
 * URL → 请求头侧表：规整时登记，壳里 fetchImageBytes 抓取时查（上游 ImageLoader 只收 URL，头走这里）。
 * 登记是同步的（组合里 remember 时就登记好），出图请求一定在登记之后，不会先空手抓一次。
 * 只有界面线程写；抓取线程读的是整张表的快照（写时复制）。
 */
object TvBoxPicHeaders {
    private const val MAX = 4000

    @kotlin.concurrent.Volatile
    private var map: Map<String, Map<String, String>> = emptyMap()

    fun register(url: String, headers: Map<String, String>) = registerAll(listOf(url to headers))

    fun registerAll(pairs: Collection<Pair<String, Map<String, String>>>) {
        val cur = map
        val add = pairs.filter { (u, h) -> h.isNotEmpty() && cur[u] != h }
        if (add.isEmpty()) return
        val next = LinkedHashMap<String, Map<String, String>>(cur)
        for ((u, h) in add) {
            next.remove(u)
            next[u] = h
        }
        while (next.size > MAX) next.remove(next.keys.first())
        map = next
    }

    /** 抓这张图要带的头：登记过的 + 图床要的默认头；都没有 = null（走默认抓取）。 */
    fun of(url: String): Map<String, String>? = tvboxPicHeadersFor(url, map[url])
}

private const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

/**
 * 图床默认头。豆瓣的图（*.doubanio.com）不带 Referer 一律回 418——豆瓣榜单类站点（热门电影 / 热播剧集 …）的封面全在这上面，
 * 站点没写 `@Referer=` 后缀、或写了但登记没赶上，海报就整面墙空着（2026-12-02 电视上「免费分享」站）。站点自己给的头优先。
 */
internal fun tvboxPicHeadersFor(url: String, registered: Map<String, String>?): Map<String, String>? {
    val host = url.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore(':').lowercase()
    val douban = host == "doubanio.com" || host.endsWith(".doubanio.com")
    if (!douban) return registered?.takeIf { it.isNotEmpty() }
    val out = LinkedHashMap<String, String>()
    out["Referer"] = "https://api.douban.com/"
    out["User-Agent"] = BROWSER_UA
    registered?.forEach { (k, v) -> if (v.isNotBlank()) out[k] = v }
    return out
}

/** 规整 vod_pic 并登记请求头，返回给 CoverImage 的地址（没图 = null）。组合里用 [rememberTvBoxPic]。 */
internal fun tvboxPicUrl(raw: String?, base: String? = null): String? {
    val p = tvboxNormalizePic(raw, base)
    val url = p.url ?: return null
    TvBoxPicHeaders.register(url, p.headers)
    return url
}

@Composable
internal fun rememberTvBoxPic(raw: String?, base: String? = null): String? = remember(raw, base) { tvboxPicUrl(raw, base) }

/**
 * 没给图的条目用 TMDB 补一张（现有 TmdbClient：按名搜 → 取图）。按「片名|年|类型」缓存，查不到记 null 不重复问。
 * 没配 TMDB token / 没网 / 查不到 = null（调用方出占位）。token 经应用自己的 SecretsStore 读，不打印。
 */
object TvBoxPosters {
    private val lock = Mutex()
    private val cache = HashMap<String, String?>()
    private val busy = HashMap<String, kotlinx.coroutines.Deferred<String?>>()

    /** 同步看一眼缓存（组合里用）；没有 = null。 */
    fun peek(title: String, year: Int?, kind: String): String? = cache["$title|$year|$kind"]

    suspend fun resolve(g: AppGraph, title: String, year: Int?, kind: String): String? {
        if (title.isBlank()) return null
        val key = "$title|$year|$kind"
        val job = lock.withLock {
            if (cache.containsKey(key)) return cache[key]
            busy[key]?.let { return@withLock it }
            val scope = g.scope
            val d = scope.async { fetch(g, title, year, kind) }
            busy[key] = d
            d
        }
        val url = try {
            job.await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        lock.withLock {
            cache[key] = url
            busy.remove(key)
        }
        return url
    }

    private suspend fun fetch(g: AppGraph, title: String, year: Int?, kind: String): String? {
        val token = try {
            SecretsStore(g.deps.secure, g.deps.debug.defaultSecrets).load().tmdbToken
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            val client = tvboxTmdbClient(token)
            val hits = if (kind == "movie") client.searchMovie(title, year) else client.searchTv(title, year)
            val hit = hits.firstOrNull() ?: return null
            // 现有接口取的是 backdrops；挑无字 / 中文优先的一张补海报位
            val images = client.images(if (kind == "movie") "movie" else "tv", hit.id)
            val pick = com.gugugaga.danmaku.match.pickTmdbBackdrops(images, max = 1).firstOrNull() ?: return null
            TMDB_IMAGE_BASE + "w500" + pick.filePath
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * TVBox 海报地址：站点给了就用站点的；没给就用清洗片名（+年）查 TMDB 补（异步，缓存）。
 * 返回 null 时调用方出纸色片名占位。[raw] 已是规整后的地址。
 */
@Composable
fun rememberTvBoxPosterUrl(g: AppGraph, raw: String?, name: String, year: Int?, kind: String): String? {
    if (raw != null) return raw
    val title = tvboxCleanTitle(name).ifEmpty { name }
    var url by remember(title, year, kind) { mutableStateOf(TvBoxPosters.peek(title, year, kind)) }
    LaunchedEffect(title, year, kind) {
        url = TvBoxPosters.resolve(g, title, year, kind)
    }
    return url
}