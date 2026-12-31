package com.gugaart.ui.data

import androidx.compose.runtime.Immutable
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.BaseItemPerson
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.MediaSourceInfo
import kotlin.math.roundToInt


enum class Kind { Movie, Series, Season, Episode, BoxSet, Person, Other }

fun kindOf(type: String?): Kind = when (type) {

    "Movie", "Video", "MusicVideo" -> Kind.Movie
    "Series" -> Kind.Series
    "Season" -> Kind.Season
    "Episode" -> Kind.Episode
    "BoxSet" -> Kind.BoxSet
    "Person" -> Kind.Person
    else -> Kind.Other
}


@Immutable
data class Art(
    val poster: String? = null,
    val backdrop: String? = null,

    val thumb: String? = null,
    val logo: String? = null,

    val still: String? = null,
)





@Immutable
data class Title(
    val id: String,
    val kind: Kind,
    val name: String,
    val year: Int? = null,
    val genres: List<String> = emptyList(),

    val critic: Int? = null,

    val regions: List<String> = emptyList(),

    val rating: String? = null,
    val officialRating: String? = null,

    val status: String? = null,
    val art: Art = Art(),

    val overview: String = "",

    val lead: String? = null,
    val runtimeSec: Long? = null,

    val progress: Float = 0f,
    val positionSec: Long? = null,
    val played: Boolean = false,
    val favorite: Boolean = false,

    val count: Int? = null,

    val unplayed: Int? = null,

    val seriesId: String? = null,
    val seriesName: String? = null,
    val seasonNo: Int? = null,

    val episodeNo: Int? = null,
    val studios: List<String> = emptyList(),
    val people: List<Person> = emptyList(),
    val sources: List<MediaSourceInfo> = emptyList(),

    val premiere: String? = null,

    val originalTitle: String? = null,
    val sortName: String? = null,

    val providerIds: Map<String, String?> = emptyMap(),




    val unaired: Boolean = false,

    val extras: Int = 0,
) {

    val displayName: String get() = if (kind == Kind.Episode) seriesName ?: name else name


    fun kicker(lead: String? = null, tail: String? = null): List<String> =
        Rules.kicker(listOfNotNull(lead) + genres.take(if (lead != null) 2 else 3) + listOfNotNull(year?.toString(), tail))


    val pct: Int? get() = if (progress > 0f) (progress * 100).roundToInt().coerceIn(1, 99) else null
}


@Immutable
data class Person(
    val id: String,
    val name: String,

    val role: String? = null,

    val type: String? = null,
    val photo: String? = null,
)


@Immutable
data class Season(val id: String, val name: String, val number: Int?, val episodes: Int?, val unplayed: Int? = null)






fun episodeTotal(seasons: List<Season>): Int? {
    val counted = seasons.filter { it.number != null }.ifEmpty { seasons }
    if (counted.isEmpty() || counted.any { it.episodes == null }) return null
    return counted.sumOf { it.episodes ?: 0 }.takeIf { it > 0 }
}






fun Title.withEpisodeTotal(seasons: List<Season>): Title {
    val sum = episodeTotal(seasons)
    val unsure = seasons.any { it.number == null } && seasons.any { it.number != null }
    return copy(count = if (unsure) count ?: sum else sum ?: count)
}

private const val POSTER_W = 600
private const val BACKDROP_W = 1600
internal const val THUMB_W = 960
private const val LOGO_W = 900
private const val PHOTO_W = 360

private fun ticksToSec(t: Long?): Long? = Rules.ticksToSec(t)

private fun statusOf(raw: String?): String? = when (raw) {
    "Ended" -> "已完结"
    "Continuing" -> "连载中"
    else -> null
}







fun EmbyClient.backdropOf(item: BaseItemDto, maxWidth: Int = BACKDROP_W): String? =
    item.backdropImageTags.firstOrNull()?.takeIf { it.isNotEmpty() }?.let {
        imageUrl(item.id, ImageType.Backdrop, ImageUrlOptions(tag = it, index = 0, maxWidth = maxWidth))
    } ?: item.parentBackdropItemId?.takeIf { isOwnSeries(item, it) }?.let { pid ->
        item.parentBackdropImageTags.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { imageUrl(pid, ImageType.Backdrop, ImageUrlOptions(tag = it, index = 0, maxWidth = maxWidth)) }
    }





private fun isOwnSeries(item: BaseItemDto, parentId: String): Boolean =
    (item.type == "Episode" || item.type == "Season") && parentId.isNotEmpty() && (parentId == item.seriesId || parentId == item.seasonId)


fun EmbyClient.artOf(item: BaseItemDto): Art {
    val episode = item.type == "Episode"
    val still = if (episode && !item.imageTags["Primary"].isNullOrEmpty()) imageUrl(item.id, ImageType.Primary, ImageUrlOptions(tag = item.imageTags["Primary"], maxWidth = THUMB_W)) else null
    val backdrop = backdropOf(item)

    val thumb = if (episode) {
        still
            ?: item.parentThumbItemId?.takeIf { isOwnSeries(item, it) }?.let { id -> item.parentThumbImageTag?.takeIf { it.isNotEmpty() }?.let { imageUrl(id, ImageType.Thumb, ImageUrlOptions(tag = it, maxWidth = THUMB_W)) } }
            ?: backdrop
    } else {

        item.imageTags["Thumb"]?.takeIf { it.isNotEmpty() }?.let { imageUrl(item.id, ImageType.Thumb, ImageUrlOptions(tag = it, maxWidth = THUMB_W)) }
            ?: item.backdropImageTags.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { imageUrl(item.id, ImageType.Backdrop, ImageUrlOptions(tag = it, index = 0, maxWidth = THUMB_W)) }
    }
    val logo = item.imageTags["Logo"]?.takeIf { it.isNotEmpty() }?.let { imageUrl(item.id, ImageType.Logo, ImageUrlOptions(tag = it, maxWidth = LOGO_W)) }
        ?: item.parentLogoItemId?.takeIf { isOwnSeries(item, it) }?.let { id -> item.parentLogoImageTag?.takeIf { it.isNotEmpty() }?.let { imageUrl(id, ImageType.Logo, ImageUrlOptions(tag = it, maxWidth = LOGO_W)) } }
    return Art(
        poster = itemImage(item, ImageKind.Poster, ImageUrlOptions(maxWidth = POSTER_W)),
        backdrop = backdrop,
        thumb = thumb,
        logo = logo,
        still = still,
    )
}

fun EmbyClient.personOf(p: BaseItemPerson): Person =
    Person(id = p.id, name = p.name.trim(), role = p.role?.trim()?.takeIf { it.isNotEmpty() }, type = p.type, photo = personImage(p, ImageUrlOptions(maxWidth = PHOTO_W)))


fun EmbyClient.titleOf(item: BaseItemDto): Title {
    val kind = kindOf(item.type)
    val ud = item.userData
    val runtime = ticksToSec(item.runTimeTicks)
    val progress = when {
        ud?.playedPercentage != null && ud.playedPercentage!! > 0 -> (ud.playedPercentage!! / 100.0).toFloat().coerceIn(0f, 1f)
        else -> Rules.progress(ud?.playbackPositionTicks, item.runTimeTicks)
    }
    val art = if (kind == Kind.Person) Art(poster = personImage(item.id, item.imageTags["Primary"], ImageUrlOptions(maxWidth = 2000))) else artOf(item)
    return Title(
        id = item.id,
        kind = kind,
        name = item.name.trim(),
        year = item.productionYear,
        genres = item.genres.map { Rules.genreZh(it) }.filter { it.isNotEmpty() }.distinct(),
        rating = Rules.rating(item.communityRating),
        critic = Rules.critic(item.criticRating),
        regions = item.productionLocations.map { com.gugaart.ui.screens.wall.regionName(it) }.filter { it.isNotEmpty() }.distinct(),
        officialRating = item.officialRating?.trim()?.takeIf { it.isNotEmpty() },
        status = statusOf(item.status),
        art = art,
        overview = Rules.cleanOverview(item.overview),
        lead = Rules.lead(item.taglines, item.overview),
        runtimeSec = runtime,
        progress = if (ud?.played == true && (ud.playbackPositionTicks ?: 0) <= 0) 0f else progress,
        positionSec = ticksToSec(ud?.playbackPositionTicks),
        played = ud?.played == true,
        favorite = ud?.isFavorite == true,
        count = when (kind) {

            Kind.Series -> item.recursiveItemCount

            Kind.BoxSet -> item.childCount ?: item.recursiveItemCount
            else -> item.recursiveItemCount ?: item.childCount
        },
        unplayed = ud?.unplayedItemCount,
        seriesId = item.seriesId,
        seriesName = item.seriesName?.trim()?.takeIf { it.isNotEmpty() },
        seasonNo = item.parentIndexNumber,
        episodeNo = item.indexNumber,
        studios = item.studios.map { it.name.orEmpty().trim() }.filter { it.isNotEmpty() },
        people = item.people.map { personOf(it) },
        sources = item.mediaSources,
        premiere = item.premiereDate,
        originalTitle = item.originalTitle?.trim()?.takeIf { it.isNotEmpty() },
        sortName = item.sortName?.trim()?.takeIf { it.isNotEmpty() },
        providerIds = item.providerIds,
        unaired = item.locationType == "Virtual",
        extras = (item.localTrailerCount ?: 0) + (item.specialFeatureCount ?: 0),
    )
}

fun BaseItemDto.toSeason(): Season = Season(
    id = id,
    name = name.trim(),
    number = indexNumber,
    episodes = childCount ?: recursiveItemCount,
    unplayed = userData?.unplayedItemCount,
)
