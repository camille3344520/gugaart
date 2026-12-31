package com.gugaart.ui.player

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import com.gugaart.ui.data.FontFileState
import com.gugaart.ui.data.IMPORTED_PREFIX
import com.gugaart.ui.data.ImportedFontState
import com.gugaart.ui.data.LocalFontImport
import com.gugaart.ui.data.ResolvedFont
import com.gugaart.ui.data.StyleFont
import com.gugaart.ui.data.StyleFontStore
import com.gugaart.ui.data.StyleFonts
import com.gugaart.ui.data.codecName
import com.gugaart.ui.data.fileFontFamily
import com.gugaart.ui.data.fontFamilyName
import com.gugaart.ui.data.parentDir
import com.gugaart.ui.data.readFontFile
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.screens.settings.rememberImportedFonts
import com.gugaart.ui.theme.GugaFonts
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.tv.TvPerfGovernor
import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.VideoSize
import com.gugugaga.core.MediaStream
import com.gugugaga.app.player.PlayerTracks
import com.gugugaga.app.player.SubtitleStyle
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EngineId
import com.gugugaga.core.defaultVideoStream
import com.gugugaga.danmaku.ui.rememberDanmakuFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt









@Composable
fun rememberStyleFonts(): StyleFontStore {
    val local = LocalGraph.current.deps.local
    val host = LocalFontImport.current
    return remember(local, host) { StyleFonts.of(local, host) }
}





suspend fun resolveFont(choice: String, fonts: StyleFontStore, imported: ImportedFontState): ResolvedFont? {
    if (choice.startsWith(IMPORTED_PREFIX)) {
        val path = imported.fonts.firstOrNull { it.id == choice.removePrefix(IMPORTED_PREFIX) }?.path ?: return null
        val family = withContext(Dispatchers.Default) { readFontFile(path)?.let(::fontFamilyName) } ?: return null
        return ResolvedFont(family, path, parentDir(path))
    }
    val font = StyleFont.of(choice) ?: return null
    val family = font.family ?: return null
    val paths = fonts.ensure(font) ?: return null
    return ResolvedFont(family, paths.first(), parentDir(paths.first()))
}

@Composable
fun rememberResolvedFont(choice: String): ResolvedFont? {
    val fonts = rememberStyleFonts()
    val importedStore = rememberImportedFonts()
    val imported by importedStore.state.collectAsState()
    val importedPath = imported.fonts.firstOrNull { IMPORTED_PREFIX + it.id == choice }?.path
    return produceState<ResolvedFont?>(null, choice, importedPath, fonts) { value = resolveFont(choice, fonts, imported) }.value
}





object PlayerSubtitleLift {
    private val lifts = mutableStateMapOf<PlaySession, Double>()


    val now: Double get() = lifts.values.maxOrNull() ?: 0.0

    fun of(play: PlaySession): Double = lifts[play] ?: 0.0

    fun set(play: PlaySession, fraction: Double) {
        if (fraction > 0.0) lifts[play] = fraction else lifts.remove(play)
    }
}


@Composable
internal fun SubtitleLift(play: PlaySession, fraction: Double) {
    DisposableEffect(play, fraction) {
        PlayerSubtitleLift.set(play, fraction)
        onDispose { PlayerSubtitleLift.set(play, 0.0) }
    }
}


@Composable
internal fun LingeringLift(play: PlaySession, want: Double) {
    var kept by remember { mutableDoubleStateOf(want) }
    LaunchedEffect(want) {
        if (want < kept && !TvPerfGovernor.degraded) animate(0f, 1f, animationSpec = tween(PressSpec.OSD_OUT_MS)) { _, _ -> }
        kept = want
    }
    SubtitleLift(play, maxOf(want, kept))
}





@Immutable
internal data class SubtitleReach(val top: Double, val bar: Double) {

    fun standing(base: Dp, tall: Dp, area: Dp, gap: Dp): Dp = if (top <= 0.0 || base + tall <= area * bar.toFloat()) base else maxOf(base, area * top.toFloat() + gap)

    companion object {
        val None = SubtitleReach(0.0, 0.0)






        fun of(reach: Double, whole: Boolean?, box: Double, video: Double?, mode: AspectMode): SubtitleReach {
            if (whole == true || mode == AspectMode.Fill || box <= 0.0) return SubtitleReach(reach, 0.0)
            val share = box / when (mode) {
                AspectMode.Ratio16x9 -> 16.0 / 9.0
                AspectMode.Ratio4x3 -> 4.0 / 3.0
                else -> video?.takeIf { it > 0.0 } ?: (16.0 / 9.0)
            }
            val tall = if (mode == AspectMode.Cover) maxOf(1.0, share) else minOf(1.0, share)
            val bar = (1.0 - tall) / 2
            val top = bar + tall * reach
            return if (whole == null) SubtitleReach(maxOf(top, reach), 0.0) else SubtitleReach(top, maxOf(0.0, bar))
        }
    }
}





internal fun pictureRatio(size: VideoSize?, stream: MediaStream?): Double? {
    val shown = stream?.takeIf { it.isAnamorphic == true }?.aspectRatio?.split(':')?.mapNotNull { it.trim().toDoubleOrNull() }
    if (shown != null && shown.size == 2 && shown.all { it > 0.0 }) return shown[0] / shown[1]
    if (size != null && size.width > 0 && size.height > 0) return size.width.toDouble() / size.height
    val w = stream?.width ?: 0
    val h = stream?.height ?: 0
    return if (w > 0 && h > 0) w.toDouble() / h else null
}


@Composable
internal fun rememberSubtitleReach(play: PlaySession, snap: PlayerSnapshot): SubtitleReach {
    if (snap.subtitleIndex == null) return SubtitleReach.None
    val prefs by rememberGugaStore().prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val mpv = engine?.id == EngineId.Mpv
    val box = PictureBox.of(engine)
    val codec = subtitleCodec(snap, engine?.tracks?.collectAsState()?.value)
    val upright = if (mpv && play.platform.pictureInPicture?.active != true) uprightSubtitleScale(box.width, box.height, codec) else 1.0
    val lift = if (engine?.id == EngineId.Vlc) 0.0 else PlayerSubtitleLift.of(play)
    val shape = rememberShownShape(play)
    return SubtitleReach.of(
        subtitleReach(prefs.subStyle.engineMargin(mpv), lift, prefs.subStyle.scale, upright, mpv),
        subtitlesInWindow(engine?.id, codec?.let { codecName(it) in PLAIN_SUBTITLES }, shape),
        if (box.width > 0 && box.height > 0) box.width.toDouble() / box.height else 0.0,
        pictureRatio(snap.videoSize, defaultVideoStream(snap.resolved?.mediaSource?.mediaStreams)), shape,
    )
}





internal fun subtitlesInWindow(engine: EngineId?, plain: Boolean?, shape: AspectMode): Boolean? =
    if (engine == EngineId.Mpv) plain else engine == EngineId.Exoplayer && shape == AspectMode.Cover


fun subtitleReach(user: Double?, lift: Double, scale: Double, upright: Double, mpv: Boolean): Double {
    val margin = if (mpv) (user ?: MPV_MARGIN) * scale else user ?: EXO_MARGIN

    return maxOf(maxOf(margin, lift) + SUBTITLE_LINES * SUBTITLE_LINE * scale * upright, SUBTITLE_FILE_TOP * upright)
}


private const val SUBTITLE_LINE = 0.07
private const val SUBTITLE_LINES = 2
private const val SUBTITLE_FILE_TOP = 0.2


private const val EXO_MARGIN = 0.08


fun liftedMargin(user: Double?, lift: Double): Double? = if (lift <= 0.0) user else maxOf(user ?: 0.0, lift)







fun mpvMargin(user: Double?, lift: Double, scale: Double, upright: Double): Double? =
    if (lift <= 0.0 && upright == 1.0) user
    else maxOf((user ?: MPV_MARGIN) * scale, lift) / (scale * upright).coerceAtLeast(MPV_SCALE_MIN)


private const val MPV_MARGIN = 34.0 / 720.0


private const val MPV_SCALE_MIN = 0.3








fun uprightSubtitleScale(width: Int, height: Int, codec: String?): Double =
    if (width <= 0 || height <= width || codecName(codec) !in PLAIN_SUBTITLES) 1.0 else (width * 100.0 / height).roundToInt() / 100.0

private val PLAIN_SUBTITLES = setOf("SRT", "VTT", "TX3G")






fun subtitleCodec(snap: PlayerSnapshot, tracks: PlayerTracks?): String? {
    val i = snap.subtitleIndex ?: return null
    val source = snap.resolved?.mediaSource?.takeIf { it.mediaStreams.isNotEmpty() } ?: snap.versions.firstOrNull { it.id == snap.sourceId } ?: snap.versions.firstOrNull()
    val subs = source?.mediaStreams.orEmpty().filter { it.type == "Subtitle" }
    return subs.firstOrNull { it.index == i }?.codec
        ?: snap.resolved?.externalSubtitles?.firstOrNull { it.index == i }?.format
        ?: if (subs.isEmpty()) tracks?.subtitle?.filter { !it.external }?.getOrNull(i)?.codec else null
}














@Composable
fun RememberSubtitleStyleApply(play: PlaySession) {
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val snap by play.controller.snapshot.collectAsState()

    val streams = (snap.versions.firstOrNull { it.id == snap.sourceId } ?: snap.versions.firstOrNull())?.mediaStreams
    val video = streams?.let(::defaultVideoStream)
    val hdr = hdrKind(video) != null
    val font = rememberResolvedFont(prefs.subStyle.font)
    val lift = if (engine?.id == EngineId.Vlc) 0.0 else PlayerSubtitleLift.of(play)
    val box = PictureBox.of(engine)
    val tracks = engine?.tracks?.collectAsState()?.value
    val mpv = engine?.id == EngineId.Mpv

    val inPip = play.platform.pictureInPicture?.active == true
    val upright = if (mpv && !inPip) uprightSubtitleScale(box.width, box.height, subtitleCodec(snap, tracks)) else 1.0
    val style: SubtitleStyle = remember(prefs.subStyle, font, hdr, lift, mpv, upright) {
        prefs.subStyle.toEngine(font, hdr).copy(marginY = prefs.subStyle.engineMargin(mpv)).let {
            it.copy(scale = it.scale * upright, marginY = if (mpv) mpvMargin(it.marginY, lift, it.scale, upright) else liftedMargin(it.marginY, lift))
        }
    }
    LaunchedEffect(engine, style) { engine?.subtitleStyle?.set(style) }
}





@Composable
fun rememberDanmakuFontOverride(): FontFamily? {
    val prefs by rememberGugaStore().prefs.collectAsState()
    val imported by rememberImportedFonts().state.collectAsState()
    val fonts = rememberStyleFonts()
    val states by fonts.states.collectAsState()
    imported.current?.let { f -> return remember(f.path) { fileFontFamily(f.path) } }
    val extra = StyleFont.of(prefs.danmakuFont)?.takeIf { it.danmaku == null } ?: return null
    return rememberStyleFontFamily(extra, states[extra])
}





@Composable
fun rememberStyleFontFamily(font: StyleFont, state: FontFileState?): FontFamily? {
    font.danmaku?.let { return if (font == StyleFont.System) null else rememberDanmakuFontFamily(it) }
    if (font == StyleFont.NotoSerifSC) return GugaFonts.song
    val fonts = rememberStyleFonts()


    LaunchedEffect(font) { if (fonts.stateOf(font) !is FontFileState.Ready) withContext(NonCancellable) { fonts.ensure(font) } }
    val path = (state as? FontFileState.Ready)?.paths?.firstOrNull() ?: return null
    return remember(path) { fileFontFamily(path) }
}


@Composable
fun rememberChoiceFamily(choice: String): FontFamily? {
    val imported by rememberImportedFonts().state.collectAsState()
    if (choice.startsWith(IMPORTED_PREFIX)) {
        val path = imported.fonts.firstOrNull { IMPORTED_PREFIX + it.id == choice }?.path ?: return null
        return remember(path) { fileFontFamily(path) }
    }
    val font = StyleFont.of(choice) ?: return null
    val states by rememberStyleFonts().states.collectAsState()
    return rememberStyleFontFamily(font, states[font])
}
