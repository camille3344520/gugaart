package com.gugugaga.danmaku.match

import com.gugugaga.core.Transport
import com.gugugaga.core.encodeURIComponent
import com.gugugaga.core.jsNumberToString
import com.gugugaga.danmaku.DanmakuItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put








@Serializable
data class DanmakuAnime(
    val animeId: Long,

    val bangumiId: String,

    val title: String,

    val type: String,
    val typeDescription: String,

    val startDate: String,
    val episodeCount: Int,

    val source: String,
    val aliases: List<String>,
    val imageUrl: String? = null,
)

@Serializable
data class DanmakuEpisode(
    val episodeId: Long,

    val title: String,

    val number: String,
    val seasonId: String? = null,
    val airDate: String? = null,
)

@Serializable
data class DanmakuSeason(val id: String, val name: String, val airDate: String, val episodeCount: Int)

@Serializable
data class DanmakuBangumi(
    val animeId: Long,
    val bangumiId: String,
    val title: String,
    val type: String,
    val typeDescription: String,
    val seasons: List<DanmakuSeason>,
    val episodes: List<DanmakuEpisode>,
)

class DanmakuEpisodeSearchHit(
    val animeId: Long,
    val title: String,
    val type: String,
    val typeDescription: String,
    val episodes: List<Pair<Long, String>>,
)

class DanmakuMatchRequest(
    val fileName: String,
    val fileHash: String? = null,
    val fileSize: Long? = null,

    val videoDuration: Long? = null,
    val matchMode: String? = null,
)

class DanmakuMatchHit(
    val episodeId: Long,
    val animeId: Long,
    val animeTitle: String,
    val episodeTitle: String,
    val type: String,
    val typeDescription: String,
    val shift: Double,
)

class DanmakuMatchResult(val isMatched: Boolean, val matches: List<DanmakuMatchHit>)






enum class DanmakuCacheProbe {

    Shared,


    NotShared,


    Unknown,
}


const val DANMAKU_CACHE_PROBE_TITLE = "进击的巨人"


const val DANMAKU_CACHE_PROBE_TIMEOUT_MS = 15_000L

data class DanmakuFeatures(
    val searchAnime: Boolean = true,
    val searchEpisodes: Boolean,
    val bangumi: Boolean,
    val match: Boolean,

    val server: String = "",
)

class CommentOptions(
    val parse: ParseCommentsOptions = ParseCommentsOptions(),

    val withRelated: Boolean = true,

    val chConvert: Int = 0,
)

class CommentResult(
    val episodeId: Long,

    val count: Int,
    val items: List<DanmakuItem>,
    val merged: Int,
    val skipped: Int,

    val notFound: Boolean = false,
)










class CommentFetchPolicy(

    val maxAttempts: Int = 4,

    val maxServerErrorRetries: Int = 2,
    val backoffMs: List<Long> = listOf(2_000, 4_000, 8_000),
    val maxWaitMs: Long = MAX_RETRY_AFTER_MS,

    val timeoutMs: Long = DANMAKU_COMMENT_TIMEOUT_MS,
) {

    fun waitFor(retry: Int, retryAfterMs: Long?): Long {
        val raw = retryAfterMs ?: backoffMs.getOrElse(retry) { backoffMs.last() }
        return raw.coerceIn(0L, maxWaitMs)
    }

    companion object {
        val Default = CommentFetchPolicy()


        val SingleShot = CommentFetchPolicy(maxAttempts = 1, maxServerErrorRetries = 0)
    }
}

class DanmakuApiClient(
    baseUrl: String,
    transport: Transport,

    timeoutMs: Long = 30_000,
    retries: Int = 2,

    rateLimitBackoffMs: Long = 3000,
    maxConcurrent: Int = 4,

    secrets: List<String> = emptyList(),
    private val sleep: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },

    userAgent: String? = null,

    diag: ((String) -> Unit)? = null,
) {
    private val base: String = baseUrl.trimEnd('/')
    private val http: MatchHttp
    private var featureCache: CompletableDeferred<DanmakuFeatures>? = null
    private val featureLock = Mutex()
    private var learnedSearchEpisodes: Boolean? = null
    private var learnedMatch: Boolean? = null
    private var learnedBangumi: Boolean? = null

    init {
        val b = base
        http = MatchHttp(
            transport = transport,
            timeoutMs = timeoutMs,
            retries = retries,
            rateLimitBackoffMs = rateLimitBackoffMs,
            limiter = Limiter(maxConcurrent = maxConcurrent, sleep = sleep),
            secrets = secrets + pathSecrets(b),
            redactUrl = { u -> if (u.startsWith(b)) "<danmaku>${u.substring(b.length)}" else u },
            sleep = sleep,
            userAgent = userAgent,
            diag = diag,
        )
    }








    suspend fun probeConnection() {
        val res = http.request(
            "$base/search/anime?keyword=probe",
            RequestOptions(timeoutMs = 15_000, retries = 0, okStatuses = setOf(400, 401, 403, 404, 405, 501)),
        )
        val display = "<danmaku>/search/anime"
        if (res.status == 401 || res.status == 403) throw HttpError("HTTP ${res.status} for probe", res.status, display)
        val j = tryJson(res.text)
        if (res.status !in 200..299 || isRouteMissing(res.status, j)) throw HttpError("HTTP ${res.status} for probe", res.status, display)
        val o = j?.obj() ?: throw HttpError("Invalid JSON from probe", res.status, display)

        if (o["animes"] is JsonArray) return
        val code = o["errorCode"]?.toString()?.trim('"')
        if (code != null && code != "0") throw HttpError("danmaku server errorCode $code", res.status, display)
        if (code == null) throw HttpError("not a danmaku server", res.status, display)
    }






    suspend fun probeSharedCache(title: String = DANMAKU_CACHE_PROBE_TITLE): DanmakuCacheProbe {
        val anime = try {
            searchAnime(title).firstOrNull { it.animeId > 0 }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return DanmakuCacheProbe.Unknown
        } ?: return DanmakuCacheProbe.Unknown
        val episode = try {
            firstEpisode(anime)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            FirstEpisode.Unknown
        }
        return when (episode) {


            FirstEpisode.CacheMissing -> DanmakuCacheProbe.NotShared
            FirstEpisode.Unknown -> DanmakuCacheProbe.Unknown
            is FirstEpisode.Found -> try {
                val res = getComments(
                    episode.id,
                    CommentOptions(withRelated = false),
                    CommentFetchPolicy(maxAttempts = 1, maxServerErrorRetries = 0, timeoutMs = DANMAKU_CACHE_PROBE_TIMEOUT_MS),
                )
                if (res.notFound) DanmakuCacheProbe.NotShared else DanmakuCacheProbe.Shared
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                DanmakuCacheProbe.Unknown
            }
        }
    }


    private sealed interface FirstEpisode {
        class Found(val id: Long) : FirstEpisode


        data object CacheMissing : FirstEpisode


        data object Unknown : FirstEpisode
    }


    private suspend fun firstEpisode(anime: DanmakuAnime): FirstEpisode {
        try {
            for (hit in searchEpisodes(anime.title, "1")) {
                hit.episodes.firstOrNull { it.first > 0 }?.let { return FirstEpisode.Found(it.first) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnsupportedError) {

        } catch (_: Exception) {
            return FirstEpisode.Unknown
        }
        val bangumi = try {
            getBangumi(anime.animeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnsupportedError) {
            return FirstEpisode.Unknown
        } catch (_: Exception) {
            return FirstEpisode.Unknown
        } ?: return FirstEpisode.CacheMissing
        return bangumi.episodes.firstOrNull { it.episodeId > 0 }?.let { FirstEpisode.Found(it.episodeId) } ?: FirstEpisode.Unknown
    }


    suspend fun searchAnime(keyword: String): List<DanmakuAnime> {
        val kw = com.gugugaga.danmaku.jsTrim(keyword)
        if (kw.isEmpty()) return emptyList()
        val j = http.json("$base/search/anime?keyword=${encodeURIComponent(kw)}")
        return j.obj()?.get("animes").listOrEmpty().map(::mapAnime)
    }


    suspend fun searchEpisodes(anime: String, episode: String? = null): List<DanmakuEpisodeSearchHit> {
        if (learnedSearchEpisodes == false) throw UnsupportedError("search/episodes is not supported")
        val q = "anime=${encodeURIComponent(anime)}${if (episode != null) "&episode=${encodeURIComponent(episode)}" else ""}"
        val res = http.request("$base/search/episodes?$q", RequestOptions(okStatuses = setOf(404, 405, 501)))
        val j = tryJson(res.text)
        if (res.status != 200 || j == null) {
            if (isRouteMissing(res.status, j)) {
                learnedSearchEpisodes = false
                throw UnsupportedError("search/episodes is not supported")
            }
            throw HttpError("HTTP ${res.status} for search/episodes", res.status, "<danmaku>/search/episodes")
        }
        learnedSearchEpisodes = true
        return j.obj()?.get("animes").listOrEmpty().mapNotNull { it.obj() }.map { a ->
            DanmakuEpisodeSearchHit(
                animeId = a["animeId"].asLongId(),
                title = a["animeTitle"].stringOr(""),
                type = a["type"].stringOr(""),
                typeDescription = (a["typeDescription"].takeUnless { it.isNullish() } ?: a["type"]).stringOr(""),
                episodes = a["episodes"].listOrEmpty().mapNotNull { it.obj() }.map { e -> e["episodeId"].asLongId() to e["episodeTitle"].stringOr("") },
            )
        }
    }


    suspend fun getBangumi(id: String): DanmakuBangumi? {
        val res = http.request("$base/bangumi/${encodeURIComponent(id)}", RequestOptions(okStatuses = setOf(404)))
        val j = tryJson(res.text)
        if (res.status == 404) {
            if (isRouteMissing(res.status, j)) {
                learnedBangumi = false
                throw UnsupportedError("bangumi is not supported")
            }
            return null
        }
        val b = j.obj()?.get("bangumi").obj() ?: return null
        learnedBangumi = true
        return DanmakuBangumi(
            animeId = b["animeId"].asLongId(),
            bangumiId = (b["bangumiId"].takeUnless { it.isNullish() } ?: b["animeId"]).stringOr(""),
            title = b["animeTitle"].stringOr(""),
            type = b["type"].stringOr(""),
            typeDescription = (b["typeDescription"].takeUnless { it.isNullish() } ?: b["type"]).stringOr(""),
            seasons = b["seasons"].listOrEmpty().mapNotNull { it.obj() }.map { s ->
                DanmakuSeason(s["id"].stringOr(""), s["name"].stringOr(""), s["airDate"].stringOr(""), s["episodeCount"].asIntOr0())
            },
            episodes = b["episodes"].listOrEmpty().mapNotNull { it.obj() }.map { e ->
                DanmakuEpisode(
                    episodeId = e["episodeId"].asLongId(),
                    title = e["episodeTitle"].stringOr(""),
                    number = e["episodeNumber"].stringOr(""),
                    seasonId = if (e["seasonId"] == null) null else e["seasonId"].jsString(),
                    airDate = if (e["airDate"] == null) null else e["airDate"].jsString(),
                )
            },
        )
    }

    suspend fun getBangumi(id: Long): DanmakuBangumi? = getBangumi(id.toString())











    suspend fun getComments(
        episodeId: Long,
        opts: CommentOptions = CommentOptions(),
        policy: CommentFetchPolicy = CommentFetchPolicy.Default,
    ): CommentResult {
        val q = "withRelated=${opts.withRelated}&chConvert=${opts.chConvert}"
        val url = "$base/comment/$episodeId?$q"
        var attempt = 0
        var serverErrorRetries = 0
        while (true) {
            attempt++
            val res = try {
                http.request(url, RequestOptions(timeoutMs = policy.timeoutMs, retries = 0, okStatuses = setOf(404)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: TimeoutError) {
                throw CommentTimeoutError("comment download timed out after ${policy.timeoutMs}ms for <danmaku>/comment", "<danmaku>/comment")
            } catch (e: HttpError) {
                val wait: Long = when {
                    e.status == 429 && attempt < policy.maxAttempts -> policy.waitFor(attempt - 1, e.retryAfterMs)
                    e.status >= 500 && serverErrorRetries < policy.maxServerErrorRetries && attempt < policy.maxAttempts -> {
                        serverErrorRetries++
                        policy.waitFor(attempt - 1, e.retryAfterMs)
                    }
                    else -> null
                } ?: throw e
                sleep(wait)
                continue
            }
            if (res.status == 404) return CommentResult(episodeId, 0, emptyList(), 0, 0, notFound = true)

            return com.gugugaga.danmaku.DanmakuCompute.run(com.gugugaga.danmaku.DanmakuCompute.heavy(res.text.length, bytes = true)) { parseCommentResult(res, episodeId, opts) }
        }
    }

    private fun parseCommentResult(res: com.gugugaga.core.TransportResponse, episodeId: Long, opts: CommentOptions): CommentResult {
        val j = tryJson(res.text) ?: throw HttpError("Invalid JSON from comment", res.status, "<danmaku>/comment")
        val o = j.obj()
        val rawAll = o?.get("comments").listOrEmpty()
        val parsed = parseComments(
            raw = rawAll.map { RawComment.fromJson(it) ?: RawComment() },
            opts = ParseCommentsOptions(
                idPrefix = opts.parse.idPrefix ?: episodeId.toString(),
                stripLikeSuffix = opts.parse.stripLikeSuffix,
                dedupe = opts.parse.dedupe,
                dedupeWindowMs = opts.parse.dedupeWindowMs,
                dropEmpty = opts.parse.dropEmpty,
            ),
        )
        val count = if (o?.get("count").isNullish()) rawAll.size else o!!["count"].asIntOr0()
        return CommentResult(episodeId, count, parsed.items, parsed.merged, parsed.skipped)
    }




    suspend fun match(req: DanmakuMatchRequest): DanmakuMatchResult {
        if (learnedMatch == false) throw UnsupportedError("match is not supported")
        val body = buildJsonObject {
            put("fileName", req.fileName)
            put("fileHash", req.fileHash ?: "00000000000000000000000000000000")
            put("fileSize", req.fileSize ?: 0L)
            put("videoDuration", req.videoDuration ?: 0L)
            put("matchMode", req.matchMode ?: "fileNameOnly")
        }
        val res = http.request(
            "$base/match",
            RequestOptions(
                method = "POST",
                headers = mapOf("content-type" to "application/json", "accept" to "application/json"),
                body = body.toString(),
                okStatuses = setOf(400, 404, 405, 501),
            ),
        )
        val j = tryJson(res.text)
        if (res.status != 200 || j == null) {
            if (res.status == 404 || res.status == 405 || res.status == 501) {
                if (isRouteMissing(res.status, j) || res.status != 404) {
                    learnedMatch = false
                    throw UnsupportedError("match is not supported")
                }
            }
            throw HttpError("HTTP ${res.status} for match", res.status, "<danmaku>/match", http.scrub(res.text).take(200))
        }
        learnedMatch = true
        val o = j.obj()
        val matches = o?.get("matches").listOrEmpty().mapNotNull { it.obj() }.map { m ->
            DanmakuMatchHit(
                episodeId = m["episodeId"].asLongId(),
                animeId = m["animeId"].asLongId(),
                animeTitle = m["animeTitle"].stringOr(""),
                episodeTitle = m["episodeTitle"].stringOr(""),
                type = m["type"].stringOr(""),
                typeDescription = (m["typeDescription"].takeUnless { it.isNullish() } ?: m["type"]).stringOr(""),
                shift = if (m["shift"].isNullish()) 0.0 else m["shift"].jsNumber(),
            )
        }
        return DanmakuMatchResult(truthy(o?.get("isMatched")) && matches.isNotEmpty(), matches)
    }




    suspend fun features(): DanmakuFeatures {
        val mine = CompletableDeferred<DanmakuFeatures>()
        val running = featureLock.withLock { featureCache ?: run { featureCache = mine; null } }
        if (running != null) return running.await()
        try {
            val f = probe()
            mine.complete(f)
            return f
        } catch (e: Throwable) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { featureLock.withLock { if (featureCache === mine) featureCache = null } }
            mine.completeExceptionally(e)
            throw e
        }
    }

    private suspend fun probe(): DanmakuFeatures = coroutineScope {
        suspend fun check(path: String, method: String? = null, body: String? = null): Boolean {
            try {
                val res = http.request(
                    base + path,
                    RequestOptions(
                        method = method ?: "GET",
                        body = body,
                        headers = if (body != null) mapOf("content-type" to "application/json") else emptyMap(),
                        okStatuses = setOf(400, 404, 405, 422, 501),
                        retries = 0,
                        timeoutMs = 15_000,
                    ),
                )
                return !isRouteMissing(res.status, tryJson(res.text))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return false
            }
        }

        val probeBody = buildJsonObject {
            put("fileName", "probe.mkv")
            put("fileHash", "0".repeat(32))
            put("fileSize", 0)
            put("videoDuration", 0)
            put("matchMode", "fileNameOnly")
        }.toString()
        val a = async { check("/search/episodes?anime=probe") }
        val b = async { check("/bangumi/0") }
        val c = async { check("/match", "POST", probeBody) }
        DanmakuFeatures(searchAnime = true, searchEpisodes = a.await(), bangumi = b.await(), match = c.await(), server = "")
    }
}

private fun truthy(el: JsonElement?): Boolean = when {
    el == null || el is JsonNull -> false
    el is JsonPrimitive -> if (el.isString) el.content.isNotEmpty() else if (el.content == "true") true else if (el.content == "false") false else (el.content.toDoubleOrNull() ?: 0.0).let { it != 0.0 && !it.isNaN() }
    else -> true
}

private val FROM_TAIL = Regex("(?<![A-Za-z0-9_])from${com.gugugaga.danmaku.S}+([A-Za-z0-9_.-]+)${com.gugugaga.danmaku.S}*\\z")

private fun mapAnime(a: JsonElement): DanmakuAnime {
    val r = a.obj() ?: JsonObject(emptyMap())
    val title = r["animeTitle"].stringOr("")
    val aliases = r["aliases"].arr()?.map { it.jsString() } ?: emptyList()
    val fromMatch = FROM_TAIL.find(title)
    return DanmakuAnime(
        animeId = r["animeId"].asLongId(),
        bangumiId = (r["bangumiId"].takeUnless { it.isNullish() } ?: r["animeId"]).stringOr(""),
        title = title,
        type = r["type"].stringOr(""),
        typeDescription = (r["typeDescription"].takeUnless { it.isNullish() } ?: r["type"]).stringOr(""),
        startDate = r["startDate"].stringOr(""),
        episodeCount = r["episodeCount"].asIntOr0(),
        source = (r["source"].takeUnless { it.isNullish() })?.jsString() ?: fromMatch?.groupValues?.get(1) ?: "",
        aliases = aliases,
        imageUrl = if (r["imageUrl"] == null) null else r["imageUrl"].jsString(),
    )
}

private fun tryJson(text: String): JsonElement? = try {
    Json.parseToJsonElement(text)
} catch (_: Exception) {
    null
}





internal fun isRouteMissing(status: Int, body: JsonElement?): Boolean {
    if (status != 404 && status != 405 && status != 501) return false
    if (body == null || body is JsonNull) return true
    val o = body.obj() ?: return true
    return o["errorCode"] == null && o["success"] == null
}


internal fun pathSecrets(baseUrl: String): List<String> {
    val schemeEnd = baseUrl.indexOf("://")
    if (schemeEnd <= 0) return emptyList()
    val rest = baseUrl.substring(schemeEnd + 3)
    val authorityEnd = rest.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    val out = ArrayList<String>()
    val pathPart = if (authorityEnd < rest.length && rest[authorityEnd] == '/') rest.substring(authorityEnd).substringBefore('?').substringBefore('#') else ""
    for (s in pathPart.split('/')) {
        if (s.isEmpty()) continue
        if (s != "api" && !Regex("^v\\d+\\z", RegexOption.IGNORE_CASE).matches(s)) out.add(s)
    }
    val at = authority.lastIndexOf('@')
    if (at >= 0) {
        val userinfo = authority.substring(0, at)
        val user = userinfo.substringBefore(':')
        val pass = if (userinfo.contains(':')) userinfo.substringAfter(':') else ""
        if (user.isNotEmpty()) out.add(user)
        if (pass.isNotEmpty()) out.add(pass)
    }
    return out
}
