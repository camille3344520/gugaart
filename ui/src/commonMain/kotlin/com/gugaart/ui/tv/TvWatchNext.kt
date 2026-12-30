package com.gugaart.ui.tv

import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title





data class WatchNextEntry(
    val key: String,
    val itemId: String,
    val episode: Boolean,

    val title: String,

    val episodeTitle: String?,
    val season: Int?,
    val episodeNo: Int?,
    val image: String?,

    val wide: Boolean,
    val positionMs: Long,
    val durationMs: Long?,

    val engagedAtMs: Long,
)





object TvWatchNext {
    const val MAX = 10
    var host: ((entries: List<WatchNextEntry>) -> Unit)? = null

    private var lastSent: List<WatchNextEntry>? = null


    fun sync(account: String, resume: List<Title>, nowMs: Long) {
        val h = host ?: return
        val entries = watchNextEntries(account, resume, nowMs)
        val prev = lastSent
        if (prev != null && prev.map { it.copy(engagedAtMs = 0) } == entries.map { it.copy(engagedAtMs = 0) }) return
        lastSent = entries
        h(entries)
    }


    fun forget() {
        lastSent = null
        host?.invoke(emptyList())
    }


    fun reset() {
        lastSent = null
    }


    fun parseKey(key: String?): Pair<String, String>? {
        val parts = key?.split('|') ?: return null
        if (parts.size != 3 || parts.any { it.isBlank() }) return null
        return "${parts[0]}|${parts[1]}" to parts[2]
    }
}


fun withoutToken(url: String?): String? {
    if (url == null) return null
    val q = url.indexOf('?')
    if (q < 0) return url
    val kept = url.substring(q + 1).split('&').filter { p ->
        val k = p.substringBefore('=').lowercase()
        k.isNotEmpty() && k != "api_key" && k != "apikey" && k != "x-emby-token"
    }
    return url.substring(0, q) + if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
}





fun watchNextEntries(account: String, resume: List<Title>, nowMs: Long): List<WatchNextEntry> =
    resume.asSequence()
        .filter { (it.kind == Kind.Movie || it.kind == Kind.Episode) && !it.played }
        .distinctBy { it.id }
        .take(TvWatchNext.MAX)
        .mapIndexed { i, t ->
            val ep = t.kind == Kind.Episode
            val wide = t.art.thumb ?: t.art.backdrop
            WatchNextEntry(
                key = "$account|${t.id}",
                itemId = t.id,
                episode = ep,
                title = if (ep) t.seriesName?.takeIf { it.isNotBlank() } ?: t.name else t.name,
                episodeTitle = if (ep) t.name else null,
                season = if (ep) t.seasonNo else null,
                episodeNo = if (ep) t.episodeNo else null,
                image = withoutToken(wide ?: t.art.poster),
                wide = wide != null,
                positionMs = (t.positionSec ?: 0L) * 1000L,
                durationMs = t.runtimeSec?.let { it * 1000L },
                engagedAtMs = nowMs - i * 1000L,
            )
        }
        .toList()
