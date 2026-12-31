package com.gugaart.ui.tv.system

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.screens.login.LoginModel
import com.gugaart.ui.screens.login.LoginStep
import com.gugaart.ui.screens.login.addressPlan
import com.gugaart.ui.screens.login.addressPreview
import com.gugaart.ui.screens.login.discoverySubtitle
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.screens.login.userGlyph
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugaart.ui.tv.detail.TvActionButton
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvChip
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon













object TvFormKeys {
    const val QUICK = "form-quick"
    const val ADDR = "f-addr"
    const val USER = "f-user"
    const val PASS = "f-pass"
    const val GO = "f-go"
    const val SHOW = "f-show"
    const val KBD = "f-kbd"
}


@Stable
class TvFormState {

    var editing: String? by mutableStateOf(null)

    var kbd: Boolean by mutableStateOf(false)
    var upper: Boolean by mutableStateOf(false)

    var show: Boolean by mutableStateOf(false)

    var active: String by mutableStateOf(TvFormKeys.ADDR)
}


object TvLoginProbe {
    var editing: String? = null
    var imeShows: Int = 0
}





fun tvFormEdge(from: String, dir: TvDir, has: (String) -> Boolean, kbd: Boolean): String = when (from) {
    "discovered" -> when (dir) {
        TvDir.Down -> "form"
        TvDir.Right -> if (kbd) "kb-1" else TvGroups.STAY
        else -> TvGroups.STAY
    }
    "form" -> when (dir) {
        TvDir.Up -> if (has("discovered")) "discovered" else TvGroups.STAY
        TvDir.Down -> "form-act"
        TvDir.Right -> if (kbd) "kb-1" else TvGroups.STAY
        else -> TvGroups.STAY
    }
    "form-act" -> when (dir) {
        TvDir.Up -> "form"
        TvDir.Down -> if (has("accounts")) "accounts" else if (has("public-users")) "public-users" else TvGroups.STAY
        TvDir.Right -> if (kbd) "kb-1" else TvGroups.STAY
        else -> TvGroups.STAY
    }
    "accounts" -> when (dir) {
        TvDir.Up -> "form-act"
        TvDir.Down -> if (has("public-users")) "public-users" else TvGroups.STAY
        TvDir.Right -> if (kbd) "kb-1" else TvGroups.STAY
        else -> TvGroups.STAY
    }
    "public-users" -> when (dir) {
        TvDir.Up -> if (has("accounts")) "accounts" else "form-act"
        TvDir.Right -> if (kbd) "kb-1" else TvGroups.STAY
        else -> TvGroups.STAY
    }
    else -> TvGroups.STAY
}


fun tvFormFields(step: LoginStep): List<String> = listOfNotNull(TvFormKeys.ADDR.takeIf { step == LoginStep.Add }, TvFormKeys.USER, TvFormKeys.PASS)


fun tvFormDefault(step: LoginStep, username: String): String = when {
    step == LoginStep.Add -> TvFormKeys.ADDR
    username.isBlank() -> TvFormKeys.USER
    else -> TvFormKeys.PASS
}

object TvFormSpec {

    val LEFT_W = 860.dp
    val LEFT_W_KBD = 620.dp
    val FIELD_H = 132.dp
}

@Composable
fun TvLoginForm(model: LoginModel, form: TvFormState) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val back = LocalBackDispatcher.current
    val keyboard = LocalSoftwareKeyboardController.current
    val adding = model.step == LoginStep.Add
    val fields = tvFormFields(model.step)
    val plan = remember(model.address) { addressPlan(model.address) }
    SideEffect { TvLoginProbe.editing = form.editing }


    LaunchedEffect(plan?.username) {
        val u = plan?.username
        if (u != null && model.username.isBlank()) model.username = u
    }

    fun submit() {
        form.editing = null
        keyboard?.hide()
        model.submitForm(plan?.urls.orEmpty())
    }


    fun stopEditing(focusBack: Boolean) {
        val k = form.editing ?: return
        form.editing = null
        keyboard?.hide()

        if (k == TvFormKeys.ADDR && plan?.strippedCredentials == true) model.editAddress(plan.clean)
        if (focusBack) g.focus.request(k)
    }


    fun leave(from: String, dir: TvDir) {
        stopEditing(focusBack = false)
        val i = fields.indexOf(from)
        val to = when (dir) {
            TvDir.Up -> fields.getOrNull(i - 1) ?: from
            TvDir.Down -> fields.getOrNull(i + 1) ?: groups.entry("form-act") ?: from
            else -> from
        }
        g.focus.request(to)
    }


    fun imeNext(from: String) {
        val to = fields.getOrNull(fields.indexOf(from) + 1)
        if (to == null) {
            stopEditing(focusBack = true)
            submit()
        } else {
            if (from == TvFormKeys.ADDR && plan?.strippedCredentials == true) model.editAddress(plan.clean)
            form.active = to
            form.editing = to
        }
    }


    val editingNow = form.editing != null
    DisposableEffect(editingNow) {
        val un = if (editingNow) back.push {
            stopEditing(focusBack = true)
            true
        } else null
        onDispose { un?.invoke() }
    }

    TvGroup("form", fields, horizontal = false, default = tvFormDefault(model.step, model.username))

    TvScrollColumn(Modifier.width(if (form.kbd) TvFormSpec.LEFT_W_KBD else TvFormSpec.LEFT_W).testTag("tv-login-form")) {
        if (adding && model.discovered.isNotEmpty()) {
            TvSecHead("局域网中的服务器", "ON THIS NETWORK", Modifier.padding(bottom = 8.dp), small = true)
            TvGroup("discovered", model.discovered.indices.map { "disc-$it" }, horizontal = false)
            for ((i, s) in model.discovered.withIndex()) {
                TvBlockFocus(
                    "disc-$i",
                    {
                        form.editing = null
                        model.pickDiscovered(s)
                    },
                    Modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.testTag("tv-discovered-server"),
                    label = s.name,
                    kind = TvFocusKind.Row,
                ) { focused ->
                    val ink = if (focused) colors.onInk else colors.ink
                    Row(Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            BasicText(s.name, style = Guga.song(28.sp, FontWeight.Black, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            BasicText(discoverySubtitle(s), Modifier.padding(top = 4.dp), style = Guga.song(20.sp, color = if (focused) colors.onInk.copy(alpha = 0.72f) else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        } else {
            groups.remove("discovered")
        }
        if (adding) {
            TvInputField(
                TvFormKeys.ADDR, "服务器地址", model.address, { model.editAddress(it) }, form,
                keyboardType = KeyboardType.Uri, ime = ImeAction.Next,
                placeholder = "域名或 IP，可带端口",
                error = model.addError != null || plan?.error != null,
                onIme = { imeNext(TvFormKeys.ADDR) }, onLeave = { leave(TvFormKeys.ADDR, it) },
            )

            val (line, tone) = when {
                model.probing -> "连接中…" to 1
                model.addError != null -> model.addError.orEmpty() to 3
                model.found != null -> "已找到：${model.found?.name}　${model.foundInfo.orEmpty()}" to 2
                plan == null -> "支持完整地址，如 https://nas.example.com:8920" to 0
                plan.error != null -> addressPreview(plan) to 3
                else -> addressPreview(plan) to 1
            }
            BasicText(
                line,
                Modifier.padding(start = 24.dp, top = 4.dp, bottom = 16.dp).heightIn(min = 36.dp).testTag("tv-login-plan"),
                style = Guga.song(23.sp, if (tone >= 2) FontWeight.SemiBold else FontWeight.Normal, when (tone) { 3 -> colors.seal; 2 -> colors.ink; 1 -> colors.dim; else -> colors.faint }, lineHeight = 34.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {

            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp).testTag("tv-login-server")) {
                BasicText("服务器", style = Guga.song(22.sp, color = colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(model.target?.name.orEmpty(), Modifier.weight(1f, fill = false), style = Guga.song(44.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText("已保存", Modifier.padding(start = 20.dp), style = Guga.song(22.sp, color = colors.faint), maxLines = 1)
                }
            }
        }
        TvInputField(
            TvFormKeys.USER, "用户名", model.username, { model.username = it }, form,
            placeholder = "",
            keyboardType = KeyboardType.Text, ime = ImeAction.Next,
            onIme = { imeNext(TvFormKeys.USER) }, onLeave = { leave(TvFormKeys.USER, it) },
        )
        Spacer(Modifier.height(12.dp))
        TvInputField(
            TvFormKeys.PASS, "密码", model.password, { model.password = it }, form,
            placeholder = "无密码可留空",
            keyboardType = KeyboardType.Password, ime = ImeAction.Done, mask = !form.show,
            error = model.badPassword,
            onIme = { imeNext(TvFormKeys.PASS) }, onLeave = { leave(TvFormKeys.PASS, it) },
        )

        val status = when {
            model.busy -> "登录中…"
            model.error != null -> model.error
            else -> null
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 24.dp, top = 12.dp)) {
            if (status != null) {
                BasicText(
                    status,
                    Modifier.testTag(if (model.error != null) "tv-login-fail" else "tv-login-busy"),
                    style = Guga.song(25.sp, FontWeight.SemiBold, if (model.error != null) colors.seal else colors.dim, lineHeight = 38.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        TvGroup("form-act", listOfNotNull(TvFormKeys.GO, TvFormKeys.QUICK.takeIf { model.quickAvailable }, TvFormKeys.SHOW, TvFormKeys.KBD))
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
            TvActionButton(TvFormKeys.GO, if (model.busy || model.probing) "登录中" else "登录", ::submit, icon = GuguIcon.LogIn, primary = true)
            if (model.quickAvailable) TvActionButton(TvFormKeys.QUICK, if (model.quickCode == null) "快速连接" else "取消快速连接", {
                form.editing = null
                if (model.quickCode == null) model.startQuick() else model.stopQuick()
            })
            TvActionButton(TvFormKeys.SHOW, if (form.show) "隐藏密码" else "显示密码", { form.show = !form.show })
            TvActionButton(TvFormKeys.KBD, if (form.kbd) "收起键盘" else "遥控器键盘", {
                form.editing = null
                if (!form.kbd) {

                    form.active = fields.firstOrNull { k ->
                        when (k) {
                            TvFormKeys.ADDR -> model.address.isEmpty()
                            TvFormKeys.USER -> model.username.isEmpty()
                            else -> model.password.isEmpty()
                        }
                    } ?: fields.last()
                }
                form.kbd = !form.kbd
            })
        }
        model.quickCode?.let { com.gugaart.ui.screens.login.QuickCodeView(it, 64.sp, 23.sp, Modifier.padding(start = 24.dp, top = 22.dp)) }
        val accounts = model.target?.accounts.orEmpty().takeIf { !adding }.orEmpty()
        if (accounts.isNotEmpty()) {
            TvSecHead("此服务器的账号", "SAVED", Modifier.padding(top = 34.dp), small = true)
            TvGroup("accounts", accounts.map { "account-${it.userId}" })
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (a in accounts) TvChip("account-${a.userId}", a.userName, a.userName == model.username, { model.target?.stored?.let { s -> model.switchTo(s, a) } })
            }
        } else groups.remove("accounts")
        val pub = if (!adding) model.publicUsers.filter { u -> accounts.none { it.userId == u.id || it.userName == u.name } } else emptyList()
        if (pub.isNotEmpty()) {
            TvSecHead("公开用户", "PUBLIC USERS", Modifier.padding(top = 28.dp), small = true)
            TvGroup("public-users", pub.map { "pub-${it.id}" })
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (u in pub) {
                    TvBlockFocus(
                        "pub-${u.id}",
                        {
                            model.pickPublicUser(u)
                            form.active = TvFormKeys.PASS
                            g.focus.request(TvFormKeys.PASS)
                        },
                        Modifier.testTag("tv-public-user"),
                        label = u.name,
                        kind = TvFocusKind.Row,
                    ) { focused ->
                        val selected = u.name == model.username
                        val ink = if (focused) colors.onInk else if (selected) colors.ink else colors.dim
                        Row(
                            Modifier
                                .height(58.dp)
                                .border(1.dp, if (focused) colors.ink else if (selected) colors.ink else colors.line)
                                .padding(start = 10.dp, end = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.size(38.dp).clip(CircleShape).border(1.dp, ink.copy(alpha = 0.4f), CircleShape), contentAlignment = Alignment.Center) {
                                CoverImage(u.avatarUrl, Modifier.fillMaxSize().clip(CircleShape)) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        BasicText(userGlyph(u.name), style = Guga.song(20.sp, FontWeight.Black, ink), maxLines = 1)
                                    }
                                }
                            }
                            BasicText(u.name, style = Guga.song(24.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } else groups.remove("public-users")
    }

    LaunchedEffect(form.kbd) { if (form.kbd) groups.enterWhenReady("kb-1", g.focus) }
}


@Composable
fun TvLoginHelp(model: LoginModel) {
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).testTag("tv-login-help")) {
        TvPhoneLogin(model)
        if (LocalGugaPrefs.current.showMascot) MascotPose(if (model.badPassword) "G15b" else "G15", 240.dp, label = if (model.badPassword) "密码错误" else "递钥匙")
    }
}





@Composable
private fun TvPhoneLogin(model: LoginModel) {
    val current by androidx.compose.runtime.rememberUpdatedState(model)
    val held = com.gugaart.ui.tv.phone.rememberPhoneHost(Unit) { live ->
        com.gugaart.ui.tv.phone.startPhoneForm(
            page = { com.gugaart.ui.tv.phone.PhonePage(current.target?.name?.takeIf { current.step == LoginStep.Login }) },
            submit = { f ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {

                    if (live()) submitFromPhone(current, f) else com.gugaart.ui.tv.phone.PhoneSites.CLOSED
                }
            },
        )
    }
    val url = held.host?.url ?: return
    com.gugaart.ui.tv.phone.TvPhoneCode(url, "手机扫码输入", Modifier.padding(bottom = 28.dp).testTag("tv-phone-login"), big = true)
}


internal suspend fun submitFromPhone(model: LoginModel, sent: com.gugaart.ui.tv.phone.PhoneForm): String? {

    var f = sent
    var draft: com.gugaart.ui.servers.ServerDraft? = null
    if (model.step != LoginStep.Login && sent.paste.isNotBlank()) {
        draft = com.gugaart.ui.servers.readServerText(sent.paste) ?: return com.gugaart.ui.servers.NO_SERVER_IN_TEXT
        f = sent.copy(
            address = sent.address.ifBlank { draft.addresses.first() },
            username = sent.username.ifBlank { draft.user.orEmpty() },
            password = sent.password.ifEmpty { draft.password.orEmpty() },
        )
    }
    if (f.username.isBlank()) return "请输入用户名"
    if (model.busy || model.probing) return "电视正在登录，请稍后重试"
    val urls = if (model.step == LoginStep.Login) {
        emptyList()
    } else {
        if (f.address.isBlank()) return "请输入服务器地址"
        if (model.step != LoginStep.Add) model.openAdd()

        if (draft != null) model.applyDraft(draft)
        model.editAddress(f.address)
        addressPlan(f.address)?.urls.orEmpty().ifEmpty { return "服务器地址无效" }
    }
    val before = model.done
    model.username = f.username
    model.password = f.password
    model.submitForm(urls)
    while (model.busy || model.probing) kotlinx.coroutines.delay(100)
    return if (model.done != before) null else (model.error ?: model.addError ?: "登录失败")
}





@Composable
private fun TvInputField(
    key: String,
    label: String,
    value: String,
    onChange: (String) -> Unit,
    form: TvFormState,
    placeholder: String,
    keyboardType: KeyboardType,
    ime: ImeAction,
    onIme: () -> Unit,
    onLeave: (TvDir) -> Unit,
    mask: Boolean = false,
    error: Boolean = false,
) {
    val colors = Guga.colors
    val editing = form.editing == key
    val caret = form.kbd && !editing && form.active == key
    val shownText = if (mask) "•".repeat(value.length) else value
    TvBlockFocus(
        key,
        { form.active = key; form.editing = key },
        Modifier
            .fillMaxWidth()
            .onFocusChanged { if (it.isFocused) form.active = key }
            .then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier)
            .drawBehind { if (!editing) drawLine(if (error) colors.seal else colors.line, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx()) },
        label = label,
        kind = TvFocusKind.Row,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Column(Modifier.fillMaxWidth().height(TvFormSpec.FIELD_H).padding(horizontal = 24.dp, vertical = 14.dp).testTag(if (editing) "tv-field-editing" else if (caret) "tv-field-active" else "tv-field")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(label, style = Guga.song(22.sp, color = if (focused) colors.onInk.copy(alpha = 0.75f) else colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                Spacer(Modifier.weight(1f))

            }
            Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(62.dp), contentAlignment = Alignment.CenterStart) {
                if (editing) {
                    TvEditText(value, onChange, mask, keyboardType, ime, onIme, onLeave = onLeave)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (value.isEmpty()) {
                            if (placeholder.isNotEmpty()) BasicText(placeholder, style = Guga.song(28.sp, color = if (focused) colors.onInk.copy(alpha = 0.55f) else colors.faint), maxLines = 1)
                        } else if (caret) {

                            BasicText(shownText.takeLast(20), style = Guga.numeral(46.sp, ink), maxLines = 1)
                        } else {

                            BasicText(shownText, Modifier.weight(1f, fill = false), style = Guga.numeral(46.sp, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (caret) Box(Modifier.padding(start = 6.dp).width(5.dp).height(50.dp).background(colors.seal))
                    }
                }
            }
        }
    }
}


@Composable
internal fun TvEditText(value: String, onChange: (String) -> Unit, mask: Boolean, keyboardType: KeyboardType, ime: ImeAction, onIme: () -> Unit, style: TextStyle = Guga.numeral(46.sp), onLeave: (TvDir) -> Unit) {
    val colors = Guga.colors
    val keyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    var tfv by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }

    val shown = if (tfv.text == value) tfv else TextFieldValue(value, TextRange(value.length))
    LaunchedEffect(Unit) {
        runCatching { requester.requestFocus() }
        keyboard?.show()
        TvLoginProbe.imeShows++
    }
    BasicTextField(
        shown,
        {
            tfv = it
            if (it.text != value) onChange(it.text)
        },
        Modifier
            .fillMaxWidth()
            .typingTarget()
            .focusRequester(requester)
            .onPreviewKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                when (e.key) {
                    Key.DirectionUp -> { if (down) onLeave(TvDir.Up); true }
                    Key.DirectionDown -> { if (down) onLeave(TvDir.Down); true }
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (down) {
                            val to = (shown.selection.end + if (e.key == Key.DirectionLeft) -1 else 1).coerceIn(0, shown.text.length)
                            tfv = shown.copy(selection = TextRange(to))
                        }
                        true
                    }

                    Key.DirectionCenter -> {
                        if (down) {
                            keyboard?.show()
                            TvLoginProbe.imeShows++
                        }
                        true
                    }
                    else -> false
                }
            }
            .testTag("tv-edit-text"),
        textStyle = style,
        singleLine = true,
        cursorBrush = SolidColor(colors.seal),
        visualTransformation = if (mask) PasswordVisualTransformation('•') else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ime, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onAny = { onIme() }),
    )
}
