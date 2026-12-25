package com.gugugaga.app.danmaku

import com.gugugaga.app.settings.SecretsStore
import com.gugugaga.core.KeyValueStore
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.Transport
import com.gugugaga.core.platformHttpClient
import com.gugugaga.danmaku.match.DanmakuApiClient
import com.gugugaga.danmaku.match.DanmakuCacheProbe
import com.gugugaga.danmaku.match.DanmakuMatcher
import com.gugugaga.danmaku.match.CommentStore
import com.gugugaga.danmaku.match.CommentStoreSize
import com.gugugaga.danmaku.match.KeyValueMatchCacheStore
import com.gugugaga.danmaku.match.LocalCommentCache
import com.gugugaga.danmaku.match.MatchCacheStore
import com.gugugaga.danmaku.match.MatchConfig
import com.gugugaga.danmaku.match.MatcherPort
import com.gugugaga.danmaku.match.TMDB_DEFAULT_BASE
import com.gugugaga.danmaku.match.TmdbClient
import com.gugugaga.danmaku.match.asPort
import com.gugugaga.danmaku.match.serverCacheKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock













class DanmakuService(
    private val secrets: SecretsStore,
    private val cache: KeyValueStore,

    private val transport: Lazy<Transport> = lazy { KtorTransport(platformHttpClient()) },





    private val tmdbTransport: Lazy<Transport> = transport,




    private val tmdbBaseUrl: String? = null,




    private val userAgent: String? = null,




    private val diag: (String) -> Unit = {},




    private val commentStore: CommentStore? = null,

    private val note: (String) -> Unit = {},




    internal val now: () -> Long = { com.gugugaga.core.currentTimeMillis() },
) {
    private class Memo(val key: String, val matcher: MatcherPort)

    private val lock = Mutex()
    private var memo: Memo? = null
    private var store: MatchCacheStore? = null


    internal var override: (suspend (sourcePriority: List<String>) -> MatcherPort?)? = null


    suspend fun matcher(sourcePriority: List<String>): MatcherPort? {
        override?.let { return it(sourcePriority) }
        val s = secrets.load()
        if (s.danmakuApiUrl.isEmpty()) return null
        val key = listOf(s.danmakuApiUrl, s.tmdbToken, sourcePriority.joinToString(",")).joinToString("\u0000")
        return lock.withLock {
            memo?.takeIf { it.key == key }?.matcher ?: build(s.danmakuApiUrl, s.tmdbToken, sourcePriority).also { memo = Memo(key, it) }
        }
    }

    private fun build(apiUrl: String, tmdbToken: String, sourcePriority: List<String>): MatcherPort {
        val http = transport.value
        val st = store ?: KeyValueMatchCacheStore(cache).also { store = it }
        val danmaku = DanmakuApiClient(
            baseUrl = apiUrl,
            transport = http,
            secrets = listOfNotNull(tmdbToken.takeIf { it.isNotEmpty() }),
            userAgent = userAgent,
            diag = diag,
        )
        val tmdb = tmdbToken.takeIf { it.isNotEmpty() }?.let {

            TmdbClient(tmdbHttp(), readAccessToken = it, baseUrl = tmdbBase(), userAgent = userAgent, diag = diag)
        }
        val config = if (sourcePriority.isEmpty()) MatchConfig() else MatchConfig(sourcePriority = sourcePriority)


        val localComments = commentStore?.let { LocalCommentCache(it, serverCacheKey(apiUrl), now = now) }
        return DanmakuMatcher(danmaku, tmdb, st, config, now = now, localComments = localComments, log = note).asPort()
    }


    suspend fun commentCacheSize(): CommentStoreSize? = commentStore?.size()





    suspend fun clearCommentCache(): CommentStoreSize? {
        try {
            memo?.matcher?.clearLocalComments()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {

        }
        return commentStore?.clear()
    }






    suspend fun tmdbBackdrops(kind: String, id: Int): List<com.gugugaga.danmaku.match.TmdbImage> {
        val token = tmdbToken() ?: return emptyList()
        val key = "$kind:$id"
        tmdbLock.withLock {
            resetTmdbCacheIfTokenChanged(token)
            tmdbCache[key]?.let { return it }
        }
        val fetched = try {
            TmdbClient(tmdbHttp(), readAccessToken = token, baseUrl = tmdbBase(), userAgent = userAgent, diag = diag).images(kind, id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return emptyList()
        }
        tmdbLock.withLock { tmdbCache[key] = fetched }
        return fetched
    }






    suspend fun tmdbLogos(kind: String, id: Int): List<com.gugugaga.danmaku.match.TmdbLogo>? {
        val token = tmdbToken() ?: return null
        val key = "$kind:$id"
        tmdbLock.withLock {
            resetTmdbCacheIfTokenChanged(token)
            logos[key]?.let { return it }
        }
        val fetched = try {
            TmdbClient(tmdbHttp(), readAccessToken = token, baseUrl = tmdbBase(), userAgent = userAgent, diag = diag).logos(kind, id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        tmdbLock.withLock { logos[key] = fetched }
        return fetched
    }


    private suspend fun tmdbToken(): String? = try {
        secrets.load().tmdbToken.takeIf { it.isNotEmpty() }
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }


    private fun tmdbHttp(): Transport = imageTransport ?: tmdbTransport.value


    private fun tmdbBase(): String = tmdbBaseUrl?.takeIf { it.isNotBlank() } ?: TMDB_DEFAULT_BASE


    private fun resetTmdbCacheIfTokenChanged(token: String) {
        if (tmdbToken != token) {
            tmdbToken = token
            tmdbCache.clear()
            logos.clear()
        }
    }




    internal var imageTransport: Transport? = null

    private val tmdbLock = Mutex()
    private var tmdbToken: String? = null
    private val tmdbCache = HashMap<String, List<com.gugugaga.danmaku.match.TmdbImage>>()
    private val logos = HashMap<String, List<com.gugugaga.danmaku.match.TmdbLogo>>()







    suspend fun probe(apiUrl: String): Result<DanmakuCacheProbe> {
        val url = apiUrl.trim()
        if (url.isEmpty()) return Result.failure(IllegalArgumentException("没有填写弹幕服务器地址"))
        return try {
            val client = DanmakuApiClient(baseUrl = url, transport = transport.value, timeoutMs = 15_000, retries = 0, userAgent = userAgent, diag = diag)
            client.probeConnection()
            Result.success(client.probeSharedCache())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
