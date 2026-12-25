package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import com.gugaart.ui.data.FontFileState
import com.gugaart.ui.data.IMPORTED_PREFIX
import com.gugaart.ui.data.ImportedFontState
import com.gugaart.ui.data.LocalFontImport
import com.gugaart.ui.data.ResolvedFont
import com.gugaart.ui.data.StyleFont
import com.gugaart.ui.data.StyleFontStore
import com.gugaart.ui.data.StyleFonts
import com.gugaart.ui.data.fileFontFamily
import com.gugaart.ui.data.fontFamilyName
import com.gugaart.ui.data.parentDir
import com.gugaart.ui.data.readFontFile
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.screens.settings.rememberImportedFonts
import com.gugaart.ui.theme.GugaFonts
import com.gugugaga.app.player.SubtitleStyle
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EngineId
import com.gugugaga.core.defaultVideoStream
import com.gugugaga.danmaku.ui.rememberDanmakuFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext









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


fun liftedMargin(user: Double?, lift: Double): Double? = if (lift <= 0.0) user else maxOf(user ?: 0.0, lift)














@Composable
fun RememberSubtitleStyleApply(play: PlaySession) {
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val snap by play.controller.snapshot.collectAsState()

    val video = (snap.versions.firstOrNull { it.id == snap.sourceId } ?: snap.versions.firstOrNull())?.mediaStreams?.let(::defaultVideoStream)
    val hdr = hdrKind(video) != null
    val font = rememberResolvedFont(prefs.subStyle.font)
    val lift = if (engine?.id == EngineId.Vlc) 0.0 else PlayerSubtitleLift.of(play)
    val style: SubtitleStyle = remember(prefs.subStyle, font, hdr, lift) { prefs.subStyle.toEngine(font, hdr).let { it.copy(marginY = liftedMargin(it.marginY, lift)) } }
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
