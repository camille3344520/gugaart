package com.gugugaga.app.media

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DurationStyle
import com.gugugaga.core.formatRuntime
import com.gugugaga.app.login.civilFromMillis
import com.gugugaga.core.hdrLabel
import com.gugugaga.core.parseIsoDateMs
import com.gugugaga.core.ticksToMs
import kotlin.math.floor
import kotlin.math.min






enum class MediaCardVariant { Poster, Thumb }


enum class CardImageKind { Landscape, Portrait }

data class MediaCardOptions(

    val subtitle: String? = null,

    val plain: Boolean = false,

    val imageWidth: Int? = null,
)

data class MediaCardModel(
    val title: String,
    val subtitle: String? = null,
    val image: String? = null,

    val progress: Double? = null,
    val unwatchedCount: Int? = null,
    val watched: Boolean = false,
    val badges: List<String> = emptyList(),
    val rating: Double? = null,

    val duration: String? = null,
) {

    val ratingText: String? get() = rating?.let(::fixed1)
}


fun fixed1(x: Double): String {
    val scaled = floor(x * 10 + 0.5).toLong()
    return "${scaled / 10}.${scaled % 10}"
}

private fun pad2(n: Int) = n.toString().padStart(2, '0')


fun episodeCode(item: BaseItemDto): String {
    val s = item.parentIndexNumber
    val e = item.indexNumber
    if (e == null) return if (s != null) "S${pad2(s)}" else ""
    val end = if (item.indexNumberEnd != null && item.indexNumberEnd != e) "-E${pad2(item.indexNumberEnd!!)}" else ""
    return "${if (s != null) "S${pad2(s)}" else ""}E${pad2(e)}$end"
}


fun watchProgress(item: BaseItemDto): Double? {
    val ud = item.userData ?: return null
    if (ud.played == true) return null
    val p: Double? = when {
        ud.playedPercentage != null && ud.playedPercentage!! > 0 -> ud.playedPercentage!! / 100
        (ud.playbackPositionTicks ?: 0L) > 0 && (item.runTimeTicks ?: 0L) > 0 -> ud.playbackPositionTicks!!.toDouble() / item.runTimeTicks!!
        else -> null
    }
    if (p == null || !p.isFinite() || p <= 0) return null
    return min(p, 0.995)
}


fun remainingText(item: BaseItemDto): String? {
    val p = watchProgress(item) ?: return null
    val total = item.runTimeTicks ?: return null
    if (total <= 0) return null
    val leftMs = ticksToMs(total) * (1 - p)
    return if (leftMs > 0) "剩余 ${formatRuntime((total * (1 - p)).toLong(), DurationStyle.Zh)}" else null
}


fun qualityBadges(item: BaseItemDto): List<String> {
    if (item.type != "Movie" && item.type != "Episode" && item.type != "Video" && item.type != "MusicVideo") return emptyList()
    val out = ArrayList<String>()
    val streams = item.mediaStreams.ifEmpty { item.mediaSources.firstOrNull()?.mediaStreams.orEmpty() }
    val video = streams.firstOrNull { it.type == "Video" }
    val width = item.width ?: video?.width ?: 0
    val height = item.height ?: video?.height ?: 0
    if (width >= 3400 || height >= 2000) out += "4K"
    val hdr = hdrLabel(video)
    if (hdr != null) out += when (hdr) {
        "Dolby Vision" -> "DV"
        "HDR10" -> "HDR"
        else -> hdr
    }
    return out
}


private fun yearOf(iso: String?): Int? = parseIsoDateMs(iso)?.let { civilFromMillis(it).first }

private fun seriesYears(item: BaseItemDto): String? {
    val start = item.productionYear ?: yearOf(item.premiereDate) ?: return null
    if (item.status == "Continuing") return "$start – 至今"
    val end = yearOf(item.endDate)
    return if (end != null && end != start) "$start – $end" else start.toString()
}


fun cardTexts(item: BaseItemDto): Pair<String, String?> {
    val name = item.name.ifEmpty { "未命名" }
    return when (item.type) {
        "Episode" -> {
            val code = episodeCode(item)


            val sub = if (!item.seriesName.isNullOrEmpty()) listOf(code, item.name).filter { it.isNotEmpty() }.joinToString(" · ") else code
            (item.seriesName?.takeIf { it.isNotEmpty() } ?: name) to sub.ifEmpty { null }
        }
        "Season" -> if (!item.seriesName.isNullOrEmpty()) item.seriesName!! to name else name to null
        "Series" -> name to seriesYears(item)
        "BoxSet" -> {
            val n = item.childCount ?: item.recursiveItemCount
            name to (if (n != null && n != 0) "$n 部" else null)
        }
        "Person" -> name to null
        else -> name to item.productionYear?.takeIf { it != 0 }?.toString()
    }
}


fun describeMediaCard(
    item: BaseItemDto,
    variant: MediaCardVariant,
    imageFor: (BaseItemDto, CardImageKind, Int) -> String?,
    opts: MediaCardOptions = MediaCardOptions(),
): MediaCardModel {
    val (title, subtitle) = cardTexts(item)
    val width = opts.imageWidth ?: if (variant == MediaCardVariant.Poster) 400 else 720

    val image = imageFor(item, if (variant == MediaCardVariant.Poster) CardImageKind.Portrait else CardImageKind.Landscape, width)
    val ud = item.userData
    val progress = watchProgress(item)
    val unplayed = ud?.unplayedItemCount ?: 0
    val folderish = item.type == "Series" || item.type == "Season" || item.type == "BoxSet"
    val unwatchedCount = if (folderish && unplayed > 0) unplayed else null
    val watched = ud?.played == true && unwatchedCount == null
    val showRating = !opts.plain && (item.communityRating ?: 0.0) > 0 && item.type != "Episode"
    val duration = if (variant == MediaCardVariant.Thumb) remainingText(item) ?: item.runTimeTicks?.takeIf { it != 0L }?.let { formatRuntime(it, DurationStyle.Zh) } else null
    return MediaCardModel(
        title = title,
        subtitle = (opts.subtitle ?: subtitle)?.ifEmpty { null },
        image = image,
        progress = progress,
        unwatchedCount = unwatchedCount,
        watched = watched,
        badges = if (opts.plain) emptyList() else qualityBadges(item),
        rating = if (showRating) floor(item.communityRating!! * 10 + 0.5) / 10 else null,
        duration = duration,
    )
}
