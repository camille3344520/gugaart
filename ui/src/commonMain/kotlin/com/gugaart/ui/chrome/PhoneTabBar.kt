package com.gugaart.ui.chrome

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.glass.GlassModel
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.glass.glassThemeHere
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.IndicatorMath
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.physics.rememberSlidingIndicator
import com.gugugaga.ds.theme.LocalOnGlass
import kotlin.math.abs
import kotlin.math.roundToInt


enum class PhoneTab(val label: String) { Home("首页"), Discover("发现"), Library("片库"), Me("我的") }


object PhoneTabBarSpec {
    val WIDTH = 292.dp
    val HEIGHT = 56.dp
    val SEARCH = 56.dp
    val GAP = 12.dp

    val BOTTOM = 18.dp


    val RETURN_DP = 8.dp
    const val SINK_MS = 320
}





fun tabBarSunk(was: Boolean, anchor: Float, scroll: Float, max: Float, returnPx: Float): Pair<Boolean, Float> {
    if (scroll <= 2f || (max > 0f && scroll >= max - 1f)) return false to scroll
    return if (was) {

        val deepest = maxOf(anchor, scroll)
        if (deepest - scroll >= returnPx) false to scroll else true to deepest
    } else {

        val shallowest = minOf(anchor, scroll)
        if (scroll - shallowest >= returnPx) true to scroll else false to shallowest
    }
}








@Composable
fun PhoneTabBar(
    active: PhoneTab?,
    onSelect: (PhoneTab) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    sunk: Boolean = false,
    searchSelected: Boolean = false,

    out: () -> Float = { 0f },
) {
    val colors = Guga.colors
    val density = LocalDensity.current
    val reduced = LocalMotionPrefs.current.reducedMotion
    val tabs = PhoneTab.entries
    val index = active?.let { tabs.indexOf(it) } ?: -1
    val ind = rememberSlidingIndicator(index.coerceAtLeast(0).toFloat(), tabs.size)
    LaunchedEffect(index) { if (index >= 0 && ind.targetValue != index.toFloat()) ind.animateTo(index.toFloat()) }
    val sink by animateFloatAsState(if (sunk) 1f else 0f, tween(if (reduced) 0 else PhoneTabBarSpec.SINK_MS), label = "sink")

    val bottom = Guga.dimens.bottomBar
    val travel = with(density) { (PhoneTabBarSpec.HEIGHT + bottom + 24.dp).toPx() }
    val onSelectNow = rememberUpdatedState(onSelect)
    val indexNow = rememberUpdatedState(index)
    Row(
        modifier.padding(bottom = bottom).graphicsLayer { translationY = maxOf(sink, out()) * travel }.testTag(if (sunk) "tab-bar-sunk" else "tab-bar"),
        horizontalArrangement = Arrangement.spacedBy(PhoneTabBarSpec.GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val barPress = rememberPressState(PressKind.TabBar)
        Box(
            Modifier
                .width(PhoneTabBarSpec.WIDTH)
                .height(PhoneTabBarSpec.HEIGHT)
                .glass(MaterialName.Bar, 999.dp, barPress)
                .padding(4.dp),
        ) {
            BoxWithConstraints(
                Modifier.fillMaxSize().pointerInput(tabs.size, ind) {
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
                            if (target != indexNow.value) onSelectNow.value(tabs[target])
                        }
                    }
                },
            ) {
                val tabW = maxWidth / tabs.size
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
                        .glass(GlassModel.restingLens(glassThemeHere()), 999.dp)
                        .testTag("tab-lens"),
                )
                Row(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalOnGlass provides true) {
                        for ((i, tab) in tabs.withIndex()) {
                            val on = i == index
                            val press = rememberPressState()
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        val s = IndicatorMath.magnification(ind.lift, IndicatorMath.proximity(ind.value - i))
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .semantics { selected = on }
                                    .pressable(press, role = Role.Tab, label = tabText(tab), focusable = false) { if (!on) onSelect(tab) }
                                    .testTag(if (on) "tab-on" else "tab-off"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    BasicText(tabText(tab), style = Guga.song(15.sp, if (on) FontWeight.Black else FontWeight.Medium, colors.ink.copy(alpha = if (on) 1f else 0.82f)), maxLines = 1)

                                    val dot = !on && tab == PhoneTab.Me && com.gugaart.ui.screens.me.RankBoard.unseen
                                    Box(Modifier.padding(top = 3.dp).size(4.dp).then(if (on) Modifier.background(colors.spot, CircleShape) else if (dot) Modifier.background(colors.seal, CircleShape).testTag("tab-me-dot") else Modifier))
                                }
                            }
                        }
                    }
                }
            }
        }
        val searchPress = rememberPressState()
        Box(
            Modifier
                .size(PhoneTabBarSpec.SEARCH)
                .glass(MaterialName.Clear, 999.dp, searchPress)
                .pressable(searchPress, label = "搜索", onClick = onSearch)
                .testTag("tab-search"),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalOnGlass provides true) {
                Icon(GuguIcon.Search, colors.ink, 22.dp, strokeWidth = if (searchSelected) 2.6f else 2f)
            }
        }
    }
}


private fun tabText(tab: PhoneTab): String =
    if (com.gugaart.ui.tvbox.TvBoxHub.active != null) com.gugaart.ui.tvbox.tvboxPhoneTabLabel(tab.name, tab.label) else tab.label

