package com.gugaart.ui.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.artOf
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.plainWords
import com.gugaart.ui.player.resumeOf
import com.gugaart.ui.player.waitedItem
import com.gugaart.ui.tv.tv
import com.gugaart.ui.tvbox.LIVE_SITE
import com.gugaart.ui.tvbox.PanPlace
import com.gugaart.ui.tvbox.TvBoxDetails
import com.gugaart.ui.tvbox.TvBoxHistory
import com.gugaart.ui.tvbox.TvBoxHub
import com.gugaart.ui.tvbox.TvBoxIdentities
import com.gugaart.ui.tvbox.TvBoxPosters
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.TvBoxWatch
import com.gugaart.ui.tvbox.TvBoxArtwork
import com.gugaart.ui.tvbox.rememberLivePic
import com.gugaart.ui.tvbox.rememberTvBoxArtwork
import com.gugaart.ui.tvbox.rememberTvBoxPic
import com.gugaart.ui.tvbox.tvboxEpisodeNumber
import com.gugaart.ui.tvbox.tvboxKick
import com.gugaart.ui.tvbox.tvboxSeriesLike
import com.gugaart.ui.tvbox.tvboxTitleFacts
import com.gugaart.ui.tvbox.tvboxYear
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.BaseItemDto





@Immutable
internal data class TvOpeningFacts(
    val title: String, val kick: String, val episode: Int?, val art: Art, val episodeName: String? = null,

    val foreignLogo: Boolean = false,

    val mark: String? = null,
)

@Composable
internal fun rememberTvOpeningFacts(snap: PlayerSnapshot, art: Art): TvOpeningFacts {

    val item = openingItem(snap)
    val ref = remember(snap.itemId) { TvBoxRef.parse(snap.itemId) } ?: run {

        val name = snap.title.ifEmpty { LocalWideNav.current.tv.playedCard?.takeIf { it.id == RemoteRef.plain(snap.itemId) }?.displayName.orEmpty() }
        return remember(item, name, art) { embyFacts(item, name, art) }
    }
    val record = remember(ref, TvBoxHistory.entries) { TvBoxHistory.of(ref) }
    val detail = TvBoxDetails.get(ref)
    val official = TvBoxIdentities.of(ref)?.shown
    val searched = TvBoxDetails.titleOf(ref)
    val card = TvBoxDetails.knownName(ref) ?: snap.title
    val facts = remember(ref, item, record, detail, official, searched, card) { tvboxFacts(ref, item, record, detail, official, searched, card) }
    if (ref.site.startsWith(LIVE_SITE)) return facts.copy(mark = rememberTvBoxPic(detail?.pic))
    val look = rememberTvBoxArtwork(TvBoxIdentities.lookOf(ref))
    return facts.copy(art = rememberTvBoxArt(ref, facts.title, record, detail, art, look), foreignLogo = look?.chinese == false)
}


@Composable
internal fun rememberPlayedArt(snap: PlayerSnapshot, art: Art): Art = rememberTvOpeningFacts(snap, art).art


@Composable
internal fun openingItem(snap: PlayerSnapshot): BaseItemDto? {
    val g = LocalGraph.current
    return waitedItem(snap) ?: remember(snap.itemId) { g.queries.cachedItem(snap.itemId) }
}


@Composable
internal fun openingItemArt(item: BaseItemDto?): Art {
    val client = LocalGraph.current.session.session.collectAsState().value?.client
    return remember(item, client) { item?.let { client?.artOf(it) } ?: Art() }
}


private const val FROM_MIN_MS = 5_000L


internal fun openingFrom(ms: Long): String? = ms.takeIf { it > FROM_MIN_MS }?.let { "从 ${Rules.clock(it)} 继续播放" }




internal fun openingResumeMs(play: PlaySession, snap: PlayerSnapshot, item: BaseItemDto?): Long {

    val at = play.positionMs()
    if (snap.framedItemId == snap.itemId && snap.switching == null && at > 1_000) return at
    val startMs = play.asked?.takeIf { it.itemId == snap.itemId }?.startMs
    if (startMs == null && item == null) TvBoxRef.parse(snap.itemId)?.let(TvBoxHistory::positionMs)?.let { return it }
    return resumeOf(item, startMs)
}

private fun embyFacts(item: BaseItemDto?, title: String, art: Art): TvOpeningFacts {
    val kind = when (item?.type) {
        "Episode" -> "剧集"
        "Movie" -> "电影"
        else -> null
    }
    val genres = item?.genres?.map { Rules.genreZh(it) }?.filter { it.isNotEmpty() }?.distinct()?.take(3)?.joinToString(" ")?.takeIf { it.isNotEmpty() }
    return TvOpeningFacts(
        title = item?.let { it.seriesName?.trim()?.takeIf { s -> s.isNotEmpty() } ?: it.name.trim() } ?: title,
        kick = listOfNotNull(kind, genres, item?.productionYear?.toString()).joinToString(" · "),
        episode = item?.indexNumber,
        art = art,
        episodeName = item?.name,
    )
}






internal fun tvboxFacts(ref: TvBoxRef, item: BaseItemDto?, record: TvBoxWatch?, detail: TvVodDetail?, official: String?, searched: String?, card: String?): TvOpeningFacts {
    val live = ref.site.startsWith(LIVE_SITE)
    val raw = if (live) ref.vod else listOf(searched, record?.name, detail?.name, card, item?.seriesName ?: item?.name).firstOrNull { !it.isNullOrBlank() && it != ref.vod }.orEmpty()
    val named = tvboxTitleFacts(raw)
    val place = when {
        live -> "直播"
        PanPlace.parse(ref.site) != null -> "网盘"
        else -> null
    }

    val type = plainWords(tvboxKick(detail?.typeName ?: item?.genres?.firstOrNull(), null)).takeIf { it.isNotEmpty() }
    val series = item?.type == "Episode" || record?.episodeName != null ||
        detail != null && tvboxSeriesLike(detail)
    val kind = if (item == null && detail == null) null else if (series) "剧集" else "电影"
    val year = item?.productionYear ?: tvboxYear(detail?.year) ?: named.year
    val no = item?.indexNumber ?: when {
        place != null -> null
        ref.no != null -> com.gugaart.ui.tvbox.tvboxPlainNumber(ref.no).takeIf { series || ref.no > 1 }
        !series -> null
        else -> detail?.lines?.getOrNull(ref.line ?: 0)?.episodes?.getOrNull(ref.episode ?: 0)?.let { tvboxEpisodeNumber(it.name, ref.episode ?: 0) }
            ?: record?.takeIf { it.item == ref.item.routeId && it.line == (ref.line ?: 0) && it.episode == (ref.episode ?: 0) }?.no?.let { com.gugaart.ui.tvbox.tvboxPlainNumber(it) }
    }

    val recorded = record?.let { r ->
        val n = ref.no
        r.episodeName?.takeIf { n == null || r.no == n || com.gugaart.ui.tvbox.tvboxPartOf(n) == 0 && r.no?.let { com.gugaart.ui.tvbox.tvboxPlainNumber(it) } != n }
    }
    return TvOpeningFacts(
        title = plainWords(official?.takeIf { it.isNotBlank() } ?: if (live) raw else named.title),
        kick = if (place != null) place else listOfNotNull(type ?: kind, year?.toString()).joinToString(" · "),
        episode = no,
        art = Art(),

        episodeName = item?.name ?: recorded ?: ref.no?.takeIf { com.gugaart.ui.tvbox.tvboxPartOf(it) > 0 }?.let { com.gugaart.ui.tvbox.tvboxNumberLabel(it) },
    )
}





@Composable
private fun rememberTvBoxArt(ref: TvBoxRef, title: String, record: TvBoxWatch?, detail: TvVodDetail?, art: Art, look: TvBoxArtwork?): Art {
    if (art.backdrop != null) return if (art.logo != null || look?.logo == null) art else art.copy(logo = look.logo)
    val base = TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.api
    val first = rememberTvBoxPic(record?.pic, base)
    val later = rememberTvBoxPic(detail?.pic, base)
    val images = LocalGraph.current.images
    var kept by remember(ref.item) { mutableStateOf<String?>(null) }
    val want = kept
        ?: first?.takeIf { later == null || later == it || images.peek(it) != null }
        ?: later
        ?: remember(title) { TvBoxPosters.peek(title, tvboxTitleFacts(record?.name.orEmpty()).year, "tv") }
    val bmp = rememberImage(want)
    LaunchedEffect(bmp != null, want) { if (bmp != null) kept = want }

    val gone = rememberLivePic(remember(want) { listOfNotNull(want) }) >= (if (want == null) 0 else 1)
    val poster = if (gone) look?.poster ?: want else want
    return remember(poster, look) { Art(poster = poster, backdrop = look?.wide, logo = look?.logo) }
}
