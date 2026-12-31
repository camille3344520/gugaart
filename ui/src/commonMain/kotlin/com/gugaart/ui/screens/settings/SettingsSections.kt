package com.gugaart.ui.screens.settings

import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import androidx.compose.animation.AnimatedVisibility
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.data.GugaPrefs
import androidx.compose.ui.text.style.TextOverflow
import com.gugaart.ui.screens.home.CoverDeck
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.publicLibraries
import com.gugaart.ui.data.loadLibraryViews
import com.gugaart.ui.data.moved
import com.gugaart.ui.data.toggled
import com.gugaart.ui.data.orderedLibraries
import com.gugaart.ui.data.LIBRARIES_NOTE
import com.gugaart.ui.data.librariesOf
import com.gugaart.ui.data.withLibraries
import com.gugaart.ui.data.LibraryPref
import com.gugaart.ui.screens.home.HomeRows
import com.gugaart.ui.update.updater
import com.gugaart.ui.components.ConfirmSheet
import com.gugaart.ui.screens.LocalPageState
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.icons.GuguIcon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ActionWord
import com.gugaart.ui.components.CheckWord
import com.gugaart.ui.components.InfoRow
import com.gugaart.ui.components.InputLine
import com.gugaart.ui.components.MoveKeys
import com.gugaart.ui.components.OnOff
import com.gugaart.ui.components.PickOption
import com.gugaart.ui.components.PickRow
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.Segmented
import com.gugaart.ui.components.SettingGroup
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.components.Stepper
import com.gugaart.ui.components.ValueChevron
import com.gugaart.ui.components.ValueText
import com.gugaart.ui.components.progressLine
import com.gugaart.ui.data.GUGA_SUBTITLE_LANGS
import com.gugaart.ui.data.SubtitleDefault
import com.gugaart.ui.data.effectiveSubtitleLangs
import com.gugaart.ui.data.upstreamText
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.danmaku.DanmakuProbeVisual
import com.gugugaga.app.danmaku.danmakuProbeChipLabel
import com.gugugaga.app.danmaku.danmakuProbeVerdict
import com.gugugaga.danmaku.match.DanmakuCacheProbe
import com.gugugaga.app.nav.Route
import com.gugugaga.app.net.detectSystemProxy
import com.gugugaga.app.player.ACCEL_CONNECTIONS_KEY
import com.gugugaga.app.player.ACCEL_CONNECTION_CHOICES
import com.gugugaga.app.player.STRM_PROXY_MODE_KEY
import com.gugugaga.app.player.STRM_SETTINGS_SECTION
import com.gugugaga.app.player.StrmSettings
import com.gugugaga.app.search.SearchHistoryStore
import com.gugugaga.app.settings.AUDIO_LANGS
import com.gugugaga.app.settings.BITRATE_CHOICES_MBPS
import com.gugugaga.app.settings.DANMAKU_SOURCE_NAMES
import com.gugugaga.app.settings.DEFAULT_DANMAKU_RENDER_JSON
import com.gugugaga.app.settings.DEFAULT_DANMAKU_SOURCES
import com.gugugaga.app.settings.GLASS_STRENGTH_MAX
import com.gugugaga.app.settings.GLASS_STRENGTH_MIN
import com.gugugaga.app.settings.LangOption
import com.gugugaga.app.settings.PerfPref
import com.gugugaga.app.settings.SEEK_STEP_CHOICES_SEC
import com.gugugaga.app.settings.bitrateLabel
import com.gugugaga.app.settings.codesFromKeys
import com.gugugaga.app.settings.danmakuPrefs
import com.gugugaga.app.settings.describePriority
import com.gugugaga.app.settings.engineChoices
import com.gugugaga.app.settings.extraCodes
import com.gugugaga.app.settings.formatBytes
import com.gugugaga.app.settings.formatOffset
import com.gugugaga.app.settings.jsonStrings
import com.gugugaga.app.settings.keysFromCodes
import com.gugugaga.app.settings.moved
import com.gugugaga.app.settings.parseBlockWords
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.danmaku.settings.DanmakuWeight
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.floor






private fun num(v: Double): JsonPrimitive = if (v == floor(v) && kotlin.math.abs(v) < 1e15) JsonPrimitive(v.toLong()) else JsonPrimitive(v)



@Composable
internal fun AppearanceSection(pick: String?) {
    val g = LocalGraph.current
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val settings by g.settings.state.collectAsState()
    val ui = settings.uiSettings

    SettingGroup("界面", "INTERFACE")
    SettingRow("主题色跟随海报", tag = "set-spot") {
        OnOff(prefs.spotColorFollowsCover, { on -> store.update { it.copy(spotColorFollowsCover = on) } })
    }

    val strength = ui.glassStrength
    SettingRow("玻璃强度", tag = "set-glass") {
        Stepper(
            percentText(strength),
            { g.settings.patch("ui", "glass" to num(stepRange(strength, 0.1, GLASS_STRENGTH_MIN, GLASS_STRENGTH_MAX, -1))) },
            { g.settings.patch("ui", "glass" to num(stepRange(strength, 0.1, GLASS_STRENGTH_MIN, GLASS_STRENGTH_MAX, 1))) },
            canMinus = strength > GLASS_STRENGTH_MIN + 0.001,
            canPlus = strength < GLASS_STRENGTH_MAX - 0.001,
        )
    }
    val perfLabels = listOf(PerfPref.Auto to "自动", PerfPref.High to "高", PerfPref.Mid to "中", PerfPref.Low to "低")
    PickRow(
        "材质",
        perfLabels.first { it.first == ui.perf }.second,
        perfLabels.map { (p, l) -> PickOption(p, l) },
        listOf(ui.perf),
        { g.settings.patch("ui", "perf" to JsonPrimitive(it.id)) },
        tag = "set-perf",
        startOpen = pick == "perf",
    )

    SettingRow("吉祥物", tag = "set-mascot") {
        Segmented(com.gugaart.ui.data.MascotPref.entries.map { it to it.label }, prefs.mascot, { m -> store.update { it.copy(mascot = m) } })
    }

    SettingGroup("首页", "HOME")
    HomeRowsSetting(prefs, store, pick == "homeRows")
    LibrariesSetting(pick == "libraries")
    SettingRow("封面自动轮播", tag = "set-coverAutoFlip") {
        OnOff(prefs.coverAutoFlip, { on -> store.update { it.copy(coverAutoFlip = on) } })
    }
    if (Guga.uiMode != UiMode.Phone) SettingRow("闲置返回首页", note = "10 分钟无操作", tag = "set-idleHome") {
        OnOff(prefs.idleHomeFor(g.deps.uiMode), { on -> store.update { it.copy(idleHome = on) } })
    }

    SettingGroup("详情页", "DETAIL")
    SettingRow("防剧透", note = "隐藏未看分集的简介，并模糊分集图", tag = "set-spoilerGuard") {
        OnOff(prefs.spoilerGuard, { on -> store.update { it.copy(spoilerGuard = on) } })
    }
}


@Composable
private fun HomeRowsSetting(prefs: GugaPrefs, store: GugaSettingsStore, startOpen: Boolean) {
    val colors = Guga.colors
    val type = Guga.type
    val rows = HomeRows.defaults(Guga.uiMode)
    val order = HomeRows.order(prefs.homeRowOrder, rows)
    val shown = HomeRows.shown(prefs, rows)
    var open by remember { mutableStateOf(startOpen) }
    SettingRow("首页栏目", note = shown.joinToString(" › ") { HomeRows.LABELS[it] ?: it }.ifEmpty { "全部隐藏" }, tag = "set-homeRows", onClick = { open = !open }) {
        ValueChevron("${shown.size} 栏", open)
    }
    if (!open) return
    order.forEachIndexed { i, id ->
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 20.dp).testTag("home-row-$id"), verticalAlignment = Alignment.CenterVertically) {
            BasicText((i + 1).toString(), Modifier.width(30.dp), style = Guga.numeral(type.row, colors.spot), maxLines = 1)
            BasicText(HomeRows.LABELS[id] ?: id, Modifier.weight(1f), style = Guga.song(type.row * 0.96f), maxLines = 1)
            OnOff(id !in prefs.homeHidden, { on -> store.update { it.copy(homeHidden = if (on) it.homeHidden - id else it.homeHidden + id) } })
            Spacer(Modifier.width(12.dp))
            MoveKeys(
                i > 0, i < order.lastIndex,
                { store.update { it.copy(homeRowOrder = HomeRows.moved(it, rows, id, -1)) } },
                { store.update { it.copy(homeRowOrder = HomeRows.moved(it, rows, id, 1)) } },
            )
        }
        Rule()
    }
    SettingRow("恢复默认栏目") { ActionWord("恢复默认", { store.update { it.copy(homeRowOrder = null, homeHidden = emptySet()) } }) }
}


@Composable
private fun LibrariesSetting(startOpen: Boolean) {
    val session by LocalGraph.current.session.session.collectAsState()
    val client = session?.client ?: return
    val type = Guga.type
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val pref = prefs.librariesOf(client)
    var open by remember { mutableStateOf(startOpen) }
    SettingRow("媒体库", note = LIBRARIES_NOTE, tag = "set-libraries", onClick = { open = !open }) {
        ValueChevron(if (pref.hidden.isEmpty()) "全部显示" else "隐藏 ${pref.hidden.size} 个", open)
    }
    if (!open) return
    val load = rememberLoad("settings-libraries") { c -> c.publicLibraries(loadLibraryViews(c)) }
    val list = load.value
    if (list == null) {
        val error = load.error
        SettingRow("媒体库", note = error ?: "正在加载…") { if (error != null) ActionWord("重试", load::retry) }
        return
    }
    val rows = orderedLibraries(list, pref) { it.id }
    val ids = rows.map { it.id }
    fun save(next: LibraryPref) {
        if (next == pref) return
        store.update { it.withLibraries(client, next) }

        CoverDeck.requestNew()
    }
    rows.forEachIndexed { i, lib ->
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 20.dp).testTag("library-row-${lib.id}"), verticalAlignment = Alignment.CenterVertically) {
            BasicText((i + 1).toString(), Modifier.width(30.dp), style = Guga.numeral(type.row, Guga.colors.spot), maxLines = 1)
            BasicText(lib.name, Modifier.weight(1f), style = Guga.song(type.row * 0.96f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            OnOff(lib.id !in pref.hidden, { save(pref.toggled(lib.id, ids)) })
            Spacer(Modifier.width(12.dp))
            MoveKeys(i > 0, i < rows.lastIndex, { save(pref.moved(lib.id, -1, ids)) }, { save(pref.moved(lib.id, 1, ids)) })
        }
        Rule()
    }
    if (!pref.empty) SettingRow("恢复默认媒体库") { ActionWord("恢复默认", { save(LibraryPref()) }) }
}





fun engineChainNote(android: Boolean, mac: Boolean, ios: Boolean = false): String = when {

    ios -> "仅 MPVKit，不自动转码"
    android -> "ExoPlayer › VLC › mpv › 服务器转码"
    mac -> "仅 MPVKit，不自动转码"
    else -> "mpv › VLC › 服务器转码"
}





fun settingsEngineChoices(android: Boolean, mac: Boolean, ios: Boolean = false): List<com.gugugaga.app.settings.EngineChoice> = when {


    ios -> engineChoices(com.gugugaga.app.player.PlatformKind.MacOS).filter { it.id != "external" }
    mac -> engineChoices(com.gugugaga.app.player.PlatformKind.MacOS)
    else -> engineChoices(android)
}.map { it.copy(label = upstreamText(it.label)) }

@Composable
internal fun PlaybackSection() {
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val p = settings.playbackPrefs
    fun put(key: String, v: JsonElement) = g.settings.patch("playback", key to v)
    val gugaStore = rememberGugaStore()
    val gp by gugaStore.prefs.collectAsState()

    SettingGroup("连续播放", "AUTOPLAY")
    SettingRow("自动播放下一集", tag = "set-autoPlayNext") { OnOff(p.autoPlayNext, { put("autoPlayNext", JsonPrimitive(it)) }) }

    SettingRow("片尾自动播放下一集", note = "有片尾标记时，倒计时 10 秒后播放", tag = "set-creditsAutoNext") { OnOff(gp.creditsAutoNext, { on -> gugaStore.update { it.copy(creditsAutoNext = on) } }) }

    SettingRow("连播提醒", note = "连播指定集数后询问", tag = "set-stillWatching") {
        Segmented(
            com.gugugaga.app.player.PLAYBACK_STILL_WATCHING_CHOICES.map { it to (if (it == 0) "关" else "$it 集") },
            com.gugugaga.app.player.PlaybackSettings.of(settings).stillWatchingAfter,
            { put(com.gugugaga.app.player.PLAYBACK_STILL_WATCHING_KEY, JsonPrimitive(it)) },
        )
    }

    SettingGroup("片头片尾", "INTRO & CREDITS")
    SettingRow("跳过片头 / 片尾", tag = "set-skipMarkers") {
        Segmented(listOf("off" to "关闭", "button" to "显示按钮", "auto" to "自动跳过"), p.skipMarkers, { put("skipMarkers", JsonPrimitive(it)) })
    }

    if (p.skipMarkers != "off") SettingRow("在线片头片尾", note = "无标记时在线查询", tag = "set-onlineMarkers") {
        OnOff(com.gugugaga.app.player.PlaybackSettings.of(settings).onlineMarkers, { put("onlineMarkers", JsonPrimitive(it)) })
    }

    SettingGroup("快进与倍速", "SEEK & SPEED")
    SettingRow("快进 / 快退按钮", tag = "set-seekKeys") { OnOff(gp.seekKeys, { on -> gugaStore.update { it.copy(seekKeys = on) } }) }
    SettingRow("上一集 / 下一集按钮", tag = "set-stepKeys") { OnOff(gp.stepKeys, { on -> gugaStore.update { it.copy(stepKeys = on) } }) }
    if (g.deps.uiMode == UiMode.Phone && !g.deps.platformLabel.startsWith("iOS ")) {
        SettingRow("自动小窗", note = "播放时回到桌面，缩为小窗继续播放", tag = "set-pipAuto") { OnOff(gp.pipAuto, { on -> gugaStore.update { it.copy(pipAuto = on) } }) }
    }
    SettingRow("快进 / 快退步长", tag = "set-seekStep") {
        Stepper(
            "${p.seekStepSec} 秒",
            { put("seekStepSec", JsonPrimitive(stepInt(SEEK_STEP_CHOICES_SEC, p.seekStepSec, -1))) },
            { put("seekStepSec", JsonPrimitive(stepInt(SEEK_STEP_CHOICES_SEC, p.seekStepSec, 1))) },
            canMinus = p.seekStepSec > SEEK_STEP_CHOICES_SEC.first(),
            canPlus = p.seekStepSec < SEEK_STEP_CHOICES_SEC.last(),
        )
    }
    SettingRow("快退步长", tag = "set-backStep") {
        val steps = listOf(0) + SEEK_STEP_CHOICES_SEC
        fun step(by: Int) = gugaStore.update { it.copy(backStepSec = stepInt(steps, gp.backStepSec, by)) }
        Stepper(com.gugaart.ui.player.backStepText(gp.backStepSec), { step(-1) }, { step(1) }, canMinus = gp.backStepSec > steps.first(), canPlus = gp.backStepSec < steps.last())
    }
    SettingRow("续播回退", note = "暂停超过 1 分钟后继续播放时，先退回几秒", tag = "set-pauseBack") {
        val steps = com.gugaart.ui.player.PAUSE_BACK_CHOICES
        fun step(by: Int) = gugaStore.update { it.copy(pauseBackSec = stepInt(steps, gp.pauseBackSec, by)) }
        Stepper(com.gugaart.ui.player.pauseBackText(gp.pauseBackSec), { step(-1) }, { step(1) }, canMinus = gp.pauseBackSec > steps.first(), canPlus = gp.pauseBackSec < steps.last())
    }
    SettingRow("默认倍速", tag = "set-defaultRate") {
        Stepper(
            scaleText(p.defaultRate),
            { put("defaultRate", num(stepDouble(com.gugaart.ui.player.RATES, p.defaultRate, -1))) },
            { put("defaultRate", num(stepDouble(com.gugaart.ui.player.RATES, p.defaultRate, 1))) },
            canMinus = p.defaultRate > com.gugaart.ui.player.RATES.first(),
            canPlus = p.defaultRate < com.gugaart.ui.player.RATES.last(),
        )
    }
}

@Composable
internal fun PictureSection(pick: String?) {
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val p = settings.playbackPrefs
    fun put(key: String, v: JsonElement) = g.settings.patch("playback", key to v)
    val gugaStore = rememberGugaStore()
    val gp by gugaStore.prefs.collectAsState()
    val android = g.deps.uiMode != UiMode.Desktop

    val mac = !android && com.gugaart.ui.desktop.LocalDesktopHost.current.platformName == "macOS"

    val ios = g.deps.platformLabel.startsWith("iOS ")
    val engines = remember(android, mac, ios) { settingsEngineChoices(android, mac, ios) }

    SettingGroup("画面", "PICTURE")
    PickRow(
        "播放内核",
        engines.firstOrNull { it.id == p.engine }?.label?.substringBefore('（'),
        engines.map { PickOption(it.id, it.label.substringBefore('（'), it.label.substringAfter('（', "").removeSuffix("）").takeIf { n -> n.isNotEmpty() }) },
        listOf(p.engine),
        { put("engine", JsonPrimitive(it)) },
        note = engineChainNote(android, mac, ios),
        tag = "set-engine",
        startOpen = pick == "engine",
    )
    PickRow(
        "默认着色器",
        gp.defaultShader.label,
        com.gugaart.ui.player.ShaderPreset.entries.map { PickOption(it.id, it.label, it.note) },
        listOf(gp.defaultShader.id),
        { id -> gugaStore.update { it.copy(defaultShader = com.gugaart.ui.player.ShaderPreset.of(id)) } },
        tag = "set-defaultShader",
        startOpen = pick == "shader",
    )

    SettingGroup("声音", "SOUND")
    val audioKeys = keysFromCodes(AUDIO_LANGS, p.audioLangs)
    PickRow(
        "首选音轨语言",
        if (audioKeys.isEmpty()) "跟随文件" else "${audioKeys.size} 种",
        AUDIO_LANGS.map { PickOption(it.key, it.label) },
        audioKeys,
        { put("audioLangs", jsonStrings(toggledLangs(AUDIO_LANGS, p.audioLangs, it))) },
        note = "优先级：${describePriority(AUDIO_LANGS, audioKeys)}",
        tag = "set-audioLangs",
        multi = true,
        startOpen = pick == "audio",
    )

    if (com.gugaart.ui.data.audioPassthroughVisible(android, mac, ios)) {
        SettingRow("音频直通", tag = "set-audioPassthrough") { OnOff(gp.audioPassthroughFor(g.deps.platformLabel), { on -> gugaStore.update { it.copy(audioPassthrough = on) } }) }
    }
}

@Composable
internal fun NetworkSection(pick: String?) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val scope = rememberCoroutineScope()
    val settings by g.settings.state.collectAsState()
    val p = settings.playbackPrefs
    val a = StrmSettings.of(settings)
    fun put(key: String, v: JsonElement) = g.settings.patch(STRM_SETTINGS_SECTION, key to v)
    fun play(key: String, v: JsonElement) = g.settings.patch("playback", key to v)
    val android = g.deps.uiMode != UiMode.Desktop
    val ios = g.deps.platformLabel.startsWith("iOS ")
    val proxy by produceState<String?>(null) {
        value = withContext(Dispatchers.Default) { detectSystemProxy() }?.let { "系统代理 ${it.display} · ${it.source}" } ?: "未检测到系统代理"
    }

    SettingGroup("线路", "ROUTE")
    PickRow(
        "画质上限",
        if (p.maxBitrateMbps == 0) "不限制" else "${p.maxBitrateMbps} Mbps",
        BITRATE_CHOICES_MBPS.map { PickOption(it, bitrateLabel(it)) },
        listOf(p.maxBitrateMbps),
        { play("maxBitrateMbps", JsonPrimitive(it)) },
        note = "超过时转码",
        tag = "set-bitrate",
        startOpen = pick == "bitrate",
    )

    SettingRow("多连接下载", note = "低速时增加连接数", tag = "set-strm-multiConnection") {
        OnOff(a.multiConnection, { put("enabled", JsonPrimitive(it)) })
    }

    if (a.multiConnection) SettingRow("CDN 优选", note = "低速时切换节点", tag = "set-strm-cdnPick") {
        OnOff(a.cdnPick, { put(com.gugugaga.app.player.ACCEL_CDN_PICK_KEY, JsonPrimitive(it)) })
    }

    if (a.multiConnection) SettingRow("连接数", note = null, tag = "set-strm-connections") {
        Segmented(ACCEL_CONNECTION_CHOICES.map { it to "$it" }, a.connections, { put(ACCEL_CONNECTIONS_KEY, JsonPrimitive(it)) })
    }
    SettingRow("连接方式", tag = "set-strm-proxyMode") {
        Segmented(listOf("auto" to "自动", "direct" to "始终直连", "proxy" to "始终经代理"), a.strmProxyMode, { put(STRM_PROXY_MODE_KEY, JsonPrimitive(it)) })
    }
    SettingRow("优先直连 strm 目标", note = "跳过服务器中转", tag = "set-strm-preferStrm") {
        OnOff(a.preferStrmTarget, { put("preferStrmTarget", JsonPrimitive(it)) })
    }
    proxy?.let { BasicText(it, Modifier.padding(top = 14.dp).testTag("strm-sysproxy"), style = Guga.note(Guga.type.caption, colors.faint), maxLines = 2) }

    SettingGroup("缓存", "CACHE")


    val cacheMiB = com.gugaart.ui.player.playbackCacheInUse(com.gugugaga.app.player.PlaybackSettings.of(settings).cacheMiB)
    PickRow(
        "播放缓存",
        com.gugugaga.app.player.playbackCacheLabel(cacheMiB),
        com.gugaart.ui.player.playbackCacheChoices().map { PickOption(it, com.gugugaga.app.player.playbackCacheLabel(it)) },
        listOf(cacheMiB),
        { play(com.gugugaga.app.player.PLAYBACK_CACHE_KEY, JsonPrimitive(it)) },
        note = if (android && !ios) "重启应用后生效" else null,
        tag = "set-cacheMiB",
        startOpen = pick == "cache",
    )

    val prebufferSec = com.gugugaga.app.player.PlaybackSettings.of(settings).prebufferSec ?: 0
    PickRow(
        "预缓冲",
        com.gugugaga.app.player.playbackPrebufferLabel(prebufferSec),
        com.gugugaga.app.player.PLAYBACK_PREBUFFER_CHOICES.map { PickOption(it, com.gugugaga.app.player.playbackPrebufferLabel(it)) },
        listOf(prebufferSec),
        { play(com.gugugaga.app.player.PLAYBACK_PREBUFFER_KEY, JsonPrimitive(it)) },
        note = if (android && !ios) "重启应用后生效" else null,
        tag = "set-prebufferSec",
        startOpen = pick == "prebuffer",
    )

    var images by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var comments by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    val history = remember { SearchHistoryStore(g.deps.local) }
    var historyCount by remember { mutableStateOf(history.load().size) }
    LaunchedEffect(Unit) {
        images = g.images.diskSize().let { it.entries to it.bytes }
        comments = g.danmaku.commentCacheSize()?.let { it.entries to it.bytes } ?: (0 to 0L)
    }
    val maxBytes = com.gugugaga.app.data.ImageDiskCache.MAX_BYTES
    val used = images?.second ?: 0L

    Row(Modifier.fillMaxWidth().padding(top = 10.dp).progressLine((used.toFloat() / maxBytes).coerceIn(0f, 1f), colors.spot, track = colors.line).padding(bottom = 10.dp).testTag("cache-usage"), verticalAlignment = Alignment.Bottom) {
        BasicText((used / (1024 * 1024)).toString(), style = Guga.numeral(type.display * 0.8f), maxLines = 1)
        BasicText("  MB / ${maxBytes / (1024 * 1024)} MB", Modifier.padding(bottom = 10.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 1)
    }
    SettingRow(
        "图片缓存",
        note = images?.let { (n, b) -> if (n > 0) "已缓存 ${formatBytes(b.toDouble())} · $n 张" else "暂无缓存" },
        tag = "cache-images",
    ) {
        ActionWord("清除", {
            scope.launch {
                g.images.clearDisk()
                images = g.images.diskSize().let { it.entries to it.bytes }
            }
        }, enabled = (images?.first ?: 0) > 0)
    }
    SettingRow(
        "弹幕缓存",
        note = comments?.let { (n, b) -> if (n > 0) "已缓存 ${formatBytes(b.toDouble())} · $n 集" else "暂无缓存" },
        tag = "cache-comments",
    ) {
        ActionWord("清除", {
            scope.launch {
                g.danmaku.clearCommentCache()
                comments = g.danmaku.commentCacheSize()?.let { it.entries to it.bytes } ?: (0 to 0L)
            }
        }, enabled = (comments?.first ?: 0) > 0)
    }
    SettingRow("搜索历史", note = if (historyCount > 0) "$historyCount 个关键词" else "暂无记录", tag = "cache-search") {
        ActionWord("清空", { history.clear(); historyCount = 0 }, enabled = historyCount > 0)
    }
    val ideasStore = rememberGugaStore()
    val ideas by ideasStore.prefs.collectAsState()
    SettingRow("搜索推荐", note = "搜索页显示推荐的词", tag = "set-searchIdeas") { OnOff(ideas.searchIdeas, { on -> ideasStore.update { it.copy(searchIdeas = on) } }) }


    if (Guga.uiMode == UiMode.Phone && com.gugaart.ui.download.rememberDownloads() != null) {
        val store = rememberGugaStore()
        val prefs by store.prefs.collectAsState()
        SettingGroup("下载", "DOWNLOADS")
        SettingRow("仅通过 Wi-Fi 下载", tag = "set-download-wifi") {
            OnOff(prefs.downloadWifiOnly, { on ->
                store.update { it.copy(downloadWifiOnly = on) }
                com.gugaart.ui.download.Downloads.setWifiOnly(on)
            })
        }
    }

    SettingGroup("请求头", "HEADERS")
    SettingRow("User-Agent", note = "留空则使用内核默认值")
    InputLine(a.cdnUserAgent, { put("cdnUserAgent", JsonPrimitive(it)) }, "未配置", tag = "set-strm-ua")
    SettingRow("Referer", note = "留空则不发送")
    InputLine(a.cdnReferer, { put("cdnReferer", JsonPrimitive(it)) }, "未配置", tag = "set-strm-referer")
}




private fun toggledLangs(options: List<LangOption>, codes: List<String>, key: String): List<String> {
    val keys = keysFromCodes(options, codes)
    val next = if (key in keys) keys - key else keys + key
    return codesFromKeys(options, next, extraCodes(options, codes))
}

@Composable
internal fun SubsSection(pick: String?) {
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val p = settings.playbackPrefs
    fun put(key: String, v: JsonElement) = g.settings.patch("playback", key to v)

    SettingGroup("字幕选择", "SELECTION")
    val store = rememberGugaStore()
    val gp by store.prefs.collectAsState()
    PickRow(
        "默认字幕",
        gp.subtitleDefault.label,
        SubtitleDefault.entries.map { PickOption(it.id, it.label) },
        listOf(gp.subtitleDefault.id),
        { id -> store.update { it.copy(subtitleDefault = SubtitleDefault.of(id)) } },
        tag = "set-subtitleDefault",
        startOpen = pick == "subtitleDefault",
    )
    val effSubLangs = effectiveSubtitleLangs(p.subtitleLangs, gp.subLangsSeeded)
    val subKeys = keysFromCodes(GUGA_SUBTITLE_LANGS, effSubLangs)
    PickRow(
        "首选字幕语言",
        if (subKeys.isEmpty()) "无" else "${subKeys.size} 种",
        GUGA_SUBTITLE_LANGS.map { PickOption(it.key, it.label) },
        subKeys,
        {
            put("subtitleLangs", jsonStrings(toggledLangs(GUGA_SUBTITLE_LANGS, effSubLangs, it)))
            if (!gp.subLangsSeeded) store.update { prev -> prev.copy(subLangsSeeded = true) }
        },
        note = if (subKeys.isEmpty()) "仅按默认轨" else subKeys.mapNotNull { k -> GUGA_SUBTITLE_LANGS.firstOrNull { it.key == k }?.label }.joinToString(" › "),
        tag = "set-subtitleLangs",
        multi = true,
        startOpen = pick == "sub",
    )
    SettingRow(
        "在线字幕（迅雷、射手）",
        tag = "set-subtitleOnline",
    ) { OnOff(gp.subtitleOnline, { on -> store.update { it.copy(subtitleOnline = on) } }) }

    SettingRow(
        "自动加载指纹匹配的字幕",
        tag = "set-subtitleAutoBest",
    ) { OnOff(gp.subtitleAutoBest, { on -> store.update { it.copy(subtitleAutoBest = on) } }) }

    SettingRow(
        "无字幕时自动搜索并下载",
        tag = "set-subtitleAutoDownload",
    ) { OnOff(gp.subtitleAutoDownload, { on -> store.update { it.copy(subtitleAutoDownload = on) } }) }


    SubtitleStyleGroup(pick)

    AiTranslateGroup()
}




@Composable
internal fun DanmakuSection(pick: String?) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val scope = rememberCoroutineScope()
    val settings by g.settings.state.collectAsState()
    val dm = settings.danmakuPrefs
    val r = dm.render
    fun put(key: String, v: JsonElement) = g.settings.patch("danmaku", key to v)


    fun render(key: String, v: JsonElement) {
        val cur = ((g.settings.value["danmaku"] as? JsonObject)?.get("render") as? JsonObject) ?: JsonObject(emptyMap())
        put("render", JsonObject(LinkedHashMap(cur).also { it[key] = v }))
    }

    fun mode(key: String, on: Boolean) {
        val cur = (((g.settings.value["danmaku"] as? JsonObject)?.get("render") as? JsonObject)?.get("modes") as? JsonObject) ?: JsonObject(emptyMap())
        render("modes", JsonObject(LinkedHashMap(cur).also { it[key] = JsonPrimitive(on) }))
    }



    var serverFirst by remember { mutableStateOf<Boolean?>(null) }
    val servers by com.gugaart.ui.danmaku.DanmakuServers.state.collectAsState()
    LaunchedEffect(servers == null) { if (serverFirst == null) serverFirst = servers?.isEmpty() }
    val first = serverFirst ?: (servers?.isEmpty() == true)
    if (first) {
        SettingGroup("弹幕服务器", "SERVER")
        DanmakuServerRows()
    }

    SettingGroup("显示", "DISPLAY")
    SettingRow("显示弹幕", tag = "set-dm-enabled") { OnOff(r.enabled, { render("enabled", JsonPrimitive(it)) }) }
    SettingRow("字号", tag = "set-dm-fontScale") {
        Stepper(scaleText(r.fontScale), { render("fontScale", num(stepRange(r.fontScale, 0.05, 0.5, 2.0, -1))) }, { render("fontScale", num(stepRange(r.fontScale, 0.05, 0.5, 2.0, 1))) }, canMinus = r.fontScale > 0.501, canPlus = r.fontScale < 1.999)
    }
    SettingRow("滚动速度", tag = "set-dm-speed") {
        Stepper(scaleText(r.speed), { render("speed", num(stepRange(r.speed, 0.05, 0.5, 2.0, -1))) }, { render("speed", num(stepRange(r.speed, 0.05, 0.5, 2.0, 1))) }, canMinus = r.speed > 0.501, canPlus = r.speed < 1.999)
    }
    SettingRow("不透明度", tag = "set-dm-opacity") {
        Stepper(percentText(r.opacity), { render("opacity", num(stepRange(r.opacity, 0.05, 0.1, 1.0, -1))) }, { render("opacity", num(stepRange(r.opacity, 0.05, 0.1, 1.0, 1))) }, canMinus = r.opacity > 0.101, canPlus = r.opacity < 0.999)
    }
    SettingRow("显示区域", note = areaChoice(r.area).let { if (it == null) "当前 ${percentText(r.area)}" else null }, tag = "set-dm-area") {
        Segmented(AREA_CHOICES, areaChoice(r.area) ?: -1.0, { render("area", num(it)) })
    }
    SettingRow("同屏上限", tag = "set-dm-maxOnScreen") {
        Stepper(
            if (r.maxOnScreen == 0) "自动" else r.maxOnScreen.toString(),
            { render("maxOnScreen", JsonPrimitive((r.maxOnScreen - 10).coerceAtLeast(0))) },
            { render("maxOnScreen", JsonPrimitive((r.maxOnScreen + 10).coerceAtMost(300))) },
            canMinus = r.maxOnScreen > 0,
            canPlus = r.maxOnScreen < 300,
        )
    }
    SettingRow("弹幕类型", tag = "set-dm-modes") {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            CheckWord("滚动", r.scroll, { mode("scroll", !r.scroll) })
            CheckWord("顶部", r.top, { mode("top", !r.top) })
            CheckWord("底部", r.bottom, { mode("bottom", !r.bottom) })
        }
    }

    if (com.gugaart.ui.player.PersonMasking.segmenter != null) {
        val peopleStore = rememberGugaStore()
        val peoplePrefs by peopleStore.prefs.collectAsState()
        SettingRow("避开人物", note = "弹幕不遮挡人物", tag = "set-dm-people") {
            OnOff(peoplePrefs.danmakuAvoidPeople, { on ->
                if (on) com.gugaart.ui.player.framePace.retry()
                peopleStore.update { it.copy(danmakuAvoidPeople = on) }
            })
        }
    }

    SettingGroup("样式", "STYLE")


    val gugaStore = rememberGugaStore()
    val gugaPrefs by gugaStore.prefs.collectAsState()
    val importedFonts = rememberImportedFonts()
    val imported by importedFonts.state.collectAsState()
    val styleFonts = com.gugaart.ui.player.rememberStyleFonts()
    val fontStates by styleFonts.states.collectAsState()
    val dmFonts = com.gugaart.ui.data.danmakuFontChoices(
        r.font, gugaPrefs.danmakuFont, imported, fontStates,
        setUpstream = { render("font", JsonPrimitive(it.id)) },
        setExtra = { id -> gugaStore.update { it.copy(danmakuFont = id) } },
        selectImported = importedFonts::select,
        prefetch = { f -> scope.launch { styleFonts.ensure(f) } },
    )
    PickRow(
        "字体", dmFonts.firstOrNull { it.selected }?.label ?: r.font.label, dmFonts.map { PickOption(it.key, it.label, it.note) }, dmFonts.filter { it.selected }.map { it.key },
        { key -> dmFonts.firstOrNull { it.key == key }?.pick?.invoke() }, tag = "set-dm-font", startOpen = pick == "font",
    )
    SettingRow("粗细", tag = "set-dm-weight") { Segmented(DanmakuWeight.entries.map { it to it.label }, r.weight, { render("weight", JsonPrimitive(it.id)) }) }
    var blockText by remember { mutableStateOf(r.blockWords.joinToString("，")) }
    SettingRow("恢复默认弹幕显示设置", tag = "set-dm-reset") {
        ActionWord("恢复默认", {
            put("render", DEFAULT_DANMAKU_RENDER_JSON)
            blockText = ""
        })
    }

    DanmakuFontImportGroup()

    SettingGroup("匹配", "MATCHING")
    SettingRow("播放时自动匹配弹幕", tag = "set-autoMatch") { OnOff(dm.autoMatch, { put("autoMatch", JsonPrimitive(it)) }) }
    var sourcesOpen by remember { mutableStateOf(pick == "sources") }
    SettingRow("来源优先级", note = dm.sourcePriority.take(3).joinToString(" › ") { DANMAKU_SOURCE_NAMES[it] ?: it }, tag = "set-sourcePriority", onClick = { sourcesOpen = !sourcesOpen }) {
        ValueChevron("${dm.sourcePriority.size} 个来源", sourcesOpen)
    }
    if (sourcesOpen) {
        dm.sourcePriority.forEachIndexed { i, id ->
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = 20.dp).testTag("dm-source-$id"), verticalAlignment = Alignment.CenterVertically) {
                BasicText((i + 1).toString(), Modifier.width(30.dp), style = Guga.numeral(type.row, colors.spot), maxLines = 1)
                BasicText(DANMAKU_SOURCE_NAMES[id] ?: id, Modifier.weight(1f), style = Guga.song(type.row * 0.96f), maxLines = 1)
                MoveKeys(
                    i > 0, i < dm.sourcePriority.lastIndex,
                    { put("sourcePriority", jsonStrings(dm.sourcePriority.moved(i, -1))) },
                    { put("sourcePriority", jsonStrings(dm.sourcePriority.moved(i, 1))) },
                )
            }
            Rule()
        }
        SettingRow("恢复默认顺序") { ActionWord("恢复默认", { put("sourcePriority", jsonStrings(DEFAULT_DANMAKU_SOURCES)) }) }
    }
    SettingRow("时间偏移", tag = "set-dm-offset") {
        Stepper(
            formatOffset(r.offsetMs).replace(" s", " 秒"),
            { render("offsetMs", JsonPrimitive((r.offsetMs - 500).coerceAtLeast(-30_000))) },
            { render("offsetMs", JsonPrimitive((r.offsetMs + 500).coerceAtMost(30_000))) },
            canMinus = r.offsetMs > -30_000,
            canPlus = r.offsetMs < 30_000,
        )
    }
    SettingRow("屏蔽词", note = "逗号分隔 · ${r.blockWords.size} 个")
    InputLine(blockText, { blockText = it; render("blockWords", jsonStrings(parseBlockWords(it))) }, "剧透，前方高能", tag = "set-dm-blockWords")

    SettingGroup("性能", "PERFORMANCE")
    SettingRow("性能档位", tag = "set-dm-perfTier") {
        Segmented(listOf("auto" to "自动", "low" to "低", "mid" to "中", "high" to "高"), r.perfTier, { render("perfTier", JsonPrimitive(it)) })
    }
    PickRow(
        "帧率上限",
        if (r.fpsCap == "auto") "自动" else r.fpsCap,
        listOf("auto", "30", "60", "90", "120").map { PickOption(it, if (it == "auto") "自动" else "$it 帧") },
        listOf(r.fpsCap),
        { render("fpsCap", if (it == "auto") JsonPrimitive("auto") else JsonPrimitive(it.toInt())) },
        tag = "set-dm-fpsCap",
        startOpen = pick == "fps",
    )

    if (!first) {
        SettingGroup("弹幕服务器", "SERVER")
        DanmakuServerRows()
    }
}






@Composable
private fun DanmakuServerRows() {
    val g = LocalGraph.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        com.gugaart.ui.danmaku.DanmakuServers.bind(g.deps.secure, g.deps.debug.defaultSecrets?.danmakuApiUrl)
        com.gugaart.ui.danmaku.DanmakuServers.load()
    }
    val list by com.gugaart.ui.danmaku.DanmakuServers.state.collectAsState()
    var adding by remember { mutableStateOf(false) }
    val urls = list?.map { it.url }
    fun save(next: List<String>) = scope.launch {
        com.gugaart.ui.danmaku.DanmakuServers.save(next)
        g.secrets.load()
    }
    if (urls == null || urls.isEmpty()) {

        SecretRow("弹幕服务器 API 地址", "地址包含令牌", urls?.let { "" }, "set-dm-apiUrl", probe = { g.danmaku.probe(it) }, plain = true) { v -> save(listOf(v)) }
        return
    }
    urls.forEachIndexed { i, url ->
        SecretRow(
            if (urls.size > 1) "弹幕服务器 ${i + 1}" else "弹幕服务器 API 地址",
            if (i == 0) "地址包含令牌" else null,
            url,
            if (i == 0) "set-dm-apiUrl" else "set-dm-apiUrl-${i + 1}",
            probe = { g.danmaku.probe(it) },
            plain = true,
        ) { v -> save(urls.toMutableList().also { it[i] = v }) }
    }
    if (adding) {
        SecretRow("弹幕服务器 ${urls.size + 1}", null, "", "set-dm-apiUrl-new", probe = { g.danmaku.probe(it) }, plain = true) { v ->
            adding = false
            if (v.isNotBlank()) save(urls + v)
        }
    } else if (urls.size < com.gugaart.ui.danmaku.MAX_DANMAKU_SERVERS) {
        SettingRow("添加弹幕服务器", tag = "set-dm-add") {
            ActionWord("添加", { adding = true }, modifier = Modifier.testTag("set-dm-add-go"))
        }
    }
}









@Composable
private fun SecretRow(label: String, note: String?, stored: String?, tag: String, probe: (suspend (String) -> Result<DanmakuCacheProbe>)? = null, plain: Boolean = false, onSave: (String) -> Unit) {
    val colors = Guga.colors
    val scope = rememberCoroutineScope()

    val revealed = LocalPageState.current == "reveal"
    var shown by remember { mutableStateOf(revealed || plain) }
    var text by remember(stored) { mutableStateOf(stored.orEmpty()) }
    var probeState by remember { mutableStateOf(DanmakuProbeVisual.Idle) }
    var probeError by remember { mutableStateOf<Throwable?>(null) }
    val dirty = stored != null && text.trim() != stored
    SettingRow(label, note = note, tag = tag) {
        ValueText(when { stored == null -> "…"; stored.isEmpty() -> "未配置"; else -> "已配置" })
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        InputLine(
            text,
            {
                text = it

                if (probeState != DanmakuProbeVisual.Testing) { probeState = DanmakuProbeVisual.Idle; probeError = null }
            },
            if (stored.isNullOrEmpty()) "请输入" else "",
            Modifier.weight(1f),
            secret = !shown,
            tag = "$tag-input",
        )

        val eye = rememberPressState()
        Box(Modifier.size(44.dp).pressGraphics(eye).pressable(eye, label = if (shown) "隐藏" else "查看") { shown = !shown }.testTag(if (shown) "$tag-hide" else "$tag-show"), contentAlignment = Alignment.Center) {
            Icon(if (shown) GuguIcon.EyeOff else GuguIcon.Eye, if (shown) colors.spot else colors.dim, 18.dp)
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        if (dirty) ActionWord("保存", { onSave(text.trim()) }, modifier = Modifier.testTag("$tag-save"))
        if (dirty) ActionWord("还原", { text = stored.orEmpty() })
        if (!stored.isNullOrEmpty()) ActionWord("清除", { onSave(""); shown = false }, danger = true, modifier = Modifier.testTag("$tag-clear"))
        if (probe != null) {
            ActionWord(
                danmakuProbeChipLabel(probeState),
                {
                    val url = text
                    probeState = DanmakuProbeVisual.Testing
                    probeError = null
                    scope.launch {
                        val r = probe(url)

                        if (text.trim() == url.trim()) {
                            probeError = r.exceptionOrNull()
                            probeState = when {
                                r.isFailure -> DanmakuProbeVisual.Error
                                r.getOrNull() == DanmakuCacheProbe.NotShared -> DanmakuProbeVisual.NoCache
                                else -> DanmakuProbeVisual.Ok
                            }
                        } else {
                            probeError = null
                            probeState = DanmakuProbeVisual.Idle
                        }
                    }
                },
                enabled = text.isNotBlank() && probeState != DanmakuProbeVisual.Testing,
                modifier = Modifier.testTag("$tag-probe"),
            )
        }
    }
    val verdict = danmakuProbeVerdict(probeState, probeError)
    if (verdict != null) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, bottom = 8.dp).testTag("$tag-verdict"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (verdict.ok && !verdict.warning) GuguIcon.CircleCheck else GuguIcon.TriangleAlert, if (verdict.ok && !verdict.warning) colors.ink else colors.seal, 14.dp)
            BasicText(upstreamText(verdict.text), style = Guga.note(Guga.type.caption * 1.04f, colors.ink), maxLines = 2)
        }
    }
}


internal fun shownDeviceId(id: String): String {
    val end = (if (id.startsWith(DEVICE_ID_LEAD)) DEVICE_ID_LEAD.length else 0) + 8
    return if (id.length <= end) id else id.take(end) + "…"
}

private const val DEVICE_ID_LEAD = "gugaart-"



@Composable
internal fun AccountSection(pick: String?) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val scope = rememberCoroutineScope()
    val session by g.session.session.collectAsState()
    val revision by g.session.revision.collectAsState()
    val saved by produceState<com.gugugaga.app.session.SavedServers?>(null, revision) {

        value = try {
            g.session.saved()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            value
        }
    }
    var confirmOut by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    val s = session


    val info by produceState<Pair<com.gugugaga.core.PublicSystemInfo, Long>?>(null, s?.serverId, s?.userId) {
        val cur = s ?: return@produceState
        value = try {
            val t0 = currentTimeMillis()
            val i = cur.client.getPublicInfo()
            i to (currentTimeMillis() - t0)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }


    val sources = com.gugaart.tvbox.TvBoxFeature.enabled
    if (sources) {
        SourceRows()
        TmdbGroup()
    }

    if (s != null) {
        SettingGroup("当前账号", "SIGNED IN")
        SettingRow(s.userName, note = "已登录", tag = "account-name") { ActionWord("切换服务器", { g.nav.navigate(Route.Login(switch = true)) }) }
        SettingRow("服务器", note = s.serverName, tag = "account-server") { ValueText(info?.first?.let { "${it.productName?.removeSuffix(" Server") ?: "Emby"} ${it.version}" } ?: "读取中…") }
        InfoRow("操作系统", info?.first?.operatingSystem)
        InfoRow("连接延迟", info?.second?.let { "$it ms" })
        SettingRow("退出登录", tag = "sign-out", onClick = { confirmOut = true }) { ValueChevron(null) }
        if (confirmOut) {
            ConfirmSheet(
                title = "退出登录？",
                confirm = "退出登录",
                onConfirm = {
                    scope.launch {
                        busy = "out"
                        try {
                            g.session.signOut()
                        } finally {
                            busy = null
                            confirmOut = false
                        }
                    }
                },
                onDismiss = { confirmOut = false },
                danger = true,
            )
        }
    }

    val list = saved
    if (sources && s == null && list?.servers.isNullOrEmpty()) {
        SettingGroup("服务器", "SERVER")
        SettingRow("媒体服务器", note = "Emby 或 Jellyfin", tag = "add-account", onClick = { g.nav.navigate(Route.Login(switch = true)) }) { ValueChevron("登录") }
        return
    }
    SettingGroup("已保存", "SAVED")
    when {
        list == null -> BasicText("读取中…", Modifier.padding(vertical = 18.dp), style = Guga.song(Guga.type.caption, color = colors.faint))
        list.servers.isEmpty() -> BasicText("暂无已保存的账号", Modifier.padding(vertical = 18.dp), style = Guga.song(Guga.type.caption, color = colors.faint))
        else -> for (server in list.servers) {
            for (account in server.accounts) {
                val active = list.active?.serverId == server.id && list.active?.userId == account.userId
                val key = "${server.id}:${account.userId}"
                SettingRow(
                    server.name,
                    note = account.userName + if (failed == key) " · 登录已失效" else "",
                    tag = "saved-$key",
                ) {
                    when {
                        active -> ValueText("使用中")
                        failed == key -> ActionWord("重新登录", { g.nav.navigate(Route.Login(switch = true, user = account.userName)) })
                        else -> ActionWord(if (busy == key) "切换中…" else "切换", {
                            scope.launch {
                                busy = key
                                try {
                                    g.session.switchAccount(server.id, account.userId)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    failed = key
                                } finally {
                                    busy = null
                                }
                            }
                        }, enabled = busy == null)
                    }
                }
            }

            if (server.accounts.isEmpty()) SettingRow(server.name, note = "暂无账号", onClick = { g.nav.navigate(Route.Login(switch = true, server = com.gugugaga.core.apiBaseOf(server.address))) }) { ValueChevron("登录") }
        }
    }
    SettingRow("添加账号", tag = "add-account", onClick = { g.nav.navigate(Route.Login(switch = true)) }) { ValueChevron(null) }


    if (s != null) OtherServersGroup(startOpen = pick == "servers")
    if (!sources) TmdbGroup()

    TraktGroup()
}


@Composable
private fun SourceRows() {
    val g = LocalGraph.current
    val desktop = Guga.uiMode == UiMode.Desktop
    val sub = com.gugaart.ui.tvbox.TvBoxHub.active
    SettingGroup("订阅", "SUBSCRIPTION")
    SettingRow(
        "订阅源", note = "切换或添加订阅", tag = "set-source",
        onClick = { if (desktop) com.gugaart.ui.desktop.DesktopServerMenu.toggle() else com.gugaart.ui.servers.ServerSheet.show() },
    ) { ValueChevron(sub?.name ?: "未使用") }
    if (sub != null) SettingRow("站点", note = "查看站点，登录网盘", tag = "set-sites", onClick = { g.nav.navigate(Route.Settings(SETTINGS_SITES)) }) {
        ValueChevron(com.gugaart.ui.tvbox.TvBoxHub.config(sub.id)?.sites?.size?.let { "$it 个" })
    }
}


@Composable
private fun TmdbGroup() {
    val g = LocalGraph.current
    val scope = rememberCoroutineScope()
    val secrets by g.secrets.state.collectAsState()
    LaunchedEffect(Unit) { g.secrets.load() }
    SettingGroup("资料", "METADATA")
    SecretRow("TMDB 令牌", "用于获取海报、剧照和分集图", secrets?.tmdbToken, "set-tmdb") { v -> scope.launch { g.secrets.save(tmdbToken = v) } }
}




@Composable
internal fun SystemSection(open: String? = null) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val status by g.updater.status.collectAsState()

    Rule(Modifier.padding(top = 22.dp), strong = true)
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp).testTag("about-head"), verticalAlignment = Alignment.CenterVertically) {
        if (LocalGugaPrefs.current.showMascot) Byline(52.dp, live = false)
        Column(Modifier.padding(start = 14.dp)) {
            BasicText("gugaart", style = Guga.song(type.section, FontWeight.Black), maxLines = 1)
            BasicText("${g.deps.appVersion} · ${if (g.updater.enabled) g.updater.channelLabel else "第三方 Emby 客户端"}", Modifier.padding(top = 3.dp), style = Guga.note(type.caption, colors.dim), maxLines = 1)
        }
    }
    Rule()

    SettingGroup("更新", "UPDATE")
    if (g.updater.enabled) {
        SettingRow("检查更新", note = updateNote(g.deps.appVersion, status.lastResult), tag = "about-check") { ActionWord("检查", { com.gugaart.ui.screens.update.UpdateConsent.checkByHand(g) }) }
    } else {
        SettingRow("检查更新", note = "当前版本 ${g.deps.appVersion} · 不支持检查更新", tag = "about-check") { ValueText("未开启") }
    }


    com.gugaart.ui.lock.AppLockGroup()
    BackupGroup(startOpen = open == SettingsPart.BACKUP)

    SettingGroup("设备信息", "DEVICE")

    SettingRow("开源许可", note = "GPL-3.0 · 第三方组件许可证", tag = "about-licenses", onClick = { g.nav.navigate(Route.Settings(OpenSourceLicenses.KEY)) }) { ValueChevron(null) }


    var diagOpen by remember(open) { mutableStateOf(open == SettingsPart.DIAGNOSTICS) }
    var cleared by remember { mutableStateOf(false) }
    SettingRow("诊断", tag = "about-diagnostics", onClick = { diagOpen = !diagOpen }) { ValueChevron(null, diagOpen) }
    AnimatedVisibility(diagOpen, enter = unfoldIn(), exit = unfoldOut()) {
        Column(
            Modifier.fillMaxWidth()
                .drawBehind { drawLine(colors.seal, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 2.dp.toPx()) }
                .padding(start = 20.dp)
                .testTag("about-diagnostics-list"),
        ) {
            InfoRow("平台", g.deps.platformLabel)
            InfoRow("设备名称", g.deps.identity.device)
            InfoRow("设备 ID", shownDeviceId(g.deps.identity.deviceId))
            InfoRow("令牌存储", g.deps.secureMode())
            InfoRow("界面模式", when (g.deps.uiMode) { UiMode.Phone -> "手机"; UiMode.Desktop -> "电脑"; UiMode.Tv -> "电视" })
            if (g.updater.enabled) InfoRow("更新通道", g.updater.channelLabel)
            SettingRow("界面数据缓存", note = if (cleared) "已清除" else null, tag = "cache-queries") {
                ActionWord("清除", { g.queries.clear(); cleared = true }, enabled = !cleared)
            }
        }
    }

    com.gugaart.ui.lock.ExtraDataRow()
    var confirmReset by remember { mutableStateOf(false) }
    SettingRow("恢复默认设置", tag = "reset-settings") { ActionWord("恢复默认", { confirmReset = true }) }
    if (confirmReset) {
        ConfirmSheet(
            title = "恢复默认设置？",
            confirm = "恢复默认",
            onConfirm = { g.settings.reset(); confirmReset = false },
            onDismiss = { confirmReset = false },
            danger = true,
        )
    }
}





fun updateNote(version: String, lastResult: String): String = listOf("当前版本 $version", upstreamText(com.gugaart.ui.update.UpdateStall.current(lastResult, version))).filter { it.isNotEmpty() }.joinToString(" · ")
