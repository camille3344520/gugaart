package com.gugugaga.app.model

import com.gugugaga.core.BaseItemDto
import com.gugugaga.danmaku.match.MAX_TMDB_STILLS
import com.gugugaga.danmaku.match.TmdbImage
import com.gugugaga.danmaku.match.pickTmdbBackdrops








const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/"
const val TMDB_THUMB_SIZE = "w780"
const val TMDB_FULL_SIZE = "w1280"


data class TmdbTarget(val kind: String, val id: Int)


fun tmdbTarget(item: BaseItemDto): TmdbTarget? {
    val kind = tmdbMediaType(item.type) ?: return null
    val raw = item.providerIds.entries.firstOrNull { it.key.equals("tmdb", ignoreCase = true) }?.value?.trim().orEmpty()
    if (raw.isEmpty() || raw.any { it !in '0'..'9' }) return null
    val id = raw.toIntOrNull() ?: return null
    return TmdbTarget(kind, id)
}


fun needsTmdbStills(own: List<Still>): Boolean = own.none { it.kind != StillKind.Episode }


fun tmdbStills(images: List<TmdbImage>, max: Int = MAX_TMDB_STILLS): List<Still> =
    pickTmdbBackdrops(images, max).map { b ->
        val lang = b.language?.takeIf { it.isNotEmpty() }
        Still(
            key = "tmdb:${b.filePath}",
            kind = StillKind.Backdrop,
            src = TMDB_IMAGE_BASE + TMDB_FULL_SIZE + b.filePath,
            thumb = TMDB_IMAGE_BASE + TMDB_THUMB_SIZE + b.filePath,
            caption = if (lang == null) "TMDB" else "TMDB · ${lang.uppercase()}",
        )
    }