package com.gugugaga.app.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import com.gugugaga.ds.focus.focusKey
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.settings.jsNumber
import com.gugugaga.app.settings.parseBlockWords
import com.gugugaga.app.ui.DanmakuFontRows
import com.gugugaga.app.ui.RangeSlider
import com.gugugaga.app.ui.SearchField
import com.gugugaga.app.ui.danmakuDpLabel
import com.gugugaga.app.ui.danmakuFontScaleLabel
import com.gugugaga.app.ui.danmakuPercentLabel
import com.gugugaga.danmaku.match.BadgeTone
import com.gugugaga.danmaku.match.DanmakuAnime
import com.gugugaga.danmaku.match.DanmakuPhase
import com.gugugaga.danmaku.match.FeatureName
import com.gugugaga.danmaku.match.MatchCandidate
import com.gugugaga.danmaku.match.badgeOf
import com.gugugaga.danmaku.settings.DanmakuEffect
import com.gugugaga.danmaku.settings.DanmakuSettings
import com.gugugaga.danmaku.settings.DanmakuWeight
import com.gugugaga.danmaku.settings.PerfTier
import com.gugugaga.danmaku.settings.parseDanmakuPrefsFromBlob
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.FilterChip
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.SegmentedControl
import com.gugugaga.ds.components.Spinner
import com.gugugaga.ds.components.Switch
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import kotlin.math.roundToInt



private val ToneGood = Color(0xFF8FE3A8)


internal enum class BadgeGlyph { Busy, Ready, Warn, Off, NoServer, Idle }






internal fun badgeGlyph(phase: DanmakuPhase, enabled: Boolean): BadgeGlyph = when {
    !enabled -> BadgeGlyph.Off
    phase == DanmakuPhase.Unconfigured -> BadgeGlyph.NoServer
    phase == DanmakuPhase.Matching || phase == DanmakuPhase.Loading || phase == DanmakuPhase.Busy -> BadgeGlyph.Busy
    phase == DanmakuPhase.Ready -> BadgeGlyph.Ready
    phase == DanmakuPhase.Failed || phase == DanmakuPhase.Ambiguous || phase == DanmakuPhase.Empty || phase == DanmakuPhase.Unrecognized -> BadgeGlyph.Warn
    else -> BadgeGlyph.Idle
}









@Composable
internal fun ColumnScope.DanmakuPanelBody(d: PlayerDanmaku, close: () -> Unit, jumpToPeak: () -> Unit, openPicker: () -> Unit, openSettings: () -> Unit) {
    val blob by d.settingsState.collectAsState()
    val s = remember(blob) { parseDanmakuPrefsFromBlob(blob).render }

    val startAdvanced = LocalPlayerPreview.current?.danmakuPanelMore == true
    var advanced by remember { mutableStateOf(startAdvanced) }


    val switchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val moreFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val backFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var shownMain by remember { mutableStateOf(false) }
    LaunchedEffect(advanced) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching {
            when {
                advanced -> backFocus.requestFocus()
                shownMain -> moreFocus.requestFocus()
                else -> switchFocus.requestFocus()
            }
        }
        if (!advanced) shownMain = true
    }
    if (advanced) {
        DanmakuMoreBody(d, s, close, jumpToPeak, openPicker, backFocus) { advanced = false }
        return
    }


    DanmakuSwitchRow(s.enabled, "dm-enabled", switchFocus) { d.updateRender("enabled" to JsonPrimitive(it)) }

    DanmakuStatusRow(d, openSettings)

    PanelSlider("不透明度", danmakuPercentLabel(s.opacity), s.opacity, 0.1, 1.0, 0.05, "dm-opacity", "弹幕不透明度") { d.updateRender("opacity" to jsNumber(it)) }
    PanelSlider("字号", danmakuFontScaleLabel(s.fontScale), s.fontScale, 0.6, 2.5, 0.05, "dm-font", "弹幕字号") { d.updateRender("fontScale" to jsNumber(it)) }
    PanelSlider("显示区域", "${(s.area * 100).roundToInt()}%", s.area, 0.05, 1.0, 0.05, "dm-area", "弹幕显示区域") { d.updateRender("area" to jsNumber(it)) }
    PanelSlider("滚动速度", timesLabel(s.speed), s.speed, 0.5, 2.0, 0.05, "dm-speed", "弹幕速度") { d.updateRender("speed" to jsNumber(it)) }


    PanelSection("样式") {
        DanmakuFontRows(
            current = s.font,
            onPick = { d.updateRender("font" to JsonPrimitive(it.id)) },
            tagPrefix = "dm-font-family",
            textColor = Color.White,
            dim = PlayerColors.TextDim,
        )
        LabeledRow("粗细") { m ->
            com.gugugaga.app.ui.DanmakuWeightChips(
                font = s.font, weight = s.weight,
                onPick = { d.updateRender("weight" to JsonPrimitive(it.id)) },
                tag = "dm-weight", textColor = Color.White, dim = PlayerColors.TextDim,
                modifier = m,
            )
        }
        LabeledRow("效果") { m ->
            FlowRow(m.testTag("dm-effect"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (e in DanmakuEffect.entries) {
                    FilterChip(e.label, s.effect == e, { d.updateRender("style" to JsonPrimitive(e.id)) }, Modifier.testTag("dm-effect-${e.id}"))
                }
            }
        }
        if (s.effect.hasOutline) {




            val capDp = d.layer.outlineCapDpNow() ?: com.gugugaga.app.ui.windowOutlineCapDp(s.fontScale)
            val capped = s.outlineWidthDp >= capDp - 1e-6 && capDp < 3.0 - 1e-6
            PanelSlider(
                "描边粗细",
                danmakuDpLabel(s.outlineWidthDp) + if (capped) "（受字号限制）" else "",
                s.outlineWidthDp, 0.5, 3.0, 0.1, "dm-outline", "弹幕描边粗细",
                limitAt = capDp.takeIf { it < 3.0 - 1e-6 },
                limitTag = "dm-outline-limit",
            ) {
                d.updateRender("outlineWidth" to jsNumber(it))
            }
        }
        if (s.effect.hasShadow) {
            PanelSlider("阴影强度", danmakuPercentLabel(s.shadowStrength), s.shadowStrength, 0.0, 1.0, 0.05, "dm-shadow", "弹幕阴影强度") {
                d.updateRender("shadowStrength" to jsNumber(it))
            }
        }
    }

    ChoiceRow("更多设置", { advanced = true }, Modifier.testTag("dm-more"), hint = "弹幕类型 · 屏蔽词 · 时间偏移 · 换一个匹配", chevron = true, focusRequester = moreFocus)
}


@Composable
private fun DanmakuSwitchRow(on: Boolean, tag: String, focusRequester: androidx.compose.ui.focus.FocusRequester?, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("显示弹幕", color = Color.White, weight = FontWeight.Bold, style = GuguTheme.type.title)
            Text(if (on) "正在显示" else "已关闭", color = PlayerColors.TextDim, style = GuguTheme.type.caption)
        }
        Switch(
            on, onChange,
            Modifier.testTag("$tag-switch").then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            label = "显示弹幕",
        )
    }
}





@Composable
private fun DanmakuStatusRow(d: PlayerDanmaku, openSettings: () -> Unit) {
    val st = d.state
    val b = badgeOf(st)
    val tone = when (b.tone) {
        BadgeTone.Success -> ToneGood
        BadgeTone.Warning -> PlayerColors.Warn
        BadgeTone.Danger -> PlayerColors.Bad
        else -> PlayerColors.TextDim
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).testTag("dm-status"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (st.phase) {
            DanmakuPhase.Matching, DanmakuPhase.Loading, DanmakuPhase.Busy -> Spinner(GuguTheme.dimens.r(0.8f), tone)
            else -> Icon(if (st.phase == DanmakuPhase.Failed || st.phase == DanmakuPhase.Empty || st.phase == DanmakuPhase.Ambiguous || st.phase == DanmakuPhase.Unrecognized) GuguIcon.TriangleAlert else GuguIcon.Danmaku, tone, GuguTheme.dimens.r(0.85f), strokeWidth = 2.1f)
        }
        Text(b.text, Modifier.weight(1f), color = PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 3)

        if (st.phase == DanmakuPhase.Failed || st.phase == DanmakuPhase.Empty || st.phase == DanmakuPhase.Unrecognized) {
            GlassButton("重试", { d.run() }, Modifier.testTag("dm-retry"), size = ButtonSize.Sm, icon = GuguIcon.RotateCw)
        } else if (st.phase == DanmakuPhase.Unconfigured) {
            GlassButton("去设置", openSettings, Modifier.testTag("dm-goto-settings"), size = ButtonSize.Sm, icon = GuguIcon.Settings)
        }
    }
    val err = st.error
    if (err != null && st.phase == DanmakuPhase.Failed) {
        Text(err, Modifier.padding(horizontal = 12.dp).testTag("dm-error"), color = PlayerColors.Bad, style = GuguTheme.type.caption, maxLines = 4)
    }
}


@Composable
private fun PanelSlider(
    label: String,
    valueText: String,
    value: Double,
    min: Double,
    max: Double,
    step: Double,
    tag: String,
    described: String,

    limitAt: Double? = null,
    valueTag: String = "$tag-value",
    limitTag: String? = null,
    onChange: (Double) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f), color = PlayerColors.TextDim, style = GuguTheme.type.caption, weight = FontWeight.SemiBold, maxLines = 1)
            Text(valueText, Modifier.widthIn(min = 64.dp).testTag(valueTag), color = Color.White, style = GuguTheme.type.caption.copy(fontFeatureSettings = "tnum"), weight = FontWeight.SemiBold, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.End)
        }
        RangeSlider(value, onChange, min, max, step, tag, described, limitAt = limitAt, limitTag = limitTag)
    }
}


@Composable
private fun LabeledRow(label: String, content: @Composable (Modifier) -> Unit) {
    val text: @Composable () -> Unit = { Text(label, Modifier.widthIn(min = 64.dp), color = PlayerColors.TextDim, style = GuguTheme.type.caption, weight = FontWeight.SemiBold, maxLines = 1) }
    if (GuguTheme.dimens.isPhone) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            text()
            content(Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            text()
            content(Modifier.weight(1f))
        }
    }
}

@Composable
private fun StepRow(label: String, value: Double, text: String, min: Double, max: Double, step: Double, tag: String, onChange: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), color = PlayerColors.TextDim, style = GuguTheme.type.caption, weight = FontWeight.SemiBold, maxLines = 1)
        PlayerIconButton("$label 减少", { onChange((value - step).coerceAtLeast(min)) }, Modifier.testTag("$tag-minus"), size = 36.dp, enabled = value > min) { Icon(GuguIcon.Minus, Color.White, 18.dp) }
        Text(text, Modifier.widthIn(min = 64.dp).testTag("$tag-value"), color = Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.body.copy(fontFeatureSettings = "tnum"), align = androidx.compose.ui.text.style.TextAlign.Center)
        PlayerIconButton("$label 增加", { onChange((value + step).coerceAtMost(max)) }, Modifier.testTag("$tag-plus"), size = 36.dp, enabled = value < max) { Icon(GuguIcon.Plus, Color.White, 18.dp) }
    }
}

private fun timesLabel(v: Double): String = if (v == kotlin.math.floor(v)) "${v.toInt()}×" else "$v×"

internal fun offsetLabel(ms: Double): String {
    val tenths = kotlin.math.floor(abs(ms) / 100 + 0.5).toLong()
    return (if (ms > 0) "+" else if (ms < 0) "-" else "") + "${tenths / 10}.${tenths % 10} 秒"
}





@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.DanmakuMoreBody(d: PlayerDanmaku, s: DanmakuSettings, close: () -> Unit, jumpToPeak: () -> Unit, openPicker: () -> Unit, backFocus: androidx.compose.ui.focus.FocusRequester, onBack: () -> Unit) {
    ChoiceRow("返回", onBack, Modifier.testTag("dm-back"), hint = "弹幕外观", focusRequester = backFocus)
    PanelSection("弹幕类型") {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fun mode(key: String, on: Boolean) {
                val modes = mapOf("scroll" to s.modes.scroll, "top" to s.modes.top, "bottom" to s.modes.bottom).toMutableMap().also { it[key] = on }
                d.updateRender("modes" to JsonObject(modes.mapValues { JsonPrimitive(it.value) }))
            }
            FilterChip("滚动", s.modes.scroll, { mode("scroll", it) }, Modifier.testTag("dm-mode-scroll"))
            FilterChip("顶部", s.modes.top, { mode("top", it) }, Modifier.testTag("dm-mode-top"))
            FilterChip("底部", s.modes.bottom, { mode("bottom", it) }, Modifier.testTag("dm-mode-bottom"))
        }
    }
    StepRow("时间偏移", s.offsetMs, offsetLabel(s.offsetMs), -60_000.0, 60_000.0, 500.0, "dm-offset") { d.updateRender("offsetMs" to JsonPrimitive(it.toInt())) }
    StepRow("同屏上限", s.maxOnScreen.toDouble(), if (s.maxOnScreen == 0) "自动" else s.maxOnScreen.toString(), 0.0, 400.0, 10.0, "dm-max") { d.updateRender("maxOnScreen" to JsonPrimitive(it.toInt())) }
    PanelSection("屏蔽词（逗号、顿号或换行分隔，支持 /正则/）") {
        var draft by remember { mutableStateOf(s.blockWords.joinToString("，")) }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            com.gugugaga.app.ui.AppField(
                draft, { draft = it }, "屏蔽词", placeholder = "剧透，/^6{3,}$/", testTag = "dm-block",
                onBlur = { d.updateRender("blockWords" to com.gugugaga.app.settings.jsonStrings(parseBlockWords(draft))) },
            )
        }
    }
    PanelSection("性能档位") {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            SegmentedControl(
                options = listOf(Option(PerfTier.Auto, "自动"), Option(PerfTier.Low, "低"), Option(PerfTier.Mid, "中"), Option(PerfTier.High, "高")),
                selected = s.perfTier,
                onSelect = { d.updateRender("perfTier" to JsonPrimitive(it.id)) },
                modifier = Modifier.testTag("dm-perf"),
                block = true,
                height = GuguTheme.dimens.ctlHSm,
            )
        }
    }
    PanelSection("帧率上限（与视频帧率无关）") {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            val caps = listOf(0 to "跟随屏幕", 30 to "30", 60 to "60", 90 to "90", 120 to "120")


            FlowRow(Modifier.testTag("dm-fps"), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((v, label) in caps) {
                    FilterChip(label, s.fpsCap == v, { d.updateRender("fpsCap" to if (v == 0) JsonPrimitive("auto") else JsonPrimitive(v)) }, Modifier.testTag("dm-fps-$v"))
                }
            }
        }
    }
    val pp = d.playerPrefs
    PanelSection("弹幕热力图") {
        SwitchRow("显示弹幕热力图", pp.heatmap, { v -> d.setHeat { it.copy(heatmap = v) } }, Modifier.testTag("dm-heatmap"), description = "进度条上的弹幕疏密曲线。")
        SwitchRow("标记高能点", pp.heatPeaks, { v -> d.setHeat { it.copy(heatPeaks = v) } }, Modifier.testTag("dm-heatpeaks"), description = "最热闹的时刻打点，按 N 键跳过去。")
        LabeledRow("热力图高度") { m ->
            SegmentedControl(
                options = listOf(Option(HeatSize.Sm, "小"), Option(HeatSize.Md, "中"), Option(HeatSize.Lg, "大")),
                selected = pp.heatSize,
                onSelect = { v -> d.setHeat { it.copy(heatSize = v) } },
                modifier = m.testTag("dm-heatsize"),
                block = true,
                height = GuguTheme.dimens.ctlHSm,
            )
        }
        if (d.query.hasPeaks) ChoiceRow("跳到下一个高能点", { close(); jumpToPeak() }, Modifier.testTag("dm-nextpeak"), hint = "弹幕最密集的时刻")
    }
    PanelSection("弹幕来源") {
        ChoiceRow("换一个匹配 / 手动搜索", { close(); openPicker() }, Modifier.testTag("dm-open-picker"), hint = badgeOf(d.state).text, chevron = true)
        ChoiceRow("重新自动匹配", { d.repick(); close() }, Modifier.testTag("dm-repick"), hint = "忽略已记住的选择", enabled = d.state.phase != DanmakuPhase.Unconfigured)
    }
}


@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    com.gugugaga.ds.components.SwitchRow(label, checked, onChange, modifier.padding(horizontal = 4.dp), description)
}



private val FEATURE_LABEL = mapOf(
    FeatureName.Title to "标题", FeatureName.Year to "年份", FeatureName.Kind to "类型", FeatureName.Season to "季",
    FeatureName.Episodes to "集数", FeatureName.Source to "来源", FeatureName.Noise to "噪声", FeatureName.Validation to "校验",
)

private fun signed(n: Double): String {
    val r = if (n == kotlin.math.floor(n)) n.toLong().toString() else n.toString()
    return if (n > 0) "+$r" else r
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateCard(c: MatchCandidate, current: Boolean, index: Int, onPick: () -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().testTag("dm-cand-$index")
            .background(Color(0x14FFFFFF), shape)
            .border(1.dp, if (current) Color(0x66FFFFFF) else PlayerColors.Hair, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(c.title, color = Color.White, weight = FontWeight.Bold, maxLines = 2)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (c.typeLabel.isNotEmpty()) Badge(c.typeLabel, small = true)
                    c.year?.takeIf { it != 0 }?.let { Badge(it.toString(), small = true) }
                    if (c.source.isNotEmpty()) Badge(c.source, small = true, tone = com.gugugaga.ds.components.BadgeTone.Brand)
                    if (c.episodeCount > 0) Badge("${c.episodeCount} 集", small = true)
                    if (c.sameWork.isNotEmpty()) Badge("另有 ${c.sameWork.size} 个来源", small = true)
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${c.score.roundToInt()}", Modifier.semantics { contentDescription = "得分 ${c.score.roundToInt()}" }, color = Color.White, weight = FontWeight.Bold, style = GuguTheme.type.title)
                Text("分", color = PlayerColors.TextDim, style = GuguTheme.type.caption)
            }
        }
        val order = listOf(FeatureName.Title, FeatureName.Year, FeatureName.Kind, FeatureName.Season, FeatureName.Episodes, FeatureName.Source, FeatureName.Noise, FeatureName.Validation)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (f in order) {
                val v = c.features[f]
                if (f == FeatureName.Validation && v == 0.0) continue
                Text("${FEATURE_LABEL[f]} ${signed(v)}", color = if (v > 0) ToneGood else if (v < 0) PlayerColors.Bad else PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 1)
            }
        }
        if (c.notes.isNotEmpty()) Text(c.notes.take(3).joinToString("；"), color = PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 4)
        GlassButton(if (current) "当前使用" else "使用此条目", onPick, Modifier.testTag("dm-cand-$index-use"), variant = if (current) ButtonVariant.Secondary else ButtonVariant.Prominent, size = ButtonSize.Sm, enabled = !current, pressed = current)
    }
}





@Composable
internal fun ColumnScope.DanmakuPickerBody(d: PlayerDanmaku, close: () -> Unit) {
    val st = d.state
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<DanmakuAnime>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var showWhy by remember { mutableStateOf(false) }

    val graph = com.gugugaga.app.ui.LocalGraph.current
    val tvFocus = graph.deps.uiMode == com.gugugaga.ds.theme.UiMode.Tv
    val goSettings = remember { androidx.compose.ui.focus.FocusRequester() }

    fun doSearch(q: String) {
        if (q.isBlank() || searching) return
        searching = true
        err = null
        scope.launch {
            try {
                hits = d.search(q.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                err = e.message ?: e.toString()
                hits = null
            } finally {
                searching = false
            }
        }
    }




    val unconfigured = st.phase == DanmakuPhase.Unconfigured
    if (unconfigured) {


        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                "未配置弹幕服务器",
                Modifier.testTag("dm-unconfigured"), color = PlayerColors.Warn, style = GuguTheme.type.caption, maxLines = 2,
            )
            Column(Modifier.padding(top = 4.dp)) {
                GlassButton(
                    "去设置",
                    { close(); graph.nav.navigate(com.gugugaga.app.nav.Route.Settings("danmaku")) },
                    Modifier.testTag("dm-go-settings").focusKey("dm-go-settings").focusRequester(goSettings),
                    size = ButtonSize.Sm, icon = GuguIcon.Settings,
                )
            }
        }

        if (tvFocus) LaunchedEffect(Unit) { runCatching { goSettings.requestFocus() } }
    }
    if (st.phase == DanmakuPhase.Ambiguous) Text("选择后会记住这一季，之后的每一集不再询问。", Modifier.padding(horizontal = 12.dp), color = PlayerColors.TextDim, style = GuguTheme.type.caption)


    if (st.phase == DanmakuPhase.Unrecognized) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(com.gugugaga.danmaku.match.DANMAKU_UNRECOGNIZED, Modifier.testTag("dm-unrecognized"), color = PlayerColors.Warn, style = GuguTheme.type.caption, maxLines = 4)
            Text("在弹幕服务器上配置 Redis（共享缓存）后重试，或换一个条目。", color = PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 3)
            GlassButton("重试", { d.run(); close() }, Modifier.testTag("dm-retry"), size = ButtonSize.Sm, icon = GuguIcon.RotateCw)
        }
    }


    if (st.phase == DanmakuPhase.Failed) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(st.error ?: "弹幕加载失败", Modifier.testTag("dm-error"), color = PlayerColors.Bad, style = GuguTheme.type.caption, maxLines = 4)
            GlassButton("重试", { d.run(); close() }, Modifier.testTag("dm-retry"), size = ButtonSize.Sm, icon = GuguIcon.RotateCw)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (st.candidates.isNotEmpty()) {
            st.candidates.forEachIndexed { i, c -> CandidateCard(c, current = st.phase == DanmakuPhase.Ready && i == 0, index = i) { d.pick(c); close() } }
        } else if (!unconfigured) {

            Text(
                "没有自动匹配到弹幕条目，可以手动搜索。",
                Modifier.padding(horizontal = 4.dp, vertical = 8.dp).testTag("dm-empty"), color = PlayerColors.TextDim,
            )
        }
    }


    if (!unconfigured) PanelSection("手动搜索") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchField(query, { query = it }, "输入作品名，例如：示例剧集", onSubmit = ::doSearch, testTag = "dm-search")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassButton("搜索", { doSearch(query) }, Modifier.testTag("dm-search-go"), size = ButtonSize.Sm, icon = GuguIcon.Search, loading = searching, enabled = query.isNotBlank())
                GlassButton("重新自动匹配", { d.repick(); close() }, Modifier.testTag("dm-repick"), size = ButtonSize.Sm, icon = GuguIcon.RotateCw, enabled = st.phase != DanmakuPhase.Unconfigured)
            }
            err?.let { Text(it, color = PlayerColors.Bad, style = GuguTheme.type.caption, maxLines = 3) }
        }
        val h = hits
        if (h != null) {
            if (h.isEmpty()) Text("没有搜索结果", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = PlayerColors.TextDim)
            else for ((i, a) in h.take(30).withIndex()) {
                ChoiceRow(a.title, { d.pickManual(a); close() }, Modifier.testTag("dm-hit-$i"), hint = if (a.episodeCount > 0) "${a.episodeCount} 集" else null)
            }
        }
    }


    if (st.explain.isNotEmpty()) {
        PanelSection(null) {
            ChoiceRow(if (showWhy) "收起匹配过程" else "查看匹配过程", { showWhy = !showWhy }, Modifier.testTag("dm-why"))
            if (showWhy) Text(st.explain.joinToString("\n"), Modifier.padding(horizontal = 12.dp, vertical = 6.dp).testTag("dm-explain"), color = PlayerColors.TextDim, style = GuguTheme.type.caption)
        }
    }
}