package com.gugaart.ui.screens.home

import androidx.compose.runtime.Immutable
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.Title
















enum class ShelfKind(val label: String, val english: String) {
    Tv("电视剧", "SERIES"),
    Movie("电影", "FILMS"),
    Anime("动漫", "ANIME"),
    Variety("综艺", "VARIETY"),
    Documentary("纪录片", "DOCUMENTARY"),
}


@Immutable
data class HomeShelf(val kind: ShelfKind, val library: LibraryEntry?, val titles: List<Title>) {
    val name: String get() = kind.label
    val key: String get() = kind.name.lowercase()
}

private val VARIETY_GENRES = setOf("reality", "reality-tv", "reality tv", "talk show", "talk-show", "talk", "game show", "game-show", "variety", "variety show", "真人秀", "综艺", "脱口秀", "访谈", "游戏节目", "选秀")
private val ANIME_GENRES = setOf("animation", "anime", "动画", "动漫", "番剧")
private val ANIME_LIBRARY = listOf("动漫", "动画", "番", "anime")
private val VARIETY_LIBRARY = listOf("综艺", "variety")
private val DOCUMENTARY_GENRES = setOf("documentary", "纪录", "纪录片", "记录", "纪实")
private val DOCUMENTARY_LIBRARY = listOf("纪录", "纪实", "documentary")

fun isDocumentaryGenre(genre: String): Boolean = genre.trim().lowercase() in DOCUMENTARY_GENRES

fun isVarietyGenre(genre: String): Boolean = genre.trim().lowercase() in VARIETY_GENRES


private val VARIETY_WORDS = listOf("真人秀", "综艺", "脱口秀", "选秀", "访谈节目", "竞技节目", "户外节目", "棚内节目")


fun looksLikeVariety(title: Title): Boolean = title.genres.any(::isVarietyGenre) || VARIETY_WORDS.any { title.overview.contains(it) }

fun isAnimeGenre(genre: String): Boolean = genre.trim().lowercase() in ANIME_GENRES


fun libraryShelfKind(library: LibraryEntry): ShelfKind? {
    val name = library.name.lowercase()
    return when {
        VARIETY_LIBRARY.any { name.contains(it) } -> ShelfKind.Variety
        ANIME_LIBRARY.any { name.contains(it) } -> ShelfKind.Anime
        DOCUMENTARY_LIBRARY.any { name.contains(it) } -> ShelfKind.Documentary
        else -> null
    }
}


fun shelfKindOf(title: Title, library: LibraryEntry): ShelfKind? {
    val named = libraryShelfKind(library)
    val movie = title.kind == Kind.Movie
    val series = title.kind == Kind.Series || title.kind == Kind.Episode
    return when {
        named != null -> named

        !movie && looksLikeVariety(title) -> ShelfKind.Variety
        (movie || series) && (library.kind == "movies" || library.kind == "tvshows" || library.kind == null) && title.genres.any(::isDocumentaryGenre) -> ShelfKind.Documentary
        library.kind == "movies" || (library.kind == null && movie) -> ShelfKind.Movie
        library.kind == "tvshows" || (library.kind == null && series) -> if (title.genres.any(::isAnimeGenre)) ShelfKind.Anime else ShelfKind.Tv
        else -> null
    }
}





fun homeShelves(arrivals: List<NewArrivals>, limit: Int = 16): List<HomeShelf> {
    val out = ArrayList<HomeShelf>()
    for (kind in ShelfKind.entries) {
        val parts = arrivals.map { band -> band.library to band.titles.filter { shelfKindOf(it, band.library) == kind } }.filter { it.second.isNotEmpty() }
        if (parts.isEmpty()) continue
        val titles = ArrayList<Title>()
        val seen = HashSet<String>()
        var i = 0
        while (titles.size < limit && parts.any { i < it.second.size }) {
            for ((_, list) in parts) {
                val t = list.getOrNull(i) ?: continue
                if (seen.add(t.seriesId ?: t.id) && titles.size < limit) titles += t
            }
            i++
        }
        out += HomeShelf(kind, parts.singleOrNull()?.first, titles)
    }
    return out
}
