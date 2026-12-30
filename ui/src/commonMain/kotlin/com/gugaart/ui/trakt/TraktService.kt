package com.gugaart.ui.trakt

import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.privateKeys
import com.gugaart.ui.data.publicOnly
import com.gugugaga.app.AppGraph
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.PlayController
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.Transport
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.platformHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlin.math.abs
import kotlin.math.roundToInt










data class TraktPrefs(val scrobble: Boolean = true, val autoSync: Boolean = false) {
    fun encode(): String = buildJsonObject { put("scrobble", scrobble); put("autoSync", autoSync) }.toString()

    companion object {
        const val KEY = "gugaart.trakt.prefs.v1"

        fun parse(raw: String?): TraktPrefs {
            val o = GugaPrefs.parseObject(raw) ?: return TraktPrefs()
            fun b(k: String, d: Boolean) = (o[k] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: d
            return TraktPrefs(b("scrobble", true), b("autoSync", false))
        }
    }
}


fun traktIdsOf(providerIds: Map<String, String?>): JsonObject? {
    fun pid(k: String) = providerIds.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value?.trim()?.takeIf { it.isNotEmpty() }
    val out = LinkedHashMap<String, JsonElement>()
    pid("Tmdb")?.toLongOrNull()?.let { out["tmdb"] = JsonPrimitive(it) }
    pid("Tvdb")?.toLongOrNull()?.let { out["tvdb"] = JsonPrimitive(it) }
    pid("Imdb")?.takeIf { it.startsWith("tt") }?.let { out["imdb"] = JsonPrimitive(it) }
    return if (out.isEmpty()) null else JsonObject(out)
}




fun scrobbleTarget(item: BaseItemDto, series: BaseItemDto?): JsonObject? = when (item.type) {
    "Movie" -> traktIdsOf(item.providerIds)?.let { buildJsonObject { put("movie", buildJsonObject { put("ids", it) }) } }
    "Episode" -> {
        val own = traktIdsOf(item.providerIds)?.takeIf { it.containsKey("tvdb") || it.containsKey("tmdb") }
        val show = series?.let { traktIdsOf(it.providerIds) }
        val season = item.parentIndexNumber
        val number = item.indexNumber
        when {
            show != null && season != null && number != null -> buildJsonObject {
                put("show", buildJsonObject { put("ids", show) })
                put("episode", buildJsonObject { put("season", season); put("number", number) })
            }
            own != null -> buildJsonObject { put("episode", buildJsonObject { put("ids", own) }) }
            else -> null
        }
    }
    else -> null
}





fun traktHistoryBody(item: BaseItemDto, series: BaseItemDto?): JsonObject? {
    fun list(key: String, e: JsonObject) = buildJsonObject { put(key, JsonArray(listOf(e))) }
    return when (item.type) {
        "Movie" -> traktIdsOf(item.providerIds)?.let { list("movies", buildJsonObject { put("ids", it) }) }
        "Series" -> traktIdsOf(item.providerIds)?.let { list("shows", buildJsonObject { put("ids", it) }) }
        "Season" -> {
            val show = series?.let { traktIdsOf(it.providerIds) } ?: return null
            val no = item.indexNumber ?: return null
            list("shows", buildJsonObject { put("ids", show); put("seasons", JsonArray(listOf(buildJsonObject { put("number", no) }))) })
        }
        "Episode" -> {
            val show = series?.let { traktIdsOf(it.providerIds) }
            val s = item.parentIndexNumber
            val n = item.indexNumber
            if (show != null && s != null && n != null) {
                list("shows", buildJsonObject {
                    put("ids", show)
                    put("seasons", JsonArray(listOf(buildJsonObject { put("number", s); put("episodes", JsonArray(listOf(buildJsonObject { put("number", n) }))) })))
                })
            } else {
                traktIdsOf(item.providerIds)?.takeIf { it.containsKey("tvdb") || it.containsKey("tmdb") }?.let { list("episodes", buildJsonObject { put("ids", it) }) }
            }
        }
        else -> null
    }
}






suspend fun resolveScrobbleTarget(client: EmbyClient, itemId: String, dto: BaseItemDto?): JsonObject? = try {
    val o = ItemsRequestOptions(fields = listOf("ProviderIds"), enableImages = false, enableUserData = false)
    val full = dto?.takeIf { it.id == itemId && it.providerIds.isNotEmpty() } ?: client.getItem(itemId, o)
    val series = if (full.type == "Episode") full.seriesId?.let { client.getItem(it, o) } else null
    scrobbleTarget(full, series)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}





fun tvboxScrobbleTarget(item: BaseItemDto): JsonObject? =
    if (item.type == "Episode" && (item.parentIndexNumber == null || item.indexNumber == null)) null else scrobbleTarget(item, item)


fun sameScrobbleTitle(a: JsonObject, b: JsonObject): Boolean {
    fun core(o: JsonObject) = JsonObject(o.filterKeys { it != "_id" && it != "progress" })
    return core(a) == core(b)
}


fun withProgress(target: JsonObject, progress: Double): JsonObject = JsonObject(LinkedHashMap(target).also { it["progress"] = JsonPrimitive((progress.coerceIn(0.0, 100.0) * 100).roundToInt() / 100.0) })







internal suspend fun followScrobbles(
    items: Flow<Pair<String, BaseItemDto?>>,
    clock: Flow<ClockSnapshot>,
    targetOf: suspend (String, BaseItemDto) -> JsonObject?,
    send: suspend (action: String, item: BaseItemDto, target: JsonObject, progress: Double) -> Unit,
) {
    class Playing(val id: String, val item: BaseItemDto, val target: JsonObject)

    var now: Playing? = null
    var started = false

    var missed: Triple<String, BaseItemDto, Double>? = null
    val seen = HashMap<String, Double>()
    try {
        combine(items, clock) { item, c -> item to c }
            .onEach { (item, c) -> if (item.second != null && c.durationMs > 0) seen[item.first] = c.positionMs / c.durationMs * 100 }
            .conflate()
            .collect { (current, c) ->
                val (id, dto) = current
                if (dto == null || id.isEmpty()) return@collect
                val prev = now
                val asked = missed?.let { it.first == id && it.second === dto && abs(c.positionMs - it.third) < 30_000 } == true
                if (!asked && (prev == null || prev.id != id || prev.item !== dto)) {
                    val next = targetOf(id, dto)?.let { Playing(id, dto, it) }
                    missed = if (next == null) Triple(id, dto, c.positionMs) else null
                    if (prev != null && (next == null || !sameScrobbleTitle(prev.target, next.target))) {

                        if (started) send("stop", prev.item, prev.target, seen[prev.id] ?: 0.0)
                        started = false
                    }
                    now = next
                }
                val p = now ?: return@collect
                if (c.durationMs <= 0) return@collect
                if (!c.paused && !c.buffering && !started) {
                    started = true
                    send("start", p.item, p.target, seen[p.id] ?: 0.0)
                } else if (c.paused && started) {
                    started = false
                    send("pause", p.item, p.target, seen[p.id] ?: 0.0)
                }
            }
    } finally {
        now?.let { p -> withContext(NonCancellable) { send("stop", p.item, p.target, seen[p.id] ?: 0.0) } }
    }
}





internal fun traktMark(item: BaseItemDto, action: String, progress: Double, status: Int?): String? {
    val name = item.seriesName?.let { s -> s + (item.indexNumber?.let { " 第 $it 集" } ?: "") } ?: item.name.orEmpty()
    val what = when {
        status == null -> "无法连接 Trakt"
        status in 200..299 || status == 409 -> when {
            action == "start" -> "正在观看"
            action == "stop" && progress >= 80 -> "已看"
            else -> "已看 ${progress.toInt()}%"
        }
        status == 404 -> "Trakt 未收录此影片"
        status == 422 -> return null
        else -> "Trakt 同步失败（$status）"
    }
    return if (name.isEmpty()) what else "$name · $what"
}


sealed interface TraktState {

    data object Unavailable : TraktState
    data object Disconnected : TraktState

    data class Waiting(val code: TraktDeviceCode) : TraktState
    data class Connected(val user: String?) : TraktState

    data class Expired(val user: String?) : TraktState
}


object TraktService {
    private var app = TraktApp("", "")
    private var transport: Transport? = null
    private var graph: AppGraph? = null
    private val lock = Mutex()
    private var tokens: TraktTokens? = null
    private val _state = MutableStateFlow<TraktState>(TraktState.Unavailable)
    val state: StateFlow<TraktState> = _state.asStateFlow()
    private val _prefs = MutableStateFlow(TraktPrefs())
    val prefs: StateFlow<TraktPrefs> = _prefs.asStateFlow()
    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()
    private val _lastMark = MutableStateFlow<String?>(null)


    val lastMark: StateFlow<String?> = _lastMark.asStateFlow()


    fun forgetTitles() {
        _lastMark.value = null
        libraryIndex = null
    }


    fun install(clientId: String, clientSecret: String, transport: Transport? = null) {
        app = TraktApp(clientId.trim(), clientSecret.trim())
        this.transport = transport
    }

    private fun client(): TraktClient = TraktClient(transport ?: graph?.deps?.transport ?: KtorTransport(platformHttpClient()).also { transport = it }, app)


    suspend fun bind(g: AppGraph) {
        graph = g
        _prefs.value = TraktPrefs.parse(g.deps.local.get(TraktPrefs.KEY))
        if (!app.configured) {
            _state.value = TraktState.Unavailable
            return
        }
        lock.withLock {
            if (_state.value is TraktState.Waiting) return
            tokens = TraktTokens.load(g.deps.secure)
            _state.value = tokens?.let { TraktState.Connected(it.user) } ?: (_state.value as? TraktState.Expired ?: TraktState.Disconnected)
        }
    }

    fun setPrefs(local: LocalStore, p: TraktPrefs) {
        local.set(TraktPrefs.KEY, p.encode())
        _prefs.value = p
    }


    private suspend fun token(): String? = lock.withLock {
        val g = graph ?: return null
        val t = tokens ?: TraktTokens.load(g.deps.secure)?.also { tokens = it } ?: return null
        val now = currentTimeMillis()
        if (!t.needsRefresh(now)) return t.access
        val fresh = try {
            client().refresh(t, now)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return t.access
        }
        if (fresh == null) {

            expire(t.user)
            return null
        }
        tokens = fresh
        TraktTokens.save(g.deps.secure, fresh)
        fresh.access
    }



    suspend fun connect(openPage: (String) -> Unit = {}): String {
        val g = graph ?: return "未就绪"
        if (!app.configured) return "此版本不支持 Trakt"
        val code = try {
            client().deviceCode()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return "无法连接 Trakt"
        _state.value = TraktState.Waiting(code)
        openPage(code.verificationUrl)
        try {
            var interval = code.intervalSec.coerceAtLeast(1) * 1000L
            val deadline = currentTimeMillis() + code.expiresInSec * 1000L
            while (currentTimeMillis() < deadline) {
                delay(interval)
                val r = try {
                    client().poll(code, currentTimeMillis())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    TraktPoll.Pending
                }
                when (r) {
                    is TraktPoll.Done -> {
                        lock.withLock {
                            tokens = r.tokens
                            TraktTokens.save(g.deps.secure, r.tokens)
                        }
                        _state.value = TraktState.Connected(r.tokens.user)
                        return "已连接 Trakt" + (r.tokens.user?.let { "：@$it" } ?: "")
                    }
                    TraktPoll.Pending -> Unit
                    TraktPoll.SlowDown -> interval += 1000
                    is TraktPoll.Failed -> {
                        _state.value = TraktState.Disconnected
                        return r.reason
                    }
                }
            }
            _state.value = TraktState.Disconnected
            return "验证码已过期"
        } finally {
            if (_state.value is TraktState.Waiting) _state.value = tokens?.let { TraktState.Connected(it.user) } ?: TraktState.Disconnected
        }
    }


    private suspend fun expire(user: String?) {
        val g = graph ?: return
        tokens = null
        TraktTokens.save(g.deps.secure, null)
        _state.value = TraktState.Expired(user)
    }


    private suspend fun onUnauthorized() {
        val user = (state.value as? TraktState.Connected)?.user
        lock.withLock { expire(user) }
    }

    suspend fun disconnect() {
        val g = graph ?: return
        val t = lock.withLock { tokens.also { tokens = null } }
        TraktTokens.save(g.deps.secure, null)
        _state.value = if (app.configured) TraktState.Disconnected else TraktState.Unavailable
        if (t != null) client().revoke(t)
    }




    suspend fun follow(controller: PlayController, client: EmbyClient) = follow(controller) { id, item -> resolveScrobbleTarget(client, id, item) }








    suspend fun follow(controller: PlayController, targetOf: suspend (String, BaseItemDto) -> JsonObject?) {
        if (!_prefs.value.scrobble || tokens == null && graph?.deps?.secure?.let { TraktTokens.load(it) } == null) return

        val items = controller.snapshot.map { it.itemId to it.item }.distinctUntilChanged { a, b -> a.first == b.first && a.second === b.second }
        followScrobbles(items, controller.clock, targetOf, ::record)
    }


    private suspend fun record(action: String, item: BaseItemDto, target: JsonObject, progress: Double) {
        repeat(if (action == "stop") 2 else 1) { attempt ->
            if (attempt > 0) delay(2_000)
            val tk = token() ?: return
            val status = try {
                client().scrobble(tk, action, withProgress(target, progress))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (status == TraktClient.UNAUTHORIZED) return onUnauthorized()
            traktMark(item, action, progress, status)?.let { _lastMark.value = it }
            if (status != null && status < 500 && status != 429) return
        }
    }







    fun markFromEmby(client: EmbyClient, itemId: String, played: Boolean) {
        val g = graph ?: return
        if (state.value !is TraktState.Connected) return
        g.scope.launch {
            try {
                val tk = token() ?: return@launch

                if (com.gugaart.ui.data.Privacy.settledSecret(client, itemId)) return@launch
                val body = historyBody(client, itemId) ?: return@launch
                if (client().history(tk, body, remove = !played) == TraktClient.UNAUTHORIZED) onUnauthorized()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun historyBody(client: EmbyClient, itemId: String): JsonObject? {
        val o = ItemsRequestOptions(fields = listOf("ProviderIds"), enableImages = false, enableUserData = false)
        val item = client.getItem(itemId, o)
        val series = when (item.type) {
            "Episode", "Season" -> item.seriesId?.let { client.getItem(it, o) }
            else -> null
        }
        return traktHistoryBody(item, series)
    }




    suspend fun syncToEmby(client: EmbyClient): String {
        val tk = token() ?: return "未连接 Trakt"
        _syncMessage.value = "同步中…"
        val msg = try {
            val c = client()
            val movies = c.watched(tk, "movies")
            val shows = c.watched(tk, "shows")
            if (movies == null || shows == null) {
                onUnauthorized()
                "Trakt 授权已过期"
            } else {
                val n = markWatched(client, movies, shows)
                if (n == 0) "已是最新" else "已同步：在服务器标记 $n 个已看"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "同步失败"
        }
        _syncMessage.value = msg
        return msg
    }

    private suspend fun markWatched(client: EmbyClient, movies: JsonArray, shows: JsonArray): Int {
        var marked = 0
        val opts = ItemsRequestOptions(fields = listOf("ProviderIds"), enableImages = false, enableUserData = true)

        val watchedMovies = movies.mapNotNull { (it as? JsonObject)?.get("movie")?.let { m -> traktIds((m as? JsonObject)?.get("ids")) } }
        if (watchedMovies.isNotEmpty()) {
            for (m in allItems(client, "Movie", opts)) {
                if (m.userData?.played == true) continue
                val mine = idKeys(m.providerIds)
                if (watchedMovies.any { ids -> ids.any { (k, v) -> "$k:$v" in mine } }) {
                    client.setPlayed(m.id, true)
                    marked++
                }
            }
        }

        val watchedShows = shows.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val ids = traktIds((o["show"] as? JsonObject)?.get("ids"))
            val eps = HashSet<Pair<Int, Int>>()
            for (s in (o["seasons"] as? JsonArray).orEmpty()) {
                val so = s as? JsonObject ?: continue
                val season = (so["number"] as? JsonPrimitive)?.intOrNull ?: continue
                for (ep in (so["episodes"] as? JsonArray).orEmpty()) (((ep as? JsonObject)?.get("number") as? JsonPrimitive)?.intOrNull)?.let { eps += season to it }
            }
            if (ids.isEmpty() || eps.isEmpty()) null else ids to eps
        }
        if (watchedShows.isNotEmpty()) {
            for (series in allItems(client, "Series", opts)) {
                val mine = idKeys(series.providerIds)
                val eps = watchedShows.firstOrNull { (ids, _) -> ids.any { (k, v) -> "$k:$v" in mine } }?.second ?: continue
                val episodes = client.getItems(LibraryQuery(parentId = series.id, includeItemTypes = listOf("Episode"), recursive = true), opts).items
                for (ep in episodes) {
                    if (ep.userData?.played == true) continue
                    val key = (ep.parentIndexNumber ?: continue) to (ep.indexNumber ?: continue)
                    if (key in eps) {
                        client.setPlayed(ep.id, true)
                        marked++
                    }
                }
            }
        }
        return marked
    }

    private fun idKeys(p: Map<String, String?>): Set<String> = p.mapNotNull { (k, v) -> v?.trim()?.takeIf { it.isNotEmpty() }?.let { "${k.lowercase()}:$it" } }.toSet()

    private suspend fun allItems(client: EmbyClient, type: String, opts: ItemsRequestOptions): List<BaseItemDto> {
        val out = ArrayList<BaseItemDto>()
        var start = 0
        while (true) {
            val page = client.getItems(LibraryQuery(includeItemTypes = listOf(type), recursive = true, startIndex = start, limit = 500), opts)
            out += page.items
            start += page.items.size
            if (page.items.isEmpty() || start >= page.totalRecordCount) break
        }
        return out
    }



    private val _follows = MutableStateFlow<Set<String>?>(null)


    val follows: StateFlow<Set<String>?> = _follows.asStateFlow()


    suspend fun loadFollows() {
        if (state.value !is TraktState.Connected) return
        val tk = token() ?: return
        val list = try {
            client().watchlistShows(tk)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        } ?: return onUnauthorized()
        _follows.value = list.flatMap { e -> traktIds(((e as? JsonObject)?.get("show") as? JsonObject)?.get("ids")).map { (k, v) -> "$k:$v" } }.toSet()
    }


    fun isFollowing(follows: Set<String>?, providerIds: Map<String, String?>): Boolean =
        follows != null && idKeys(providerIds).any { it in follows }


    suspend fun setFollow(client: EmbyClient, seriesId: String, follow: Boolean): Boolean {
        val tk = token() ?: return false
        return try {
            val item = client.getItem(seriesId, ItemsRequestOptions(fields = listOf("ProviderIds"), enableImages = false, enableUserData = false))
            val ids = traktIdsOf(item.providerIds) ?: return false
            val status = client().watchlist(tk, buildJsonObject { put("shows", JsonArray(listOf(buildJsonObject { put("ids", ids) }))) }, remove = !follow)
            if (status == TraktClient.UNAUTHORIZED) {
                onUnauthorized()
                return false
            }
            if (status !in 200..299) return false
            val keys = idKeys(item.providerIds)
            _follows.value = (_follows.value ?: emptySet()).let { if (follow) it + keys else it - keys }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }


    private var libraryIndex: Pair<Long, Map<String, String>>? = null

    private suspend fun seriesIndex(client: EmbyClient): Map<String, String> {
        val now = currentTimeMillis()
        libraryIndex?.takeIf { now - it.first < 30 * 60_000L }?.let { return it.second }
        val map = HashMap<String, String>()
        for (s in client.publicOnly(allItems(client, "Series", ItemsRequestOptions(fields = listOf("ProviderIds"), enableImages = false, enableUserData = false)))) {
            for (k in idKeys(s.providerIds)) map.getOrPut(k) { s.id }
        }
        libraryIndex = now to map
        return map
    }




    suspend fun calendar(client: EmbyClient, nowMs: Long, utcOffsetMs: (Long) -> Long, back: Int = 1, days: Int = 14): List<CalendarDay>? {
        val tk = token() ?: return null
        val startUtcDay = (nowMs - back * 86_400_000L).floorDiv(86_400_000L)
        val arr = try {
            client().calendar(tk, isoDate(startUtcDay), back + days)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        } ?: return null.also { onUnauthorized() }

        val secret = try {
            client.privateKeys()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        val library = try {
            seriesIndex(client)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyMap()
        }
        return calendarDays(withoutShows(arr, secret), library, nowMs, utcOffsetMs)
    }
}


fun withoutShows(arr: JsonArray, secret: Set<String>): JsonArray =
    if (secret.isEmpty()) arr
    else JsonArray(arr.filterNot { e -> traktIds(((e as? JsonObject)?.get("show") as? JsonObject)?.get("ids")).any { (k, v) -> "tv/$k/${v.lowercase()}" in secret } })


data class CalendarEntry(val epochDay: Long, val time: String, val show: String, val season: Int?, val number: Int?, val title: String?, val seriesId: String?)


data class CalendarDay(val epochDay: Long, val label: String, val entries: List<CalendarEntry>)


fun isoDate(epochDay: Long): String {
    val (y, m, d) = com.gugaart.ui.components.civilFromEpochDay(epochDay)
    return "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
}


fun calendarDayLabel(day: Long, today: Long): String = when (day - today) {
    0L -> "今天"
    1L -> "明天"
    -1L -> "昨天"
    else -> {
        val (_, m, d) = com.gugaart.ui.components.civilFromEpochDay(day)
        val week = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")[(day + 3).mod(7L).toInt()]
        "$m 月 $d 日 · $week"
    }
}


fun calendarDays(arr: JsonArray, library: Map<String, String>, nowMs: Long, utcOffsetMs: (Long) -> Long): List<CalendarDay> {
    val today = (nowMs + utcOffsetMs(nowMs)).floorDiv(86_400_000L)
    val entries = arr.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val aired = com.gugaart.ui.screens.me.embyTimeMs((o["first_aired"] as? JsonPrimitive)?.contentOrNull) ?: return@mapNotNull null
        val local = aired + utcOffsetMs(aired)
        val show = o["show"] as? JsonObject
        val ep = o["episode"] as? JsonObject
        val keys = traktIds(show?.get("ids")).map { (k, v) -> "$k:$v" }
        val minutes = (local.mod(86_400_000L) / 60_000L).toInt()
        CalendarEntry(
            epochDay = local.floorDiv(86_400_000L),
            time = "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}",
            show = (show?.get("title") as? JsonPrimitive)?.contentOrNull.orEmpty(),
            season = (ep?.get("season") as? JsonPrimitive)?.intOrNull,
            number = (ep?.get("number") as? JsonPrimitive)?.intOrNull,
            title = (ep?.get("title") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() },
            seriesId = keys.firstNotNullOfOrNull { library[it] },
        )
    }.sortedWith(compareBy({ it.epochDay }, { it.time }, { it.show }))
    return entries.groupBy { it.epochDay }.map { (day, list) -> CalendarDay(day, calendarDayLabel(day, today), list) }
}
