package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gugugaga.app.login.formatHeaderLines
import com.gugugaga.app.login.parseHeaderLines
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.libraryIconKind
import com.gugugaga.app.session.ServerPatch
import com.gugugaga.app.session.SignInInput
import com.gugugaga.app.session.TestExtras
import com.gugugaga.app.session.describeLoginError
import com.gugugaga.app.session.isUnreachable
import com.gugugaga.core.AddressParts
import com.gugugaga.core.EMPTY_PARTS
import com.gugugaga.core.EmbyException
import com.gugugaga.core.LineValue
import com.gugugaga.core.StoredLine
import com.gugugaga.core.StoredServer
import com.gugugaga.core.addressFromBaseUrl
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.assembleUrl
import com.gugugaga.core.canConnect
import com.gugugaga.core.connectBlocker
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.isValidAddress
import com.gugugaga.core.sameParts
import com.gugugaga.core.usableLines
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.BottomSheet
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.CircleVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.IconButtonVariant
import com.gugugaga.ds.components.LargeTitleHeader
import com.gugugaga.ds.components.SettingsGroup
import com.gugugaga.ds.components.SettingsRow
import com.gugugaga.ds.components.SettingsSection
import com.gugugaga.ds.components.SettingsTrailing
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch


enum class ServerKind(val id: String, val displayName: String, val description: String, val enabled: Boolean) {
    Emby("emby", "Emby", "个人影音服务器：媒体库、多账号、直连与转码", true),
    Jellyfin("jellyfin", "Jellyfin", "开源影音服务器，接口与 Emby 相近", false),
    Plex("plex", "Plex", "影音与直播聚合服务器", false),
}

const val SERVER_KIND_SOON = "即将支持"


val LocalAutoOpenAddServer = androidx.compose.runtime.staticCompositionLocalOf { false }


@Composable
fun rememberSavedServers(): com.gugugaga.app.session.SavedServers? {
    val g = LocalGraph.current
    val revision by g.session.revision.collectAsState()
    val saved by produceState<com.gugugaga.app.session.SavedServers?>(null, revision) { value = g.session.saved() }
    return saved
}

private var lineSeq = 0
private fun newLine(protocol: com.gugugaga.core.Protocol) = LineValue("line-${++lineSeq}", AddressParts(protocol = protocol), "")








@Composable
fun AddServerFlow(open: Boolean, onClose: () -> Unit) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val startAtForm = LocalAutoOpenAddServer.current
    var step by remember { mutableStateOf(if (startAtForm) "form" else "type") }
    LaunchedEffect(open) { if (open && !startAtForm) step = "type" }
    Dialog(open = open && step == "type", onDismiss = onClose, title = "选择服务器类型", narrow = true) {
        for (k in ServerKind.entries) {
            val press = rememberPressState(PressKind.Button)
            val shape = RoundedCornerShape(d.radiusMd)
            Row(
                Modifier.fillMaxWidth().focusRing(press, shape).pressGraphics(press).clip(shape)
                    .pressable(press, enabled = k.enabled, label = k.displayName) { step = "form" }
                    .alpha(if (k.enabled) 1f else 0.55f)
                    .padding(vertical = d.space3, horizontal = d.space2).testTag("kind-${k.id}"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3),
            ) {
                Box(Modifier.size(d.r(2.5f)).background(c.fill2, RoundedCornerShape(d.radiusSm)), contentAlignment = Alignment.Center) { Icon(GuguIcon.Server, c.onGlassDim, d.r(1.3f)) }
                Column(Modifier.weight(1f)) {
                    Text(k.displayName, weight = FontWeight.Bold)
                    Text(k.description, style = GuguTheme.type.caption, color = c.onGlassDim, maxLines = 2)
                }
                if (!k.enabled) Badge(SERVER_KIND_SOON, tone = BadgeTone.Neutral, small = true)
            }
        }
    }
    AddServerForm(open && step == "form", onClose)
}

@Composable
private fun AddServerForm(open: Boolean, onClose: () -> Unit) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val scope = rememberCoroutineScope()
    var gen by remember { mutableIntStateOf(0) }
    LaunchedEffect(open) { if (open) gen++ }

    var address by remember(gen) { mutableStateOf(EMPTY_PARTS) }
    var remark by remember(gen) { mutableStateOf("") }
    var username by remember(gen) { mutableStateOf("") }
    var password by remember(gen) { mutableStateOf("") }
    var showPw by remember(gen) { mutableStateOf(false) }
    val lines = remember(gen) { mutableStateListOf<LineValue>() }
    var showErrors by remember(gen) { mutableStateOf(false) }
    var busy by remember(gen) { mutableStateOf(false) }
    var error by remember(gen) { mutableStateOf<String?>(null) }
    val probe = rememberProbeRunner()
    val hostFocus = remember { FocusRequester() }
    val userFocus = remember { FocusRequester() }
    val passFocus = remember { FocusRequester() }
    LaunchedEffect(gen) { probe.reset() }


    val preset = g.deps.presetServer
    val presetFirstOpen = preset != null && gen == 1
    LaunchedEffect(open, gen) {
        if (!open) return@LaunchedEffect
        if (presetFirstOpen) {
            address = addressFromBaseUrl(preset.server)
            username = preset.username
            runCatching { passFocus.requestFocus() }
        }
    }
    LaunchedEffect(open, gen) { if (open && !presetFirstOpen) { kotlinx.coroutines.delay(450); runCatching { hostFocus.requestFocus() } } }

    val ready = canConnect(address, username)
    val valid = usableLines(address, lines.toList())

    fun submit() {
        if (busy) return
        val blocker = connectBlocker(address, username)
        if (blocker != null) { showErrors = true; error = blocker; return }
        scope.launch {
            busy = true
            error = null
            try {
                g.session.signIn(
                    SignInInput(
                        server = assembleUrl(address), username = username.trim(), password = password,
                        remark = remark.trim().ifEmpty { null }, lines = valid.map { StoredLine(it.address, it.remark.trim()) },
                    ),
                )
                g.toasts.show("已添加服务器", assembleUrl(address), ToastTone.Success, durationMs = 2500)
                onClose()
                g.nav.navigate(Route.Home)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val text = describeLoginError(e)
                error = if (isUnreachable(e)) "$text。请检查地址、端口，以及设备是否与服务器在同一网络。" else text
                if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) {
                    password = ""
                    runCatching { passFocus.requestFocus() }
                }
            } finally {
                busy = false
            }
        }
    }

    BottomSheet(
        open = open, onDismiss = { if (!busy) onClose() }, title = "添加 Emby", icon = GuguIcon.Server,
        actionLabel = "连接", onAction = { submit() }, actionEnabled = ready, actionLoading = busy,
    ) {
        Column(Modifier.testTag("add-server-sheet"), verticalArrangement = Arrangement.spacedBy(d.space4)) {
            FieldCard("地址") {
                ServerAddressFields(
                    value = address, onChange = { address = it; error = null; probe.reset() },
                    remark = remark, onRemarkChange = { remark = it },
                    onCredentialsStripped = { name -> if (!name.isNullOrEmpty() && username.isEmpty()) username = name },
                    showErrors = showErrors, onSubmit = { runCatching { userFocus.requestFocus() } }, hostFocus = hostFocus, idPrefix = "asf",
                    hostTrailing = { ProbeChip(probe.state, enabled = address.host.isNotBlank(), onClick = { probe.run(assembleUrl(address)) }, modifier = Modifier.testTag("asf-probe")) },
                )
                ProbeStatus(probe.state)
            }
            FieldCard("登录凭证") {
                AppField(username, { username = it; error = null }, "用户名", leading = GuguIcon.User, imeAction = ImeAction.Next, onImeAction = { runCatching { passFocus.requestFocus() } }, focusRequester = userFocus, testTag = "asf-username")
                AppField(
                    password, { password = it; error = null }, "密码（没有密码可留空）", password = !showPw, imeAction = ImeAction.Go, onImeAction = { submit() },
                    focusRequester = passFocus, testTag = "asf-password",

                    trailing = { IconButton(if (showPw) GuguIcon.EyeOff else GuguIcon.Eye, if (showPw) "隐藏密码" else "显示密码", { showPw = !showPw }, variant = IconButtonVariant.Ghost, size = ButtonSize.Sm) },
                )
            }
            FieldCard("备用线路", description = "同一台服务器的其他入口（内网 / 外网 / 中转）。主地址连不上时，会按顺序自动尝试。") {
                LinesEditor(lines, address.protocol, showErrors)
            }
            if (error != null) Text(error!!, color = c.danger, modifier = Modifier.testTag("asf-error"))
        }
    }
}


@Composable
private fun LinesEditor(lines: androidx.compose.runtime.snapshots.SnapshotStateList<LineValue>, protocol: com.gugugaga.core.Protocol, showErrors: Boolean) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(d.space3)) {
        lines.forEachIndexed { i, l ->
            Column(verticalArrangement = Arrangement.spacedBy(d.space2)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("备用线路 ${i + 1}", weight = FontWeight.SemiBold)
                    IconButton(GuguIcon.Trash, "移除备用线路 ${i + 1}", { lines.removeAt(i) }, size = ButtonSize.Sm)
                }
                ServerAddressFields(
                    value = l.address, onChange = { a -> lines[i] = l.copy(address = a) },
                    remark = l.remark, onRemarkChange = { r -> lines[i] = l.copy(remark = r) }, showErrors = showErrors, idPrefix = l.id,
                )
            }
        }
        GlassButton("添加备用线路", { lines.add(newLine(protocol)) }, variant = ButtonVariant.Secondary, icon = GuguIcon.Plus, modifier = Modifier.testTag("add-line"))
    }
}





@Composable
fun ServerEditDialog(server: StoredServer?, onClose: () -> Unit) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf(EMPTY_PARTS) }
    var initial by remember { mutableStateOf(EMPTY_PARTS) }
    var remark by remember { mutableStateOf("") }
    var ua by remember { mutableStateOf("") }
    var headersText by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf<LineValue>() }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val session by g.session.session.collectAsState()

    LaunchedEffect(server?.id) {
        val s = server ?: return@LaunchedEffect

        val parts = addressFromBaseUrl(s.address.baseUrl)
        address = parts; initial = parts
        remark = s.remark ?: ""; ua = s.userAgent ?: ""; headersText = formatHeaderLines(s.headers)
        lines.clear()
        g.session.lines.load(s.id).forEach { lines.add(LineValue("edit-line-${++lineSeq}", it.address, it.remark)) }
        error = null
    }
    val parsed = parseHeaderLines(headersText)
    val valid = isValidAddress(address)

    Dialog(
        open = server != null, onDismiss = { if (!saving) onClose() }, title = "服务器设置",
        description = server?.let { "${it.name} · ${apiBaseOf(it.address)}" }, wide = false,
        footer = {
            GlassButton("取消", onClose, variant = ButtonVariant.Secondary, enabled = !saving)
            GlassButton("保存", {
                val s = server ?: return@GlassButton
                if (parsed.errors.isNotEmpty() || !valid) return@GlassButton
                scope.launch {
                    saving = true
                    error = null
                    try {
                        val changed = !sameParts(address, initial)

                        val probe = if (changed) g.session.testServer(assembleUrl(address), TestExtras(ua.trim().ifEmpty { null }, parsed.headers.takeIf { it.isNotEmpty() })) else null
                        g.session.updateServer(s.id, ServerPatch(address = probe?.address, remark = remark, userAgent = ua, headers = parsed.headers, lines = usableLines(address, lines.toList()).map { StoredLine(it.address, it.remark.trim()) }))
                        g.toasts.show("已保存", if (session?.serverId == s.id) "更改将在下次登录或切换账号时生效" else null, ToastTone.Success)
                        onClose()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = describeEmbyError(e)
                    } finally {
                        saving = false
                    }
                }
            }, variant = ButtonVariant.Prominent, loading = saving, enabled = parsed.errors.isEmpty() && valid, modifier = Modifier.testTag("edit-save"))
        },
    ) {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).testTag("server-edit"), verticalArrangement = Arrangement.spacedBy(d.space4)) {
            FieldCard("地址") {
                ServerAddressFields(address, { address = it; error = null }, remark = remark, onRemarkChange = { remark = it }, showErrors = true, idPrefix = "edit")
            }
            FieldCard("备用线路", description = "主地址连不上时，按顺序自动尝试这些入口。") { LinesEditor(lines, address.protocol, true) }
            FieldCard("高级") { ServerAdvancedFields(ua, { ua = it }, headersText, { headersText = it }, parsed.errors) }
            if (error != null) Text(error!!, color = c.danger)
        }
    }
}
