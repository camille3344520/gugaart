package com.gugugaga.core

import kotlin.math.roundToLong





data class UrlContext(

    val apiBase: String,
    val token: String? = null,
    val deviceId: String? = null,
) {
    override fun toString(): String = "UrlContext(apiBase=$apiBase, token=${if (token.isNullOrEmpty()) "none" else Redact.MASK}, deviceId=$deviceId)"
}

enum class ImageFormat(val id: String) {
    Jpg("jpg"), Png("png"), Webp("webp"), Gif("gif"),


    Original("original"),
}

data class ImageUrlOptions(

    val tag: String? = null,

    val index: Int? = null,
    val maxWidth: Number? = null,
    val maxHeight: Number? = null,

    val width: Number? = null,
    val height: Number? = null,

    val quality: Int? = null,

    val format: ImageFormat? = null,

    val blur: Number? = null,
    val percentPlayed: Number? = null,
    val unplayedCount: Int? = null,
    val addPlayedIndicator: Boolean? = null,
    val cropWhitespace: Boolean? = null,
    val backgroundColor: String? = null,
    val enableImageEnhancers: Boolean? = null,

    val withToken: Boolean = false,
)


private fun jsRound(n: Number?): Long? = n?.toDouble()?.roundToLong()

private fun numberParam(n: Number?): Any? = when (n) {
    null -> null
    is Double, is Float -> n.toDouble()
    else -> n.toLong()
}

fun buildImageUrl(ctx: UrlContext, itemId: String, type: ImageType, opts: ImageUrlOptions = ImageUrlOptions()): String {
    val path = "/Items/${seg(itemId)}/Images/${type.name}${opts.index?.let { "/$it" } ?: ""}"
    val q = linkedMapOf<String, Any?>(
        "tag" to opts.tag,
        "maxWidth" to jsRound(opts.maxWidth),
        "maxHeight" to jsRound(opts.maxHeight),
        "width" to jsRound(opts.width),
        "height" to jsRound(opts.height),
        "quality" to opts.quality,
        "format" to opts.format?.takeIf { it != ImageFormat.Original }?.id,
        "blur" to numberParam(opts.blur),
        "percentPlayed" to numberParam(opts.percentPlayed),
        "unplayedCount" to opts.unplayedCount,
        "addPlayedIndicator" to opts.addPlayedIndicator,
        "cropWhitespace" to opts.cropWhitespace,
        "backgroundColor" to opts.backgroundColor,
        "enableImageEnhancers" to opts.enableImageEnhancers,
        "api_key" to if (opts.withToken) ctx.token else null,
    )
    return appendQuery(joinUrl(ctx.apiBase, path), q)
}

fun userImageUrl(ctx: UrlContext, userId: String, tag: String? = null, opts: ImageUrlOptions = ImageUrlOptions()): String {
    val q = linkedMapOf<String, Any?>(
        "tag" to tag,
        "maxWidth" to numberParam(opts.maxWidth),
        "maxHeight" to numberParam(opts.maxHeight),
        "quality" to opts.quality,
        "format" to opts.format?.takeIf { it != ImageFormat.Original }?.id,
    )
    return appendQuery(joinUrl(ctx.apiBase, "/Users/${seg(userId)}/Images/Primary"), q)
}


fun chapterImageUrl(ctx: UrlContext, itemId: String, chapterSourceIndex: Int, tag: String? = null, opts: ImageUrlOptions = ImageUrlOptions()): String =
    buildImageUrl(ctx, itemId, ImageType.Chapter, opts.copy(index = chapterSourceIndex, tag = tag))





data class ImageRef(
    val itemId: String,
    val type: ImageType,
    val tag: String? = null,
    val index: Int? = null,
)









enum class ImageKind(val id: String) {
    Poster("poster"), Primary("primary"), Thumb("thumb"), Backdrop("backdrop"), Logo("logo"), Banner("banner"), Art("art"), Disc("disc"), Box("box");

    companion object {
        fun fromId(id: String): ImageKind? = entries.firstOrNull { it.id == id }
    }
}

private fun ref(itemId: String?, type: ImageType, tag: String?, index: Int? = null): ImageRef? {
    if (itemId.isNullOrEmpty() || tag.isNullOrEmpty()) return null
    return ImageRef(itemId, type, tag, index)
}

fun resolveItemImage(item: BaseItemDto, kind: ImageKind): ImageRef? {
    val tags = item.imageTags
    fun own(type: ImageType) = ref(item.id, type, tags[type.name])
    val isEpisodeLike = item.type == "Episode" || item.type == "Season"
    fun seriesPoster() = ref(item.seriesId, ImageType.Primary, item.seriesPrimaryImageTag)
    fun parentPrimary() = ref(item.parentPrimaryImageItemId, ImageType.Primary, item.parentPrimaryImageTag)
    fun albumPrimary() = ref(item.albumId, ImageType.Primary, item.albumPrimaryImageTag)

    return when (kind) {
        ImageKind.Poster -> when (item.type) {
            "Episode" -> seriesPoster() ?: parentPrimary() ?: own(ImageType.Primary)
            "Season" -> own(ImageType.Primary) ?: seriesPoster() ?: parentPrimary()
            else -> own(ImageType.Primary) ?: (if (isEpisodeLike) seriesPoster() else null) ?: albumPrimary() ?: parentPrimary()
        }
        ImageKind.Primary -> own(ImageType.Primary) ?: seriesPoster() ?: albumPrimary() ?: parentPrimary()
        ImageKind.Thumb ->
            own(ImageType.Thumb)
                ?: ref(item.parentThumbItemId, ImageType.Thumb, item.parentThumbImageTag)
                ?: ref(item.seriesId, ImageType.Thumb, item.seriesThumbImageTag)
                ?: ref(item.id, ImageType.Backdrop, item.backdropImageTags.firstOrNull(), 0)
                ?: own(ImageType.Primary)
                ?: seriesPoster()
        ImageKind.Backdrop ->
            ref(item.id, ImageType.Backdrop, item.backdropImageTags.firstOrNull(), 0)
                ?: ref(item.parentBackdropItemId, ImageType.Backdrop, item.parentBackdropImageTags.firstOrNull(), 0)
        ImageKind.Logo -> own(ImageType.Logo) ?: ref(item.parentLogoItemId, ImageType.Logo, item.parentLogoImageTag)
        ImageKind.Banner -> own(ImageType.Banner)
        ImageKind.Art -> own(ImageType.Art) ?: ref(item.parentArtItemId, ImageType.Art, item.parentArtImageTag)
        ImageKind.Disc -> own(ImageType.Disc)
        ImageKind.Box -> own(ImageType.Box)
    }
}


fun itemImageUrl(ctx: UrlContext, item: BaseItemDto, kind: ImageKind, opts: ImageUrlOptions = ImageUrlOptions()): String? {
    val r = resolveItemImage(item, kind) ?: return null
    return buildImageUrl(ctx, r.itemId, r.type, opts.copy(tag = r.tag, index = r.index))
}

fun personImageUrl(ctx: UrlContext, personId: String, primaryImageTag: String?, opts: ImageUrlOptions = ImageUrlOptions()): String? {
    if (primaryImageTag.isNullOrEmpty()) return null
    return buildImageUrl(ctx, personId, ImageType.Primary, opts.copy(tag = primaryImageTag, index = null))
}

fun personImageUrl(ctx: UrlContext, person: BaseItemPerson, opts: ImageUrlOptions = ImageUrlOptions()): String? =
    personImageUrl(ctx, person.id, person.primaryImageTag, opts)


fun blurHashFor(item: BaseItemDto, imageRef: ImageRef?): String? {
    if (imageRef == null) return null
    val tag = imageRef.tag
    if (tag.isNullOrEmpty()) return null
    return item.imageBlurHashes[imageRef.type.name]?.get(tag)
}


fun posterAspectRatio(primaryImageAspectRatio: Double?, type: String?): Double {
    if (primaryImageAspectRatio != null && primaryImageAspectRatio > 0) return primaryImageAspectRatio
    return if (type == "Episode") 16.0 / 9.0 else 2.0 / 3.0
}

fun posterAspectRatio(item: BaseItemDto): Double = posterAspectRatio(item.primaryImageAspectRatio, item.type)
