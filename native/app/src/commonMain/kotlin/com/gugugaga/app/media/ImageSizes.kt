package com.gugugaga.app.media

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.UrlContext
import kotlin.math.min










enum class ImagePurpose {

    Hero,


    HeroPoster,


    CardWide,


    CardPoster,


    Still,


    Chapter,


    ListThumb,


    Cover,


    CoverTall,


    Logo,


    Person,


    Mosaic,


    Avatar,
}

object ImageSizes {

    const val HERO_MAX_WIDTH = 1920


    const val HERO_MIN_WIDTH = 720


    const val HERO_QUALITY = 80


    const val CARD_QUALITY = 70






    val HERO_WIDTHS = intArrayOf(720, 1080, 1280, 1600, 1920)


    fun heroWidth(screenWidthPx: Int): Int {
        for (w in HERO_WIDTHS) {
            if (screenWidthPx <= w) return w
        }
        return HERO_MAX_WIDTH
    }


    fun options(purpose: ImagePurpose, screenWidthPx: Int = HERO_MAX_WIDTH): ImageUrlOptions = when (purpose) {
        ImagePurpose.Hero -> ImageUrlOptions(maxWidth = heroWidth(screenWidthPx), quality = HERO_QUALITY)
        ImagePurpose.HeroPoster -> ImageUrlOptions(maxWidth = 720, quality = HERO_QUALITY)
        ImagePurpose.CardWide -> ImageUrlOptions(maxWidth = 640, quality = CARD_QUALITY)
        ImagePurpose.CardPoster -> ImageUrlOptions(maxWidth = 360, quality = CARD_QUALITY)
        ImagePurpose.Still -> ImageUrlOptions(maxWidth = 640, quality = CARD_QUALITY)
        ImagePurpose.Chapter -> ImageUrlOptions(maxWidth = 320, quality = CARD_QUALITY)
        ImagePurpose.ListThumb -> ImageUrlOptions(maxWidth = 160, quality = CARD_QUALITY)
        ImagePurpose.Cover -> ImageUrlOptions(maxWidth = 640, quality = CARD_QUALITY)
        ImagePurpose.CoverTall -> ImageUrlOptions(maxWidth = 360, quality = CARD_QUALITY)
        ImagePurpose.Logo -> ImageUrlOptions(maxWidth = 640)
        ImagePurpose.Person -> ImageUrlOptions(maxWidth = 360, quality = CARD_QUALITY)
        ImagePurpose.Mosaic -> ImageUrlOptions(maxWidth = 320, quality = CARD_QUALITY)
        ImagePurpose.Avatar -> ImageUrlOptions(maxWidth = 160, quality = CARD_QUALITY)
    }


    fun cover(wideArt: Boolean): ImageUrlOptions = options(if (wideArt) ImagePurpose.Cover else ImagePurpose.CoverTall)


    fun atmosphere(screenWidthPx: Int = 0): ImageUrlOptions = options(ImagePurpose.Cover)
}





fun heroArtUrl(ctx: UrlContext, item: BaseItemDto, landscape: Boolean, screenWidthPx: Int): String? {
    val ref = heroRef(item, landscape) ?: return null
    val w = if (ref.type == ImageType.Backdrop) ImageSizes.heroWidth(screenWidthPx) else min(ImageSizes.heroWidth(screenWidthPx), 640)
    return refUrl(ctx, ref, ImageUrlOptions(maxWidth = w, quality = ImageSizes.HERO_QUALITY))
}






fun imageIdentityKey(url: String?): String? {
    if (url == null) return null
    val q = url.indexOf('?')
    if (q < 0) return url
    val end = url.indexOf('#', q).let { if (it < 0) url.length else it }
    val query = url.substring(q + 1, end)
    val parts = query.split('&').filter { part ->
        val k = part.substringBefore('=').lowercase()
        k !in setOf("maxwidth", "maxheight", "width", "height", "quality", "api_key", "x-emby-token")
    }
    val rebuilt = if (parts.isEmpty()) "" else "?" + parts.joinToString("&")
    return url.substring(0, q) + rebuilt + url.substring(end)
}