package com.gugaart.ui.subtitle

import com.gugaart.ui.danmaku.RelayHost
import com.gugaart.ui.danmaku.RelayResponse
import com.gugugaga.app.player.PlaybackReporting
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ExternalSubtitleTrack
import com.gugugaga.core.MediaStream
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.PlaybackState
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.SubtitleDelivery
import kotlinx.coroutines.CoroutineScope













data class LocalSubtitle(
    val itemId: String,
    val index: Int,
    val text: String,
    val format: SubFormat,
    val label: String,
    val lang: String?,

    val quiet: Boolean = false,
) {
    override fun toString(): String = "LocalSubtitle(item=$itemId, index=$index, format=$format, ${text.length} chars)"
}


expect fun subtitleLoopbackHost(): RelayHost?

object LocalSubtitles {
    const val BASE_INDEX = 9000
    const val MAX = 20

    @kotlin.concurrent.Volatile
    private var all: List<LocalSubtitle> = emptyList()

    @kotlin.concurrent.Volatile
    private var base: String? = null


    var hostFactory: () -> RelayHost? = { subtitleLoopbackHost() }

    fun of(itemId: String): List<LocalSubtitle> = all.filter { it.itemId == itemId && !it.quiet }


    fun quietOf(itemId: String): List<LocalSubtitle> = all.filter { it.itemId == itemId && it.quiet }


    fun find(index: Int): LocalSubtitle? = kotlin.math.abs(index).let { n -> all.firstOrNull { it.index == n } }


    fun promote(index: Int): LocalSubtitle? {
        val sub = find(index) ?: return null
        if (!sub.quiet) return sub
        val n = sub.copy(quiet = false)
        all = all.map { if (it.index == n.index) n else it }
        return n
    }


    fun add(itemId: String, text: String, format: SubFormat, label: String, lang: String?, quiet: Boolean = false): LocalSubtitle {
        val next = (all.maxOfOrNull { it.index } ?: (BASE_INDEX - 1)) + 1
        val sub = LocalSubtitle(itemId, next, text, format, label, lang, quiet)
        all = (all + sub).takeLast(MAX)
        return sub
    }

    fun clear() {
        all = emptyList()
    }


    fun replace(index: Int, text: String): LocalSubtitle? {
        val i = all.indexOfFirst { it.index == index }
        if (i < 0) return null
        val n = all[i].copy(text = text)
        all = all.toMutableList().also { it[i] = n }
        return n
    }


    fun urlOf(sub: LocalSubtitle): String? {
        val b = base ?: startHost() ?: return null

        return "$b/sub/${sub.index}.${sub.format.ext}?v=${sub.text.length}-${sub.text.hashCode().toUInt()}"
    }

    private fun startHost(): String? {
        val host = hostFactory() ?: return null
        return try {
            host.start { req ->
                val n = Regex("""^/sub/(\d+)\.\w+$""").find(req.target.substringBefore('?'))?.groupValues?.get(1)?.toIntOrNull()
                val sub = n?.let(::find)
                if (sub == null) RelayResponse(404, "not found", "text/plain; charset=utf-8")
                else RelayResponse(200, sub.text, if (sub.format == SubFormat.Srt) "application/x-subrip; charset=utf-8" else "text/x-ssa; charset=utf-8")
            }.also { base = it }
        } catch (_: Exception) {
            null
        }
    }
}





fun withLocalSubtitles(r: ResolvedPlayback, locals: List<LocalSubtitle>, urlOf: (LocalSubtitle) -> String?, wanted: Int?): ResolvedPlayback {
    val usable = locals.mapNotNull { s -> urlOf(s)?.let { s to it } }.filter { (s, _) -> r.mediaSource.mediaStreams.none { it.index == s.index } }
    if (usable.isEmpty()) return r
    val streams = usable.map { (s, url) ->
        MediaStream(
            index = s.index,
            type = "Subtitle",
            codec = if (s.format == SubFormat.Srt) "subrip" else s.format.ext,
            language = s.lang,
            title = s.label,
            displayTitle = s.label,
            isExternal = true,
            isTextSubtitleStream = true,
            supportsExternalStream = true,
            deliveryMethod = "External",
            deliveryUrl = url,
            deliveryFormat = s.format.ext,
        )
    }
    val tracks = usable.map { (s, url) -> ExternalSubtitleTrack(s.index, url, s.format.ext, s.lang, s.label, isForced = false, isDefault = false) }
    val source = r.mediaSource.copy(mediaStreams = r.mediaSource.mediaStreams + streams)
    val pick = wanted?.let { w -> streams.firstOrNull { it.index == w } }
    val track = pick?.let { p -> tracks.first { it.index == p.index } }
    return r.copy(
        mediaSource = source,
        externalSubtitles = r.externalSubtitles + tracks,
        subtitleStreamIndex = if (pick != null) pick.index else r.subtitleStreamIndex,
        subtitleDelivery = if (pick != null && track != null) SubtitleDelivery(index = pick.index, method = "External", stream = pick, url = track.url, format = track.format) else r.subtitleDelivery,
    )
}


fun withQuietSubtitles(r: ResolvedPlayback, quiet: List<LocalSubtitle>, urlOf: (LocalSubtitle) -> String?): ResolvedPlayback {
    if (quiet.isEmpty() || r.mediaSource.mediaStreams.any { it.type.equals("Subtitle", true) }) return r
    val tracks = quiet.mapNotNull { s -> urlOf(s)?.let { ExternalSubtitleTrack(-s.index, it, s.format.ext, s.lang, s.label, isForced = false, isDefault = false) } }
    return if (tracks.isEmpty()) r else r.copy(externalSubtitles = r.externalSubtitles + tracks)
}





class SubtitleAwareClient(private val inner: PlayerClient, private val ahead: SubtitleAhead? = null, private val waitMs: Long = 0) : PlayerClient by inner {
    private fun wantedOf(prefs: PlaybackPrefs): Int? = prefs.subtitleStreamIndex?.let { n ->
        when {
            n >= LocalSubtitles.BASE_INDEX -> n
            n <= -LocalSubtitles.BASE_INDEX -> LocalSubtitles.promote(n)?.index ?: -n
            else -> null
        }
    }


    private fun ask(prefs: PlaybackPrefs, wanted: Int?): PlaybackPrefs = if (wanted != null) prefs.copy(subtitleStreamIndex = -1) else prefs

    private fun dress(r: ResolvedPlayback, itemId: String, wanted: Int?): ResolvedPlayback =
        withQuietSubtitles(withLocalSubtitles(r, LocalSubtitles.of(itemId), LocalSubtitles::urlOf, wanted), LocalSubtitles.quietOf(itemId), LocalSubtitles::urlOf)


    internal suspend fun withAhead(r: ResolvedPlayback, itemId: String): ResolvedPlayback {
        ahead?.start(itemId)
        if (r.mediaSource.mediaStreams.none { it.type.equals("Subtitle", true) }) ahead?.awaitUntil(itemId, waitMs)
        return dress(r, itemId, null)
    }

    override suspend fun preparePlayback(prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback {
        ahead?.start(prefs.itemId)
        val wanted = wantedOf(prefs)
        val r = inner.preparePlayback(ask(prefs, wanted), caps)
        if (prefs.subtitleStreamIndex == null && r.mediaSource.mediaStreams.none { it.type.equals("Subtitle", true) }) ahead?.awaitUntil(prefs.itemId, waitMs)
        return dress(r, prefs.itemId, wanted)
    }

    override fun resolveUnprobedStrm(item: BaseItemDto, prefs: PlaybackPrefs, caps: PlaybackCapsPatch?): ResolvedPlayback? {
        ahead?.start(prefs.itemId)
        val wanted = wantedOf(prefs)
        return inner.resolveUnprobedStrm(item, ask(prefs, wanted), caps)?.let { dress(it, prefs.itemId, wanted) }
    }

    override fun createReporter(scope: CoroutineScope, resolved: ResolvedPlayback, getState: () -> PlaybackState): PlaybackReporting =

        inner.createReporter(scope, resolved) { getState().let { s -> if ((s.subtitleStreamIndex ?: 0) <= -LocalSubtitles.BASE_INDEX) s.copy(subtitleStreamIndex = -1) else s } }
}
