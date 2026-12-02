package com.gugaart.ui.tvbox

import androidx.compose.runtime.mutableStateMapOf
import com.gugugaga.app.AppGraph
import com.gugugaga.app.settings.SecretsStore
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.platformHttpClient
import com.gugugaga.danmaku.match.TmdbClient
import com.gugugaga.danmaku.match.TmdbSearchHit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * 一部片先经 TMDB 确认身份（主理人 2026-12-02：「弹幕应该只用剧集名字作为默认搜索，不应该直接用盘里面的文件名，可以先经过 tmdb 确认后再弄……
 * 而且谷雨就 30 集，怎么显示 50 多集了。包括字幕」）：
 *  - 选集只排到 TMDB 这一季的集数（TvBoxEpisodes）；
 *  - 播放器给弹幕 / 字幕的条目用 TMDB 的剧名、年份、编号（TvBoxPlayerClient.itemOf），不用网盘的文件名；
 *  - 详情页标题用 TMDB 的剧名。
 * 详情页打开时按「清洗后的片名 + 年份」查一次（TMDB 令牌在设置里；没配 / 查不到 = 照旧，用站点给的），按这部片记住；同一个片名的结果缓存（查不到也记）。
 */
data class TvBoxIdentity(
    val tmdbId: Int,
    /** `tv` / `movie` */
    val kind: String,
    val name: String,
    val year: Int?,
    /** 这一季的季号（TVBox 片名里的「第二季」；没写 = 1）。 */
    val season: Int,
    /** 这一季的集数（TMDB）；电影 / 不知道 = null。 */
    val episodes: Int?,
)

object TvBoxIdentities {
    private var graph: AppGraph? = null

    /** 每个壳启动时（TvBoxHub.bind）接上，拿 TMDB 令牌用。 */
    fun bind(g: AppGraph) {
        if (graph == null) graph = g
    }

    /** 这部片（详情页那一级的 routeId）→ 身份。界面读（变了会重画）。 */
    private val byWork = mutableStateMapOf<String, TvBoxIdentity>()
    private val byTitle = HashMap<String, TvBoxIdentity?>()
    private val lock = Mutex()

    fun of(work: TvBoxRef): TvBoxIdentity? = byWork[work.item.routeId]

    fun set(work: TvBoxRef, id: TvBoxIdentity) {
        byWork[work.item.routeId] = id
        if (byWork.size > 200) byWork.remove(byWork.keys.first())
    }

    /** 查不到 / 没配令牌 / 网络不通 = null。 */
    suspend fun resolve(work: TvBoxRef, title: String, year: Int?, series: Boolean, season: Int): TvBoxIdentity? {
        of(work)?.let { return it }
        val clean = title.trim()
        if (clean.isEmpty()) return null
        val key = "$clean|$year|$series|$season"
        lock.withLock { if (byTitle.containsKey(key)) return byTitle[key]?.also { set(work, it) } }
        val found = try {
            lookup(clean, year, series, season)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null // 网络不通：不记，下次再问
        }
        lock.withLock {
            byTitle[key] = found
            if (byTitle.size > 300) byTitle.remove(byTitle.keys.first())
        }
        found?.let { set(work, it) }
        return found
    }

    private suspend fun lookup(title: String, year: Int?, series: Boolean, season: Int): TvBoxIdentity? {
        val g = graph ?: return null
        val token = SecretsStore(g.deps.secure, g.deps.debug.defaultSecrets).load().tmdbToken?.takeIf { it.isNotEmpty() } ?: return null
        val client = tvboxTmdbClient(token)
        val search: suspend (Int?) -> List<TmdbSearchHit> = { y -> if (series) client.searchTv(title, y) else client.searchMovie(title, y) }
        val hits = search(year).ifEmpty { if (year != null) search(null) else emptyList() }
        val hit = pickTvBoxTmdbHit(title, year, hits) ?: return null
        if (!series) return TvBoxIdentity(hit.id, "movie", hit.name.ifBlank { title }, yearOf(hit.date) ?: year, 1, null)
        val d = client.tvDetails(hit.id)
        val count = d.seasons.firstOrNull { it.seasonNumber == season }?.episodeCount?.takeIf { it > 0 }
            ?: d.numberOfEpisodes.takeIf { it > 0 && season <= 1 && d.numberOfSeasons <= 1 }
        return TvBoxIdentity(hit.id, "tv", d.name.ifBlank { hit.name }.ifBlank { title }, yearOf(d.date) ?: yearOf(hit.date) ?: year, season, count)
    }

    internal fun yearOf(date: String?): Int? = date?.take(4)?.toIntOrNull()?.takeIf { it in 1900..2100 }

    internal fun reset() {
        byWork.clear()
        byTitle.clear()
    }
}

/**
 * TMDB 搜出来的里面挑这部片：名字（或原名）和片名一样（去掉空格标点、大小写）且年份差不超过 1（不知道年份就不比）；
 * 没有一样的 = null（宁可不认，也不认成同名的别的片）。纯函数，有单测。
 */
internal fun pickTvBoxTmdbHit(title: String, year: Int?, hits: List<TmdbSearchHit>): TmdbSearchHit? {
    val key = tvboxTitleKey(title)
    if (key.isEmpty()) return null
    val same = hits.filter { h -> tvboxTitleKey(h.name) == key || tvboxTitleKey(h.originalName) == key }
    if (same.isEmpty()) return null
    if (year == null) return same.first()
    return same.firstOrNull { h -> TvBoxIdentities.yearOf(h.date)?.let { kotlin.math.abs(it - year) <= 1 } ?: false }
}

/**
 * 设置里的 TMDB 凭据两种都认：32 位十六进制 = v3 的 API Key（走 `api_key` 参数）；别的（长的 JWT）= v4 的读取令牌（走 Bearer）。
 * 主理人 12-02 给的是 v3 key，之前只当令牌用会被 TMDB 拒。
 */
internal fun tvboxTmdbClient(credential: String): TmdbClient {
    val c = credential.trim()
    val v3 = Regex("^[0-9a-fA-F]{32}$").matches(c)
    return TmdbClient(KtorTransport(platformHttpClient()), readAccessToken = if (v3) null else c, apiKey = if (v3) c else null)
}
