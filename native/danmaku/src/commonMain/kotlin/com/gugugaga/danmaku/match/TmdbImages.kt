package com.gugugaga.danmaku.match

import kotlinx.serialization.json.JsonObject









data class TmdbImage(

    val filePath: String,

    val language: String?,
    val voteAverage: Double,
    val width: Int,
    val height: Int,
)


const val MAX_TMDB_STILLS = 12


const val TMDB_IMAGE_LANGUAGES = "zh,en,null"

fun mapTmdbImages(el: JsonObject): List<TmdbImage> = el["backdrops"].listOrEmpty().mapNotNull { it.obj() }.mapNotNull { b ->
    val path = (b["file_path"].takeUnless { it.isNullish() })?.jsString().orEmpty()
    if (path.isEmpty()) null else TmdbImage(
        filePath = path,
        language = if (b["iso_639_1"].isNullish()) null else b["iso_639_1"].jsString().ifEmpty { null },
        voteAverage = if (b["vote_average"].isNullish()) 0.0 else b["vote_average"].jsNumber().takeIf { it.isFinite() } ?: 0.0,
        width = if (b["width"].isNullish()) 0 else b["width"].asIntOr0(),
        height = if (b["height"].isNullish()) 0 else b["height"].asIntOr0(),
    )
}





fun pickTmdbBackdrops(images: List<TmdbImage>, max: Int = MAX_TMDB_STILLS): List<TmdbImage> =
    images.filter { it.filePath.isNotEmpty() && languageRank(it.language) < 9 }
        .sortedWith(compareBy<TmdbImage> { languageRank(it.language) }.thenByDescending { it.voteAverage }.thenByDescending { it.width })
        .take(max)

internal fun languageRank(language: String?): Int = when {
    language.isNullOrEmpty() -> 0
    language.equals("zh", ignoreCase = true) -> 1
    language.equals("en", ignoreCase = true) -> 2
    else -> 9
}