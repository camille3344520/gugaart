package com.gugaart.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.Today
import com.gugaart.ui.data.Rules
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.glass.GlassModel
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.glass.glassThemeHere
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.IndicatorMath
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.physics.rememberSlidingIndicator
import com.gugugaga.ds.theme.LocalOnGlass
import kotlin.math.abs
import kotlin.math.roundToInt


object DeskNavSpec {

    const val TAB = 7.6f
    const val PAD = 0.4f


    const val GAP = 1.2f
}











@Composable
fun DesktopChrome(route: Route, today: Today, modifier: Modifier = Modifier) {
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val colors = Guga.colors
    val density = LocalDensity.current
    val session by g.session.session.collectAsState()

    val active = nav.activeTab(route) ?: if (route is Route.Library) WideTab.Libs else null
    val tabs = WideTab.entries
    val index = active?.let { tabs.indexOf(it) } ?: -1
    val ind = rememberSlidingIndicator(index.coerceAtLeast(0).toFloat(), tabs.size)
    LaunchedEffect(index) { if (index >= 0 && ind.targetValue != index.toFloat()) ind.animateTo(index.toFloat()) }
    val select: (WideTab) -> Unit = { tab ->
        nav.tab = tab
        if (route != Route.Home) g.nav.reset(Route.Home)
    }
    val selectNow = rememberUpdatedState(select)
    val indexNow = rememberUpdatedState(index)




    var chromeFocus by remember { mutableStateOf(false) }
    val sink = remember { FocusRequester() }
    val typing = g.isTyping
    val playing = g.nav.route is Route.Play



    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(g, typing, windowFocused, playing) { if (windowFocused) g.deps.player?.shortcutKeys(!typing) }
    DisposableEffect(g) { onDispose { g.deps.player?.shortcutKeys(false) } }
    LaunchedEffect(route, nav.tab, chromeFocus, DesktopFocus.pages, typing, playing) {
        if (!chromeFocus && !DesktopFocus.pages && !typing && !playing) {
            withFrameNanos { }
            if (!chromeFocus && !DesktopFocus.pages && !g.isTyping && g.nav.route !is Route.Play) runCatching { sink.requestFocus() }
        }
    }
    Box(

        Modifier.fillMaxSize().deafWhilePlaying().onFocusChanged { chromeFocus = it.hasFocus }
            .focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Next) DesktopFocus.page?.requestFocus() } }.focusGroup()
            .desktopKeys(),
    ) {
        Box(Modifier.size(1.dp).focusRequester(sink).focusable().testTag("desktop-key-sink"))
        Row(
            modifier
                .fillMaxWidth()
                .padding(top = Guga.rem(DesktopSpec.MASTHEAD_TOP + DesktopSpec.MASTHEAD + DesktopSpec.NAV_GAP))
                .height(Guga.rem(DesktopSpec.NAV))
                .padding(horizontal = Guga.dimens.margin)
                .testTag("desktop-nav-row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalOnGlass provides true) {

                if (g.nav.canGoBack) {
                    GlassCircle("返回", "desktop-back", onClick = { g.nav.backOrHome() }) { Icon(GuguIcon.ChevronLeft, colors.ink, Guga.rem(1.8f)) }
                    Spacer(Modifier.width(Guga.rem(DeskNavSpec.GAP)))
                }
                val barPress = rememberPressState(PressKind.TabBar)

                if (route !is Route.Search) Box(Modifier.fillMaxHeight().glass(MaterialName.Bar, Guga.rem(2.2f), barPress).padding(Guga.rem(DeskNavSpec.PAD)).testTag("desktop-nav")) {
                    val tabW = Guga.rem(DeskNavSpec.TAB)
                    Box(
                        Modifier.fillMaxHeight().width(tabW * tabs.size).pointerInput(tabs.size, ind) {
                            val slop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val tabPx = size.width.toFloat() / tabs.size
                                val last = (tabs.size - 1).toFloat()
                                ind.press()
                                var dragging = false
                                var value = ind.targetValue
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    if (!dragging && abs(ch.position.x - down.position.x) > slop) dragging = true
                                    if (dragging) {
                                        value = (ch.position.x / tabPx - 0.5f).coerceIn(0f, last)
                                        ind.animateTo(value)
                                        ch.consume()
                                    }
                                }
                                ind.release()
                                if (dragging) {
                                    val target = value.roundToInt().coerceIn(0, tabs.size - 1)
                                    ind.animateTo(target.toFloat())
                                    if (target != indexNow.value) selectNow.value(tabs[target])
                                }
                            }
                        },
                    ) {
                        val expandX = with(density) { PressConfig.INDICATOR_EXPAND_X_DP.dp.toPx() }
                        val expandY = with(density) { PressConfig.INDICATOR_EXPAND_Y_DP.dp.toPx() }

                        Box(
                            Modifier
                                .offset { IntOffset((tabW * ind.value).roundToPx(), 0) }
                                .graphicsLayer {
                                    ind.applyTo(this, expandX, expandY)
                                    alpha = if (index >= 0) 1f else 0f
                                }
                                .width(tabW)
                                .fillMaxHeight()
                                .glass(GlassModel.restingLens(glassThemeHere()), Guga.rem(1.8f))
                                .testTag("desktop-tab-lens"),
                        )
                        Row(Modifier.fillMaxSize()) {
                            for ((i, tab) in tabs.withIndex()) {
                                val on = i == index
                                val press = rememberPressState()
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .width(tabW)
                                        .graphicsLayer {
                                            val s = IndicatorMath.magnification(ind.lift, IndicatorMath.proximity(ind.value - i))
                                            scaleX = s
                                            scaleY = s
                                        }
                                        .semantics { selected = on }
                                        .deskFocusRing(press, inside = true)
                                        .pressable(press, role = Role.Tab, label = tabLabel(tab)) { if (!on || route != Route.Home) select(tab) }
                                        .testTag(if (on) "desktop-tab-on" else "desktop-tab-off"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        BasicText(tabLabel(tab), style = Guga.song(rsp(1.5f), if (on) FontWeight.Black else FontWeight.Bold, colors.ink.copy(alpha = if (on) 1f else 0.74f), letterSpacing = 0.16.em), maxLines = 1)

                                        val dot = !on && tab == com.gugaart.ui.wide.WideTab.Me && com.gugaart.ui.screens.me.RankBoard.unseen
                                        Box(Modifier.padding(top = Guga.rem(0.3f)).size(Guga.rem(0.4f)).then(if (on) Modifier.background(colors.spot, CircleShape) else if (dot) Modifier.background(colors.seal, CircleShape).testTag("desktop-tab-me-dot") else Modifier))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))

                val searchPress = rememberPressState()
                Row(
                    Modifier
                        .fillMaxHeight()
                        .deskFocusRing(searchPress, inside = true)
                        .glass(MaterialName.Bar, Guga.rem(2.2f), searchPress)
                        .pressable(searchPress, label = "搜索") { DesktopKeys.openSearch(g) }
                        .padding(start = Guga.rem(1.4f), end = Guga.rem(1.6f))
                        .testTag("desktop-search"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.9f)),
                ) {
                    Icon(GuguIcon.Search, colors.ink, Guga.rem(1.7f), strokeWidth = if (route is Route.Search) 2.6f else 2f)
                    BasicText("搜索", style = Guga.song(rsp(1.4f), FontWeight.SemiBold, letterSpacing = 0.1.em), maxLines = 1)
                    BasicText(DesktopCommand.Search.hint(LocalDesktopHost.current.modifier) ?: "Ctrl K", style = Guga.numeral(rsp(1.15f), colors.ink.copy(alpha = 0.7f), letterSpacing = 0.04.em), maxLines = 1)
                }
                Spacer(Modifier.width(Guga.rem(DeskNavSpec.GAP)))

                DesktopServerMenu.Pill()
                Spacer(Modifier.width(Guga.rem(DeskNavSpec.GAP)))

                GlassCircle("账号", "desktop-account", material = MaterialName.Bar, onClick = { DesktopAccountMenu.toggle() }, modifier = Modifier.sceneAnchor(DesktopAccountMenu.anchor).focusRequester(DesktopFocus.navEnd)) {
                    BasicText(Rules.monogram(session?.userName ?: "客", person = true), style = Guga.song(rsp(1.7f), FontWeight.Black), maxLines = 1)
                }
            }
        }
        DesktopAccountMenu.Host(today)
        DesktopServerMenu.Host()
    }
}


private fun tabLabel(tab: WideTab): String = if (com.gugaart.ui.tvbox.TvBoxHub.active != null) com.gugaart.ui.tvbox.tvboxTabLabel(tab) else tab.label


@Composable
fun GlassCircle(label: String, tag: String, onClick: () -> Unit, modifier: Modifier = Modifier, material: MaterialName = MaterialName.Clear, content: @Composable () -> Unit) {
    val press = rememberPressState()
    Box(
        modifier.size(Guga.rem(DesktopSpec.NAV)).deskFocusRing(press, inside = true).glass(material, Guga.rem(2.2f), press).pressable(press, label = label, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { content() }
}


object DesktopFocus {
    var pages: Boolean by mutableStateOf(false)


    internal var page: FocusRequester? = null


    internal val navEnd = FocusRequester()
}
