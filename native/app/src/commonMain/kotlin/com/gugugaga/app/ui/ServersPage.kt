package com.gugugaga.app.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugugaga.app.media.landscapeUrl
import com.gugugaga.app.media.rememberRemoteImage
import com.gugugaga.app.nav.BrowseKind
import com.gugugaga.app.nav.Route
import com.gugugaga.app.platform.localUtcOffsetMs
import com.gugugaga.app.servers.LibraryCardModel
import com.gugugaga.app.servers.libraryCards
import com.gugugaga.app.servers.pickServerAccount
import com.gugugaga.app.servers.relativeTimeZh
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyException
import com.gugugaga.core.ServerMeta
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.describeCounts
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.metaFromCounts
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.components.LargeTitleHeader
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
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
import com.gugugaga.ds.theme.ThemeName
import com.gugugaga.ds.theme.ThemeScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch









@Composable
fun ServersPage() {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val scope = rememberCoroutineScope()
    val session by g.session.session.collectAsState()
    val saved = rememberSavedServers()
    val autoOpen = LocalAutoOpenAddServer.current
    var adding by remember { mutableStateOf(autoOpen) }
    var editing by remember { mutableStateOf<StoredServer?>(null) }
    var accountsOfId by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<StoredServer?>(null) }
    var confirmOut by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    val servers = saved?.servers


    var views by remember(session?.serverId, session?.userId) { mutableStateOf<List<BaseItemDto>?>(null) }
    var viewsError by remember(session?.serverId, session?.userId) { mutableStateOf<Throwable?>(null) }
    var viewsRetry by remember { mutableIntStateOf(0) }
    var meta by remember { mutableStateOf<Map<String, ServerMeta>>(emptyMap()) }
    LaunchedEffect(Unit) { meta = g.session.meta.loadAll() }
    LaunchedEffect(session?.serverId, session?.userId, viewsRetry) {
        val s = session ?: return@LaunchedEffect
        try {
            val list = s.client.getViewList()
            views = list
            viewsError = null
            val counts = try { s.client.getItemCounts() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (counts != null) {
                g.session.meta.save(s.serverId, metaFromCounts(counts, list.size, currentTimeMillis()))
                meta = g.session.meta.loadAll()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            viewsError = e
        }
    }


    var online by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    val probeKey = servers?.map { it.id to it.address.baseUrl }
    LaunchedEffect(probeKey, session?.serverId) {
        for (s in servers.orEmpty()) {
            if (s.id == session?.serverId) continue
            launch {
                val ok = try { g.session.testServer(s.address.baseUrl); true } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                online = online + (s.id to ok)
            }
        }
    }

    fun toastFail(e: Throwable) = g.toasts.show("切换失败", describeEmbyError(e), ToastTone.Danger)

    fun enter(server: StoredServer) {
        val account = pickServerAccount(server)
        if (server.id == session?.serverId) { g.nav.navigate(Route.Home); return }
        if (account == null) { g.nav.navigate(Route.Login(switch = true, server = apiBaseOf(server.address))); return }
        scope.launch {
            busyId = server.id
            try {
                g.session.switchAccount(server.id, account.userId)
                g.toasts.show("已切换服务器", "${server.name} · ${account.userName}", ToastTone.Success, durationMs = 2500)
                g.nav.navigate(Route.Home)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) g.nav.navigate(Route.Login(switch = true, server = apiBaseOf(server.address), user = account.userName))
                else toastFail(e)
            } finally {
                busyId = null
            }
        }
    }

    fun pickAccount(server: StoredServer, account: StoredAccount) {
        accountsOfId = null
        if (server.id == session?.serverId && account.userId == session?.userId) return
        scope.launch {
            busyId = server.id
            try {
                g.session.switchAccount(server.id, account.userId)
                g.toasts.show("已切换账号", "${account.userName} · ${server.name}", ToastTone.Success, durationMs = 2500)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) g.nav.navigate(Route.Login(switch = true, server = apiBaseOf(server.address), user = account.userName))
                else toastFail(e)
            } finally {
                busyId = null
            }
        }
    }

    Page(Modifier.testTag("servers")) {
        LargeTitleHeader("服务器", trailing = {
            GlassCircleButton(GuguIcon.Plus, "添加服务器", { adding = true }, Modifier.testTag("add-server"), size = d.r(2.5f))
        })

        Column(Modifier.fillMaxWidth().padding(top = if (d.isTv) d.r(1.5f) else 0.dp), verticalArrangement = Arrangement.spacedBy(d.space5)) {
            if (servers != null && servers.isEmpty()) {
                EmptyState(
                    GuguIcon.Server, "暂无服务器", description = "点击右上角按钮添加服务器",
                    action = { GlassButton("添加服务器", { adding = true }, variant = ButtonVariant.Prominent, icon = GuguIcon.Plus) },
                )
            } else if (servers != null) {

                CardGrid(Modifier.testTag("server-cards"), minCell = d.r(16f), fixedColumns = if (d.isPhone) 2 else null, gap = d.space3, gapY = d.space3, verticalPadding = 0.dp) {
                    for (s in servers) key(s.id) {
                        val isCurrent = s.id == session?.serverId
                        ServerCard(
                            server = s, current = isCurrent, busy = busyId == s.id,
                            online = if (isCurrent) true else online[s.id],
                            userName = if (isCurrent) session?.userName else pickServerAccount(s)?.userName,
                            syncText = relativeTimeZh(if (isCurrent) meta[s.id]?.syncedAt else (meta[s.id]?.syncedAt ?: s.lastUsedAt), currentTimeMillis(), ::localUtcOffsetMs),
                            countText = describeCounts(meta[s.id]),
                            onEnter = { enter(s) },
                            onAccounts = { accountsOfId = s.id },
                            onEdit = { editing = s },
                            onRemove = { removing = s },
                            onSignOut = { confirmOut = true },
                        )
                    }
                }
            }

            Column(Modifier.testTag("server-libraries")) {
                Text("当前服务器的媒体库", Modifier.padding(bottom = d.space3), style = GuguTheme.type.title, weight = FontWeight.Bold)
                val cards = libraryCards(views)
                when {
                    session == null -> EmptyState(GuguIcon.Server, "尚未登录", description = "进入一台服务器后，这里会列出它的媒体库。")
                    viewsError != null && cards.isEmpty() ->
                        EmptyState(GuguIcon.Server, "无法加载媒体库", description = describeEmbyError(viewsError!!), action = { GlassButton("重试", { viewsError = null; viewsRetry++ }) })
                    views == null -> LibraryGrid { repeat(4) { Skeleton(SkeletonVariant.Rect, Modifier.height(libraryCardHeight())) } }
                    cards.isEmpty() -> EmptyState(GuguIcon.Server, "没有可用的媒体库", description = "服务器上还没有媒体库，或当前账号没有访问权限。")
                    else -> LibraryGrid {
                        for (card in cards) key(card.id) {
                            LibraryCard(card, views?.firstOrNull { it.id == card.id }, onClick = { g.nav.navigate(Route.Library(card.id)) })
                        }
                        LibraryCard(null, null, plain = true, onClick = { g.nav.navigate(Route.Browse(BrowseKind.Favorites)) })
                    }
                }
            }
        }
    }

    AddServerFlow(adding) { adding = false }
    ServerEditDialog(editing) { editing = null }

    val accountsOf = servers?.firstOrNull { it.id == accountsOfId }
    Dialog(open = accountsOf != null, onDismiss = { accountsOfId = null }, title = accountsOf?.let { "${it.name} 的账号" } ?: "") {
        if (accountsOf != null) {
            SavedAccountsList(
                servers = listOf(accountsOf), active = saved?.active, busyKey = busyKey,
                onPick = { s, a -> pickAccount(s, a) },
                onPickServer = { s -> accountsOfId = null; g.nav.navigate(Route.Login(switch = true, server = apiBaseOf(s.address))) },
                onForgetAccount = { s, a -> g.session.forgetAccount(s.id, a.userId) },
                onForgetServer = { s -> g.session.forgetServer(s.id) },
            )
        }
    }
    val rm = removing
    Dialog(
        open = rm != null, onDismiss = { if (!working) removing = null }, title = "移除服务器？", narrow = true,
        description = rm?.let { "将移除「${it.name}」及其 ${it.accounts.size} 个已保存账号，并尝试注销这些账号的登录令牌。" },
        footer = {
            GlassButton("取消", { removing = null }, variant = ButtonVariant.Secondary, enabled = !working)
            GlassButton("移除", {
                val s = rm ?: return@GlassButton
                scope.launch {
                    working = true
                    try {
                        g.session.forgetServer(s.id)
                        g.session.meta.remove(s.id)
                        meta = g.session.meta.loadAll()
                    } finally {
                        working = false
                        removing = null
                    }
                }
            }, variant = ButtonVariant.Danger, loading = working, modifier = Modifier.testTag("confirm-remove-server"))
        },
    )
    Dialog(
        open = confirmOut, onDismiss = { if (!working) confirmOut = false }, title = "退出登录？", narrow = true,
        description = "将在服务器上注销本设备的登录令牌，并从本机移除该账号。",
        footer = {
            GlassButton("取消", { confirmOut = false }, variant = ButtonVariant.Secondary, enabled = !working)
            GlassButton("退出登录", {
                scope.launch {
                    working = true
                    try {
                        g.session.signOut()
                    } finally {
                        working = false
                        confirmOut = false
                    }
                }
            }, variant = ButtonVariant.Prominent, loading = working, modifier = Modifier.testTag("confirm-sign-out"))
        },
    )
}

@Composable
private fun libraryCardHeight(): Dp = GuguTheme.dimens.let { if (it.isTv) it.r(9.5f) else it.r(7.5f) }

@Composable
private fun LibraryGrid(content: @Composable () -> Unit) {
    val d = GuguTheme.dimens
    CardGrid(minCell = d.r(16f), fixedColumns = if (d.isPhone) 2 else null, gap = d.space3, gapY = d.space3, verticalPadding = 0.dp, content = content)
}




@Composable
private fun EmbyGlyph(size: Dp) {
    Canvas(Modifier.size(size)) {
        scale(this.size.minDimension / 32f, pivot = Offset.Zero) {
            drawPath(Path().apply { moveTo(16f, 2.5f); lineTo(29.5f, 16f); lineTo(16f, 29.5f); lineTo(2.5f, 16f); close() }, Color(0xFF52B54B))
            drawPath(Path().apply { moveTo(13f, 10.5f); lineTo(13f, 21.5f); lineTo(22f, 16f); close() }, Color.White)
        }
    }
}







@Composable
private fun ServerCard(
    server: StoredServer,
    current: Boolean,
    busy: Boolean,
    online: Boolean?,
    userName: String?,
    syncText: String,
    countText: String,
    onEnter: () -> Unit,
    onAccounts: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onSignOut: () -> Unit,
) {
    val d = GuguTheme.dimens
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    Box(Modifier.fillMaxWidth().testTag("server-card-${server.id}"), propagateMinConstraints = true) {
        ThemeScope(ThemeName.Dark) {
            val shape = RoundedCornerShape(d.radiusLg)
            val press = rememberPressState(PressKind.Card)
            val name = if (!server.remark.isNullOrEmpty()) "${server.name}（${server.remark}）" else server.name
            val sub = listOf(userName ?: "未登录", countText).filter { it.isNotEmpty() }.joinToString(" · ")
            Box(
                Modifier.fillMaxWidth().height(libraryCardHeight()).alpha(if (busy) 0.7f else 1f).focusRing(press, shape).pressGraphics(press).clip(shape)
                    .background(Color(0xFF17191A))
                    .background(Brush.linearGradient(listOf(Color(86, 140, 84).copy(alpha = 0.34f), Color(40, 62, 40).copy(alpha = 0.5f))))
                    .border(if (current) 1.5.dp else 1.dp, Color.White.copy(alpha = if (current) 0.55f else 0.14f), shape),
            ) {

                Column(
                    Modifier.fillMaxSize().pressable(press, label = "$name，${if (current) "当前服务器" else "点击切换"}", onClick = onEnter).padding(horizontal = d.r(0.75f), vertical = d.r(0.65f)),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.size(d.r(2.1f)).background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(d.r(0.6f))), contentAlignment = Alignment.Center) { EmbyGlyph(d.r(1.5f)) }
                    Column {
                        Text(name, color = Color.White, weight = FontWeight.Bold, maxLines = 1)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.3f))) {
                            StatusDot(online)
                            Text(sub, style = GuguTheme.type.caption, color = Color.White.copy(alpha = 0.72f), maxLines = 1, modifier = Modifier.weight(1f, fill = false).testTag("server-user-${server.id}"))
                        }
                    }
                }

                androidx.compose.runtime.CompositionLocalProvider(
                    com.gugugaga.ds.glass.LocalGlassNested provides true,
                    com.gugugaga.ds.glass.LocalGlassNestedFill provides Color.White.copy(alpha = 0.14f),
                ) {
                    IconButton(
                        GuguIcon.Ellipsis, "更多操作：${server.name}", { menuOpen = !menuOpen },
                        Modifier.align(Alignment.TopEnd).padding(d.r(0.5f)).sceneAnchor(anchor).testTag("server-more-${server.id}"), size = ButtonSize.Sm,
                    )
                }
            }
        }
        val accounts = server.accounts.size
        Menu(
            menuOpen, anchor, { menuOpen = false },
            buildList {
                add(MenuItem(if (current) "回到首页" else "进入服务器", onEnter, icon = if (current) GuguIcon.House else GuguIcon.LogIn, testTag = "server-enter-${server.id}"))
                add(MenuItem(if (accounts > 1) "账号（$accounts 个）" else "账号", onAccounts, icon = GuguIcon.Users, testTag = "server-accounts-${server.id}"))
                add(MenuItem("线路与地址", onEdit, icon = GuguIcon.Globe, testTag = "server-lines-${server.id}"))
                if (current) add(MenuItem("退出登录", onSignOut, icon = GuguIcon.LogOut, testTag = "server-signout-${server.id}"))
                add(MenuItem("删除服务器", onRemove, icon = GuguIcon.Trash, danger = true, testTag = "server-remove-${server.id}"))
            },
        )
    }
}


@Composable
private fun StatusDot(online: Boolean?) {
    val d = GuguTheme.dimens
    val on = Color(0xFF34C759)
    val color = when (online) { null -> Color.White.copy(alpha = 0.45f); true -> on; false -> Color(0xFFFF453A) }
    Box(
        Modifier.testTag(if (online == null) "dot-checking" else if (online) "dot-on" else "dot-off")

            .semantics { contentDescription = when (online) { null -> "检测中"; true -> "在线"; false -> "离线" } }
            .then(if (online == true) Modifier.border(3.dp, on.copy(alpha = 0.28f), CircleShape) else Modifier)
            .size(d.r(0.55f)).background(color, CircleShape),
    )
}







@Composable
private fun LibraryCard(card: LibraryCardModel?, view: BaseItemDto?, onClick: () -> Unit, plain: Boolean = false) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val session by g.session.session.collectAsState()
    val shape = RoundedCornerShape(d.radiusLg)
    val press = rememberPressState(PressKind.Card)
    val title = card?.name ?: "收藏"
    val sub = if (card != null) listOfNotNull(card.kindLabel, card.countLabel).joinToString(" · ") else "全部媒体库"
    val image = rememberRemoteImage(if (!plain && view != null) session?.client?.urlContext?.let { ctx -> com.gugugaga.app.media.libraryOwnCoverUrl(ctx, view, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Cover)) ?: landscapeUrl(ctx, view, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Cover)) } else null)
    val fg = if (plain) c.text else Color.White
    Box(
        Modifier.fillMaxWidth().height(libraryCardHeight()).focusRing(press, shape).pressGraphics(press).clip(shape)
            .background(if (plain) c.fill1 else c.fill2).border(1.dp, c.border, shape)
            .pressable(press, label = "$title，$sub", onClick = onClick).testTag(if (plain) "server-lib-favorites" else "server-lib-${card?.id}"),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (!plain && image != null) ArtImage(image, title, Modifier.fillMaxSize())
        Row(
            Modifier.fillMaxWidth().then(if (plain) Modifier else Modifier.background(Color(12, 12, 15).copy(alpha = 0.62f))).padding(horizontal = d.r(0.75f), vertical = d.r(0.65f)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.6f)),
        ) {
            Box(Modifier.size(d.r(1.9f)).background(if (plain) c.fill2 else Color.White.copy(alpha = 0.16f), RoundedCornerShape(d.r(0.6f))), contentAlignment = Alignment.Center) {
                Icon(if (card != null) libraryGlyph(card.kind) else GuguIcon.Heart, fg, d.r(1.05f))
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = fg, weight = FontWeight.Bold, maxLines = 1)
                Text(sub, style = GuguTheme.type.caption, color = if (plain) c.textDim else Color.White.copy(alpha = 0.72f), maxLines = 1)
            }
            Icon(GuguIcon.ChevronRight, fg.copy(alpha = 0.7f), d.r(1.1f))
        }
    }
}
