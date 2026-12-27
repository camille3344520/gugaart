package com.gugaart.ui.presswork

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.toSize
import com.gugaart.ui.components.EdgeBackState
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.ItemManage
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.PageChrome
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.app.nav.Route
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlin.math.abs





@Immutable
data class IssuePage(
    val id: Long,
    val route: Route,
    val pinned: Boolean = false,

    val side: Int = 0,

    val entry: Long = id,
) {

    internal val work: String? get() = (route as? Route.Item)?.let { RemoteRef.plain(it.id) }
}


@Immutable
data class IssueCover(val id: String, val title: Title? = null)





fun Title.asCover(): IssueCover = when {
    seriesId == null || seriesId == id -> IssueCover(id, this)
    seriesName == null || art.poster == null -> IssueCover(seriesId)
    else -> IssueCover(seriesId, Title(seriesId, Kind.Series, seriesName, art = Art(poster = art.poster, backdrop = art.backdrop, logo = art.logo)))
}

internal enum class Way { Rest, Open, Close }





@Stable
class IssueLayer internal constructor(page: IssuePage, shared: PageChrome) {
    var page: IssuePage by mutableStateOf(page)
        internal set


    internal val token: Long = page.id


    val chrome: PageChrome = PageChrome(shared)


    internal var p by mutableFloatStateOf(1f)
    private var speed = 0f

    internal var way by mutableStateOf(Way.Rest)


    internal var held by mutableStateOf(false)
    internal var pull by mutableStateOf(Offset.Zero)
    private var heldFrom = 1f


    internal var turns by mutableStateOf(false)
    internal val departing: Boolean get() = way == Way.Close


    internal var dir = 1f


    internal var slot: IssueSlotNode? = null


    internal var origin: String? = null
    internal var slotRect: Rect = Rect.Zero
    internal var slotVisible: Rect = Rect.Zero


    internal var plate: GraphicsLayer? = null
    internal var seed: GraphicsLayer? = null
    internal var plateSize: Size = Size.Zero


    internal var seedWanted = false
    internal var seeded by mutableStateOf(false)


    var preview: Title? by mutableStateOf(null)
        internal set


    var landed: Boolean by mutableStateOf(true)
        internal set


    internal var setting by mutableStateOf(false)


    internal var visit by mutableIntStateOf(0)

    internal var root: LayoutCoordinates? = null
    internal var hero: LayoutCoordinates? = null


    internal var heroSpot: (() -> Rect)? = null


    internal var print: HeroPrint? = null
    internal val slots = ArrayList<IssueSlotNode>()
    internal val overprints = ArrayList<IssueOverprintNode>()


    internal var overprint: IssueOverprintNode? = null
    internal var over: GraphicsLayer? = null
    internal var overAt: Rect = Rect.Zero


    internal val covers: Boolean get() = way == Way.Rest && !held

    internal fun heroRect(page: Size, fallback: Rect): Rect {
        val h = hero?.takeIf { it.isAttached }?.size?.toSize() ?: return fallback
        heroSpot?.invoke()?.takeIf { !it.isEmpty && (it.left > 0f || it.top > 0f || it.bottom < h.height) }?.let { return it }
        return if (h.width > 0f && h.height > 0f) Rect(0f, 0f, h.width, h.height.coerceAtMost(page.height)) else fallback
    }

    internal fun take(s: IssueSlotNode, rect: Rect, visible: Rect) {
        if (slot !== s) slot?.holder = null
        slot = s
        slotRect = rect
        slotVisible = visible
        s.coords?.takeIf { it.isAttached }?.size?.toSize()?.let { plateSize = it }
        s.holder = this
        turns = true
        val o = s.owner?.overprints?.firstOrNull { it.work == s.work }
        if (o !== overprint) overprint?.holder = null
        overprint = o
        o?.holder = this
    }

    internal fun letGo() {
        slot?.holder = null
        slot = null
        overprint?.holder = null
        overprint = null
    }

    internal fun startOpen(turning: Boolean) {
        p = 0f
        speed = 0f
        turns = turning
        landed = !turning
        setting = turning
        seedWanted = turning
        seeded = turning
        way = Way.Open
    }

    internal fun hold() {
        heldFrom = p
        speed = 0f
        held = true
    }


    internal fun drag(fraction: Float, drag: Offset) {
        p = heldFrom - (if (turns) PressSpec.PULL_TRAVEL else PressSpec.QUIET_PULL_TRAVEL) * smoothOut(fraction.coerceIn(0f, 1f))
        pull = Offset(drag.x * PressSpec.PULL_FOLLOW_X, drag.y * PressSpec.PULL_FOLLOW_Y)
    }

    private fun smoothOut(f: Float): Float = 1f - (1f - f) * (1f - f)


    internal suspend fun settle(reduced: Boolean) {
        val target = if (way == Way.Close) 0f else 1f
        val from = p
        val pulled = pull
        val span = abs(target - from)
        val spec = when {
            reduced -> tween(PressSpec.QUIET_MS, easing = FastOutSlowInEasing)
            turns -> spring(PressSpec.TURN_DAMPING, PressSpec.TURN_STIFFNESS, PressSpec.TURN_DONE)
            else -> spring(PressSpec.QUIET_DAMPING, PressSpec.QUIET_STIFFNESS, PressSpec.TURN_DONE)
        }
        if (span > 0f) {

            withContext(TurnClock(checkNotNull(currentCoroutineContext()[MonotonicFrameClock]))) {
                animate(from, target, speed, spec) { v, s ->
                    p = v
                    speed = s
                    if (way == Way.Open && v >= PressSpec.LAND_AT) landed = true
                    if (pulled != Offset.Zero) pull = pulled * (abs(target - v) / span).coerceIn(0f, 1f)
                }
            }
        }
        p = target
        speed = 0f
        pull = Offset.Zero
    }
}








@Stable
class IssueStage(private val shared: PageChrome = PageChrome()) {
    internal val layers = mutableStateListOf<IssueLayer>()
    private val byId = HashMap<Long, IssueLayer>()






    internal var rests by mutableIntStateOf(0)
        private set
    private var stack: List<IssuePage> by mutableStateOf(emptyList())
    internal var host: LayoutCoordinates? = null


    internal var downAt: Offset? = null


    internal var slide: EdgeBackState? = null


    private var cutNext = false


    val top: IssueLayer? get() = stack.lastOrNull()?.let { byId[it.id] }


    val moving: Boolean get() = layers.any { !it.covers }


    fun chromeOut(has: (Route) -> Boolean): Float {
        val now = stack.lastOrNull() ?: return 0f
        val rest = if (has(now.route)) 0f else 1f
        val sliding = slide?.takeIf { it.active }
        val turning = layers.filter { !it.covers }
        if (turning.isEmpty() && sliding == null) return rest

        val under = if (turning.any { it.departing }) now else stack.getOrNull(stack.size - 2) ?: return rest
        if (!has(under.route)) return rest
        if (sliding != null && turning.isEmpty()) return if (rest == 0f) 0f else 1f - sliding.fraction
        return turning.maxOf { if (has(it.page.route)) 0f else smooth(0f, PressSpec.CHROME_GONE_AT, it.p) }
    }


    fun chromeNeeded(has: (Route) -> Boolean): Boolean {
        val now = stack.lastOrNull() ?: return false
        if (has(now.route)) return true
        return (moving || slide?.active == true) && stack.getOrNull(stack.size - 2)?.let { has(it.route) } == true
    }


    fun chromeOwner(has: (Route) -> Boolean): IssueLayer? {
        val now = top ?: return null
        return if (has(now.page.route)) now else stack.getOrNull(stack.size - 2)?.takeIf { has(it.route) }?.let { byId[it.id] }
    }

    internal fun covered(layer: IssueLayer): Boolean = !shown(layer)


    internal fun shown(layer: IssueLayer): Boolean = stack.lastOrNull()?.id == layer.page.id && layers.none { it.departing }


    internal fun placed(layer: IssueLayer): Boolean {
        val sliding = slide?.active == true
        for (i in layers.lastIndex downTo 0) {
            val l = layers[i]
            if (l === layer) return true
            if (l.covers && !(sliding && l === top)) return false
        }
        return false
    }


    internal fun taken(layer: IssueLayer): Float {
        var out = 0f
        for (l in layers) if (l !== layer && l.turns && l.slot?.owner === layer) out = maxOf(out, l.p.coerceIn(0f, 1f))
        return out
    }

    fun cutNext() {
        cutNext = true
    }









    internal fun sync(pages: List<IssuePage>, animate: Boolean) {
        if (pages == stack || pages.isEmpty()) return
        val before = stack
        val was = before.lastOrNull()
        val now = pages.last()
        val ids = pages.mapTo(HashSet()) { it.id }
        val move = animate && !cutNext && was != null
        cutNext = false
        val pushed = move && was!!.id in ids && before.none { it.id == now.id }
        for (pg in pages) byId[pg.id]?.let {
            if (it.page == pg) return@let
            if (it.origin == null && it.page.work != pg.work) it.origin = it.page.work
            it.page = pg
        }
        val seen = layers.filterTo(HashSet()) { placed(it) }
        byId.keys.toList().forEach { id -> if (id !in ids && byId[id]?.page?.pinned != true) byId.remove(id) }

        if (byId[now.id] == null) {

            val same = layers.lastOrNull { it.page.id == now.id || (pushed && it.departing && it.page.route == now.route) }
            if (same != null) {
                same.page = now
                if (same.way == Way.Close) same.way = Way.Open
                byId[now.id] = same
            } else {
                val l = IssueLayer(now, shared)
                byId[now.id] = l
                layers += l
                if (move) {
                    if (was!!.id !in ids && now.side != was.side) l.dir = if (now.side > was.side) 1f else -1f
                    open(l, byId[was.id] ?: layers.lastOrNull { it.page.id == was.id })
                }
            }
        }


        val at = layers.indexOfFirst { it === byId[now.id] }
        for (l in layers.toList()) {
            if (l.page.id in ids || l.departing) continue
            val above = layers.indexOf(l) > at
            when {
                !move || l !in seen -> if (!l.page.pinned) remove(l)
                above -> l.way = Way.Close
            }
        }
        stack = pages
        compose(now.id)
        pages.getOrNull(pages.size - 2)?.let { compose(it.id) }
    }


    private fun compose(id: Long) {
        layers.firstOrNull { it.page.id == id }?.let {
            byId.getOrPut(id) { it }
            return
        }
        val page = stack.firstOrNull { it.id == id } ?: return
        val l = byId.getOrPut(id) { IssueLayer(page, shared) }
        val above = stack.dropWhile { it.id != id }.drop(1).mapTo(HashSet()) { it.id }
        val at = layers.indexOfFirst { it.page.id in above || it.departing }
        if (at < 0) layers += l else layers.add(at, l)
    }


    internal fun tidy() {
        val keep = stack.takeLast(KEEP + 1)
        for (pg in keep.asReversed()) compose(pg.id)
        val ids = keep.mapTo(HashSet()) { it.id }
        for (l in layers.toList()) if (l.page.id !in ids && !l.page.pinned && !l.departing) layers -= l
    }


    internal fun forgetCovered() {
        for (l in layers.toList()) if (covered(l) && !l.departing && !l.page.pinned) layers -= l
    }


    internal fun alive(): Set<Long> = stack.mapTo(HashSet()) { it.entry } + byId.values.map { it.page.entry } + layers.map { it.page.entry }

    private fun remove(l: IssueLayer) {
        l.letGo()
        layers -= l
    }

    internal fun closed(l: IssueLayer) {
        remove(l)
        rests++
    }

    internal fun opened(l: IssueLayer) {
        l.way = Way.Rest
        l.letGo()
        l.landed = true
        rests++
    }



    private fun rectOf(s: IssueSlotNode, clip: Boolean): Rect? = rectOf(s.coords, clip)

    private fun rectOf(at: LayoutCoordinates?, clip: Boolean): Rect? {
        val h = host?.takeIf { it.isAttached } ?: return null
        val c = at?.takeIf { it.isAttached } ?: return null
        return h.localBoundingBoxOf(c, clip)
    }


    internal fun track(l: IssueLayer) {
        val s = l.slot ?: return
        val r = rectOf(s, clip = false) ?: return
        if (r.width <= 0f || r.height <= 0f) return
        l.slotRect = r
        l.slotVisible = rectOf(s, clip = true)?.takeIf { it.width > 0f && it.height > 0f } ?: r
        l.overprint?.let { o -> rectOf(o.coords, clip = false)?.let { l.overAt = it.translate(-r.topLeft) } }
    }

    private fun usable(s: IssueSlotNode): Pair<Rect, Rect>? {
        val r = rectOf(s, clip = false) ?: return null
        val v = rectOf(s, clip = true) ?: return null
        val area = r.width * r.height
        if (area <= 0f || v.width <= 0f || v.height <= 0f || v.width * v.height < area * MIN_VISIBLE) return null
        return r to v
    }

    private fun open(l: IssueLayer, under: IssueLayer?) {
        val work = l.page.work
        if (work == null) {
            downAt = null
            l.startOpen(turning = false)
            return
        }
        val same = under?.slots.orEmpty().filter { it.work == work }.mapNotNull { s -> usable(s)?.let { s to it } }

        val d = downAt
        val from = if (d != null) same.minByOrNull { (_, r) -> distance(r.first, d) } else same.firstOrNull { it.first.focused } ?: same.firstOrNull()
        downAt = null

        l.chrome.spot = under?.chrome?.spot
        if (from != null) {
            l.preview = from.first.cover.title?.takeIf { it.id == work }
            l.take(from.first, from.second.first, from.second.second)
        }
        l.startOpen(turning = from != null)
    }


    private fun find(l: IssueLayer): Boolean {
        l.slot?.takeIf { it.owner != null }?.let { s -> usable(s)?.let { (r, v) -> l.take(s, r, v); return true } }
        val work = l.origin ?: l.page.work ?: return false
        if (ItemManage.isDeleted(work)) return false
        val under = stack.filter { it.id != l.page.id }.lastOrNull()?.let { byId[it.id] } ?: return false
        val was = l.slotRect.center
        val best = under.slots.filter { it.work == work }.mapNotNull { s -> usable(s)?.let { s to it } }.minByOrNull { (_, r) -> (r.first.center - was).getDistance() } ?: return false
        l.take(best.first, best.second.first, best.second.second)
        return true
    }


    internal suspend fun run(l: IssueLayer, reduced: Boolean) {
        if (l.way == Way.Close && !reduced && (l.origin ?: l.page.work) != null) {

            var found = find(l)
            var n = 0
            while (!found && n++ < 3) {
                withFrameNanos { }
                found = find(l)
            }
            if (!found) {
                l.letGo()
                l.turns = false
            }
        }
        if (reduced) {

            l.letGo()
            l.turns = false
            l.seeded = false
        }
        l.settle(reduced)
        if (l.way == Way.Close) closed(l) else opened(l)
    }







    fun beginBack(quiet: Boolean = false): Boolean {
        val l = top ?: return false
        if (stack.size < 2 || l.departing) return false
        if (l.page.work == null || (l.slot == null && !find(l))) {
            if (!quiet) return false
            l.letGo()
            l.turns = false
        }
        l.hold()
        return true
    }

    fun dragBack(fraction: Float, drag: Offset) {
        top?.takeIf { it.held }?.drag(fraction, drag)
    }


    fun endBack(commit: Boolean, onBack: () -> Unit) {
        val l = top?.takeIf { it.held } ?: return
        if (commit) onBack()
        if (l.way == Way.Rest) l.way = Way.Open
        l.held = false
    }

    private fun distance(r: Rect, p: Offset): Float {
        val dx = maxOf(r.left - p.x, 0f, p.x - r.right)
        val dy = maxOf(r.top - p.y, 0f, p.y - r.bottom)
        return dx * dx + dy * dy + (r.center - p).getDistance() * 1e-3f
    }

    internal companion object {

        const val KEEP = 2


        const val MIN_VISIBLE = 0.22f
    }
}

val LocalIssueStage = staticCompositionLocalOf<IssueStage?> { null }


val LocalIssueLayer = staticCompositionLocalOf<IssueLayer?> { null }
