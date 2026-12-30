package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.gugaart.ui.cast.AirPlayVideo
import com.gugaart.ui.cast.Cast
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.EnginePref
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EngineId
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map









internal const val SHAPE_WORD = "画面比例"


internal enum class PictureShape(val mode: AspectMode, val label: String, val note: String? = null) {
    Fit(AspectMode.Contain, "自适应"),
    Fill(AspectMode.Cover, "铺满", "裁切边缘"),
    Stretch(AspectMode.Fill, "拉伸", "画面会变形"),
    Wide(AspectMode.Ratio16x9, "16 : 9"),
    Classic(AspectMode.Ratio4x3, "4 : 3");

    companion object {
        fun of(mode: AspectMode): PictureShape = entries.first { it.mode == mode }
    }
}


private val ONE_FILM = setOf(AspectMode.Fill, AspectMode.Ratio16x9, AspectMode.Ratio4x3)


internal fun shapeForNext(now: AspectMode, same: Boolean): AspectMode = if (!same && now in ONE_FILM) AspectMode.Contain else now


internal fun sameShow(from: String, fromSeries: String?, to: String, toSeries: String?): Boolean =
    from == to || (fromSeries != null && fromSeries == toSeries) || TvBoxRef.parse(from)?.item?.let { it == TvBoxRef.parse(to)?.item } == true





internal fun PlaySession.settleShape(to: String, seriesOf: (String) -> String?) {
    val s = controller.value
    if (s.itemId == to) return
    val next = (listOfNotNull(s.next, s.prev) + s.episodes).firstOrNull { it.id == to }
    val same = sameShow(s.itemId, s.item?.seriesId ?: seriesOf(s.itemId), to, next?.seriesId ?: seriesOf(to))
    val want = shapeForNext(prefs.state.value.aspect, same)

    if (want != prefs.state.value.aspect) prefs.set { it.copy(aspect = want) }
}







internal suspend fun PlaySession.followShape() {
    var told = 0
    controller.snapshot.map { it.loads to it.videoSize }.distinctUntilChanged().collect { (loads, size) ->

        if (loads == told && size == null) return@collect
        told = loads
        controller.engineFlow.value?.setAspect(prefs.state.value.aspect)
    }
}


internal fun pictureTools(engine: EngineId?, desktop: Boolean): Boolean = engine != null && !(desktop && engine == EngineId.Vlc)


internal fun shownShape(kept: AspectMode, engine: EngineId?, desktop: Boolean): AspectMode =
    if (engine != null && !pictureTools(engine, desktop)) AspectMode.Contain else kept


@Composable
internal fun rememberShownShape(play: PlaySession): AspectMode {
    val kept by play.prefs.state.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    return shownShape(kept.aspect, engine?.id, Guga.uiMode == UiMode.Desktop)
}





@Composable
internal fun rememberPictureTools(play: PlaySession, early: Boolean = false): Boolean {
    val engine by play.controller.engineFlow.collectAsState()
    val desktop = Guga.uiMode == UiMode.Desktop
    val able = if (engine == null && early) !(desktop && filmEnginePref(play, LocalGraph.current) == EnginePref.Vlc) else pictureTools(engine?.id, desktop)
    return able && Cast.active == null && AirPlayVideo.castFor(play.controller) == null &&
        play.platform.pictureInPicture?.active != true && !AudioOnly.on
}


@Composable
internal fun ShapeOptions(play: PlaySession) {
    if (!rememberPictureTools(play)) return
    val now = rememberShownShape(play)
    PanelSection(SHAPE_WORD)
    for (s in PictureShape.entries) PanelOption(s.label, s.mode == now, { play.controller.setAspect(s.mode) }, note = s.note)
}





internal fun shapeRatio(mode: AspectMode, film: Float): Float? = when (mode) {
    AspectMode.Contain -> film
    AspectMode.Cover, AspectMode.Fill -> null
    AspectMode.Ratio16x9 -> 16f / 9f
    AspectMode.Ratio4x3 -> 4f / 3f
}


internal fun pictureRect(mode: AspectMode, film: Float, box: Size): Rect {
    val whole = Rect(0f, 0f, box.width, box.height)
    if (box.width <= 0f || box.height <= 0f || film <= 0f || mode == AspectMode.Fill) return whole
    val ratio = shapeRatio(mode, film) ?: film

    val byWidth = (box.width / box.height < ratio) != (mode == AspectMode.Cover)
    val w = if (byWidth) box.width else box.height * ratio
    val h = if (byWidth) box.width / ratio else box.height
    return Rect((box.width - w) / 2f, (box.height - h) / 2f, (box.width + w) / 2f, (box.height + h) / 2f)
}
