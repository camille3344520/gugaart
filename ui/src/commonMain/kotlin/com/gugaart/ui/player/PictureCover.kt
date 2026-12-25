package com.gugaart.ui.player

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.math.roundToInt
import com.gugaart.ui.presswork.windowPx
import com.gugaart.ui.presswork.rememberPlate
import com.gugaart.ui.presswork.rememberDoorPlate
import com.gugaart.ui.presswork.drawPlate
import com.gugaart.ui.presswork.PlateLook
import androidx.compose.ui.draw.clipToBounds
import com.gugaart.ui.data.ImageSizing
import androidx.compose.runtime.derivedStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.presswork.LocalDoorArt
import com.gugaart.ui.presswork.drawDoorArt
import com.gugaart.ui.presswork.rememberArrival
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.player.PlayPhase
import kotlinx.coroutines.delay


@Composable
internal fun rememberCovering(itemId: String?, phase: PlayPhase): Boolean {
    var shownFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(itemId, phase) { if (phase == PlayPhase.Ready) shownFor = itemId }
    return coverNewItem(itemId, shownFor, phase)
}








@Composable
internal fun BoxScope.PictureCover(itemId: String?, phase: PlayPhase, art: Art, covering: Boolean) {
    val first = remember { arrayOfNulls<String>(1) }
    if (first[0] == null) first[0] = itemId
    val entering = first[0] == itemId
    val fade = remember(entering) { Animatable(0f) }
    if (entering) LaunchedEffect(covering) { if (covering) fade.snapTo(1f) else fade.animateTo(0f, tween(PressSpec.PICTURE_IN_MS, easing = FastOutSlowInEasing)) }
    val clear by remember(fade) { derivedStateOf { fade.value <= 0f } }

    if (!covering && (clear || phase != PlayPhase.Ready)) return
    val paper = Guga.colors.paper

    val window = windowPx()
    val url = art.backdrop ?: art.thumb ?: art.poster
    val still = rememberImage(url?.let { ImageSizing.sized(it, maxOf(window.width, window.height).roundToInt(), minOf(window.width, window.height).roundToInt()) }, keepPrevious = false)
    val before = rememberDoorPlate(LocalDoorArt.current.takeIf { entering }, window)

    var settled by remember { mutableStateOf(!entering || window.width > window.height) }
    LaunchedEffect(window) {
        if (!settled && window.width <= window.height) delay(PressSpec.TURN_BACK_MS)
        settled = true
    }

    val inTime = remember(itemId) { arrayOfNulls<ImageBitmap>(1) }
    if (covering) inTime[0] = still.takeIf { settled }
    val shown = rememberPlate(inTime[0], Framing.DEFAULT, PlateLook.Screen, window)
    val arrival = rememberArrival(inTime[0], PressSpec.DOOR_MS, 0L)
    Box(

        Modifier.matchParentSize().clipToBounds().graphicsLayer { alpha = if (covering) 1f else fade.value }.drawBehind {
            val here = if (shown == null) 0f else if (entering) arrival.value else 1f

            val full = shown == null || shown.rect(size).let { it.width >= size.width - 1f && it.height >= size.height - 1f }
            drawDoorArt(before, paper, if (here >= 1f) 0f else if (full) 1f else 1f - here)
            shown?.let { drawPlate(it, paper, here, onPaper = before == null) }
        }.testTag("player-new-item-cover"),
    )
}
