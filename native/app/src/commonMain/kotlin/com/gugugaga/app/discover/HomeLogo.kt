package com.gugugaga.app.discover

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive












internal data class HomeLogo(

    val filePath: String,

    val language: String?,
    val voteAverage: Double,
    val width: Int,
    val height: Int,
)

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.num(key: String): Double {
    val p = this[key] as? JsonPrimitive ?: return 0.0
    if (p.isString) return 0.0
    return p.content.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
}





internal fun parseHomeLogos(json: JsonObject): List<HomeLogo> = (json["logos"] as? JsonArray).orEmpty()
    .mapNotNull { it as? JsonObject }
    .mapNotNull { entry ->
        val path = entry.str("file_path").orEmpty()
        if (path.isEmpty()) return@mapNotNull null
        HomeLogo(
            filePath = path,
            language = entry.str("iso_639_1").orEmpty().ifEmpty { null },
            voteAverage = entry.num("vote_average"),
            width = entry.num("width").toInt(),
            height = entry.num("height").toInt(),
        )
    }


private fun logoRank(language: String?): Int = when {
    language.isNullOrEmpty() -> 2
    language.equals("zh", ignoreCase = true) -> 0
    language.equals("en", ignoreCase = true) -> 1
    else -> 9
}





internal fun pickHomeLogo(logos: List<HomeLogo>): HomeLogo? =
    logos.filter { it.filePath.isNotEmpty() && logoRank(it.language) < 9 }
        .sortedWith(compareBy<HomeLogo> { logoRank(it.language) }.thenByDescending { it.voteAverage }.thenByDescending { it.width })
        .firstOrNull()