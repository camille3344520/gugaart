package com.gugugaga.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.settings.AUDIO_LANGS
import com.gugugaga.app.settings.BITRATE_CHOICES_MBPS
import com.gugugaga.app.settings.DANMAKU_SOURCE_NAMES
import com.gugugaga.app.settings.DEFAULT_DANMAKU_RENDER_JSON
import com.gugugaga.app.settings.DEFAULT_DANMAKU_SOURCES
import com.gugugaga.app.settings.HOME_SECTION_LABELS
import com.gugugaga.app.settings.LangOption
import com.gugugaga.app.settings.RATE_CHOICES
import com.gugugaga.app.settings.SEEK_STEP_CHOICES_SEC
import com.gugugaga.app.settings.SUBTITLE_LANGS
import com.gugugaga.app.settings.SUBTITLE_MODE_CHOICES
import com.gugugaga.app.settings.bitrateLabel
import com.gugugaga.app.settings.codesFromKeys
import com.gugugaga.app.settings.danmakuPrefs
import com.gugugaga.app.settings.describePriority
import com.gugugaga.app.settings.engineChoices
import com.gugugaga.app.settings.extraCodes
import com.gugugaga.app.settings.formatOffset
import com.gugugaga.app.settings.hasLatestShelf
import com.gugugaga.app.settings.homeHidden
import com.gugugaga.app.settings.homeSections
import com.gugugaga.app.settings.jsonStrings
import com.gugugaga.app.settings.keysFromCodes
import com.gugugaga.app.settings.moved
import com.gugugaga.app.settings.parseBlockWords
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.settings.rateLabel
import com.gugugaga.app.player.STRM_PROXY_MODE_KEY
import com.gugugaga.app.player.STRM_SETTINGS_SECTION
import com.gugugaga.app.player.StrmSettings
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.FilterChip
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.IconButtonVariant
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.SegmentedControl
import com.gugugaga.ds.components.Slider
import com.gugugaga.ds.components.Switch
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt














@Composable
internal fun <T> choiceInline(options: List<Pair<T, String>>): Boolean {
    if (GuguTheme.dimens.isPhone) return false
    if (options.size !in 2..6) return false
    val em = options.sumOf { (_, label) -> choiceShortLabel(label).sumOf { ch -> if (ch.code > 0x2E80) 1.0 else 0.58 } + 2.0 }
    return em <= 28.0
}


internal fun choiceShortLabel(label: String): String = label.substringBefore('（').substringBefore(" (").trim().ifEmpty { label }


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, tag: String, enabled: Boolean = true) {
    val d = GuguTheme.dimens

    if (choiceInline(options) && options.any { it.first == selected }) {
        SegmentedControl(
            options.map { (value, label) -> Option(value, choiceShortLabel(label), tag = "$tag-$value") },
            selected, { if (enabled) onSelect(it) },
            Modifier.alpha(if (enabled) 1f else 0.45f).testTag(tag),
            scrollable = false,
        )
        return
    }
    FlowRow(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).testTag(tag), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
        for ((value, label) in options) {
            FilterChip(label, selected = value == selected, onToggle = { if (enabled) onSelect(value) }, modifier = Modifier.testTag("$tag-$value"))
        }
    }
}


@Composable
internal fun StepperField(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, step: Int, tag: String, format: (Int) -> String = { it.toString() }, enabled: Boolean = true) {
    val d = GuguTheme.dimens
    Row(Modifier.alpha(if (enabled) 1f else 0.45f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
        IconButton(GuguIcon.Minus, "减少", { onChange(max(min, value - step)) }, variant = IconButtonVariant.Glass, size = ButtonSize.Sm, enabled = enabled && value > min, modifier = Modifier.testTag("$tag-minus"))
        Text(format(value), Modifier.widthIn(min = d.r(5f)).testTag("$tag-value"), weight = FontWeight.SemiBold)
        IconButton(GuguIcon.Plus, "增加", { onChange(min(max, value + step)) }, variant = IconButtonVariant.Glass, size = ButtonSize.Sm, enabled = enabled && value < max, modifier = Modifier.testTag("$tag-plus"))
    }
}








@Composable
internal fun RangeSlider(
    value: Double,
    onChange: (Double) -> Unit,
    min: Double,
    max: Double,
    step: Double,
    tag: String,
    label: String,
    enabled: Boolean = true,
    limitAt: Double? = null,
    limitTag: String? = null,
) {
    val frac = ((value - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
    Box(Modifier.fillMaxWidth()) {
        Slider(
            value = frac,
            onValueChange = { f ->
                if (!enabled) return@Slider
                val raw = min + f * (max - min)
                val snapped = floor(raw / step + 0.5) * step
                val clean = (snapped * 1e6).roundToInt() / 1e6
                val v = clean.coerceIn(min, max)
                if (v != value) onChange(v)
            },
            modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f).testTag(tag),
            label = label, steps = (step / (max - min)).toFloat(),
        )
        if (limitAt != null && limitAt in min..max && limitAt < max - 1e-9) {
            val lf = ((limitAt - min) / (max - min)).coerceIn(0.0, 1.0).toFloat()
            Canvas(
                Modifier.matchParentSize()
                    .then(if (limitTag != null) Modifier.testTag(limitTag) else Modifier)
                    .semantics { contentDescription = "上限 ${(limitAt * 1000).roundToInt() / 1000.0}" },
            ) {

                val inset = size.height / 2f
                val x = inset + (size.width - inset * 2f) * lf
                drawLine(
                    Color.White.copy(alpha = 0.85f),
                    start = androidx.compose.ui.geometry.Offset(x, size.height * 0.28f),
                    end = androidx.compose.ui.geometry.Offset(x, size.height * 0.72f),
                    strokeWidth = 2.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawRect(
                    Color(0xFF10101A).copy(alpha = 0.38f),
                    topLeft = androidx.compose.ui.geometry.Offset(x + 2.dp.toPx(), size.height * 0.42f),
                    size = androidx.compose.ui.geometry.Size((size.width - inset - x - 2.dp.toPx()).coerceAtLeast(0f), size.height * 0.16f),
                )
            }
        }
    }
}

private fun settingNumber(v: Double): JsonPrimitive = com.gugugaga.app.settings.jsNumber(v)


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LangPicker(options: List<LangOption>, codes: List<String>, onChange: (List<String>) -> Unit, tag: String) {
    val d = GuguTheme.dimens
    val keys = keysFromCodes(options, codes)
    val extras = extraCodes(options, codes)
    FlowRow(Modifier.fillMaxWidth().testTag(tag), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
        for (o in options) {
            val idx = keys.indexOf(o.key)
            FilterChip(
                o.label, selected = idx >= 0, count = if (idx >= 0) idx + 1 else null, modifier = Modifier.testTag("$tag-${o.key}"),
                onToggle = { on -> onChange(codesFromKeys(options, if (on) keys + o.key else keys.filter { it != o.key }, extras)) },
            )
        }
    }
}


internal val SLIDER_W = 260.dp



@Composable
internal fun PlaybackSection() {
    val g = LocalGraph.current
    val s by g.settings.state.collectAsState()
    val p = s.playbackPrefs
    fun put(vararg kv: Pair<String, kotlinx.serialization.json.JsonElement>) = g.settings.patch("playback", *kv)
    val android = g.deps.uiMode != UiMode.Desktop
    val engines = remember(android) { engineChoices(android) }

    SettingsCard("播放引擎") {
        SettingRow("首选引擎", inline = choiceInline(engines.map { it.id to it.label }) && engines.any { it.id == p.engine }) {

            ChoiceChips(engines.map { it.id to it.label }, p.engine, { put("engine" to JsonPrimitive(it)) }, "set-engine")
        }
        if (p.engine == "external" || p.externalPlayerId != null) {

            val externals = com.gugugaga.app.player.rememberExternalPlayers()
            SettingRow("外部播放器", if (externals.isEmpty()) "没有检测到可用的外部播放器。" else null) {
                if (externals.isNotEmpty()) {
                    ChoiceChips(externals.map { it.id to it.name }, p.externalPlayerId ?: "", { put("externalPlayerId" to JsonPrimitive(it)) }, "set-externalPlayer")
                }
                if (p.externalPlayerId != null) GlassButton("清除选择", { put("externalPlayerId" to kotlinx.serialization.json.JsonNull) }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("set-externalPlayer-clear"))
            }
        }
        SettingRow("码率上限") {
            ChoiceChips(BITRATE_CHOICES_MBPS.map { it to bitrateLabel(it) }, p.maxBitrateMbps, { put("maxBitrateMbps" to JsonPrimitive(it)) }, "set-bitrate")
        }
    }
    SettingsCard("音轨与字幕") {
        SettingRow("首选音轨语言", "优先级：${describePriority(AUDIO_LANGS, keysFromCodes(AUDIO_LANGS, p.audioLangs))}") {
            LangPicker(AUDIO_LANGS, p.audioLangs, { put("audioLangs" to jsonStrings(it)) }, "set-audioLangs")
        }
        SettingRow("字幕模式", inline = choiceInline(SUBTITLE_MODE_CHOICES.map { it.id to it.label })) {
            ChoiceChips(SUBTITLE_MODE_CHOICES.map { it.id to it.label }, p.subtitleMode, { put("subtitleMode" to JsonPrimitive(it)) }, "set-subtitleMode")
        }
        SettingRow("首选字幕语言", "优先级：${describePriority(SUBTITLE_LANGS, keysFromCodes(SUBTITLE_LANGS, p.subtitleLangs))}") {
            LangPicker(SUBTITLE_LANGS, p.subtitleLangs, { put("subtitleLangs" to jsonStrings(it)) }, "set-subtitleLangs")
        }
    }
    SettingsCard("播放行为") {
        SettingRow("自动播放下一集", inline = true, controlAtEnd = true) {
            Switch(p.autoPlayNext, { put("autoPlayNext" to JsonPrimitive(it)) }, label = "自动播放下一集", modifier = Modifier.testTag("set-autoPlayNext"))
        }
        SettingRow("跳过片头 / 片尾", inline = true) {
            SegmentedControl(
                listOf(Option("off", "关闭"), Option("button", "显示按钮"), Option("auto", "自动跳过")),
                p.skipMarkers, { put("skipMarkers" to JsonPrimitive(it)) }, modifier = Modifier.testTag("set-skipMarkers"),
            )
        }

        SettingRow("在线片头片尾", "Emby 没有标记时查 TheIntroDB / IntroDB", inline = true, controlAtEnd = true) {
            val on = com.gugugaga.app.player.PlaybackSettings.of(s).onlineMarkers
            Switch(on, { put("onlineMarkers" to JsonPrimitive(it)) }, label = "在线片头片尾", modifier = Modifier.testTag("set-onlineMarkers"))
        }
        SettingRow("快进 / 快退步长", inline = choiceInline(SEEK_STEP_CHOICES_SEC.map { it to "$it 秒" })) {
            ChoiceChips(SEEK_STEP_CHOICES_SEC.map { it to "$it 秒" }, p.seekStepSec, { put("seekStepSec" to JsonPrimitive(it)) }, "set-seekStep")
        }
        SettingRow("默认倍速", inline = choiceInline(RATE_CHOICES.map { it to rateLabel(it) })) {
            ChoiceChips(RATE_CHOICES.map { it to rateLabel(it) }, p.defaultRate, { put("defaultRate" to settingNumber(it)) }, "set-defaultRate")
        }

        val cacheChoices = com.gugugaga.app.player.PLAYBACK_CACHE_CHOICES.map { it to com.gugugaga.app.player.playbackCacheLabel(it) }
        SettingRow("缓存", inline = choiceInline(cacheChoices)) {
            ChoiceChips(cacheChoices, com.gugugaga.app.player.PlaybackSettings.of(s).cacheMiB ?: 0, { put(com.gugugaga.app.player.PLAYBACK_CACHE_KEY to JsonPrimitive(it)) }, "set-cacheMiB")
        }
        val prebufferChoices = com.gugugaga.app.player.PLAYBACK_PREBUFFER_CHOICES.map { it to com.gugugaga.app.player.playbackPrebufferLabel(it) }
        SettingRow("预缓冲", inline = choiceInline(prebufferChoices)) {
            ChoiceChips(prebufferChoices, com.gugugaga.app.player.PlaybackSettings.of(s).prebufferSec ?: 0, { put(com.gugugaga.app.player.PLAYBACK_PREBUFFER_KEY to JsonPrimitive(it)) }, "set-prebufferSec")
        }
    }
    StrmLinkCard()
}







@Composable
private fun StrmLinkCard() {
    val g = LocalGraph.current
    val s by g.settings.state.collectAsState()
    val a = StrmSettings.of(s)
    val c = GuguTheme.colors
    fun put(vararg kv: Pair<String, kotlinx.serialization.json.JsonElement>) = g.settings.patch(STRM_SETTINGS_SECTION, *kv)

    val sysProxy by produceState<com.gugugaga.app.net.SystemProxyInfo?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.gugugaga.app.net.detectSystemProxy() }
    }
    SettingsCard("strm 直链") {

        SettingRow("多连接下载", "单条连接慢时自动多开", inline = true, controlAtEnd = true) {
            Switch(a.multiConnection, { put("enabled" to JsonPrimitive(it)) }, label = "多连接下载", modifier = Modifier.testTag("set-strm-multiConnection"))
        }

        if (a.multiConnection) SettingRow("CDN 优选", "慢时换更快的节点", inline = true, controlAtEnd = true) {
            Switch(a.cdnPick, { put(com.gugugaga.app.player.ACCEL_CDN_PICK_KEY to JsonPrimitive(it)) }, label = "CDN 优选", modifier = Modifier.testTag("set-strm-cdnPick"))
        }

        if (a.multiConnection) SettingRow("连接数", inline = true) {
            SegmentedControl(
                com.gugugaga.app.player.ACCEL_CONNECTION_CHOICES.map { n -> Option(n, "$n", tag = "set-strm-connections-$n") },
                a.connections, { put(com.gugugaga.app.player.ACCEL_CONNECTIONS_KEY to JsonPrimitive(it)) },
                modifier = Modifier.testTag("set-strm-connections"), scrollable = false,
            )
        }
        SettingRow("优先直连 strm 目标（跳过 Emby 中转）", inline = true, controlAtEnd = true) {
            Switch(a.preferStrmTarget, { put("preferStrmTarget" to JsonPrimitive(it)) }, label = "优先直连 strm 目标", modifier = Modifier.testTag("set-strm-preferStrm"))
        }
        SettingRow("线路", inline = true) {
            SegmentedControl(
                listOf(
                    Option("auto", "自动", tag = "set-strm-proxyMode-auto"),
                    Option("direct", "始终直连", tag = "set-strm-proxyMode-direct"),
                    Option("proxy", "始终经代理", tag = "set-strm-proxyMode-proxy"),
                ),
                a.strmProxyMode, { put(STRM_PROXY_MODE_KEY to JsonPrimitive(it)) }, modifier = Modifier.testTag("set-strm-proxyMode"),

                scrollable = false,
            )
        }
        Text(
            sysProxy?.let { "已检测到系统代理 ${it.display}（${it.source}）" } ?: "未检测到系统代理：自动模式下直连",
            style = GuguTheme.type.caption, color = c.textFaint, modifier = Modifier.testTag("strm-sysproxy"),
        )
        SettingRow("CDN User-Agent") {
            AppField(a.cdnUserAgent, { put("cdnUserAgent" to JsonPrimitive(it)) }, "CDN User-Agent", placeholder = "例如 Mozilla/5.0 …", testTag = "set-strm-ua")
        }
        SettingRow("CDN Referer") {
            AppField(a.cdnReferer, { put("cdnReferer" to JsonPrimitive(it)) }, "CDN Referer", placeholder = "例如 https://www.example.com/", testTag = "set-strm-referer")
        }
    }
}



@Composable
internal fun DanmakuSection() {
    val g = LocalGraph.current
    val s by g.settings.state.collectAsState()
    val dm = s.danmakuPrefs
    val r = dm.render
    val d = GuguTheme.dimens
    fun put(vararg kv: Pair<String, kotlinx.serialization.json.JsonElement>) = g.settings.patch("danmaku", *kv)


    fun render(vararg kv: Pair<String, kotlinx.serialization.json.JsonElement>) {
        val cur = ((g.settings.value["danmaku"] as? JsonObject)?.get("render") as? JsonObject) ?: JsonObject(emptyMap())
        put("render" to JsonObject(LinkedHashMap(cur).also { m -> kv.forEach { (k, v) -> m[k] = v } }))
    }

    fun mode(key: String, on: Boolean) {
        val cur = (((g.settings.value["danmaku"] as? JsonObject)?.get("render") as? JsonObject)?.get("modes") as? JsonObject) ?: JsonObject(emptyMap())
        render("modes" to JsonObject(LinkedHashMap(cur).also { it[key] = JsonPrimitive(on) }))
    }


    val secrets by produceState<com.gugugaga.app.settings.Secrets?>(null) { value = g.secrets.load() }
    var apiUrl by remember { mutableStateOf("") }
    var tmdb by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var dirtyApi by remember { mutableStateOf(false) }
    var dirtyTmdb by remember { mutableStateOf(false) }
    var showApi by remember { mutableStateOf(false) }
    var showTmdb by remember { mutableStateOf(false) }
    LaunchedEffect(secrets) {
        val sec = secrets ?: return@LaunchedEffect
        if (!loaded) {
            apiUrl = sec.danmakuApiUrl
            tmdb = sec.tmdbToken
            loaded = true
        }
    }
    LaunchedEffect(loaded, apiUrl, tmdb, dirtyApi, dirtyTmdb) {
        if (!loaded || (!dirtyApi && !dirtyTmdb)) return@LaunchedEffect
        delay(400)
        g.secrets.save(tmdbToken = if (dirtyTmdb) tmdb else null, danmakuApiUrl = if (dirtyApi) apiUrl else null)
        dirtyApi = false
        dirtyTmdb = false
    }

    val latest by rememberUpdatedState(Triple(if (dirtyTmdb) tmdb else null, if (dirtyApi) apiUrl else null, loaded))
    DisposableEffect(Unit) {
        onDispose {
            val (t, u, ok) = latest
            if (ok && (t != null || u != null)) g.scope.launch { g.secrets.save(tmdbToken = t, danmakuApiUrl = u) }
        }
    }
    var blockText by remember { mutableStateOf(r.blockWords.joinToString("，")) }
    val scope = rememberCoroutineScope()



    var probeState by remember { mutableStateOf(com.gugugaga.app.danmaku.DanmakuProbeVisual.Idle) }
    var probeError by remember { mutableStateOf<Throwable?>(null) }
    LaunchedEffect(apiUrl) {
        if (probeState != com.gugugaga.app.danmaku.DanmakuProbeVisual.Testing) {
            probeState = com.gugugaga.app.danmaku.DanmakuProbeVisual.Idle
            probeError = null
        }
    }



    SettingsCard(null) {
        SettingRow("开启弹幕", inline = true, controlAtEnd = true) { Switch(r.enabled, { render("enabled" to JsonPrimitive(it)) }, label = "显示弹幕", modifier = Modifier.testTag("set-dm-enabled")) }
    }

    SettingsCard("外观") {
        SettingRow("不透明度", inline = true, controlWidth = SLIDER_W, value = "${(r.opacity * 100).roundToInt()}%") { RangeSlider(r.opacity, { render("opacity" to settingNumber(it)) }, 0.1, 1.0, 0.05, "set-dm-opacity", "弹幕不透明度") }
        SettingRow("字号", inline = true, controlWidth = SLIDER_W, value = "${formatScale(r.fontScale)}×") { RangeSlider(r.fontScale, { render("fontScale" to settingNumber(it)) }, 0.5, 2.0, 0.05, "set-dm-fontScale", "弹幕字号") }
        SettingRow("滚动速度", inline = true, controlWidth = SLIDER_W, value = "${formatScale(r.speed)}×") { RangeSlider(r.speed, { render("speed" to settingNumber(it)) }, 0.5, 2.0, 0.05, "set-dm-speed", "弹幕速度") }

        SettingRow("显示区域", inline = true, controlWidth = SLIDER_W, value = "${(r.area * 100).roundToInt()}%") { RangeSlider(r.area, { render("area" to settingNumber(it)) }, 0.05, 1.0, 0.05, "set-dm-area", "弹幕显示区域") }
    }



    SettingsCard("样式") {
        SettingRow("字体") {
            com.gugugaga.app.ui.DanmakuFontRows(r.font, { render("font" to JsonPrimitive(it.id)) }, "set-dm-font")
        }
        SettingRow("粗细") {
            if (d.isPhone) {

                val bundled = r.font != com.gugugaga.danmaku.settings.DanmakuFont.System
                val shown = if (bundled && r.weight == com.gugugaga.danmaku.settings.DanmakuWeight.Regular) com.gugugaga.danmaku.settings.DanmakuWeight.Medium else r.weight
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SegmentedControl(
                        com.gugugaga.danmaku.settings.DanmakuWeight.entries.filter { !(bundled && it == com.gugugaga.danmaku.settings.DanmakuWeight.Regular) }.map { Option(it, it.label) },
                        shown, { render("weight" to JsonPrimitive(it.id)) }, Modifier.testTag("set-dm-weight"), block = true,
                    )
                    Text(if (bundled) "该字体只有中等与粗体" else "系统字体有常规、中等和真粗体", style = GuguTheme.type.caption, color = GuguTheme.colors.textFaint, maxLines = 1, modifier = Modifier.testTag("set-dm-weight-hint"))
                }
            } else com.gugugaga.app.ui.DanmakuWeightChips(
                font = r.font, weight = r.weight,
                onPick = { render("weight" to JsonPrimitive(it.id)) },
                tag = "set-dm-weight",
            )
        }
        SettingRow("效果") {
            if (d.isPhone) {

                SegmentedControl(
                    com.gugugaga.danmaku.settings.DanmakuEffect.entries.map { Option(it, it.label) },
                    r.effect, { render("style" to JsonPrimitive(it.id)) }, Modifier.testTag("set-dm-effect"), block = true,
                )
            } else Row(horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                for (e in com.gugugaga.danmaku.settings.DanmakuEffect.entries) {
                    FilterChip(e.label, r.effect == e, { render("style" to JsonPrimitive(e.id)) }, Modifier.testTag("set-dm-effect-${e.id}"))
                }
            }
        }
        if (r.effect.hasOutline) {


            val capDp = com.gugugaga.app.ui.windowOutlineCapDp(r.fontScale)
            val capped = r.outlineWidthDp >= capDp - 1e-6 && capDp < 3.0 - 1e-6
            SettingRow(
                "描边粗细：${com.gugugaga.app.ui.danmakuDpLabel(r.outlineWidthDp)}" + if (capped) "（受字号限制）" else "",
            ) {
                RangeSlider(
                    r.outlineWidthDp, { render("outlineWidth" to settingNumber(it)) }, 0.5, 3.0, 0.1, "set-dm-outlineWidth", "弹幕描边粗细",
                    limitAt = capDp.takeIf { it < 3.0 - 1e-6 }, limitTag = "set-dm-outlineWidth-limit",
                )
            }
        }
        if (r.effect.hasShadow) {
            SettingRow("阴影强度", inline = true, controlWidth = SLIDER_W, value = com.gugugaga.app.ui.danmakuPercentLabel(r.shadowStrength)) {
                RangeSlider(r.shadowStrength, { render("shadowStrength" to settingNumber(it)) }, 0.0, 1.0, 0.05, "set-dm-shadowStrength", "弹幕阴影强度")
            }
        }
        SettingRow("预览") {
            Text(
                com.gugugaga.app.ui.DANMAKU_SAMPLE,
                style = com.gugugaga.app.ui.danmakuSampleStyle(r.font, r.weight, 16f),
                color = GuguTheme.colors.text,
                maxLines = 2,
                modifier = Modifier.testTag("set-dm-sample"),
            )
        }
    }

    SettingsCard("弹幕显示") {
        SettingRow("同屏上限", inline = true) {
            StepperField(r.maxOnScreen, { render("maxOnScreen" to JsonPrimitive(it)) }, 0, 300, 10, "set-dm-maxOnScreen", format = { if (it == 0) "自动" else it.toString() })
        }
        SettingRow("弹幕类型") {
            Row(horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                FilterChip("滚动", r.scroll, { mode("scroll", it) }, Modifier.testTag("set-dm-mode-scroll"))
                FilterChip("顶部", r.top, { mode("top", it) }, Modifier.testTag("set-dm-mode-top"))
                FilterChip("底部", r.bottom, { mode("bottom", it) }, Modifier.testTag("set-dm-mode-bottom"))
            }
        }
        SettingRow("时间偏移", inline = true) {
            StepperField(r.offsetMs, { render("offsetMs" to JsonPrimitive(it)) }, -30000, 30000, 500, "set-dm-offset", format = ::formatOffset)
        }
        SettingRow("屏蔽词") {
            AppField(
                blockText, { blockText = it }, "屏蔽词", placeholder = "剧透，前方高能", testTag = "set-dm-blockWords",
                onBlur = { render("blockWords" to jsonStrings(parseBlockWords(blockText))) },
            )
        }
        GlassButton(
            "恢复默认",
            {
                put("render" to DEFAULT_DANMAKU_RENDER_JSON)
                blockText = ""
                scope.launch { g.toasts.show("弹幕显示已恢复默认", tone = ToastTone.Info) }
            },
            variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.RotateCcw, modifier = Modifier.testTag("set-dm-reset"),
        )
    }

    SettingsCard("自动匹配") {
        SettingRow("播放时自动匹配弹幕", inline = true, controlAtEnd = true) {
            Switch(dm.autoMatch, { put("autoMatch" to JsonPrimitive(it)) }, label = "自动匹配弹幕", modifier = Modifier.testTag("set-autoMatch"))
        }
        SettingRow("来源优先级") {
            Column(Modifier.fillMaxWidth().testTag("set-sourcePriority"), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                dm.sourcePriority.forEachIndexed { i, id ->
                    val name = DANMAKU_SOURCE_NAMES[id] ?: id
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                        Text("${i + 1}", Modifier.widthIn(d.r(1.25f)), color = GuguTheme.colors.textFaint, weight = FontWeight.Bold)
                        Text(name, Modifier.weight(1f))

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(GuguIcon.ChevronUp, "上移 $name", { put("sourcePriority" to jsonStrings(dm.sourcePriority.moved(i, -1))) }, size = ButtonSize.Sm, enabled = i > 0, modifier = Modifier.testTag("set-source-up-$id"))
                            IconButton(GuguIcon.ChevronDown, "下移 $name", { put("sourcePriority" to jsonStrings(dm.sourcePriority.moved(i, 1))) }, size = ButtonSize.Sm, enabled = i < dm.sourcePriority.lastIndex, modifier = Modifier.testTag("set-source-down-$id"))
                        }
                    }
                }
            }
            GlassButton("恢复默认顺序", { put("sourcePriority" to jsonStrings(DEFAULT_DANMAKU_SOURCES)) }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.RotateCcw, modifier = Modifier.testTag("set-source-reset"))
        }
    }

    SettingsCard("渲染性能") {
        SettingRow("性能档位", inline = true) {
            SegmentedControl(
                listOf(Option("auto", "自动"), Option("low", "低"), Option("mid", "中"), Option("high", "高")),
                r.perTier(), { render("perfTier" to JsonPrimitive(it)) }, modifier = Modifier.testTag("set-dm-perfTier"),
            )
        }
        SettingRow("帧率上限", inline = true) {
            SegmentedControl(
                listOf(Option("auto", "自动"), Option("30", "30"), Option("60", "60"), Option("90", "90"), Option("120", "120")),
                r.fpsCap, { render("fpsCap" to if (it == "auto") JsonPrimitive("auto") else JsonPrimitive(it.toInt())) }, modifier = Modifier.testTag("set-dm-fpsCap"),
            )
        }
    }



    var commentCache by remember { mutableStateOf<com.gugugaga.danmaku.match.CommentStoreSize?>(null) }
    var clearingComments by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { commentCache = g.danmaku.commentCacheSize() }
    val cachedBytes = commentCache
    SettingsCard("弹幕缓存") {
        SettingRow(
            "弹幕内容",
            if (cachedBytes != null && cachedBytes.entries > 0) {
                "已缓存 ${com.gugugaga.app.settings.formatBytes(cachedBytes.bytes.toDouble())}（${cachedBytes.entries} 集）。"
            } else {
                "还没有缓存的弹幕。"
            },
        ) {
            GlassButton(
                "清除弹幕缓存",
                {
                    scope.launch {
                        clearingComments = true
                        try {
                            val freed = g.danmaku.clearCommentCache()
                            commentCache = g.danmaku.commentCacheSize()
                            g.toasts.show(
                                if (freed != null && freed.entries > 0) "已清除弹幕缓存（${com.gugugaga.app.settings.formatBytes(freed.bytes.toDouble())}）" else "弹幕缓存已经是空的",
                                tone = ToastTone.Success,
                            )
                        } finally {
                            clearingComments = false
                        }
                    }
                },
                variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.Trash,
                loading = clearingComments, enabled = (cachedBytes?.entries ?: 0) > 0, modifier = Modifier.testTag("set-dm-clearCommentCache"),
            )
        }
    }

    SettingsCard("服务与密钥", "密钥保存在系统安全存储中。") {
        SettingRow("弹幕服务器 API 地址", "令牌在路径里，请勿截图分享。") {
            AppField(
                apiUrl, { apiUrl = it; dirtyApi = true }, "弹幕服务器 API 地址", password = !showApi, placeholder = "http://host:9321/<token>/api/v2", testTag = "set-danmakuApiUrl",

                trailing = { IconButton(if (showApi) GuguIcon.EyeOff else GuguIcon.Eye, if (showApi) "隐藏地址" else "显示地址", { showApi = !showApi }, variant = IconButtonVariant.Ghost, size = ButtonSize.Sm) },
            )
            Badge(if (apiUrl.trim().isNotEmpty()) "已配置" else "未配置", tone = if (apiUrl.trim().isNotEmpty()) BadgeTone.Success else BadgeTone.Neutral, small = true, modifier = Modifier.testTag("set-danmakuApiUrl-status"))
            Row(
                Modifier.fillMaxWidth().testTag("set-dm-probe-row"),
                horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassButton(
                    "测试连接",
                    {
                        val url = apiUrl
                        probeState = com.gugugaga.app.danmaku.DanmakuProbeVisual.Testing
                        probeError = null
                        scope.launch {
                            val r = g.danmaku.probe(url)

                            if (apiUrl.trim() == url.trim()) {
                                probeError = r.exceptionOrNull()
                                probeState = when {
                                    r.isFailure -> com.gugugaga.app.danmaku.DanmakuProbeVisual.Error
                                    r.getOrNull() == com.gugugaga.danmaku.match.DanmakuCacheProbe.NotShared -> com.gugugaga.app.danmaku.DanmakuProbeVisual.NoCache
                                    else -> com.gugugaga.app.danmaku.DanmakuProbeVisual.Ok
                                }
                            } else {
                                probeError = null
                                probeState = com.gugugaga.app.danmaku.DanmakuProbeVisual.Idle
                            }
                        }
                    },
                    variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.Plug,
                    loading = probeState == com.gugugaga.app.danmaku.DanmakuProbeVisual.Testing,
                    enabled = apiUrl.trim().isNotEmpty() && probeState != com.gugugaga.app.danmaku.DanmakuProbeVisual.Testing,
                    modifier = Modifier.testTag("set-dm-test"),
                )
                val verdict = com.gugugaga.app.danmaku.danmakuProbeVerdict(probeState, probeError)
                if (verdict != null) {

                    val tint = com.gugugaga.app.danmaku.danmakuProbeTint(probeState, GuguTheme.colors)
                    val glyph = when {
                        verdict.warning -> GuguIcon.TriangleAlert
                        verdict.ok -> GuguIcon.CircleCheck
                        else -> GuguIcon.CircleX
                    }
                    com.gugugaga.ds.icons.Icon(glyph, tint.icon, d.r(1.1f))
                    Text(verdict.text, Modifier.testTag("dm-probe-verdict"), style = GuguTheme.type.caption, color = tint.text, weight = FontWeight.SemiBold, maxLines = 2)
                }
            }
        }
        SettingRow("TMDB 令牌") {
            AppField(
                tmdb, { tmdb = it; dirtyTmdb = true }, "TMDB 令牌", password = !showTmdb, placeholder = "粘贴 TMDB 令牌", testTag = "set-tmdbToken",

                trailing = { IconButton(if (showTmdb) GuguIcon.EyeOff else GuguIcon.Eye, if (showTmdb) "隐藏令牌" else "显示令牌", { showTmdb = !showTmdb }, variant = IconButtonVariant.Ghost, size = ButtonSize.Sm) },
            )
            Badge(if (tmdb.trim().isNotEmpty()) "已配置" else "未配置", tone = if (tmdb.trim().isNotEmpty()) BadgeTone.Success else BadgeTone.Neutral, small = true, modifier = Modifier.testTag("set-tmdbToken-status"))
        }
    }
}

private fun com.gugugaga.app.settings.DanmakuRenderPrefs.perTier(): String = if (perfTier in setOf("auto", "low", "mid", "high")) perfTier else "auto"


private fun formatScale(v: Double): String {
    val h = floor(v * 100 + 0.5).toLong()
    return "${h / 100}.${(h % 100).toString().padStart(2, '0')}"
}



@Composable
internal fun HomeShelvesCard() {
    val g = LocalGraph.current
    val s by g.settings.state.collectAsState()
    val d = GuguTheme.dimens
    val order = s.homeSections
    val hidden = s.homeHidden
    val session by g.session.session.collectAsState()
    fun put(vararg kv: Pair<String, kotlinx.serialization.json.JsonElement>) = g.settings.patch("home", *kv)
    fun setHidden(id: String, hide: Boolean) = put("hidden" to jsonStrings(if (hide) (hidden + id).distinct() else hidden.filter { it != id }))


    val views by produceState<List<Pair<String, String>>>(emptyList(), session?.serverId, session?.userId) {
        val cur = session ?: return@produceState
        value = try {
            cur.client.getViews().items.filter { hasLatestShelf(it.collectionType) }.map { it.id to it.name.ifEmpty { it.id } }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    SettingsCard("首页板块") {
        Column(Modifier.fillMaxWidth().testTag("set-home-order"), verticalArrangement = Arrangement.spacedBy(d.space2)) {
            order.forEachIndexed { i, id ->
                val label = HOME_SECTION_LABELS[id] ?: id
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                    Text("${i + 1}", Modifier.widthIn(d.r(1.25f)), color = GuguTheme.colors.textFaint, weight = FontWeight.Bold)
                    Text(label, Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(GuguIcon.ChevronUp, "上移 $label", { put("sections" to jsonStrings(order.moved(i, -1))) }, size = ButtonSize.Sm, enabled = i > 0, modifier = Modifier.testTag("set-home-up-$id"))
                        IconButton(GuguIcon.ChevronDown, "下移 $label", { put("sections" to jsonStrings(order.moved(i, 1))) }, size = ButtonSize.Sm, enabled = i < order.lastIndex, modifier = Modifier.testTag("set-home-down-$id"))
                    }
                    Switch(id !in hidden, { setHidden(id, !it) }, label = "显示 $label", modifier = Modifier.testTag("set-home-show-$id"))
                }
            }
        }
        if (views.isNotEmpty()) {
            SettingRow("「最近添加」按媒体库显示") {
                Column(verticalArrangement = Arrangement.spacedBy(d.space2)) {
                    for ((id, name) in views) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                            Text(name, Modifier.weight(1f), maxLines = 1)
                            Switch("latest:$id" !in hidden, { setHidden("latest:$id", !it) }, enabled = "latest" !in hidden, label = name, modifier = Modifier.testTag("set-home-latest-$id"))
                        }
                    }
                }
            }
        }
    }
}



@Composable
internal fun AboutCapabilities() {
    val g = LocalGraph.current
    val android = g.deps.uiMode != UiMode.Desktop
    SettingsCard("能力清单") {
        InfoRow("原生播放引擎", if (android) "ExoPlayer / mpv" else "mpv", tag = "about-engines")
        InfoRow("外部播放器", "支持")
        InfoRow("窗口控制", if (g.deps.windowControls != null) "支持" else "不支持")
    }
}