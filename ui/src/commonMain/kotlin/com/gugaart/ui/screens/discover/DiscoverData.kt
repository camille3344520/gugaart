package com.gugaart.ui.screens.discover

import androidx.compose.runtime.Immutable
import com.gugaart.ui.components.civilFromEpochDay
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicTotal
import com.gugaart.ui.data.roomFor
import com.gugaart.ui.data.titleOf
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException
import kotlin.random.Random












enum class Chart(val id: String, val label: String, val title: String, val note: String) {
    Top("top", "高分", "高分榜", "评分前 $TOP_POOL · 随机");

    companion object {
        fun of(id: String?): Chart = entries.firstOrNull { it.id == id } ?: Top
    }
}


@Immutable
data class Decade(val start: Int, val count: Int) {
    val label: String get() = "${start}s"
}

@Immutable
data class DiscoverData(
    val top: List<Title>,
    val decades: List<Decade>,
    val total: Int,

    val ranks: Map<String, Int> = emptyMap(),
) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): DiscoverData = copy(top = top.filterNot(hidden))

    fun chart(c: Chart): List<Title> = top
}

const val CHART_SIZE = 10


const val TOP_POOL = 40





object DiscoverDice {
    var live: Boolean = false
    var random: Random = Random.Default
}





fun pickTop(pool: List<Title>, n: Int, random: Random?): List<Title> {
    if (random == null || pool.size <= n) return pool.take(n)
    return pool.indices.shuffled(random).take(n).sorted().map { pool[it] }
}


const val DECADE_SCAN = 3000

private val TYPES = listOf("Movie", "Series")

private val CARD = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "ProductionYear", "Overview", "ChildCount", "RecursiveItemCount", "CommunityRating"))


fun decadesOf(years: List<Int?>): List<Decade> =
    years.filterNotNull().filter { it in 1880..2199 }.groupingBy { it / 10 * 10 }.eachCount().entries.sortedBy { it.key }.map { Decade(it.key, it.value) }


fun chartLine(t: Title): String =
    listOfNotNull(if (t.kind == Kind.Series) "剧集" else "电影", t.year?.toString(), t.rating?.let { "$it 分" }).joinToString(" · ")


fun heroLine(t: Title): String =
    listOfNotNull(t.year?.toString(), t.rating?.let { "$it 分" }, if (t.kind == Kind.Series) t.count?.let { "全 ${thousands(it)} 集" } else t.runtimeSec?.let { Rules.minutes(it) }).joinToString(" · ")

suspend fun loadDiscover(client: EmbyClient): DiscoverData {
    val top = client.getItems(LibraryQuery(includeItemTypes = TYPES, recursive = true, sortBy = listOf("CommunityRating", "SortName"), sortOrder = "Descending", minCommunityRating = 0.1, limit = client.roomFor(TOP_POOL, TOP_POOL * 5)), CARD)

    val years = try {
        client.publicOnly(
            client.getItems(
                LibraryQuery(includeItemTypes = TYPES, recursive = true, limit = DECADE_SCAN),
                ItemsRequestOptions(fields = listOf("ProductionYear"), enableImages = false, enableUserData = false),
            ).items,
        ).map { it.productionYear }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
    val pool = client.publicOnly(top.items).take(TOP_POOL).map { client.titleOf(it) }
    return DiscoverData(pickTop(pool, CHART_SIZE, DiscoverDice.random.takeIf { DiscoverDice.live }), decadesOf(years), client.publicTotal(top.totalRecordCount, TYPES, rated = true), pool.withIndex().associate { (i, t) -> t.id to i + 1 })
}

suspend fun loadLucky(client: EmbyClient): Title? =
    client.publicOnly(client.getItems(LibraryQuery(includeItemTypes = TYPES, recursive = true, sortBy = listOf("Random"), limit = client.roomFor(1, 60)), CARD).items).firstOrNull()?.let { client.titleOf(it) }

private val MONTH_DAYS = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)


fun isoWeek(epochDay: Long): Int {

    val dow = (epochDay + 3).mod(7L)
    val thursday = epochDay - dow + 3
    val (y, m, d) = civilFromEpochDay(thursday)
    val leap = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0
    var dayOfYear = d
    for (i in 0 until m - 1) dayOfYear += MONTH_DAYS[i] + if (i == 1 && leap) 1 else 0
    return (dayOfYear - 1) / 7 + 1
}


fun thousands(n: Int): String = n.toString().reversed().chunked(3).joinToString(",").reversed()
