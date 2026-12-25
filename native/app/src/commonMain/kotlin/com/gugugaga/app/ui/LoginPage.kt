package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gugugaga.app.login.formatRelativeTime
import com.gugugaga.app.login.parseHeaderLines
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.safeReturnPath
import com.gugugaga.app.res.Res
import com.gugugaga.app.res.brand_art
import com.gugugaga.app.res.brand_icon
import com.gugugaga.app.session.SignInInput
import com.gugugaga.app.session.TestExtras
import com.gugugaga.app.session.describeLoginError
import com.gugugaga.app.session.isUnreachable
import com.gugugaga.core.AddressParts
import com.gugugaga.core.EMPTY_PARTS
import com.gugugaga.core.EmbyException
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer
import com.gugugaga.core.addressFromBaseUrl
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.assembleUrl
import com.gugugaga.core.connectBlocker
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.isValidAddress
import com.gugugaga.core.parseAddressInput
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassSurface
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.IconButtonVariant
import com.gugugaga.ds.components.Spinner
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.glass.MaterialName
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
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource

private const val MAX_CHIPS = 6


private fun partsFromParam(v: String?): AddressParts = if (v.isNullOrEmpty()) EMPTY_PARTS else parseAddressInput(v)?.parts ?: EMPTY_PARTS










@Composable
fun LoginPage(route: Route.Login) {





    val contentBackdrop = com.gugugaga.ds.glass.rememberContentBackdrop()
    com.gugugaga.ds.glass.ContentBackdropBox(contentBackdrop, Modifier.fillMaxSize()) {
        com.gugugaga.ds.glass.GlassUnderlay(contentBackdrop, Modifier.fillMaxSize()) {}
        com.gugugaga.ds.glass.PageGlassArea(contentBackdrop) { LoginPageContent(route) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoginPageContent(route: Route.Login) {

    if (GuguTheme.dimens.isTv) { TvLoginPage(route); return }
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val scope = rememberCoroutineScope()
    val session by g.session.session.collectAsState()
    val revision by g.session.revision.collectAsState()
    val saved by produceState<com.gugugaga.app.session.SavedServers?>(null, revision) { value = g.session.saved() }
    val servers = saved?.servers
    val active = saved?.active
    val switching = route.switch
    val tv = d.isTv
    val mobile = d.isPhone

    var address by remember { mutableStateOf(partsFromParam(route.server)) }
    var remark by remember { mutableStateOf("") }
    var username by remember { mutableStateOf(route.user ?: "") }
    var password by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var ua by remember { mutableStateOf("") }
    var headersText by remember { mutableStateOf("") }
    var advOpen by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var showErrors by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var manage by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StoredServer?>(null) }
    val probe = rememberProbeRunner()
    val hostFocus = remember { FocusRequester() }
    val userFocus = remember { FocusRequester() }
    val passFocus = remember { FocusRequester() }
    val parsedHeaders = parseHeaderLines(headersText)
    UseBackdropCover(imageResource(Res.drawable.brand_art))

    val hasSaved = !servers.isNullOrEmpty()


    val preset = g.deps.presetServer
    LaunchedEffect(saved != null, hasSaved) {
        if (saved != null && !hasSaved && address.host.isEmpty() && username.isEmpty() && preset != null) {
            address = partsFromParam(preset.server)
            username = preset.username
            notice = "已填入预置服务器，输入密码即可登录。"
            if (!mobile) runCatching { passFocus.requestFocus() }
            return@LaunchedEffect
        }
        if (saved != null && !hasSaved && address.host.isEmpty() && !mobile) runCatching { hostFocus.requestFocus() }
    }

    fun extras() = TestExtras(userAgent = ua.trim().ifEmpty { null }, headers = parsedHeaders.headers.takeIf { it.isNotEmpty() })
    suspend fun runTest(): Boolean {
        if (!isValidAddress(address)) { showErrors = true; return false }
        if (parsedHeaders.errors.isNotEmpty()) { advOpen = true; return false }
        return probe.runNow(assembleUrl(address), extras()) != null
    }

    fun finish() {
        if (g.nav.route is Route.Login) g.nav.replace(safeReturnPath(g.returnTo).also { g.returnTo = null })
    }

    fun submit() {
        if (submitting) return
        val blocker = connectBlocker(address, username)
        if (blocker != null) { showErrors = true; error = blocker; return }
        if (parsedHeaders.errors.isNotEmpty()) { advOpen = true; error = "自定义请求头格式有误，请修正后再登录"; return }
        scope.launch {
            submitting = true
            error = null
            notice = null
            try {

                val typed = assembleUrl(address)
                val p = probe.state
                val resolved = (p as? com.gugugaga.app.login.Probe.Ok)?.takeIf { it.input == typed }?.result?.address
                g.session.signIn(
                    SignInInput(
                        server = typed, resolved = resolved, username = username.trim(), password = password,
                        remark = remark.trim().ifEmpty { null }, userAgent = ua.trim().ifEmpty { null },
                        headers = parsedHeaders.headers.takeIf { it.isNotEmpty() },
                    ),
                )
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val text = describeLoginError(e)
                error = if (isUnreachable(e)) "$text。请检查地址、端口与网络。" else text
                if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) {
                    password = ""
                    runCatching { passFocus.requestFocus() }
                }
            } finally {
                submitting = false
            }
        }
    }

    fun fillFromServer(server: StoredServer, userName: String) {
        address = addressFromBaseUrl(server.address.baseUrl)
        remark = server.remark ?: ""
        username = userName
        password = ""
        ua = server.userAgent ?: ""
        headersText = com.gugugaga.app.login.formatHeaderLines(server.headers)
        probe.reset()
    }

    fun pickAccount(server: StoredServer, account: StoredAccount) {
        scope.launch {
            busyKey = "${server.id}:${account.userId}"
            error = null; notice = null; manage = false
            try {
                g.session.switchAccount(server.id, account.userId)
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) {

                    fillFromServer(server, account.userName)
                    notice = "「${account.userName}」的登录已失效，请重新输入密码。"
                    runCatching { passFocus.requestFocus() }
                } else {
                    error = describeEmbyError(e)
                }
            } finally {
                busyKey = null
            }
        }
    }

    fun pickServer(server: StoredServer) {
        fillFromServer(server, "")
        manage = false
        notice = "已填入「${server.name}」，请输入要添加的账号。"
        scope.launch { runCatching { userFocus.requestFocus() } }
    }

    val chips = (servers ?: emptyList()).flatMap { s -> s.accounts.map { s to it } }.sortedByDescending { it.second.lastLoginAt }.take(MAX_CHIPS)
    val ready = connectBlocker(address, username) == null
    val scroll = rememberScrollState()


    val tight = mobile

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(scroll).testTag("login"), contentAlignment = Alignment.Center) {
        GlassSurface(
            Modifier.padding(horizontal = d.space4, vertical = if (tight) d.space3 else d.space5).widthIn(max = d.r(27f)).fillMaxWidth(),
            material = MaterialName.Pop, radius = d.radiusXl,


            keepLarge = true,
        ) {
            Column(
                Modifier.padding(start = d.space5, end = d.space5, top = if (tight) d.space4 else d.space6, bottom = if (tight) d.space4 else d.space5),
                verticalArrangement = Arrangement.spacedBy(d.space4),
            ) {

                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tight) d.r(0.2f) else d.r(0.35f))) {
                    androidx.compose.foundation.Image(
                        painterResource(Res.drawable.brand_icon), null,
                        Modifier.size(d.r(if (tight) 3.6f else 4.5f)).clip(RoundedCornerShape(d.r(1.3f))),
                    )
                    Text("咕咕嘎嘎", Modifier.padding(top = if (tight) d.r(0.2f) else d.r(0.35f)), style = GuguTheme.type.heading.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = androidx.compose.ui.unit.TextUnit(0.04f, androidx.compose.ui.unit.TextUnitType.Em)))
                    Text(if (switching) "添加或切换账号" else "登录到你的 Emby 服务器", color = c.onGlassDim)
                }
                if (!switching) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        GlassButton("先随便看看", { g.nav.navigate(Route.Discover) }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.ChevronLeft, modifier = Modifier.testTag("login-peek"))
                    }
                }


                if (chips.isNotEmpty()) {
                    Column(Modifier.testTag("login-saved"), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                            for ((server, account) in chips) {
                                val key = "${server.id}:${account.userId}"
                                AccountChip(server, account, active?.serverId == server.id && active.userId == account.userId, busyKey == key, enabled = busyKey == null) { pickAccount(server, account) }
                            }
                            ManageChip { manage = true }
                        }
                        Text("或使用其他账号", Modifier.fillMaxWidth(), style = GuguTheme.type.caption, color = c.onGlassFaint, align = TextAlign.Center)
                    }
                }


                Column(verticalArrangement = Arrangement.spacedBy(d.space4)) {
                    Column {
                        ServerAddressFields(
                            value = address,
                            onChange = { next -> address = next; error = null; if (probe.state !is com.gugugaga.app.login.Probe.Idle) probe.reset() },
                            remark = remark, onRemarkChange = { remark = it },
                            onCredentialsStripped = { name -> if (!name.isNullOrEmpty() && username.isEmpty()) username = name },
                            showErrors = showErrors,
                            onSubmit = { scope.launch { if (runTest()) runCatching { userFocus.requestFocus() } } },
                            compact = true, hostFocus = hostFocus, idPrefix = "login",
                            hostTrailing = { ProbeChip(probe.state, enabled = address.host.isNotBlank(), onClick = { scope.launch { runTest() } }, modifier = Modifier.testTag("probe-chip")) },
                        )
                        androidx.compose.foundation.layout.Spacer(Modifier.size(d.space3))
                        ProbeStatus(probe.state)
                    }
                    AppField(
                        value = username, onValueChange = { username = it; error = null }, label = "用户名", leading = GuguIcon.User,
                        imeAction = ImeAction.Next, onImeAction = { runCatching { passFocus.requestFocus() } }, focusRequester = userFocus, testTag = "login-username",
                    )
                    AppField(
                        value = password, onValueChange = { password = it; error = null }, label = "密码（没有密码可留空）", password = !showPw,
                        imeAction = ImeAction.Go, onImeAction = { submit() }, focusRequester = passFocus, testTag = "login-password",
                        trailing = {

                            IconButton(if (showPw) GuguIcon.EyeOff else GuguIcon.Eye, if (showPw) "隐藏密码" else "显示密码", { showPw = !showPw }, variant = IconButtonVariant.Ghost, size = ButtonSize.Sm, modifier = Modifier.testTag("login-eye"))
                        },
                    )
                    LinkChip("高级", Modifier.testTag("login-adv"), icon = GuguIcon.ChevronDown, trailing = "User-Agent · 请求头", expanded = advOpen) { advOpen = !advOpen }
                    if (advOpen) ServerAdvancedFields(ua, { ua = it }, headersText, { headersText = it }, parsedHeaders.errors)
                    if (notice != null) AlertLine(notice!!, GuguIcon.ShieldAlert, c.warning, "login-notice")
                    if (error != null) AlertLine(error!!, GuguIcon.TriangleAlert, c.danger, "login-error")
                    GlassButton(
                        "登录", { submit() }, Modifier.fillMaxWidth().testTag("login-go"), variant = ButtonVariant.Prominent, size = ButtonSize.Lg,
                        icon = GuguIcon.LogIn, loading = submitting, enabled = ready,
                    )
                    val current = session
                    if (switching && current != null) {
                        GlassButton("返回（保持当前账号：${current.userName}）", { g.nav.backOrHome() }, Modifier.fillMaxWidth(), variant = ButtonVariant.Secondary, icon = GuguIcon.UserRound)
                    }
                }
            }
        }
    }


    Dialog(open = manage, onDismiss = { manage = false }, title = "已保存的账号") {
        if (!servers.isNullOrEmpty()) {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                SavedAccountsList(
                    servers = servers, active = active, busyKey = busyKey,
                    onPick = { s, a -> pickAccount(s, a) }, onPickServer = { pickServer(it) },
                    onForgetAccount = { s, a -> g.session.forgetAccount(s.id, a.userId) },
                    onForgetServer = { s -> g.session.forgetServer(s.id) },
                    onEdit = { manage = false; editing = it },
                )
            }
        } else {
            Text("没有已保存的账号", color = c.onGlassDim)
        }
    }
    ServerEditDialog(editing) { editing = null }
}

@Composable
internal fun AlertLine(text: String, icon: GuguIcon, tint: Color, tag: String) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(d.radiusMd)).background(tint.copy(alpha = 0.14f)).padding(d.space3).testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, tint, d.r(1.2f))
        Text(text, Modifier.weight(1f), color = c.text, style = GuguTheme.type.caption.copy(fontSize = GuguTheme.type.body.fontSize), maxLines = 4)
    }
}


@Composable
internal fun AccountChip(server: StoredServer, account: StoredAccount, isActive: Boolean, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(percent = 50)
    Row(
        Modifier
            .heightIn(min = d.r(2.9f))
            .focusRing(press, shape).pressGraphics(press).clip(shape)
            .background(c.fill1, shape)
            .border(if (isActive) 1.5.dp else 1.dp, if (isActive) c.accentSafe else c.border, shape)
            .pressable(press, enabled = enabled, label = "以 ${account.userName} 登录 ${server.name}${if (isActive) "（当前账号）" else ""}", onClick = onClick)
            .padding(start = d.r(0.35f), end = d.r(0.85f), top = d.r(0.3f), bottom = d.r(0.3f))
            .testTag("chip-${server.id}:${account.userId}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.55f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            UserAvatar(account.userName, d.r(2.6f), picture = storedAccountPicture(server, account), decorative = true)
            if (busy) Spinner(d.r(1.2f), c.text)
        }
        Column(Modifier.widthIn(max = d.r(9f))) {
            Text(account.userName, weight = FontWeight.SemiBold, maxLines = 1)
            Text(server.remark?.takeIf { it.isNotEmpty() } ?: server.name, style = GuguTheme.type.caption, color = c.onGlassFaint, maxLines = 1)
        }
    }
}

@Composable
internal fun ManageChip(onClick: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(percent = 50)
    Row(
        Modifier.heightIn(min = d.r(2.9f)).focusRing(press, shape).pressGraphics(press).clip(shape).background(c.fill1, shape).border(1.dp, c.border, shape)
            .pressable(press, label = "管理已保存的账号", onClick = onClick).padding(horizontal = d.r(0.95f)).testTag("chip-manage"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.45f)),
    ) {
        Icon(GuguIcon.Users, c.onGlassDim, d.r(1.2f))
        Text("管理", weight = FontWeight.SemiBold, maxLines = 1)
    }
}
