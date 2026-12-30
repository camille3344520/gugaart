package com.gugaart.ui.screens.me

import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicCount
import androidx.compose.runtime.Immutable
import com.gugaart.ui.components.civilFromEpochDay
import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray











@Immutable
data class PlayedRecord(
    val id: String,
    val movie: Boolean,
    val unit: String,
    val seriesId: String? = null,
    val lastPlayedMs: Long? = null,
    val addedMs: Long? = null,
    val genres: List<String> = emptyList(),
    val year: Int? = null,
    val rating: Double? = null,
    val playCount: Int = 1,

    val runtimeMin: Int? = null,
)




class WatchFacts(
    val records: List<PlayedRecord>,
    val longSeriesDone: Int = 0,
    val utcOffsetMs: (Long) -> Long = { 0L },
    val seasonsDone: Int = 0,
    val favorites: Int = 0,
) {

    fun localDay(utcMs: Long): Long = (utcMs + utcOffsetMs(utcMs)).floorDiv(DAY_MS)


    fun localHour(utcMs: Long): Int = ((utcMs + utcOffsetMs(utcMs)).mod(DAY_MS) / HOUR_MS).toInt()


    fun units(pred: (PlayedRecord) -> Boolean): Int = records.filter(pred).mapTo(HashSet()) { it.unit }.size


    val total: Int get() = records.mapTo(HashSet()) { it.unit }.size


    fun monthDay(utcMs: Long): Pair<Int, Int> = civilFromEpochDay(localDay(utcMs)).let { (_, m, d) -> m to d }


    fun localYear(utcMs: Long): Int = civilFromEpochDay(localDay(utcMs)).first


    fun genreUnits(keys: List<String>): Int = units { r -> r.genres.any { g -> keys.any { g.contains(it, ignoreCase = true) } } }
}

private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 86_400_000L


private val HORROR = listOf("恐怖", "Horror")


private val ANIME = setOf("动画", "动漫", "Animation", "Anime")


class SpecialTitle(val id: String, val title: String, val how: String, val check: (WatchFacts) -> Boolean)

object Specials {
    val ALL: List<SpecialTitle> = listOf(
        SpecialTitle("night", "夜猫子", "凌晨 0–5 点看完 1 部电影或 1 集剧集") { f ->
            f.records.any { r -> r.lastPlayedMs?.let { f.localHour(it) in 0..4 } == true }
        },
        SpecialTitle("binge", "一口气", "单日看完同一剧集的 6 集") { f ->
            f.records.filter { !it.movie && it.seriesId != null && it.lastPlayedMs != null }
                .groupingBy { it.seriesId to f.localDay(it.lastPlayedMs!!) }.eachCount().values.any { it >= 6 }
        },
        SpecialTitle("triple", "连场王", "单日看完 3 部电影") { f ->
            f.records.filter { it.movie && it.lastPlayedMs != null }.groupingBy { f.localDay(it.lastPlayedMs!!) }.eachCount().values.any { it >= 3 }
        },
        SpecialTitle("rewatch", "二刷", "同一部电影观看 2 次") { f ->
            f.records.any { it.movie && it.playCount >= 2 }
        },
        SpecialTitle("fresh", "尝鲜客", "入库 24 小时内看完") { f ->
            f.records.any { r -> val p = r.lastPlayedMs; val a = r.addedMs; p != null && a != null && p >= a && p - a <= DAY_MS }
        },
        SpecialTitle("classic", "怀旧派", "看完 10 部 1990 年以前的影片") { f ->
            f.units { (it.year ?: 9999) < 1990 } >= 10
        },
        SpecialTitle("anime", "动画迷", "看完 30 部动画（剧集按季计数）") { f ->
            f.units { r -> r.genres.any { it in ANIME } } >= 30
        },
        SpecialTitle("marathon", "长跑选手", "看完 1 部 100 集以上的剧集") { f ->
            f.longSeriesDone >= 1
        },
        SpecialTitle("highscore", "高分猎手", "看完 20 部 8.5 分以上的影片") { f ->
            f.units { (it.rating ?: 0.0) >= 8.5 } >= 20
        },
        SpecialTitle("omnivore", "题材通吃", "观看 10 种不同题材") { f ->
            f.records.flatMapTo(HashSet()) { it.genres }.size >= 10
        },
        SpecialTitle("weekends", "周末全勤", "连续 4 个周末观影") { f ->
            consecutiveWeekends(f) >= 4
        },
        SpecialTitle("newyear", "跨年放映", "跨年夜 23:00 至 1:00 观影") { f ->
            f.records.any { r -> r.lastPlayedMs?.let { isNewYearsEve(f, it) } == true }
        },

        SpecialTitle("morning", "早场观众", "早上 6–9 点看完 1 部电影或 1 集剧集") { f ->
            f.records.any { r -> r.lastPlayedMs?.let { f.localHour(it) in 6..8 } == true }
        },
        SpecialTitle("daily", "天天见", "连续 7 天观影") { f ->
            consecutiveDays(f) >= 7
        },
        SpecialTitle("seasondone", "完结撒花", "看完一整季") { f ->
            f.seasonsDone >= 1
        },
        SpecialTitle("seasons10", "追剧王", "看完 10 季") { f ->
            f.seasonsDone >= 10
        },
        SpecialTitle("epic", "史诗观众", "看完 1 部 3 小时以上的电影") { f ->
            f.records.any { it.movie && (it.runtimeMin ?: 0) >= 180 }
        },
        SpecialTitle("brave", "烂片勇士", "看完 1 部 5 分以下的影片") { f ->
            f.records.any { r -> r.rating?.let { it > 0.0 && it < 5.0 } == true }
        },
        SpecialTitle("horror", "胆大包天", "看完 10 部恐怖片") { f ->
            f.genreUnits(listOf("恐怖", "Horror")) >= 10
        },
        SpecialTitle("comedy", "笑口常开", "看完 20 部喜剧") { f ->
            f.genreUnits(listOf("喜剧", "Comedy")) >= 20
        },
        SpecialTitle("docu", "求知者", "看完 10 部纪录片") { f ->
            f.genreUnits(listOf("纪录", "Documentary")) >= 10
        },
        SpecialTitle("scifi", "科幻迷", "看完 15 部科幻片") { f ->
            f.genreUnits(listOf("科幻", "Science Fiction", "Sci-Fi")) >= 15
        },
        SpecialTitle("detective", "神探", "看完 15 部悬疑 / 犯罪片") { f ->
            f.genreUnits(listOf("悬疑", "犯罪", "Mystery", "Crime")) >= 15
        },
        SpecialTitle("collector", "收藏家", "收藏 50 部影片") { f ->
            f.favorites >= 50
        },

        SpecialTitle("noon", "午休一集", "中午 12–14 点看完 1 部电影或 1 集剧集") { f ->
            f.records.any { r -> r.lastPlayedMs?.let { f.localHour(it) in 12..13 } == true }
        },
        SpecialTitle("valentine", "情人节", "2 月 14 日观影") { f ->
            f.records.any { r -> r.lastPlayedMs?.let { f.monthDay(it) == 2 to 14 } == true }
        },
        SpecialTitle("christmas", "圣诞放映", "12 月 24、25 日观影") { f ->
            f.records.any { r -> r.lastPlayedMs?.let { f.monthDay(it).let { (m, d) -> m == 12 && d in 24..25 } } == true }
        },
        SpecialTitle("goldenweek", "黄金周", "国庆假期（10 月 1–7 日）看完 5 部影片") { f ->
            f.records.filter { r -> r.lastPlayedMs?.let { f.monthDay(it).let { (m, d) -> m == 10 && d in 1..7 } } == true }
                .groupBy { f.localYear(it.lastPlayedMs!!) }.values.any { list -> list.mapTo(HashSet()) { it.unit }.size >= 5 }
        },
        SpecialTitle("halloween", "万圣夜", "10 月 31 日看完 1 部恐怖片") { f ->
            f.records.any { r -> r.lastPlayedMs?.let { f.monthDay(it) == 10 to 31 } == true && r.genres.any { g -> HORROR.any { g.contains(it, ignoreCase = true) } } }
        },
        SpecialTitle("yearly100", "年度百部", "同一年内看完 100 部影片") { f ->
            f.records.filter { it.lastPlayedMs != null }.groupBy { f.localYear(it.lastPlayedMs!!) }.values.any { list -> list.mapTo(HashSet()) { it.unit }.size >= 100 }
        },
        SpecialTitle("streak30", "雷打不动", "连续 30 天观影") { f ->
            consecutiveDays(f) >= 30
        },
        SpecialTitle("allnight", "通宵追剧", "单日看完 10 集") { f ->
            f.records.filter { !it.movie && it.lastPlayedMs != null }.groupingBy { f.localDay(it.lastPlayedMs!!) }.eachCount().values.any { it >= 10 }
        },
        SpecialTitle("festival", "电影节", "单日看完 5 部电影") { f ->
            f.records.filter { it.movie && it.lastPlayedMs != null }.groupingBy { f.localDay(it.lastPlayedMs!!) }.eachCount().values.any { it >= 5 }
        },
        SpecialTitle("homebody", "宅一整天", "单日观看 6 小时以上") { f ->
            f.records.filter { it.lastPlayedMs != null && it.runtimeMin != null }.groupBy { f.localDay(it.lastPlayedMs!!) }.values.any { list -> list.sumOf { it.runtimeMin ?: 0 } >= 360 }
        },
        SpecialTitle("romance", "恋爱脑", "看完 15 部爱情片") { f -> f.genreUnits(listOf("爱情", "Romance")) >= 15 },
        SpecialTitle("action", "动作派", "看完 20 部动作片") { f -> f.genreUnits(listOf("动作", "Action")) >= 20 },
        SpecialTitle("war", "铁血", "看完 10 部战争片") { f -> f.genreUnits(listOf("战争", "War")) >= 10 },
        SpecialTitle("history", "历史迷", "看完 10 部历史片") { f -> f.genreUnits(listOf("历史", "History")) >= 10 },
        SpecialTitle("family", "合家欢", "看完 10 部家庭片") { f -> f.genreUnits(listOf("家庭", "Family")) >= 10 },
        SpecialTitle("music", "音乐迷", "看完 5 部音乐 / 歌舞片") { f -> f.genreUnits(listOf("音乐", "歌舞", "Music")) >= 5 },
        SpecialTitle("thriller", "心跳加速", "看完 10 部惊悚片") { f -> f.genreUnits(listOf("惊悚", "Thriller")) >= 10 },
        SpecialTitle("fantasy", "奇幻迷", "看完 10 部奇幻片") { f -> f.genreUnits(listOf("奇幻", "Fantasy")) >= 10 },
        SpecialTitle("variety", "综艺咖", "看完 10 季综艺 / 真人秀") { f -> f.genreUnits(listOf("综艺", "真人秀", "脱口秀", "Reality", "Talk")) >= 10 },
        SpecialTitle("oldies", "老古董", "看完 5 部 1970 年以前的影片") { f -> f.units { (it.year ?: 9999) < 1970 } >= 5 },
        SpecialTitle("masterpiece", "神作巡礼", "看完 5 部 9 分以上的影片") { f -> f.units { (it.rating ?: 0.0) >= 9.0 } >= 5 },
        SpecialTitle("obscure", "冷门猎人", "看完 10 部无评分的电影") { f -> f.units { it.movie && (it.rating ?: 0.0) <= 0.0 } >= 10 },
        SpecialTitle("rewatch5", "倒背如流", "同一影片观看 5 次") { f -> f.records.any { it.playCount >= 5 } },
        SpecialTitle("dusty", "压箱底", "入库一年后看完") { f ->
            f.records.any { r -> val p = r.lastPlayedMs; val a = r.addedMs; p != null && a != null && p - a >= 365L * DAY_MS }
        },
    )

    val COUNT: Int get() = ALL.size

    fun of(id: String): SpecialTitle? = ALL.firstOrNull { it.id == id }


    fun unlocked(facts: WatchFacts): List<String> = ALL.filter { it.check(facts) }.map { it.id }
}


internal fun consecutiveDays(f: WatchFacts): Int {
    val days = f.records.mapNotNull { it.lastPlayedMs }.map { f.localDay(it) }.distinct().sorted()
    var best = 0
    var run = 0
    var prev: Long? = null
    for (d in days) {
        run = if (prev != null && d - prev == 1L) run + 1 else 1
        best = maxOf(best, run)
        prev = d
    }
    return best
}


internal fun consecutiveWeekends(f: WatchFacts): Int {
    val saturdays = f.records.mapNotNull { it.lastPlayedMs }.mapNotNull { t ->
        val day = f.localDay(t)

        when ((day + 3).mod(7L).toInt()) {
            5 -> day
            6 -> day - 1
            else -> null
        }
    }.distinct().sorted()
    var best = 0
    var run = 0
    var prev: Long? = null
    for (s in saturdays) {
        run = if (prev != null && s - prev == 7L) run + 1 else 1
        best = maxOf(best, run)
        prev = s
    }
    return best
}


internal fun isNewYearsEve(f: WatchFacts, utcMs: Long): Boolean {
    val (_, m, d) = civilFromEpochDay(f.localDay(utcMs))
    val h = f.localHour(utcMs)
    return (m == 12 && d == 31 && h >= 23) || (m == 1 && d == 1 && h < 1)
}


internal fun epochDayOf(y: Int, m: Int, d: Int): Long {
    val yy = (if (m <= 2) y - 1 else y).toLong()
    val era = (if (yy >= 0) yy else yy - 399) / 400
    val yoe = yy - era * 400
    val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097 + doe - 719468
}


fun embyTimeMs(s: String?): Long? {
    if (s == null || s.length < 19) return null
    return try {
        val y = s.substring(0, 4).toInt()
        val mo = s.substring(5, 7).toInt()
        val d = s.substring(8, 10).toInt()
        val h = s.substring(11, 13).toInt()
        val mi = s.substring(14, 16).toInt()
        val se = s.substring(17, 19).toInt()
        if (mo !in 1..12 || d !in 1..31 || h !in 0..23) return null

        val tz = Regex("([+-])(\\d{2}):?(\\d{2})$").find(s)?.takeIf { !s.endsWith("Z") }
        val offset = tz?.let { (if (it.groupValues[1] == "-") -1 else 1) * (it.groupValues[2].toLong() * HOUR_MS + it.groupValues[3].toLong() * 60_000L) } ?: 0L
        epochDayOf(y, mo, d) * DAY_MS + h * HOUR_MS + mi * 60_000L + se * 1000L - offset
    } catch (_: NumberFormatException) {
        null
    }
}


fun playedRecordOf(item: BaseItemDto, series: BaseItemDto? = null): PlayedRecord {
    val movie = item.type == "Movie"
    val unit = if (movie) item.id else item.seasonId ?: item.parentId ?: item.seriesId?.let { "$it#${item.parentIndexNumber ?: 1}" } ?: item.id
    return PlayedRecord(
        id = item.id,
        movie = movie,
        unit = unit,
        seriesId = item.seriesId,
        lastPlayedMs = embyTimeMs(item.userData?.lastPlayedDate),
        addedMs = embyTimeMs(item.dateCreated),
        genres = (series?.genres?.takeIf { it.isNotEmpty() } ?: item.genres),
        year = series?.productionYear ?: item.productionYear,
        rating = series?.communityRating ?: item.communityRating,
        playCount = item.userData?.playCount ?: 1,
        runtimeMin = item.runTimeTicks?.let { (it / 600_000_000L).toInt() },
    )
}


private const val IDS_PER_REQUEST = 60





suspend fun loadWatchFacts(client: EmbyClient, utcOffsetMs: (Long) -> Long): WatchFacts {
    val fields = listOf("DateCreated", "Genres", "ProductionYear", "CommunityRating", "ParentId")
    val opts = ItemsRequestOptions(fields = fields, enableImages = false, enableUserData = true)
    val movies = client.publicOnly(client.getItems(LibraryQuery(includeItemTypes = listOf("Movie"), recursive = true, status = listOf("IsPlayed"), limit = EPISODE_SCAN), opts).items)
    val episodes = client.publicOnly(client.getItems(LibraryQuery(includeItemTypes = listOf("Episode"), recursive = true, status = listOf("IsPlayed"), limit = EPISODE_SCAN), opts).items)
    val seriesIds = episodes.mapNotNull { it.seriesId }.distinct()
    val series = seriesIds.chunked(IDS_PER_REQUEST).flatMap { ids ->
        client.getItemsByIds(ids, ItemsRequestOptions(fields = listOf("Genres", "ProductionYear", "CommunityRating"), enableImages = false, enableUserData = false))
    }.associateBy { it.id }
    val longDone = client.publicOnly(
        client.getItems(
            LibraryQuery(includeItemTypes = listOf("Series"), recursive = true, status = listOf("IsPlayed"), limit = 2000),
            ItemsRequestOptions(fields = listOf("RecursiveItemCount"), enableImages = false, enableUserData = false),
        ).items,
    ).count { (it.recursiveItemCount ?: 0) >= LONG_SERIES }

    val count = ItemsRequestOptions(fields = listOf("ParentId"), enableImages = false, enableUserData = false)
    val seasonsDone = client.publicCount(LibraryQuery(includeItemTypes = listOf("Season"), recursive = true, status = listOf("IsPlayed")), count)
    val favorites = client.publicCount(LibraryQuery(includeItemTypes = listOf("Movie", "Series"), recursive = true, status = listOf("IsFavorite")), count)
    val records = movies.map { playedRecordOf(it) } + episodes.map { playedRecordOf(it, it.seriesId?.let(series::get)) }
    return WatchFacts(records, longDone, utcOffsetMs, seasonsDone, favorites)
}


const val LONG_SERIES = 100


@Immutable
data class SpecialNews(val ids: List<String>, val first: Boolean = false, val browse: Boolean = false, val owned: Int = 0)


fun specialNews(announced: Set<String>?, unlocked: List<String>): SpecialNews? {
    val fresh = unlocked.filter { announced == null || it !in announced }
    return if (fresh.isEmpty()) null else SpecialNews(fresh, first = announced == null)
}


class SpecialStore(private val local: LocalStore) {
    fun announced(account: String): Set<String>? =
        (GugaPrefs.parseObject(local.get(KEY))?.get(account) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }?.toSet()

    fun mark(account: String, ids: Collection<String>) {
        val old = GugaPrefs.parseObject(local.get(KEY))
        val keep = (announced(account).orEmpty() + ids).let { all -> Specials.ALL.map { it.id }.filter { it in all } + (all - Specials.ALL.map { it.id }.toSet()) }
        local.set(KEY, buildJsonObject {
            old?.forEach { (k, v) -> if (k != account) put(k, v) }
            putJsonArray(account) { keep.forEach { add(JsonPrimitive(it)) } }
        }.toString())
    }

    companion object {
        const val KEY = "gugaart.specials.v1"
    }
}
