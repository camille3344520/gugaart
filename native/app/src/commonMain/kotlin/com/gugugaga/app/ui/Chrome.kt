package com.gugugaga.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.isSearchPath
import com.gugugaga.app.platform.WindowControls
import com.gugugaga.app.session.AppSession
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.CircleVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.Popover
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.focusInset
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.focus.ROUTE_DEFAULT_KEY
import com.gugugaga.ds.focus.ZoneRestore
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.focus.focusZone
import androidx.compose.runtime.MutableState
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch







private fun Modifier.handOverToThePage(g: AppGraph): Modifier = composed {
    onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        if (e.key != Key.DirectionRight && e.key != Key.DirectionDown) return@onPreviewKeyEvent false
        g.focus.request(ROUTE_DEFAULT_KEY)
    }
}







internal fun Modifier.downIntoThePage(g: AppGraph): Modifier = composed {
    val scope = rememberCoroutineScope()
    var self by remember { mutableStateOf(false) }
    this
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown || e.key != Key.DirectionDown) return@onPreviewKeyEvent false
            val mem = g.focusMemory.recall(g.nav.current.key)
            val started = (mem != null && g.focus.isAttached(mem) && g.focus.request(mem)) || g.focus.request(ROUTE_DEFAULT_KEY)


            scope.launch {


                repeat(8) { n ->
                    delay(if (n == 0) 120L else 200L)
                    if (!self) return@launch
                    val mem2 = g.focusMemory.recall(g.nav.current.key)
                    if (n % 2 == 0) { if (!g.focus.request(ROUTE_DEFAULT_KEY)) g.enterPage?.invoke() }
                    else { if (!(mem2 != null && g.focus.isAttached(mem2) && g.focus.request(mem2))) g.enterPage?.invoke() }
                }
            }
            started || g.enterPage != null
        }
        .onFocusChanged { self = it.isFocused }
}









@Composable
fun CornerNav(
    nav: NavController,
    root: Boolean,
    signedOut: Boolean,
    scrolled: Boolean,
    menu: List<NavMenuEntry>,
    session: AppSession?,
    modifier: Modifier = Modifier,
    menuOpen: MutableState<Boolean>? = null,
    center: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val g = LocalGraph.current
    val ownOpen = remember { mutableStateOf(false) }
    var open by (menuOpen ?: ownOpen)
    val anchor = remember { SceneAnchor() }
    val back by animateFloatAsState(if (scrolled) 1f else 0f, tween(240), label = "cornerBack")


    val backing = if (d.isTv) Modifier else Modifier.drawBehind {
        if (back <= 0.01f || size.width <= 0f) return@drawBehind
        val padX = (if (d.isTv) d.r(0.7f) else d.r(0.5f)).toPx()
        val padY = (if (d.isTv) d.r(0.5f) else d.r(0.35f)).toPx()
        val r = CornerRadius(size.height / 2f + padY)
        val sz = Size(size.width + 2 * padX, size.height + 2 * padY)
        val fill = if (c.isDark) Color(16, 16, 20) else Color(246, 245, 243)
        drawRoundRect(fill.copy(alpha = (if (c.isDark) 0.7f else 0.84f) * back), topLeft = Offset(-padX, -padY), size = sz, cornerRadius = r)
        drawRoundRect(c.border.copy(alpha = c.border.alpha * back), topLeft = Offset(-padX, -padY), size = sz, cornerRadius = r, style = Stroke(1.dp.toPx()))
    }
    val gap = if (d.isTv) maxOf(d.space3, 12.dp) else d.space2


    val fieldOnThisRow = d.isTv && isSearchPath(nav.pathname) && windowDp().width >= WIDE_SEARCH_MIN_WIDTH
    Box(modifier.fillMaxWidth()) {


        FocusZoneScope(CORNER_ZONE) {


            Box(Modifier.fillMaxWidth().focusZone(CORNER_ZONE, ZoneRestore.Last)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(backing, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                        if (!root) {
                            CornerButton(
                                GuguIcon.ArrowLeft, "返回",
                                Modifier.focusKey("back").then(if (d.isTv) Modifier.downIntoThePage(g) else Modifier).then(if (fieldOnThisRow) Modifier.handOverToThePage(g) else Modifier),
                                testTag = "corner-back",
                            ) { nav.backOrHome() }
                        }
                    }
                    Row(backing, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                        if (!signedOut) {
                            if (trailing != null) Row(Modifier.downIntoTheContent(g), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) { trailing() }
                            CornerButton(GuguIcon.Menu, "主导航菜单", Modifier.focusKey("menu").then(if (d.isTv) Modifier.downIntoThePage(g) else Modifier).sceneAnchor(anchor), pressed = open, testTag = "corner-menu") { open = !open }
                            AccountButton(session, "corner-account", Modifier.focusKey("account").then(if (d.isTv) Modifier.downIntoThePage(g) else Modifier))
                        }
                    }
                }
                if (center != null && !signedOut) Box(Modifier.align(Alignment.Center).downIntoTheContent(g)) { center() }
            }
        }
        if (!signedOut) NavMenu(open, anchor, menu) { open = false }
    }
}







@Stable
class CornerSlots {
    var center by mutableStateOf<(@Composable () -> Unit)?>(null)
        internal set
    var trailing by mutableStateOf<(@Composable RowScope.() -> Unit)?>(null)
        internal set
    internal var centerOwner: Any? = null
    internal var trailingOwner: Any? = null
}

val LocalCornerSlots = staticCompositionLocalOf<CornerSlots?> { null }


@Composable
fun CornerCenter(content: @Composable () -> Unit) {
    val slots = LocalCornerSlots.current ?: return
    val latest by rememberUpdatedState(content)
    val token = remember { Any() }
    DisposableEffect(slots, token) {
        slots.centerOwner = token
        slots.center = { latest() }
        onDispose {
            if (slots.centerOwner === token) {
                slots.centerOwner = null
                slots.center = null
            }
        }
    }
}


@Composable
fun CornerTrailing(content: @Composable RowScope.() -> Unit) {
    val slots = LocalCornerSlots.current ?: return
    val latest by rememberUpdatedState(content)
    val token = remember { Any() }
    DisposableEffect(slots, token) {
        slots.trailingOwner = token
        slots.trailing = { latest() }
        onDispose {
            if (slots.trailingOwner === token) {
                slots.trailingOwner = null
                slots.trailing = null
            }
        }
    }
}





internal fun Modifier.downIntoTheContent(g: AppGraph): Modifier = composed {
    onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown || e.key != Key.DirectionDown) return@onPreviewKeyEvent false
        val mem = g.focusMemory.recall(g.nav.current.key)
        (mem != null && g.focus.isAttached(mem) && g.focus.request(mem)) || (g.enterPage?.invoke() == true)
    }
}


data class NavMenuEntry(val key: String, val label: String, val icon: GuguIcon?, val hint: String?, val onSelect: () -> Unit)

@Composable
private fun NavMenu(open: Boolean, anchor: SceneAnchor, entries: List<NavMenuEntry>, onDismiss: () -> Unit) {
    Popover(open, anchor, onDismiss) {
        for (e in entries) PopRow(e.label, e.icon, e.hint, testTag = "menu-${e.key}") {
            e.onSelect()
            onDismiss()
        }
    }
}


@Composable
fun PopRow(label: String, icon: GuguIcon?, hint: String? = null, danger: Boolean = false, testTag: String? = null, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(d.radiusSm)
    val fg = if (danger) c.onGlassDanger else c.text
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = d.ctlHSm)
            .pressGraphics(press)
            .clip(shape)

            .focusInset(press, shape, com.gugugaga.ds.components.rowFocusFill(c))
            .pressHighlight(press, shape, if (c.isDark) Color.White else Color.Black, 1f)
            .pressable(press, label = label, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .padding(horizontal = d.r(0.75f), vertical = d.r(0.5f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.7f)),
    ) {
        if (icon != null) Icon(icon, if (danger) c.onGlassDanger else c.onGlassDim, d.r(0.9375f * 1.2f))
        Text(label, Modifier.weight(1f), color = fg, weight = FontWeight.Medium, maxLines = 1)
        if (hint != null) KeyHint(hint)
    }
}


@Composable
fun KeyHint(text: String) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Text(
        text,
        Modifier
            .background(c.fill1, RoundedCornerShape(d.r(0.3f)))
            .border(1.dp, c.border, RoundedCornerShape(d.r(0.3f)))
            .padding(horizontal = d.r(0.4f), vertical = d.r(0.1f)),
        style = GuguTheme.type.caption.copy(fontSize = remSp(0.72f)),
        color = c.onGlassFaint, weight = FontWeight.SemiBold, maxLines = 1,
    )
}







@Composable
fun CornerButton(icon: GuguIcon, label: String, modifier: Modifier = Modifier, pressed: Boolean = false, testTag: String? = null, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val h = d.r(if (d.isTv) 3f else 2.5f)
    Box(
        modifier
            .size(h)
            .focusRing(press, CircleShape)
            .glass(if (d.isTv) MaterialName.Clear else MaterialName.Bar, h, press)
            .then(if (pressed) Modifier.background(c.accentSoft, CircleShape) else Modifier)
            .clip(CircleShape)
            .pressable(press, label = label, onClick = onClick)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, c.text, d.r(if (d.isTv) 1.6f else 1.35f), strokeWidth = 2f)
    }
}


@Composable
fun AccountButton(session: AppSession?, testTag: String = "account", modifier: Modifier = Modifier) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    val press = rememberPressState(PressKind.Button)
    val size = d.r(if (d.isTv) 3f else 2.75f)
    val name = session?.userName ?: "账号"
    Box(
        modifier
            .size(size)
            .sceneAnchor(anchor)
            .focusRing(press, CircleShape)
            .pressGraphics(press)
            .clip(CircleShape)
            .pressable(press, label = "账号菜单：$name", onClick = { open = !open })
            .testTag(testTag),
    ) { UserAvatar(name, size, picture = session?.avatarUrl(160), decorative = true) }
    Popover(open, anchor, onDismiss = { open = false }) {
        Column(Modifier.fillMaxWidth().padding(top = d.r(0.75f), bottom = d.r(0.75f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d.r(0.2f))) {
            UserAvatar(name, d.r(4.5f), picture = session?.avatarUrl(192), decorative = true)
            Text(name, Modifier.padding(top = d.r(0.4f)), weight = FontWeight.Bold, maxLines = 1, color = c.text)
            Text(session?.serverName ?: "", style = GuguTheme.type.caption, color = c.onGlassFaint, maxLines = 1)
        }
        PopRow("服务器与媒体库", GuguIcon.Server, testTag = "acct-servers") { open = false; g.nav.navigate(Route.Servers) }
        PopRow("切换账号 / 服务器", GuguIcon.ArrowLeftRight, testTag = "acct-switch") { open = false; g.nav.navigate(Route.Login(switch = true)) }
        PopRow("设置", GuguIcon.Settings, testTag = "acct-settings") { open = false; g.nav.navigate(Route.Settings()) }
        Box(Modifier.padding(horizontal = d.r(0.4f), vertical = d.r(0.3f)).fillMaxWidth().height(1.dp).background(c.hairline))
        PopRow("退出登录", GuguIcon.LogOut, danger = true, testTag = "acct-logout") { open = false; confirm = true }
    }
    Dialog(
        open = confirm,
        onDismiss = { if (!busy) confirm = false },
        title = "退出登录？",

        description = "退出后需要重新输入账号和密码，才能再次访问这台服务器。",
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
fun MobileFloat(
    nav: NavController,
    root: Boolean,
    session: AppSession?,
    topInset: Dp,
    modifier: Modifier = Modifier,
    center: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val d = GuguTheme.dimens
    Row(
        modifier.fillMaxWidth().padding(top = topInset + d.space3, start = d.space4, end = d.space4),
        horizontalArrangement = Arrangement.spacedBy(d.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (root) Spacer(Modifier.size(if (center != null) 40.dp else 1.dp))
        else GlassCircleButton(GuguIcon.ArrowLeft, "返回", { nav.backOrHome() }, Modifier.testTag("float-back"), variant = CircleVariant.Glass)
        if (center != null) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { center() } else Spacer(Modifier.weight(1f))
        if (trailing != null) trailing() else AccountButton(session, "float-account")
    }
}


@Composable
fun TitleBar(controls: WindowControls, modifier: Modifier = Modifier) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    controls.DragArea(modifier.fillMaxWidth().height(36.dp)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(d.r(0.75f)))
            Text("咕咕嘎嘎播放器", Modifier.weight(1f), style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.SemiBold, maxLines = 1)
            Row(Modifier.fillMaxHeight()) {
                TitleButton("最小化", Glyph.Minimize, testTag = "tb-min", onClick = controls::minimize)
                TitleButton(if (controls.maximized) "还原" else "最大化", if (controls.maximized) Glyph.Restore else Glyph.Maximize, testTag = "tb-max", onClick = controls::toggleMaximize)
                TitleButton("关闭", Glyph.Close, close = true, testTag = "tb-close", onClick = controls::close)
            }
        }
    }
}

private enum class Glyph { Minimize, Maximize, Restore, Close }

@Composable
private fun TitleButton(label: String, glyph: Glyph, close: Boolean = false, testTag: String, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val bg = if (hovered) (if (close) Color(0xFFD13438) else c.fill2) else Color.Transparent
    val fg = if (hovered && close) Color.White else if (hovered) c.text else c.textDim
    Box(
        Modifier
            .width(46.dp)
            .fillMaxHeight()
            .hoverable(source)
            .background(bg)
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val u = density
            val stroke = Stroke(1.2f * u)
            when (glyph) {
                Glyph.Minimize -> drawLine(fg, Offset(2.5f * u, size.height / 2), Offset(size.width - 2.5f * u, size.height / 2), 1.2f * u)
                Glyph.Maximize -> drawRoundRect(fg, Offset(2.5f * u, 2.5f * u), Size(size.width - 5f * u, size.height - 5f * u), CornerRadius(1.5f * u), stroke)
                Glyph.Restore -> {
                    drawRoundRect(fg, Offset(2.5f * u, 4.5f * u), Size(size.width - 6.5f * u, size.height - 7f * u), CornerRadius(1.2f * u), stroke)
                    drawRoundRect(fg, Offset(4.5f * u, 2.5f * u), Size(size.width - 6.5f * u, size.height - 7f * u), CornerRadius(1.2f * u), stroke)
                }
                Glyph.Close -> {
                    val a = 3f * u
                    drawLine(fg, Offset(a, a), Offset(size.width - a, size.height - a), 1.2f * u)
                    drawLine(fg, Offset(size.width - a, a), Offset(a, size.height - a), 1.2f * u)
                }
            }
        }
    }
}
