package com.gugugaga.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.login.Probe
import com.gugugaga.app.login.ProbeVisual
import com.gugugaga.app.login.formatRelativeTime
import com.gugugaga.app.login.probeChipLabel
import com.gugugaga.app.login.probeVerdict
import com.gugugaga.app.session.SessionManager
import com.gugugaga.app.session.TestExtras
import com.gugugaga.core.AddressParts
import com.gugugaga.core.Protocol
import com.gugugaga.core.ServerProbeResult
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.applyHostInput
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.defaultPortFor
import com.gugugaga.core.previewUrl
import com.gugugaga.core.sanitizePort
import com.gugugaga.core.validateAddress
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.BadgeVariant
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.SegmentedControl
import com.gugugaga.ds.components.Spinner
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.floatFieldGeometry
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch


@Composable
fun FieldCard(title: String, modifier: Modifier = Modifier, description: String? = null, content: @Composable () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val shape = RoundedCornerShape(d.radiusLg)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.fill1, shape).border(1.dp, c.border, shape).padding(d.space4),
        verticalArrangement = Arrangement.spacedBy(d.space3),
    ) {
        Text(title, style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.Bold)
        if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textFaint)
        content()
    }
}











@Composable
fun ServerAddressFields(
    value: AddressParts,
    onChange: (AddressParts) -> Unit,
    modifier: Modifier = Modifier,
    remark: String? = null,
    onRemarkChange: ((String) -> Unit)? = null,
    onCredentialsStripped: ((String?) -> Unit)? = null,
    showErrors: Boolean = false,
    onSubmit: (() -> Unit)? = null,
    compact: Boolean = false,
    hostTrailing: (@Composable () -> Unit)? = null,
    hostFocus: FocusRequester? = null,
    idPrefix: String = "addr",
    hidePreview: Boolean = false,
    large: Boolean = false,

    hostPlaceholder: String = "192.168.1.10 或域名",
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val scope = rememberCoroutineScope()
    var touched by remember { mutableStateOf(emptySet<String>()) }
    var moreOpen by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    val portFocus = remember { FocusRequester() }
    val errors = validateAddress(value)
    fun shown(k: String, msg: String?) = if (showErrors || k in touched) msg else null
    fun touch(k: String) { if (k !in touched) touched = touched + k }

    val showMore = !compact || moreOpen || value.path.isNotEmpty() || !remark.isNullOrEmpty()
    val portWidth = d.r(if (large) 8.5f else 7.5f)
    val showMoreLink = compact && !showMore

    fun onHostInput(text: String) {
        val r = applyHostInput(value, text)
        onChange(r.parts)
        if (r.strippedCredentials) {
            notice = "已移除地址中的账号信息，不会保存在地址里。"
            onCredentialsStripped?.invoke(r.username)
        }
        if (r.focusPort) scope.launch { runCatching { portFocus.requestFocus() } }
    }
    BoxWithConstraints(modifier) {




        val narrow = maxWidth < ADDRESS_ONE_ROW_FROM && (d.isPhone || maxWidth < ADDRESS_STACK_ANY_BELOW)

        val wellH = floatFieldGeometry(d.rem, large).h
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(d.space3)) {
            SegmentedControl(
                options = listOf(Option(Protocol.Http, "HTTP"), Option(Protocol.Https, "HTTPS")),
                selected = value.protocol,
                onSelect = { onChange(value.copy(protocol = it)) },
                block = true,
                modifier = Modifier.testTag("$idPrefix-protocol"),
            )
            if (narrow) {

                AddressHostField(
                    placeholder = hostPlaceholder,
                    value = value.host, onInput = ::onHostInput,
                    error = shown("host", errors.host), trailing = hostTrailing, focus = hostFocus, onSubmit = onSubmit,
                    onBlur = { touch("host") }, large = large, testTag = "$idPrefix-host", modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.Top) {
                    AddressPortField(
                        value = value.port, onChange = { onChange(value.copy(port = sanitizePort(it))) },
                        placeholder = defaultPortFor(value.protocol, value.host), error = shown("port", errors.port),
                        large = large, focus = portFocus, onSubmit = onSubmit, onBlur = { touch("port") },
                        testTag = "$idPrefix-port", modifier = Modifier.width(portWidth),
                    )
                    if (showMoreLink) {
                        Spacer(Modifier.weight(1f))


                        Box(Modifier.height(wellH), contentAlignment = Alignment.Center) {
                            LinkChip("路径与备注（可选）", Modifier.testTag("$idPrefix-more")) { moreOpen = true }
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.Top) {
                    AddressHostField(
                        placeholder = hostPlaceholder,
                        value = value.host, onInput = ::onHostInput,
                        error = shown("host", errors.host), trailing = hostTrailing, focus = hostFocus, onSubmit = onSubmit,
                        onBlur = { touch("host") }, large = large, testTag = "$idPrefix-host", modifier = Modifier.weight(1f),
                    )
                    AddressPortField(
                        value = value.port, onChange = { onChange(value.copy(port = sanitizePort(it))) },
                        placeholder = defaultPortFor(value.protocol, value.host), error = shown("port", errors.port),
                        large = large, focus = portFocus, onSubmit = onSubmit, onBlur = { touch("port") },
                        testTag = "$idPrefix-port", modifier = Modifier.width(portWidth),
                    )
                }
                if (showMoreLink) {
                    LinkChip("路径与备注（可选）", Modifier.testTag("$idPrefix-more")) { moreOpen = true }
                }
            }
            if (showMore) {
                Row(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.Top) {
                    AppField(
                        value = value.path,
                        onValueChange = { t -> onChange(value.copy(path = if (t.trim().isNotEmpty()) (if (t.startsWith("/")) t else "/$t") else "")) },
                        label = "路径（可选）", alwaysFloat = true, placeholder = "例如 /emby", error = shown("path", errors.path),
                        large = large, onImeAction = onSubmit, onBlur = { touch("path") }, testTag = "$idPrefix-path", modifier = Modifier.weight(1f),
                    )
                    if (onRemarkChange != null) {
                        AppField(
                            value = remark ?: "", onValueChange = onRemarkChange, label = "备注（可选）", large = large, maxLength = 40,
                            onImeAction = onSubmit, testTag = "$idPrefix-remark", modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (!hidePreview) {
                Row(Modifier.padding(horizontal = d.space2).testTag("$idPrefix-preview"), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.CenterVertically) {
                    Text("完整地址", style = GuguTheme.type.caption, color = c.textFaint, maxLines = 1)
                    Text(previewUrl(value), style = GuguTheme.type.caption.copy(fontFamily = FontFamily.Monospace), color = c.textDim, maxLines = 1)
                }
            }
            if (notice != null) Text(notice!!, style = GuguTheme.type.caption, color = c.textDim, modifier = Modifier.padding(horizontal = d.space2).testTag("$idPrefix-notice"))
        }
    }
}





val ADDRESS_ONE_ROW_FROM: Dp = 560.dp






val ADDRESS_STACK_ANY_BELOW: Dp = 340.dp


@Composable
private fun AddressHostField(
    value: String,
    onInput: (String) -> Unit,
    error: String?,
    trailing: (@Composable () -> Unit)?,
    focus: FocusRequester?,
    onSubmit: (() -> Unit)?,
    onBlur: () -> Unit,
    large: Boolean,
    testTag: String,
    modifier: Modifier,
    placeholder: String = "192.168.1.10 或域名",
) {
    AppField(
        value = value, onValueChange = onInput,

        label = "主机地址", placeholder = placeholder, leading = GuguIcon.Server, trailing = trailing,
        error = error, keyboardType = KeyboardType.Uri, large = large, focusRequester = focus,
        onImeAction = onSubmit, onBlur = onBlur, testTag = testTag, modifier = modifier,
    )
}


@Composable
private fun AddressPortField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    error: String?,
    large: Boolean,
    focus: FocusRequester?,
    onSubmit: (() -> Unit)?,
    onBlur: () -> Unit,
    testTag: String,
    modifier: Modifier,
) {
    AppField(
        value = value, onValueChange = onChange,
        label = "端口", alwaysFloat = true, placeholder = placeholder, error = error,
        keyboardType = KeyboardType.Number, maxLength = 5, large = large, focusRequester = focus,
        onImeAction = onSubmit, onBlur = onBlur, testTag = testTag, modifier = modifier,
    )
}





@Composable
fun LinkChip(text: String, modifier: Modifier = Modifier, icon: GuguIcon? = null, trailing: String? = null, expanded: Boolean? = null, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier.heightIn(min = if (d.isPhone) d.minTouch else d.ctlHSm)
            .focusRing(press, shape).glass(MaterialName.Clear, 999.dp, press)
            .pressable(press, label = text, onClick = onClick)
            .padding(horizontal = d.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.space2),
    ) {
        if (icon != null) Icon(icon, c.textDim, d.r(1.1f), Modifier.graphicsLayer { rotationZ = if (expanded == true) 180f else 0f })
        Text(text, style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.SemiBold, maxLines = 1)
        if (trailing != null) Text(trailing, style = GuguTheme.type.caption, color = c.textFaint, maxLines = 1)
    }
}


@Stable
class ProbeRunner(private val scope: CoroutineScope, private val test: suspend (String, TestExtras?) -> ServerProbeResult) {
    var state by mutableStateOf<Probe>(Probe.Idle)
        private set
    private var seq = 0


    suspend fun runNow(input: String, extras: TestExtras? = null): ServerProbeResult? {
        val typed = input.trim()
        if (typed.isEmpty()) {
            seq++
            state = Probe.Idle
            return null
        }
        val mine = ++seq
        state = Probe.Testing
        return try {
            val r = test(typed, extras)
            if (mine == seq) state = Probe.Ok(typed, r)
            r
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (mine == seq) state = Probe.Failed(typed, e)
            null
        }
    }

    fun run(input: String, extras: TestExtras? = null): Job = scope.launch { runNow(input, extras) }

    fun reset() {
        seq++
        state = Probe.Idle
    }
}

@Composable
fun rememberProbeRunner(): ProbeRunner {
    val g = LocalGraph.current
    val scope = rememberCoroutineScope()
    return remember(g, scope) { ProbeRunner(scope) { input, extras -> g.session.testServer(input, extras) } }
}


@Composable
fun ProbeChip(probe: Probe, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val visual = probe.visual
    val pop = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(visual) {
        pop.snapTo(0.4f)
        pop.animateTo(1f, tween(460, easing = com.gugugaga.ds.physics.PressConfig.EaseLiquid))
    }
    LaunchedEffect(visual) {
        if (visual == ProbeVisual.Error) shake.animateTo(0f, keyframes { durationMillis = 460; 0f at 0; -4f at 140; 4f at 250; -2f at 370; 0f at 460 })
    }
    val label = probeChipLabel(visual)
    val tint = when (visual) {
        ProbeVisual.Ok -> c.success
        ProbeVisual.Error -> c.dangerFill
        ProbeVisual.Testing -> c.text
        ProbeVisual.Idle -> c.textDim
    }
    val on = enabled && visual != ProbeVisual.Testing
    Box(
        modifier.size(d.r(2.5f)).focusRing(press, CircleShape).pressGraphics(press).clip(CircleShape)
            .pressable(press, enabled = on, label = label, onClick = onClick)
            .graphicsLayer { alpha = if (on || visual == ProbeVisual.Testing) 1f else 0.4f },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f); translationX = shake.value * density }) {
            when (visual) {
                ProbeVisual.Testing -> Spinner(d.r(1.15f), tint)
                ProbeVisual.Ok -> Icon(GuguIcon.Check, tint, d.r(1.3f), strokeWidth = 2.4f)
                ProbeVisual.Error -> Icon(GuguIcon.TriangleAlert, tint, d.r(1.3f))
                ProbeVisual.Idle -> Icon(GuguIcon.Plug, tint, d.r(1.3f))
            }
        }
    }
}






@Composable
fun ProbeStatus(probe: Probe, modifier: Modifier = Modifier) {
    if (probe is Probe.Idle) return
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val verdict = probeVerdict(probe)
    Row(
        modifier.fillMaxWidth().padding(horizontal = d.space2).testTag("probe-status"),
        horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (verdict == null) {
            Spinner(d.r(1f), c.textDim)
            Text("正在检测…", style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
        } else {
            val tint = if (verdict.ok) c.success else c.danger
            Icon(if (verdict.ok) GuguIcon.CircleCheck else GuguIcon.CircleX, tint, d.r(1.1f))
            Text(verdict.text, Modifier.testTag("probe-verdict"), style = GuguTheme.type.caption, color = tint, weight = FontWeight.SemiBold, maxLines = 2)
        }
    }
}


@Composable
fun ServerAdvancedFields(userAgent: String, onUserAgent: (String) -> Unit, headersText: String, onHeaders: (String) -> Unit, headerErrors: List<String> = emptyList(), modifier: Modifier = Modifier) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Column(modifier, verticalArrangement = Arrangement.spacedBy(d.space3)) {
        AppField(userAgent, onUserAgent, "自定义 User-Agent", placeholder = "留空使用默认", hint = "部分反向代理 / 网盘 302 链接会按 UA 放行。", testTag = "adv-ua")
        Text("自定义请求头", style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.SemiBold)
        val shape = RoundedCornerShape(d.radiusLg)
        BasicTextField(
            value = headersText, onValueChange = onHeaders,
            textStyle = GuguTheme.type.body.copy(color = c.text, fontFamily = FontFamily.Monospace),
            cursorBrush = SolidColor(c.text),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth().heightIn(min = d.r(5.5f)).clip(shape).background(c.fill1, shape)
                .border(if (headerErrors.isEmpty()) 1.dp else 1.5.dp, if (headerErrors.isEmpty()) c.border else c.dangerFill, shape)
                .typingFocus().padding(d.space3).testTag("adv-headers").semantics { contentDescription = "自定义请求头" },
            decorationBox = { inner ->
                Box {
                    if (headersText.isEmpty()) Text("每行一个，例如：\nX-Forwarded-Host: emby.example.com", color = c.textFaint, style = GuguTheme.type.caption.copy(fontFamily = FontFamily.Monospace))
                    inner()
                }
            },
        )
        for (e in headerErrors) Text(e, style = GuguTheme.type.caption, color = c.danger)
    }
}





@Composable
fun SavedAccountsList(
    servers: List<StoredServer>,
    active: com.gugugaga.core.ActiveSelection?,
    busyKey: String?,
    onPick: (StoredServer, StoredAccount) -> Unit,
    onForgetAccount: suspend (StoredServer, StoredAccount) -> Unit,
    onForgetServer: suspend (StoredServer) -> Unit,
    modifier: Modifier = Modifier,
    onPickServer: ((StoredServer) -> Unit)? = null,
    onEdit: ((StoredServer) -> Unit)? = null,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<StoredServer, StoredAccount?>?>(null) }
    var removing by remember { mutableStateOf(false) }
    val now = remember(servers) { currentTimeMillis() }
    Column(modifier.fillMaxWidth().testTag("saved-accounts"), verticalArrangement = Arrangement.spacedBy(d.space4)) {
        for (server in servers) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(d.space1)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                    val press = rememberPressState(PressKind.Button)
                    val shape = RoundedCornerShape(d.radiusSm)
                    Row(
                        Modifier.weight(1f).focusRing(press, shape).pressGraphics(press).clip(shape)
                            .pressable(press, enabled = onPickServer != null, label = "用此服务器添加新账号：${server.name}") { onPickServer?.invoke(server) }
                            .padding(d.space2).testTag("saved-server-${server.id}"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3),
                    ) {
                        Box(Modifier.size(d.r(2.25f)).background(c.fill2, RoundedCornerShape(d.radiusSm)), contentAlignment = Alignment.Center) { Icon(GuguIcon.Server, c.textDim, d.r(1.2f)) }
                        Column(Modifier.weight(1f)) {
                            Text(server.name, weight = FontWeight.SemiBold, maxLines = 1)
                            Text(apiBaseOf(server.address), style = GuguTheme.type.caption.copy(fontFamily = FontFamily.Monospace), color = c.textFaint, maxLines = 1)
                        }
                    }
                    if (!server.remark.isNullOrEmpty()) Badge(server.remark!!, tone = BadgeTone.Brand, variant = BadgeVariant.Soft, small = true)

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (onEdit != null) IconButton(GuguIcon.Pencil, "编辑服务器：${server.name}", { onEdit(server) }, size = ButtonSize.Sm)
                        IconButton(GuguIcon.Trash, "移除服务器：${server.name}", { pending = server to null }, size = ButtonSize.Sm)
                    }
                }
                if (server.accounts.isEmpty()) Text("没有已保存的账号", style = GuguTheme.type.caption, color = c.textFaint, modifier = Modifier.padding(start = d.space2))
                for (account in server.accounts) {
                    val key = "${server.id}:${account.userId}"
                    val isActive = active?.serverId == server.id && active.userId == account.userId
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                        val press = rememberPressState(PressKind.Button)
                        val shape = RoundedCornerShape(d.radiusMd)
                        Row(
                            Modifier.weight(1f).focusRing(press, shape).pressGraphics(press).clip(shape)
                                .background(if (isActive) c.fill2 else Color.Transparent, shape)
                                .pressable(press, enabled = busyKey == null, label = "以 ${account.userName} 登录 ${server.name}${if (isActive) "（当前账号）" else ""}") { onPick(server, account) }
                                .padding(d.space2).testTag("saved-account-$key"),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3),
                        ) {
                            UserAvatar(account.userName, d.r(3.5f), picture = storedAccountPicture(server, account), decorative = true)
                            Column(Modifier.weight(1f)) {
                                Text(account.userName, weight = FontWeight.SemiBold, maxLines = 1)
                                Text("上次登录 ${formatRelativeTime(account.lastLoginAt, now)}", style = GuguTheme.type.caption, color = c.textFaint, maxLines = 1)
                            }
                            if (isActive) Badge("当前", tone = BadgeTone.Success, variant = BadgeVariant.Soft, small = true)
                            if (busyKey == key) Spinner(d.r(1.1f), c.text)
                        }
                        BarPill { IconButton(GuguIcon.Trash, "移除账号：${account.userName}", { pending = server to account }, size = ButtonSize.Sm, enabled = busyKey == null) }
                    }
                }
            }
        }
    }
    val p = pending
    Dialog(
        open = p != null,
        onDismiss = { if (!removing) pending = null },
        title = if (p?.second == null) "移除服务器？" else "移除账号？",
        description = when {
            p == null -> null
            p.second == null -> "将移除「${p.first.name}」及其 ${p.first.accounts.size} 个已保存账号，并尝试注销这些账号的登录令牌。"
            else -> "将从本机移除账号「${p.second!!.userName}」，并尝试在服务器上注销其登录令牌。"
        },
        narrow = true,
        footer = {
            GlassButton("取消", { pending = null }, variant = ButtonVariant.Secondary, enabled = !removing)
            GlassButton("移除", {
                val cur = pending ?: return@GlassButton
                scope.launch {
                    removing = true
                    try {
                        if (cur.second == null) onForgetServer(cur.first) else onForgetAccount(cur.first, cur.second!!)
                    } finally {
                        removing = false
                        pending = null
                    }
                }
            }, variant = ButtonVariant.Danger, loading = removing, modifier = Modifier.testTag("confirm-remove"))
        },
    )
}
