package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.rememberCrossfade
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.presswork.PlateLook
import com.gugaart.ui.presswork.drawPlate
import com.gugaart.ui.presswork.rememberArrival
import com.gugaart.ui.presswork.rememberPlate
import com.gugaart.ui.presswork.windowPx
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.app.data.rememberImage
import com.gugugaga.ds.theme.UiMode
import kotlin.math.roundToInt





object AudioOnly {
    var on by mutableStateOf(false)
        private set

    fun set(value: Boolean) {
        on = value
    }
}


@Composable
fun RememberAudioOnlyApply(play: PlaySession) {
    val engine by play.controller.engineFlow.collectAsState()
    val on = AudioOnly.on
    LaunchedEffect(engine, on) { engine?.audioOnly?.set(on) }
    DisposableEffect(play) { onDispose { AudioOnly.set(false) } }
}


@Composable
fun rememberAudioOnlyAvailable(play: PlaySession): Boolean {
    val engine by play.controller.engineFlow.collectAsState()
    return Guga.uiMode == UiMode.Phone && engine?.audioOnly != null
}





@Composable
fun BoxScope.AudioOnlyCover(art: com.gugaart.ui.data.Art, caption: Boolean = true) {
    if (!AudioOnly.on) return
    val paper = Guga.colors.paper
    val window = windowPx()
    val url = (art.backdrop ?: art.thumb ?: art.poster)?.let { ImageSizing.sized(it, maxOf(window.width, window.height).roundToInt(), minOf(window.width, window.height).roundToInt()) }
    val cf = rememberCrossfade(rememberImage(url, keepPrevious = true), clearOnNull = true)
    val now = rememberPlate(cf.current, Framing.DEFAULT, PlateLook.Screen, window)
    val before = rememberPlate(cf.previous, Framing.DEFAULT, PlateLook.Screen, window)
    val arrival = rememberArrival(cf.current, PressSpec.DOOR_MS)
    Box(
        Modifier.matchParentSize().clipToBounds().drawBehind {
            drawRect(paper)
            before?.let { drawPlate(it, paper, onPaper = true) }
            now?.let { drawPlate(it, paper, cf.alpha * arrival.value, onPaper = before == null) }
        }.testTag("player-audio-only"),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedVisibility(caption, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            Column(Modifier.background(hintPlate()).padding(horizontal = 24.dp, vertical = 14.dp).testTag("player-audio-only-note"), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("只听声音", style = Guga.song(22.sp, FontWeight.Bold))
                BasicText("锁屏、切走都接着放 · 音轨里打开画面", Modifier.padding(top = 8.dp), style = Guga.song(13.sp))
            }
        }
    }
}


fun toggleAudioOnly(play: PlaySession) {
    AudioOnly.set(!AudioOnly.on)
    play.flash(if (AudioOnly.on) "只听声音 · 锁屏也接着放" else "画面已打开")
}
