package com.gugugaga.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.NavKeys
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.navKeyForPath
import com.gugugaga.app.nav.parseRoute
import com.gugugaga.app.nav.pathForNavKey
import com.gugugaga.app.platform.WindowControls
import com.gugugaga.app.session.AppSession
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuEntry
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.MenuStyle
import com.gugugaga.ds.components.PopoverAlign
import com.gugugaga.ds.components.SidePanel
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.glass.ContentBackdrop
import com.gugugaga.ds.glass.LocalContentBackdrop
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.focusInset
import com.gugugaga.ds.components.rowFocusFill
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.launch




















val DESKTOP_BAR_H: Dp = 52.dp


val BAR_CIRCLE_D: Dp = 36.dp
val BAR_GAP: Dp = 12.dp


@Stable
class DesktopBarState {
    var pageActions by mutableStateOf<(@Composable RowScope.() -> Unit)?>(null)
    var center by mutableStateOf<(@Composable () -> Unit)?>(null)
    internal var owner: Any? = null
    internal var centerOwner: Any? = null
}

val LocalDesktopBar = staticCompositionLocalOf<DesktopBarState?> { null }


@Composable
fun DesktopBarActions(content: @Composable RowScope.() -> Unit) {
    val bar = LocalDesktopBar.current ?: return
    val latest by rememberUpdatedState(content)
    val token = remember { Any() }
    DisposableEffect(bar, token) {
        bar.owner = token
        bar.pageActions = { latest() }
        onDispose {
            if (bar.owner === token) {
                bar.owner = null
                bar.pageActions = null
            }
        }
    }
}






@Composable
fun DesktopBarCenter(content: @Composable () -> Unit) {
    val bar = LocalDesktopBar.current ?: return
    val latest by rememberUpdatedState(content)
    val token = remember { Any() }
    DisposableEffect(bar, token) {
        bar.centerOwner = token
        bar.center = { latest() }
        onDispose {
            if (bar.centerOwner === token) {
                bar.centerOwner = null
                bar.center = null
            }
        }
    }
}


internal data class SideEntry(val key: String, val label: String, val icon: GuguIcon?, val hint: String?, val onSelect: () -> Unit)

@Composable
internal fun DesktopTopBar(
    nav: NavController,
    root: Boolean,
    signedOut: Boolean,
    scrolled: Boolean,
    immersive: Boolean,
    title: String?,
    entries: List<NavMenuEntry>,
    session: AppSession?,
    controls: WindowControls?,
    contentBackdrop: ContentBackdrop?,
    sideOpen: MutableState<Boolean>,
    pageActions: (@Composable RowScope.() -> Unit)?,
    barCenter: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = GuguTheme.colors
    val g = LocalGraph.current



    val shadeOn by animateFloatAsState(if (immersive && !scrolled) 1f else 0f, tween(240), label = "barShade")
    val pathname = nav.pathname
    val current = navKeyForPath(pathname)
    val center = barCenter
    val bar: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().height(DESKTOP_BAR_H)) {

            if (shadeOn > 0.01f) {
                Box(
                    Modifier.fillMaxWidth().requiredHeight(DESKTOP_BAR_H + 28.dp).graphicsLayer { alpha = shadeOn }
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.82f),
                                0.45f to Color.Black.copy(alpha = 0.64f),
                                0.75f to Color.Black.copy(alpha = 0.30f),
                                1.0f to Color.Transparent,
                            )
                        ).testTag("bar-shade"),
                )
            }

            Row(Modifier.align(Alignment.CenterStart).padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(BAR_GAP), verticalAlignment = Alignment.CenterVertically) {
                if (!signedOut) BarCircle(GuguIcon.PanelLeft, "侧栏", { sideOpen.value = !sideOpen.value }, Modifier.testTag("corner-menu"), pressed = sideOpen.value)
                if (!root) BarCircle(GuguIcon.ChevronLeft, "返回", { nav.backOrHome() }, Modifier.testTag("corner-back"))
                if (!root && current != NavKeys.HOME && !signedOut) BarCircle(GuguIcon.House, "首页", { nav.navigate(Route.Home) }, Modifier.testTag("bar-home"))
                if (title != null && (current == NavKeys.HOME || nav.route is Route.Home)) Text(title, Modifier.padding(start = 8.dp).widthIn(max = 220.dp).testTag("bar-title"), color = c.text, weight = FontWeight.SemiBold, maxLines = 1)
            }

            if (center != null && !signedOut) Box(Modifier.align(Alignment.Center)) { center() }

            Row(Modifier.align(Alignment.CenterEnd).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.padding(end = 16.dp), horizontalArrangement = Arrangement.spacedBy(BAR_GAP), verticalAlignment = Alignment.CenterVertically) {


                    if (!signedOut) {
                        BarCircle(GuguIcon.Search, "搜索", { nav.navigate(Route.Search()); g.requestSearchFocus() }, Modifier.testTag("bar-search"))
                        BarCircle(GuguIcon.Heart, "收藏", { nav.navigate(parseRoute(pathForNavKey(NavKeys.FAVORITES))) }, Modifier.testTag("bar-favorites"))
                    }
                    if (pageActions != null) pageActions()
                    else if (!signedOut) {
                        BarCircle(GuguIcon.RefreshCw, "刷新", {
                            g.queries.invalidateAll()
                            g.toasts.show("正在刷新", null, ToastTone.Info, durationMs = 1500)
                        }, Modifier.testTag("bar-refresh"))
                    }
                    if (!signedOut) AccountButton(session)
                }
                if (controls != null && !controls.fullscreen) WindowButtons(controls)
            }
        }
    }
    Box(modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalContentBackdrop provides contentBackdrop) {
            if (controls != null) controls.DragArea(Modifier.fillMaxWidth().height(DESKTOP_BAR_H)) { bar() } else bar()
        }
        if (!signedOut) DesktopSidebar(sideOpen.value, entries, current) { sideOpen.value = false }
    }
}


internal const val BAR_HOVER_ALPHA = 0.16f





@Composable
internal fun BarCircle(icon: GuguIcon, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, pressed: Boolean = false, face: (@Composable () -> Unit)? = null) {
    val c = GuguTheme.colors
    val press = rememberPressState(PressKind.Button)

    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        modifier.size(BAR_CIRCLE_D).hoverable(source).focusRing(press, CircleShape).glass(MaterialName.Clear, BAR_CIRCLE_D, press)
            .then(if (pressed) Modifier.background(c.accentSoft, CircleShape) else Modifier)
            .then(if (hovered && !pressed) Modifier.background(Color.White.copy(alpha = BAR_HOVER_ALPHA), CircleShape) else Modifier)
            .pressable(press, label = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { if (face != null) face() else Icon(icon, c.text, 18.dp, strokeWidth = 2f) }
}


@Composable
private fun AccountButton(session: AppSession?) {
    val g = LocalGraph.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    val name = session?.userName ?: "账号"


    BarCircle(
        GuguIcon.UserRound, "账号菜单：$name", { open = !open }, Modifier.sceneAnchor(anchor).testTag("corner-account"), pressed = open,
        face = { UserAvatar(name, BAR_CIRCLE_D - 6.dp, picture = session?.avatarUrl(96), decorative = true, interactive = false) },
    )
    val items: List<MenuEntry> = listOf(
        MenuItem("$name · ${session?.serverName ?: ""}".trimEnd(' ', '·'), {}, enabled = false),
        MenuSeparator,
        MenuItem("服务器与媒体库", { g.nav.navigate(Route.Servers) }, testTag = "acct-servers"),
        MenuItem("切换账号 / 服务器", { g.nav.navigate(Route.Login(switch = true)) }, testTag = "acct-switch"),
        MenuItem("设置", { g.nav.navigate(Route.Settings()) }, testTag = "acct-settings"),
        MenuSeparator,
        MenuItem("退出登录", { confirm = true }, danger = true, testTag = "acct-logout"),
    )
    Menu(open, anchor, { open = false }, items, style = MenuStyle.Cascade, align = PopoverAlign.End)
    Dialog(
        open = confirm,
        onDismiss = { if (!busy) confirm = false },
        title = "退出登录？",
        description = "将在服务器上注销本设备的登录令牌，并从本机移除该账号。",
        narrow = true,
        footer = {


            GlassButton("取消", { confirm = false }, variant = ButtonVariant.Secondary, enabled = !busy)
            GlassButton("退出登录", {
                scope.launch {
                    busy = true
                    try {
                        g.session.signOut()
                        g.toasts.show("已退出登录", tone = ToastTone.Info)
                    } finally {
                        busy = false
                        confirm = false
                    }
                }
            }, variant = ButtonVariant.Prominent, loading = busy, modifier = Modifier.testTag("acct-logout-confirm"))
        },
    )
}







@Composable
private fun DesktopSidebar(open: Boolean, entries: List<NavMenuEntry>, current: String?, onDismiss: () -> Unit) {
    val c = GuguTheme.colors
    SidePanel(open, onDismiss, Modifier.testTag("sidebar"), top = DESKTOP_BAR_H - 12.dp, width = 240.dp, inset = 12.dp) {
        for (e in entries) {
            if (e.key == NavKeys.SETTINGS) Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).height(1.dp).background(c.hairline))
            SideRow(e, active = e.key == current) {
                e.onSelect()
                onDismiss()
            }
        }
    }
}

@Composable
private fun SideRow(e: NavMenuEntry, active: Boolean, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp)
            .then(if (active) Modifier.background(if (c.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.07f), shape) else Modifier)
            .clip(shape)
            .focusInset(press, shape, rowFocusFill(c))
            .pressHighlight(press, shape, if (c.isDark) Color.White else Color.Black, 1f)
            .semantics { selected = active }
            .pressable(press, label = e.label, onClick = onClick)
            .testTag("menu-${e.key}")
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (e.icon != null) Icon(e.icon, if (active) c.text else c.onGlassDim, 18.dp, strokeWidth = 2f)
        Text(e.label, Modifier.weight(1f), color = c.text, weight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
        if (e.hint != null) KeyHint(e.hint)
    }
}









internal val WIN_KEY_W: Dp = 40.dp
private val WIN_DISC_D: Dp = 36.dp
private val WIN_GLYPH_D: Dp = 14.dp

@Composable
internal fun WindowButtons(controls: WindowControls, modifier: Modifier = Modifier, height: Dp = DESKTOP_BAR_H, onArt: Boolean = false) {
    Row(modifier.height(height)) {
        WinButton("最小化", WinGlyph.Minimize, "tb-min", onArt, controls::minimize)
        WinButton(if (controls.maximized) "还原" else "最大化", if (controls.maximized) WinGlyph.Restore else WinGlyph.Maximize, "tb-max", onArt, controls::toggleMaximize)
        WinButton("关闭", WinGlyph.Close, "tb-close", onArt, controls::close, close = true)
    }
}

private enum class WinGlyph { Minimize, Maximize, Restore, Close }

@Composable
private fun WinButton(label: String, glyph: WinGlyph, testTag: String, onArt: Boolean, onClick: () -> Unit, close: Boolean = false) {
    val c = GuguTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()

    val disc = when {
        hovered && close -> Color(0xFFD13438)
        hovered -> if (c.isDark || onArt) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.07f)
        else -> Color.Transparent
    }


    val fg = if (com.gugugaga.ds.theme.LocalHideContent.current) Color.Transparent else if (hovered && close) Color.White else if (onArt) Color.White else c.text
    Box(
        Modifier.width(WIN_KEY_W).fillMaxHeight().hoverable(source)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }.testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(WIN_DISC_D).background(disc, CircleShape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(WIN_GLYPH_D)) {
                val u = density
                val stroke = Stroke(1.5f * u)
                when (glyph) {
                    WinGlyph.Minimize -> drawLine(fg, Offset(2.5f * u, size.height / 2), Offset(size.width - 2.5f * u, size.height / 2), 1.5f * u)
                    WinGlyph.Maximize -> drawRoundRect(fg, Offset(2.5f * u, 2.5f * u), Size(size.width - 5f * u, size.height - 5f * u), CornerRadius(1.5f * u), stroke)
                    WinGlyph.Restore -> {
                        drawRoundRect(fg, Offset(2.5f * u, 4.5f * u), Size(size.width - 6.5f * u, size.height - 7f * u), CornerRadius(1.2f * u), stroke)
                        drawRoundRect(fg, Offset(4.5f * u, 2.5f * u), Size(size.width - 6.5f * u, size.height - 7f * u), CornerRadius(1.2f * u), stroke)
                    }
                    WinGlyph.Close -> {
                        val a = 3f * u
                        drawLine(fg, Offset(a, a), Offset(size.width - a, size.height - a), 1.5f * u)
                        drawLine(fg, Offset(size.width - a, a), Offset(a, size.height - a), 1.5f * u)
                    }
                }
            }
        }
    }
}
