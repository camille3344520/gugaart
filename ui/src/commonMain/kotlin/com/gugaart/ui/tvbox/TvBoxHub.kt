package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxConfigLoader
import com.gugaart.tvbox.TvBoxHttp
import com.gugaart.tvbox.TvBoxLoad
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSource
import com.gugaart.tvbox.TvBoxSources
import com.gugaart.tvbox.defaultTvBoxHttp
import com.gugaart.tvbox.runsHere
import com.gugaart.tvbox.spiderJar
import com.gugugaga.app.AppGraph
import com.gugugaga.app.platform.LocalStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/*
 * TVBox 订阅（plan-tvbox.md）：用户自己填的订阅地址，记在本机（不是密钥）。代码和安装包里**不带任何订阅**（主理人：打包不带源）。
 *
 * 「当前在用」：服务器切换里选了一个订阅 = TVBox 模式（首页 / 片库换成站点和分类）；选回 Emby 服务器 = 退出 TVBox 模式。
 * Emby 的会话不动（播放器还要它），只是界面换了一套。
 *
 * 订阅每次启动重新读（几百 KB 以内，几秒）；读到的站点只在内存里。
 */

/** 一个订阅。[pick]：多仓订阅里选中的那一仓的地址（不是多仓 = null）。 */
data class TvBoxSub(val id: String, val name: String, val url: String, val pick: String? = null) {
    /** 真正去读的地址。 */
    val configUrl: String get() = pick ?: url
}

/** 一个订阅读到哪了。 */
sealed interface TvBoxState {
    data object Loading : TvBoxState
    data class Ready(val config: TvBoxConfig) : TvBoxState
    /** 多仓：还没选用哪一仓。 */
    data class Depot(val entries: List<com.gugaart.tvbox.DepotEntry>) : TvBoxState
    data class Failed(val reason: String) : TvBoxState
}

object TvBoxHub {
    /** 页面要重新取一次内容（爬虫那边的网盘登好了：配置中心的「未扫码」、网盘站的目录都要刷新）。站点墙 / 分类按它重取。 */
    var contentTick by mutableIntStateOf(0)
        private set

    fun bumpContent() {
        contentTick++
    }

    /** 站点首页最多等多久（比爬虫首页的 60 秒多一点，让爬虫自己的超时先报出来）。 */
    const val HOME_WAIT_MS = 65_000L

    private const val KEY_SUBS = "gugaart.tvbox.subs.v1"
    private const val KEY_ACTIVE = "gugaart.tvbox.active.v1"
    private const val KEY_SITE = "gugaart.tvbox.site.v1:"
    private const val LOAD_TIMEOUT_MS = 30_000L
    /** 上次读到的订阅：原文在磁盘缓存（[BLOB_CONFIG] + 订阅地址），解码用的地址在本机存储（这个前缀 + 订阅地址）。 */
    private const val KEY_CFG_BASE = "gugaart.tvbox.cfgbase.v1:"
    private const val BLOB_CONFIG = "tvbox-config:"

    private var local: LocalStore? = null
    private var blobs: com.gugugaga.app.platform.BlobCache? = null
    private var scope: CoroutineScope? = null
    var http: TvBoxHttp = defaultTvBoxHttp()
        internal set

    var subs: List<TvBoxSub> by mutableStateOf(emptyList())
        private set

    /** 当前在用的订阅 id；null = Emby 模式。 */
    var activeId: String? by mutableStateOf(null)
        private set

    val states = mutableStateMapOf<String, TvBoxState>()

    /** 每个订阅选中的站点 key。 */
    private val sites = mutableStateMapOf<String, String>()

    private val sources = HashMap<String, TvBoxSource>()

    val active: TvBoxSub? get() = if (!com.gugaart.tvbox.TvBoxFeature.enabled) null else activeId?.let { id -> subs.firstOrNull { it.id == id } }

    /** 接上本机存储（每个壳启动时进一次；多次调用只认第一次）。 */
    private var bound = false

    fun bind(g: AppGraph) {
        if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
        if (bound) {
            // Android 重建 Activity 后，单例可能还指向已取消的旧协程，导致新增订阅永远停在加载中。
            resumeLoads(g.scope)
            return
        }
        bound = true
        TvBoxIdentities.bind(g)
        local = g.deps.local
        blobs = g.deps.blobCache
        scope = g.scope
        TvBoxHistory.bind(g.deps.local)
        val storedSubs = readSubs(g.deps.local.get(KEY_SUBS))
        if (subs.isEmpty()) subs = storedSubs
        else if (storedSubs.isNotEmpty()) subs = storedSubs + subs.filter { cur -> storedSubs.none { it.id == cur.id } }
        val preActive = activeId?.takeIf { id -> subs.any { it.id == id } }
        activeId = preActive ?: g.deps.local.get(KEY_ACTIVE)?.takeIf { id -> subs.any { it.id == id } }
        if (preActive != null) g.deps.local.set(KEY_ACTIVE, preActive)
        for (s in subs) g.deps.local.get(KEY_SITE + s.id)?.let { sites[s.id] = it }
        activeId?.let { id -> if (states[id] !is TvBoxState.Ready) load(id) }
    }

    internal fun resumeLoads(next: CoroutineScope) {
        val previous = scope ?: return
        if (previous.isActive || !next.isActive) return
        scope = next
        val interrupted = states.filterValues { it == TvBoxState.Loading }.keys
        for (id in interrupted) states.remove(id)
        activeId?.let { if (states[it] == null) load(it) }
    }

    // ---- 订阅 ----

    fun add(url: String, name: String?): TvBoxSub {
        val clean = url.trim()
        subs.firstOrNull { it.url == clean }?.let { return it }
        val sub = TvBoxSub(id = newId(), name = name?.trim()?.takeIf { it.isNotEmpty() } ?: defaultName(clean), url = clean)
        subs = subs + sub
        saveSubs()
        load(sub.id)
        return sub
    }

    fun remove(id: String) {
        subs = subs.filterNot { it.id == id }
        states.remove(id)
        sites.remove(id)
        sources.keys.removeAll { it.startsWith("$id|") }
        local?.remove(KEY_SITE + id)
        if (activeId == id) setActive(null)
        saveSubs()
    }

    fun rename(id: String, name: String) {
        subs = subs.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }
        saveSubs()
    }

    /** 多仓里选一仓。 */
    fun pickDepot(id: String, entryUrl: String) {
        subs = subs.map { if (it.id == id) it.copy(pick = entryUrl) else it }
        saveSubs()
        load(id, force = true)
    }

    /** 进 TVBox 模式（[id] = null：回 Emby）。 */
    fun setActive(id: String?) {
        if (!com.gugaart.tvbox.TvBoxFeature.enabled && id != null) return
        activeId = id
        if (id == null) local?.remove(KEY_ACTIVE) else local?.set(KEY_ACTIVE, id)
        if (id != null && states[id] !is TvBoxState.Ready) load(id)
    }

    // ---- 读订阅 ----

    fun load(id: String, force: Boolean = false) {
        val sub = subs.firstOrNull { it.id == id } ?: return
        if (!force && (states[id] is TvBoxState.Ready || states[id] == TvBoxState.Loading)) return
        val sc = scope?.takeIf { it.isActive } ?: return
        states[id] = TvBoxState.Loading
        sc.launch {
            val url = sub.configUrl
            var failed = TvBoxState.Failed("读订阅失败")
            val fresh: TvBoxLoad? = try {
                withTimeout(LOAD_TIMEOUT_MS) {
                    TvBoxConfigLoader.load(url, http) { body, base -> sc.launch { saveLoaded(url, body, base) } }
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                failed = TvBoxState.Failed("读订阅超时")
                null
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                failed = TvBoxState.Failed("订阅请求中断")
                null
            } catch (e: Exception) {
                failed = TvBoxState.Failed(failText(e))
                null
            }
            // 连不上（电视直连 GitHub 常超时，12-02 主理人的电视连试三次都读不出来）：上次读到的还在就先用，说一声
            val r = fresh ?: lastLoaded(url)?.also { TvBoxActionState.showToast("订阅地址连不上，先用上次读到的") }
            currentCoroutineContext().ensureActive()
            if (scope !== sc || subs.none { it.id == id && it.configUrl == url }) return@launch
            states[id] = when (r) {
                is TvBoxLoad.Config -> {
                    sources.keys.removeAll { it.startsWith("$id|") }
                    TvBoxState.Ready(r.config)
                }
                is TvBoxLoad.Depot -> TvBoxState.Depot(r.entries)
                null -> failed
            }
        }
    }

    private suspend fun saveLoaded(url: String, body: ByteArray, base: String) {
        val b = blobs ?: return
        try {
            b.put(BLOB_CONFIG + url, body)
            local?.set(KEY_CFG_BASE + url, base)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** 上次读到的这个订阅（地址没变）；没有 / 解不开 = null。 */
    private suspend fun lastLoaded(url: String): TvBoxLoad? {
        val base = local?.get(KEY_CFG_BASE + url) ?: return null
        val body = try {
            blobs?.get(BLOB_CONFIG + url)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        return try {
            TvBoxConfigLoader.decode(body, base)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun config(id: String?): TvBoxConfig? = (id?.let { states[it] } as? TvBoxState.Ready)?.config

    // ---- 站点 ----

    /** 这台能跑的站点（按订阅里的顺序）。 */
    fun runnable(config: TvBoxConfig): List<TvBoxSite> = config.sites.filter { it.usableHere() }

    /** 订阅自己的云盘配置和内置网盘登录独立。只在已启用爬虫且有插件时提供。 */
    fun driveAvailable(site: TvBoxSite, config: TvBoxConfig): Boolean =
        com.gugaart.tvbox.TvBoxSpiders.active && site.spiderJar(config) != null

    fun browsable(config: TvBoxConfig): List<TvBoxSite> = runnable(config).filter {
        it.kind != com.gugaart.tvbox.TvBoxSiteKind.PanSearch &&
            (it.kind != com.gugaart.tvbox.TvBoxSiteKind.MyDrive || driveAvailable(it, config))
    }

    /** 一起搜的站点：能用、且订阅标了可搜 + 允许快搜（quickSearch）；我的云盘不算（它没有搜索）。 */
    fun searchable(config: TvBoxConfig): List<TvBoxSite> = runnable(config).filter {
        it.searchable && it.quickSearch && it.kind != com.gugaart.tvbox.TvBoxSiteKind.MyDrive
    }

    /**
     * 电视 / 手机全站搜索问的站点（12-02）：[searchable] 里只留影视站——音乐、听书、直播、体育、少儿、推送、webdav、假站不问
     * （规则在 [tvboxFilmSearchSite]）。[searchable] 别的地方照旧用。
     */
    fun searchSites(config: TvBoxConfig): List<TvBoxSite> = searchable(config).filter(::tvboxFilmSearchSite)

    /**
     * 全站并发搜（FIX3；12-01 起实现在 TvBoxSearchStore.kt 的 [tvboxSearchSites]）：jar 爬虫同时最多 6 个，普通采集站最多 6 个，
     * 其余排队不开始算超时；每站 20 秒。电视 / 手机的搜索页走 [TvBoxSearchStore]（结果留着、合并同名）；这里留给电脑版和测试。
     */
    suspend fun searchAll(
        subId: String,
        config: TvBoxConfig,
        sites: List<TvBoxSite>,
        keyword: String,
        timeoutMs: Long = TVBOX_SEARCH_TIMEOUT_MS,
        onSiteResult: (siteKey: String, list: List<com.gugaart.tvbox.TvVod>?) -> Unit,
    ) {
        val withSources = sites.map { it to source(subId, config, it.key) }
        tvboxSearchSites(withSources, keyword, timeoutMs) { s, list -> onSiteResult(s.key, list) }
    }

    /** 订阅 [id] 当前的站点：选过的 → 第一个能跑的。 */
    fun site(id: String, config: TvBoxConfig): TvBoxSite? {
        val run = browsable(config)
        return sites[id]?.let { key -> run.firstOrNull { it.key == key } } ?: run.firstOrNull()
    }

    fun pickSite(id: String, key: String) {
        sites[id] = key
        local?.set(KEY_SITE + id, key)
    }

    fun source(subId: String, config: TvBoxConfig, siteKey: String): TvBoxSource? {
        val k = "$subId|$siteKey"
        sources[k]?.let { return it }
        val site = config.sites.firstOrNull { it.key == siteKey } ?: return null
        return TvBoxSources.of(site, config, http)?.also { sources[k] = it }
    }
    // ---- 内部 ----

    private fun saveSubs() {
        val arr = buildJsonArray {
            for (s in subs) add(buildJsonObject {
                put("id", s.id)
                put("name", s.name)
                put("url", s.url)
                s.pick?.let { put("pick", it) }
            })
        }
        local?.set(KEY_SUBS, arr.toString())
    }

    internal fun readSubs(raw: String?): List<TvBoxSub> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            (Json.parseToJsonElement(raw) as JsonArray).mapNotNull { e ->
                val o = e.jsonObject
                val url = o["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                TvBoxSub(
                    id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    name = o["name"]?.jsonPrimitive?.content ?: defaultName(url),
                    url = url,
                    pick = o["pick"]?.jsonPrimitive?.content,
                )
            }
        }.getOrDefault(emptyList())
    }

    private var counter = 0

    private fun newId(): String = "s" + com.gugugaga.core.currentTimeMillis().toString(36) + (counter++).toString(36)

    /** 没给名字：用地址的主机名（`www.` 去掉）。 */
    fun defaultName(url: String): String {
        val host = url.substringAfter("://", url).substringBefore('/').substringBefore('?').substringBefore(';')
        return host.removePrefix("www.").ifEmpty { "订阅" }
    }

    private fun failText(e: Exception): String {
        val m = e.message.orEmpty()
        return when {
            m.contains("timeout", true) || m.contains("timed out", true) -> "连不上订阅地址（超时）"
            m.contains("json", true) || m.contains("decode", true) -> "读不懂这个订阅"
            m.isNotEmpty() -> "读订阅失败：" + m.take(60)
            else -> "读订阅失败"
        }
    }

    /** 离屏测试：直接装一个读好了的订阅（不读本机存储、不联网）。 */
    internal fun installForTest(
        sub: TvBoxSub,
        config: TvBoxConfig,
        http: TvBoxHttp,
        active: Boolean = true,
        scope: CoroutineScope? = null,
        local: LocalStore? = null,
        blobs: com.gugugaga.app.platform.BlobCache? = null,
    ) {
        com.gugaart.tvbox.TvBoxFeature.enabled = true
        TvBoxTmdbPrompt.suppressed = true
        bound = true
        this.scope = scope
        this.local = local
        this.blobs = blobs
        this.http = http
        subs = listOf(sub)
        activeId = if (active) sub.id else null
        states[sub.id] = TvBoxState.Ready(config)
        sources.clear()
    }

    /** 测试用。 */
    internal fun reset() {
        com.gugaart.tvbox.TvBoxFeature.enabled = false
        bound = false
        http = defaultTvBoxHttp()
        local = null
        blobs = null
        scope = null
        subs = emptyList()
        activeId = null
        states.clear()
        sites.clear()
        sources.clear()
        TvBoxDetails.clear()
        TvBoxHistory.clear()
        TvBoxActionState.reset()
        TvBoxSearchStore.reset()
        TvBoxAlternatives.clear()
        TvBoxIdentities.reset()
        TvBoxTmdbPrompt.resetForTest()
        SpiderPanPrompt.reset()
        TvBoxLineHealth.reset()
    }
}

/** 这个站点在这台设备上能不能用：采集站 / T4 / 我们自己适配的；jar 爬虫 = 安卓上开了「运行订阅里的爬虫」（tvbox/TvBoxSpiders.kt）。 */
fun TvBoxSite.usableHere(): Boolean = runsHere()

/** 「运行订阅里的爬虫」开关的界面那一半。[version] = 开关的状态（变了 = 站点能不能用要重算）。 */
object TvBoxSpiderSwitch {
    val version: Boolean get() = com.gugaart.tvbox.TvBoxSpiders.enabled

    /** 站点表头右边那一句：有多少个是爬虫。 */
    fun note(sites: List<TvBoxSite>): String? {
        val n = sites.count { it.kind == com.gugaart.tvbox.TvBoxSiteKind.SpiderJar }
        return if (n == 0) null else "$n 个是爬虫"
    }

    /** 这个订阅里有爬虫、这台设备能跑爬虫：站点页上排开关。 */
    fun show(sites: List<TvBoxSite>): Boolean = com.gugaart.tvbox.TvBoxSpiders.supported && sites.any { it.kind == com.gugaart.tvbox.TvBoxSiteKind.SpiderJar || it.kind == com.gugaart.tvbox.TvBoxSiteKind.MyDrive }

}
