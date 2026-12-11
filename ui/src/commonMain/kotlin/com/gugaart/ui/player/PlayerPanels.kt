package com.gugaart.ui.player

import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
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
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.artOf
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

/** 倍速的档位。 */
val RATES = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 3.0)

/** 画质（码率上限）的档位：0 = 原画（不限）。超过上限时由服务器转码——这是上游 `setMaxBitrate` 的行为。 */
val BITRATES = listOf(0.0, 20.0, 10.0, 6.0, 3.0)

/** 步进一格并夹在范围里（保留两位小数，免得 0.1 加十次不是 1）。 */
fun stepped(v: Double, delta: Double, min: Double, max: Double): Double = (((v + delta) * 100).roundToInt() / 100.0).coerceIn(min, max)

/**
 * 页边面板的内容。每个面板的条目都取自上游已有的功能（`PlayController` 的命令、上游弹幕面板的设置键），不增不减；这里只管排版。
 */
@Composable
fun PanelBody(panel: PlayerPanel, play: PlaySession, snap: PlayerSnapshot, danmaku: PlayerDanmaku, slots: PlayerSlots, art: Art, positionMs: () -> Double, close: () -> Unit) {
    val g = LocalGraph.current
    val controller = play.controller
    val colors = Guga.colors
    when (panel) {
        PlayerPanel.Eps -> EpisodePanel(snap)
        PlayerPanel.Sub -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("panel-sub")) {
            PanelHeader(panel)
            // 字幕智能匹配（1.4.1 U2）：「找到精确匹配的字幕：… · 用上」/「已自动加载：… · 撤销」，没有就不占地方
            com.gugaart.ui.subtitle.AutoBestPanelLine(play)
            PanelOption("关", snap.subtitleIndex == null, { play.chooseSubtitle(null) })
            // 中文字幕排前面（简体 → 中文 → 繁体 → 其他）
            for (t in orderedSubtitles(snap)) {
                // 没名字的字幕上游已经给了「未命名」这类标签；同名的靠徽标区分
                val n = trackLabel(snap, t, "Subtitle")
                PanelOption(n.text, t.index == snap.subtitleIndex, { play.chooseSubtitle(t.index) }, note = n.tags.joinToString(" · ").ifEmpty { null })
            }
            // 双语字幕（1.6 C1）：「第二字幕」关 / 选一条，排在画面上方；只有 mpv 内核才有这一行；按片记住
            rememberSecondSubtitleRow(play, snap)?.let { r ->
                val n = r.labels.size
                Column(Modifier.testTag("panel-sub-second")) {
                    PanelStepper(
                        "第二字幕", r.labels[r.at], { r.pick((r.at - 1 + n) % n) }, { r.pick((r.at + 1) % n) }, cycle = true,
                        labelAbove = Guga.dimens.uiMode == com.gugugaga.ds.theme.UiMode.Phone,
                    )
                }
            }
            // 字幕时间（审计批次 P）：带正负号；按「这一集 + 这条字幕」记住（SubtitleTiming.kt）
            if (snap.subtitleIndex != null) SubtitleTimingRow(snap.subtitleDelayMs, play::stepSubtitleTiming) { play.setSubtitleTiming(0) }
            // 繁 → 简（2.2）：文字字幕才有；转好的当「仅本次」的一条加进来并选上
            val simplifyClient = g.session.session.value?.client
            val simplifyScope = androidx.compose.runtime.rememberCoroutineScope()
            val hasText = snap.subtitleIndex != null && com.gugaart.ui.subtitle.SubtitleSimplify.available(play, simplifyClient)
            if (hasText) {
                PanelLink("转成简体") {
                    simplifyScope.launch { play.flash(com.gugaart.ui.subtitle.SubtitleSimplify.run(play, simplifyClient)) }
                }
            }
            // AI 翻译（2.2）：设置里填的接口；翻着的时候这里是进度 + 停止
            val tj = com.gugaart.ui.subtitle.SubtitleTranslate.current?.takeIf { it.itemId == snap.itemId }
            if (tj != null && tj.running) {
                PanelLink("停止 AI 翻译 · 已翻 ${tj.done} / ${tj.total} 句") { com.gugaart.ui.subtitle.SubtitleTranslate.stop() }
            } else if (hasText && !com.gugaart.ui.subtitle.isAiTranslated(snap.subtitleIndex)) {
                PanelLink("AI 翻译成中文") { com.gugaart.ui.subtitle.SubtitleTranslate.start(play, simplifyClient, g.deps.secure, false, g.scope) }
                PanelLink("AI 翻译 · 双语") { com.gugaart.ui.subtitle.SubtitleTranslate.start(play, simplifyClient, g.deps.secure, true, g.scope) }
            }
            tj?.failed?.let { BasicText(it, Modifier.padding(top = 4.dp), style = Guga.song(Guga.player.note, color = colors.faint)) }
            // 字幕样式的两行快调（1.4.1）：字号、字体；和 设置 › 字幕与音轨 › 字幕样式 同一个键，引擎即时生效（RememberSubtitleStyleApply）
            SubtitleQuickRows()
            // 选本地字幕文件（2.2）：srt / ass / zip；电视没有文件选择器（pickSubtitle = null）
            val fileHost = com.gugaart.ui.data.LocalFontImport.current
            fileHost?.pickSubtitle?.let { pickSub ->
                PanelLink("选本地字幕文件…") {
                    simplifyScope.launch {
                        // 云盘的文件读不到（离线、最近列表里已删掉的）会抛异常：说一句，不让它把播放器带崩（2.2 审查）
                        val line = try {
                            val picked = pickSub() ?: return@launch
                            com.gugaart.ui.subtitle.LocalSubtitleFile.load(play, picked)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            "读不了这个文件"
                        }
                        play.flash(line)
                    }
                }
            }
            // 字幕搜索（1.4.0，docs/subtitle-search.md）：面板收起，左边出搜索栏（画面在右边照常放）
            if (snap.item != null) PanelLink("搜索字幕…") {
                close()
                com.gugaart.ui.subtitle.SubtitleSearchBoard.openInPlayer(play, g)
            }
        }
        PlayerPanel.Audio -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("panel-audio")) {
            PanelHeader(panel)
            if (snap.audio.isEmpty()) BasicText("只有一条音轨", Modifier.padding(top = 10.dp), style = Guga.song(Guga.player.body, color = colors.dim))
            for (t in snap.audio) trackLabel(snap, t, "Audio").let { n -> PanelOption(n.text, t.selected, { t.index?.let(controller::selectAudio) }, note = n.tags.joinToString(" · ").ifEmpty { null }) }
            // 对白增强 / 音量增益（2.2）：全局记住；内核做不了就不出
            val boostRows = rememberAudioBoostRows(play)
            val audioOnly = rememberAudioOnlyAvailable(play)
            if (boostRows != null || audioOnly) PanelSection("声音")
            // 只听声音（2.2，手机）：画面关掉，锁屏 / 切走接着放
            if (audioOnly) PanelStepper("只听声音", if (AudioOnly.on) "开" else "关", { toggleAudioOnly(play) }, { toggleAudioOnly(play) }, cycle = true)
            boostRows?.let { r ->
                Column(Modifier.testTag("panel-audio-boost")) {
                    if (r.canDialogue) PanelStepper("对白增强", if (r.dialogue) "开" else "关", { r.setDialogue(!r.dialogue) }, { r.setDialogue(!r.dialogue) }, cycle = true)
                    PanelStepper("音量增益", r.gainLabels[r.gainAt], { r.setGain(r.gainAt - 1) }, { r.setGain(r.gainAt + 1) })
                    r.note?.let { BasicText(it, Modifier.padding(top = 4.dp), style = Guga.song(Guga.player.note, color = colors.faint)) }
                }
            }
        }
        PlayerPanel.Speed -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("panel-speed")) {
            PanelHeader(panel)
            for (r in RATES) PanelOption(rateLabel(r), kotlin.math.abs(snap.rate - r) < 0.01, { controller.setRate(r) }, note = "正常".takeIf { r == 1.0 })
            // 定时关闭（2.2）：到点暂停；「播完这一集」不自动接下一集
            PanelSection("定时关闭")
            val left = rememberSleepLeft(play, snap)
            val on = snap.sleep?.choice ?: com.gugugaga.app.player.SleepChoice.Off
            for (c in com.gugugaga.app.player.SLEEP_CHOICES) {
                val note = if (c == on && c is com.gugugaga.app.player.SleepChoice.Minutes) left?.let { "剩 $it" } else null
                PanelOption(com.gugugaga.app.player.sleepChoiceLabel(c), c == on, { controller.setSleepTimer(c) }, note = note)
            }
        }
        PlayerPanel.Quality -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("panel-quality")) {
            PanelHeader(panel)
            for (b in BITRATES) PanelOption(if (b == 0.0) "原画" else "${b.toInt()} Mbps", snap.maxBitrateMbps == b, { controller.setMaxBitrate(b) }, note = if (b == 0.0) specLine(snap.resolved?.mediaSource)?.substringBefore(" · ") else "转码")
            // 版本 = 「源」（1.5.0：本台的版本 + 没被合并的重复片），只有一个时不出现。选中 = 正在放的那一个。
            // 同一条目的另一个版本：上游 setSource（原来的做法）；重复片（另一个条目）：在当前位置重开那一个条目。点了都记住（下次默认它）
            // 1.5.0 B3：别台的源（OtherServer）也列在这里；放着别台的源时，这一栏认的仍是本台的条目（路由里那一个），
            // 「正在放」按服务器 + 条目 + 片源认（几台服务器上的条目 id 可能一样）
            val sources = rememberPlayerSources(play, snap)
            if (sources.sources.size > 1) {
                // 有别的服务器参与时这一栏叫「源」，每行前面是服务器名和小圆点；最后是别台的进展（B2-UI）
                PanelSection(sources.sectionTitle)
                val t = Guga.player
                // 手机横屏的页边只有 170：小签挪到名字下面，「服务器名 · 版本名」先读得全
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
            // 着色器增强（Anime4K / FSR）：只有 mpv 系内核 + 能写文件的平台才画；按片记住（RememberShaderApply），不影响别的片子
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
        }
        PlayerPanel.Core -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("panel-core")) {
            val options = remember(play) { coreOptionsFor(play, g) }
            // 只有一个内核（iOS / macOS 只有 MPV）：这一格叫「信息」，面板里只有播放信息
            val choosable = coreWordVisible(options)
            if (choosable) PanelHeader(panel) else PanelHeader(panel, title = INFO_WORD, kicker = "INFO")
            if (choosable) {
                // 自动 · EXO · VLC · MPV（只列这台设备上真有的）；选了 = 只对这一部生效（按片记住，P1-1），在当前位置用它接着放
                val settingsNow by g.settings.state.collectAsState()
                val global = remember(settingsNow) { currentEnginePref(g) }
                val pref = remember(settingsNow, snap.itemId, PlayerRestart.tick) { filmEnginePref(play, g) }
                val running = engineShort(snap.engineId)
                for (o in options) {
                    PanelOption(o.label, o.pref == shownEnginePref(pref, snap.engineId), { PlayerRestart.switchEngine(play, g, o.pref) }, note = if (o.pref == com.gugugaga.app.player.EnginePref.Auto) "现在 $running" else o.note)
                }
                // 这一部和默认不一样时，底下一行「设为默认」：点了才改全局首选
                if (pref != global) PanelLink("设为默认") { setEngineDefault(play, g, pref) }
                PanelSection("播放信息")
            }
            // 播放信息（2026-12-08，PlayInfo.kt）：面板开着时每秒刷新
            val speed by rememberNetSpeed(controller)
            PanelInfo(rememberPlayInfo(controller, snap, speed))
        }
        PlayerPanel.Dm -> {
            val settings by danmaku.settingsState.collectAsState()
            val s = remember(settings) { danmaku.prefsNow().render }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("panel-dm")) {
                PanelHeader(panel)
                PanelOption("开", s.enabled, { danmaku.updateRender("enabled" to JsonPrimitive(true)) })
                PanelOption("关", !s.enabled, { danmaku.updateRender("enabled" to JsonPrimitive(false)) })
                PanelStepper("不透明", pct(s.opacity), { danmaku.updateRender("opacity" to JsonPrimitive(stepped(s.opacity, -0.05, 0.1, 1.0))) }, { danmaku.updateRender("opacity" to JsonPrimitive(stepped(s.opacity, 0.05, 0.1, 1.0))) })
                PanelStepper("字号", pct(s.fontScale), { danmaku.updateRender("fontScale" to JsonPrimitive(stepped(s.fontScale, -0.1, 0.6, 2.5))) }, { danmaku.updateRender("fontScale" to JsonPrimitive(stepped(s.fontScale, 0.1, 0.6, 2.5))) })
                PanelStepper("区域", pct(s.area), { danmaku.updateRender("area" to JsonPrimitive(stepped(s.area, -0.1, 0.05, 1.0))) }, { danmaku.updateRender("area" to JsonPrimitive(stepped(s.area, 0.1, 0.05, 1.0))) })
                PanelStepper("速度", rateLabel(s.speed), { danmaku.updateRender("speed" to JsonPrimitive(stepped(s.speed, -0.25, 0.5, 2.0))) }, { danmaku.updateRender("speed" to JsonPrimitive(stepped(s.speed, 0.25, 0.5, 2.0))) })
                // 弹幕字体（1.4.1：和字幕共用同一套）：导入的排最上面，再系统 + 思源黑体 / 思源宋体 / 霞鹜文楷 / 得意黑 / 站酷快乐体。
                // 上游有的写上游的键 danmaku.render.font；上游没有的（思源宋体、站酷快乐体、导入的）经上游的缝 LocalDanmakuFontOverride 画（StyleApply.kt）
                PanelSection("字体")
                val fonts = com.gugaart.ui.screens.settings.rememberImportedFonts()
                val importHost = com.gugaart.ui.data.LocalFontImport.current
                val importScope = androidx.compose.runtime.rememberCoroutineScope()
                if (importHost?.canPick == true) PanelLink("导入字体…") { importScope.launch { importHost.pick()?.let { fonts.import(it) } } }
                for (c in rememberDanmakuFontChoices(danmaku, s.font)) PanelOption(c.label, c.selected, c.pick, note = c.note)
                PanelSection("粗细")
                for (w in DanmakuWeight.entries) PanelOption(w.label, s.weight == w, { danmaku.updateRender("weight" to JsonPrimitive(w.id)) })
                PanelSection("弹幕源")
                val danmakuConfigured = com.gugaart.ui.danmaku.rememberDanmakuConfigured()
                val danmakuUnconfigured = (danmaku.state.phase == com.gugugaga.danmaku.match.DanmakuPhase.Unconfigured || !danmakuConfigured) &&
                    LocalDanmakuSlotOverride.current == null &&
                    DanmakuPickerBoard.stateOverride == null
                PanelLink(DanmakuSeasonGuard.status(snap.itemId) ?: slots.danmakuStatus?.invoke() ?: if (danmakuUnconfigured) "未配置" else "未匹配") {
                    close()
                    if (danmakuUnconfigured) g.nav.navigate(Route.Settings("danmaku")) else DanmakuPickerBoard.open = true
                }
                PanelLink("换弹幕 / 手动搜索") {
                    close()
                    DanmakuPickerBoard.open = true
                }
                if (danmaku.query.hasPeaks) PanelLink("跳到下一个高能点") { danmaku.nextPeak(positionMs())?.let { controller.seekTo(it) } }
            }
        }
        PlayerPanel.Cast -> com.gugaart.ui.cast.CastPanelBody(play)
        PlayerPanel.Next -> Column(Modifier.fillMaxSize().testTag("panel-next")) {
            val next = snap.next
            PanelHeader(panel, kicker = "NEXT · 片尾")
            if (next != null) {
                val client = g.session.session.collectAsState().value?.client
                val t = Guga.player
                Thumb(client?.artOf(next)?.thumb, Rules.episodeNo(next.indexNumber ?: 0), 160.dp * t.k)
                BasicText("第 ${next.indexNumber ?: ""} 集", Modifier.padding(top = 8.dp), style = Guga.note(t.option, colors.spot), maxLines = 1)
                BasicText(next.name, style = Guga.song(t.option * 1.08f, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Rules.ticksToSec(next.runTimeTicks)?.let { BasicText(Rules.minutes(it), Modifier.padding(top = 2.dp), style = Guga.song(t.note, color = colors.dim), maxLines = 1) }
                // P1-3：进了片尾标记倒数 10 秒（「下一集 · 8」），旁边「取消」= 不再自动接（上游 cancelAutoNext）
                val left = rememberNextCountdown(play, snap, positionMs, snap.resolved?.durationMs?.toDouble() ?: 0.0)
                val cancel: @Composable (Modifier) -> Unit = { m ->
                    com.gugaart.ui.components.TextLink("取消", {
                        controller.cancelAutoNext()
                        close()
                    }, m.testTag("next-cancel"), color = colors.dim)
                }
                if (Guga.dimens.uiMode == com.gugugaga.ds.theme.UiMode.Phone) {
                    // 手机横屏的页边只有 160：按钮占满一行（不带图标，「下一集 · 8」不被截断），「取消」在它下面靠右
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

/** 字幕面板里的两行快调：字号（50 % – 200 %）、字体（‹ › 轮着换；要下载的那款换到它就开始下）。 */
/**
 * 播放器「画质」里的「源」（手机 / 电脑的面板、电视的页边同一份）：本台的版本 + 没被合并的重复片 + 别台的源（1.5.0）。
 * 放着别台的源时这一栏认的仍是本台的条目（路由里那一个）；路由本身就是别台的条目时（1.6 A1，[LocalBrowseServer]）认正在放的这一集。
 */
@Composable
fun rememberPlayerSources(play: PlaySession, snap: PlayerSnapshot): com.gugaart.ui.screens.detail.SourcesState {
    val onRemote = play.remote
    val browse = com.gugaart.ui.data.LocalBrowseServer.current
    return com.gugaart.ui.screens.detail.rememberSourcesState(
        if (browse != null) snap.itemId else onRemote?.homeItemId ?: snap.itemId, snap.item?.type, snap.item?.providerIds.orEmpty(),
        if (onRemote != null && browse == null) emptyList() else snap.versions, snap.item?.name.orEmpty(),
    )
}

/** 这一行是不是正在放的那一个：别台的按服务器 + 条目 + 片源认（几台服务器上的条目 id 可能一样）。 */
fun isPlayingSource(play: PlaySession, snap: PlayerSnapshot, s: com.gugaart.ui.data.PlaySource): Boolean {
    val onRemote = play.remote
    return s.mediaSource.id == snap.sourceId && if (s.kind == com.gugaart.ui.data.SourceKind.OtherServer) {
        onRemote?.serverId == s.serverId && s.itemId == snap.itemId
    } else {
        onRemote == null && s.itemId == snap.itemId
    }
}

/**
 * 选了一行源：别台的 / 从别台切回本台 = 上游 switchServer（同一个内核、当前位置接着放、进度只报正在播的那台）；
 * 同一条目的另一个版本 = setSource；重复片 = 在当前位置重开那一个条目。
 */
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

/** 字幕的字体单子（[com.gugaart.ui.data.subtitleFontChoices]），接好 store / 字体文件仓。 */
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

/** 弹幕的字体单子（[com.gugaart.ui.data.danmakuFontChoices]），接好上游的弹幕设置、画报的 store、导入字体仓、字体文件仓。 */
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
