package com.gugaart.ui.screens.login

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.unit.TextUnit
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.servers.ServerImport
import com.gugaart.ui.servers.readServerText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.components.ConfirmSheet
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.PaperField
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.Segments
import com.gugaart.ui.mascot.EditorNote
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.StoredServer
import com.gugugaga.core.apiBaseOf
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState


val LocalLoginModelSink = staticCompositionLocalOf<((LoginModel) -> Unit)?> { null }


private object LoginSpec {

    val HEADLINE = 44.sp
    val HEADLINE_LINE = 54.sp

    val TILE = 60.dp
}








@Composable
fun LoginScreen(today: Today) {
    val graph = LocalGraph.current
    val flow = rememberLoginFlow()
    val model = flow.model
    val signedIn = flow.signedIn
    var forgetting by remember { mutableStateOf<StoredServer?>(null) }
    val back = flow.back

    val saved = rememberSavedList(model)

    Box(Modifier.fillMaxSize().background(Guga.colors.paper).testTag("login-screen")) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Guga.dimens.margin)) {
            Spacer(Modifier.height(Guga.dimens.statusBar + 8.dp))
            Masthead(volume = "VOL. ${today.volume}", date = today.date, issue = today.volume)

            if (back != null) BoxButton(GuguIcon.ChevronLeft, "返回", back, Modifier.padding(top = 4.dp).offset(x = (-4).dp).testTag("login-back"))
            else Spacer(Modifier.height(30.dp))
            when (model.step) {
                LoginStep.List -> ServerList(model, saved, first = !signedIn, onForget = { forgetting = it })
                LoginStep.Add -> AddServer(model)
                LoginStep.Login -> SignIn(model)
            }
            Spacer(Modifier.height(48.dp))
        }
        forgetting?.let { s ->
            ConfirmSheet(
                title = "移除此服务器？",
                confirm = "移除",
                onConfirm = {
                    model.forget(s)
                    forgetting = null
                },
                onDismiss = { forgetting = null },
                danger = true,
            )
        }
    }
}


@Composable
internal fun QuickCodeView(code: String, size: TextUnit, text: TextUnit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Column(modifier.testTag("quick-code")) {
        BasicText(code, style = Guga.numeral(size, colors.ink), maxLines = 1)
        BasicText("在已登录的 Jellyfin 中打开“快速连接”，输入此代码", Modifier.padding(top = 8.dp), style = Guga.song(text, color = colors.dim), maxLines = 3)
    }
}





@Stable
class LoginFlow(val model: LoginModel, val signedIn: Boolean, val back: (() -> Unit)?)





@Composable
fun rememberLoginFlow(): LoginFlow {
    val graph = LocalGraph.current
    val scope = graph.scope
    val model = remember(graph) { LoginModel(graph.session, scope, graph.deps.transport) }
    LocalLoginModelSink.current?.invoke(model)
    val status by graph.session.status.collectAsState()
    val session by graph.session.session.collectAsState()
    val revision by graph.session.revision.collectAsState()
    val route = graph.nav.route
    val signedIn = session != null
    LaunchedEffect(revision, status) { model.load() }
    DisposableEffect(model) { onDispose { model.stopQuick() } }

    LaunchedEffect(ServerImport.pending) { ServerImport.take()?.let(model::applyDraft) }


    val wanted = route as? Route.Login
    LaunchedEffect(wanted, model.servers) {
        val list = model.servers ?: return@LaunchedEffect
        val w = wanted ?: return@LaunchedEffect
        val s = w.server?.let { url -> list.firstOrNull { apiBaseOf(it.address) == url } } ?: return@LaunchedEffect
        if (model.step == LoginStep.List) model.openLogin(model.targetOf(s), w.user)
    }

    val enteredAs = remember { session?.let { it.serverId + "|" + it.userId } }

    val overSource = remember { com.gugaart.ui.tvbox.TvBoxHub.active != null }
    LaunchedEffect(session, model.done) {
        val now = session?.let { it.serverId + "|" + it.userId } ?: return@LaunchedEffect
        if (if (enteredAs == null) !overSource else now == enteredAs && model.done == 0) return@LaunchedEffect
        if (overSource) com.gugaart.ui.tvbox.TvBoxHub.setActive(null)
        graph.nav.reset(Route.Home)
    }

    val back: (() -> Unit)? = when {
        model.step == LoginStep.Login && model.found != null && model.target == model.found -> model::openAdd
        model.step != LoginStep.List -> model::openList
        signedIn || overSource -> ({ graph.nav.backOrHome() })
        else -> null
    }
    return LoginFlow(model, signedIn, back)
}


@Composable
fun rememberSavedList(model: LoginModel): SavedList {
    var late by remember(model) { mutableStateOf(false) }
    LaunchedEffect(model) {
        kotlinx.coroutines.delay(SAVED_WAIT_MS)
        late = true
    }
    return savedListOf(model.servers, model.loadFailed, late)
}

@Composable
private fun Headline(kicker: String?, line1: String, line2: String, lead: String? = null) {
    val colors = Guga.colors

    BasicText(kicker.orEmpty(), Modifier.padding(top = 14.dp), style = Guga.kicker(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    BasicText("$line1\n$line2", Modifier.padding(top = 6.dp), style = Guga.song(LoginSpec.HEADLINE, FontWeight.Black, lineHeight = LoginSpec.HEADLINE_LINE), maxLines = 2)
    if (lead != null) BasicText(lead, Modifier.padding(top = 14.dp), style = Guga.song(Guga.type.lead, color = colors.dim, lineHeight = 25.sp))
}



@Composable
private fun ServerList(model: LoginModel, saved: SavedList, first: Boolean, onForget: (StoredServer) -> Unit) {
    val colors = Guga.colors
    val servers = model.servers
    Column(Modifier.testTag("login-list")) {
        Headline(

            if (first && saved == SavedList.None) "登录 · SIGN IN" else null,
            "选择",
            "服务器",
            "连接 Emby 或 Jellyfin 服务器，播放影片",
        )

        if (saved == SavedList.Waiting) return@Column
        if (saved.unknown) {
            SectionHeader("已保存", "SAVED", Modifier.padding(top = 30.dp))
            BasicText(
                if (saved == SavedList.Failed) "加载失败" else "正在加载…",
                Modifier.padding(top = 14.dp).testTag("login-saved-state"),
                style = Guga.song(Guga.type.row, color = if (saved == SavedList.Failed) colors.seal else colors.dim), maxLines = 1,
            )
        }
        if (!servers.isNullOrEmpty()) {
            SectionHeader("已保存", "SAVED", Modifier.padding(top = 30.dp), trailing = "${servers.size} 台")
            for ((i, s) in servers.withIndex()) {
                val ms = model.latency[s.id]
                val bad = ms == -1L
                val names = s.accounts.joinToString(" · ") { it.userName }
                ServerRow(
                    number = i + 1,
                    name = s.remark?.takeIf { it.isNotBlank() } ?: s.name,
                    right = when {
                        model.entering == s.id -> "连接中…"
                        ms == null -> "…"
                        bad -> "无法连接"
                        else -> "$ms ms"
                    },
                    sub = when {
                        names.isEmpty() -> "未登录"
                        else -> names
                    },
                    bad = bad,
                    onClick = { model.enter(s) },
                    onLong = { onForget(s) },
                )
                Rule()
            }
        }
        WideButton("添加服务器", model::openAdd, Modifier.padding(top = 26.dp).testTag("login-add"), leading = GuguIcon.Plus)

        if (com.gugaart.tvbox.TvBoxFeature.enabled) com.gugaart.ui.tvbox.TvBoxPhoneSubs(onEnter = {})
        Rule(Modifier.padding(top = 30.dp))
        EditorNote(
            if (saved == SavedList.None) "尚未添加服务器" else "登录失效的服务器需重新输入密码",
            Modifier.padding(vertical = 14.dp),
            live = false,
        )
        Rule()
        if (!servers.isNullOrEmpty()) {
            BasicText("长按可移除", Modifier.padding(top = 12.dp), style = Guga.note(Guga.type.caption, colors.faint))
        }
    }
}

@Composable
private fun ServerRow(number: Int, name: String, right: String, sub: String, bad: Boolean, onClick: () -> Unit, onLong: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 88.dp).pressGraphics(press).pressable(press, label = name, onLongClick = onLong, onClick = onClick).padding(vertical = 16.dp).testTag("server-row"),
        verticalAlignment = Alignment.Top,
    ) {
        BasicText(if (number < 10) "0$number" else "$number", Modifier.width(42.dp).padding(top = 3.dp), style = Guga.numeral(19.sp, colors.spot), maxLines = 1)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(name, Modifier.weight(1f), style = Guga.song(22.sp, FontWeight.Black, if (bad) colors.dim else colors.ink, letterSpacing = 0.08.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(right, Modifier.padding(start = 10.dp, end = 6.dp), style = Guga.note(13.5.sp, colors.dim), maxLines = 1)
                Icon(GuguIcon.ChevronRight, colors.dim, 12.dp)
            }

            BasicText(sub, Modifier.padding(top = 10.dp), style = Guga.note(Guga.type.caption, if (bad) colors.seal else colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}



@Composable
private fun AddServer(model: LoginModel) {
    val colors = Guga.colors
    val found = model.found

    androidx.compose.runtime.LaunchedEffect(model.address, model.scheme) { model.probeWhenIdle() }
    Column(Modifier.testTag(if (found != null) "login-found" else "login-add-step")) {
        Headline("添加服务器 · STEP 1 / 2", "添加", "服务器", "请输入 Emby 或 Jellyfin 服务器地址")
        if (model.discovered.isNotEmpty()) {
            SectionHeader("局域网中的服务器", "ON THIS NETWORK", Modifier.padding(top = 24.dp))
            for (s in model.discovered) {
                val press = rememberPressState()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 66.dp)
                        .pressGraphics(press)
                        .pressable(press, label = s.name) { model.pickDiscovered(s) }
                        .padding(vertical = 12.dp)
                        .testTag("discovered-server"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(s.name, style = Guga.song(18.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(discoverySubtitle(s), Modifier.padding(top = 4.dp), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(GuguIcon.ChevronRight, colors.dim, 12.dp)
                }
                Rule()
            }
        }
        PaperField(
            "地址",
            model.address,
            model::editAddress,
            Modifier.padding(top = 30.dp),
            placeholder = "例如 nas.local:8096",
            big = true,
            keyboard = KeyboardType.Uri,
            ime = ImeAction.Go,
            onIme = model::connectThenNext,
            error = model.addError != null,
            tag = "login-address",
            trailing = { if (found != null) Icon(GuguIcon.Check, colors.spot, 20.dp) },
        )
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("协议", Modifier.weight(1f), style = Guga.song(Guga.type.row, FontWeight.Bold), maxLines = 1)
            Segments(SCHEMES, model.scheme, {
                model.scheme = it
                model.editAddress(model.address)
            })
        }
        Rule()
        when {
            found != null -> Column(Modifier.fillMaxWidth().padding(top = 20.dp).border(1.dp, colors.ink).padding(horizontal = 18.dp, vertical = 20.dp)) {
                BasicText("已找到", style = Guga.song(Guga.type.kicker, color = colors.spot, letterSpacing = 0.3.em), maxLines = 1)
                BasicText(found.name, Modifier.padding(top = 10.dp), style = Guga.song(22.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(listOfNotNull(model.foundInfo, if (found.accounts.isEmpty()) "需要登录" else "已保存 ${found.accounts.size} 个账号").joinToString(" · "), Modifier.padding(top = 10.dp), style = Guga.song(Guga.type.caption, color = colors.dim), maxLines = 2)
            }
            model.probing -> BasicText("正在查找…", Modifier.padding(top = 16.dp).testTag("login-probing"), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 1)
            model.addError != null -> Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(GuguIcon.TriangleAlert, colors.seal, 14.dp, Modifier.padding(top = 3.dp))
                BasicText("连接失败：${model.addError}", style = Guga.note(Guga.type.caption * 1.06f, colors.seal), maxLines = 3)
            }
        }
        model.importNote?.let { BasicText(it, Modifier.padding(top = 14.dp).testTag("login-import-note"), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 2) }
        @Suppress("DEPRECATION")
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        TextLink("从文本识别", { model.applyDraft(readServerText(clipboard.getText()?.text.orEmpty())) }, Modifier.padding(top = 18.dp).testTag("login-import"), color = colors.spot)

        WideButton(
            "下一步：登录",
            model::connectThenNext,
            Modifier.padding(top = 26.dp).testTag("login-connect"),
            trailing = GuguIcon.ChevronRight,
            enabled = found != null || model.address.isNotBlank(),
        )
    }
}



@Composable
private fun SignIn(model: LoginModel) {
    val colors = Guga.colors
    val target = model.target ?: return
    val fail = model.error != null
    val secretFocus = remember { FocusRequester() }
    val pub = model.publicUsers.filter { u -> target.accounts.none { it.userId == u.id || it.userName == u.name } }
    Column(Modifier.testTag(if (model.busy) "login-busy" else if (fail) "login-fail" else "login-form")) {
        Headline("登录 · STEP 2 / 2 · ${target.name}", "登录", "账号")
        if (target.accounts.isNotEmpty()) {
            Row(Modifier.padding(top = 18.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (a in target.accounts) {
                    UserTile(userGlyph(a.userName), a.userName, selected = a.userName == model.username, dashed = false) {
                        target.stored?.let { model.switchTo(it, a) }
                    }
                }
                UserTile("+", "其他账号", selected = false, dashed = true) {
                    model.username = ""
                    model.password = ""
                }
            }
        }
        if (pub.isNotEmpty()) {
            SectionHeader("公开用户", "PUBLIC USERS", Modifier.padding(top = 22.dp))
            Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                for (u in pub) {
                    PublicUserTile(u, selected = u.name == model.username) {
                        model.pickPublicUser(u)
                        runCatching { secretFocus.requestFocus() }
                    }
                }
            }
        }
        PaperField("用户名", model.username, { model.username = it }, Modifier.padding(top = 28.dp), enabled = !model.busy, tag = "login-user")
        PaperField(
            "密码",
            model.password,
            { model.password = it },
            Modifier.padding(top = 22.dp),
            placeholder = "无密码可留空",
            password = true,
            error = model.badPassword,
            enabled = !model.busy,
            ime = ImeAction.Done,
            onIme = model::signIn,
            tag = "login-password",
            fieldFocus = secretFocus,
        )
        if (fail) {
            Row(Modifier.padding(top = 14.dp).testTag("login-error"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(GuguIcon.TriangleAlert, colors.seal, 14.dp, Modifier.padding(top = 3.dp))
                BasicText(model.error.orEmpty(), style = Guga.note(Guga.type.caption * 1.06f, colors.seal), maxLines = 3)
            }
        } else {
            BasicText("密码仅发送至服务器，本设备只保存令牌", Modifier.padding(top = 14.dp), style = Guga.note(Guga.type.caption * 1.04f, colors.faint), maxLines = 3)
        }
        WideButton(
            if (model.busy) "登录中…" else "登录",
            model::signIn,
            Modifier.padding(top = 24.dp).testTag("login-submit"),
            trailing = GuguIcon.ChevronRight.takeIf { !model.busy },
            enabled = !model.busy && model.username.isNotBlank(),
        )
        if (model.quickAvailable) {
            val code = model.quickCode
            if (code == null) TextLink("快速连接（无需输入密码）", model::startQuick, Modifier.padding(top = 18.dp).testTag("login-quick"), color = colors.spot)
            else {
                QuickCodeView(code, 44.sp, Guga.type.caption, Modifier.padding(top = 18.dp))
                TextLink("取消快速连接", model::stopQuick, Modifier.padding(top = 10.dp).testTag("login-quick-cancel"), color = colors.dim)
            }
        }
        Rule(Modifier.padding(top = 28.dp))

        if (LocalGugaPrefs.current.showMascot) {
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {

                MascotPoseNamed(if (model.badPassword) "拿钥匙歪头" else "递钥匙", 72.dp)
                if (LocalGugaPrefs.current.mascotSpeaks) {
                    BasicText(
                        if (model.badPassword) "密码错误，请注意区分大小写" else "密码不会保存",
                        Modifier.padding(start = 16.dp).widthIn(max = 220.dp),
                        style = Guga.song(Guga.type.caption * 1.05f, color = colors.dim).copy(fontStyle = FontStyle.Italic),
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun UserTile(glyph: String, name: String, selected: Boolean, dashed: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Column(Modifier.pressGraphics(press).pressable(press, label = name, onClick = onClick).testTag("login-user-tile"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(LoginSpec.TILE).then(
                when {
                    selected -> Modifier.background(colors.ink)
                    dashed -> Modifier
                    else -> Modifier.border(1.dp, colors.dim)
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (dashed) {
                Canvas(Modifier.matchParentSize()) {
                    drawRect(colors.dim, Offset.Zero, size, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                }
                Icon(GuguIcon.Plus, colors.dim, 18.dp)
            } else {
                BasicText(glyph, style = Guga.song(26.sp, FontWeight.Black, if (selected) colors.onInk else colors.dim), maxLines = 1)
            }
        }
        BasicText(name, Modifier.padding(top = 10.dp).widthIn(max = 84.dp), style = Guga.song(13.sp, if (selected) FontWeight.Bold else FontWeight.Normal, if (selected) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PublicUserTile(u: PublicUser, selected: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Column(Modifier.pressGraphics(press).pressable(press, label = u.name, onClick = onClick).testTag("login-public-user"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(LoginSpec.TILE)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(if (selected) colors.ink else colors.paper)
                .border(if (selected) 2.dp else 1.dp, if (selected) colors.spot else colors.dim, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            CoverImage(u.avatarUrl, Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.CircleShape)) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BasicText(userGlyph(u.name), style = Guga.song(24.sp, FontWeight.Black, if (selected) colors.onInk else colors.dim), maxLines = 1)
                }
            }
        }
        BasicText(u.name, Modifier.padding(top = 10.dp).widthIn(max = 84.dp), style = Guga.song(13.sp, if (selected) FontWeight.Bold else FontWeight.Normal, if (selected) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
private fun WideButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, leading: GuguIcon? = null, trailing: GuguIcon? = null, enabled: Boolean = true) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        modifier.fillMaxWidth().pressGraphics(press).heightIn(min = 54.dp).background(if (enabled) colors.ink else colors.faint).pressable(press, enabled = enabled, label = text, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        if (leading != null) Icon(leading, colors.onInk, 14.dp)
        BasicText(text, style = Guga.song(Guga.type.lead, FontWeight.Bold, colors.onInk, letterSpacing = 0.06.em), maxLines = 1)
        if (trailing != null) Icon(trailing, colors.onInk, 14.dp)
    }
}
