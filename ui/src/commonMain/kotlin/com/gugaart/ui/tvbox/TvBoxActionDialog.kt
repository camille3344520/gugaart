package com.gugaart.ui.tvbox

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvBoxAction
import com.gugaart.tvbox.TvBoxActionButtons
import com.gugaart.tvbox.TvBoxActionDialogSpec
import com.gugaart.tvbox.TvBoxActionDialogType
import com.gugaart.tvbox.TvBoxActionEntry
import com.gugaart.tvbox.TvBoxActionInputField
import com.gugaart.tvbox.TvBoxActionOption
import com.gugaart.tvbox.TvBoxActionResult
import com.gugaart.tvbox.TvBoxActionSpecial
import com.gugaart.tvbox.TvBoxSource
import com.gugaart.tvbox.TvVod
import com.gugaart.tvbox.decodeBase64Lenient
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.PaperField
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DesktopKeys
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.qr.QrImage
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvChip
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvModal
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.system.TvEditText
import com.gugaart.ui.tv.tv
import com.gugaart.ui.tv.tvRescueFocus
import com.gugugaga.app.data.decodeImage
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.focus.ZoneRestore
import com.gugugaga.ds.focus.focusZone
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressState
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 电视端动作弹窗的焦点区前缀：不记入页面焦点记忆，关框后把焦点还给点出来的那张卡。 */
const val TV_ACTION_ZONE = "tv-action"

internal class ActiveActionDialog(
    val id: Long,
    val spec: TvBoxActionDialogSpec,
    val source: TvBoxSource,
    val subId: String,
    val siteKey: String,
    val scope: CoroutineScope,
    val nav: NavController,
    val onRefreshList: () -> Unit,
    val copyText: (String) -> Unit,
) {
    val fieldValues = mutableStateMapOf<String, String>().apply {
        for (f in spec.inputs) put(f.id, f.value)
    }
    val selectedOptions = mutableStateListOf<TvBoxActionOption>().apply {
        addAll(spec.options.filter { it.selected })
    }
    var busy by mutableStateOf(false)
    var statusMsg by mutableStateOf<String?>(null)
    var remainingSec by mutableStateOf(spec.timeoutSec)
    var editingFieldId by mutableStateOf<String?>(null)
}

object TvBoxActionState {
    private var nextId = 1L
    private var initialJob: Job? = null
    private var countdownJob: Job? = null
    private var pollingJob: Job? = null

    internal var active: ActiveActionDialog? by mutableStateOf(null)
        private set

    var toastMessage: String? by mutableStateOf(null)
        private set
    internal var toastTick by mutableIntStateOf(0)
        private set

    var pendingTitle: String? by mutableStateOf(null)
        private set

    fun showToast(message: String) {
        val clean = TvBoxAction.cleanDisplayText(message) ?: return
        toastMessage = clean
        toastTick++
    }

    internal fun clearToast() {
        toastMessage = null
    }

    fun trigger(
        vod: TvVod,
        source: TvBoxSource?,
        subId: String,
        currentSiteKey: String,
        scope: CoroutineScope,
        nav: NavController,
        onRefreshList: () -> Unit,
        copyText: (String) -> Unit,
    ) {
        val effectiveSite = vod.siteKey.ifEmpty { currentSiteKey }
        if (source == null) {
            showToast("当前站点不支持该操作")
            return
        }
        when (val entry = TvBoxAction.parseEntry(vod.actionPayload, fallbackTitle = vod.name)) {
            is TvBoxActionEntry.ShowDialog -> {
                initialJob?.cancel()
                pendingTitle = null
                openDialog(entry.spec, source, subId, effectiveSite, scope, nav, onRefreshList, copyText)
            }
            is TvBoxActionEntry.DirectCall -> {
                initialJob?.cancel()
                pendingTitle = vod.name
                initialJob = scope.launch {
                    try {
                        val res = source.action(entry.payload)
                        pendingTitle = null
                        dispatchResult(
                            res = res,
                            fallbackTitle = vod.name,
                            source = source,
                            subId = subId,
                            siteKey = effectiveSite,
                            scope = scope,
                            nav = nav,
                            onRefreshList = onRefreshList,
                            copyText = copyText,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        pendingTitle = null
                        showToast(shortError(e))
                    }
                }
            }
        }
    }

    internal fun openForTest(
        spec: TvBoxActionDialogSpec,
        source: TvBoxSource,
        scope: CoroutineScope,
        nav: NavController,
        onRefreshList: () -> Unit = {},
        copyText: (String) -> Unit = {},
    ) {
        openDialog(spec, source, "test", source.site.key, scope, nav, onRefreshList, copyText)
    }

    private fun openDialog(
        spec: TvBoxActionDialogSpec,
        source: TvBoxSource,
        subId: String,
        siteKey: String,
        scope: CoroutineScope,
        nav: NavController,
        onRefreshList: () -> Unit,
        copyText: (String) -> Unit,
    ) {
        countdownJob?.cancel()
        pollingJob?.cancel()
        val id = nextId++
        val dialog = ActiveActionDialog(id, spec, source, subId, siteKey, scope, nav, onRefreshList, copyText)
        active = dialog

        val timeout = spec.timeoutSec
        if (timeout != null && timeout > 0) {
            countdownJob = scope.launch {
                var left = timeout
                while (left > 0 && active?.id == id) {
                    delay(1_000L)
                    left--
                    if (active?.id != id) return@launch
                    dialog.remainingSec = left
                }
                if (active?.id == id) {
                    cancel(timeoutToast = "扫码已超时")
                }
            }
        }

        val initPayload = TvBoxAction.buildInitPayload(spec)
        if (initPayload != null) {
            pollingJob = scope.launch {
                val maxPollMs = ((spec.timeoutSec ?: 120).coerceIn(10, 300)) * 1000L
                var elapsed = 0L
                while (active?.id == id && elapsed < maxPollMs) {
                    val res = try {
                        source.action(initPayload)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (active?.id == id) dialog.statusMsg = shortError(e)
                        return@launch
                    }
                    if (active?.id != id) return@launch
                    when {
                        res == null -> {
                            delay(2_000L)
                            elapsed += 2_000L
                        }
                        res.dialog != null -> {
                            res.toast?.let(::showToast)
                            openDialog(res.dialog, source, subId, siteKey, scope, nav, onRefreshList, copyText)
                            return@launch
                        }
                        res.special is TvBoxActionSpecial.Keep -> {
                            res.toast?.let(::showToast)
                            if (res.special.msg != null) dialog.statusMsg = res.special.msg
                            if (res.special.reset) {
                                for (f in spec.inputs) dialog.fieldValues[f.id] = ""
                            }
                            delay(2_000L)
                            elapsed += 2_000L
                        }
                        res.special != null -> {
                            handleSpecial(res.special, res.toast, dialog)
                            return@launch
                        }
                        res.toast != null -> {
                            dismiss()
                            showToast(res.toast)
                            return@launch
                        }
                        else -> {
                            delay(2_000L)
                            elapsed += 2_000L
                        }
                    }
                }
            }
        }
    }

    internal fun confirm() {
        val d = active ?: return
        if (d.busy) return
        val spec = d.spec
        val noPayloadNeeded = spec.inputs.isEmpty() &&
            spec.type != TvBoxActionDialogType.Select &&
            (spec.actionId.isNullOrBlank() ||
                spec.type == TvBoxActionDialogType.MsgBox ||
                spec.type == TvBoxActionDialogType.Help ||
                spec.type == TvBoxActionDialogType.WebView)
        if (noPayloadNeeded) {
            dismiss()
            return
        }
        val payload = TvBoxAction.buildSubmitPayload(spec, d.fieldValues, d.selectedOptions, reset = false)
        submitPayload(d, payload)
    }

    internal fun pickOption(option: TvBoxActionOption) {
        val d = active ?: return
        if (d.busy) return
        val payload = TvBoxAction.buildOptionPayload(d.spec, option)
        submitPayload(d, payload)
    }

    internal fun resetInputs() {
        val d = active ?: return
        if (d.busy) return
        for (f in d.spec.inputs) d.fieldValues[f.id] = ""
        d.editingFieldId = null
        if (d.spec.keep && !d.spec.actionId.isNullOrBlank()) {
            val payload = TvBoxAction.buildSubmitPayload(d.spec, d.fieldValues, d.selectedOptions, reset = true)
            submitPayload(d, payload)
        }
    }

    internal fun toggleSelectOption(option: TvBoxActionOption) {
        val d = active ?: return
        val idx = d.selectedOptions.indexOfFirst { it.name == option.name && it.value == option.value }
        if (idx >= 0) d.selectedOptions.removeAt(idx) else d.selectedOptions.add(option)
    }

    internal fun cancel(timeoutToast: String? = null) {
        val d = active ?: return
        val cancelPayload = TvBoxAction.buildCancelPayload(d.spec)
        dismiss()
        if (timeoutToast != null) showToast(timeoutToast)
        if (cancelPayload != null) {
            d.scope.launch {
                runCatching { d.source.action(cancelPayload) }
            }
        }
    }

    private fun submitPayload(d: ActiveActionDialog, payload: String) {
        d.busy = true
        d.statusMsg = null
        d.editingFieldId = null
        d.scope.launch {
            val res = try {
                d.source.action(payload)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (active?.id == d.id) {
                    d.busy = false
                    d.statusMsg = shortError(e)
                }
                return@launch
            }
            if (active?.id != d.id) return@launch
            d.busy = false
            if (res == null) {
                if (!d.spec.keep) dismiss()
                return@launch
            }
            if (res.special != null) {
                handleSpecial(res.special, res.toast, d)
                return@launch
            }
            res.toast?.let(::showToast)
            if (res.dialog != null) {
                openDialog(res.dialog, d.source, d.subId, d.siteKey, d.scope, d.nav, d.onRefreshList, d.copyText)
            } else if (!d.spec.keep) {
                dismiss()
            }
        }
    }

    private fun handleSpecial(special: TvBoxActionSpecial, toast: String?, d: ActiveActionDialog) {
        when (special) {
            is TvBoxActionSpecial.Keep -> {
                toast?.let(::showToast)
                if (special.msg != null) d.statusMsg = special.msg
                if (special.reset) {
                    for (f in d.spec.inputs) d.fieldValues[f.id] = ""
                }
            }
            is TvBoxActionSpecial.Copy -> {
                d.copyText(special.content)
                showToast(toast ?: "已复制到剪贴板")
                if (!d.spec.keep) dismiss()
            }
            TvBoxActionSpecial.RefreshList -> {
                toast?.let(::showToast)
                d.onRefreshList()
                if (!d.spec.keep) dismiss()
            }
            is TvBoxActionSpecial.Detail -> {
                toast?.let(::showToast)
                dismiss()
                val targetSite = special.siteKey?.takeIf { it.isNotBlank() } ?: d.siteKey
                d.nav.navigate(Route.Item(TvBoxRef(d.subId, targetSite, special.ids).routeId))
            }
            is TvBoxActionSpecial.SelfSearch -> {
                toast?.let(::showToast)
                dismiss()
                d.nav.navigate(Route.Search(special.keyword))
            }
        }
    }

    private fun dispatchResult(
        res: TvBoxActionResult?,
        fallbackTitle: String?,
        source: TvBoxSource,
        subId: String,
        siteKey: String,
        scope: CoroutineScope,
        nav: NavController,
        onRefreshList: () -> Unit,
        copyText: (String) -> Unit,
    ) {
        if (res == null) return
        when (val sp = res.special) {
            is TvBoxActionSpecial.Copy -> {
                copyText(sp.content)
                showToast(res.toast ?: "已复制到剪贴板")
                return
            }
            TvBoxActionSpecial.RefreshList -> {
                res.toast?.let(::showToast)
                onRefreshList()
                return
            }
            is TvBoxActionSpecial.Detail -> {
                res.toast?.let(::showToast)
                val targetSite = sp.siteKey?.takeIf { it.isNotBlank() } ?: siteKey
                nav.navigate(Route.Item(TvBoxRef(subId, targetSite, sp.ids).routeId))
                return
            }
            is TvBoxActionSpecial.SelfSearch -> {
                res.toast?.let(::showToast)
                nav.navigate(Route.Search(sp.keyword))
                return
            }
            is TvBoxActionSpecial.Keep -> {
                res.toast?.let(::showToast)
                sp.msg?.let(::showToast)
                return
            }
            null -> {}
        }
        res.toast?.let(::showToast)
        if (res.dialog != null) {
            val withFallback = if (res.dialog.title == null && fallbackTitle != null) {
                res.dialog.copy(title = TvBoxAction.cleanDisplayText(fallbackTitle))
            } else res.dialog
            openDialog(withFallback, source, subId, siteKey, scope, nav, onRefreshList, copyText)
        }
    }

    internal fun dismiss() {
        countdownJob?.cancel()
        pollingJob?.cancel()
        countdownJob = null
        pollingJob = null
        active = null
    }

    internal fun reset() {
        initialJob?.cancel()
        initialJob = null
        dismiss()
        pendingTitle = null
        toastMessage = null
    }

    private fun shortError(e: Throwable): String {
        val msg = e.message?.trim().orEmpty()
        return if (msg.isNotEmpty()) msg.take(60) else "操作失败"
    }
}

/* ------------------------------------------------------------------ 电视端弹窗 */

private fun tvActionFirstKey(spec: TvBoxActionDialogSpec): String = when {
    spec.type == TvBoxActionDialogType.Menu && spec.options.isNotEmpty() -> {
        val idx = spec.selectedIndex ?: 0
        "$TV_ACTION_ZONE/opt-$idx"
    }
    spec.type == TvBoxActionDialogType.Select && spec.options.isNotEmpty() -> "$TV_ACTION_ZONE/opt-0"
    spec.inputs.isNotEmpty() -> "$TV_ACTION_ZONE/field-0"
    spec.buttons != TvBoxActionButtons.CancelOnly -> "$TV_ACTION_ZONE/confirm"
    else -> "$TV_ACTION_ZONE/cancel"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxTvActionHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val d = TvBoxActionState.active
    val g = LocalGraph.current
    val tv = com.gugaart.ui.wide.LocalWideNav.current.tv
    val colors = Guga.colors

    var fromPress by remember { mutableStateOf<PressState?>(null) }
    var fromKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(d?.id) {
        if (d != null) {
            if (fromPress == null && fromKey == null) {
                fromPress = g.focus.lastFocusedPress
                fromKey = g.focus.lastFocusedKey?.takeIf { !it.startsWith("$TV_ACTION_ZONE/") }
            }
            val want = tvActionFirstKey(d.spec)
            repeat(40) {
                if (g.focus.request(want)) return@LaunchedEffect
                delay(16)
            }
        } else if (fromPress != null || fromKey != null) {
            val bp = fromPress
            val bk = fromKey
            fromPress = null
            fromKey = null
            val restored = (bp != null && runCatching { bp.focusRequester.requestFocus() }.getOrDefault(false)) ||
                (bk != null && g.focus.request(bk))
            if (!restored) {
                delay(60)
                tvRescueFocus(g, tv)
            }
        }
    }

    if (d == null) return
    val spec = d.spec
    TvModal()
    TvBack {
        if (d.editingFieldId != null) d.editingFieldId = null
        else TvBoxActionState.cancel()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.paper.copy(alpha = TvSpec.SCRIM_ALPHA))
            .testTag("tvbox-tv-action-dialog"),
        contentAlignment = Alignment.Center,
    ) {
        FocusZoneScope(TV_ACTION_ZONE) {
            Column(
                Modifier
                    .widthIn(min = 640.dp, max = 1080.dp)
                    .heightIn(max = 920.dp)
                    .background(colors.paper)
                    .border(1.dp, colors.ink.copy(alpha = 0.6f))
                    .focusZone(TV_ACTION_ZONE, ZoneRestore.Nearest, trap = true, trapActive = { TvBoxActionState.active != null })
                    .padding(44.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        spec.title ?: "操作",
                        Modifier.weight(1f),
                        style = Guga.song(40.sp, FontWeight.Black, colors.ink, letterSpacing = 0.04.em),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    d.remainingSec?.takeIf { it > 0 }?.let { sec ->
                        BasicText(
                            "剩余 $sec 秒",
                            Modifier.padding(start = 24.dp),
                            style = Guga.numeral(22.sp, colors.spot),
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))

                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    val qrText = spec.qrcode ?: spec.url?.takeIf { spec.type == TvBoxActionDialogType.WebView }
                    val showVisual = qrText != null || spec.imageUrl != null
                    val shownMsg = d.statusMsg ?: spec.msg

                    if (showVisual) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            ActionVisualBox(
                                qrText = qrText,
                                imageUrl = spec.imageUrl,
                                boxSizeDp = 320,
                            )
                            Column(Modifier.padding(start = 36.dp).weight(1f)) {
                                if (shownMsg != null) {
                                    BasicText(
                                        shownMsg,
                                        style = Guga.song(26.sp, FontWeight.SemiBold, colors.ink, lineHeight = 38.sp),
                                        maxLines = 8,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else if (qrText != null) {
                                    BasicText(
                                        "用手机扫一扫",
                                        style = Guga.song(30.sp, FontWeight.Black, colors.ink),
                                        maxLines = 2,
                                    )
                                }
                                if (spec.url != null && spec.type == TvBoxActionDialogType.WebView) {
                                    BasicText(
                                        spec.url,
                                        Modifier.padding(top = 12.dp),
                                        style = Guga.note(20.sp, colors.dim),
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    } else if (shownMsg != null) {
                        BasicText(
                            shownMsg,
                            style = Guga.song(26.sp, color = colors.ink, lineHeight = 38.sp),
                            maxLines = 10,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(20.dp))
                    }

                    if (spec.helpItems.isNotEmpty()) {
                        for ((k, v) in spec.helpItems) {
                            BasicText(k, style = Guga.song(24.sp, FontWeight.Bold, colors.spot), maxLines = 1)
                            BasicText(v, Modifier.padding(top = 6.dp, bottom = 14.dp), style = Guga.song(22.sp, color = colors.ink, lineHeight = 34.sp))
                        }
                    }

                    if (spec.inputs.isNotEmpty()) {
                        for ((idx, field) in spec.inputs.withIndex()) {
                            TvActionInputRow(
                                index = idx,
                                field = field,
                                value = d.fieldValues[field.id].orEmpty(),
                                editing = d.editingFieldId == field.id,
                                singleField = spec.inputs.size == 1,
                                onToggleEdit = { d.editingFieldId = if (d.editingFieldId == field.id) null else field.id },
                                onDoneEdit = { d.editingFieldId = null },
                                onChange = { d.fieldValues[field.id] = it },
                            )
                            if (idx < spec.inputs.lastIndex) Spacer(Modifier.height(14.dp))
                        }
                        Spacer(Modifier.height(20.dp))
                    }

                    if (spec.type == TvBoxActionDialogType.Menu && spec.options.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            val defIdx = spec.selectedIndex ?: 0
                            for ((i, opt) in spec.options.withIndex()) {
                                TvChip(
                                    opt.name,
                                    selected = i == spec.selectedIndex,
                                    onClick = { TvBoxActionState.pickOption(opt) },
                                    key = "opt-$i",
                                    default = i == defIdx,
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }

                    if (spec.type == TvBoxActionDialogType.Select && spec.options.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            for ((i, opt) in spec.options.withIndex()) {
                                val checked = d.selectedOptions.any { it.name == opt.name && it.value == opt.value }
                                TvChip(
                                    opt.name,
                                    selected = checked,
                                    onClick = { TvBoxActionState.toggleSelectOption(opt) },
                                    key = "opt-$i",
                                    default = i == 0,
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }

                // 按钮行：框里一定有能按的东西
                val showConfirm = spec.buttons != TvBoxActionButtons.CancelOnly
                val showReset = spec.buttons == TvBoxActionButtons.ConfirmCancelReset && spec.inputs.isNotEmpty()
                val showCancel = spec.buttons != TvBoxActionButtons.ConfirmOnly || !showConfirm
                val defaultOnConfirm = spec.inputs.isEmpty() && spec.options.isEmpty() && showConfirm
                val defaultOnCancel = spec.inputs.isEmpty() && spec.options.isEmpty() && !showConfirm

                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (showConfirm) {
                        TvButton(
                            if (d.busy) "正在提交" else "确定",
                            { TvBoxActionState.confirm() },
                            key = "confirm",
                            default = defaultOnConfirm,
                        )
                    }
                    if (showReset) {
                        TvButton("重置", { TvBoxActionState.resetInputs() }, key = "reset")
                    }
                    if (showCancel) {
                        TvButton("取消", { TvBoxActionState.cancel() }, key = "cancel", default = defaultOnCancel)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvActionInputRow(
    index: Int,
    field: TvBoxActionInputField,
    value: String,
    editing: Boolean,
    singleField: Boolean,
    onToggleEdit: () -> Unit,
    onDoneEdit: () -> Unit,
    onChange: (String) -> Unit,
) {
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth()) {
        if (!singleField && field.name.isNotBlank()) {
            BasicText(
                field.name,
                Modifier.padding(bottom = 8.dp),
                style = Guga.song(22.sp, FontWeight.SemiBold, colors.spot),
                maxLines = 1,
            )
        }
        TvFocusable(
            onClick = { if (!field.onlyQuickSelect) onToggleEdit() },
            modifier = Modifier
                .fillMaxWidth()
                .then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier)
                .drawBehind { if (!editing) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx()) },
            key = "field-$index",
            default = index == 0,
            label = field.name.ifBlank { field.tip ?: "输入框" },
            kind = TvFocusKind.Row,
        ) { focused ->
            val ink = if (focused && !editing) colors.onInk else colors.ink
            val shown = if (field.isPassword && !editing) "•".repeat(value.length) else value
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp)
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .testTag("tvbox-tv-action-input-$index"),
                contentAlignment = Alignment.CenterStart,
            ) {
                when {
                    editing -> TvEditText(
                        value = value,
                        onChange = onChange,
                        mask = field.isPassword,
                        keyboardType = KeyboardType.Text,
                        ime = ImeAction.Done,
                        onIme = onDoneEdit,
                    ) { onDoneEdit() }
                    value.isEmpty() -> BasicText(
                        field.tip ?: "",
                        style = Guga.song(26.sp, color = if (focused) colors.onInk.copy(alpha = 0.55f) else colors.faint),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    else -> BasicText(
                        shown,
                        style = Guga.song(28.sp, FontWeight.Bold, ink),
                        maxLines = if (field.multiLine) 4 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (field.options.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for ((oi, opt) in field.options.withIndex()) {
                    val selected = if (field.multiSelect) value.split(',').any { it.trim() == opt.value } else value == opt.value
                    TvChip(
                        opt.name,
                        selected = selected,
                        onClick = {
                            if (field.multiSelect) {
                                val list = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
                                if (opt.value in list) list.remove(opt.value) else list.add(opt.value)
                                onChange(list.joinToString(","))
                            } else {
                                onChange(opt.value)
                            }
                        },
                        key = "f-$index-opt-$oi",
                    )
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 手机端弹窗 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxPhoneActionHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val d = TvBoxActionState.active ?: return
    val spec = d.spec
    val colors = Guga.colors
    val dimens = Guga.dimens
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .pressable(rememberPressState(), label = "取消") { TvBoxActionState.cancel() }
            .testTag("tvbox-phone-action-dialog"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .background(colors.paper)
                .pressable(rememberPressState(), label = null) {}
                .padding(horizontal = dimens.margin, vertical = 22.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    spec.title ?: "操作",
                    Modifier.weight(1f),
                    style = Guga.song(20.sp, FontWeight.Black, colors.ink),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                d.remainingSec?.takeIf { it > 0 }?.let { sec ->
                    BasicText(
                        "剩余 $sec 秒",
                        Modifier.padding(end = 10.dp),
                        style = Guga.numeral(12.sp, colors.spot),
                        maxLines = 1,
                    )
                }
                Chip("取消", false, { TvBoxActionState.cancel() })
            }
            Spacer(Modifier.height(14.dp))

            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                val qrText = spec.qrcode ?: spec.url?.takeIf { spec.type == TvBoxActionDialogType.WebView }
                if (qrText != null || spec.imageUrl != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ActionVisualBox(qrText = qrText, imageUrl = spec.imageUrl, boxSizeDp = 220)
                    }
                    Spacer(Modifier.height(12.dp))
                }
                val shownMsg = d.statusMsg ?: spec.msg
                if (shownMsg != null) {
                    BasicText(
                        shownMsg,
                        style = Guga.song(14.sp, color = colors.ink, lineHeight = 21.sp),
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                if (spec.url != null && spec.type == TvBoxActionDialogType.WebView) {
                    BasicText(spec.url, style = Guga.note(12.sp, colors.dim), maxLines = 3)
                    Spacer(Modifier.height(12.dp))
                }
                for ((k, v) in spec.helpItems) {
                    BasicText(k, style = Guga.song(14.sp, FontWeight.Bold, colors.spot))
                    BasicText(v, Modifier.padding(top = 4.dp, bottom = 10.dp), style = Guga.song(13.sp, color = colors.ink))
                }
                for ((idx, field) in spec.inputs.withIndex()) {
                    PaperField(
                        label = field.name.ifBlank { spec.title ?: "输入" },
                        value = d.fieldValues[field.id].orEmpty(),
                        onChange = { d.fieldValues[field.id] = it },
                        placeholder = field.tip.orEmpty(),
                        password = field.isPassword,
                        enabled = !field.onlyQuickSelect && !d.busy,
                        ime = if (idx == spec.inputs.lastIndex) ImeAction.Done else ImeAction.Next,
                        onIme = if (idx == spec.inputs.lastIndex) ({ TvBoxActionState.confirm() }) else null,
                        tag = "tvbox-phone-action-input-$idx",
                    )
                    if (field.options.isNotEmpty()) {
                        FlowRow(
                            Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            for (opt in field.options) {
                                val cur = d.fieldValues[field.id].orEmpty()
                                val sel = if (field.multiSelect) cur.split(',').any { it.trim() == opt.value } else cur == opt.value
                                Chip(opt.name, sel, {
                                    if (field.multiSelect) {
                                        val list = cur.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
                                        if (opt.value in list) list.remove(opt.value) else list.add(opt.value)
                                        d.fieldValues[field.id] = list.joinToString(",")
                                    } else {
                                        d.fieldValues[field.id] = opt.value
                                    }
                                })
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (spec.type == TvBoxActionDialogType.Menu && spec.options.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((i, opt) in spec.options.withIndex()) {
                            Chip(opt.name, i == spec.selectedIndex, { TvBoxActionState.pickOption(opt) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (spec.type == TvBoxActionDialogType.Select && spec.options.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (opt in spec.options) {
                            val checked = d.selectedOptions.any { it.name == opt.name && it.value == opt.value }
                            Chip(opt.name, checked, { TvBoxActionState.toggleSelectOption(opt) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            val showConfirm = spec.buttons != TvBoxActionButtons.CancelOnly
            if (showConfirm) {
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    if (d.busy) "正在提交" else "确定",
                    { TvBoxActionState.confirm() },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ 桌面端弹窗 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxDesktopActionHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val d = TvBoxActionState.active ?: return
    val spec = d.spec
    val colors = Guga.colors
    DisposableEffect(d.id) {
        val prev = DesktopKeys.onEscape
        DesktopKeys.onEscape = {
            TvBoxActionState.cancel()
            true
        }
        onDispose { DesktopKeys.onEscape = prev }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) { detectTapGestures { TvBoxActionState.cancel() } }
            .testTag("tvbox-desktop-action-dialog"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(min = 420.dp, max = 640.dp)
                .background(colors.paper)
                .border(1.dp, colors.ink.copy(alpha = 0.7f))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(Guga.rem(3.2f)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    spec.title ?: "操作",
                    Modifier.weight(1f),
                    style = Guga.song(rsp(2.4f), FontWeight.Black, letterSpacing = 0.06.em),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                d.remainingSec?.takeIf { it > 0 }?.let { sec ->
                    BasicText("剩余 $sec 秒", Modifier.padding(end = Guga.rem(1.5f)), style = Guga.note(rsp(1.2f), colors.spot))
                }
                DeskChip("取消", { TvBoxActionState.cancel() }, tag = "tvbox-action-cancel")
            }
            Spacer(Modifier.height(Guga.rem(2f)))
            val qrText = spec.qrcode ?: spec.url?.takeIf { spec.type == TvBoxActionDialogType.WebView }
            if (qrText != null || spec.imageUrl != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ActionVisualBox(qrText = qrText, imageUrl = spec.imageUrl, boxSizeDp = 220)
                    val m = d.statusMsg ?: spec.msg
                    if (m != null) {
                        BasicText(m, Modifier.padding(start = Guga.rem(2.4f)).weight(1f), style = Guga.song(rsp(1.5f), color = colors.ink))
                    }
                }
                Spacer(Modifier.height(Guga.rem(1.8f)))
            } else {
                val m = d.statusMsg ?: spec.msg
                if (m != null) {
                    BasicText(m, style = Guga.song(rsp(1.5f), color = colors.ink))
                    Spacer(Modifier.height(Guga.rem(1.6f)))
                }
            }
            for ((idx, field) in spec.inputs.withIndex()) {
                if (spec.inputs.size > 1 && field.name.isNotBlank()) {
                    BasicText(field.name, Modifier.padding(bottom = 4.dp), style = Guga.note(rsp(1.2f), colors.spot))
                }
                val v = d.fieldValues[field.id].orEmpty()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.ink.copy(alpha = 0.5f))
                        .padding(horizontal = Guga.rem(1.2f), vertical = Guga.rem(1f)),
                ) {
                    if (v.isEmpty() && !field.tip.isNullOrBlank()) {
                        BasicText(field.tip, style = Guga.song(rsp(1.4f), color = colors.faint), maxLines = 1)
                    }
                    BasicTextField(
                        v,
                        { d.fieldValues[field.id] = it },
                        Modifier
                            .fillMaxWidth()
                            .onFocusChanged { DesktopKeys.typing = it.isFocused }
                            .typingTarget()
                            .onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                                    TvBoxActionState.confirm()
                                    true
                                } else false
                            }
                            .testTag("tvbox-desktop-action-input-$idx"),
                        textStyle = Guga.song(rsp(1.4f)),
                        singleLine = !field.multiLine,
                        cursorBrush = SolidColor(colors.spot),
                    )
                }
                Spacer(Modifier.height(Guga.rem(1.2f)))
            }
            if (spec.type == TvBoxActionDialogType.Menu && spec.options.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    for (opt in spec.options) DeskChip(opt.name, { TvBoxActionState.pickOption(opt) })
                }
                Spacer(Modifier.height(Guga.rem(1.4f)))
            }
            if (spec.buttons != TvBoxActionButtons.CancelOnly) {
                Row(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    DeskChip(if (d.busy) "正在提交" else "确定", { TvBoxActionState.confirm() }, solid = true, tag = "tvbox-action-confirm")
                    if (spec.buttons == TvBoxActionButtons.ConfirmCancelReset && spec.inputs.isNotEmpty()) {
                        DeskChip("重置", { TvBoxActionState.resetInputs() }, tag = "tvbox-action-reset")
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 通用二维码 / 图片与短提示 */

@Composable
private fun ActionVisualBox(
    qrText: String?,
    imageUrl: String?,
    boxSizeDp: Int,
) {
    val colors = Guga.colors
    val pad = (boxSizeDp * 0.05f).toInt().coerceAtLeast(8)
    val innerDp = (boxSizeDp - pad * 2).dp
    Box(
        Modifier
            .size(boxSizeDp.dp)
            .background(Color.White)
            .border(1.dp, colors.ink.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        when {
            qrText != null -> QrImage(qrText, Modifier.size(innerDp))
            imageUrl != null && imageUrl.startsWith("data:image/", ignoreCase = true) && imageUrl.contains(";base64,", ignoreCase = true) -> {
                val bmp: ImageBitmap? = remember(imageUrl) {
                    val b64 = imageUrl.substringAfter(";base64,").trim()
                    decodeBase64Lenient(b64)?.let { runCatching { decodeImage(it) }.getOrNull() }
                }
                if (bmp != null) {
                    Image(bmp, contentDescription = null, modifier = Modifier.size(innerDp), contentScale = ContentScale.Fit)
                } else {
                    BasicText("图片读不出来", style = Guga.note(16.sp, Color(0xFF555555)))
                }
            }
            imageUrl != null -> {
                val bmp = rememberImage(imageUrl, keepPrevious = true)
                if (bmp != null) {
                    Image(bmp, contentDescription = null, modifier = Modifier.size(innerDp), contentScale = ContentScale.Fit)
                } else {
                    BasicText("正在取图片", style = Guga.note(16.sp, Color(0xFF555555)))
                }
            }
        }
    }
}

/** 动作结果的短提示条（几秒自动消失），以及正在请求初始动作时的提示。 */
@Composable
fun TvBoxActionToastHost(modifier: Modifier = Modifier, tv: Boolean = false) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val colors = Guga.colors
    val toast = TvBoxActionState.toastMessage
    val pending = TvBoxActionState.pendingTitle
    LaunchedEffect(TvBoxActionState.toastTick, toast) {
        if (toast != null) {
            delay(3_500L)
            TvBoxActionState.clearToast()
        }
    }
    val text = toast ?: pending?.let { "正在打开 · $it" }
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        val shown = text.orEmpty()
        if (tv) {
            Row(
                Modifier
                    .background(colors.ink)
                    .drawBehind { drawRect(colors.seal, size = Size(8.dp.toPx(), size.height)) }
                    .padding(start = 40.dp, end = 36.dp, top = 16.dp, bottom = 16.dp)
                    .testTag("tvbox-action-toast"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    shown,
                    style = Guga.song(26.sp, FontWeight.Bold, colors.onInk, letterSpacing = 0.04.em),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Row(
                Modifier
                    .background(colors.ink)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("tvbox-action-toast"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    shown,
                    style = Guga.song(14.sp, FontWeight.Bold, colors.onInk),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
