package com.gugugaga.app.media

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.UrlContext
import com.gugugaga.core.buildImageUrl
import kotlin.random.Random






sealed interface LibraryCover {
    data class Own(val url: String) : LibraryCover
    data class Collage(val urls: List<List<String>>) : LibraryCover
    data object Fallback : LibraryCover
}


fun libraryOwnCoverUrl(ctx: UrlContext, view: BaseItemDto, opts: ImageUrlOptions = ImageSizes.options(ImagePurpose.CardWide)): String? {
    val tag = view.imageTags[ImageType.Primary.name]
    if (tag.isNullOrEmpty() || view.id.isEmpty()) return null
    return buildImageUrl(ctx, view.id, ImageType.Primary, opts.copy(tag = tag))
}


fun chooseLibraryCover(ownUrl: String?, ownFailed: Boolean, collage: List<List<String>>): LibraryCover = when {
    ownUrl != null && !ownFailed -> LibraryCover.Own(ownUrl)
    collage.any { it.isNotEmpty() } -> LibraryCover.Collage(collage.filter { it.isNotEmpty() })
    else -> LibraryCover.Fallback
}






fun newCoverSeed(random: Random = Random): Long = random.nextLong()
