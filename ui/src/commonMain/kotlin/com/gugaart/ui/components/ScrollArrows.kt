package com.gugaart.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.desktop.hover
import com.gugaart.ui.desktop.rememberHover
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt






@Composable
fun BoxScope.ScrollArrows(scroll: ScrollState, pagePx: Float, top: Dp, inset: Dp, size: Dp, tag: String) {
    val scope = rememberCoroutineScope()
    ArrowPair(scroll, slack = 0, top, inset, size, tag) { forward -> scope.launch { scroll.animateScrollBy(if (forward) pagePx else -pagePx) } }
}





@Composable
fun BoxScope.ScrollArrows(scroll: ScrollState, card: Dp, gap: Dp, margin: Dp, top: Dp, size: Dp, tag: String) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var goal by remember(scroll) { mutableStateOf<Int?>(null) }

    val step = with(density) { card.roundToPx() + gap.roundToPx() }
    ArrowPair(scroll, slack = pageSlack(step), top, inset = margin / 2, size, tag) { forward ->
        val perPage = with(density) { cardsPerPage(scroll.viewportSize - 2 * margin.roundToPx(), step, gap.roundToPx()) }
        val to = pageTarget(goal ?: scroll.value, scroll.maxValue, step, perPage, forward)
        goal = to
        scope.launch {
            try {
                scroll.animateScrollTo(to)
            } finally {
                if (goal == to) goal = null
            }
        }
    }
}


private const val ALIGNED = 0.1f


private fun pageSlack(step: Int): Int = (step * ALIGNED).toInt()


fun cardsPerPage(inner: Int, step: Int, gap: Int): Int = if (step <= 0) 1 else floor((inner + gap).toFloat() / step + ALIGNED).toInt().coerceAtLeast(1)





fun pageTarget(at: Int, max: Int, step: Int, perPage: Int, forward: Boolean): Int {
    if (step <= 0 || max <= 0) return 0
    val cell = at.toFloat() / step
    val near = cell.roundToInt()
    val aligned = abs(cell - near) <= ALIGNED
    val n = perPage.coerceAtLeast(1)
    val to = (if (forward) (if (aligned) near else floor(cell).toInt()) + n else (if (aligned) near else ceil(cell).toInt()) - n) * step
    val slack = pageSlack(step)
    return when {
        to <= slack -> 0
        to >= max - slack -> max
        else -> to
    }
}





@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeepCardsInMargin(margin: Dp, content: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { margin.toPx() }
    val spec = remember(px) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = marginScroll(offset, size, containerSize, px)
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}


fun marginScroll(offset: Float, size: Float, container: Float, margin: Float): Float {
    val left = offset - margin
    val right = offset + size - (container - margin)
    val by = when {

        size > container - margin * 2 || left < 0f -> left
        right > 0f -> right
        else -> 0f
    }
    return if (abs(by) < 1f) 0f else by
}


@Composable
private fun BoxScope.ArrowPair(scroll: ScrollState, slack: Int, top: Dp, inset: Dp, size: Dp, tag: String, turn: (forward: Boolean) -> Unit) {
    val back by remember(scroll, slack) { derivedStateOf { scroll.maxValue != Int.MAX_VALUE && scroll.value > slack } }
    val ahead by remember(scroll, slack) { derivedStateOf { scroll.maxValue != Int.MAX_VALUE && scroll.value < scroll.maxValue - slack } }
    PageArrow(back, GuguIcon.ChevronLeft, "向左翻页", size, Modifier.align(Alignment.TopStart).offset(x = inset, y = top), "$tag-prev") { turn(false) }
    PageArrow(ahead, GuguIcon.ChevronRight, "向右翻页", size, Modifier.align(Alignment.TopEnd).offset(x = -inset, y = top), "$tag-next") { turn(true) }
}








@Composable
private fun PageArrow(on: Boolean, icon: GuguIcon, label: String, size: Dp, modifier: Modifier, tag: String, onClick: () -> Unit) {
    val colors = Guga.colors
    val hover = rememberHover()
    if (!on && !hover.over) return
    val press = rememberPressState()
    Box(
        modifier.testTag(if (on) tag else "$tag-end").size(size).hover(hover)
            .then(if (on) Modifier.pressGraphics(press) else Modifier)
            .background(colors.inkWell.copy(alpha = if (on && hover.over) 0.95f else 0.82f))
            .border(1.dp, colors.ink.copy(alpha = if (!on) 0.2f else if (hover.over) 0.8f else 0.45f))

            .pressable(press, label = label, focusable = false) { if (on) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, colors.ink.copy(alpha = if (on) 1f else 0.3f), size * 0.5f)
    }
}
