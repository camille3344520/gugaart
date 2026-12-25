package com.gugugaga.danmaku.match

import kotlinx.serialization.json.JsonObject









data class TmdbLogo(

    val filePath: String,

    val language: String?,
    val voteAverage: Double,
    val width: Int,
    val height: Int,
)


const val TMDB_LOGO_LANGUAGES = "zh,en,null"


fun mapTmdbLogos(el: JsonObject): List<TmdbLogo> = el["logos"].listOrEmpty().mapNotNull { it.obj() }.mapNotNull { b ->
    val path = (b["file_path"].takeUnless { it.isNullish() })?.jsString().orEmpty()
    if (path.isEmpty()) null else TmdbLogo(
        filePath = path,
        language = if (b["iso_639_1"].isNullish()) null else b["iso_639_1"].jsString().ifEmpty { null },
        voteAverage = if (b["vote_average"].isNullish()) 0.0 else b["vote_average"].jsNumber().takeIf { it.isFinite() } ?: 0.0,
        width = if (b["width"].isNullish()) 0 else b["width"].asIntOr0(),
        height = if (b["height"].isNullish()) 0 else b["height"].asIntOr0(),
    )
}








fun pickTmdbLogo(logos: List<TmdbLogo>): TmdbLogo? =
    logos.filter { it.filePath.isNotEmpty() && logoRank(it.language) < 9 }
        .sortedWith(compareBy<TmdbLogo> { logoRank(it.language) }.thenByDescending { it.voteAverage }.thenByDescending { it.width })
        .firstOrNull()

private fun logoRank(language: String?): Int = when {
    language.isNullOrEmpty() -> 2
    language.equals("zh", ignoreCase = true) -> 0
    language.equals("en", ignoreCase = true) -> 1
    else -> 9
}