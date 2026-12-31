package com.gugaart.ui.tv.system

import com.gugugaga.app.settings.formatBytes
import kotlinx.coroutines.launch
import com.gugaart.ui.screens.home.HomeRows
import com.gugaart.ui.update.updater
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.toggled
import com.gugaart.ui.data.orderedLibraries
import com.gugaart.ui.data.LIBRARIES_NOTE
import com.gugaart.ui.data.LibraryPref
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.data.FontChoice
import com.gugaart.ui.data.SUB_SCALES
import com.gugaart.ui.data.SubOutline
import com.gugaart.ui.data.SubPosition
import com.gugaart.ui.data.SubStylePrefs
import com.gugaart.ui.data.GUGA_SUBTITLE_LANGS
import com.gugaart.ui.data.SubtitleDefault
import com.gugaart.ui.data.currentLabel
import com.gugaart.ui.data.effectiveSubtitleLangs
import com.gugaart.ui.data.subScaleText
import com.gugaart.ui.data.MascotPref
import com.gugaart.ui.screens.settings.AREA_CHOICES
import com.gugaart.ui.screens.settings.GugaSection
import com.gugaart.ui.screens.settings.areaChoice
import com.gugaart.ui.screens.settings.percentText
import com.gugaart.ui.screens.settings.scaleText
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.STRM_PROXY_MODE_KEY
import com.gugugaga.app.player.STRM_SETTINGS_SECTION
import com.gugugaga.app.player.StrmSettings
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
import com.gugugaga.app.settings.Secrets
import com.gugugaga.app.settings.bitrateLabel
import com.gugugaga.app.settings.codesFromKeys
import com.gugugaga.app.settings.danmakuPrefs
import com.gugugaga.app.settings.extraCodes
import com.gugugaga.app.settings.jsonStrings
import com.gugugaga.app.settings.keysFromCodes
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.danmaku.settings.DanmakuFont
import com.gugugaga.ds.theme.UiMode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt













sealed interface TvSetting {
    val id: String
    val label: String
    val note: String?
}


class TvHead(override val label: String, val english: String) : TvSetting {
    override val id: String get() = "head-$english"
    override val note: String? get() = null
}


class TvToggle(override val id: String, override val label: String, override val note: String?, val on: Boolean, val set: (Boolean) -> Unit) : TvSetting


class TvPick(val label: String, val note: String? = null, val locked: Boolean = false, val tag: String? = null)





class TvOtherServers(
    val servers: List<com.gugaart.ui.servers.ServerEntry>,
    val prefs: com.gugaart.ui.data.OtherServersPrefs,
    val setEnabled: (Boolean) -> Unit,
    val setIncluded: (serverId: String, on: Boolean) -> Unit,
)


fun tvOtherServerRows(o: TvOtherServers): List<TvSetting> {
    val copy = com.gugaart.ui.screens.settings.OtherServersCopy
    val servers = o.servers.distinctBy { it.serverId }
    val ported = com.gugaart.ui.servers.hostsNeedingPort(servers)
    val rows = mutableListOf<TvSetting>(
        TvHead(copy.GROUP, "SERVERS"),
        TvToggle("otherServers", copy.TOGGLE, copy.TOGGLE_NOTE, o.prefs.enabled) { o.setEnabled(it) },
    )
    if (servers.size >= 2) {
        val others = servers.filterNot { it.isCurrent }
        val on = servers.indices.filter { i -> servers[i].isCurrent || copy.included(servers[i], o.prefs) }.toSet()
        rows += TvChoice(
            "otherServersList", copy.LIST, if (o.prefs.enabled) null else copy.LIST_OFF,
            copy.summary(others, o.prefs),
            servers.map { e ->
                val host = com.gugaart.ui.servers.serverHost(e.address)
                TvPick(com.gugaart.ui.servers.serverTitle(e), if (host in ported) com.gugaart.ui.servers.serverHostPort(e.address) else host, locked = e.isCurrent, tag = if (e.isCurrent) copy.CURRENT else null)
            },
            on, "SERVERS", multi = true,
        ) { i ->
            val e = servers[i]
            if (!e.isCurrent) o.setIncluded(e.serverId, !copy.included(e, o.prefs))
        }
    }
    return rows
}


class TvChoice(
    override val id: String,
    override val label: String,
    override val note: String?,
    val value: String,
    val options: List<TvPick>,
    val selected: Set<Int>,
    val english: String = "",
    val multi: Boolean = false,

    val preview: ((Int) -> SubStylePrefs)? = null,
    val pick: (Int) -> Unit,
) : TvSetting


class TvFontChoices(val subtitle: List<FontChoice>, val danmaku: List<FontChoice>, val subtitleStatus: String? = null)


class TvInfo(override val id: String, override val label: String, val value: String?, override val note: String? = null) : TvSetting


class TvAction(override val id: String, override val label: String, override val note: String?, val value: String, val confirm: String? = null, val run: () -> Unit) : TvSetting


class TvPanel(override val id: String, override val label: String, override val note: String?, val value: String) : TvSetting






class TvText(
    override val id: String,
    override val label: String,
    override val note: String?,
    val value: String,
    val english: String = "",
    val secret: Boolean = false,
    val hint: String = "",

    val words: Boolean = false,
    val write: (String) -> Unit,
) : TvSetting





class TvOrder(
    override val id: String,
    override val label: String,
    override val note: String?,
    val items: List<Pair<String, String>>,
    val english: String = "",
    val reset: (() -> Unit)? = null,
    val write: (List<String>) -> Unit,
) : TvSetting


class TvLink(override val id: String, override val label: String, override val note: String?, val value: String, val run: () -> Unit) : TvSetting


class TvSub(override val id: String, override val label: String, override val note: String?, val value: String) : TvSetting


val TvSetting.focusable: Boolean get() = this !is TvHead && this !is TvInfo


val TvSetting.height: Int get() = when {
    this is TvHead -> 54
    this is TvInfo && note == null -> 64
    else -> 92
}


fun tvMoved(order: List<String>, held: String, down: Boolean): List<String> {
    val i = order.indexOf(held)
    val j = i + if (down) 1 else -1
    if (i < 0 || j !in order.indices) return order
    return order.toMutableList().also {
        it[i] = order[j]
        it[j] = held
    }
}


fun tvSecretSummary(value: String): String = if (value.isEmpty()) "未配置" else "已配置 · ${value.length} 个字符"


private fun num(v: Double): JsonPrimitive = if (v == floor(v) && abs(v) < 1e15) JsonPrimitive(v.toLong()) else JsonPrimitive(v)


fun stepValues(min: Double, max: Double, step: Double): List<Double> {
    val n = ((max - min) / step).roundToInt()
    return (0..n).map { ((min + it * step) * 1000).roundToInt() / 1000.0 }
}


fun nearestIndex(values: List<Double>, current: Double): Int = if (values.isEmpty()) 0 else values.indices.minBy { abs(values[it] - current) }

private fun steps(id: String, label: String, note: String?, values: List<Double>, current: Double, text: (Double) -> String, english: String, write: (Double) -> Unit): TvChoice {
    val at = nearestIndex(values, current)
    return TvChoice(id, label, note, text(current), values.map { TvPick(text(it)) }, setOf(at), english) { write(values[it]) }
}

private fun <T> one(id: String, label: String, note: String?, options: List<Pair<T, String>>, current: T, english: String, notes: (T) -> String? = { null }, write: (T) -> Unit): TvChoice {
    val at = options.indexOfFirst { it.first == current }
    return TvChoice(id, label, note, options.getOrNull(at)?.second ?: "—", options.map { TvPick(it.second, notes(it.first)) }, if (at >= 0) setOf(at) else emptySet(), english) { write(options[it].first) }
}

private fun toggledLangs(options: List<LangOption>, codes: List<String>, key: String): List<String> {
    val keys = keysFromCodes(options, codes)
    val next = if (key in keys) keys - key else keys + key
    return codesFromKeys(options, next, extraCodes(options, codes))
}


class TvLibraries(val list: List<LibraryEntry>?, val error: String?, val pref: LibraryPref, val retry: () -> Unit, val save: (LibraryPref) -> Unit)


fun tvLibraryRows(l: TvLibraries?): List<TvSetting> {
    if (l == null) return emptyList()
    val list = l.list ?: return listOf(
        if (l.error != null) TvAction("libraries-retry", "媒体库", l.error, "重试") { l.retry() } else TvInfo("libraries-loading", "媒体库", "正在加载…"),
    )
    if (list.isEmpty()) return emptyList()
    val rows = orderedLibraries(list, l.pref) { it.id }
    val ids = rows.map { it.id }
    val shown = rows.indices.filter { rows[it].id !in l.pref.hidden }.toSet()
    return listOf(
        TvChoice(
            "libraries", "媒体库", LIBRARIES_NOTE, if (shown.size == rows.size) "全部显示" else "隐藏 ${rows.size - shown.size} 个",
            rows.map { TvPick(it.name) }, shown, "LIBRARIES", multi = true,
        ) { i -> l.save(l.pref.toggled(ids[i], ids)) },
        TvOrder(
            "libraryOrder", "媒体库顺序", null, rows.map { it.id to it.name }, "ORDER",
            reset = { l.save(l.pref.copy(order = emptyList())) },
        ) { order -> l.save(l.pref.copy(order = order)) },
    )
}


private fun tvHomeRows(prefs: GugaPrefs, store: GugaSettingsStore): List<TvSetting> {
    val rows = HomeRows.TV
    val order = HomeRows.order(prefs.homeRowOrder, rows)
    val shown = HomeRows.shown(prefs, rows)
    fun name(id: String) = HomeRows.LABELS[id] ?: id
    return listOf(
        TvChoice(
            "homeRows", "首页栏目", shown.joinToString(" › ") { name(it) }.ifEmpty { "全部隐藏" },
            "${shown.size} 栏",
            order.map { TvPick(name(it)) },
            order.indices.filter { order[it] !in prefs.homeHidden }.toSet(),
            "ROWS",
            multi = true,
        ) { i ->
            val id = order[i]
            store.update { it.copy(homeHidden = if (id in it.homeHidden) it.homeHidden - id else it.homeHidden + id) }
        },
        TvOrder(
            "homeRowOrder", "栏目顺序", null,
            order.map { it to name(it) }, "ORDER",
            reset = { store.update { it.copy(homeRowOrder = null) } },
        ) { list -> store.update { it.copy(homeRowOrder = list) } },
    )
}

private fun langs(id: String, label: String, options: List<LangOption>, codes: List<String>, english: String, write: (List<String>) -> Unit): TvChoice {
    val keys = keysFromCodes(options, codes)
    return TvChoice(
        id, label, if (keys.isEmpty()) "跟随文件" else "优先级：" + keys.mapNotNull { k -> options.firstOrNull { it.key == k }?.label }.joinToString(" › "),
        if (keys.isEmpty()) "跟随文件" else "${keys.size} 种",
        options.map { o -> TvPick(o.label, keys.indexOf(o.key).takeIf { it >= 0 }?.let { "第 ${it + 1} 位" }) },
        options.indices.filter { options[it].key in keys }.toSet(), english, multi = true,
    ) { write(toggledLangs(options, codes, options[it].key)) }
}





fun tvSettingRows(
    section: GugaSection,
    settings: JsonObject,
    prefs: GugaPrefs,
    g: AppGraph,
    store: GugaSettingsStore,
    secrets: Secrets? = null,
    saveSecret: (tmdbToken: String?, danmakuApiUrl: String?) -> Unit = { _, _ -> },

    danmakuServers: List<String>? = null,
    saveDanmakuServers: (List<String>) -> Unit = {},

    backup: com.gugaart.ui.backup.BackupController? = null,

    trakt: TvTrakt? = null,

    fonts: TvFontChoices? = null,

    otherServers: TvOtherServers? = null,

    sources: TvSources? = null,

    caches: TvCaches? = null,

    danmakuServerFirst: Boolean = danmakuServers.isNullOrEmpty(),
    diagOpen: Boolean = false,

    libraries: TvLibraries? = null,
    queriesCleared: Boolean = false,
    onToggleDiag: () -> Unit = {},
    onClearQueries: () -> Unit = {},
): List<TvSetting> = when (section) {
    GugaSection.Account -> {
        val s = g.session.session.value
        val tmdb = listOf(
            TvHead("资料", "METADATA"),
            TvText("tmdb", "TMDB 令牌", "用于获取海报、剧照和分集图", secrets?.tmdbToken.orEmpty(), "TMDB TOKEN", secret = true) { saveSecret(it, null) },
        )
        val others = otherServers?.takeIf { s != null }?.let(::tvOtherServerRows) ?: emptyList()
        val synced = trakt?.let(::tvTraktRows) ?: emptyList()
        if (sources != null) listOfNotNull(
            TvHead("订阅", "SUBSCRIPTION"),
            TvLink("source", "订阅源", "切换或添加订阅", sources.name ?: "未使用", sources.openServers),
            if (sources.name != null) TvLink("sites", "站点", "查看站点，登录网盘", sources.sites?.let { "$it 个" }.orEmpty(), sources.openSites) else null,
        ) + tmdb + listOf(
            TvHead("服务器", "SERVER"),
            TvLink("emby", "媒体服务器", "Emby 或 Jellyfin", sources.emby ?: "登录", sources.openEmby),
        ) + others + synced
        else listOf(
            TvHead("当前账号", "SIGNED IN"),
            TvInfo("account-name", s?.userName ?: "未登录", s?.serverName, "已登录".takeIf { s != null }),
            TvAction("account-switch", "切换服务器", null, "切换") { g.nav.navigate(Route.Login(switch = true)) },
        ) + others + tmdb + synced
    }
    GugaSection.Playback -> {
        val p = settings.playbackPrefs
        fun put(key: String, v: JsonElement) = g.settings.patch("playback", key to v)
        listOf(
            TvHead("连续播放", "AUTOPLAY"),
            TvToggle("autoPlayNext", "自动播放下一集", null, p.autoPlayNext) { put("autoPlayNext", JsonPrimitive(it)) },
            TvToggle("creditsAutoNext", "片尾自动播放下一集", "有片尾标记时，倒计时 10 秒后播放", prefs.creditsAutoNext) { on -> store.update { it.copy(creditsAutoNext = on) } },

            one("stillWatching", "连播提醒", "连播指定集数后询问", com.gugugaga.app.player.PLAYBACK_STILL_WATCHING_CHOICES.map { it to (if (it == 0) "关" else "$it 集") }, com.gugugaga.app.player.PlaybackSettings.of(settings).stillWatchingAfter, "ASK") { put(com.gugugaga.app.player.PLAYBACK_STILL_WATCHING_KEY, JsonPrimitive(it)) },
            TvHead("片头片尾", "INTRO & CREDITS"),
            one("skipMarkers", "跳过片头 / 片尾", null, listOf("off" to "关闭", "button" to "显示按钮", "auto" to "自动跳过"), p.skipMarkers, "SKIP") { put("skipMarkers", JsonPrimitive(it)) },

            TvToggle("onlineMarkers", "在线片头片尾", "无标记时在线查询", com.gugugaga.app.player.PlaybackSettings.of(settings).onlineMarkers) { put("onlineMarkers", JsonPrimitive(it)) },
            TvHead("快进与倍速", "SEEK & SPEED"),
            one("seekStep", "快进 / 快退步长", null, SEEK_STEP_CHOICES_SEC.map { it to "$it 秒" }, p.seekStepSec, "STEP") { put("seekStepSec", JsonPrimitive(it)) },
            steps("defaultRate", "默认倍速", null, com.gugaart.ui.player.RATES, p.defaultRate, ::scaleText, "SPEED") { put("defaultRate", num(it)) },
            one("backStep", "快退步长", null, (listOf(0) + SEEK_STEP_CHOICES_SEC).map { it to com.gugaart.ui.player.backStepText(it) }, prefs.backStepSec, "BACK") { v -> store.update { it.copy(backStepSec = v) } },
            one("pauseBack", "续播回退", "暂停超过 1 分钟后继续播放时，先退回几秒", com.gugaart.ui.player.PAUSE_BACK_CHOICES.map { it to com.gugaart.ui.player.pauseBackText(it) }, prefs.pauseBackSec, "REWIND") { v -> store.update { it.copy(pauseBackSec = v) } },
        )
    }
    GugaSection.Picture -> {
        val p = settings.playbackPrefs
        fun put(key: String, v: JsonElement) = g.settings.patch("playback", key to v)
        val android = g.deps.uiMode != UiMode.Desktop
        val engines = com.gugaart.ui.screens.settings.settingsEngineChoices(android, mac = false)
        listOf(
            TvHead("画面", "PICTURE"),
            TvChoice(
                "engine", "播放内核", com.gugaart.ui.screens.settings.engineChainNote(android, mac = false),
                engines.firstOrNull { it.id == p.engine }?.label?.substringBefore('（') ?: "自动",
                engines.map { TvPick(it.label.substringBefore('（'), it.label.substringAfter('（', "").removeSuffix("）").takeIf { n -> n.isNotEmpty() }) },
                setOf(engines.indexOfFirst { it.id == p.engine }).filter { it >= 0 }.toSet(), "ENGINE",
            ) { put("engine", JsonPrimitive(engines[it].id)) },
            TvChoice(
                "defaultShader",
                "默认着色器",
                null,
                prefs.defaultShader.label,
                com.gugaart.ui.player.ShaderPreset.entries.map { TvPick(it.label, it.note) },
                setOf(com.gugaart.ui.player.ShaderPreset.entries.indexOf(prefs.defaultShader).coerceAtLeast(0)),
                "SHADER",
            ) { i -> store.update { it.copy(defaultShader = com.gugaart.ui.player.ShaderPreset.entries[i]) } },

            TvToggle("matchFrameRate", "匹配片源帧率", null, prefs.matchFrameRate) { on -> store.update { it.copy(matchFrameRate = on) } },
            TvHead("声音", "SOUND"),
            langs("audioLangs", "首选音轨语言", AUDIO_LANGS, p.audioLangs, "AUDIO") { put("audioLangs", jsonStrings(it)) },

            TvToggle("audioPassthrough", "音频直通", null, prefs.audioPassthroughFor(g.deps.platformLabel)) { on -> store.update { it.copy(audioPassthrough = on) } },
        )
    }
    GugaSection.Subs -> {
        val p = settings.playbackPrefs
        fun put(key: String, v: JsonElement) = g.settings.patch("playback", key to v)
        val effSubLangs = effectiveSubtitleLangs(p.subtitleLangs, prefs.subLangsSeeded)
        val subKeys = keysFromCodes(GUGA_SUBTITLE_LANGS, effSubLangs)
        listOf(
            TvHead("字幕选择", "SELECTION"),
            one("subtitleDefault", "默认字幕", null, SubtitleDefault.entries.map { it to it.label }, prefs.subtitleDefault, "DEFAULT") { v -> store.update { it.copy(subtitleDefault = v) } },
            TvChoice(
                "subtitleLangs",
                "首选字幕语言",
                if (subKeys.isEmpty()) "仅按默认轨" else subKeys.mapNotNull { k -> GUGA_SUBTITLE_LANGS.firstOrNull { it.key == k }?.label }.joinToString(" › "),
                if (subKeys.isEmpty()) "无" else "${subKeys.size} 种",
                GUGA_SUBTITLE_LANGS.map { o -> TvPick(o.label, subKeys.indexOf(o.key).takeIf { it >= 0 }?.let { "第 ${it + 1} 位" }) },
                GUGA_SUBTITLE_LANGS.indices.filter { GUGA_SUBTITLE_LANGS[it].key in subKeys }.toSet(),
                "SUBTITLES",
                multi = true,
            ) { i ->
                put("subtitleLangs", jsonStrings(toggledLangs(GUGA_SUBTITLE_LANGS, effSubLangs, GUGA_SUBTITLE_LANGS[i].key)))
                if (!prefs.subLangsSeeded) store.update { it.copy(subLangsSeeded = true) }
            },

            TvToggle("subtitleOnline", "在线字幕（迅雷、射手）", null, prefs.subtitleOnline) { on -> store.update { it.copy(subtitleOnline = on) } },

            TvToggle("subtitleAutoBest", "自动加载指纹匹配的字幕", null, prefs.subtitleAutoBest) { on -> store.update { it.copy(subtitleAutoBest = on) } },
            TvToggle("subtitleAutoDownload", "无字幕时自动搜索并下载", null, prefs.subtitleAutoDownload) { on -> store.update { it.copy(subtitleAutoDownload = on) } },
        ) + tvSubtitleStyleRows(prefs.subStyle, store, fonts?.subtitle, fonts?.subtitleStatus) + tvAiRows(g)
    }
    GugaSection.Danmaku -> {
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

        val servers = listOf(TvHead("弹幕服务器", "SERVER")) + tvDanmakuServerRows(danmakuServers, saveDanmakuServers)
        (if (danmakuServerFirst) servers else emptyList()) + listOf(
            TvHead("显示", "DISPLAY"),
            TvToggle("dm-enabled", "显示弹幕", null, r.enabled) { render("enabled", JsonPrimitive(it)) },
            steps("dm-fontScale", "字号", null, stepValues(0.5, 2.0, 0.05), r.fontScale, ::scaleText, "SIZE") { render("fontScale", num(it)) },
            steps("dm-speed", "滚动速度", null, stepValues(0.5, 2.0, 0.05), r.speed, ::scaleText, "SPEED") { render("speed", num(it)) },
            TvChoice(
                "dm-area", "显示区域", if (areaChoice(r.area) == null) "当前 ${percentText(r.area)}" else null, AREA_CHOICES.firstOrNull { it.first == areaChoice(r.area) }?.second ?: percentText(r.area),
                AREA_CHOICES.map { TvPick(it.second) }, setOf(AREA_CHOICES.indexOfFirst { it.first == areaChoice(r.area) }).filter { it >= 0 }.toSet(), "AREA",
            ) { render("area", num(AREA_CHOICES[it].first)) },
            TvToggle("dm-scroll", "滚动弹幕", null, r.scroll) { mode("scroll", it) },
            TvToggle("dm-top", "顶部弹幕", null, r.top) { mode("top", it) },
            TvToggle("dm-bottom", "底部弹幕", null, r.bottom) { mode("bottom", it) },

            *(if (com.gugaart.ui.player.PersonMasking.segmenter != null) arrayOf(TvToggle("dm-people", "避开人物", "弹幕不遮挡人物；设备性能不足时自动暂停", prefs.danmakuAvoidPeople) { on ->
                if (on) com.gugaart.ui.player.framePace.retry()
                store.update { it.copy(danmakuAvoidPeople = on) }
            }) else emptyArray()),

            TvHead("样式", "STYLE"),
            fonts?.danmaku?.let { list ->
                TvChoice("dm-font", "字体", null, list.currentLabel(), list.map { TvPick(it.label, it.note) }, list.indices.filter { list[it].selected }.toSet(), "FONT") { list[it].pick() }
            } ?: one("dm-font", "字体", null, DanmakuFont.entries.map { it to it.label }, r.font, "FONT") { render("font", JsonPrimitive(it.id)) },
            TvAction("dm-reset", "恢复默认弹幕显示设置", null, "恢复默认", confirm = "再按一次确定：恢复默认") { put("render", DEFAULT_DANMAKU_RENDER_JSON) },
            TvHead("匹配", "MATCHING"),
            TvToggle("autoMatch", "播放时自动匹配弹幕", null, dm.autoMatch) { put("autoMatch", JsonPrimitive(it)) },
            TvOrder(
                "dm-sources", "来源优先级", dm.sourcePriority.take(3).joinToString(" › ") { DANMAKU_SOURCE_NAMES[it] ?: it },
                dm.sourcePriority.map { it to (DANMAKU_SOURCE_NAMES[it] ?: it) }, "SOURCES",
                reset = { put("sourcePriority", jsonStrings(DEFAULT_DANMAKU_SOURCES)) },
            ) { put("sourcePriority", jsonStrings(it)) },
            steps("dm-offset", "时间偏移", null, stepValues(-30.0, 30.0, 0.5), r.offsetMs / 1000.0, { "${if (it > 0) "+" else ""}$it 秒" }, "OFFSET") { render("offsetMs", JsonPrimitive((it * 1000).toInt())) },
            TvSub(TV_BLOCK_WORDS, "屏蔽词", "不显示包含屏蔽词的弹幕", if (r.blockWords.isEmpty()) "无" else "${r.blockWords.size} 个"),
        ) + (if (danmakuServerFirst) emptyList() else servers)
    }
    GugaSection.Appearance -> {
        val ui = settings.uiSettings
        val perf = listOf(PerfPref.Auto to "自动", PerfPref.High to "高", PerfPref.Mid to "中", PerfPref.Low to "低")
        listOf(
            TvHead("界面", "INTERFACE"),
            TvToggle("spot", "主题色跟随海报", null, prefs.spotColorFollowsCover) { on -> store.update { it.copy(spotColorFollowsCover = on) } },
            steps("glass", "玻璃强度", null, stepValues(GLASS_STRENGTH_MIN, GLASS_STRENGTH_MAX, 0.1), ui.glassStrength, ::percentText, "GLASS") { g.settings.patch("ui", "glass" to num(it)) },
            one("perf", "材质", null, perf, ui.perf, "MATERIAL") { g.settings.patch("ui", "perf" to JsonPrimitive(it.id)) },
            one("mascot", "吉祥物", null, MascotPref.entries.map { it to it.label }, prefs.mascot, "MASCOT") { m -> store.update { it.copy(mascot = m) } },
            TvHead("首页", "HOME"),
        ) + tvHomeRows(prefs, store) + tvLibraryRows(libraries) + listOf(
            TvToggle("coverAutoFlip", "封面自动轮播", null, prefs.coverAutoFlip) { on -> store.update { it.copy(coverAutoFlip = on) } },
            TvToggle("idleHome", "闲置返回首页", "10 分钟无操作", prefs.idleHomeFor(g.deps.uiMode)) { on -> store.update { it.copy(idleHome = on) } },
            TvHead("详情页", "DETAIL"),
            TvToggle("spoilerGuard", "防剧透", "隐藏未看分集的简介，并模糊分集图", prefs.spoilerGuard) { on -> store.update { it.copy(spoilerGuard = on) } },
        )
    }
    GugaSection.Network -> {
        val p = settings.playbackPrefs
        val a = StrmSettings.of(settings)
        fun put(key: String, v: JsonElement) = g.settings.patch(STRM_SETTINGS_SECTION, key to v)
        fun play(key: String, v: JsonElement) = g.settings.patch("playback", key to v)
        listOf(
            TvHead("线路", "ROUTE"),
            one("bitrate", "画质上限", "超过时转码", BITRATE_CHOICES_MBPS.map { it to bitrateLabel(it).substringBefore('（') }, p.maxBitrateMbps, "BITRATE") { play("maxBitrateMbps", JsonPrimitive(it)) },
            TvToggle("multiConnection", "多连接下载", "低速时增加连接数", a.multiConnection) { put("enabled", JsonPrimitive(it)) },
            TvToggle("cdnPick", "CDN 优选", "低速时切换节点", a.cdnPick) { put(com.gugugaga.app.player.ACCEL_CDN_PICK_KEY, JsonPrimitive(it)) },
            one("connections", "连接数", null, com.gugugaga.app.player.ACCEL_CONNECTION_CHOICES.map { it to "$it 条" }, a.connections, "CONN") { put(com.gugugaga.app.player.ACCEL_CONNECTIONS_KEY, JsonPrimitive(it)) },
            one("proxyMode", "连接方式", null, listOf("auto" to "自动", "direct" to "始终直连", "proxy" to "始终经代理"), a.strmProxyMode, "ROUTE") { put(STRM_PROXY_MODE_KEY, JsonPrimitive(it)) },
            TvToggle("preferStrm", "优先直连 strm 目标", "跳过服务器中转", a.preferStrmTarget) { put("preferStrmTarget", JsonPrimitive(it)) },
            TvHead("缓存", "CACHE"),

            one(
                "cacheMiB", "播放缓存", "重启应用后生效",
                com.gugaart.ui.player.playbackCacheChoices().map { it to com.gugugaga.app.player.playbackCacheLabel(it) },
                com.gugaart.ui.player.playbackCacheInUse(com.gugugaga.app.player.PlaybackSettings.of(settings).cacheMiB), "CACHE",
            ) { play(com.gugugaga.app.player.PLAYBACK_CACHE_KEY, JsonPrimitive(it)) },
            one(
                "prebufferSec", "预缓冲", "重启应用后生效",
                com.gugugaga.app.player.PLAYBACK_PREBUFFER_CHOICES.map { it to com.gugugaga.app.player.playbackPrebufferLabel(it) },
                com.gugugaga.app.player.PlaybackSettings.of(settings).prebufferSec ?: 0, "PREBUFFER",
            ) { play(com.gugugaga.app.player.PLAYBACK_PREBUFFER_KEY, JsonPrimitive(it)) },
        ) + (caches?.let(::tvCacheRows) ?: emptyList()) + listOf(
            TvHead("请求头", "HEADERS"),
            TvText("ua", "User-Agent", "留空则使用内核默认值", a.cdnUserAgent, "USER-AGENT", hint = "留空则使用内核默认值") { put("cdnUserAgent", JsonPrimitive(it)) },
            TvText("referer", "Referer", "留空则不发送", a.cdnReferer, "REFERER", hint = "留空则不发送") { put("cdnReferer", JsonPrimitive(it)) },
        )
    }
    GugaSection.System -> listOfNotNull(
        TvHead("更新", "UPDATE"),
        if (g.updater.enabled) TvAction("about-check", "检查更新", com.gugaart.ui.screens.settings.updateNote(g.deps.appVersion, g.updater.status.value.lastResult), "检查") { com.gugaart.ui.screens.update.UpdateConsent.checkByHand(g) }
        else TvInfo("about-check", "检查更新", "未开启", "当前版本 ${g.deps.appVersion} · 不支持检查更新"),
    ) + com.gugaart.ui.lock.tvAppLockRows(prefs, store) + com.gugaart.ui.lock.tvPrivateRows(g.session.session.value != null, prefs.appLock, onClearQueries) + (backup?.let {
        listOf(TvHead("备份与恢复", "BACKUP"), TvSub(TV_BACKUP, "WebDAV", "设置、弹幕服务器、媒体服务器地址", if (it.webdav.complete) "已配置" else "未配置"))
    } ?: emptyList()) + listOf(
        TvHead("设备信息", "DEVICE"),

        TvPanel(TV_LICENSES, "开源许可", "GPL-3.0 · 第三方组件许可证", "查看"),
        TvAction("about-diagnostics", "诊断", null, if (diagOpen) "收起" else "展开") { onToggleDiag() },
    ) + (if (!diagOpen) emptyList() else listOf(
        TvInfo("version", "版本", g.deps.appVersion),
        TvInfo("platform", "平台", g.deps.platformLabel),
        TvInfo("device", "设备名称", g.deps.identity.device),
        TvInfo("deviceId", "设备 ID", com.gugaart.ui.screens.settings.shownDeviceId(g.deps.identity.deviceId)),
        TvInfo("secure", "令牌存储", g.deps.secureMode()),
        TvInfo("mode", "界面模式", "电视"),
        TvInfo("channel", "更新通道", g.updater.channelLabel),
        TvAction("cache-queries", "界面数据缓存", if (queriesCleared) "已清除" else null, "清除") {
            g.queries.clear()
            onClearQueries()
        },
    )) + TvAction("reset-settings", "恢复默认设置", null, "恢复默认", confirm = "再按一次确定：恢复默认设置") { g.settings.reset() }
}


const val TV_LICENSES = "about-licenses"


const val TV_BACKUP = "backup"


const val TV_BLOCK_WORDS = "dm-blockWords"


fun tvSubTitle(sub: String): Pair<String, String> = when (sub) {
    TV_BLOCK_WORDS -> "屏蔽词" to "MUTED WORDS"
    com.gugaart.ui.lock.TV_PRIVATE -> "私密内容" to "PRIVATE"
    else -> "WebDAV" to "BACKUP"
}


fun tvBlockWordRows(words: List<String>, write: (List<String>) -> Unit): List<TvSetting> =
    listOf(
        TvText("dm-word-new", "添加屏蔽词", "多个词用逗号分隔", "", "MUTED WORDS", hint = "剧透，前方高能", words = true) { typed ->
            val more = com.gugugaga.app.settings.parseBlockWords(typed).filter { it !in words }.distinct()
            if (more.isNotEmpty()) write(words + more)
        },
    ) + words.mapIndexed { i, w ->
        TvAction("dm-word-$i", w, null, "删除", confirm = "再按一次确定：删除") { write(words.filterIndexed { at, _ -> at != i }) }
    }


fun tvBlockWordRows(settings: JsonObject, g: AppGraph): List<TvSetting> = tvBlockWordRows(settings.danmakuPrefs.render.blockWords) { words ->
    val cur = ((g.settings.value["danmaku"] as? JsonObject)?.get("render") as? JsonObject) ?: JsonObject(emptyMap())
    g.settings.patch("danmaku", "render" to JsonObject(LinkedHashMap(cur).also { it["blockWords"] = jsonStrings(words) }))
}


class TvCaches(
    val images: Pair<Int, Long>?,
    val comments: Pair<Int, Long>?,
    val history: Int,
    val clearImages: () -> Unit,
    val clearComments: () -> Unit,
    val clearHistory: () -> Unit,
)

private fun tvCacheRows(c: TvCaches): List<TvSetting> {
    fun size(v: Pair<Int, Long>?, unit: String) = v?.let { (n, b) -> if (n > 0) "已缓存 ${formatBytes(b.toDouble())} · $n $unit" else "暂无缓存" }
    return listOf(
        TvAction("cache-images", "图片缓存", size(c.images, "张"), "清除", run = c.clearImages),
        TvAction("cache-comments", "弹幕缓存", size(c.comments, "集"), "清除", run = c.clearComments),
        TvAction("cache-search", "搜索历史", if (c.history > 0) "${c.history} 个关键词" else "暂无记录", "清空", run = c.clearHistory),
    )
}


class TvSources(
    val name: String?,
    val sites: Int?,
    val emby: String?,
    val openServers: () -> Unit,
    val openSites: () -> Unit,
    val openEmby: () -> Unit,
)





private fun tvDanmakuServerRows(urls: List<String>?, save: (List<String>) -> Unit): List<TvSetting> {
    val list = urls.orEmpty()
    val rows = ArrayList<TvSetting>()
    if (list.isEmpty()) {
        rows += TvText("dm-apiUrl", "弹幕服务器 API 地址", "地址包含令牌", "", "DANMAKU API", hint = "https://…") { save(listOf(it)) }
        return rows
    }
    list.forEachIndexed { i, url ->
        rows += TvText(
            if (i == 0) "dm-apiUrl" else "dm-apiUrl-${i + 1}",
            if (list.size > 1) "弹幕服务器 ${i + 1}" else "弹幕服务器 API 地址",
            if (i == 0) "地址包含令牌" else "留空则删除",
            url, "DANMAKU API", hint = "https://…",
        ) { v -> save(list.toMutableList().also { it[i] = v }) }
    }
    if (list.size < com.gugaart.ui.danmaku.MAX_DANMAKU_SERVERS) {
        rows += TvText("dm-apiUrl-new", "添加弹幕服务器", null, "", "DANMAKU API", hint = "https://…") { v ->
            if (v.isNotBlank()) save(list + v)
        }
    }
    return rows
}





internal fun tvBackupRows(c: com.gugaart.ui.backup.BackupController): List<TvSetting> {
    val dav = c.webdav
    val idle = c.busy == null
    val rows = ArrayList<TvSetting>()
    val p = c.pending
    if (p != null) {
        rows += TvAction("bk-apply", "使用此备份覆盖本设备的设置", com.gugaart.ui.backup.pendingText(p), "恢复", confirm = "再按一次确定：覆盖本设备的设置") { c.apply() }
        rows += TvAction("bk-cancel", "取消恢复", null, "取消") { c.cancel() }
    }
    rows += TvText("bk-dav-url", "WebDAV 地址", "备份文件为所填目录下的 gugaart-backup.json", dav.url, "WEBDAV", hint = "https://…") { c.saveWebdav(dav.copy(url = it)) }
    rows += TvText("bk-dav-user", "WebDAV 用户名", null, dav.user, "USER") { c.saveWebdav(dav.copy(user = it)) }
    rows += TvText("bk-dav-pass", "WebDAV 密码", "保存在系统安全存储中", dav.password, "PASSWORD", secret = true) { c.saveWebdav(dav.copy(password = it)) }
    if (dav.complete) {
        rows += TvAction("bk-dav-up", "备份到 WebDAV", c.message, if (c.busy == "dav-up") "备份中…" else "备份") { if (idle) c.upload() }
        if (p == null) rows += TvAction("bk-dav-down", "从 WebDAV 恢复", null, if (c.busy == "dav-down") "读取中…" else "读取") { if (idle) c.download() }
        rows += TvAction("bk-dav-test", "测试 WebDAV 连接", null, if (c.busy == "dav-test") "测试中…" else "测试") { if (idle) c.testWebdav() }
    } else if (c.message != null) {
        rows += TvInfo("bk-message", "备份", c.message)
    }
    if (c.files != null) {
        rows += TvAction("bk-file-out", "导出到文件", null, "导出") { if (idle) c.exportFile() }
        rows += TvAction("bk-file-in", "从文件恢复", null, "选择文件") { if (idle) c.importFile() }
    }
    return rows
}


class TvTrakt(
    val state: com.gugaart.ui.trakt.TraktState,
    val prefs: com.gugaart.ui.trakt.TraktPrefs,
    val syncMessage: String?,
    val message: String?,
    val connect: () -> Unit,
    val cancel: () -> Unit,
    val disconnect: () -> Unit,
    val setPrefs: (com.gugaart.ui.trakt.TraktPrefs) -> Unit,
    val sync: () -> Unit,

    val calendar: List<com.gugaart.ui.trakt.CalendarDay>? = null,
    val openSeries: (String) -> Unit = {},

    val lastMark: String? = null,
)






internal fun tvTraktRows(t: TvTrakt): List<TvSetting> {

    if (t.state == com.gugaart.ui.trakt.TraktState.Unavailable) return emptyList()
    val rows = ArrayList<TvSetting>()
    rows += TvHead("Trakt", "TRAKT")
    when (val s = t.state) {
        com.gugaart.ui.trakt.TraktState.Unavailable -> Unit
        com.gugaart.ui.trakt.TraktState.Disconnected -> rows += TvAction("trakt-account", "连接 Trakt", t.message, "连接") { t.connect() }
        is com.gugaart.ui.trakt.TraktState.Expired -> rows += TvAction("trakt-account", "Trakt 授权已过期", t.message ?: s.user?.let { "@$it" }, "重新连接") { t.connect() }
        is com.gugaart.ui.trakt.TraktState.Waiting -> rows += TvAction(
            "trakt-account",
            "在手机上打开 ${s.code.verificationUrl.removePrefix("https://")}，输入：${s.code.userCode}",
            "${s.code.expiresInSec / 60} 分钟内有效",
            "取消",
        ) { t.cancel() }
        is com.gugaart.ui.trakt.TraktState.Connected -> {
            rows += TvAction("trakt-account", "已连接 Trakt", s.user?.let { "@$it" }, "断开", confirm = "再按一次确定：断开 Trakt") { t.disconnect() }
            rows += TvToggle("trakt-scrobble", "同步观看进度到 Trakt", t.lastMark, t.prefs.scrobble) { t.setPrefs(t.prefs.copy(scrobble = it)) }
            rows += TvAction("trakt-sync", "同步 Trakt 已看记录到服务器", t.syncMessage ?: "仅将未看条目标记为已看", if (t.syncMessage == "同步中…") "同步中…" else "同步") { if (t.syncMessage != "同步中…") t.sync() }
            rows += TvToggle("trakt-autosync", "打开应用时自动同步", null, t.prefs.autoSync) { t.setPrefs(t.prefs.copy(autoSync = it)) }

            rows += TvHead("追更日历", "TRAKT CALENDAR")
            val days = t.calendar
            when {
                days == null -> rows += TvInfo("trakt-cal-loading", "追更日历", "正在加载…")
                days.isEmpty() -> rows += TvInfo("trakt-cal-empty", "追更日历", "两周内暂无更新")
                else -> for (day in days) for ((i, e) in day.entries.withIndex()) {
                    val line = listOfNotNull(e.season?.let { "第 $it 季" }, e.number?.let { "第 $it 集" }, e.title).joinToString(" · ")
                    val sid = e.seriesId
                    rows += TvAction("trakt-cal-${day.epochDay}-$i", "${day.label} ${e.time} · ${e.show}", line.ifEmpty { null }, if (sid != null) "打开" else "未入库") { if (sid != null) t.openSeries(sid) }
                }
            }
        }
    }
    return rows
}





fun tvSubtitleStyleRows(s: SubStylePrefs, store: GugaSettingsStore, fonts: List<FontChoice>?, fontStatus: String?): List<TvSetting> {
    fun set(f: (SubStylePrefs) -> SubStylePrefs) = store.update { it.copy(subStyle = f(it.subStyle)) }
    val at = nearestIndex(SUB_SCALES, s.scale)
    return listOfNotNull(
        TvHead("字幕样式", "STYLE"),
        TvChoice(
            "sub-scale", "字号", com.gugaart.ui.screens.settings.SUBTITLE_STYLE_NOTE, subScaleText(s.scale), SUB_SCALES.map { TvPick(subScaleText(it)) }, setOf(at), "SIZE",
            preview = { i -> s.copy(scale = SUB_SCALES[i]) },
        ) { i -> set { it.copy(scale = SUB_SCALES[i]) } },
        TvToggle("sub-bold", "粗体", null, s.bold) { on -> set { it.copy(bold = on) } },
        fonts?.let { list ->
            TvChoice(
                "sub-font", "字体", fontStatus, list.currentLabel(),
                list.map { TvPick(it.label, it.note) }, list.indices.filter { list[it].selected }.toSet(), "FONT",
                preview = { i -> s.copy(font = list[i].key) },
            ) { i -> list[i].pick() }
        },
        TvChoice(
            "sub-outline", "描边", null, s.outline.label, SubOutline.entries.map { TvPick(it.label) }, setOf(SubOutline.entries.indexOf(s.outline)), "OUTLINE",
            preview = { i -> s.copy(outline = SubOutline.entries[i]) },
        ) { i -> set { it.copy(outline = SubOutline.entries[i]) } },
        TvToggle("sub-shadow", "阴影", null, s.shadow) { on -> set { it.copy(shadow = on) } },
        TvChoice(
            "sub-position", "位置", null, if (s.marginY != null) "自定义" else s.position.label, SubPosition.entries.map { TvPick(it.label) }, setOf(SubPosition.entries.indexOf(s.position)), "POSITION",
            preview = { i -> s.copy(position = SubPosition.entries[i], marginY = null) },
        ) { i -> set { it.copy(position = SubPosition.entries[i], marginY = null) } },
        TvToggle("sub-overrideAss", "应用于 ASS 特效字幕", null, s.overrideAss) { on -> set { it.copy(overrideAss = on) } },
        TvChoice(
            "sub-hdrDim", "HDR 字幕亮度", "仅对 HDR 影片生效", com.gugaart.ui.data.subHdrText(s.hdrDim),
            com.gugaart.ui.data.SUB_HDR_LEVELS.map { TvPick(com.gugaart.ui.data.subHdrText(it)) }, setOf(com.gugaart.ui.data.SUB_HDR_LEVELS.indexOf(s.hdrDim)), "HDR",
        ) { i -> set { it.copy(hdrDim = com.gugaart.ui.data.SUB_HDR_LEVELS[i]) } },
        TvAction("sub-reset", "恢复默认字幕样式", null, "恢复默认", confirm = "再按一次确定：恢复默认字幕样式") { set { SubStylePrefs() } },
    )
}


internal fun tvAiRows(g: com.gugugaga.app.AppGraph): List<TvSetting> {
    val c = com.gugaart.ui.subtitle.AiConfigState.config ?: return emptyList()
    fun save(n: com.gugaart.ui.subtitle.AiConfig) {
        if (!TvAiTest.busy) TvAiTest.message = null
        g.scope.launch { com.gugaart.ui.subtitle.AiConfigState.save(g.deps.secure, n) }
    }
    return listOf(
        TvHead("AI 翻译", "TRANSLATION"),
        TvText("ai-url", "AI 翻译接口", "OpenAI 兼容接口，用于播放器字幕", c.url, "AI", hint = "https://api.openai.com/v1") { save(c.copy(url = it)) },
        TvText("ai-key", "AI 翻译密钥", "保存在系统安全存储中", c.key, "KEY", secret = true) { save(c.copy(key = it)) },
        TvText("ai-model", "AI 翻译模型", null, c.model, "MODEL", hint = "gpt-4o-mini") { save(c.copy(model = it)) },
        TvAction("ai-test", "测试 AI 翻译", TvAiTest.message, if (TvAiTest.busy) "测试中…" else "测试") {
            if (!c.complete) TvAiTest.message = tvAiMissing(c)
            else if (!TvAiTest.busy) {
                TvAiTest.busy = true
                g.scope.launch {
                    TvAiTest.message = com.gugaart.ui.screens.settings.testAiConfig(c)
                    TvAiTest.busy = false
                }
            }
        },
    )
}


internal fun tvAiMissing(c: com.gugaart.ui.subtitle.AiConfig): String? =
    listOfNotNull("接口".takeIf { c.url.isBlank() }, "模型".takeIf { c.model.isBlank() }).takeIf { it.isNotEmpty() }?.joinToString("和", "未填写")


internal object TvAiTest {
    private val busyState = androidx.compose.runtime.mutableStateOf(false)
    private val messageState = androidx.compose.runtime.mutableStateOf<String?>(null)
    var busy: Boolean
        get() = busyState.value
        set(v) { busyState.value = v }
    var message: String?
        get() = messageState.value
        set(v) { messageState.value = v }
}
