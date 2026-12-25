package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.JS_WS
import com.gugugaga.danmaku.currentTimeMillis
import com.gugugaga.danmaku.jsToFixed
import com.gugugaga.danmaku.num
import com.gugugaga.danmaku.pad2
import com.gugugaga.danmaku.sgn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlin.math.max
import kotlin.math.min








enum class Refresh {
    None,

    Episodes,

    All,
}

class MatchRunOptions(

    val trustProviderIdsForEpisodes: Boolean = false,

    val ignoreBinding: Boolean = false,
    val refresh: Refresh = Refresh.None,
)

private class ResolvedWork(
    val members: List<Member>,
    val clusters: List<Cluster>,
    val status: MatchStatus,
    val viable: List<Cluster>,
    val lead: Double,
    val searched: List<Pair<String, Int>>,

    val searchedNow: Boolean,
)

@Serializable
private class PickedId(val id: Int, val confident: Boolean)

@Serializable
private class EpName(val n: Int, val name: String)

private const val TITLE_KEY_LEN = 40


const val DANMAKU_RESEARCH_LOG = "弹幕：缓存的匹配取不到弹幕，已重新搜索"


const val DANMAKU_OTHER_ENTRY_LOG = "弹幕：首选条目这一集没有弹幕，已换用同一作品的另一个条目"


internal const val EMPTY_FALLBACK_TRIES = 2


class LoadedComments(
    val result: MatchResult,
    val comments: CommentResult?,

    val reSearched: Boolean = false,
)


internal const val DANMAKU_RESEARCH_RETRY_MS = 1200L






class ReSearchedDownloadError(val result: MatchResult, cause: Throwable) : Exception(cause.message, cause)

private val EXPLAIN_WHY = Regex("内部包含|不符|相差|无关|小于|少于|标记|副标题|续作|近似")
private val RE_FROM_TAIL = Regex("(?<![A-Za-z0-9_])from[$JS_WS]+([^$JS_WS]+)\\z")

class DanmakuMatcher(
    private val danmaku: DanmakuApiClient,

    private val tmdb: TmdbClient? = null,

    cache: MatchCacheStore = MemoryCacheStore(),
    val config: MatchConfig = DEFAULT_MATCH_CONFIG,
    now: () -> Long = ::currentTimeMillis,





    private val localComments: LocalCommentCache? = null,

    private val log: (String) -> Unit = {},
) {
    val store: MatchCacheStore = cache
    private val cache = TtlCache(store, now)
    private val clock = now



    private val commentCache = HashMap<Long, CommentResult>()
    private val commentCacheLock = Mutex()



    suspend fun match(input: MatchInput, run: MatchRunOptions = MatchRunOptions()): MatchResult {
        val explain = ArrayList<String>()
        val target = buildTarget(input)
        val ids = seriesIds(input, run.trustProviderIdsForEpisodes)
        val identity = resolveIdentity(input, target, ids, run, explain)
        val bindingKey = bindingKeyFor(input, target, identity, ids)
        val idSummary = summarizeIdentity(identity)


        if (!run.ignoreBinding) {
            val binding = findBinding(input, target, identity, ids)
            if (binding != null) {
                val bound = resolveBinding(binding, identity, target, run, explain)
                return MatchResult(
                    status = bound.status,
                    best = bound.best,
                    candidates = bound.candidates,
                    rejected = emptyList(),
                    episode = bound.episode,
                    explain = bound.explain,
                    identity = idSummary,
                    fromBinding = true,
                    bindingKey = bindingKey,

                    fromCache = true,
                )
            }
        }


        val noneKey = "none:$bindingKey"
        if (run.refresh == Refresh.None) {
            val cachedNone = cache.get(noneKey, ListSerializer(String.serializer()))
            if (cachedNone != null) {
                return MatchResult(
                    status = MatchStatus.None,
                    candidates = emptyList(),
                    rejected = emptyList(),
                    explain = explain + cachedNone.value + "（负缓存命中：近期已确认无匹配，稍后重试或设置 refresh）",
                    identity = idSummary,
                    bindingKey = bindingKey,
                )
            }
        }


        val work = resolveWork(identity, target, run, explain)
        var clusters = work.clusters
        var decision = Decision(work.status, work.viable, work.lead)


        val validationLines = ArrayList<String>()
        if (decision.status == MatchStatus.Ambiguous && config.validate && decision.viable.isNotEmpty()) {
            val changed = validateTop(decision.viable, identity, target, run, validationLines)
            if (changed) {
                clusters = clusterMembers(work.members, config)
                decision = decide(clusters, config)
                validationLines.add(
                    "校验后重新判定：${when (decision.status) { MatchStatus.Matched -> "已唯一确定"; MatchStatus.Ambiguous -> "仍有歧义"; MatchStatus.None -> "无匹配" }}（领先 ${jsToFixed(decision.lead, 1)} 分）",
                )
            }
        }

        var status = decision.status
        val viable = decision.viable
        val candidates = ArrayList(viable.map { it.members[0].c })
        val rejected = collectRejected(viable, clusters)
        explainScoring(explain, candidates, rejected, work, status, decision.lead)
        explain.addAll(validationLines)


        var episode: MatchEpisode? = null
        if (status == MatchStatus.None && config.useServerMatch) {
            val fb = serverMatchFallback(input, identity, target, run, explain)
            if (fb != null) {
                candidates.add(fb.first)
                episode = fb.second
                status = MatchStatus.Ambiguous
            }
        }

        val best = candidates.firstOrNull()
        if (status == MatchStatus.Matched && viable.isNotEmpty()) {
            val mapped = mapInCluster(viable[0], identity, target, run, explain)
            episode = mapped?.episode
            if (episode == null) explain.add("已选定作品，但未能在其分集表中定位目标集。")
        } else if (status == MatchStatus.Ambiguous) {
            explain.add("存在歧义：请从前 ${min(config.topChoices, candidates.size)} 个候选中选择，选择后调用 bind() 记忆（以后整季免选）。")
        } else {
            explain.add("没有任何候选达到最低分，未匹配。")
            cache.set(noneKey, ArrayList(explain), ListSerializer(String.serializer()), config.ttl.noneMs)
        }

        return MatchResult(
            status, best, candidates, rejected, episode, explain, idSummary, false, bindingKey, decision.lead,

            fromCache = !work.searchedNow,
        )
    }





    suspend fun bind(result: MatchResult, candidate: MatchCandidate, by: String = "user"): MatchBinding = bind(result.bindingKey, candidate, by)

    suspend fun bind(bindingKey: String, candidate: MatchCandidate, by: String = "user"): MatchBinding {
        val binding = bindingFromCandidate(candidate, by, clock())
        bindMatch(store, bindingKey, binding)
        return binding
    }


    suspend fun bindAnime(bindingKey: String, anime: DanmakuAnime): MatchBinding {
        val member = FamilyMember(anime.animeId, anime.bangumiId, anime.title, anime.source, null, anime.episodeCount)
        val binding = MatchBinding(anime.animeId, anime.bangumiId, anime.title, anime.source, listOf(member), "user", clock())
        bindMatch(store, bindingKey, binding)
        return binding
    }


    suspend fun unbind(bindingKey: String) {
        removeBinding(store, bindingKey)
    }

    suspend fun getBinding(bindingKey: String): MatchBinding? = getBinding(store, bindingKey)


    suspend fun getComments(episode: MatchEpisode, opts: CommentOptions = CommentOptions()): CommentResult =
        fetchComments(episode.episodeId, opts, CommentFetchPolicy.Default)


    suspend fun searchAnime(keyword: String): List<DanmakuAnime> = danmaku.searchAnime(keyword)


















    suspend fun loadComments(
        input: MatchInput,
        opts: CommentOptions = CommentOptions(),
        run: MatchRunOptions = MatchRunOptions(),
        result: MatchResult? = null,

        localKey: String? = null,

        reSearch: Boolean = true,
    ): LoadedComments {
        var r = result ?: match(input, run)




        val mayResearch = reSearch


        if (r.episode == null) {
            if (!r.fromCache) return LoadedComments(r, null)
            if (!mayResearch) return LoadedComments(r, notFound())
            if (r.status == MatchStatus.Matched) log(DANMAKU_RESEARCH_LOG)
            val again = research(r, input, run) ?: return LoadedComments(r, notFound())
            val ep = again.episode ?: return LoadedComments(again, notFound())
            return download(again, ep, input, opts, run, localKey, mayResearch = false, alreadyResearched = true)
        }



        if (localKey != null) localEntry(localKey, r)?.let { return LoadedComments(r, it) }
        return download(r, r.episode!!, input, opts, run, localKey, mayResearch, alreadyResearched = !mayResearch)
    }





    private suspend fun download(
        r0: MatchResult,
        ep: MatchEpisode,
        input: MatchInput,
        opts: CommentOptions,
        run: MatchRunOptions,
        localKey: String?,
        mayResearch: Boolean,
        alreadyResearched: Boolean,
    ): LoadedComments {
        var r = r0
        var episode = ep
        var asked = alreadyResearched
        var comments = try {
            fetchComments(episode.episodeId, opts, CommentFetchPolicy.Default)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isUpstreamUnavailable(e)) throw e
            val alt = nextSourceEpisode(input, r, run) ?: throw DanmakuUnavailableError()
            val altComments = try {
                fetchComments(alt.episodeId, opts, CommentFetchPolicy.SingleShot)
            } catch (e2: CancellationException) {
                throw e2
            } catch (e2: Exception) {
                throw DanmakuUnavailableError()
            }
            if (altComments.notFound) throw DanmakuUnavailableError()
            rememberComments(r.copy(episode = alt), alt, altComments, localKey)
            return LoadedComments(r.copy(episode = alt), altComments, asked)
        }
        if (comments.items.isNotEmpty()) {
            rememberComments(r, episode, comments, localKey)
            return LoadedComments(r, comments, asked)
        }



        if (!comments.notFound && !r.fromCache) return emptyOrOtherEntry(r, comments, input, opts, run, localKey, asked)
        if (!mayResearch) {
            return if (comments.notFound) LoadedComments(r, comments, true) else emptyOrOtherEntry(r, comments, input, opts, run, localKey, true)
        }
        if (r.fromCache) log(DANMAKU_RESEARCH_LOG)
        val again = research(r, input, run) ?: return LoadedComments(r, notFound(), true)
        val ep2 = again.episode ?: return LoadedComments(again, notFound(), true)
        r = again
        episode = ep2



        comments = try {
            fetchWithQuietRetry(episode.episodeId, opts)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isTransient(e)) throw ReSearchedDownloadError(again, e)
            throw e
        }
        rememberComments(r, episode, comments, localKey)
        if (!comments.notFound && comments.items.isEmpty()) return emptyOrOtherEntry(r, comments, input, opts, run, localKey, true)
        return LoadedComments(r, comments, true)
    }


    private fun notFound(): CommentResult = CommentResult(0, 0, emptyList(), 0, 0, notFound = true)


    private suspend fun emptyOrOtherEntry(
        r: MatchResult,
        empty: CommentResult,
        input: MatchInput,
        opts: CommentOptions,
        run: MatchRunOptions,
        localKey: String?,
        reSearched: Boolean,
    ): LoadedComments {
        val other = otherEntryWithComments(input, r, opts, run, localKey) ?: return LoadedComments(r, empty, reSearched)
        return LoadedComments(other.first, other.second, reSearched)
    }











    private suspend fun otherEntryWithComments(
        input: MatchInput,
        r: MatchResult,
        opts: CommentOptions,
        run: MatchRunOptions,
        localKey: String?,
    ): Pair<MatchResult, CommentResult>? {
        val primary = r.episode ?: return null
        val best = r.best ?: return null
        val family = best.family
        val others = family.filter { it.animeId != primary.animeId }
        if (others.isEmpty()) return null
        val target = buildTarget(input)
        val identity = resolveIdentity(input, target, seriesIds(input, run.trustProviderIdsForEpisodes), run, ArrayList())
        val season = identity.seasonEpisodeCount?.takeIf { it > 0 && target.kind == "tv" }
        val allSeasons = identity.seasons.sumOf { it.episodeCount }
        val tooLong = season?.let { e -> max(e * 1.6 + 1, allSeasons * 1.3 + 1) }
        val members = family.map { fm ->
            scoreAnime(DanmakuAnime(fm.animeId, fm.bangumiId, fm.title, "", "", "", fm.episodeCount, fm.source, emptyList()), identity, target, config)
        }
        val cluster = Cluster("empty-fallback", members, members.first().c.score)
        var tries = 0
        for (fm in others) {
            if (tries >= EMPTY_FALLBACK_TRIES) break
            if (tooLong != null && fm.episodeCount > tooLong) continue
            val member = members.firstOrNull { it.c.animeId == fm.animeId } ?: continue
            val episode = try {
                mapOneMember(cluster, member, { MapContext(identity, target) }, run)?.episode
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: continue
            if (episode.episodeId == primary.episodeId) continue
            tries++
            val comments = try {
                fetchComments(episode.episodeId, opts, CommentFetchPolicy.SingleShot)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue
            }
            if (comments.notFound || comments.items.isEmpty()) continue
            val c = member.c
            c.family = listOf(fm) + family.filter { it.animeId != fm.animeId }
            c.sameWork = family.map { it.animeId }.filter { it != fm.animeId }
            val candidates = if (r.candidates.firstOrNull()?.animeId == best.animeId) listOf(c) + r.candidates.drop(1) else r.candidates
            val alt = r.copy(best = c, candidates = candidates, episode = episode)
            rememberComments(alt, episode, comments, localKey)
            log(DANMAKU_OTHER_ENTRY_LOG)
            return alt to comments
        }
        return null
    }















    private suspend fun research(previous: MatchResult, input: MatchInput, run: MatchRunOptions): MatchResult? {
        val bindingKey = previous.bindingKey
        val binding = if (run.ignoreBinding) null else getBinding(store, bindingKey)
        if (binding == null) {
            return match(input, MatchRunOptions(run.trustProviderIdsForEpisodes, ignoreBinding = false, Refresh.All))
        }


        val keyword = parseCandidateTitle(binding.title).spaced.ifEmpty { binding.title }
        val hits = try {
            danmaku.searchAnime(keyword)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        fun find(title: String, source: String): DanmakuAnime? =
            hits.firstOrNull { sameWorkAs(title, source, it.title, it.source) }
        val primary = find(binding.title, binding.source) ?: return null
        val family = ArrayList<FamilyMember>(binding.members.size)
        for ((i, m) in binding.members.withIndex()) {
            if (i == 0) {
                family.add(FamilyMember(primary.animeId, primary.bangumiId, m.title, m.source, m.part, primary.episodeCount))
                continue
            }

            val hit = find(m.title, m.source) ?: continue
            family.add(FamilyMember(hit.animeId, hit.bangumiId, m.title, m.source, m.part, hit.episodeCount))
        }
        bindMatch(store, bindingKey, MatchBinding(primary.animeId, primary.bangumiId, binding.title, binding.source, family, binding.by, binding.createdAt))
        return match(input, MatchRunOptions(run.trustProviderIdsForEpisodes))
    }


    private fun sameWork(binding: MatchBinding, rawTitle: String, source: String): Boolean =
        sameWorkAs(binding.title, binding.source, rawTitle, source)



    private suspend fun fetchWithQuietRetry(episodeId: Long, opts: CommentOptions): CommentResult = try {
        fetchComments(episodeId, opts, CommentFetchPolicy.Default)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (!isTransient(e)) throw e
        delay(DANMAKU_RESEARCH_RETRY_MS)
        fetchComments(episodeId, opts, CommentFetchPolicy.Default)
    }






    suspend fun cachedEpisode(localKey: String): CachedEpisodeComments? {
        val cache = localComments ?: return null
        val entry = cache.get(localKey) ?: return null
        if (entry.count == 0) return null
        val current = entry.bindingKey?.let { getBinding(store, it) }
        if ((current?.createdAt ?: -1L) != (entry.bindingAt ?: -1L)) return null


        if (current != null && entry.workTitle != null && !sameWork(current, entry.workTitle, entry.source.orEmpty())) return null
        return entry
    }


    suspend fun clearLocalComments() {
        commentCacheLock.withLock { commentCache.clear() }
    }


    private suspend fun localEntry(localKey: String, r: MatchResult): CommentResult? {
        val entry = cachedEpisode(localKey) ?: return null
        val episodeId = r.episode?.episodeId ?: entry.episodeId ?: 0L
        val result = CommentResult(episodeId, entry.count, entry.items, 0, 0)
        commentCacheLock.withLock { commentCache[episodeId] = result }
        return result
    }


    private suspend fun rememberComments(r: MatchResult, ep: MatchEpisode, comments: CommentResult, localKey: String?) {
        if (comments.notFound || comments.items.isEmpty()) return
        val cache = localComments ?: return
        val key = localKey?.takeIf { it.isNotEmpty() } ?: return
        val binding = try {
            getBinding(store, r.bindingKey)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        try {
            cache.put(
                key,
                CachedEpisodeComments(
                    title = matchedTitleOf(r),
                    episode = matchedEpisodeOf(r),
                    source = r.best?.source,
                    fromBinding = r.fromBinding,
                    items = comments.items,
                    at = clock(),
                    bindingAt = binding?.createdAt,
                    workTitle = r.best?.title,
                    animeId = ep.animeId,
                    episodeId = ep.episodeId,
                    bindingKey = r.bindingKey,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }


    private suspend fun fetchComments(episodeId: Long, opts: CommentOptions, policy: CommentFetchPolicy): CommentResult {
        commentCacheLock.withLock { commentCache[episodeId] }?.let { return it }
        val fetched = danmaku.getComments(episodeId, opts, policy)
        if (!fetched.notFound) commentCacheLock.withLock { commentCache[episodeId] = fetched }
        return fetched
    }


    private fun isUpstreamUnavailable(e: Throwable): Boolean =
        e is HttpError && (e.status == 429 || e.status >= 500)






    private suspend fun nextSourceEpisode(input: MatchInput, r: MatchResult, run: MatchRunOptions): MatchEpisode? {
        val primary = r.episode ?: return null
        val best = r.best ?: return null
        val family = best.family.ifEmpty {
            listOf(FamilyMember(best.animeId, best.bangumiId, best.title, best.source, best.part, best.episodeCount))
        }
        val others = family.filter { it.animeId != primary.animeId }
        if (others.isEmpty()) return null
        val target = buildTarget(input)
        val identity = resolveIdentity(input, target, seriesIds(input, run.trustProviderIdsForEpisodes), run, ArrayList())
        val members = family.map { fm ->
            scoreAnime(
                DanmakuAnime(fm.animeId, fm.bangumiId, fm.title, "", "", "", fm.episodeCount, fm.source, emptyList()),
                identity,
                target,
                config,
            )
        }
        val cluster = Cluster("comment-fallback", members, members.first().c.score)
        for (fm in others) {
            val member = members.firstOrNull { it.c.animeId == fm.animeId } ?: continue
            val outcome = try {
                mapOneMember(cluster, member, { MapContext(identity, target) }, run)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: continue
            val episode = outcome.episode ?: continue
            if (episode.episodeId != primary.episodeId) return episode
        }
        return null
    }



    private suspend fun resolveIdentity(input: MatchInput, target: Target, ids: SeriesIds, run: MatchRunOptions, explain: MutableList<String>): Identity {
        val tmdb = this.tmdb
        if (tmdb == null) {
            explain.add("身份：未配置 TMDB，退回 Emby 元数据（标题/年份/类型）。")
            return identityFromEmby(input, target)
        }
        val kind = target.kind
        var tmdbId = ids.tmdb
        var via = "tmdb"
        var idNote = if (tmdbId != null) "身份：使用条目自带 TMDB ID $tmdbId" else ""
        try {
            if (tmdbId == null && (ids.imdb != null || ids.tvdb != null)) {
                val found = cache.getOrCompute(
                    "tmdb-ext:$kind:${ids.imdb ?: ""}:${ids.tvdb ?: ""}",
                    Int.serializer().nullable,
                    {
                        val r = if (ids.imdb != null) tmdb.findByExternalId(ids.imdb, "imdb_id") else tmdb.findByExternalId(ids.tvdb.toString(), "tvdb_id")
                        (if (kind == "movie") r.second else r.first).firstOrNull()?.id
                    },
                    { config.ttl.identityMs },
                )
                if (found != null && found != 0) {
                    tmdbId = found
                    idNote = "身份：通过 ${if (ids.imdb != null) "IMDb " + ids.imdb else "TVDB " + ids.tvdb} 反查得到 TMDB ID $found"
                }
            }
            if (tmdbId == null) {
                val title = embyTitle(input)
                val year = if (kind == "movie") input.productionYear else input.seriesProductionYear
                val picked = cache.getOrCompute(
                    "tmdb-search:$kind:${norm(title).take(TITLE_KEY_LEN)}:${year ?: ""}",
                    PickedId.serializer().nullable,
                    {
                        var hits = if (kind == "movie") tmdb.searchMovie(title, year) else tmdb.searchTv(title, year)
                        if (hits.isEmpty() && year != null && year != 0) hits = if (kind == "movie") tmdb.searchMovie(title) else tmdb.searchTv(title)
                        pickTmdbHit(hits, input, target)?.let { PickedId(it.hit.id, it.confident) }
                    },
                    { v -> if (v != null) config.ttl.identityMs else config.ttl.noneMs },
                )
                if (picked != null) {
                    tmdbId = picked.id
                    via = "tmdb-search"
                    idNote = "身份：条目无 TMDB ID，按标题${if (year != null && year != 0) "+年份" else ""}搜索 TMDB 得到 #${picked.id}${if (picked.confident) "" else "（把握不高）"}"
                }
            }
            if (tmdbId == null || tmdbId == 0) {
                explain.add("身份：TMDB 中没有找到该条目，退回 Emby 元数据。")
                return identityFromEmby(input, target)
            }
            val id = tmdbId
            val details = cache.getOrCompute(
                "tmdb:$kind:$id",
                TmdbTitleDetails.serializer().nullable,
                {
                    try {
                        tmdb.getDetails(kind, id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (TmdbClient.isNotFound(e)) null else throw e
                    }
                },
                { v -> if (v != null) config.ttl.identityMs else config.ttl.noneMs },
            )
            if (details == null) {
                explain.add("身份：TMDB $kind/$id 不存在，退回 Emby 元数据。")
                return identityFromEmby(input, target)
            }
            val identity = identityFromTmdb(details, target, via, input)
            val tv = kind == "tv"
            explain.add(
                "$idNote《${details.name}》${if (details.originalName.isNotEmpty() && details.originalName != details.name) "（原名 ${details.originalName}）" else ""} " +
                    "${if (tv) "剧集" else "电影"}，${identity.year?.toString() ?: "?"} 年，${if (identity.animation) "动画" else "真人"}" +
                    (if (tv) "，共 ${identity.seasons.size} 季，目标第 ${target.season} 季${identity.seasonEpisodeCount.let { if (it != null && it != 0) " $it 集" else "" }}${identity.seasonYear.let { if (it != null && it != 0) "（$it 年首播）" else "" }}" else "") + "；" +
                    "标题集 ${identity.titles.size} 个，检索词 ${identity.searchTerms.take(config.maxSearchTerms).joinToString("、") { "“$it”" }}",
            )
            if (identity.markerSeason != target.season) explain.add("注意：TMDB 条目名带“第${identity.markerSeason}季”，候选季号按第 ${identity.markerSeason} 季比对。")
            return identity
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            explain.add("身份：TMDB 请求失败（${e.message}），退回 Emby 元数据。")
            return identityFromEmby(input, target)
        }
    }



    private fun bindingKeyFor(input: MatchInput, target: Target, identity: Identity, ids: SeriesIds): String {
        val s = if (target.kind == "movie") "" else ":s${target.season}"
        if (identity.tmdbId != null && identity.tmdbId != 0) return "tmdb:${target.kind}:${identity.tmdbId}$s"
        return "title:${target.kind}:${norm(embyTitle(input)).take(TITLE_KEY_LEN)}:${identity.year?.toString() ?: ids.imdb ?: ""}$s"
    }

    private fun alternateKeys(input: MatchInput, target: Target, identity: Identity, ids: SeriesIds): List<String> {
        val s = if (target.kind == "movie") "" else ":s${target.season}"
        val keys = ArrayList<String>()
        if (identity.tmdbId != null && identity.tmdbId != 0) keys.add("tmdb:${target.kind}:${identity.tmdbId}$s")
        if (ids.tmdb != null && ids.tmdb != identity.tmdbId) keys.add("tmdb:${target.kind}:${ids.tmdb}$s")
        keys.add("title:${target.kind}:${norm(embyTitle(input)).take(TITLE_KEY_LEN)}:${identity.year?.toString() ?: ids.imdb ?: ""}$s")
        return keys
    }

    private suspend fun findBinding(input: MatchInput, target: Target, identity: Identity, ids: SeriesIds): MatchBinding? {
        for (k in alternateKeys(input, target, identity, ids)) {
            val b = getBinding(store, k)
            if (b != null) return b
        }
        return null
    }

    private class Bound(val status: MatchStatus, val best: MatchCandidate?, val candidates: List<MatchCandidate>, val episode: MatchEpisode?, val explain: List<String>)

    private suspend fun resolveBinding(binding: MatchBinding, identity: Identity, target: Target, run: MatchRunOptions, explain: MutableList<String>): Bound {
        explain.add("绑定：${if (binding.by == "user") "用户手动选择" else "自动采用"}的记忆 → ${binding.title}（共 ${binding.members.size} 个条目/来源）")
        val members = binding.members.mapIndexed { i, m ->
            val anime = DanmakuAnime(m.animeId, m.bangumiId, m.title, "", "", "", m.episodeCount, m.source, emptyList())
            val member = scoreAnime(anime, identity, target, config)
            member.c.eliminated = false
            member.c.notes.add(0, if (i == 0) "来自绑定记忆（主条目）" else "来自绑定记忆")
            member
        }
        val cluster = Cluster("binding", members, members[0].c.score)
        val family = members.map { it.c }
        for (m in members) {
            m.c.family = binding.members
            m.c.sameWork = family.filter { it.animeId != m.c.animeId }.map { it.animeId }
        }
        val mapped = mapInCluster(cluster, identity, target, run, explain)
        val best = members.firstOrNull()?.c
        if (mapped?.episode == null) explain.add("绑定的条目中未找到目标集（可能该集尚未收录，或服务器缓存已过期）。")
        return Bound(MatchStatus.Matched, best, if (best != null) listOf(best) else emptyList(), mapped?.episode, explain)
    }



    private suspend fun search(term: String, run: MatchRunOptions): Pair<List<DanmakuAnime>, Boolean> {
        val key = "search:${norm(term).take(60)}"
        if (run.refresh == Refresh.All) cache.delete(key)
        return cache.getOrComputeTraced(
            key,
            ListSerializer(DanmakuAnime.serializer()),
            { danmaku.searchAnime(term) },
            { v -> if (v.isNotEmpty()) config.ttl.searchMs else config.ttl.noneMs },
        )
    }

    private suspend fun resolveWork(identity: Identity, target: Target, run: MatchRunOptions, explain: MutableList<String>): ResolvedWork {
        val terms = identity.searchTerms.take(max(1, config.maxSearchTerms))
        val hits = LinkedHashMap<Long, DanmakuAnime>()
        val searched = ArrayList<Pair<String, Int>>()
        var members: List<Member> = emptyList()
        var clusters: List<Cluster> = emptyList()
        var decision = decide(emptyList(), config)
        var searchedNow = false
        for (i in terms.indices) {
            val term = terms[i]
            if (i > 0) {
                val done = decision.status == MatchStatus.Matched
                if (done || !config.widenSearch) break
            }
            val res: List<DanmakuAnime>
            try {
                val (found, fresh) = search(term, run)
                res = found
                if (fresh) searchedNow = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (i == 0) throw e
                explain.add("检索“$term”失败：${e.message}")
                continue
            }
            searched.add(term to res.size)
            for (a in res) hits[a.animeId] = a
            members = hits.values.map { scoreAnime(it, identity, target, config) }
            clusters = clusterMembers(members, config)
            decision = decide(clusters, config)
        }
        return ResolvedWork(members, clusters, decision.status, decision.viable, decision.lead, searched, searchedNow)
    }

    private fun collectRejected(viable: List<Cluster>, clusters: List<Cluster>): List<MatchCandidate> {
        val viableReps = viable.map { it.members[0].c.animeId }.toSet()
        val viableIds = viable.flatMap { cl -> cl.members.map { it.c.animeId } }.toSet()
        val rep = LinkedHashMap<String, Member>()

        for (cl in clusters) {
            if (viable.any { it === cl }) continue
            val m = cl.members[0]
            if (m.c.animeId !in viableReps) rep[cl.key + m.c.animeId.toString()] = m
        }
        val out = rep.values.map { it.c }.filter { it.animeId !in viableIds }
        fun rank(c: MatchCandidate): Double = (if (c.relation == TitleRelation.None) 0 else if (c.relation == TitleRelation.Fuzzy) 1 else 2) * 1000 + c.score
        return out.sortedByDescending { rank(it) }
    }

    private fun explainScoring(explain: MutableList<String>, candidates: List<MatchCandidate>, rejected: List<MatchCandidate>, work: ResolvedWork, status: MatchStatus, lead: Double) {
        explain.add(
            "检索：${work.searched.joinToString("；") { "“${it.first}”命中 ${it.second} 条" }.ifEmpty { "（无）" }}；共解析 ${work.members.size} 个候选，按同一作品合并为 ${work.clusters.size} 组。",
        )
        fun fmt(c: MatchCandidate): String =
            "${c.title} → ${num(c.score)}分 ${featuresLine(c)}" + (if (c.sameWork.isNotEmpty()) "（同作品另有 ${c.sameWork.size} 个来源）" else "")
        candidates.take(5).forEachIndexed { i, c -> explain.add("${if (i == 0) "首选" else "候选"}：${fmt(c)}") }
        if (candidates.isNotEmpty()) {
            val adopt = candidates[0]
            if (status == MatchStatus.Matched) explain.add("判定：最高分 ${num(adopt.score)} ≥ ${num(config.adoptScore)} 且领先第二组 ${jsToFixed(lead, 1)} ≥ ${num(config.adoptLead)}，自动采用。")
            else if (status == MatchStatus.Ambiguous) explain.add("判定：最高分 ${num(adopt.score)}（阈值 ${num(config.adoptScore)}），领先第二组 ${jsToFixed(lead, 1)}（阈值 ${num(config.adoptLead)}），不满足自动采用条件。")
        }
        for (c in rejected.take(10)) {
            val why = c.notes.filter { EXPLAIN_WHY.containsMatchIn(it) }.take(3)
            explain.add("淘汰：${c.title}（${num(c.score)}分）— ${if (why.isNotEmpty()) why.joinToString("；") else c.notes.take(2).joinToString("；")}${if (c.sameWork.isNotEmpty()) "；另有 ${c.sameWork.size} 个来源同样淘汰" else ""}")
        }
        if (rejected.size > 10) explain.add("……另有 ${rejected.size - 10} 个低分候选已淘汰。")
    }



    private suspend fun validateTop(viable: List<Cluster>, identity: Identity, target: Target, run: MatchRunOptions, explain: MutableList<String>): Boolean {
        val top = viable.take(max(2, config.topChoices))
        val names = tmdbEpisodeNames(identity, target, run)
        val ctx = MapContext(identity, target, names)
        var changed = false
        for (cl in top) {
            val m = cl.members[0]
            val bg = loadBangumi(m, run) ?: continue
            val labels = labelEpisodes(bg.episodes)
            val v = validationDelta(labels, ctx, part = m.info.part != null, merged = !m.explicitSeason && identity.markerSeason > 1)
            if (v.delta != 0.0) {
                m.c.features.validation = v.delta
                m.c.score = totalScore(m.c.features, config)
                m.c.notes.addAll(v.notes)
                changed = true
                explain.add("校验“${m.c.title}”：${v.notes.joinToString("；")}（${sgn(v.delta)}）")
            }
        }
        return changed
    }

    private suspend fun tmdbEpisodeNames(identity: Identity, target: Target, run: MatchRunOptions): Map<Int, String>? {
        val tmdb = this.tmdb
        if (tmdb == null || identity.kind != "tv" || identity.tmdbId == null || identity.tmdbId == 0 || target.season < 0) return null
        val id = identity.tmdbId
        return try {
            val season = cache.getOrCompute(
                "tmdb:tv:$id:s${target.season}",
                ListSerializer(EpName.serializer()).nullable,
                {
                    try {
                        tmdb.seasonDetails(id, target.season).episodes.map { EpName(it.episodeNumber, it.name) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (TmdbClient.isNotFound(e)) null else throw e
                    }
                },
                { v -> if (v != null) config.ttl.identityMs else config.ttl.noneMs },
            )
            season?.let { list -> LinkedHashMap<Int, String>().also { m -> for (e in list) m[e.n] = e.name } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }



    private suspend fun loadBangumi(m: Member, run: MatchRunOptions): DanmakuBangumi? {
        val key = "bangumi:${m.c.animeId}"
        if (run.refresh != Refresh.None) cache.delete(key)
        return cache.getOrCompute(
            key,
            DanmakuBangumi.serializer().nullable,
            {
                try {
                    var b = danmaku.getBangumi(m.c.animeId)
                    if (b == null) {

                        danmaku.searchAnime(m.info.base.ifEmpty { m.c.base })
                        b = danmaku.getBangumi(m.c.animeId)
                    }
                    b
                } catch (e: UnsupportedError) {
                    null
                }
            },
            { b -> if (b != null) config.ttl.bangumiMs else null },
        )
    }

    private class Mapped(val episode: MatchEpisode?, val member: Member?)


    private suspend fun mapInCluster(cluster: Cluster, identity: Identity, target: Target, run: MatchRunOptions, explain: MutableList<String>): Mapped? {
        var names: Map<Int, String>? = null
        val ctx = { MapContext(identity, target, names) }
        val triedSources = HashSet<String>()

        val minNoise = cluster.members.minOf { it.noise }
        val ordered = cluster.members.filter { it.noise == minNoise } + cluster.members.filter { it.noise != minNoise }
        for (pref in ordered) {

            if (pref.c.source in triedSources && pref.info.part == null) continue
            triedSources.add(pref.c.source)
            val outcome = mapOneMember(cluster, pref, ctx, run)
            if (outcome == null) {
                explain.add("映射：“${pref.c.title}” 无法获取分集表，尝试下一个来源。")
                continue
            }
            if (!outcome.ok && target.kind == "tv" && names == null) {
                names = tmdbEpisodeNames(identity, target, run)
                if (names != null) {
                    val retry = mapOneMember(cluster, pref, ctx, run)
                    if (retry?.ok == true) return finishMapping(pref, retry, explain)
                }
            }
            if (outcome.ok) return finishMapping(pref, outcome, explain)
            explain.add("映射：“${pref.c.title}” 未命中 — ${outcome.notes.lastOrNull() ?: ""}；尝试下一个来源。")
        }
        return Mapped(null, cluster.members.firstOrNull())
    }

    private fun finishMapping(pref: Member, outcome: MapOutcome, explain: MutableList<String>): Mapped {
        val ep = outcome.episode!!
        explain.add("映射：使用“${pref.c.title}” — ${outcome.notes.joinToString("；")}")
        explain.add("结果：第 ${ep.requestedSeason} 季第 ${ep.requestedEpisode} 集 → ${ep.title} (episodeId ${ep.episodeId})")
        return Mapped(ep, pref)
    }

    private suspend fun mapOneMember(cluster: Cluster, pref: Member, ctx: () -> MapContext, run: MatchRunOptions): MapOutcome? {
        val context = ctx()
        val bg = loadBangumi(pref, run) ?: return null
        if (context.target.kind == "movie") return mapMovie(pref, bg, context)

        val sameSource = cluster.members.filter { it.c.source == pref.c.source }
        if (sameSource.any { it.info.part != null }) {
            val chain = sameSource
                .filter { it.info.part != null || it.noise == 0 }
                .sortedWith(compareBy<Member>({ it.info.part ?: 1 }, { it.info.year ?: 0 }))

            val seen = HashSet<Int>()
            val uniq = chain.filter { seen.add(it.info.part ?: 1) }
            if (uniq.size > 1) {
                val parts = ArrayList<PartEntry>()
                for (m in uniq) {
                    val b = if (m === pref) bg else loadBangumi(m, run)
                    if (b != null) parts.add(PartEntry(m, b))
                }
                if (parts.size > 1) return mapPartChain(parts, context)
            }
        }
        return mapEpisodeInEntry(pref, bg, context)
    }



    private suspend fun serverMatchFallback(input: MatchInput, identity: Identity, target: Target, run: MatchRunOptions, explain: MutableList<String>): Pair<MatchCandidate, MatchEpisode>? {
        val title = embyTitle(input)
        if (title.isEmpty()) return null

        val fileName = target.fileName
            ?: if (target.kind == "movie") "$title${input.productionYear?.takeIf { it != 0 }?.let { " ($it)" } ?: ""}.mkv"
            else "$title S${pad2(target.season)}E${pad2(target.episode)}.mkv"
        try {
            val res = danmaku.match(DanmakuMatchRequest(fileName, videoDuration = (target.runtimeMin?.takeIf { it != 0 }?.let { it * 60L } ?: 0L)))
            if (!res.isMatched || res.matches.isEmpty()) {
                explain.add("回退：服务器 /match（$fileName）也未命中。")
                return null
            }
            val m = res.matches[0]
            val anime = DanmakuAnime(
                animeId = m.animeId,
                bangumiId = m.animeId.toString(),
                title = m.animeTitle,
                type = m.type,
                typeDescription = m.typeDescription,
                startDate = "",
                episodeCount = 0,
                source = RE_FROM_TAIL.find(m.animeTitle)?.groupValues?.get(1) ?: "",
                aliases = emptyList(),
            )
            val member = scoreAnime(anime, identity, target, config)
            member.c.notes.add(0, "来自服务器 /match 文件名匹配（未经身份校验，需用户确认）")
            member.c.eliminated = false
            explain.add("回退：服务器 /match 返回 “${m.animeTitle}” 第“${m.episodeTitle}”，按本引擎打分 ${num(member.c.score)}；仍标记为有歧义，需用户确认。")
            val episode = MatchEpisode(m.episodeId, m.animeId, m.episodeTitle, target.episode, Mapping.ServerMatch, target.season, target.episode)
            return member.c to episode
        } catch (e: UnsupportedError) {
            explain.add("回退：服务器不支持 /match。")
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            explain.add("回退：服务器 /match 失败（${e.message}）。")
            return null
        }
    }
}


fun bindingFromCandidate(candidate: MatchCandidate, by: String = "user", now: Long = currentTimeMillis()): MatchBinding {
    val family: List<FamilyMember> = candidate.family.ifEmpty {
        listOf(FamilyMember(candidate.animeId, candidate.bangumiId, candidate.title, candidate.source, candidate.part, candidate.episodeCount))
    }
    return MatchBinding(candidate.animeId, candidate.bangumiId, candidate.title, candidate.source, family, by, now)
}
