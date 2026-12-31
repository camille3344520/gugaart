package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxConfigLoader
import com.gugaart.tvbox.TvBoxDirect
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.concurrent.Volatile














data class TvBoxSub(val id: String, val name: String, val url: String, val pick: String? = null, val liveOnly: Boolean = false) {

    val configUrl: String get() = pick ?: url
}


sealed interface TvBoxState {
    data object Loading : TvBoxState
    data class Ready(val config: TvBoxConfig) : TvBoxState

    data class Depot(val entries: List<com.gugaart.tvbox.DepotEntry>) : TvBoxState
    data class Failed(val reason: String) : TvBoxState
}

object TvBoxHub {

    var contentTick by mutableIntStateOf(0)
        private set

    fun bumpContent() {
        contentTick++
    }


    const val HOME_WAIT_MS = 65_000L

    private const val KEY_SUBS = "gugaart.tvbox.subs.v1"
    private const val KEY_ACTIVE = "gugaart.tvbox.active.v1"
    private const val KEY_SITE = "gugaart.tvbox.site.v1:"
    private const val LOAD_TIMEOUT_MS = 30_000L


    private const val DEPOT_WAIT_MS = 10_000L


    private val RETRY_GAPS_MS = longArrayOf(1_500L, 4_000L)

    private const val KEY_CFG_BASE = "gugaart.tvbox.cfgbase.v1:"
    private const val BLOB_CONFIG = "tvbox-config:"

    private var local: LocalStore? = null
    private var blobs: com.gugugaga.app.platform.BlobCache? = null
    private var scope: CoroutineScope? = null
    var http: TvBoxHttp = defaultTvBoxHttp()
        internal set

    var subs: List<TvBoxSub> by mutableStateOf(emptyList())
        private set


    var activeId: String? by mutableStateOf(null)
        private set

    val states = mutableStateMapOf<String, TvBoxState>()


    private val sites = mutableStateMapOf<String, String>()


    @Volatile
    private var sources: Map<String, TvBoxSource> = emptyMap()


    @Volatile
    private var readFrom: Map<String, String> = emptyMap()





    @Volatile
    private var left: Map<String, Set<String>> = emptyMap()


    private val outdated = mutableStateMapOf<String, Boolean>()


    private val renewing = mutableStateMapOf<String, Boolean>()


    @Volatile
    private var reading: Map<String, Job> = emptyMap()

    val active: TvBoxSub? get() = if (!com.gugaart.tvbox.TvBoxFeature.enabled) null else activeId?.let { id -> subs.firstOrNull { it.id == id } }


    private var bound = false

    fun bind(g: AppGraph) {
        if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
        if (bound) return
        bound = true
        TvBoxIdentities.bind(g)
        local = g.deps.local
        blobs = g.deps.blobCache
        scope = g.scope
        TvBoxHistory.bind(g.deps.local)
        TvBoxFavorites.bind(g.deps.local)
        val stored = g.deps.local.get(KEY_SUBS)
        val storedSubs = readSubs(stored)
        left = readLeft(stored) + left
        if (subs.isEmpty()) subs = storedSubs
        else if (storedSubs.isNotEmpty()) subs = storedSubs + subs.filter { cur -> storedSubs.none { it.id == cur.id } }
        val preActive = activeId?.takeIf { id -> subs.any { it.id == id } }
        activeId = preActive ?: g.deps.local.get(KEY_ACTIVE)?.takeIf { id -> subs.any { it.id == id } }
        if (preActive != null) g.deps.local.set(KEY_ACTIVE, preActive)
        for (s in subs) g.deps.local.get(KEY_SITE + s.id)?.let { sites[s.id] = it }
    }


    internal val scopeJob: Job? get() = scope?.coroutineContext?.get(Job)


    internal fun resumeLoads(next: CoroutineScope) {
        val previous = scope ?: return
        if (previous.isActive || !next.isActive) return
        scope = next
        val interrupted = states.filterValues { it == TvBoxState.Loading }.keys
        for (id in interrupted) states.remove(id)
        activeId?.let { if (states[it] == null) load(it) else if (reading[it]?.isCancelled == true) read(it, next, say = false) }
    }



    fun add(url: String, name: String?): TvBoxSub {
        val clean = url.trim()
        subs.firstOrNull { it.url == clean }?.let { return it }
        val sub = TvBoxSub(id = newId(), name = name?.trim()?.takeIf { it.isNotEmpty() } ?: defaultName(clean), url = clean)
        subs = subs + sub
        saveSubs()
        activeId?.takeIf { it != sub.id }?.let { addedOver[sub.id] = it }
        load(sub.id)
        return sub
    }


    private val addedOver = HashMap<String, String>()


    internal fun noteLive(id: String, c: TvBoxConfig) {
        val only = c.sites.isEmpty() && c.lives.isNotEmpty()
        if (subs.any { it.id == id && it.liveOnly != only }) {
            subs = subs.map { if (it.id == id) it.copy(liveOnly = only) else it }
            saveSubs()
        }
        val back = addedOver.remove(id) ?: return
        if (only && activeId == id && subs.any { it.id == back && !it.liveOnly }) {
            setActive(back)
            TvBoxActionState.showToast("已加入直播")
        }
    }

    fun remove(id: String) {
        val gone = subs.firstOrNull { it.id == id }
        subs = subs.filterNot { it.id == id }
        reading[id]?.cancel()
        states.remove(id)
        sites.remove(id)
        outdated.remove(id)
        renewing.remove(id)
        sources = sources.filterKeys { !it.startsWith("$id|") }
        local?.remove(KEY_SITE + id)
        if (activeId == id) setActive(null)
        saveSubs()
        val behind = left[id].orEmpty()
        left = left - id
        if (gone != null) forgetSub(gone, behind)
        forgetTitles(id)
    }





    private fun forgetSub(gone: TvBoxSub, behind: Set<String>) {
        val listBase = gone.pick?.let { local?.get(KEY_CFG_BASE + gone.url) }
        val known = behind + gone.url + gone.configUrl
        for (u in known) if (!inUse(u)) local?.remove(KEY_CFG_BASE + u)
        scope?.launch {
            val listed = listBase?.let { (decodeStored(gone.url, it) as? TvBoxLoad.Depot)?.entries }.orEmpty().map { it.url }
            forgetStored(known + listed)
        }
    }


    private suspend fun forgetStored(urls: Collection<String>) {
        for (u in urls) {
            if (inUse(u)) continue
            local?.remove(KEY_CFG_BASE + u)
            runCatching { blobs?.remove(BLOB_CONFIG + u) }
        }
    }

    private fun inUse(url: String): Boolean = subs.any { it.url == url || it.configUrl == url }

    fun rename(id: String, name: String) {
        subs = subs.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }
        saveSubs()
        config(id)?.let { states[id] = TvBoxState.Ready((named(id, TvBoxLoad.Config(it)) as TvBoxLoad.Config).config) }
    }





    suspend fun depots(id: String): List<com.gugaart.tvbox.DepotEntry>? {
        val url = subs.firstOrNull { it.id == id }?.url ?: return null
        val fresh = try {
            withTimeoutOrNull(DEPOT_WAIT_MS) { patiently { TvBoxConfigLoader.load(url, http) { body, base -> scope?.launch { saveLoaded(url, body, base) } } } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val list = fresh ?: lastLoaded(url) ?: return null
        return (list as? TvBoxLoad.Depot)?.entries.orEmpty()
    }


    fun pickDepot(id: String, entryUrl: String) {
        val before = subs.firstOrNull { it.id == id }?.pick
        if (before != null && before != entryUrl) left = left + (id to left[id].orEmpty() + before)
        subs = subs.map { if (it.id == id) it.copy(pick = entryUrl) else it }
        saveSubs()
        load(id, force = true)
        if (before != entryUrl) forgetTitles(id)
    }


    private fun forgetTitles(id: String) {
        TvBoxDetails.forget { it.sub == id }
        TvBoxSearchStore.current?.let { if (it.subId == id) it.opened = null }
    }


    fun setActive(id: String?) {
        if (!com.gugaart.tvbox.TvBoxFeature.enabled && id != null) return
        activeId = id
        if (id == null) local?.remove(KEY_ACTIVE) else local?.set(KEY_ACTIVE, id)
        if (id != null && states[id] !is TvBoxState.Ready) load(id)
    }







    fun load(id: String, force: Boolean = false) {
        val now = states[id]
        if (!force && (now is TvBoxState.Ready || now == TvBoxState.Loading)) return
        read(id, scope?.takeIf { it.isActive } ?: return, say = true)
    }


    fun removed(id: String): Boolean = bound && subs.none { it.id == id }

    const val REMOVED = "订阅已移除"


    private fun read(id: String, sc: CoroutineScope, say: Boolean) {
        val url = subs.firstOrNull { it.id == id }?.configUrl ?: return
        val before = states[id]
        val using = (before as? TvBoxState.Ready)?.takeIf { readFrom[id] == url }
        if (using == null) states[id] = TvBoxState.Loading
        val told = say && using != null
        if (told) renewing[id] = true else renewing.remove(id)
        if (told) TvBoxActionState.showToast("正在刷新订阅")
        reading[id]?.cancel()
        reading = reading + (id to sc.launch {
            fun wanted() = scope === sc && subs.any { it.id == id && it.configUrl == url }
            var shown = using?.config
            if (using == null) lastLoaded(url)?.let { r ->
                currentCoroutineContext().ensureActive()
                if (!wanted()) return@launch
                show(id, url, r)
                shown = (r as? TvBoxLoad.Config)?.config
            }
            val stored = shown != null || states[id] is TvBoxState.Depot
            var failed = TvBoxState.Failed("订阅加载失败")
            val fresh: TvBoxLoad? = try {
                withTimeout(LOAD_TIMEOUT_MS) {
                    patiently { TvBoxConfigLoader.load(url, http) { body, base -> sc.launch { saveLoaded(url, body, base) } } }
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                failed = TvBoxState.Failed("订阅加载超时")
                null
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                failed = TvBoxState.Failed("订阅加载中断")
                null
            } catch (e: Exception) {
                failed = TvBoxState.Failed(failText(e))
                null
            }
            currentCoroutineContext().ensureActive()
            if (!wanted()) return@launch
            renewing.remove(id)
            when {

                fresh == null && stored -> {
                    outdated[id] = true
                    if (told) TvBoxActionState.showToast("订阅刷新失败，已使用缓存")
                }
                fresh == null -> states[id] = failed
                fresh is TvBoxLoad.Config && shown?.let { sameContent(it, (named(id, fresh) as TvBoxLoad.Config).config) } == true -> if (told) TvBoxActionState.showToast("订阅无更新")
                else -> {
                    show(id, url, fresh)
                    if (told) TvBoxActionState.showToast("订阅已更新")
                }
            }
            if (fresh != null) {
                outdated.remove(id)
                left[id]?.let { behind ->
                    left = left - id
                    forgetStored(behind)
                }
            }
        })
    }


    private fun show(id: String, url: String, loaded: TvBoxLoad) {
        val old = config(id)
        when (val r = named(id, loaded)) {
            is TvBoxLoad.Config -> {
                val now = r.config.sites.associateBy { it.key }
                val sameBase = old != null && sameContent(old.copy(sites = emptyList(), lives = emptyList(), notice = null, wallpaper = null), r.config.copy(sites = emptyList(), lives = emptyList(), notice = null, wallpaper = null))
                sources = sources.filter { (k, src) -> !k.startsWith("$id|") || (sameBase && now[k.removePrefix("$id|")] == src.site) }
                readFrom = readFrom + (id to url)
                states[id] = TvBoxState.Ready(r.config)
                noteLive(id, r.config)
            }
            is TvBoxLoad.Depot -> states[id] = TvBoxState.Depot(r.entries)
        }
    }


    private fun named(id: String, r: TvBoxLoad): TvBoxLoad {
        val name = subs.firstOrNull { it.id == id }?.name ?: return r
        return if (r is TvBoxLoad.Config) TvBoxLoad.Config(TvBoxDirect.named(r.config, name)) else r
    }


    private fun sameContent(a: TvBoxConfig, b: TvBoxConfig): Boolean = a.copy(sourceUrl = "") == b.copy(sourceUrl = "")


    fun stored(id: String): Boolean = subs.firstOrNull { it.id == id }?.let { local?.get(KEY_CFG_BASE + it.configUrl) } != null


    fun stale(id: String): Boolean = outdated[id] == true


    fun refreshing(id: String): Boolean = renewing[id] == true

    private suspend fun saveLoaded(url: String, body: ByteArray, base: String) {
        val b = blobs ?: return
        if (!inUse(url)) return
        try {
            b.put(BLOB_CONFIG + url, body)

            if (inUse(url)) local?.set(KEY_CFG_BASE + url, base) else b.remove(BLOB_CONFIG + url)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }


    private suspend fun lastLoaded(url: String): TvBoxLoad? {
        return decodeStored(url, local?.get(KEY_CFG_BASE + url) ?: return null)
    }

    private suspend fun decodeStored(url: String, base: String): TvBoxLoad? {
        val body = try {
            blobs?.get(BLOB_CONFIG + url)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        return try {
            TvBoxConfigLoader.decode(body, base, typed = url)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun config(id: String?): TvBoxConfig? = (id?.let { states[it] } as? TvBoxState.Ready)?.config




    fun runnable(config: TvBoxConfig): List<TvBoxSite> = config.sites.filter { it.usableHere() }


    fun driveAvailable(site: TvBoxSite, config: TvBoxConfig): Boolean =
        com.gugaart.tvbox.TvBoxSpiders.active && site.spiderJar(config) != null

    fun browsable(config: TvBoxConfig): List<TvBoxSite> = runnable(config).filter {
        it.kind != com.gugaart.tvbox.TvBoxSiteKind.PanSearch &&
            (it.kind != com.gugaart.tvbox.TvBoxSiteKind.MyDrive || driveAvailable(it, config))
    }


    fun searchable(config: TvBoxConfig): List<TvBoxSite> = runnable(config).filter {
        it.searchable && it.quickSearch && it.kind != com.gugaart.tvbox.TvBoxSiteKind.MyDrive
    }





    fun searchSites(config: TvBoxConfig): List<TvBoxSite> = searchable(config).filter(::tvboxFilmSearchSite)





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
        return TvBoxSources.of(site, config, http)?.also { sources = sources + (k to it) }
    }


    private fun saveSubs() {
        val arr = buildJsonArray {
            for (s in subs) add(buildJsonObject {
                put("id", s.id)
                put("name", s.name)
                put("url", s.url)
                s.pick?.let { put("pick", it) }
                if (s.liveOnly) put("live", true)
                left[s.id]?.let { urls -> put("left", buildJsonArray { urls.forEach { add(it) } }) }
            })
        }
        local?.set(KEY_SUBS, arr.toString())
    }


    private fun readLeft(raw: String?): Map<String, Set<String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            (Json.parseToJsonElement(raw) as JsonArray).map { it.jsonObject }.filter { "left" in it }
                .associate { o -> o.getValue("id").jsonPrimitive.content to o.getValue("left").jsonArray.map { it.jsonPrimitive.content }.toSet() }
        }.getOrDefault(emptyMap())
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
                    liveOnly = o["live"]?.jsonPrimitive?.content == "true",
                )

            }
        }.getOrDefault(emptyList())
    }

    private var counter = 0

    private fun newId(): String = "s" + com.gugugaga.core.currentTimeMillis().toString(36) + (counter++).toString(36)


    fun defaultName(url: String): String {
        val host = url.substringAfter("://", url).substringBefore('/').substringBefore('?').substringBefore(';')
        return host.removePrefix("www.").ifEmpty { "订阅" }
    }

    private val ADDRESS = Regex("https?://\\S+")





    private suspend fun <T> patiently(read: suspend () -> T): T {
        for (gap in RETRY_GAPS_MS) {
            try {
                return read()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e.message.orEmpty().startsWith("HTTP ") || failText(e) == UNREADABLE) throw e
            }
            delay(gap)
        }
        return read()
    }

    private const val UNREADABLE = "无法识别此地址。可添加订阅配置、直播列表或采集站接口"

    private fun failText(e: Exception): String {

        val m = e.message.orEmpty().replace(ADDRESS, "")
        return when {
            m.contains("timeout", true) || m.contains("timed out", true) -> "订阅地址连接超时"
            m.contains("json", true) || m.contains("decode", true) || m.contains("解析") -> UNREADABLE

            else -> "无法打开订阅地址"
        }
    }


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
        sources = emptyMap()
        readFrom = emptyMap()
        left = emptyMap()
        reading = emptyMap()
    }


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
        sources = emptyMap()
        readFrom = emptyMap()
        left = emptyMap()
        reading = emptyMap()
        outdated.clear()
        renewing.clear()
        TvBoxDetails.clear()
        TvBoxHistory.clear()
        TvBoxFavorites.clear()
        TvBoxActionState.reset()
        TvBoxSearchStore.reset()
        TvBoxAlternatives.clear()
        TvBoxIdentities.reset()
        TvBoxArtworks.resetForTest()
        TvBoxPosters.resetForTest()
        TvBoxRegions.resetForTest()
        TvBoxRegionPick.resetForTest()
        TvBoxTmdbPrompt.resetForTest()
        SpiderPanPrompt.reset()
        TvBoxLineHealth.reset()
    }
}


fun TvBoxSite.usableHere(): Boolean = runsHere()


object TvBoxSpiderSwitch {
    val version: Boolean get() = com.gugaart.tvbox.TvBoxSpiders.enabled


    fun note(sites: List<TvBoxSite>): String? {
        val n = sites.count { it.kind == com.gugaart.tvbox.TvBoxSiteKind.SpiderJar }
        return if (n == 0) null else "$n 个爬虫站点"
    }


    fun show(sites: List<TvBoxSite>): Boolean = com.gugaart.tvbox.TvBoxSpiders.supported && sites.any { it.kind == com.gugaart.tvbox.TvBoxSiteKind.SpiderJar || it.kind == com.gugaart.tvbox.TvBoxSiteKind.MyDrive }

}
