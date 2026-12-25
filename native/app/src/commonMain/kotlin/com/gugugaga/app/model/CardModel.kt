package com.gugugaga.app.model

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DurationStyle
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ImageRef
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.UrlContext
import com.gugugaga.core.buildImageUrl
import com.gugugaga.core.formatDuration
import com.gugugaga.core.formatRuntime
import com.gugugaga.core.hdrLabel
import com.gugugaga.core.itemImageUrl
import com.gugugaga.core.parseIsoDateMs
import com.gugugaga.core.resolveItemImage
import kotlin.math.floor
import kotlin.math.min






enum class MediaCardVariant { Poster, Thumb, Wide }

private fun pad2(n: Int): String = n.toString().padStart(2, '0')


internal fun jsRound(x: Double): Long = floor(x + 0.5).toLong()





internal fun jsToFixed(x: Double, digits: Int): String {
    require(digits in 0..2)
    var scale = 1L
    repeat(digits) { scale *= 10 }
    val bits = x.toRawBits()
    val exp = ((bits ushr 52) and 0x7FF).toInt()
    var mant = bits and 0xFFFFFFFFFFFFFL
    if (exp != 0) mant = mant or (1L shl 52)
    val e = (if (exp == 0) 1 else exp) - 1075
    val scaled: Long = when {
        x <= 0.0 -> 0L
        e >= 0 -> if (e > 3) Long.MAX_VALUE / 2 else (mant shl e) * scale
        -e > 62 -> 0L
        else -> {
            val num = mant * scale
            val den = 1L shl (-e)
            (num + den / 2) / den
        }
    }
    val s = scaled.toString().padStart(digits + 1, '0')
    return if (digits == 0) s else s.substring(0, s.length - digits) + "." + s.substring(s.length - digits)
}


fun episodeCode(parentIndex: Int?, index: Int?, indexEnd: Int?): String {
    val s = parentIndex
    val e = index
    if (e == null) return if (s != null) "S${pad2(s)}" else ""
    val end = if (indexEnd != null && indexEnd != e) "-E${pad2(indexEnd)}" else ""
    return "${if (s != null) "S${pad2(s)}" else ""}E${pad2(e)}$end"
}

fun episodeCode(item: BaseItemDto): String = episodeCode(item.parentIndexNumber, item.indexNumber, item.indexNumberEnd)


fun watchProgress(item: BaseItemDto): Double? {
    val ud = item.userData
    if (ud == null || ud.played == true) return null
    val pct = ud.playedPercentage
    val pos = ud.playbackPositionTicks
    val total = item.runTimeTicks
    val p: Double? = when {
        pct != null && pct > 0 -> pct / 100
        pos != null && pos != 0L && total != null && total > 0 -> pos.toDouble() / total
        else -> null
    }
    if (p == null || !p.isFinite() || p <= 0) return null
    return min(p, 0.995)
}


fun remainingText(item: BaseItemDto): String? {
    val p = watchProgress(item) ?: return null
    val total = item.runTimeTicks ?: return null
    if (total == 0L) return null
    val leftMs = jsRound(total / 10_000.0) * (1 - p)
    if (leftMs <= 0) return null
    return "剩余 ${formatDuration(jsRound(total * (1 - p) / 10_000.0), DurationStyle.Zh)}"
}


fun qualityBadges(item: BaseItemDto): List<String> {
    val t = item.type
    if (t != "Movie" && t != "Episode" && t != "Video" && t != "MusicVideo") return emptyList()
    val out = ArrayList<String>()
    val streams = item.mediaStreams.ifEmpty { item.mediaSources.firstOrNull()?.mediaStreams ?: emptyList() }
    val video = streams.firstOrNull { it.type == "Video" }
    val width = item.width ?: video?.width ?: 0
    val height = item.height ?: video?.height ?: 0
    if (width >= 3400 || height >= 2000) out.add("4K")
    val hdr = hdrLabel(video)
    if (hdr != null) out.add(if (hdr == "Dolby Vision") "DV" else if (hdr == "HDR10") "HDR" else hdr)
    return out
}

private fun floorDiv(a: Long, b: Long): Long {
    val q = a / b
    return if (a % b != 0L && ((a < 0) != (b < 0))) q - 1 else q
}


internal fun yearOfMs(ms: Long): Int {
    val days = floorDiv(ms, 86_400_000L)
    val z = days + 719468
    val era = floorDiv(z, 146097L)
    val doe = (z - era * 146097).toInt()
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val m = if (mp < 10) mp + 3 else mp - 9
    return (if (m <= 2) y + 1 else y).toInt()
}

private fun yearOfDate(date: String?): Int? = parseIsoDateMs(date)?.let { yearOfMs(it) }


fun premiereYear(item: BaseItemDto): Int? = yearOfDate(item.premiereDate)

private fun seriesYears(item: BaseItemDto): String? {
    val start = item.productionYear?.takeIf { it != 0 } ?: premiereYear(item) ?: return null
    if (item.status == "Continuing") return "$start – 至今"
    val end = yearOfDate(item.endDate)
    return if (end != null && end != start) "$start – $end" else start.toString()
}

data class CardTexts(val title: String, val subtitle: String? = null)


fun cardTexts(item: BaseItemDto): CardTexts {
    val name = item.name.ifEmpty { "未命名" }
    return when (item.type) {
        "Episode" -> {
            val code = episodeCode(item)

            val sub = if (!item.seriesName.isNullOrEmpty()) listOf(code, item.name).filter { it.isNotEmpty() }.joinToString(" · ") else code
            CardTexts(item.seriesName?.takeIf { it.isNotEmpty() } ?: name, sub.takeIf { it.isNotEmpty() })
        }
        "Season" -> if (!item.seriesName.isNullOrEmpty()) CardTexts(item.seriesName!!, name) else CardTexts(name)
        "Series" -> CardTexts(name, seriesYears(item))
        "BoxSet" -> {
            val n = item.childCount?.takeIf { it != 0 } ?: item.recursiveItemCount?.takeIf { it != 0 }
            CardTexts(name, n?.let { "$it 部" })
        }
        "Person" -> CardTexts(name)
        else -> CardTexts(name, item.productionYear?.takeIf { it != 0 }?.toString())
    }
}


sealed interface CardImageKind {
    data object Landscape : CardImageKind
    data object Portrait : CardImageKind
    data class Core(val kind: ImageKind) : CardImageKind
}


typealias ItemImageResolver = (BaseItemDto, CardImageKind, Int?) -> String?

data class MediaCardOptions(

    val imageWidth: Int? = null,
    val subtitle: String? = null,

    val plain: Boolean = false,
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
)


fun describeMediaCard(item: BaseItemDto, variant: MediaCardVariant, imageFor: ItemImageResolver, opts: MediaCardOptions = MediaCardOptions()): MediaCardModel {
    val (title, subtitle) = cardTexts(item)
    val width = opts.imageWidth ?: if (variant == MediaCardVariant.Poster) 400 else 720
    val image = imageFor(item, if (variant == MediaCardVariant.Poster) CardImageKind.Portrait else CardImageKind.Landscape, width)
    val ud = item.userData
    val progress = watchProgress(item)
    val unplayed = ud?.unplayedItemCount ?: 0
    val folderish = item.type == "Series" || item.type == "Season" || item.type == "BoxSet"
    val unwatchedCount = if (folderish && unplayed > 0) unplayed else null
    val watched = ud?.played == true && unwatchedCount == null
    val cr = item.communityRating
    val showRating = !opts.plain && cr != null && cr > 0 && item.type != "Episode"
    var duration: String? = null
    if (variant == MediaCardVariant.Thumb) duration = remainingText(item) ?: item.runTimeTicks?.takeIf { it != 0L }?.let { formatRuntime(it, DurationStyle.Zh) }
    return MediaCardModel(
        title = title,
        subtitle = opts.subtitle ?: subtitle,
        image = image,
        progress = progress,
        unwatchedCount = unwatchedCount,
        watched = watched,
        badges = if (opts.plain) emptyList() else qualityBadges(item),
        rating = if (showRating) jsRound(cr!! * 10) / 10.0 else null,
        duration = duration,
    )
}







data class WideCardModel(
    val title: String,
    val meta: String,
    val overview: String,
    val progress: Double? = null,
    val remaining: String? = null,
    val rating: Double? = null,
)

private const val SEP = " · "


fun yearGenreLine(item: BaseItemDto): String {
    val year = item.productionYear?.takeIf { it != 0 } ?: premiereYear(item)
    val genres = item.genres.take(2).joinToString(" / ")
    return listOf(year?.toString() ?: "", genres).filter { it.isNotEmpty() }.joinToString(SEP)
}

fun describeWideCard(item: BaseItemDto): WideCardModel {
    val isEpisode = item.type == "Episode"
    val title = (if (isEpisode) item.seriesName else null)?.takeIf { it.isNotEmpty() } ?: item.name.ifEmpty { "未命名" }
    val meta = if (isEpisode) listOf(episodeCode(item), if (!item.seriesName.isNullOrEmpty()) item.name else "").filter { it.isNotEmpty() }.joinToString(SEP) else yearGenreLine(item)
    val progress = watchProgress(item)
    val remaining = remainingText(item)
    val overview = (item.overview ?: "").replace(Regex("\\s+"), " ").trim()
    val cr = item.communityRating
    val rating = if (progress == null && !isEpisode && cr != null && cr > 0) jsRound(cr * 10) / 10.0 else null
    return WideCardModel(title, meta, overview, progress, remaining, rating)
}










private fun ref(itemId: String?, type: ImageType, tag: String?, index: Int? = null): ImageRef? =
    if (!itemId.isNullOrEmpty() && !tag.isNullOrEmpty()) ImageRef(itemId, type, tag, index) else null

private fun thumbOnlyRef(item: BaseItemDto): ImageRef? =
    ref(item.id, ImageType.Thumb, item.imageTags["Thumb"])
        ?: ref(item.parentThumbItemId, ImageType.Thumb, item.parentThumbImageTag)
        ?: ref(item.seriesId, ImageType.Thumb, item.seriesThumbImageTag)

fun landscapeRef(item: BaseItemDto): ImageRef? = thumbOnlyRef(item) ?: resolveItemImage(item, ImageKind.Backdrop) ?: resolveItemImage(item, ImageKind.Primary)
fun portraitRef(item: BaseItemDto): ImageRef? = resolveItemImage(item, ImageKind.Poster) ?: resolveItemImage(item, ImageKind.Backdrop)
fun heroRef(item: BaseItemDto, landscape: Boolean): ImageRef? =
    if (landscape) resolveItemImage(item, ImageKind.Backdrop) ?: resolveItemImage(item, ImageKind.Primary) else portraitRef(item)
fun coverRef(item: BaseItemDto): ImageRef? = resolveItemImage(item, ImageKind.Backdrop) ?: resolveItemImage(item, ImageKind.Primary) ?: resolveItemImage(item, ImageKind.Poster)

fun refUrl(ctx: UrlContext, r: ImageRef, opts: ImageUrlOptions = ImageUrlOptions()): String =
    buildImageUrl(ctx, r.itemId, r.type, opts.copy(tag = r.tag, index = r.index))

fun landscapeUrl(ctx: UrlContext, item: BaseItemDto, opts: ImageUrlOptions = ImageUrlOptions()): String? = landscapeRef(item)?.let { refUrl(ctx, it, opts) }
fun portraitUrl(ctx: UrlContext, item: BaseItemDto, opts: ImageUrlOptions = ImageUrlOptions()): String? = portraitRef(item)?.let { refUrl(ctx, it, opts) }

data class HeroImage(val url: String, val type: ImageType)





fun heroImage(ctx: UrlContext, item: BaseItemDto, landscape: Boolean, width: Int): HeroImage? {
    val r = heroRef(item, landscape) ?: return null
    val w = if (r.type == ImageType.Backdrop) width else min(width, 640)
    return HeroImage(refUrl(ctx, r, ImageUrlOptions(maxWidth = w)), r.type)
}


fun coverUrl(ctx: UrlContext, item: BaseItemDto): String? {
    val r = coverRef(item) ?: return null
    return refUrl(ctx, r, ImageUrlOptions(maxWidth = if (r.type == ImageType.Backdrop) 640 else 360, quality = 70))
}


fun cardImageResolver(ctx: UrlContext): ItemImageResolver = { item, kind, w ->
    val o = ImageUrlOptions(maxWidth = w)
    when (kind) {
        CardImageKind.Landscape -> landscapeUrl(ctx, item, o)
        CardImageKind.Portrait -> portraitUrl(ctx, item, o)
        is CardImageKind.Core -> itemImageUrl(ctx, item, kind.kind, o)
    }
}


fun interface Rng {
    fun next(): Double
}


fun <T> shuffle(items: List<T>, rng: Rng): List<T> {
    val out = items.toMutableList()
    for (i in out.size - 1 downTo 1) {
        val j = min(i, floor(rng.next() * (i + 1)).toInt())
        val t = out[i]
        out[i] = out[j]
        out[j] = t
    }
    return out
}
