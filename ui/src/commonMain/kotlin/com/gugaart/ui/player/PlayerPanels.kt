package com.gugaart.ui.player

import com.gugugaga.core.EngineId
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Rules
import com.gugaart.ui.screens.detail.specLine
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.AutoNextState
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerSlots
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.danmaku.settings.DanmakuWeight
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt


val RATES = listOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0, 4.0)


fun rateIndex(rate: Double): Int = RATES.indices.minBy { kotlin.math.abs(RATES[it] - rate) }


fun nextRate(current: Double, dir: Int): Double =
    (if (dir > 0) RATES.firstOrNull { it > current + 0.01 } else RATES.lastOrNull { it < current - 0.01 }) ?: if (dir > 0) RATES.last() else RATES.first()


val BITRATES = listOf(0.0, 20.0, 10.0, 6.0, 3.0)


fun stepped(v: Double, delta: Double, min: Double, max: Double): Double = (((v + delta) * 100).roundToInt() / 100.0).coerceIn(min, max)





@Composable
internal fun PanelBody(panel: PlayerPanel, play: PlaySession, snap: PlayerSnapshot, danmaku: PlayerDanmaku, slots: PlayerSlots, art: Art, positionMs: () -> Double, close: () -> Unit, lines: com.gugaart.ui.tv.player.TvPanelLines? = null, nextLeft: (() -> Int?)? = null) {
    val g = LocalGraph.current
    val controller = play.controller
    val colors = Guga.colors

    val narrowNames = Guga.dimens.uiMode == com.gugugaga.ds.theme.UiMode.Phone
    when (panel) {
        PlayerPanel.Eps, PlayerPanel.Chapters -> {
            val chapters = rememberChapters(snap)
            val list: @Composable () -> Unit = { ChapterList(play, snap, chapters, positionMs) }
            if (panel == PlayerPanel.Eps) EpisodePanel(snap, list.takeIf { chapters.isNotEmpty() })
            else Column(Modifier.fillMaxSize().testTag("panel-chapters")) {
                PanelHeader(panel)
                list()
            }
        }
        PlayerPanel.Channels -> LiveChannelPanel(play, snap.itemId)
        PlayerPanel.Sub -> Column(Modifier.fillMaxSize().panelScroll().testTag("panel-sub")) {
            PanelHeader(panel)

            com.gugaart.ui.subtitle.AutoBestPanelLine(play)
            PanelOption("关", snap.subtitleIndex == null, { play.chooseSubtitle(null) })

            for (t in orderedSubtitles(snap)) {

                val n = trackLabel(snap, t, "Subtitle")
                PanelOption(if (narrowNames) n.plain else n.text, t.index == snap.subtitleIndex, { play.chooseSubtitle(t.index) }, note = n.tags.joinToString(" · ").ifEmpty { null }, sub = n.apart.takeIf { narrowNames })
            }

            rememberSecondSubtitleRow(play, snap)?.let { r ->
                val n = r.labels.size
                val told = r.names.getOrNull(r.at - 1)?.takeIf { it.apart != null }
                Column(Modifier.testTag("panel-sub-second")) {
                    PanelStepper(
                        "第二字幕", told?.plain ?: r.labels[r.at], { r.pick((r.at - 1 + n) % n) }, { r.pick((r.at + 1) % n) }, cycle = true,
                        labelAbove = Guga.dimens.uiMode == com.gugugaga.ds.theme.UiMode.Phone, below = told?.apart,
                    )
                }
            }

            if (snap.subtitles.isNotEmpty() && !com.gugaart.ui.tvbox.TvBoxLives.isChannel(snap.itemId)) PanelLink("回听 10 秒") {
                close()
                play.listenAgain()
            }

            if (snap.subtitleIndex != null) SubtitleTimingRow(snap.subtitleDelayMs, play::stepSubtitleTiming) { play.setSubtitleTiming(0) }

            val simplifyClient = g.session.session.value?.client
            val simplifyScope = androidx.compose.runtime.rememberCoroutineScope()
            val hasText = snap.subtitleIndex != null && com.gugaart.ui.subtitle.SubtitleSimplify.available(play, simplifyClient)
            if (hasText) {
                PanelLink("转换为简体") {
                    simplifyScope.launch { play.flash(com.gugaart.ui.subtitle.SubtitleSimplify.run(play, simplifyClient)) }
                }
            }

            val tj = com.gugaart.ui.subtitle.SubtitleTranslate.current?.takeIf { it.itemId == snap.itemId }
            if (tj != null && tj.running) {
                PanelLink("停止 AI 翻译 · 已翻译 ${tj.done} / ${tj.total} 句") { com.gugaart.ui.subtitle.SubtitleTranslate.stop() }
            } else if (hasText && !com.gugaart.ui.subtitle.isAiTranslated(snap.subtitleIndex)) {
                PanelLink("AI 翻译为中文") { com.gugaart.ui.subtitle.SubtitleTranslate.start(play, simplifyClient, g.deps.secure, false, g.scope) }
                PanelLink("AI 翻译 · 双语") { com.gugaart.ui.subtitle.SubtitleTranslate.start(play, simplifyClient, g.deps.secure, true, g.scope) }
            }
            tj?.failed?.let { BasicText(it, Modifier.padding(top = 4.dp), style = Guga.song(Guga.player.note, color = colors.faint)) }

            SubtitleQuickRows()
            SubtitleFineRows(play, snap)

            val fileHost = com.gugaart.ui.data.LocalFontImport.current
            fileHost?.pickSubtitle?.let { pickSub ->
                PanelLink("选择本地字幕文件…") {
                    simplifyScope.launch {

                        val line = try {
                            val picked = pickSub() ?: return@launch
                            com.gugaart.ui.subtitle.LocalSubtitleFile.load(play, picked)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            "无法读取此文件"
                        }
                        play.flash(line)
                    }
                }
            }

            if (snap.item != null) PanelLink("搜索字幕…") {
                close()
                com.gugaart.ui.subtitle.SubtitleSearchBoard.openInPlayer(play, g)
            }
        }
        PlayerPanel.Audio -> Column(Modifier.fillMaxSize().panelScroll().testTag("panel-audio")) {
            PanelHeader(panel)
            if (snap.audio.isEmpty()) BasicText("仅有一条音轨", Modifier.padding(top = 10.dp), style = Guga.song(Guga.player.body, color = colors.dim))
            for (t in snap.audio) trackLabel(snap, t, "Audio").let { n -> PanelOption(if (narrowNames) n.plain else n.text, t.selected, { t.index?.let(controller::selectAudio) }, sub = n.apart.takeIf { narrowNames }, note = n.tags.joinToString(" · ").ifEmpty { null }) }

            val boostRows = rememberAudioBoostRows(play)
            val audioOnly = rememberAudioOnlyAvailable(play)
            if (boostRows != null || audioOnly) PanelSection("声音")

            if (audioOnly) PanelStepper("仅音频", if (AudioOnly.on) "开" else "关", { toggleAudioOnly(play) }, { toggleAudioOnly(play) }, cycle = true)
            boostRows?.let { r ->
                Column(Modifier.testTag("panel-audio-boost")) {
                    if (r.canDialogue) PanelStepper("对白增强", if (r.dialogue) "开" else "关", { r.setDialogue(!r.dialogue) }, { r.setDialogue(!r.dialogue) }, cycle = true)
                    PanelStepper("音量增益", r.gainLabels[r.gainAt], { r.setGain(r.gainAt - 1) }, { r.setGain(r.gainAt + 1) })
                    r.note?.let { BasicText(it, Modifier.padding(top = 4.dp), style = Guga.song(Guga.player.note, color = colors.faint)) }
                }
            }
        }
        PlayerPanel.Speed -> Column(Modifier.fillMaxSize().panelScroll().testTag("panel-speed")) {
            PanelHeader(panel)

            val two = Guga.uiMode == com.gugugaga.ds.theme.UiMode.Phone

            val option: @Composable (Double) -> Unit = { r -> PanelOption(rateLabel(r), kotlin.math.abs(snap.rate - r) < 0.01, { controller.setRate(r) }, note = "正常".takeIf { r == 1.0 && !two }) }
            if (two) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (half in RATES.chunked((RATES.size + 1) / 2)) Column(Modifier.weight(1f)) { for (r in half) option(r) }
            } else for (r in RATES) option(r)

            PanelSection("定时关闭")
            val left = rememberSleepLeft(play, snap)
            val on = snap.sleep?.choice ?: com.gugugaga.app.player.SleepChoice.Off
            for (c in com.gugugaga.app.player.SLEEP_CHOICES) {
                val note = if (c == on && c is com.gugugaga.app.player.SleepChoice.Minutes) left?.let { "剩余 $it" } else null
                PanelOption(com.gugaart.ui.data.upstreamText(com.gugugaga.app.player.sleepChoiceLabel(c)), c == on, { controller.setSleepTimer(c) }, note = note)
            }

            HandMarkRows(play, snap)
        }
        PlayerPanel.Quality -> Column(Modifier.fillMaxSize().panelScroll().testTag("panel-quality")) {

            if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(snap.itemId)) TvBoxQualityPanel(lines, close) else {
            PanelHeader(panel)
            for (b in BITRATES) PanelOption(if (b == 0.0) "原画" else "${b.toInt()} Mbps", snap.maxBitrateMbps == b, { controller.setMaxBitrate(b) }, note = if (b == 0.0) specLine(snap.resolved?.mediaSource)?.substringBefore(" · ") else "转码")




            val sources = rememberPlayerSources(play, snap)
            if (sources.sources.size > 1) {

                PanelSection(sources.sectionTitle)
                val t = Guga.player

                val narrow = Guga.dimens.uiMode == com.gugugaga.ds.theme.UiMode.Phone
                for (s in sources.sources) {
                    val r = sources.rowText(s)
                    val playing = isPlayingSource(play, snap, s)
                    PanelOption(r.title, playing, {
                        sources.pick(s)
                        choosePlayerSource(play, g, snap, s)
                    }, sub = r.spec, tags = { com.gugaart.ui.screens.detail.SourceTags(r, t.note * 0.92f, 1.dp, gap = 6.dp * t.k, leadingGap = !narrow) },
                        lead = if (r.server == null) null else ({ com.gugaart.ui.screens.detail.SourceDot(r, 5.dp * t.k, gap = 6.dp * t.k) }),
                        tagsBelow = narrow)
                }
                com.gugaart.ui.screens.detail.SourceProgress(sources, t.note, 5.dp * t.k, Modifier.padding(top = 7.dp * t.k, start = 15.dp * t.k), lineGap = 3.dp * t.k)
            }
            }

            val shaderEngine by controller.engineFlow.collectAsState()
            val shaderStore = com.gugaart.ui.screens.settings.rememberGugaStore()
            val shaderPrefs by shaderStore.prefs.collectAsState()
            val shaderHost = com.gugaart.ui.data.LocalFontImport.current
            val shaderKey = com.gugaart.ui.data.shaderItemKey(snap.item?.seriesId, snap.itemId)
            val activeShader = shaderPrefs.shaderFor(shaderKey)
            if (shaderEntryVisible(shaderEngine?.shaders != null, shaderHost != null)) {
                PanelSection("着色器增强")
                for (s in ShaderPreset.entries) PanelOption(s.label, activeShader == s, { shaderStore.update { it.withItemShader(shaderKey, s) } }, note = s.note)
            }
            ShapeOptions(play)
        }
        PlayerPanel.Core -> Column(Modifier.fillMaxSize().panelScroll().testTag("panel-core")) {
            val options = remember(play) { coreOptionsFor(play, g) }

            val choosable = coreWordVisible(options)
            if (choosable) PanelHeader(panel) else PanelHeader(panel, title = INFO_WORD, kicker = "INFO")
            if (choosable) {

                val settingsNow by g.settings.state.collectAsState()
                val global = remember(settingsNow) { currentEnginePref(g) }
                val pref = remember(settingsNow, snap.itemId, PlayerRestart.tick) { filmEnginePref(play, g) }
                val running = engineShort(snap.engineId)
                for (o in options) {
                    PanelOption(o.label, o.pref == shownEnginePref(pref, snap.engineId), { PlayerRestart.switchEngine(play, g, o.pref) }, note = if (o.pref == com.gugugaga.app.player.EnginePref.Auto) "当前 $running" else o.note)
                }

                if (pref != global) PanelLink("设为默认") { setEngineDefault(play, g, pref) }
                PanelSection("播放信息")
            }

            val speed by rememberNetSpeed(controller)
            PanelInfo(rememberPlayInfo(controller, snap, speed))
            CopyPlayInfo(play)
        }
        PlayerPanel.Dm -> {
            val settings by danmaku.settingsState.collectAsState()
            val s = remember(settings) { danmaku.prefsNow().render }
            Column(Modifier.fillMaxSize().panelScroll().testTag("panel-dm")) {
                PanelHeader(panel)
                PanelOption("开", s.enabled, { danmaku.updateRender("enabled" to JsonPrimitive(true)) })
                PanelOption("关", !s.enabled, { danmaku.updateRender("enabled" to JsonPrimitive(false)) })
                PanelStepper("不透明度", pct(s.opacity), { danmaku.updateRender("opacity" to JsonPrimitive(stepped(s.opacity, -0.05, 0.1, 1.0))) }, { danmaku.updateRender("opacity" to JsonPrimitive(stepped(s.opacity, 0.05, 0.1, 1.0))) })
                PanelStepper("字号", pct(s.fontScale), { danmaku.updateRender("fontScale" to JsonPrimitive(stepped(s.fontScale, -0.1, 0.6, 2.5))) }, { danmaku.updateRender("fontScale" to JsonPrimitive(stepped(s.fontScale, 0.1, 0.6, 2.5))) })
                PanelStepper("区域", pct(s.area), { danmaku.updateRender("area" to JsonPrimitive(stepped(s.area, -0.1, 0.05, 1.0))) }, { danmaku.updateRender("area" to JsonPrimitive(stepped(s.area, 0.1, 0.05, 1.0))) })
                PanelStepper("速度", rateLabel(s.speed), { danmaku.updateRender("speed" to JsonPrimitive(stepped(s.speed, -0.25, 0.5, 2.0))) }, { danmaku.updateRender("speed" to JsonPrimitive(stepped(s.speed, 0.25, 0.5, 2.0))) })


                PanelSection("字体")
                val fonts = com.gugaart.ui.screens.settings.rememberImportedFonts()
                val importHost = com.gugaart.ui.data.LocalFontImport.current
                val importScope = androidx.compose.runtime.rememberCoroutineScope()
                if (importHost?.canPick == true) PanelLink("导入字体…") { importScope.launch { importHost.pick()?.let { fonts.import(it) } } }
                for (c in rememberDanmakuFontChoices(danmaku, s.font)) PanelOption(c.label, c.selected, c.pick, note = c.note)
                PanelSection("粗细")
                for (w in DanmakuWeight.entries) PanelOption(w.label, s.weight == w, { danmaku.updateRender("weight" to JsonPrimitive(w.id)) })
                PanelSection("弹幕来源")
                val danmakuConfigured = com.gugaart.ui.danmaku.rememberDanmakuConfigured()
                val danmakuUnconfigured = (danmaku.state.phase == com.gugugaga.danmaku.match.DanmakuPhase.Unconfigured || !danmakuConfigured) &&
                    LocalDanmakuSlotOverride.current == null &&
                    DanmakuPickerBoard.stateOverride == null
                PanelLink(DanmakuSeasonGuard.status(snap.itemId) ?: slots.danmakuStatus?.invoke() ?: if (danmakuUnconfigured) "未配置" else "未匹配") {
                    close()
                    if (danmakuUnconfigured) g.nav.navigate(Route.Settings("danmaku")) else DanmakuPickerBoard.open = true
                }
                PanelLink("切换弹幕 / 手动搜索") {
                    close()
                    DanmakuPickerBoard.open = true
                }
                if (danmaku.query.hasPeaks) PanelLink("跳转到下一个高能点") { danmaku.nextPeak(positionMs())?.let { play.seekTo(it) } }
            }
        }
        PlayerPanel.Cast -> com.gugaart.ui.cast.CastPanelBody(play)
        PlayerPanel.Next -> Column(Modifier.fillMaxSize().testTag("panel-next")) {
            val next = snap.next
            PanelHeader(panel, kicker = "NEXT · 片尾")
            if (next != null) {
                val t = Guga.player

                val face = com.gugaart.ui.tv.player.rememberPlayedArt(snap, art)
                NextPicturePlate(rememberNextPicture(snap, face, emptySet()), 160.dp * t.k, 90.dp * t.k, hold = true)

                val said = episodeLines(next.indexNumber, next.name)
                BasicText(said.number ?: "下一集", Modifier.padding(top = 8.dp), style = Guga.note(t.option, colors.spot), maxLines = 1)
                if (said.title.isNotEmpty()) BasicText(said.title, Modifier.testTag("next-name"), style = Guga.song(t.option * 1.08f, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Rules.ticksToSec(next.runTimeTicks)?.let { BasicText(Rules.minutes(it), Modifier.padding(top = 2.dp), style = Guga.song(t.note, color = colors.dim), maxLines = 1) }

                val left = if (nextLeft != null) nextLeft() else rememberNextCountdown(play, snap, positionMs, snap.resolved?.durationMs?.toDouble() ?: 0.0)
                val cancel: @Composable (Modifier) -> Unit = { m ->
                    com.gugaart.ui.components.TextLink("取消", {
                        controller.cancelAutoNext()
                        close()
                    }, m.testTag("next-cancel"), color = colors.dim)
                }
                if (Guga.dimens.uiMode == com.gugugaga.ds.theme.UiMode.Phone) {

                    PrimaryButton(nextButtonLabel(left), { controller.playNext() }, Modifier.padding(top = 10.dp).fillMaxWidth().testTag("next-play"), icon = null)
                    cancel(Modifier.align(androidx.compose.ui.Alignment.End))
                } else androidx.compose.foundation.layout.Row(Modifier.padding(top = 10.dp).fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    PrimaryButton(nextButtonLabel(left), { controller.playNext() }, Modifier.weight(1f).testTag("next-play"))
                    cancel(Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}






@Composable
fun rememberPlayerSources(play: PlaySession, snap: PlayerSnapshot): com.gugaart.ui.screens.detail.SourcesState {
    val onRemote = play.remote
    val browse = com.gugaart.ui.data.LocalBrowseServer.current
    return com.gugaart.ui.screens.detail.rememberSourcesState(
        if (browse != null) snap.itemId else onRemote?.homeItemId ?: snap.itemId, snap.item?.type, snap.item?.providerIds.orEmpty(),
        if (onRemote != null && browse == null) emptyList() else snap.versions, snap.item?.name.orEmpty(),
    )
}


fun isPlayingSource(play: PlaySession, snap: PlayerSnapshot, s: com.gugaart.ui.data.PlaySource): Boolean {
    val onRemote = play.remote
    return s.mediaSource.id == snap.sourceId && if (s.kind == com.gugaart.ui.data.SourceKind.OtherServer) {
        onRemote?.serverId == s.serverId && s.itemId == snap.itemId
    } else {
        onRemote == null && s.itemId == snap.itemId
    }
}





fun choosePlayerSource(play: PlaySession, g: com.gugugaga.app.AppGraph, snap: PlayerSnapshot, s: com.gugaart.ui.data.PlaySource) {
    if (RemotePlay.choose(play, g, s)) return
    if (s.itemId == snap.itemId) play.controller.setSource(s.mediaSource.id)
    else PlayerRestart.switchItem(play, g, s.itemId, s.mediaSource.id)
}

@Composable
fun SubtitleQuickRows() {
    val store = com.gugaart.ui.screens.settings.rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val s = prefs.subStyle
    val choices = rememberSubtitleFontChoices()
    PanelStepper(
        "字号", com.gugaart.ui.data.subScaleText(s.scale),
        { store.update { it.copy(subStyle = it.subStyle.copy(scale = com.gugaart.ui.data.subScaleStep(it.subStyle.scale, -1))) } },
        { store.update { it.copy(subStyle = it.subStyle.copy(scale = com.gugaart.ui.data.subScaleStep(it.subStyle.scale, 1))) } },
    )
    val at = choices.indexOfFirst { it.selected }.coerceAtLeast(0)
    PanelStepper(
        "字体", choices.getOrNull(at)?.let { c -> listOfNotNull(c.label, c.note?.takeIf { n -> n != "导入" }).joinToString(" · ") }.orEmpty(),
        { choices.getOrNull((at - 1 + choices.size) % choices.size)?.pick?.invoke() },
        { choices.getOrNull((at + 1) % choices.size)?.pick?.invoke() },
        cycle = true,
    )
}


data class SubFineRows(val position: Boolean, val outline: Boolean, val brightness: Boolean)

fun subFineRows(engine: EngineId?, hdr: Boolean): SubFineRows =
    SubFineRows(engine == EngineId.Mpv || engine == EngineId.Exoplayer, engine == EngineId.Mpv, hdr && engine != null)


internal fun isHdrPicture(snap: PlayerSnapshot): Boolean {
    val streams = (snap.versions.firstOrNull { it.id == snap.sourceId } ?: snap.versions.firstOrNull())?.mediaStreams
    return hdrKind(streams?.let { com.gugugaga.core.defaultVideoStream(it) }) != null
}


fun subMarginMaxPercent(style: com.gugaart.ui.data.SubStylePrefs, engine: EngineId?): Int =
    ((if (engine == EngineId.Mpv) minOf(com.gugaart.ui.data.SUB_MARGIN_MAX, 0.5 * style.scale) else com.gugaart.ui.data.SUB_MARGIN_MAX) * 100).toInt()


fun subMarginPercent(style: com.gugaart.ui.data.SubStylePrefs, engine: EngineId?): Int =
    ((style.effectiveMarginY ?: if (engine == EngineId.Mpv) 0.05 else 0.08) * 100).roundToInt().coerceIn(0, subMarginMaxPercent(style, engine))

@Composable
private fun SubtitleFineRows(play: PlaySession, snap: PlayerSnapshot) {
    val store = com.gugaart.ui.screens.settings.rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val engine by play.controller.engineFlow.collectAsState()
    val s = prefs.subStyle
    val rows = subFineRows(engine?.id, isHdrPicture(snap))
    fun set(f: (com.gugaart.ui.data.SubStylePrefs) -> com.gugaart.ui.data.SubStylePrefs) = store.update { it.copy(subStyle = f(it.subStyle)) }
    if (rows.position) {
        val at = subMarginPercent(s, engine?.id)
        fun move(d: Int) = set { it.copy(marginY = (at + d).coerceIn(0, subMarginMaxPercent(it, engine?.id)) / 100.0) }
        PanelStepper("位置", "$at%", { move(-1) }, { move(1) })
    }
    if (rows.outline) {
        val all = com.gugaart.ui.data.SubOutline.entries
        fun turn(d: Int) = set { it.copy(outline = all[(all.indexOf(it.outline) + d + all.size) % all.size]) }
        PanelStepper("描边", s.outline.label, { turn(-1) }, { turn(1) }, cycle = true)
    }
    if (rows.brightness) {
        val all = com.gugaart.ui.data.SUB_HDR_LEVELS
        fun turn(d: Int) = set { it.copy(hdrDim = all[(all.indexOf(it.hdrDim).coerceAtLeast(0) + d).coerceIn(0, all.lastIndex)]) }
        PanelStepper("调暗", com.gugaart.ui.data.subHdrText(s.hdrDim), { turn(-1) }, { turn(1) })
    }
}


@Composable
fun rememberSubtitleFontChoices(): List<com.gugaart.ui.data.FontChoice> {
    val store = com.gugaart.ui.screens.settings.rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val fonts = rememberStyleFonts()
    val states by fonts.states.collectAsState()
    val imported by com.gugaart.ui.screens.settings.rememberImportedFonts().state.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return com.gugaart.ui.data.subtitleFontChoices(
        prefs.subStyle.font, imported, states,
        { id -> store.update { it.copy(subStyle = it.subStyle.copy(font = id)) } },
        { f -> scope.launch { fonts.ensure(f) } },
    )
}


@Composable
fun rememberDanmakuFontChoices(danmaku: PlayerDanmaku, upstream: com.gugugaga.danmaku.settings.DanmakuFont): List<com.gugaart.ui.data.FontChoice> {
    val store = com.gugaart.ui.screens.settings.rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val importedStore = com.gugaart.ui.screens.settings.rememberImportedFonts()
    val imported by importedStore.state.collectAsState()
    val fonts = rememberStyleFonts()
    val states by fonts.states.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    return com.gugaart.ui.data.danmakuFontChoices(
        upstream, prefs.danmakuFont, imported, states,
        setUpstream = { danmaku.updateRender("font" to JsonPrimitive(it.id)) },
        setExtra = { id -> store.update { it.copy(danmakuFont = id) } },
        selectImported = importedStore::select,
        prefetch = { f -> scope.launch { fonts.ensure(f) } },
    )
}
