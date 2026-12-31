package com.gugaart.ui.tvbox

import com.gugaart.tvbox.TvVodDetail
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.core.SeriesSeasonFacts
import com.gugugaga.core.toDanmakuMatchInput
import com.gugugaga.core.withSeasonFacts



















suspend fun tvboxDanmakuMatchInput(client: PlayerClient, itemId: String): DanmakuMatchInput {
    val item = tvboxKnownItem(client, itemId)
    val ref = TvBoxRef.parse(itemId) ?: return toDanmakuMatchInput(item)
    val d = TvBoxDetails.get(ref) ?: return toDanmakuMatchInput(item)

    val known = TvBoxIdentities.of(ref)
    if (ref.no != null) return tvboxDanmakuInput(item, d, 0, known = known, regular = TvBoxWorks.listAsync(ref.item).episodes.distinctBy { tvboxPlainNumber(it.number) }.size.takeIf { it > 0 })
    val line = (ref.line ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))
    return tvboxDanmakuInput(item, d, line, known = known)
}


internal fun tvboxSeasonFacts(itemId: String): com.gugaart.ui.player.SeasonFacts? = TvBoxRef.parse(itemId)?.let(TvBoxIdentities::of)?.takeIf { it.kind == "tv" && it.counts.isNotEmpty() }?.let {
    com.gugaart.ui.player.SeasonFacts(it.years[it.season], it.episodes, it.counts.keys.maxOrNull(), it.seasonName)
}





internal fun tvboxDanmakuInput(item: BaseItemDto, d: TvVodDetail?, line: Int, regular: Int? = null, known: TvBoxIdentity? = null): DanmakuMatchInput {
    if (item.type != "Episode" || d == null) return toDanmakuMatchInput(item)
    val season = item.parentIndexNumber ?: 1

    if (season != 1) return toDanmakuMatchInput(item).let { if ((known?.counts?.size ?: 0) > 1) it.withSeasonFacts(SeriesSeasonFacts(known!!.counts, known.years)) else it }
    val year = item.productionYear?.takeIf { it in 1900..2100 }
    val names = d.lines.getOrNull(line)?.episodes.orEmpty().map { it.name }
    val count = tvboxTotalEpisodes(d.remarks) ?: (regular ?: tvboxRegularCount(names)).takeIf { it >= 2 }

    val series = BaseItemDto(
        id = item.seriesId.orEmpty(),
        name = item.seriesName ?: item.name,
        type = "Series",
        productionYear = year,
        genres = item.genres,
    )
    return toDanmakuMatchInput(item, series).withSeasonFacts(
        SeriesSeasonFacts(
            episodes = count?.let { mapOf(1 to it) }.orEmpty(),
            years = year?.let { mapOf(1 to it) }.orEmpty(),
        ),
    )
}
