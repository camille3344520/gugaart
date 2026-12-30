package com.gugaart.ui.screens.sets

import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicMembers
import androidx.compose.runtime.Immutable
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.titleOf
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery


suspend fun loadSets(client: EmbyClient, libraryId: String?): List<Title> =
    client.publicOnly(
        client.getItems(
            LibraryQuery(parentId = libraryId, includeItemTypes = listOf("BoxSet"), recursive = true, sortBy = listOf("SortName"), sortOrder = "Ascending", limit = 300),
            ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "ChildCount", "Overview")),
        ).items,
        libraryId,
    ).map { client.titleOf(it) }


@Immutable
data class SetData(val set: Title, val members: List<Title>) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): SetData = copy(members = members.filterNot(hidden))


    val years: String?
        get() {
            val ys = members.mapNotNull { it.year }
            if (ys.isEmpty()) return null
            return if (ys.min() == ys.max()) ys.min().toString() else "${ys.min()} — ${ys.max()}"
        }


    val count: Int get() = if (members.isNotEmpty()) members.size else set.count ?: 0


    val runtimeSec: Long? get() = members.mapNotNull { it.runtimeSec }.takeIf { it.isNotEmpty() }?.sum()


    val average: String?
        get() {
            val rs = members.mapNotNull { it.rating?.toDoubleOrNull() }
            if (rs.isEmpty()) return null
            val a = kotlin.math.round(rs.average() * 10) / 10
            return if (a == kotlin.math.floor(a) && a >= 10) "10" else a.toString()
        }

    val latestYear: Int? get() = members.mapNotNull { it.year }.maxOrNull()


    val startWith: Title? get() = members.firstOrNull { it.progress > 0f } ?: members.firstOrNull { !it.played } ?: members.firstOrNull()





    val borrowed: Title? get() = if (set.art.backdrop != null) null else members.firstOrNull { it.art.backdrop != null }
}


fun byRelease(members: List<Title>): List<Title> =
    members.withIndex().sortedWith(compareBy({ it.value.premiere ?: it.value.year?.toString()?.plus("-99") ?: "9999" }, { it.index })).map { it.value }

suspend fun loadSet(client: EmbyClient, set: Title): SetData {
    val r = client.getItems(
        LibraryQuery(parentId = set.id, limit = 300),
        ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview", "Genres", "ProductionYear", "PremiereDate", "CommunityRating")),
    )
    return SetData(set, byRelease(client.publicMembers(set.id, r.items).map { client.titleOf(it) }.filter { it.kind == Kind.Movie || it.kind == Kind.Series }))
}


fun memberLine(t: Title, runtime: (Long) -> String): String =
    listOfNotNull(t.year?.toString(), t.rating?.let { "$it 分" }, t.runtimeSec?.let(runtime), if (t.kind == Kind.Series) t.count?.let { "$it 集" } else null).joinToString(" · ")
