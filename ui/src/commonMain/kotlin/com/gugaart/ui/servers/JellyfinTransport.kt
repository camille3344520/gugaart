package com.gugaart.ui.servers

import com.gugaart.ui.data.ExtraStore
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.TmdbHosts
import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TransportResponse
import com.gugugaga.core.getQueryParam
import com.gugugaga.core.platformHttpClient
import com.gugugaga.core.platformTmdbHttpClient
import com.gugugaga.core.setQueryParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource













interface JellyfinHosts {
    val roots: StateFlow<Set<String>>
    fun add(root: String)
    fun remove(root: String)
}


class MemoryJellyfinHosts(initial: Set<String> = emptySet()) : JellyfinHosts {
    private val known = MutableStateFlow(initial)
    override val roots: StateFlow<Set<String>> = known.asStateFlow()
    override fun add(root: String) = known.update { it + root }
    override fun remove(root: String) = known.update { it - root }
}





class StoredJellyfinHosts(private val store: LocalStore = ExtraStore) : JellyfinHosts {
    private val known = MutableStateFlow(read())
    override val roots: StateFlow<Set<String>> = known.asStateFlow()
    override fun add(root: String) = change { it + root }
    override fun remove(root: String) = change { it - root }

    private fun read(): Set<String> = try {
        store.get(KEY)?.let { Json.decodeFromString(ListSerializer(String.serializer()), it) }.orEmpty().filterTo(LinkedHashSet(), ROOT::matches)
    } catch (_: Exception) {
        emptySet()
    }

    private fun change(to: (Set<String>) -> Set<String>) {
        val before = known.value
        known.update(to)
        if (known.value == before) return

        do {
            val now = known.value
            store.set(KEY, Json.encodeToString(ListSerializer(String.serializer()), now.filter(ROOT::matches)))
        } while (known.value != now)
    }

    companion object {
        const val KEY = "gugaart.jellyfin.hosts.v1"


        private val ROOT = Regex("^https?://[^/?#@\\s]+(/[^?#@\\s]*)?$")
    }
}

internal const val EMBY_PREFIX = "/emby"
internal const val PUBLIC_INFO = "/System/Info/Public"
private const val AUTH = "X-Emby-Authorization"


private val API_HEADS = setOf(
    "Users", "Items", "Shows", "Videos", "Audio", "System", "Sessions", "Library", "Search", "Persons", "Genres", "Studios", "Artists",
    "Years", "Tags", "OfficialRatings", "Containers", "VideoCodecs", "AudioCodecs", "Playlists", "Collections", "Movies", "Plugins",
    "Branding", "DisplayPreferences", "LiveTv", "ScheduledTasks", "SubtitleManager",
)


internal fun rootKey(address: String): String {
    val hostAt = address.indexOf("://").let { if (it < 0) return address.trimEnd('/') else it + 3 }
    val pathAt = address.indexOf('/', hostAt).let { if (it < 0) address.length else it }
    return (address.substring(0, pathAt).lowercase() + address.substring(pathAt)).trimEnd('/')
}





internal fun rootOf(url: String, known: Set<String>): String? {
    val path = rootKey(url.substringBefore('?').substringBefore('#'))
    val hit = known.filter { path.length > it.length + 1 && path.startsWith("$it/") && startsApi(path.substring(it.length + 1)) }.maxByOrNull { it.length }
    if (hit != null) return hit
    val hostAt = path.indexOf("://").let { if (it < 0) return null else it + 3 }
    val segs = path.substring(hostAt).split('/')
    val emby = (1 until segs.size - 1).lastOrNull { segs[it] == "emby" && segs[it + 1] in API_HEADS }
    val end = if (emby != null) emby + 1 else (1 until segs.size).firstOrNull { segs[it] in API_HEADS } ?: return null
    return path.substring(0, hostAt) + segs.subList(0, end).joinToString("/")
}


private fun startsApi(rest: String): Boolean {
    val segs = rest.split('/')
    if ("emby" in segs) return false
    return segs.first() in API_HEADS || segs.none { it in API_HEADS }
}

private fun Map<String, String>.header(name: String): String? = entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value


private enum class Kind {
    Jellyfin,


    Other,


    NotInfo,
}

private fun kindOf(res: TransportResponse): Kind {
    if (res.status != 200) return Kind.NotInfo
    val o = try {
        Json.parseToJsonElement(res.text) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return Kind.NotInfo
    fun text(key: String) = (o[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    if (text("Id") == null) return Kind.NotInfo
    return if (isJellyfinProduct(text("ProductName"))) Kind.Jellyfin else Kind.Other
}


fun isJellyfinProduct(product: String?): Boolean = product?.contains("jellyfin", ignoreCase = true) == true


fun defaultServerName(product: String?): String = if (isJellyfinProduct(product)) "Jellyfin 服务器" else "Emby 服务器"







class JellyfinTransport(
    private val server: Transport,
    private val info: Transport,
    private val tmdb: Transport,
    val hosts: JellyfinHosts = MemoryJellyfinHosts(),
    private val tmdbBases: List<String> = TMDB_OFFICIAL,
    private val askMs: Long = 4_000,
    private val clock: TimeSource = TimeSource.Monotonic,
) : Transport {

    private val others = MutableStateFlow<Set<String>>(emptySet())


    private val unsure = MutableStateFlow<Map<String, TimeMark>>(emptyMap())


    private val absent = MutableStateFlow<Set<String>>(emptySet())
    private val lock = Mutex()
    private val asking = HashMap<String, CompletableDeferred<Checked>>()


    private class Checked(val jellyfin: Boolean, val answer: TransportResponse? = null)

    override suspend fun execute(req: TransportRequest): TransportResponse {
        if (tmdbBases.any { req.url.startsWith(it, ignoreCase = true) }) return tmdb.execute(req)
        val signed = req.headers.header(AUTH) != null
        if (req.url.endsWith(PUBLIC_INFO)) return publicInfo(req, signed)
        if (!signed) return server.execute(req)
        val root = rootOf(req.url, hosts.roots.value) ?: return server.execute(req)
        if (root in hosts.roots.value) return askJellyfin(req, root)
        val res = server.execute(req)

        val justAsked = unsure.value[root]?.let { it.elapsedNow() < UNSURE } == true
        val refused = res.status == 401 || (res.status == 404 && root.endsWith(EMBY_PREFIX) && !justAsked)
        if (refused) return if (check(root, req.headers, twice = res.status == 401).jellyfin) askJellyfin(req, root) else res

        val hinted = res.status == 200 && !justAsked && root !in others.value && withContext(Dispatchers.Default) { looksLikeJellyfin(res.text) }
        return if (hinted && check(root, req.headers).jellyfin && oneItem(req, root)) withEmbyTypes(res) else res
    }





    private suspend fun publicInfo(req: TransportRequest, signed: Boolean): TransportResponse {
        val root = rootKey(req.url.removeSuffix(PUBLIC_INFO))
        val bare = root.removeSuffix(EMBY_PREFIX)
        if (root == bare) return info.execute(req).also { learn(root, kindOf(it)) }
        if (signed && root in hosts.roots.value) return info.execute(req.at(bare + PUBLIC_INFO)).also { learn(bare, kindOf(it)) }
        val res = info.execute(req)
        val kind = kindOf(res)
        return when {
            kind == Kind.Other -> res.also { forget(root) }
            kind == Kind.Jellyfin -> when {
                !check(root, req.headers, kind).jellyfin -> res
                signed -> res
                else -> TransportResponse(404, emptyMap(), "", req.url)
            }
            signed && res.status == 404 -> {
                val c = check(root, req.headers, kind)
                if (c.jellyfin) c.answer ?: info.execute(req.at(bare + PUBLIC_INFO)) else res
            }
            else -> res
        }
    }





    private suspend fun check(root: String, headers: Map<String, String>, prefixed: Kind? = null, twice: Boolean = false): Checked {
        while (true) {
            if (root in hosts.roots.value) return Checked(true)
            if (root in others.value) return Checked(false)
            val mine = CompletableDeferred<Checked>()
            val running = lock.withLock { asking.getOrPut(root) { mine } }
            if (running !== mine) {
                try {
                    return running.await()
                } catch (_: CancellationException) {

                    currentCoroutineContext().ensureActive()
                    continue
                }
            }
            try {
                return settle(root, headers, prefixed, twice).also { mine.complete(it) }
            } finally {
                withContext(NonCancellable) { lock.withLock { asking.remove(root) } }
                mine.cancel()
            }
        }
    }





    private suspend fun settle(root: String, headers: Map<String, String>, prefixed: Kind?, twice: Boolean): Checked {
        val bare = root.removeSuffix(EMBY_PREFIX)
        var answer = ask(bare, headers)
        if (answer == null || kindOf(answer) == Kind.NotInfo) {

            val below = if (root == bare) Kind.NotInfo else prefixed ?: ask(root, headers)?.let(::kindOf) ?: Kind.NotInfo
            if (below == Kind.Other || (below == Kind.Jellyfin && answer != null)) return Checked(false).also { others.update { it + root } }
            if (answer == null && twice) answer = ask(bare, headers)
            if (answer == null || kindOf(answer) == Kind.NotInfo) return Checked(false).also { unsure.update { it + (root to clock.markNow()) } }
        }
        val kind = kindOf(answer)
        learn(bare, kind)
        if (kind != Kind.Jellyfin) return Checked(false).also { others.update { it + root } }
        if (root != bare) {
            val below = prefixed ?: kindOf(ask(root, headers) ?: return Checked(false))
            if (below == Kind.Other) return Checked(false).also { forget(root) }
            hosts.add(root)
        }
        return Checked(true, answer)
    }


    private suspend fun ask(root: String, headers: Map<String, String>): TransportResponse? = withTimeoutOrNull(askMs) {
        try {
            info.execute(TransportRequest(root + PUBLIC_INFO, "GET", headers.filterKeys { k -> NOT_FOR_INFO.none { it.equals(k, ignoreCase = true) } }))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }?.takeIf { it.status < 500 }

    private fun learn(root: String, kind: Kind) {
        when (kind) {
            Kind.Jellyfin -> if (root !in hosts.roots.value) {
                others.update { it - root - (root + EMBY_PREFIX) }
                unsure.update { it - root - (root + EMBY_PREFIX) }
                hosts.add(root)
            }

            Kind.Other -> {
                forget(root)
                hosts.remove(root + EMBY_PREFIX)
            }
            Kind.NotInfo -> Unit
        }
    }

    private fun forget(root: String) {
        hosts.remove(root)
        others.update { it + root }
    }


    private fun forJellyfin(req: TransportRequest, root: String): TransportRequest {
        val url = root.removeSuffix(EMBY_PREFIX) + req.url.substring(root.length)
        val auth = req.headers.header(AUTH)

        val headers = if (auth == null || req.headers.header("Authorization") != null) req.headers else req.headers + ("Authorization" to "MediaBrowser " + auth.removePrefix("Emby "))
        return TransportRequest(url, req.method, headers, req.body, req.timeoutMs)
    }


    private suspend fun askJellyfin(req: TransportRequest, root: String): TransportResponse {
        val res = server.execute(forJellyfin(req, root))
        return if (res.status == 200 && oneItem(req, root)) withEmbyTypes(res) else res
    }

    private fun oneItem(req: TransportRequest, root: String): Boolean = answersOneItem(req.url.substring(root.length).substringBefore('?'))

    private suspend fun withEmbyTypes(res: TransportResponse): TransportResponse {
        val text = withContext(Dispatchers.Default) { withEmbyVideoTypes(res.text) } ?: return res
        return TransportResponse(res.status, res.headers, text, res.url, res.protocol)
    }

    private fun bareRoot(apiBase: String) = rootKey(apiBase).removeSuffix(EMBY_PREFIX)


    internal fun lacks(apiBase: String, route: String): Boolean = bareRoot(apiBase) + route in absent.value

    internal fun notFound(apiBase: String, route: String) = absent.update { it + (bareRoot(apiBase) + route) }


    private val filmAfter = MutableStateFlow<Set<String>>(emptySet())

    internal fun hasFilmAfterCredits(apiBase: String, itemId: String): Boolean = "${bareRoot(apiBase)}|$itemId" in filmAfter.value

    internal fun keepFilmAfterCredits(apiBase: String, itemId: String) = filmAfter.update { it + "${bareRoot(apiBase)}|$itemId" }

    private fun TransportRequest.at(url: String) = TransportRequest(url, method, headers, body, timeoutMs)

    companion object {

        val TMDB_OFFICIAL: List<String> = TmdbHosts.OFFICIAL.map { it.removeSuffix("3") }
        private val NOT_FOR_INFO = listOf(AUTH, "X-Emby-Token", "Content-Type")
        private val UNSURE = 60.seconds
    }
}


fun serverTransport(tmdbMirror: String? = null, hosts: JellyfinHosts = StoredJellyfinHosts()): Transport = JellyfinTransport(
    server = KtorTransport(platformHttpClient()),
    info = LaterTransport { KtorTransport(platformHttpClient()) },
    tmdb = LaterTransport { KtorTransport(platformTmdbHttpClient()) },
    hosts = hosts,
    tmdbBases = JellyfinTransport.TMDB_OFFICIAL + listOfNotNull(TmdbHosts.mirror(tmdbMirror)),
)


private class LaterTransport(make: () -> Transport) : Transport {
    private val real by lazy(make)
    override suspend fun execute(req: TransportRequest): TransportResponse = real.execute(req)
}




fun Transport?.knowsJellyfin(apiBase: String): Boolean = (this as? JellyfinTransport)?.let { rootKey(apiBase) in it.hosts.roots.value } == true

val EmbyClient.isJellyfin: Boolean get() = transport.knowsJellyfin(apiBase)


fun EmbyClient.namelessServer(): String = defaultServerName(if (isJellyfin) "Jellyfin" else null)


fun EmbyClient.jellyfinUrl(url: String): String = if (isJellyfin) jellyfinAddress(url, address.baseUrl, accessToken) else url


fun EmbyClient.jellyfinStreamHeaders(): Map<String, String> = streamHeaders().let { if (isJellyfin) it.withoutEmbyToken() else it }

internal fun Map<String, String>.withoutEmbyToken(): Map<String, String> = filterKeys { !it.equals("X-Emby-Token", ignoreCase = true) }





internal fun jellyfinAddress(url: String, base: String, token: String?): String {
    val root = rootKey(base)
    if (!rootKey(url.substringBefore('?')).startsWith("$root/")) return url
    val rest = url.substring(root.length).let { if (it.startsWith("$EMBY_PREFIX/", ignoreCase = true)) it.substring(EMBY_PREFIX.length) else it }
    val key = token?.takeIf { it.isNotEmpty() } ?: getQueryParam(url, "ApiKey") ?: getQueryParam(url, "api_key")
    return setQueryParams(root + rest, mapOf("api_key" to null, "ApiKey" to key))
}
