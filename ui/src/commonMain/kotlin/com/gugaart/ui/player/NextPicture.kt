package com.gugaart.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.artOf
import com.gugaart.ui.presswork.rememberArrival
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.rememberLivePic
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph








internal enum class NextPictureKind { Still, Scene, Cover }

@Immutable
internal data class NextPicture(val url: String, val kind: NextPictureKind)


internal fun nextPictures(next: Art, poster: String?, behind: Set<String>): List<NextPicture> = listOfNotNull(
    next.still?.let { NextPicture(it, NextPictureKind.Still) },
    next.thumb?.takeIf { it != next.still && it != next.backdrop }?.let { NextPicture(it, NextPictureKind.Cover) },
    next.backdrop?.let { NextPicture(it, NextPictureKind.Scene) },
    poster?.let { NextPicture(it, NextPictureKind.Cover) },
).filter { it.url !in behind }.distinctBy { it.url }


internal fun nextPictureCaption(kind: NextPictureKind, episode: String?, show: String?, tall: Boolean): String = when (kind) {
    NextPictureKind.Still -> (episode ?: "下一集") + " 剧照"
    NextPictureKind.Scene -> listOfNotNull("剧照", show?.takeIf { it.isNotBlank() }).joinToString(" · ")
    NextPictureKind.Cover -> listOfNotNull(if (tall) "海报" else "封面", show?.takeIf { it.isNotBlank() }).joinToString(" · ")
}


@Stable
internal class NextPictureState(val kind: NextPictureKind?, val image: ImageBitmap?, val waiting: Boolean, val alpha: State<Float>) {
    val tall: Boolean get() = image != null && image.height > image.width
}


@Composable
internal fun rememberNextPicture(snap: PlayerSnapshot, art: Art, behind: Set<String>): NextPictureState {
    val client = LocalGraph.current.session.session.collectAsState().value?.client
    val next = snap.next
    val pics = remember(next, client, art, behind) {
        val own = next?.let { client?.artOf(it) } ?: Art()

        if (next == null) emptyList() else nextPictures(own, own.poster ?: art.poster.takeIf { TvBoxRef.parse(snap.itemId) != null }, behind)
    }
    val at = rememberLivePic(remember(pics) { pics.map { it.url } })
    val pick = pics.getOrNull(at)
    val image = rememberImage(pick?.url)
    return NextPictureState(pick?.kind, image, waiting = pick != null && image == null, rememberArrival(image, PressSpec.ARRIVE_MS))
}





@Composable
internal fun NextPicturePlate(state: NextPictureState, width: Dp, tall: Dp, modifier: Modifier = Modifier, hold: Boolean = false) {
    val image = state.image
    if (image == null) {
        if (hold && state.waiting) Spacer(modifier.width(width).aspectRatio(16f / 9f))
        return
    }
    Box((if (state.tall) modifier.height(tall).aspectRatio(2f / 3f, matchHeightConstraintsFirst = true) else modifier.size(width, width * 9f / 16f)).clipToBounds().testTag("next-picture")) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = state.alpha.value }) { drawCover(image, Framing(0.5f, if (state.tall) 0.2f else 0.35f)) }
    }
}
