package com.gugugaga.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.gugugaga.app.media.CardImageKind
import com.gugugaga.app.media.MediaCardOptions
import com.gugugaga.app.media.MediaCardVariant
import com.gugugaga.app.media.describeMediaCard
import com.gugugaga.app.media.landscapeUrls
import com.gugugaga.app.media.portraitUrls
import com.gugugaga.app.media.rememberRemoteImage
import com.gugugaga.app.nav.Paths
import com.gugugaga.core.BaseItemDto
import com.gugugaga.ds.components.PosterCard
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.ThumbCard







@Composable
fun MediaCard(
    item: BaseItemDto,
    modifier: Modifier = Modifier,
    variant: MediaCardVariant = MediaCardVariant.Poster,
    onOpen: ((BaseItemDto) -> Unit)? = null,
    onLongClick: ((BaseItemDto) -> Unit)? = null,
    width: Dp = Dp.Unspecified,
    options: MediaCardOptions = MediaCardOptions(),
) {
    val g = LocalGraph.current
    val menu = LocalItemContextMenu.current
    val session by g.session.session.collectAsState()
    val ctx = session?.client?.urlContext

    val (model, chain) = remember(item, variant, ctx?.apiBase, options) {
        var chain = emptyList<String>()
        val m = describeMediaCard(item, variant, { it, kind, _ ->
            ctx?.let { c ->

                val o = com.gugugaga.app.media.ImageSizes.options(
                    if (kind == CardImageKind.Landscape) com.gugugaga.app.media.ImagePurpose.CardWide else com.gugugaga.app.media.ImagePurpose.CardPoster,
                )
                chain = if (kind == CardImageKind.Landscape) landscapeUrls(c, it, o) else portraitUrls(c, it, o)
                chain.firstOrNull()
            }
        }, options)
        m to (if (m.image != null && chain.firstOrNull() != m.image) listOf(m.image) + chain else chain)
    }
    val image = rememberRemoteImage(chain)
    val open = { (onOpen ?: { it: BaseItemDto -> g.nav.navigate(Paths.itemTarget(it.id, it.type)) })(item) }
    val longClickAction: (() -> Unit)? = remember(item, onLongClick, menu) {
        if (onLongClick != null) {
            { onLongClick(item) }
        } else if (menu != null) {
            { menu.open(item) }
        } else {
            null
        }
    }
    val tagged = modifier.testTag("media-card-${item.id}")
    when (variant) {
        MediaCardVariant.Poster -> PosterCard(
            model.title, image, tagged, width = width, subtitle = model.subtitle, progress = model.progress?.toFloat(),
            unwatchedCount = model.unwatchedCount, watched = model.watched, rating = model.ratingText, badges = model.badges,
            onLongClick = longClickAction, onClick = open,
        )
        MediaCardVariant.Thumb -> ThumbCard(
            model.title, image, tagged, width = width, subtitle = model.subtitle, progress = model.progress?.toFloat(), duration = model.duration,
            watched = model.watched, onLongClick = longClickAction, onClick = open,
        )
    }
}


@Composable
fun MediaCardSkeleton(variant: MediaCardVariant = MediaCardVariant.Poster, modifier: Modifier = Modifier) {
    Skeleton(if (variant == MediaCardVariant.Poster) SkeletonVariant.Poster else SkeletonVariant.Thumb, modifier)
}
