package com.gugugaga.app.media

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ImageRef
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.UrlContext
import com.gugugaga.core.buildImageUrl
import com.gugugaga.core.resolveItemImage













private fun ref(itemId: String?, type: ImageType, tag: String?, index: Int? = null): ImageRef? =
    if (itemId.isNullOrEmpty() || tag.isNullOrEmpty()) null else ImageRef(itemId, type, tag, index)

private fun backdropRef(item: BaseItemDto): ImageRef? = resolveItemImage(item, ImageKind.Backdrop)
private fun primaryRef(item: BaseItemDto): ImageRef? = resolveItemImage(item, ImageKind.Primary)
private fun posterRef(item: BaseItemDto): ImageRef? = resolveItemImage(item, ImageKind.Poster)


private fun thumbOnlyRef(item: BaseItemDto): ImageRef? =
    ref(item.id, ImageType.Thumb, item.imageTags["Thumb"])
        ?: ref(item.parentThumbItemId, ImageType.Thumb, item.parentThumbImageTag)
        ?: ref(item.seriesId, ImageType.Thumb, item.seriesThumbImageTag)






fun landscapeRef(item: BaseItemDto): ImageRef? =
    (if (item.type == "Episode") ref(item.id, ImageType.Primary, item.imageTags["Primary"]) else null)
        ?: thumbOnlyRef(item) ?: backdropRef(item) ?: primaryRef(item)


fun portraitRef(item: BaseItemDto): ImageRef? = posterRef(item) ?: backdropRef(item)


fun heroRef(item: BaseItemDto, landscape: Boolean): ImageRef? =
    if (landscape) backdropRef(item) ?: primaryRef(item) else portraitRef(item)


fun coverRef(item: BaseItemDto): ImageRef? = backdropRef(item) ?: primaryRef(item) ?: posterRef(item)









fun landscapeRefs(item: BaseItemDto): List<ImageRef> = listOfNotNull(
    landscapeRef(item),
    ref(item.id, ImageType.Thumb, item.imageTags["Thumb"]),
    ref(item.parentThumbItemId, ImageType.Thumb, item.parentThumbImageTag),
    ref(item.seriesId, ImageType.Thumb, item.seriesThumbImageTag),
    ref(item.id, ImageType.Backdrop, item.backdropImageTags.firstOrNull(), 0),
    ref(item.parentBackdropItemId, ImageType.Backdrop, item.parentBackdropImageTags.firstOrNull(), 0),
    ref(item.id, ImageType.Primary, item.imageTags["Primary"]),
    ref(item.seriesId, ImageType.Primary, item.seriesPrimaryImageTag),
    ref(item.parentPrimaryImageItemId, ImageType.Primary, item.parentPrimaryImageTag),
).distinct()


fun portraitRefs(item: BaseItemDto): List<ImageRef> = listOfNotNull(
    portraitRef(item),
    ref(item.id, ImageType.Primary, item.imageTags["Primary"]),
    ref(item.seriesId, ImageType.Primary, item.seriesPrimaryImageTag),
    ref(item.parentPrimaryImageItemId, ImageType.Primary, item.parentPrimaryImageTag),
    ref(item.id, ImageType.Backdrop, item.backdropImageTags.firstOrNull(), 0),
    ref(item.parentBackdropItemId, ImageType.Backdrop, item.parentBackdropImageTags.firstOrNull(), 0),
    ref(item.id, ImageType.Thumb, item.imageTags["Thumb"]),
).distinct()


fun refUrl(ctx: UrlContext, r: ImageRef, opts: ImageUrlOptions = ImageUrlOptions()): String =
    buildImageUrl(ctx, r.itemId, r.type, opts.copy(tag = r.tag, index = r.index))

fun landscapeUrl(ctx: UrlContext, item: BaseItemDto, opts: ImageUrlOptions = ImageUrlOptions()): String? = landscapeRef(item)?.let { refUrl(ctx, it, opts) }

fun portraitUrl(ctx: UrlContext, item: BaseItemDto, opts: ImageUrlOptions = ImageUrlOptions()): String? = portraitRef(item)?.let { refUrl(ctx, it, opts) }


fun coverUrl(ctx: UrlContext, item: BaseItemDto): String? {
    val r = coverRef(item) ?: return null
    return refUrl(ctx, r, ImageSizes.cover(r.type == ImageType.Backdrop))
}

fun landscapeUrls(ctx: UrlContext, item: BaseItemDto, opts: ImageUrlOptions = ImageUrlOptions()): List<String> = landscapeRefs(item).map { refUrl(ctx, it, opts) }

fun portraitUrls(ctx: UrlContext, item: BaseItemDto, opts: ImageUrlOptions = ImageUrlOptions()): List<String> = portraitRefs(item).map { refUrl(ctx, it, opts) }
















fun heroArtRefs(item: BaseItemDto, series: BaseItemDto? = null, backdropIndex: Int? = null): List<ImageRef> {
    fun of(target: BaseItemDto?, type: ImageType): ImageRef? = when {
        target == null -> null
        type == ImageType.Backdrop -> ref(target.id, type, target.backdropImageTags.firstOrNull(), 0)
        else -> ref(target.id, type, target.imageTags[type.name])
    }
    fun orderedBackdrops(targetId: String?, tags: List<String>): List<ImageRef> {
        if (targetId.isNullOrEmpty() || tags.isEmpty()) return emptyList()
        val count = tags.size
        val pick = if (backdropIndex != null && count > 0) ((backdropIndex % count) + count) % count else 0
        val ordered = mutableListOf<Int>()
        ordered.add(pick)
        for (i in 0 until count) if (i != pick) ordered.add(i)
        return ordered.mapNotNull { i -> ref(targetId, ImageType.Backdrop, tags.getOrNull(i), i) }
    }
    val parentBackdrops = if (!item.parentBackdropItemId.isNullOrEmpty() && item.parentBackdropImageTags.isNotEmpty()) {
        orderedBackdrops(item.parentBackdropItemId, item.parentBackdropImageTags)
    } else {
        listOfNotNull(ref(item.parentBackdropItemId, ImageType.Backdrop, item.parentBackdropImageTags.firstOrNull(), 0))
    }
    val parentThumb = ref(item.parentThumbItemId, ImageType.Thumb, item.parentThumbImageTag)
    val seriesBackdrops = if (series != null && series.backdropImageTags.isNotEmpty()) {
        orderedBackdrops(series.id, series.backdropImageTags)
    } else {
        listOfNotNull(of(series, ImageType.Backdrop))
    }
    val seriesThumb = of(series, ImageType.Thumb) ?: ref(item.seriesId, ImageType.Thumb, item.seriesThumbImageTag)
    val ownBackdrops = if (item.backdropImageTags.isNotEmpty()) {
        orderedBackdrops(item.id, item.backdropImageTags)
    } else {
        listOfNotNull(ref(item.id, ImageType.Backdrop, item.imageTags[ImageType.Backdrop.name], 0))
    }
    val ownThumb = ref(item.id, ImageType.Thumb, item.imageTags[ImageType.Thumb.name])
    val ownPrimary = ref(item.id, ImageType.Primary, item.imageTags[ImageType.Primary.name])

    val refs = when (item.type) {




        "Episode" -> listOfNotNull(ownPrimary, ownThumb) + parentBackdrops + seriesBackdrops + listOfNotNull(parentThumb, seriesThumb)
        "Season" -> ownBackdrops + listOfNotNull(ownThumb) + parentBackdrops + seriesBackdrops + listOfNotNull(seriesThumb)
        else -> ownBackdrops + parentBackdrops + listOfNotNull(ownThumb, parentThumb)
    }
    return refs.distinct()
}


fun episodeStillRefs(item: BaseItemDto, series: BaseItemDto? = null): List<ImageRef> {
    val ownPrimary = ref(item.id, ImageType.Primary, item.imageTags[ImageType.Primary.name])
    val ownThumb = ref(item.id, ImageType.Thumb, item.imageTags[ImageType.Thumb.name])
    return (listOfNotNull(ownPrimary, ownThumb) + heroArtRefs(item, series)).distinct()
}


fun episodeStillUrls(ctx: UrlContext, item: BaseItemDto, series: BaseItemDto? = null, opts: ImageUrlOptions = ImageUrlOptions()): List<String> =
    episodeStillRefs(item, series).map { refUrl(ctx, it, opts) }


fun heroArtUrls(ctx: UrlContext, item: BaseItemDto, series: BaseItemDto? = null, backdropIndex: Int? = null, opts: ImageUrlOptions = ImageUrlOptions()): List<String> =
    heroArtRefs(item, series, backdropIndex).map { refUrl(ctx, it, opts) }







fun homeHeroArtRefs(item: BaseItemDto, series: BaseItemDto? = null, backdropIndex: Int? = null): List<ImageRef> {
    val all = heroArtRefs(item, series, backdropIndex)
    if (item.type != "Episode" && item.type != "Season") return all
    val own = all.filter { it.itemId == item.id && (it.type == ImageType.Primary || it.type == ImageType.Thumb) }.toSet()
    return (all.filter { it !in own } + own.toList()).distinct()
}


fun homeHeroArtUrlsForScreen(ctx: UrlContext, item: BaseItemDto, series: BaseItemDto? = null, screenWidthPx: Int, backdropIndex: Int? = null): List<String> =
    homeHeroArtRefs(item, series, backdropIndex).map { refUrl(ctx, it, ImageSizes.options(ImagePurpose.Hero, screenWidthPx)) }


fun heroArtUrlsForScreen(ctx: UrlContext, item: BaseItemDto, series: BaseItemDto? = null, screenWidthPx: Int, backdropIndex: Int? = null): List<String> =
    heroArtUrls(ctx, item, series, backdropIndex, ImageSizes.options(ImagePurpose.Hero, screenWidthPx))

private val ITEM_IMAGE_URL = Regex("/Items/([^/]+)/Images/")

fun imageUrlItemId(url: String?): String? = url?.let { ITEM_IMAGE_URL.find(it)?.groupValues?.getOrNull(1) }
