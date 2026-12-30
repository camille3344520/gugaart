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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource









internal data class TvBoxPic(val url: String?, val headers: Map<String, String>) {




    val fetchHeaders: Map<String, String> get() = if (headers.keys.any { it.equals("User-Agent", true) }) headers else headers + ("User-Agent" to BROWSER_UA)
}


private fun headerName(k: String): String = when (k.trim().lowercase()) {
    "ua", "user-agent", "useragent" -> "User-Agent"
    "referer", "referrer" -> "Referer"
    "cookie" -> "Cookie"
    else -> k.trim()
}


private fun resolveRelative(url: String, base: String?): String {
    if (base.isNullOrBlank()) return url
    val origin = base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/')
    return when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("/") -> origin + url
        else -> base.substringBeforeLast('/') + "/" + url
    }
}





internal fun tvboxNormalizePic(raw: String?, base: String?): TvBoxPic {
    val s = raw?.trim().orEmpty()
    if (s.isEmpty()) return TvBoxPic(null, emptyMap())
    if (s.startsWith("data:image/", true)) return TvBoxPic(s, emptyMap())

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


    internal fun registerPics(pics: Collection<TvBoxPic>) = registerAll(pics.mapNotNull { p -> p.url?.takeIf { it.startsWith("http", true) }?.let { it to p.fetchHeaders } })


    fun of(url: String): Map<String, String>? = tvboxPicHeadersFor(url, map[url])
}

private const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"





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


internal fun tvboxPicUrl(raw: String?, base: String? = null): String? {
    val p = tvboxNormalizePic(raw, base)
    val url = p.url ?: return null
    TvBoxPicHeaders.register(url, p.headers)
    return url
}

@Composable
internal fun rememberLivePic(urls: List<String>): Int {
    val images = com.gugugaga.app.ui.LocalGraph.current.images
    var at by remember(urls) { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(urls) { while (at < urls.size && images.peek(urls[at]) == null && images.load(urls[at]) == null) at++ }
    return at
}

@Composable
internal fun rememberTvBoxPic(raw: String?, base: String? = null): String? = remember(raw, base) { tvboxPicUrl(raw, base) }






object TvBoxPosters {
    private val lock = Mutex()
    private val cache = HashMap<String, Answer>()
    private val busy = HashMap<String, kotlinx.coroutines.Deferred<Answer?>>()


    private val missed = HashMap<String, TimeMark>()
    private val MISS_FOR = 3.minutes


    internal class Answer(val url: String?, val wide: String? = null, val tall: Boolean = true, val sure: Boolean = true)


    private val FAILED = Answer(null)


    private val instead = HashMap<String, String>()
    internal fun insteadOf(url: String): String? = instead[url]
    internal fun useInstead(url: String, found: String) {
        if (instead.size > 500) instead.clear()
        instead[url] = found
    }


    internal var answerForTest: (suspend (String) -> Answer?)? = null
    internal var clock: TimeSource = TimeSource.Monotonic

    internal fun resetForTest() {
        answerForTest = null
        clock = TimeSource.Monotonic
        cache.clear()
        busy.clear()
        missed.clear()
        instead.clear()
        known.clear()
        shelf = null
        saving?.cancel()
        saving = null
    }





    private const val BLOB = "tvbox-posters-1"
    private const val KNOWN_MAX = 800
    private const val KNOWN_FOR_MS = 30L * 24 * 3600 * 1000


    internal var saveAfterMs = 3_000L

    private class Known(val at: Long, val answer: Answer)

    private val known = LinkedHashMap<String, Known>()
    private var shelf: com.gugugaga.app.platform.BlobCache? = null
    private var saving: kotlinx.coroutines.Job? = null


    private fun mark(key: String): String {
        var h = -3750763034362895579L
        for (c in key) h = (h xor c.code.toLong()) * 1099511628211L
        return h.toULong().toString(36)
    }


    private suspend fun recall(g: AppGraph, key: String): Answer? {
        val blob = g.deps.blobCache ?: return null
        if (shelf !== blob) {

            val text = try {
                blob.get(BLOB)?.decodeToString()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            shelf = blob
            known.clear()

            for (line in text.orEmpty().lineSequence()) {
                val f = line.split('\t')
                if (f.size == 6) known[f[0]] = Known(f[1].toLongOrNull() ?: continue, Answer(f[4], f[5].ifEmpty { null }, tall = f[2] == "1", sure = f[3] == "1"))
            }
        }
        return known[mark(key)]?.takeIf { com.gugugaga.core.currentTimeMillis() - it.at in 0..KNOWN_FOR_MS }?.answer
    }

    private fun keep(g: AppGraph, key: String, a: Answer) {
        val blob = shelf ?: return
        if (a.url == null) return
        mark(key).let {
            known.remove(it)
            known[it] = Known(com.gugugaga.core.currentTimeMillis(), a)
        }
        while (known.size > KNOWN_MAX) known.remove(known.keys.first())
        saving?.cancel()
        saving = g.scope.launch {
            kotlinx.coroutines.delay(saveAfterMs)
            fun bit(b: Boolean) = if (b) "1" else "0"
            val text = lock.withLock { known.entries.joinToString("\n") { (m, k) -> k.answer.run { listOf(m, k.at.toString(), bit(tall), bit(sure), url.orEmpty(), wide.orEmpty()).joinToString("\t") } } }
            runCatching { blob.put(BLOB, text.encodeToByteArray()) }
        }
    }


    fun peek(title: String, year: Int?, kind: String): String? = peekBoth(title, year, kind)?.url

    internal fun peekBoth(title: String, year: Int?, kind: String): Answer? = cache["$title|$year|$kind"]

    suspend fun resolve(g: AppGraph, title: String, year: Int?, kind: String): String? = resolveBoth(g, title, year, kind)?.url

    internal suspend fun resolveBoth(g: AppGraph, title: String, year: Int?, kind: String): Answer? {
        if (title.isBlank()) return null
        val key = "$title|$year|$kind"
        val job = lock.withLock {
            cache[key]?.let { return it }
            recall(g, key)?.let {
                cache[key] = it
                return it
            }
            if (missed[key]?.hasNotPassedNow() == true) return null
            busy[key]?.let { return@withLock it }
            val scope = g.scope
            val d = scope.async { fetch(g, title, year, kind) }
            busy[key] = d
            d
        }
        val answer = job.await()
        lock.withLock {
            when {
                answer === FAILED -> missed[key] = clock.markNow() + MISS_FOR
                answer != null -> {
                    if (cache.put(key, answer) !== answer) keep(g, key, answer)
                }
            }
            busy.remove(key)
        }
        return answer?.takeIf { it !== FAILED }
    }


    private suspend fun fetch(g: AppGraph, title: String, year: Int?, kind: String): Answer? {
        answerForTest?.let { return it(title) ?: FAILED }
        val token = try {
            SecretsStore(g.deps.secure, g.deps.debug.defaultSecrets).load().tmdbToken
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            var sure = true
            val (found, id) = tvboxPictureHit(tvboxTmdbOnline(token), title, year, kind) { sure = false } ?: return Answer(null)
            val art = TvBoxArtworks.resolve(g, found, id) ?: return FAILED
            Answer(art.poster ?: art.wide?.replace("/w1280/", "/w500/"), art.wide, tall = art.poster != null, sure = sure)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            FAILED
        }
    }
}





internal suspend fun tvboxPictureHit(ask: TvBoxTmdb, title: String, year: Int?, kind: String, onGuess: () -> Unit = {}): Pair<String, Int>? {
    var near: Pair<String, Int>? = null
    for (k in listOf(kind, if (kind == "movie") "tv" else "movie")) {
        val hits = ask.search(k, title, year)
        pickTvBoxTmdbHit(title, year, hits)?.let { return k to it.id }
        if (near == null) near = hits.firstOrNull()?.let { k to it.id }
    }

    onGuess()
    return near ?: tvboxWithoutTailWord(title)?.let { tvboxPictureHit(ask, it, null, kind) }
}





@Composable
fun rememberTvBoxPosterUrl(g: AppGraph, raw: String?, name: String, year: Int?, kind: String): String? {
    if (raw != null) return raw
    return rememberTvBoxFound(g, name, year, kind)?.url
}


@Composable
internal fun rememberTvBoxFound(g: AppGraph, name: String, year: Int?, kind: String): TvBoxPosters.Answer? {
    val title = tvboxCleanTitle(name).ifEmpty { name }
    var found by remember(title, year, kind) { mutableStateOf(TvBoxPosters.peekBoth(title, year, kind)) }
    LaunchedEffect(title, year, kind) { found = TvBoxPosters.resolveBoth(g, title, year, kind) }
    return found
}






@Composable
internal fun rememberStandInPoster(url: String?, name: String, year: Int?): String? {
    if (url == null) return null
    val g = com.gugugaga.app.ui.LocalGraph.current
    var other by remember(url) { mutableStateOf(TvBoxPosters.insteadOf(url)) }
    LaunchedEffect(url) {
        if (other != null || g.images.peek(url)?.let { !it.lying() } == true) return@LaunchedEffect
        kotlinx.coroutines.delay(STAND_IN_AFTER_MS)
        val given = g.images.load(url)
        if (given != null && !given.lying()) return@LaunchedEffect
        val found = TvBoxPosters.resolveBoth(g, tvboxPosterQuery(name), year ?: tvboxTitleFacts(name).year, "tv") ?: return@LaunchedEffect
        other = found.url?.takeIf { given == null || found.tall && found.sure }?.also { TvBoxPosters.useInstead(url, it) }
    }
    return other ?: url
}

private fun androidx.compose.ui.graphics.ImageBitmap.lying() = width > height * 1.1f

private const val STAND_IN_AFTER_MS = 900L


internal suspend fun findCardPoster(g: AppGraph, url: String?, name: String): String? {
    if (url != null) return url
    val asked = tvboxPosterQuery(name)
    return TvBoxPosters.resolve(g, tvboxCleanTitle(asked).ifEmpty { asked }, tvboxTitleFacts(name).year, "tv")
}


@Composable
internal fun rememberCardPoster(url: String?, name: String, find: Boolean = true): String? = when {
    !find -> url
    url != null -> rememberStandInPoster(url, name, null)
    else -> rememberTvBoxPosterUrl(com.gugugaga.app.ui.LocalGraph.current, null, tvboxPosterQuery(name), tvboxTitleFacts(name).year, "tv")
}
