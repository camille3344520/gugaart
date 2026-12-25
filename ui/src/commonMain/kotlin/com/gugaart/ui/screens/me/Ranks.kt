package com.gugaart.ui.screens.me

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.GugaPrefs
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put














@Immutable
data class Rank(val level: Int, val title: String, val at: Int, val line: String)

object Ranks {
    val ALL: List<Rank> = listOf(
        Rank(1, "入场观众", 1, "检过票、坐下了，第一部看完。"),
        Rank(2, "爆米花党", 5, "爆米花还没见底，又看完一部。"),
        Rank(3, "周末影迷", 15, "周末不出门，片单排得满满的。"),
        Rank(4, "夜场常客", 30, "最后一场，总有你的位置。"),
        Rank(5, "追片达人", 60, "新片一到，你总是第一个看。"),
        Rank(6, "资深影迷", 120, "片单已经比谁都长了。"),
        Rank(7, "阅片无数", 200, "开头三分钟，就猜得到结局。"),
        Rank(8, "片库行家", 350, "哪个导演拍过什么，张口就来。"),
        Rank(9, "骨灰影迷", 600, "冷门片也翻得出来，还看得津津有味。"),
        Rank(10, "观影宗师", 1000, "一千部，放映机都认得你了。"),
    )

    val MAX: Int get() = ALL.size


    const val RULE = "电影一部算一部；剧集一季算一部（看完过其中一集就算）。"


    fun levelOf(count: Int): Int = ALL.count { count >= it.at }

    fun of(level: Int): Rank? = ALL.getOrNull(level - 1)


    fun next(count: Int): Rank? = ALL.firstOrNull { count < it.at }


    fun progress(count: Int): Float {
        val next = next(count) ?: return 1f
        val from = of(levelOf(count))?.at ?: 0
        return ((count - from).toFloat() / (next.at - from)).coerceIn(0f, 1f)
    }


    fun nextLine(count: Int): String = next(count)?.let { "再看 ${it.at - count} 部升「${it.title}」" } ?: "称号到顶了"


    fun badge(count: Int): String = of(levelOf(count))?.let { "第 ${it.level} 级 · ${it.title}" } ?: "还没有称号"
}


data class Watched(val movies: Int, val seasons: Int) {
    val total: Int get() = movies + seasons
}


const val EPISODE_SCAN = 20_000


fun seasonsOf(episodes: List<BaseItemDto>): Int =
    episodes.mapTo(HashSet()) { e ->
        e.seasonId ?: e.parentId ?: e.seriesId?.let { "$it#${e.parentIndexNumber ?: 1}" } ?: e.id
    }.size


suspend fun countWatched(client: EmbyClient): Watched {
    val light = ItemsRequestOptions(fields = listOf("ParentId"), enableImages = false, enableUserData = false)
    val movies = client.getItems(LibraryQuery(includeItemTypes = listOf("Movie"), recursive = true, status = listOf("IsPlayed"), limit = 1), light).totalRecordCount
    val episodes = client.getItems(LibraryQuery(includeItemTypes = listOf("Episode"), recursive = true, status = listOf("IsPlayed"), limit = EPISODE_SCAN), light).items
    return Watched(movies, seasonsOf(episodes))
}






fun rankNews(announced: Int?, level: Int): Int? = when {
    level <= 0 -> null
    announced == null -> level
    level > announced -> level
    else -> null
}


enum class RankAnnounce { None, Dot, Slip }





fun rankAnnounce(firstCheck: Boolean, hasNews: Boolean): RankAnnounce = when {
    !hasNews -> RankAnnounce.None
    firstCheck -> RankAnnounce.Dot
    else -> RankAnnounce.Slip
}


@Immutable
data class RankNews(val level: Int, val count: Int, val first: Boolean = false, val browse: Boolean = false)





class RankStore(private val local: LocalStore) {
    fun announced(account: String): Int? = (GugaPrefs.parseObject(local.get(KEY))?.get(account) as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull


    fun mark(account: String, level: Int) {
        val raw = local.get(KEY)
        val old = GugaPrefs.parseObject(raw)
        val keep = maxOf(level, announced(account) ?: 0)
        local.set(KEY, buildJsonObject {
            old?.forEach { (k, v) -> if (k != account) put(k, v) }
            put(account, keep)
        }.toString())
    }


    fun lastCount(account: String): Int? = (GugaPrefs.parseObject(local.get(COUNT_KEY))?.get(account) as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    fun setLastCount(account: String, count: Int) {
        val old = GugaPrefs.parseObject(local.get(COUNT_KEY))
        local.set(COUNT_KEY, buildJsonObject {
            old?.forEach { (k, v) -> if (k != account) put(k, v) }
            put(account, count)
        }.toString())
    }


    fun dot(account: String): Boolean = (GugaPrefs.parseObject(local.get(DOT_KEY))?.get(account) as? JsonPrimitive)?.booleanOrNull == true

    fun setDot(account: String, on: Boolean) {
        val old = GugaPrefs.parseObject(local.get(DOT_KEY))
        local.set(DOT_KEY, buildJsonObject {
            old?.forEach { (k, v) -> if (k != account) put(k, v) }
            if (on) put(account, true)
        }.toString())
    }

    companion object {
        const val KEY = "gugaart.ranks.v1"
        const val COUNT_KEY = "gugaart.rankcount.v1"

        const val DOT_KEY = "gugaart.rankdot.v1"

        fun accountOf(serverId: String, userId: String): String = "$serverId/$userId"
    }
}




object RankBoard {
    var news: RankNews? by mutableStateOf(null)


    var facts: WatchFacts? by mutableStateOf(null)
        private set
    var factsFor: String? by mutableStateOf(null)
        private set

    fun keepFacts(account: String, f: WatchFacts) {
        facts = f
        factsFor = account
    }


    var special: SpecialNews? by mutableStateOf(null)


    var owned: Set<String> by mutableStateOf(emptySet())





    var unseen: Boolean by mutableStateOf(false)


    private var dotStore: RankStore? = null
    private var dotAccount: String? = null


    fun restoreDot(store: RankStore, account: String) {
        dotStore = store
        dotAccount = account
        unseen = store.dot(account)
    }


    fun showDot(store: RankStore, account: String) {
        dotStore = store
        dotAccount = account
        unseen = true
        store.setDot(account, true)
    }


    fun seen() {
        unseen = false
        dotAccount?.let { dotStore?.setDot(it, false) }
    }


    var count: Int? by mutableStateOf(null)





    var featured: String? by mutableStateOf(null)
    var featuredFor: String? = null


    var gained: Int by mutableStateOf(0)
    var gainToken: Int by mutableStateOf(0)


    fun counted(total: Int, previous: Int?) {
        if (previous != null && total > previous) {
            gained = total - previous
            gainToken++
        }
        count = total
    }

    fun open(n: RankNews) {
        news = n
    }

    fun close() {
        news = null
    }
}
