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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.screens.login.LoginModel
import com.gugaart.ui.screens.login.LoginStep
import com.gugaart.ui.screens.login.SAVED_WAIT_MS
import com.gugaart.ui.screens.login.SavedList
import com.gugaart.ui.screens.login.rememberLoginFlow
import com.gugaart.ui.screens.login.rememberSavedList
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugaart.ui.tv.tv
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.StoredServer
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon


val LocalTvLoginSink = staticCompositionLocalOf<((LoginModel) -> Unit)?> { null }


object TvLoginSpec {

    val LIST_W = 900.dp

    val SIDE_GAP = 74.dp
    val SIDE_ROW = 76.dp

    const val LIST_WAIT_MS = SAVED_WAIT_MS

    val MARK_ON_INK = com.gugaart.ui.theme.GugaColors.SEAL_ON_INK
}





fun tvServersEdge(from: String, dir: TvDir, has: (String) -> Boolean): String? = when (from) {
    "servers" -> when (dir) {
        TvDir.Right -> if (has("srv-ops")) "srv-ops" else TvGroups.STAY
        TvDir.Left -> null
        else -> TvGroups.STAY
    }
    "srv-ops" -> if (dir == TvDir.Left) "servers" else TvGroups.STAY
    else -> TvGroups.STAY
}










@Composable
fun TvLogin(today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val back = LocalBackDispatcher.current
    val model = rememberLoginFlow().model
    val groups = remember { TvGroups() }
    LocalTvLoginSink.current?.invoke(model)
    val session by g.session.session.collectAsState()
    val form = remember(model.step) { TvFormState().also { it.active = tvFormDefault(model.step, model.username) } }
    val servers = model.servers

    var side by remember { mutableStateOf<String?>(null) }
    var forgetting by remember { mutableStateOf<String?>(null) }





    val saved = rememberSavedList(model)
    val listReady = saved != SavedList.Waiting

    var pressesAtFallback by remember { mutableStateOf<Long?>(null) }
    val shell = LocalWideNav.current.tv

    val onTop = LocalOnTop.current
    LaunchedEffect(shell.addsServer, onTop) {
        if (onTop && shell.addsServer) {
            shell.addsServer = false
            model.openAdd()
        }
    }
    LaunchedEffect(model.step, listReady, servers?.size) {
        if (model.step != LoginStep.List) {
            groups.enterWhenReady("form", g.focus)
        } else if (listReady) {
            if (servers == null) {
                pressesAtFallback = g.focus.keyPresses
            } else {

                if (servers.isNotEmpty() && pressesAtFallback == g.focus.keyPresses) groups.forget("servers")
                pressesAtFallback = null
            }
            groups.enterWhenReady("servers", g.focus)
        }
    }
    val backToAdd = model.step == LoginStep.Login && model.found != null && model.target == model.found
    DisposableEffect(model.step, backToAdd, servers?.size) {
        val un = if (backToAdd || model.step != LoginStep.List) back.push {
            if (backToAdd) model.openAdd() else model.openList()
            true
        } else null
        onDispose { un?.invoke() }
    }
    val cur = groups.current
    LaunchedEffect(cur) {
        if (cur != null && cur.startsWith("server-")) side = cur.removePrefix("server-").takeIf { it != "add" }
        if (cur != "srv-forget") forgetting = null
    }


    fun press(k: String) {
        val fields = tvFormFields(model.step)
        when (k) {
            "shift" -> form.upper = !form.upper
            "show" -> form.show = !form.show
            "next" -> {
                val to = fields.getOrNull(fields.indexOf(form.active) + 1)
                if (to != null) form.active = to else model.submitForm(com.gugaart.ui.screens.login.addressPlan(model.address)?.urls.orEmpty())
            }
            else -> when (form.active) {
                TvFormKeys.ADDR -> model.editAddress(TvKeyboard.type(model.address, k, form.upper))
                TvFormKeys.USER -> model.username = TvKeyboard.type(model.username, k, form.upper)
                else -> model.password = TvKeyboard.type(model.password, k, form.upper)
            }
        }
    }

    val subs = remember { com.gugaart.ui.tvbox.TvBoxTvSubsState() }
    var typing by remember { mutableStateOf<String?>(null) }
    groups.edge = { from, dir ->
        when {

            model.step == LoginStep.List && from == "servers" && dir == TvDir.Left && subs.open -> {
                subs.close()
                TvGroups.STAY
            }
            model.step == LoginStep.List -> tvServersEdge(from, dir, groups::has)
            TvKeyboard.moveVertical(groups, g.focus, from, dir) -> TvGroups.STAY

            from.startsWith("kb-") -> {
                if (dir == TvDir.Left) g.focus.request(form.active)
                TvGroups.STAY
            }
            else -> tvFormEdge(from, dir, groups::has, form.kbd)
        }
    }

    TvGroupsRoot(groups, Modifier.testTag("tv-login-${model.step.name.lowercase()}")) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader(
                if (model.step == LoginStep.List) "服务器" else if (model.step == LoginStep.Add) "添加服务器" else "登录",
                if (model.step == LoginStep.List) "SERVERS" else "SIGN IN",
                today,
                trailing = servers?.takeIf { model.step == LoginStep.List && it.isNotEmpty() }?.let { "已保存 ${it.size} 台" },
            )
            if (model.step == LoginStep.List && !listReady) {

                groups.remove("servers")
                groups.remove("srv-ops")
            } else if (model.step == LoginStep.List) {
                val list = servers.orEmpty()
                val tvboxKeys = if (com.gugaart.tvbox.TvBoxFeature.enabled) com.gugaart.ui.tvbox.tvboxSubKeys(com.gugaart.ui.tvbox.TvBoxHub.subs, subs) else emptyList()
                TvGroup("servers", list.map { "server-${it.id}" } + "server-add" + tvboxKeys, horizontal = false)
                Row(Modifier.fillMaxSize().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 30.dp)) {

                    TvScrollColumn(Modifier.width(TvLoginSpec.LIST_W)) {

                        if (com.gugaart.ui.wide.LocalWideNav.current.sessionExpired && session == null) {
                            Row(Modifier.padding(bottom = 14.dp).testTag("tv-login-expired"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                if (LocalGugaPrefs.current.showMascot) MascotPose("G10", 96.dp, label = "登录已失效")
                                BasicText("登录已失效，收藏和进度仍保存在服务器上", style = Guga.song(26.sp, FontWeight.SemiBold, colors.seal, lineHeight = 40.sp), maxLines = 2)
                            }
                        }

                        if (saved.unknown) BasicText(
                            if (saved == SavedList.Failed) "已保存的服务器加载失败" else "正在加载已保存的服务器…",
                            Modifier.padding(start = 30.dp, bottom = 26.dp).testTag("login-saved-state"),
                            style = Guga.song(26.sp, color = if (saved == SavedList.Failed) colors.seal else colors.dim, lineHeight = 40.sp), maxLines = 1,
                        )
                        for ((i, s) in list.withIndex()) key(s.id) {
                            val ms = model.latency[s.id]
                            val current = session?.let { it.serverId == s.id || it.serverId == s.serverId } == true
                            val note = listOfNotNull(
                                when {
                                    model.entering == s.id -> "连接中…"
                                    current -> "已连接"
                                    ms == null -> "已保存"
                                    ms < 0 -> "无法连接"
                                    else -> "$ms ms"
                                },
                                s.accounts.joinToString("、") { it.userName }.takeIf { it.isNotEmpty() } ?: "暂无账号",
                            ).joinToString(" · ")

                            val marked = groups.currentGroup == "srv-ops" && groups.current?.let { groups.groupOf(it) } == "srv-ops" && (side ?: list.first().id) == s.id
                            TvServerRow("server-${s.id}", s.remark?.takeIf { it.isNotBlank() } ?: s.name, note, number = if (i < 9) "0${i + 1}" else "${i + 1}", default = i == 0, marked = marked) { model.enter(s) }
                        }
                        TvServerRow("server-add", "添加服务器", if (saved == SavedList.None) "Emby 或 Jellyfin · 地址、账号、密码" else "地址、账号、密码", icon = GuguIcon.Plus, default = list.isEmpty(), small = saved != SavedList.None) { model.openAdd() }
                        model.error?.let { BasicText(it, Modifier.padding(top = 24.dp), style = Guga.song(26.sp, color = colors.seal), maxLines = 2) }

                        if (com.gugaart.tvbox.TvBoxFeature.enabled) {
                            if (saved != SavedList.None || com.gugaart.ui.tvbox.TvBoxHub.subs.isNotEmpty()) Spacer(Modifier.height(30.dp))
                            com.gugaart.ui.tvbox.TvBoxTvSubs(subs, typing, { typing = it }, big = true, onEnter = {})
                        }
                    }
                    Spacer(Modifier.width(TvLoginSpec.SIDE_GAP))

                    val s = list.firstOrNull { it.id == side } ?: list.firstOrNull()
                    if (s != null) {
                        TvServerSide(
                            s, model,
                            current = session?.let { it.serverId == s.id || it.serverId == s.serverId } == true,
                            currentUser = session?.userId,
                            forgetting = forgetting == s.id,
                            onForget = {
                                if (forgetting == s.id) {
                                    forgetting = null
                                    side = null
                                    model.forget(s)
                                    groups.forget("servers")
                                    groups.enter("servers", g.focus)
                                } else forgetting = s.id
                            },
                        )
                    } else groups.remove("srv-ops")
                }
            } else {
                groups.remove("servers")
                groups.remove("srv-ops")
                Row(Modifier.fillMaxSize().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 30.dp)) {

                    TvLoginForm(model, form)
                    Spacer(Modifier.width(if (form.kbd) 94.dp else 110.dp))

                    if (form.kbd) {
                        TvKeyboardPad(
                            form.upper,
                            bottomLabel = { k ->
                                when (k) {
                                    "shift" -> if (form.upper) "小写" else "大写"
                                    "show" -> if (form.show) "隐藏密码" else "显示密码"
                                    "next" -> if (form.active == TvFormKeys.PASS) "登录" else "下一项"
                                    else -> TvKeyboard.BOTTOM_LABEL[k].orEmpty()
                                }
                            },
                            onKey = ::press,
                            hint = null,
                        )
                    } else {
                        for (r in 0..TvKeyboard.ROWS.size) groups.remove("kb-$r")
                        TvLoginHelp(model)
                    }
                }
            }
        }
    }
}


@Composable
private fun TvServerRow(key: String, name: String, note: String, number: String? = null, icon: GuguIcon? = null, default: Boolean, small: Boolean = false, marked: Boolean = false, onClick: () -> Unit) {
    val colors = Guga.colors
    TvBlockFocus(
        key, onClick,
        Modifier.fillMaxWidth().drawBehind {
            drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            if (marked) drawRect(colors.seal, Offset(0f, size.height * 0.25f), androidx.compose.ui.geometry.Size(6.dp.toPx(), size.height * 0.5f))
        },
        label = name, default = default,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(Modifier.fillMaxWidth().height(136.dp).padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(100.dp)) {
                if (number != null) BasicText(number, style = Guga.numeral(38.sp, if (focused) TvLoginSpec.MARK_ON_INK else colors.seal), maxLines = 1)
                else if (icon != null) Icon(icon, ink, 36.dp)
            }
            BasicText(name, Modifier.weight(1f), style = Guga.song(if (small) 36.sp else 54.sp, FontWeight.Black, ink, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(note, Modifier.padding(start = 20.dp), style = Guga.song(25.sp, color = if (focused) colors.onInk.copy(alpha = 0.7f) else colors.dim), maxLines = 1)
        }
    }
}





@Composable
private fun TvServerSide(s: StoredServer, model: LoginModel, current: Boolean, currentUser: String?, forgetting: Boolean, onForget: () -> Unit) {
    val colors = Guga.colors
    val ms = model.latency[s.id]
    val keys = s.accounts.map { "acct-${it.userId}" } + "srv-login" + "srv-forget"
    TvGroup("srv-ops", keys, horizontal = false)
    Column(Modifier.fillMaxWidth().padding(top = 20.dp).testTag("tv-server-side")) {
        TvSideHead(s.remark?.takeIf { it.isNotBlank() } ?: s.name, if (current) "CONNECTED" else if (ms != null && ms < 0) "OFFLINE" else "SAVED")
        TvSideFact(
            "状态",
            when {
                model.entering == s.id -> "连接中…"
                current -> "已连接"
                ms == null -> "测速中…"
                ms < 0 -> "无法连接"
                else -> "可连接 · $ms ms"
            },
        )
        TvSideFact("地址", "已保存")
        TvSideHead("此服务器的账号", "ACCOUNTS", Modifier.padding(top = 34.dp))
        for (a in s.accounts) key(a.userId) {
            val on = current && a.userId == currentUser
            TvSideRow("acct-${a.userId}", a.userName, if (on) "使用中" else "登录", mark = if (on) 2 else 1) { model.switchTo(s, a) }
        }
        TvSideRow("srv-login", "使用其他账号登录", null, icon = GuguIcon.Plus, chevron = true) { model.openLogin(model.targetOf(s), "") }
        TvSideRow("srv-forget", if (forgetting) "再按一次确定：移除" else "移除此服务器", if (forgetting) "账号一并移除" else null, icon = GuguIcon.X, danger = forgetting, onClick = onForget)
    }
}

@Composable
private fun TvSideHead(title: String, english: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Row(modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        BasicText("¶", style = Guga.numeral(34.sp, colors.seal), maxLines = 1)
        BasicText(title, Modifier.widthIn(max = 440.dp), style = Guga.song(34.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(english, style = Guga.numeral(20.sp, colors.seal, letterSpacing = 0.24.em), maxLines = 1)
        Box(Modifier.weight(1f).height(1.dp).background(colors.line))
    }
}

@Composable
private fun TvSideFact(label: String, value: String) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().height(58.dp).drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.width(140.dp), style = Guga.song(24.sp, color = colors.dim), maxLines = 1)
        BasicText(value, style = Guga.song(26.sp, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
private fun TvSideRow(key: String, name: String, note: String?, mark: Int = 0, icon: GuguIcon? = null, chevron: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val colors = Guga.colors
    TvBlockFocus(key, onClick, Modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }, label = name, kind = TvFocusKind.Row) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(Modifier.fillMaxWidth().height(TvLoginSpec.SIDE_ROW).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(48.dp)) {
                when {
                    mark == 2 -> Box(Modifier.size(18.dp).background(if (focused) TvLoginSpec.MARK_ON_INK else colors.seal))
                    mark == 1 -> Box(Modifier.size(18.dp).border(2.dp, ink))
                    icon != null -> Icon(icon, if (danger && !focused) colors.seal else ink, 26.dp)
                }
            }
            BasicText(name, Modifier.weight(1f), style = Guga.song(30.sp, FontWeight.Bold, if (danger && !focused) colors.seal else ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) BasicText(note, style = Guga.song(24.sp, color = if (focused) colors.onInk.copy(alpha = 0.7f) else colors.dim), maxLines = 1)
            if (chevron) Icon(GuguIcon.ChevronRight, ink.copy(alpha = 0.7f), 26.dp)
        }
    }
}
