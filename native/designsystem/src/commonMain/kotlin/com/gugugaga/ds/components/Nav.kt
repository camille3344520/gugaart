package com.gugugaga.ds.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import com.gugugaga.ds.glass.GlassModel
import com.gugugaga.ds.glass.glassThemeHere
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.MorphMotion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.LocalGlassHost
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.blurRadiusForSigma
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.IndicatorMath
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.drawPressHighlight
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.physics.rememberSlidingIndicator
import com.gugugaga.ds.theme.GuguTheme
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur

data class TabItem(val key: String, val label: String, val icon: GuguIcon, val badge: Int? = null)

private val Pill = RoundedCornerShape(percent = 50)


















@Composable
fun BottomTabBar(
    items: List<TabItem>,
    activeKey: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
    searchLabel: String = "搜索",

    searchSelected: Boolean = false,
    collapsed: Boolean = false,
    onExpand: () -> Unit = {},
    landscape: Boolean = false,
    searchExpanded: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    onSearchCollapse: () -> Unit = {},
    onSearchSubmit: ((String) -> Unit)? = null,
    searchPlaceholder: String = "搜索电影、剧集、演员",
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val density = LocalDensity.current
    val found = items.indexOfFirst { it.key == activeKey }
    val index = found.coerceAtLeast(0)
    val ind = rememberSlidingIndicator(index.toFloat(), items.size)
    LaunchedEffect(index) { if (ind.targetValue != index.toFloat()) ind.animateTo(index.toFloat()) }
    val pillH = d.r(if (landscape) 3f else 4f)
    val circle = d.r(if (landscape) 3f else 3.5f)
    val press = rememberPressState(PressKind.TabBar)
    val folded by animateFloatAsState(if (collapsed) 1f else 0f, tween(460, easing = PressConfig.EaseLiquid), label = "collapse")

    val expandable = onSearch != null && onSearchQueryChange != null
    val open = expandable && searchExpanded
    val reduced = LocalMotionPrefs.current.reducedMotion
    val searchT = remember { Animatable(if (open) 1f else 0f, MorphMotion.PROGRESS_THRESHOLD) }
    val freeze = LocalGlassMorphFreeze.current
    LaunchedEffect(open, reduced, freeze) {
        if (freeze != null) searchT.snapTo(if (open) freeze else 0f)
        else searchT.animateTo(if (open) 1f else 0f, if (reduced) MorphMotion.reducedSpring() else MorphMotion.geometrySpring(tv = false))
    }
    val searchE = if (reduced) (if (open) 1f else 0f) else searchT.value
    val grow = max(folded, searchE.coerceIn(0f, 1f))
    val gap = d.r(0.5f)
    val searchD = if (landscape) d.r(3f) else 64.dp
    BoxWithConstraints(modifier.widthIn(max = d.r(if (landscape) 24f else 36f)).fillMaxWidth().padding(horizontal = d.r(1f))) {
    val total = maxWidth
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(Modifier.weight(1f).height(pillH), contentAlignment = Alignment.CenterStart) {
            val full = maxWidth
            val w = full + (circle - full) * grow
            Box(
                Modifier
                    .width(w)
                    .height(pillH + (circle - pillH) * grow.coerceIn(0f, 1f))


                    .testTag("tab-pill")
                    .focusRing(press, Pill, lift = 0f)
                    .glass(MaterialName.Bar, 999.dp, press)
                    .pressable(press, focusable = false, role = null) { if (open) onSearchCollapse() else if (collapsed) onExpand() }
                    .padding(d.r(if (landscape) 0.125f else 0.25f)),
            ) {
                if (grow > 0.5f) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(items[index].icon, c.text, d.r(1.4f), strokeWidth = 2f)
                    }
                } else {


                    val itemsNow = androidx.compose.runtime.rememberUpdatedState(items)
                    val indexNow = androidx.compose.runtime.rememberUpdatedState(index)
                    val onSelectNow = androidx.compose.runtime.rememberUpdatedState(onSelect)
                    BoxWithConstraints(
                        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - grow * 2f }
                            .pointerInput(items.size, ind) {
                                val slop = viewConfiguration.touchSlop
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                    val n = itemsNow.value.size
                                    val tabPx = size.width.toFloat() / n.coerceAtLeast(1)
                                    if (tabPx <= 0f || n == 0) return@awaitEachGesture
                                    val last = (n - 1).toFloat()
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
                                        val target = value.roundToInt().coerceIn(0, n - 1)

                                        ind.animateTo(target.toFloat())
                                        if (target != indexNow.value) onSelectNow.value(itemsNow.value[target].key)
                                    }
                                }
                            },
                    ) {
                        val tabW = maxWidth / items.size


                        val expandX = with(density) { PressConfig.INDICATOR_EXPAND_X_DP.dp.toPx() }
                        val expandY = with(density) { PressConfig.INDICATOR_EXPAND_Y_DP.dp.toPx() }
                        Box(
                            Modifier


                                .offset { androidx.compose.ui.unit.IntOffset((tabW * ind.value).roundToPx(), 0) }
                                .graphicsLayer {
                                    ind.applyTo(this, expandX, expandY)

                                    alpha = if (found >= 0) 1f else 0f
                                }
                                .width(tabW)
                                .fillMaxHeight()
                                .testTag("tab-thumb"),
                        ) {


                            val lensAtRest = d.indicatorRestsAsLens
                            val lensGlass = if (lensAtRest) Modifier.glass(com.gugugaga.ds.glass.GlassModel.restingLens(com.gugugaga.ds.glass.glassThemeHere()), 999.dp) else Modifier.glass(MaterialName.Thumb, 999.dp)
                            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (lensAtRest) 1f else IndicatorMath.glassAlpha(ind.lift) }.testTag("thumb-lens").then(lensGlass))
                            if (!lensAtRest) Box(
                                Modifier.fillMaxSize()
                                    .graphicsLayer { alpha = IndicatorMath.solidAlpha(ind.lift) }
                                    .background(c.tabThumbBrush, Pill)
                                    .border(1.dp, c.tabThumbRim, Pill)
                                    .testTag("thumb-pill"),
                            )
                        }
                        Row(Modifier.fillMaxSize()) {
                          androidx.compose.runtime.CompositionLocalProvider(com.gugugaga.ds.theme.LocalOnGlass provides true) {
                            items.forEachIndexed { i, it ->

                                TabCell(it, i == found, landscape, contentScale = { IndicatorMath.magnification(ind.lift, IndicatorMath.proximity(ind.value - i)) }) {
                                    if (i != index) onSelect(it.key)
                                }
                            }
                          }
                        }
                    }
                }
            }
        }
        if (onSearch != null && expandable) {
            val e = searchE
            SearchMorph(
                t = e,
                fade = if (reduced) searchT.value else MorphMotion.toAlpha(e, reduced = false),
                width = searchD + (total - circle - gap - searchD) * e.coerceIn(0f, 1f),
                height = searchD + (circle - searchD) * e.coerceIn(0f, 1f),
                open = open,
                selected = searchSelected && !open,
                label = searchLabel,
                query = searchQuery,
                placeholder = searchPlaceholder,
                onOpen = onSearch,
                onQuery = onSearchQueryChange,
                onClose = onSearchCollapse,
                onSubmit = onSearchSubmit,
            )
        } else if (onSearch != null) {
            GlassCircleButton(GuguIcon.Search, searchLabel, onSearch, modifier = Modifier.testTag("tab-search"), size = searchD, pressed = searchSelected)
        }
    }
    }
}






@Composable
private fun SearchMorph(
    t: Float,
    fade: Float,
    width: Dp,
    height: Dp,
    open: Boolean,
    selected: Boolean,
    label: String,
    query: String,
    placeholder: String,
    onOpen: () -> Unit,
    onQuery: (String) -> Unit,
    onClose: () -> Unit,
    onSubmit: ((String) -> Unit)?,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val theme = glassThemeHere()
    val m = GlassModel.lerp(GlassModel.resolve(MaterialName.Clear, theme), GlassModel.resolve(MaterialName.Bar, theme), t.coerceIn(0f, 1f))
    val slide = (t * 1.6f).coerceIn(0f, 1f)
    val iconSize = d.r(1.5f) + (d.r(1.25f) - d.r(1.5f)) * slide
    val field = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val wasOpen = remember { booleanArrayOf(false) }
    LaunchedEffect(open) {
        if (open) {

            withFrameNanos { }
            withFrameNanos { }
            runCatching { field.requestFocus() }
        } else if (wasOpen[0]) {

            focusManager.clearFocus()
        }
        wasOpen[0] = open
    }
    Box(
        Modifier
            .width(width)
            .height(height)
            .testTag("tab-search")
            .focusRing(press, Pill)
            .glass(m, 999.dp, if (open) null else press)
            .then(if (selected) Modifier.background(c.accentSoft, Pill) else Modifier)
            .clip(Pill)
            .then(if (open) Modifier else Modifier.pressable(press, label = label, onClick = onOpen)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = (width / 2) + (30.dp - width / 2) * slide - iconSize / 2)) {
            Icon(GuguIcon.Search, c.text, iconSize, strokeWidth = 2.1f)
        }
        if (open || fade > 0.004f) {
            Box(
                Modifier.fillMaxSize().padding(start = 54.dp, end = 48.dp).graphicsLayer { alpha = fade },
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    query, onQuery,
                    Modifier.fillMaxWidth().focusRequester(field).testTag("tab-search-field"),
                    enabled = open,
                    singleLine = true,
                    textStyle = GuguTheme.type.body.copy(color = c.text, fontSize = remSp(1f)),
                    cursorBrush = SolidColor(c.text),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit?.invoke(query) }),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(placeholder, color = c.onGlassDim, size = remSp(1f), maxLines = 1)
                            inner()
                        }
                    },
                )
            }
            if (open) {
                val closePress = rememberPressState(PressKind.Button)
                Box(
                    Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(44.dp).graphicsLayer { alpha = fade }
                        .clip(CircleShape).pressable(closePress, label = "收起搜索", onClick = onClose).testTag("tab-search-close"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(GuguIcon.X, c.onGlassDim, d.r(1f), strokeWidth = 2.2f)
                }
            }
        }
    }
}

@Composable
private fun RowScope.TabCell(item: TabItem, active: Boolean, landscape: Boolean, contentScale: () -> Float, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)


    val fg = if (active) c.text else c.onGlassDim
    val iconFg = if (active) c.tabSelected else c.onGlassDim
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(Pill)
            .pressable(press, role = Role.Tab, label = item.label, onClick = onClick)
            .graphicsLayer { val s = contentScale(); scaleX = s; scaleY = s }
            .padding(horizontal = d.r(0.25f), vertical = d.r(0.35f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(d.r(0.15f), Alignment.CenterVertically),
    ) {
        Box {
            Icon(item.icon, iconFg, d.r(1.4f), strokeWidth = if (active) 2.2f else 2f)
            if (item.badge != null) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = d.r(0.6f), y = -d.r(0.25f)).heightIn(min = d.r(1f)).widthIn(min = d.r(1f))
                        .background(c.dangerFill, CircleShape).padding(horizontal = d.r(0.2f)),
                    contentAlignment = Alignment.Center,
                ) { androidx.compose.runtime.CompositionLocalProvider(com.gugugaga.ds.theme.LocalOnGlass provides false) { Text("${item.badge}", color = Color.White, weight = FontWeight.Bold, size = remSp(0.625f), maxLines = 1) } }
            }
        }
        if (!landscape) Text(item.label, color = fg, weight = FontWeight.SemiBold, size = remSp(0.6875f), maxLines = 1, style = GuguTheme.type.tag)
    }
}


@Composable
fun LargeTitleHeader(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null, backLabel: String = "返回", trailing: (@Composable RowScope.() -> Unit)? = null) {
    val d = GuguTheme.dimens
    Row(
        modifier.fillMaxWidth().heightIn(min = d.r(3.5f)).padding(top = d.space4, bottom = d.r(1.25f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.75f)),
    ) {
        if (onBack != null) IconButton(GuguIcon.ArrowLeft, backLabel, onBack, sizeOverride = d.r(2.5f))
        Text(
            title, Modifier.weight(1f), weight = FontWeight.Bold, size = remSp(2f), maxLines = 1,
            style = GuguTheme.type.heading.copy(letterSpacing = (-0.02f).em, lineHeight = 1.2f.em),
        )
        if (trailing != null) Row(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}


@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, chip: (@Composable () -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    val d = GuguTheme.dimens
    Row(
        modifier.fillMaxWidth().padding(bottom = d.space3),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.75f))) {
            Text(title, style = GuguTheme.type.section, maxLines = 1)
            chip?.invoke()
        }
        action?.invoke()
    }
}







@Composable
fun ProgressiveBlurHeader(modifier: Modifier = Modifier, height: Dp = GuguTheme.dimens.r(3.5f), content: @Composable RowScope.() -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val host = LocalGlassHost.current
    val tail = d.r(1.25f)
    val live = host != null && host.enabled && host.backend == GlassBackend.Live && host.layer != null
    val n = if (!live) 0 else if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) 4 else 1
    Box(modifier.fillMaxWidth().height(height + tail)) {
        if (live) {
            val layer = host.layer!!
            for (i in 0 until n) {
                val sigma = if (n == 1) 20f else 18f + 6f * i / (n - 1)
                val reach = if (i == 0) 1f else 0.8f * (n - i) / n
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val h = size.height
                            val tailPx = tail.toPx()
                            val stops = if (i == 0) arrayOf(0f to Color.Black, ((h - tailPx) / h) to Color.Black, 1f to Color.Transparent)
                            else arrayOf(0f to Color.Black, (0.6f * reach) to Color.Black, reach to Color.Transparent)
                            drawRect(Brush.verticalGradient(*stops), blendMode = BlendMode.DstIn)
                        }
                        .drawBackdrop(layer, shape = { RectangleShape }, effects = { blur(blurRadiusForSigma(sigma * density)) }, highlight = null, shadow = null),
                )
            }
        }
        val scrimA = if (n == 0) 0.94f else 0.55f
        Box(
            Modifier.fillMaxSize().drawWithContent {
                val h = size.height
                val tailPx = tail.toPx()
                drawRect(Brush.verticalGradient(0f to c.pageColor.copy(alpha = scrimA), ((h - tailPx) / h) to c.pageColor.copy(alpha = scrimA), 1f to c.pageColor.copy(alpha = 0f)))
            },
        )
        Row(
            Modifier.fillMaxWidth().height(height).padding(horizontal = d.pagePad + d.safeX),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(d.space3),
            content = content,
        )
    }
}
