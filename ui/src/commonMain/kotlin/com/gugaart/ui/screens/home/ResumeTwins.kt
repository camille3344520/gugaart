package com.gugaart.ui.screens.home

import com.gugugaga.core.BaseItemDto







class OneCopy(val items: List<BaseItemDto>, val twins: Map<String, List<String>>) {
    val dropped: Int get() = twins.values.sumOf { it.size }
}

private fun BaseItemDto.number(key: String): String? =
    providerIds.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value?.trim()?.takeIf { it.isNotEmpty() }


fun sameFilm(a: BaseItemDto, b: BaseItemDto): Boolean {
    if (a.type != "Movie" || b.type != "Movie") return false
    var compared = false
    for (key in listOf("Tmdb", "Imdb")) {
        val x = a.number(key) ?: continue
        val y = b.number(key) ?: continue
        compared = true
        if (x.equals(y, ignoreCase = true)) return true
    }
    if (compared) return false
    val year = a.productionYear ?: return false
    return year == b.productionYear && a.name.trim().equals(b.name.trim(), ignoreCase = true) && a.name.isNotBlank()
}

fun oneCopyPerFilm(items: List<BaseItemDto>): OneCopy {
    val kept = ArrayList<BaseItemDto>(items.size)
    val twins = LinkedHashMap<String, MutableList<String>>()
    for (item in items) {
        val first = kept.firstOrNull { sameFilm(it, item) }
        if (first == null) kept += item else twins.getOrPut(first.id) { ArrayList() }.add(item.id)
    }
    return OneCopy(kept, twins)
}


object ResumeTwins {
    @kotlin.concurrent.Volatile
    private var twins: Map<String, List<String>> = emptyMap()

    fun note(found: Map<String, List<String>>) {
        twins = found
    }

    fun of(id: String): List<String> = twins[id].orEmpty()
}
