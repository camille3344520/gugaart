package com.gugaart.ui.servers

import com.gugaart.ui.data.Pinyin
import com.gugaart.ui.search.SearchFold
import com.gugaart.ui.search.SearchPinyin










object ServerSearch {

    fun match(entries: List<ServerEntry>, query: String): List<ServerEntry> {
        val q = SearchFold.foldPlain(query.trim()).text
        if (q.isEmpty()) return entries
        val byInitials = Pinyin.isInitialsQuery(q)
        return entries.filter { e ->
            fields(e).any { it.contains(q) } || (byInitials && initials(e).any { it.contains(q) })
        }
    }


    private fun fields(e: ServerEntry): List<String> =
        listOf(e.name, e.note.orEmpty(), e.address).map { SearchFold.foldPlain(it).text }


    private fun initials(e: ServerEntry): List<String> =
        listOf(e.name, e.note.orEmpty()).map { SearchPinyin.key(it).initials }
}
