package com.gugaart.ui.wide

import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.theme.Guga
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.DisposableEffectResult
import androidx.compose.runtime.DisposableEffectScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import com.gugaart.ui.data.ItemManage
import com.gugaart.ui.data.LocalPageVisit
import com.gugaart.ui.idle.LocalPageShown
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.presswork.IssueHost
import com.gugaart.ui.presswork.IssuePage
import com.gugaart.ui.presswork.IssueStage
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.presswork.Way
import com.gugaart.ui.presswork.issueSlot
import com.gugaart.ui.presswork.rememberIssueSeed
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.theme.GugaMotion
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.BackDispatcher
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.physics.PressState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first


const val WIDE_HOME = -1L





fun widePages(routes: List<Route>, keys: List<Long>, tab: WideTab, pinHome: Boolean = true): List<IssuePage> =
    routes.zip(keys).filter { (r, _) -> r !is Route.Play }.map { (r, k) ->
        when {
            r != Route.Home -> IssuePage(k * PAGE_SLOTS + PAGE_SLOTS - 1, r)
            tab == WideTab.Home -> IssuePage(WIDE_HOME, r, pinned = pinHome)
            else -> IssuePage(k * PAGE_SLOTS + tab.ordinal, r)
        }
    }.distinctBy { it.id }.ifEmpty { listOf(IssuePage(WIDE_HOME, Route.Home, pinned = pinHome)) }


fun wideTabOf(page: IssuePage): WideTab =
    if (page.id == WIDE_HOME) WideTab.Home else WideTab.entries.getOrNull(page.id.mod(PAGE_SLOTS).toInt()) ?: WideTab.Home

private const val PAGE_SLOTS = 8L


val LocalOnTop = compositionLocalOf { true }


val LocalFocusKeysLive = compositionLocalOf { true }


val LocalUnderPlayer = compositionLocalOf { false }


@Composable
fun WhileOnTop(vararg keys: Any?, effect: DisposableEffectScope.() -> DisposableEffectResult) {
    val on = LocalOnTop.current
    DisposableEffect(on, *keys) { if (on) effect() else onDispose { } }
}


@Stable
class LandingPlaces internal constructor() {
    private val at = HashMap<Long, Rect>()
    private val roots = HashMap<Long, LayoutCoordinates>()


    internal fun root(page: Long, c: LayoutCoordinates) {
        roots[page] = c
    }

    internal fun rootOf(page: Long): LayoutCoordinates? = roots[page]?.takeIf { it.isAttached }

    internal fun put(page: Long, r: Rect) {
        at[page] = r
    }

    internal fun drop(page: Long) {
        at -= page
    }

    internal fun of(page: Long?, size: Size): Rect = page?.let { at[it] } ?: rightPage(size)

    internal fun keep(pages: Set<Long>) {
        at.keys.retainAll(pages)
        roots.keys.retainAll(pages)
    }
}




@Composable
fun CoverSlot(cover: IssueCover?, press: PressState?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.issueSlot(cover, focused = press?.focused == true), content = content)
}





@Composable
fun CoverStays(stay: Boolean, modifier: Modifier = Modifier) {
    val seed = rememberIssueSeed() ?: return
    val ink = animateFloatAsState(if (stay) 1f else 0f, tween(GugaMotion.COVER_FADE_MS), label = "cover-stays")
    val on by remember(ink) { derivedStateOf { ink.value > 0f } }
    if (on) Box(modifier.clipToBounds().graphicsLayer { alpha = ink.value }.drawBehind { seed.draw(this) }.testTag("cover-stays"))
}






@Composable
fun Modifier.arrives(order: Int): Modifier {
    val layer = LocalIssueLayer.current ?: return this
    return graphicsLayer { if (layer.turns && !layer.covers) alpha = arrived(order, layer.p) }
}


internal fun arrived(order: Int, p: Float): Float {
    val from = PressSpec.ARRIVE_FROM + PressSpec.ARRIVE_STEP * order
    return ease(from, from + PressSpec.ARRIVE_TO - PressSpec.ARRIVE_FROM, p)
}





@Composable
private fun ReturnVeil(shown: Boolean, art: () -> (@Composable () -> Unit)?) {
    val paper = Guga.colors.paper
    val was = remember { booleanArrayOf(shown) }
    val back = remember(shown) { shown && !was[0] }
    val picture = remember(shown) { if (back) art() else null }
    val veil = remember(shown) { Animatable(if (back) 1f else 0f) }
    var on by remember(shown) { mutableStateOf(back) }
    SideEffect { was[0] = shown }
    LaunchedEffect(veil) {
        if (!on) return@LaunchedEffect
        veil.animateTo(0f, tween(PressSpec.PLAY_MS))
        on = false
    }
    if (!on) return
    if (picture != null) Box(Modifier.fillMaxSize().graphicsLayer { alpha = veil.value }) { picture() }
    else Box(Modifier.fillMaxSize().drawBehind { drawRect(paper, alpha = PressSpec.RETURN_VEIL * veil.value) })
}


fun Modifier.rightPageSize(): Modifier = fillMaxHeight().aspectRatio(2f / 3f, matchHeightConstraintsFirst = true)


fun rightPage(size: Size): Rect {
    val w = minOf(size.width, size.height * 2f / 3f)
    return Rect(size.width - w, 0f, size.width, size.height)
}

private val LocalLandingPlaces = staticCompositionLocalOf<LandingPlaces?> { null }


@Composable
fun Modifier.landsHere(on: Boolean = true): Modifier {
    val places = LocalLandingPlaces.current ?: return this
    val layer = LocalIssueLayer.current ?: return this
    if (!on) {
        SideEffect { places.drop(layer.page.id) }
        return this
    }
    return onGloballyPositioned { c ->

        val root = places.rootOf(layer.page.id) ?: return@onGloballyPositioned
        val r = root.localBoundingBoxOf(c, clipBounds = false)
        if (r.top >= 0f && r.width > 0f && r.height > 0f) places.put(layer.page.id, r)
    }
}











private fun IssueStage.turnTo(before: List<IssuePage>, pages: List<IssuePage>, animate: Boolean) {
    val was = top
    val now = pages.lastOrNull() ?: return
    if (was == null || was.page.id == now.id) return sync(pages, animate)
    val leaves = pages.none { it.id == was.page.id }
    val same = layers.filter { it.page.id == now.id }
    val under = same.firstOrNull { !it.departing && (it.page.pinned || before.any { b -> b.id == now.id }) }

    if (animate && leaves && under != null) was.way = Way.Close

    val stale = same.firstOrNull { it !== under }
    val from = stale?.let { if (it.departing) it.p else 1f - was.p } ?: 0f
    stale?.let { closed(it) }
    val had = layers.toList()
    sync(pages, animate)
    val next = top ?: return
    if (next in had) return
    if (leaves && was !in layers) layers.add(layers.indexOf(next), was)
    if (animate && next.way == Way.Rest && !was.departing) {
        next.startOpen(turning = false)
        next.p = from.coerceIn(0f, 1f)
    }
}


private const val AFTER_PLAY_MS = 800L







@Composable
fun WidePages(stage: IssueStage, pages: List<IssuePage>, modifier: Modifier = Modifier, animate: Boolean = true, afterPlay: Boolean = false, returning: (String?) -> (@Composable () -> Unit)? = { null }, content: @Composable (IssuePage) -> Unit) {
    val chrome = LocalChrome.current

    val shown = LocalPageShown.current
    var quiet by remember { mutableStateOf(!shown) }
    LaunchedEffect(shown) { quiet = !shown }
    val places = remember { LandingPlaces() }

    LaunchedEffect(pages, stage.moving) { if (!stage.moving) places.keep(pages.mapTo(HashSet()) { it.id } + stage.layers.map { it.page.id }) }

    val holder = rememberSaveableStateHolder()
    val used = remember { HashSet<Long>() }
    val keys = LocalGraph.current.nav.entryKeys()
    LaunchedEffect(keys) {
        for (id in used.filter { it >= 0 && it / PAGE_SLOTS !in keys }) {
            holder.removeState(id)
            used -= id
        }
    }
    val root = LocalBackDispatcher.current
    val move = animate && shown && !quiet
    val before = remember { arrayOf(pages) }
    if (before[0] != pages) {
        stage.turnTo(before[0], pages, move)
        before[0] = pages
    }
    CompositionLocalProvider(LocalLandingPlaces provides places, LocalUnderPlayer provides !shown) {
        IssueHost(
            stage,
            pages,
            modifier,
            animate = move,
            veil = false,
            heroOf = { size -> places.of(stage.layers.lastOrNull { !it.covers }?.page?.id, size) },
        ) { page ->


            val leaving = stage.layers.any { it.departing }
            val onTop = stage.top?.page?.id == page.id
            val out = onTop && !leaving
            var visit by remember { mutableIntStateOf(0) }
            val covered = remember { booleanArrayOf(false) }
            val played = remember { booleanArrayOf(false) }
            val seen = out && (shown || !afterPlay)
            LaunchedEffect(seen) {
                if (!seen) {
                    covered[0] = true
                    if (out) played[0] = true
                } else if (covered[0]) {

                    if (played[0]) delay(AFTER_PLAY_MS)
                    played[0] = false
                    covered[0] = false
                    if (!page.pinned) visit++
                }
            }



            val back = remember { BackDispatcher() }
            DisposableEffect(root, onTop, shown) {
                val off = if (onTop && shown) root.push { back.dispatch() } else null
                onDispose { off?.invoke() }
            }
            var settled by remember { mutableStateOf(false) }
            LaunchedEffect(onTop) {
                if (!onTop) snapshotFlow { stage.moving }.first { !it }
                settled = !onTop
            }
            CompositionLocalProvider(
                LocalOnTop provides onTop,
                LocalPageShown provides (shown && out),
                LocalPageVisit provides visit,
                LocalFocusKeysLive provides (onTop || page.pinned || !settled),
                LocalBackDispatcher provides back,
            ) {
                Box(Modifier.fillMaxSize().onPlaced { places.root(page.id, it) }.focusProperties { onEnter = { if (!onTop) cancelFocusChange() } }.focusGroup()) {
                    used += page.id
                    holder.SaveableStateProvider(page.id) { content(page) }
                }
            }
        }
    }
    ReturnVeil(shown) { returning(stage.top?.page?.work) }


    val deleted = ItemManage.deleted.size
    LaunchedEffect(deleted) { if (stage.top.let { it != null && it !in stage.layers }) stage.tidy() }

    val ink = stage.top?.chrome?.spot
    SideEffect { if (chrome.spot != ink) chrome.spot = ink }
}
