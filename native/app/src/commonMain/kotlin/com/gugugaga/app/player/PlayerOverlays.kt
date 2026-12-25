package com.gugugaga.app.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.describeVersion
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.Spinner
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
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch



enum class HudKind { Seek, Volume, Brightness, Rate, Play, Pause, SkipBack, SkipForward, Info }

data class HudState(val kind: HudKind, val text: String, val value: Double? = null, val id: Int)


@Stable
class PlayerHud(private val scope: CoroutineScope) {
    var current by mutableStateOf<HudState?>(null)
        private set
    private var seq = 0
    private var job: Job? = null

    fun show(kind: HudKind, text: String, value: Double? = null, holdMs: Long = 900) {
        job?.cancel()
        current = HudState(kind, text, value, ++seq)
        if (holdMs > 0) job = scope.launch {
            delay(holdMs)
            current = null
        }
    }

    fun clear() {
        job?.cancel()
        current = null
    }
}

@Composable
fun BoxScope.HudView(hud: HudState?) {
    if (hud == null) return
    val icon: @Composable (() -> Unit)? = when (hud.kind) {
        HudKind.Volume -> ({ Icon(GuguIcon.Volume2, Color.White, 20.dp) })
        HudKind.Brightness -> ({ Icon(GuguIcon.Sun, Color.White, 20.dp) })
        HudKind.Rate -> ({ Icon(GuguIcon.Gauge, Color.White, 20.dp) })
        HudKind.Play -> ({ Icon(GuguIcon.Play, Color.White, 20.dp, filled = true) })
        HudKind.Pause -> ({ Icon(GuguIcon.Pause, Color.White, 20.dp, filled = true) })
        HudKind.SkipBack -> ({ Icon(GuguIcon.Rewind, Color.White, 20.dp) })
        HudKind.SkipForward -> ({ Icon(GuguIcon.FastForward, Color.White, 20.dp) })
        HudKind.Seek -> ({ Icon(GuguIcon.Clock, Color.White, 20.dp) })
        HudKind.Info -> null
    }
    val pop = remember(hud.id) { Animatable(0.9f) }
    LaunchedEffect(hud.id) { pop.animateTo(1f, tween(220)) }
    val align = when (hud.kind) {
        HudKind.SkipBack -> Alignment.CenterStart
        HudKind.SkipForward -> Alignment.CenterEnd

        HudKind.Seek -> Alignment.Center
        else -> Alignment.TopCenter
    }
    Box(Modifier.matchParentSize().padding(top = if (align == Alignment.TopCenter) 120.dp else 0.dp, start = 64.dp, end = 64.dp), contentAlignment = align) {
        Row(
            Modifier
                .testTag("player-hud")
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = ((pop.value - 0.9f) * 10f).coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(percent = 50))
                .background(PlayerColors.Card)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            icon?.invoke()
            Text(hud.text, color = Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.body.copy(fontFeatureSettings = "tnum"), maxLines = 2)
            val v = hud.value
            if (v != null) {
                Box(Modifier.width(112.dp).height(5.dp).clip(RoundedCornerShape(percent = 50)).background(Color.White.copy(alpha = 0.22f))) {
                    Box(Modifier.fillMaxWidth(v.toFloat().coerceIn(0f, 1f)).height(5.dp).background(Color.White))
                }
            }
        }
    }
}



@Composable
fun BoxScope.CenterIndicator(snap: PlayerSnapshot, buffering: Boolean, paused: Boolean, controlsVisible: Boolean, onPlay: () -> Unit) {
    val quietSwitch = snap.switching?.why == PlayController.QUIET_SWITCH_LABEL

    if (snap.switching != null && !quietSwitch) return
    val busy = quietSwitch || snap.phase == PlayPhase.Preparing || snap.phase == PlayPhase.Loading || (snap.phase == PlayPhase.Ready && buffering)
    if (busy) {

        val show by produceState(false, busy) {
            delay(150)
            value = true
        }
        if (!show) return



        val text = when (snap.phase) {
            PlayPhase.Preparing -> "准备播放…"
            PlayPhase.Loading -> "加载中…"
            else -> "缓冲中…"
        }
        Column(Modifier.align(Alignment.Center).testTag("player-loading"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(80.dp).clip(CircleShape).background(PlayerColors.Card), contentAlignment = Alignment.Center) { Spinner(40.dp, Color.White) }
            if (!quietSwitch) PlayerTag(text)
        }
        return
    }
    if (snap.phase == PlayPhase.Ready && paused && controlsVisible) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val press = rememberPressState(PressKind.Button)
            Box(
                Modifier
                    .size(88.dp)
                    .testTag("player-bigplay")
                    .focusRing(press, CircleShape)
                    .pressGraphics(press)
                    .clip(CircleShape)
                    .background(PlayerColors.Card)
                    .border(1.dp, PlayerColors.Hair, CircleShape)
                    .pressHighlight(press, CircleShape)
                    .pressable(press, label = "播放", onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) { Icon(GuguIcon.Play, Color.White, 40.dp, Modifier.padding(start = 4.dp), filled = true, strokeWidth = 2.1f) }
            if (snap.autoplayBlocked) PlayerTag("自动播放被阻止，点击开始播放")
        }
    }
}



internal fun showsSwitchChip(snap: PlayerSnapshot, menuOpen: Boolean): Boolean =
    snap.switching != null &&
    snap.switching.why != PlayController.QUIET_SWITCH_LABEL &&
    snap.phase != PlayPhase.Error &&
    !menuOpen


@Composable
fun SwitchChip(info: SwitchInfo, modifier: Modifier = Modifier) {
    Row(
        modifier.testTag("player-switching").clip(RoundedCornerShape(percent = 50)).background(PlayerColors.Card).padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spinner(14.dp, Color.White)
        Text("${info.why}…", color = Color.White, style = GuguTheme.type.caption, weight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SkipButton(label: String, onSkip: () -> Unit, modifier: Modifier = Modifier) {
    GlassButton(label, onSkip, modifier.testTag("player-skip"), variant = ButtonVariant.Prominent, size = ButtonSize.Lg, icon = GuguIcon.ChevronRight)
}








@Composable
fun NextCard(next: BaseItemDto, counting: Boolean, remainingMs: Double, onNow: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    val secs = maxOf(0, kotlin.math.ceil(remainingMs / 1000).toInt())
    val d = GuguTheme.dimens

    val pillH = if (d.isPhone) max(d.ctlHSm, d.minTouch) else d.ctlHSm
    Column(
        modifier
            .testTag("player-next-card")
            .widthIn(min = 260.dp, max = 360.dp)
            .clip(RoundedCornerShape(d.radiusLg))
            .background(PlayerColors.Card)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(if (counting) "$secs 秒后自动播放下一集" else "接下来", color = PlayerColors.TextDim, style = GuguTheme.type.caption, weight = FontWeight.SemiBold)
        Text(listOf(PlayerFormat.episodeLabel(next), next.name).filter { it.isNotEmpty() }.joinToString(" "), color = Color.White, weight = FontWeight.Bold, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton("立即播放", onNow, Modifier.testTag("player-next-now"), variant = ButtonVariant.Prominent, size = ButtonSize.Sm, icon = GuguIcon.SkipForward)
            PlayerPill(height = pillH) {
                PlayerTextButton("取消", "取消", onCancel, Modifier.testTag("player-next-cancel"), size = pillH - 4.dp)
            }
        }
        if (counting) {

            val f = (remainingMs / 10_000.0).toFloat().coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(percent = 50)).background(Color.White.copy(alpha = 0.18f))) {
                Box(Modifier.fillMaxWidth(f).height(3.dp).background(Color.White))
            }
        }
    }
}



@Composable
private fun StatePanel(tag: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(PlayerColors.State).testTag(tag), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 600.dp).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

class ErrorHandlers(
    val onRetry: () -> Unit,
    val onSwitchCore: () -> Unit,
    val onPickVersion: (String) -> Unit,
    val onExternal: () -> Unit,
    val onExit: () -> Unit,
)







@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ErrorOverlay(view: ErrorView, versions: List<MediaSourceInfo>, sourceId: String?, h: ErrorHandlers) {
    var picking by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(view) { runCatching { first.requestFocus() } }
    StatePanel("player-error") {
        Icon(GuguIcon.TriangleAlert, if (view.tone == ErrorTone.Danger) PlayerColors.Bad else PlayerColors.Warn, 32.dp)
        Text(view.title, color = if (view.tone == ErrorTone.Danger) PlayerColors.Bad else PlayerColors.Warn, weight = FontWeight.Bold, style = GuguTheme.type.heading, align = TextAlign.Center, modifier = Modifier.testTag("player-error-title"))
        if (view.body.isNotEmpty()) Text(view.body, color = PlayerColors.TextDim, align = TextAlign.Center)
        if (view.hint != null) Text(view.hint, color = PlayerColors.TextDim, style = GuguTheme.type.caption, align = TextAlign.Center)
        if (picking) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (v in versions) {
                    GlassButton(describeVersion(v), { picking = false; h.onPickVersion(v.id) }, variant = if (v.id == sourceId) ButtonVariant.Prominent else ButtonVariant.Secondary, size = ButtonSize.Sm)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val actionGap = if (GuguTheme.dimens.mode == UiMode.Tv) 32.dp else 12.dp
        FlowRow(horizontalArrangement = Arrangement.spacedBy(actionGap, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            view.actions.forEachIndexed { i, a ->
                val tag = when (a) {
                    ErrorActionId.Retry -> "player-retry"
                    ErrorActionId.Exit -> "player-error-back"
                    else -> "player-error-${a.id}"
                }
                val variant = if (i == 0) ButtonVariant.Prominent else ButtonVariant.Secondary
                val icon = when (a) {
                    ErrorActionId.Retry -> GuguIcon.RotateCcw
                    ErrorActionId.SwitchVersion -> GuguIcon.Layers
                    ErrorActionId.SwitchCore, ErrorActionId.UseWeb -> GuguIcon.RefreshCw
                    ErrorActionId.External -> GuguIcon.ExternalLink
                    else -> null
                }
                val onClick: () -> Unit = when (a) {
                    ErrorActionId.Retry, ErrorActionId.UseEmbedded -> h.onRetry
                    ErrorActionId.SwitchCore, ErrorActionId.UseWeb -> h.onSwitchCore
                    ErrorActionId.SwitchVersion -> ({ picking = !picking })
                    ErrorActionId.External -> h.onExternal
                    ErrorActionId.Exit -> h.onExit
                }
                GlassButton(a.label, onClick, Modifier.testTag(tag).then(if (i == 0) Modifier.focusRequester(first) else Modifier), variant = variant, icon = icon)
            }
        }
    }
}





@Composable
fun EndOverlay(nextTitle: String?, onNext: () -> Unit, onReplay: () -> Unit, onExit: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    StatePanel("player-end") {
        Text("播放结束", color = Color.White, weight = FontWeight.Bold, style = GuguTheme.type.heading)
        if (nextTitle != null) Text("接下来：$nextTitle", color = PlayerColors.TextDim, align = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (nextTitle != null) GlassButton("播放下一个", onNext, Modifier.testTag("player-end-next").focusRequester(first), variant = ButtonVariant.Prominent, icon = GuguIcon.SkipForward)
            GlassButton("重播", onReplay, Modifier.testTag("player-end-replay").then(if (nextTitle == null) Modifier.focusRequester(first) else Modifier), variant = if (nextTitle != null) ButtonVariant.Secondary else ButtonVariant.Prominent, icon = GuguIcon.RotateCcw)
            GlassButton("返回", onExit, Modifier.testTag("player-end-back"))
        }
    }
}

@Composable
fun ExternalOverlay(name: String, onExit: () -> Unit, onResume: () -> Unit) {
    StatePanel("player-external") {
        Text("已在「$name」中打开", color = Color.White, weight = FontWeight.Bold, style = GuguTheme.type.heading, align = TextAlign.Center)
        Text("这是你手动选择的外部播放器，不会回传播放进度。", color = PlayerColors.TextDim, align = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton("改用内置播放", onResume, variant = ButtonVariant.Prominent)
            GlassButton("返回", onExit)
        }
    }
}



@Composable
fun DebugOverlay(controller: PlayController, snap: PlayerSnapshot, clock: ClockSnapshot, modifier: Modifier = Modifier, danmakuLine: (() -> String?)? = null) {
    val dbg by produceState<PlayerDebug?>(null, controller) {
        while (true) {
            value = controller.debug()
            delay(1000)
        }
    }
    val r = snap.resolved
    val src = r?.mediaSource
    val video = src?.mediaStreams?.firstOrNull { it.type == "Video" }
    val e = dbg?.engine
    val rows = listOfNotNull(
        "引擎" to (e?.engine ?: snap.engineId?.id ?: "—"),
        r?.let { "播放方式" to (when (it.mode) { PlaybackMode.Direct -> "直连 DirectPlay"; PlaybackMode.Remux -> "转封装 DirectStream"; PlaybackMode.Transcode -> "服务器转码 Transcode" } + if (it.transcodeReasons.isNotEmpty()) "（${it.transcodeReasons.joinToString(", ")}）" else "") },
        snap.source?.let { "来源" to it.label },
        src?.container?.let { "容器" to it },
        video?.let { "视频" to "${it.codec ?: "?"} ${it.width ?: "?"}×${it.height ?: "?"}${it.bitDepth?.let { b -> " ${b}bit" } ?: ""}" },
        e?.videoWidth?.let { "当前画面" to "$it×${e.videoHeight}${e.fps?.let { f -> " @ $f fps" } ?: ""}" },
        "缓冲" to "${oneDecimal(maxOf(0.0, (clock.bufferedMs - clock.positionMs) / 1000))} 秒",
        dbg?.proxy?.let { "多连接" to it },
        danmakuLine?.invoke()?.let { "弹幕渲染" to it },
        snap.firstFrameMs?.let { "首帧" to "$it ms" },
        snap.note?.let { "最近切换" to it },
        "上报" to if (snap.noReport) "已关闭" else "开启",
    )
    Column(
        modifier.testTag("player-debug").widthIn(max = 420.dp).clip(RoundedCornerShape(12.dp)).background(PlayerColors.Card).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for ((k, v) in rows) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(k, Modifier.width(64.dp), color = PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 1)
                Text(v, color = Color.White, style = GuguTheme.type.caption, maxLines = 2)
            }
        }
    }
}


private fun oneDecimal(v: Double): String = (kotlin.math.round(v * 10) / 10.0).toString()
