package com.gugaart.ui.tv

import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.frontIsNew
import com.gugaart.ui.components.rememberCrossfade
import com.gugugaga.app.data.rememberImageWithSource
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.components.Seal
import kotlin.math.roundToInt
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Title
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.presswork.asCover
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.CoverSlot
import com.gugaart.ui.wide.FrostEdge
import com.gugaart.ui.wide.FrostStand
import com.gugaart.ui.wide.FrostJob
import com.gugaart.ui.wide.FrostPlates
import com.gugaart.ui.wide.FrostSpec
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.rememberFrostPlate
import com.gugaart.ui.wide.twinRule
import com.gugugaga.ds.focus.LocalFocusRegistry
import com.gugugaga.ds.focus.RemoteKey
import com.gugugaga.ds.focus.remoteKeyOf
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.theme.UiMode


object TvKitSpec {

    val POSTER_W = 214.dp
    val POSTER_H = 321.dp
    val WIDE_W = 312.dp
    val WIDE_H = 176.dp
    val EPISODE_W = 400.dp
    val EPISODE_H = 225.dp

    val CAPTION_GAP = 14.dp
    val CAPTION = 25.sp
    val CAPTION_SUB = 22.sp

    val SECTION_H = 62.dp
    val SECTION_TO_ROW = 30.dp

    val RULE_THICK = 3.dp
    val RULE_GAP = 3.dp
    val RULE_THIN = 1.dp

    val PUSH = 8.dp

    val ROW_GAP = 32.dp
    val SECTION_GAP = 44.dp

    val ROW_TAIL = 1700.dp

    val LEAD_ORIGIN = TransformOrigin(0f, 0.4f)

    val PROGRESS = 6.dp

    val SEAL = 46.dp
    val SEAL_EDGE = 10.dp
    val TICK = 44.dp
    val TICK_BESIDE_SEAL = 68.dp
    const val FADE_MS = 200

    val FADE_ENDS = 56.dp
}






@OptIn(ExperimentalFoundationApi::class)
class TvSnapSpec(private val leadPx: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = tvSnapDistance(offset, leadPx)
}


fun tvSnapDistance(offset: Float, leadPx: Float): Float = (offset - leadPx).let { if (kotlin.math.abs(it) < 1f) 0f else it }


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvSnap(lead: Dp, content: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { lead.toPx() }
    val spec = remember(px) { TvSnapSpec(px) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvKeepInView(edge: Dp, content: @Composable () -> Unit) {
    val px = with(LocalDensity.current) { edge.toPx() }
    val spec = remember(px) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = tvKeepDistance(offset, size, containerSize, px)
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}


fun tvKeepDistance(offset: Float, size: Float, container: Float, edge: Float): Float {
    val room = minOf(edge, ((container - size) / 2).coerceAtLeast(0f))
    val d = when {
        offset < room -> offset - room
        offset + size > container - room -> offset + size - (container - room)
        else -> 0f
    }
    return if (kotlin.math.abs(d) < 1f) 0f else d
}


internal fun Modifier.fadeEnds(list: ScrollableState, paper: Color): Modifier = drawWithContent {
    drawContent()
    val h = TvKitSpec.FADE_ENDS.toPx()

    val out = 20.dp.toPx()
    val w = Size(size.width + 2 * out, h)
    if (list.canScrollBackward) drawRect(Brush.verticalGradient(listOf(paper, paper.copy(alpha = 0f)), 0f, h), Offset(-out, 0f), w)
    if (list.canScrollForward) drawRect(Brush.verticalGradient(listOf(paper.copy(alpha = 0f), paper), size.height - h, size.height), Offset(-out, size.height - h), w)
}


@Stable
class TvRowState(lead: Int = 0) {
    var lead by mutableIntStateOf(lead)
    var hasFocus by mutableStateOf(false)
        internal set
    internal val scroll = ScrollState(0)
    internal val entry = FocusRequester()


    fun enter(): Boolean = runCatching { entry.requestFocus() }.getOrDefault(false)


    internal var leadKey: Any? = null

    internal var leadKin: Any? = null

    internal var seen: List<Any?>? = null


    internal fun standsAt(keys: List<Any?>): Int =
        if (!hasFocus && frontIsNew(seen, keys)) 0 else keys.indexOf(leadKey).takeIf { it >= 0 } ?: lead.coerceAtMost(keys.lastIndex)
}






fun tvRowLeadAfter(keys: List<Any?>, leadKey: Any?, lead: Int, focused: Boolean = true): Int? {
    if (leadKey == null || (lead == 0 && !focused)) return null
    val at = keys.indexOf(leadKey)
    return at.takeIf { it >= 0 && it != lead }
}





fun tvRowHeir(keys: List<Any?>, leadKey: Any?, lead: Int, kins: List<Any?>?, leadKin: Any?): Int? {
    if (leadKey == null || leadKey in keys) return null
    val kin = if (leadKin == null) -1 else kins?.indexOf(leadKin) ?: -1
    return (if (kin >= 0) kin else lead.coerceAtMost(keys.lastIndex)).takeIf { it >= 0 && it != lead }
}






internal fun Modifier.tvRowEnds(state: TvRowState, last: Int, onStart: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown || !state.hasFocus || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return@onKeyEvent false
    when (remoteKeyOf(e.key)) {
        RemoteKey.Right -> state.lead >= last
        RemoteKey.Left -> (state.lead == 0).also { if (it) onStart() }
        else -> false
    }
}














@Composable
fun <T> TvRow(
    items: List<T>,
    modifier: Modifier = Modifier,
    state: TvRowState = remember { TvRowState() },
    gap: Dp = TvKitSpec.ROW_GAP,
    start: Dp = TvSpec.LEFT,
    tag: String = "tv-row",
    key: ((T) -> Any)? = null,
    kin: ((T) -> Any?)? = null,
    onHeir: ((gone: Any, now: T) -> Unit)? = null,
    content: @Composable (index: Int, item: T, lead: Boolean) -> Unit,
) {
    val keys = if (key == null) null else items.map(key)
    val kins = if (kin == null) null else items.map(kin)
    val requesters = remember { HashMap<Int, FocusRequester>() }
    val lefts = remember { HashMap<Int, Int>() }

    val held = remember(keys) { state.hasFocus }
    val fresh = remember(keys) { keys != null && !held && frontIsNew(state.seen, keys) }
    val lane = remember { TvLane() }

    val to = remember(keys) {
        val parked = state.lead == 0 && !held
        val at = if (keys == null) null else if (fresh) 0.takeIf { state.lead != 0 } else tvRowLeadAfter(keys, state.leadKey, state.lead, held) ?: if (parked) null else tvRowHeir(keys, state.leadKey, state.lead, kins, state.leadKin)
        lane.handing = held && at != null
        at
    }
    if (keys != null) LaunchedEffect(keys) {
        val was = state.leadKey
        val at = to ?: state.lead
        state.lead = at

        state.leadKey = keys.getOrNull(at)
        state.leadKin = kins?.getOrNull(at)
        state.seen = keys
        if (!held && was != null && was != state.leadKey && (fresh || was !in keys)) items.getOrNull(at)?.let { onHeir?.invoke(was, it) }
        lane.handing = false
        if (to == null) return@LaunchedEffect

        if (held) runCatching { requesters[at]?.requestFocus() }
        else {
            withFrameNanos { }
            lefts[at]?.let { state.scroll.scrollTo(it - (lefts[0] ?: it)) }
        }
    }
    val wide = LocalWideNav.current
    val registry = LocalFocusRegistry.current
    lane.start = with(LocalDensity.current) { start.toPx() }
    TvSnap(start) { CompositionLocalProvider(LocalTvLane provides lane) {
        Row(
            modifier
                .fillMaxWidth()
                .onPlaced { lane.port = it }
                .focusRequester(state.entry)
                .onFocusChanged { state.hasFocus = it.hasFocus }
                .tvRowEnds(state, items.lastIndex) { wide.openRail(registry.lastFocusedPress) }
                .focusGroup()
                .horizontalScroll(state.scroll, enabled = false)
                .padding(start = start, end = TvKitSpec.ROW_TAIL)
                .testTag(tag),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            for ((i, item) in items.withIndex()) {
                val past = i < state.lead
                val a by animateFloatAsState(if (past) 0f else 1f, tween(remember(past) { if (TvPerfGovernor.degraded) 0 else TvKitSpec.FADE_MS }), label = "tv-row-fade")
                val aside = tvRowPush(state.hasFocus && i > state.lead)
                Box(
                    Modifier
                        .then(if (keys != null) Modifier.onPlaced { lefts[i] = it.positionInParent().x.roundToInt() } else Modifier)
                        .then(if (keys != null) Modifier.focusRequester(requesters.getOrPut(i) { FocusRequester() }) else Modifier)
                        .onFocusChanged { if (it.hasFocus) { state.lead = i; state.leadKey = keys?.getOrNull(i); state.leadKin = kins?.getOrNull(i) } }
                        .focusProperties { canFocus = state.hasFocus || i >= state.lead }
                        .then(if (past || a < 1f) Modifier.graphicsLayer { alpha = a } else Modifier)
                        .drawWithContent {
                            if (i >= state.lead - 1 && i <= state.lead + 8) pushedAside(aside.value)
                        },
                ) { content(i, item, i == state.lead) }
            }
        }
    } }
}


@Composable
internal fun tvRowPush(on: Boolean): androidx.compose.runtime.State<Float> {
    val still = LocalMotionPrefs.current.reducedMotion
    return animateFloatAsState(if (on) 1f else 0f, remember(on, still) { if (still || TvPerfGovernor.degraded) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(1f, TvRegister.STIFFNESS) }, label = "tv-row-push")
}


internal fun ContentDrawScope.pushedAside(k: Float) {
    val dx = k * (size.width * (TvFocusSpec.CARD_LIFT - 1f) + TvKitSpec.PUSH.toPx())
    if (dx == 0f) drawContent() else translate(left = dx) { this@pushedAside.drawContent() }
}





@Composable
fun TvSectionHeader(title: String, modifier: Modifier = Modifier, trailing: String? = null, note: String? = null, aside: (@Composable RowScope.() -> Unit)? = null) {
    val colors = Guga.colors
    Row(
        modifier.fillMaxWidth().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT).height(TvKitSpec.SECTION_H).tvTwinRule(colors.ink).padding(top = 7.dp).testTag("tv-section"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(title, Modifier.alignByBaseline(), style = Guga.song(Guga.type.section, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
        if (!trailing.isNullOrEmpty()) BasicText(trailing, Modifier.alignByBaseline().padding(start = 16.dp), style = Guga.note(23.sp, colors.dim), maxLines = 1)
        if (note != null) BasicText(note, Modifier.weight(1f).alignByBaseline().padding(start = 40.dp), style = Guga.note(23.sp, colors.dim).copy(textAlign = androidx.compose.ui.text.style.TextAlign.End), maxLines = 1, overflow = TextOverflow.Ellipsis)
        else Spacer(Modifier.weight(1f))
        aside?.invoke(this)
    }
}


fun Modifier.tvTwinRule(ink: Color): Modifier = twinRule(ink, TvKitSpec.RULE_THICK, TvKitSpec.RULE_GAP, TvKitSpec.RULE_THIN)


@Composable
fun TvCardCaption(title: AnnotatedString, sub: String?, focused: Boolean, modifier: Modifier = Modifier, pre: String? = null, titleLines: Int = 2) =
    TvCardCaption(title, sub, { focused }, modifier, pre, titleLines)


@Composable
fun TvCardCaption(title: AnnotatedString, sub: String?, focused: () -> Boolean, modifier: Modifier = Modifier, pre: String? = null, titleLines: Int = 2, tail: String? = null, subInk: (() -> Float)? = null) {
    val colors = Guga.colors
    val ink = colors.ink
    val dim = colors.dim
    val titleColor = remember(focused, ink, dim) { { if (focused()) ink else dim } }

    val subColor = remember(dim) { { dim } }
    Column(modifier.padding(top = TvKitSpec.CAPTION_GAP)) {
        val titleStyle = Guga.song(TvKitSpec.CAPTION, FontWeight.Bold, lineHeight = TvKitSpec.CAPTION * 1.3f)
        if (tail != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                BasicText(title, Modifier.weight(1f, fill = false), style = titleStyle, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(tail, style = titleStyle, color = titleColor, maxLines = 1)
            }
        } else if (pre != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BasicText(pre, style = Guga.numeral(TvKitSpec.CAPTION), color = { colors.spot }, maxLines = 1)
                BasicText(title, style = titleStyle, color = titleColor, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
            }
        } else {
            BasicText(title, style = titleStyle, color = titleColor, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
        }
        if (!sub.isNullOrEmpty()) {
            BasicText(sub, Modifier.padding(top = 4.dp).then(if (subInk == null) Modifier else Modifier.graphicsLayer { alpha = subInk() }), style = Guga.song(TvKitSpec.CAPTION_SUB, FontWeight.SemiBold), color = subColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
internal fun BoxScope.TvNoPicture(name: String, number: String?) {
    val colors = Guga.colors
    Box(
        Modifier.matchParentSize()
            .drawBehind { drawRect(Brush.linearGradient(listOf(Color(0xFF2A251C), Color(0xFF17140F)), Offset(0f, 0f), Offset(size.width * 0.5f, size.height))) }
            .border(1.dp, colors.line)
            .padding(18.dp)
            .testTag("tv-nopic"),
    ) {
        if (!number.isNullOrEmpty()) BasicText(number, Modifier.align(Alignment.TopStart), style = Guga.numeral(66.sp), color = { colors.spot }, maxLines = 1)
        BasicText(
            name,
            Modifier.align(Alignment.BottomStart),
            style = Guga.song(if (number != null) 25.sp else 30.sp, FontWeight.Black, lineHeight = if (number != null) 33.sp else 38.sp),
            maxLines = if (number != null) 2 else 4,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


@Composable
private fun BoxScope.TvCardProgress(progress: Float) {
    if (progress <= 0f) return
    val colors = Guga.colors
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(TvKitSpec.PROGRESS).background(colors.paper.copy(alpha = 0.6f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0.03f, 1f)).height(TvKitSpec.PROGRESS).drawBehind { drawRect(colors.spot) })
    }
}





private const val DEFAULT_SUB = "\u0000default\u0000"

@Composable
fun TvPosterCard(
    title: Title,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    key: String? = title.id,
    default: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
    width: Dp = TvKitSpec.POSTER_W,
    sub: String? = DEFAULT_SUB,
    name: AnnotatedString? = null,
    progress: Float = 0f,
    origin: TransformOrigin = TransformOrigin(0.5f, 0.4f),
    knownSize: androidx.compose.ui.unit.IntSize? = null,
) {
    val chrome = LocalChrome.current
    val subText = if (sub !== DEFAULT_SUB) sub else remember(title.id, title.year, title.rating) {
        listOfNotNull(title.year?.toString(), title.rating?.let { "★ $it" }).joinToString(" · ")
    }
    val shownName = name ?: remember(title.name) { AnnotatedString(title.name) }
    val boxSize = knownSize ?: with(LocalDensity.current) { androidx.compose.ui.unit.IntSize(width.roundToPx(), (width * 1.5f).roundToPx()) }
    val press = com.gugugaga.ds.physics.rememberPressState()
    val tv = LocalWideNav.current.tv
    val isFocused = remember(press) { { press.focused } }
    val picCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val focusCb = remember(picCoords, onFocus, tv) {
        {
            picCoords[0]?.takeIf { it.isAttached }?.let { tv.focusedPicture = it.boundsInRoot() }
            onFocus?.invoke()
            Unit
        }
    }
    val fav = chrome.isFavorite(title)
    val played = chrome.isPlayed(title.id, title.played)
    TvFocusable(onClick, modifier.width(width).testTag("tv-poster"), TvFocusKind.Card, key, default, title.name, onLongClick = onLongClick, press = press, origin = origin, onFocus = focusCb, frame = false, leaf = true) { _ ->
        TvRegisterMark(press) { picCoords[0] }

        Column {
            CoverSlot(remember(title) { title.asCover() }, press) { TvPosterPicture(title, boxSize, width * 1.5f, fav, played, progress, isFocused, picCoords, tv) }
            TvCardCaption(shownName, subText, isFocused)
        }
    }
}

@Composable
private fun TvPosterPicture(
    title: Title,
    boxSize: androidx.compose.ui.unit.IntSize,
    height: Dp,
    fav: Boolean,
    played: Boolean,
    progress: Float,
    isFocused: () -> Boolean,
    picCoords: Array<LayoutCoordinates?>,
    tv: TvShellState,
) {
    val register = LocalTvRegister.current
    val lane = LocalTvLane.current
    Box(
        Modifier.fillMaxWidth().height(height)
            .onGloballyPositioned { c ->
                picCoords[0] = c
                if (isFocused()) {
                    tv.focusedPicture = c.boundsInRoot()
                    register?.nudge(c, lane)
                }
            }
            .then(if (register == null) Modifier.tvCardFrame(isFocused) else Modifier)
            .background(Color(0xFF1C1914))
            .border(1.dp, Guga.colors.ink.copy(alpha = 0.16f)),
    ) {
        CoverImage(
            title.art.poster,
            Modifier.fillMaxSize(),
            Framing(0.5f, 0.5f),
            knownSize = boxSize,

            placeholder = { Box(Modifier.fillMaxSize()) { TvNoPicture(title.name, null) } },
        )
        if (fav) Seal(Modifier.align(Alignment.TopEnd).padding(TvKitSpec.SEAL_EDGE).graphicsLayer { rotationZ = -7f }.testTag("tv-card-seal"), size = TvKitSpec.SEAL)
        val tickEnd = if (fav) TvKitSpec.TICK_BESIDE_SEAL else 8.dp
        if (played) ProofTick(true, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = tickEnd).testTag("tv-card-tick"), size = TvKitSpec.TICK, box = false)
        TvCardProgress(progress)
    }
}





@Composable
fun TvLandscapeCard(
    image: String?,
    title: String,
    sub: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    key: String? = null,
    default: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
    width: Dp = TvKitSpec.WIDE_W,
    height: Dp = TvKitSpec.WIDE_H,
    number: String? = null,
    pre: String? = null,

    tail: String? = null,
    progress: Float = 0f,
    seen: Boolean = false,
    caption: Boolean = true,

    subInk: (() -> Float)? = null,
    framing: Framing = Framing.DEFAULT,
    origin: TransformOrigin = TransformOrigin(0.5f, 0.4f),

    cover: IssueCover? = null,
) {
    val boxSize = with(LocalDensity.current) { androidx.compose.ui.unit.IntSize(width.roundToPx(), height.roundToPx()) }
    val shownName = remember(title) { AnnotatedString(title) }
    val press = com.gugugaga.ds.physics.rememberPressState()
    val tv = LocalWideNav.current.tv
    val isFocused = remember(press) { { press.focused } }
    val picCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val focusCb = remember(picCoords, onFocus, tv) {
        {
            picCoords[0]?.takeIf { it.isAttached }?.let { tv.focusedPicture = it.boundsInRoot() }
            onFocus?.invoke()
            Unit
        }
    }
    TvFocusable(onClick, modifier.width(width).testTag("tv-wide"), TvFocusKind.Card, key, default, title, onLongClick = onLongClick, press = press, origin = origin, onFocus = focusCb, frame = false, leaf = true) { _ ->
        TvRegisterMark(press) { picCoords[0] }
        Column {
            CoverSlot(cover, press) { TvWidePicture(image, title, number, boxSize, height, framing, seen, progress, isFocused, picCoords, tv) }

            TvCardCaption(shownName, sub, isFocused, Modifier.graphicsLayer { alpha = if (caption) 1f else 0f }, pre = pre, titleLines = 1, tail = tail, subInk = subInk)
        }
    }
}

@Composable
private fun TvWidePicture(
    image: String?,
    title: String,
    number: String?,
    boxSize: androidx.compose.ui.unit.IntSize,
    height: Dp,
    framing: Framing,
    seen: Boolean,
    progress: Float,
    isFocused: () -> Boolean,
    picCoords: Array<LayoutCoordinates?>,
    tv: TvShellState,
) {
    val register = LocalTvRegister.current
    val lane = LocalTvLane.current
    Box(
        Modifier.fillMaxWidth().height(height)
            .onGloballyPositioned { c ->
                picCoords[0] = c
                if (isFocused()) {
                    tv.focusedPicture = c.boundsInRoot()
                    register?.nudge(c, lane)
                }
            }
            .then(if (register == null) Modifier.tvCardFrame(isFocused) else Modifier)
            .background(Color(0xFF1C1914))
            .border(1.dp, Guga.colors.ink.copy(alpha = 0.16f)),
    ) {
        CoverImage(
            image,
            Modifier.fillMaxSize(),
            framing,
            knownSize = boxSize,
            placeholder = if (image == null) ({ Box(Modifier.fillMaxSize()) { TvNoPicture(title, number.orEmpty()) } }) else null,
        )
        if (seen) ProofTick(true, Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 8.dp), size = TvKitSpec.TICK, box = false)
        TvCardProgress(progress)
    }
}









@Composable
fun TvBleedBackdrop(plate: ImageBitmap?, heightFraction: Float = 1f, start: Float = 0f, active: Boolean = true) {
    if (Guga.uiMode != UiMode.Tv) return
    val nav = LocalWideNav.current
    val paper = Guga.colors.paper
    var small by remember { mutableStateOf<ImageBitmap?>(null) }
    if (com.gugaart.ui.idle.LocalIdleClock.current == null) {
        small = remember(plate, heightFraction, start) { plate?.let { tvBackdropOf(it, paper, heightFraction, start) } }
    } else {
        LaunchedEffect(plate, heightFraction, start, paper) {
            small = if (plate == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { tvBackdropOf(plate, paper, heightFraction, start) }
        }
    }
    val now = small
    DisposableEffect(active, now) {
        if (active) nav.bleedBackdrop = now
        onDispose { if (nav.bleedBackdrop === now) nav.bleedBackdrop = null }
    }
}


fun tvBackdropOf(plate: ImageBitmap, paper: Color, heightFraction: Float, start: Float = 0f, w: Int = 480, h: Int = 270): ImageBitmap {
    val out = ImageBitmap(w, h)
    val ih = (h * heightFraction.coerceIn(0.05f, 1f)).roundToInt()
    val x = (w * start.coerceIn(0f, 0.95f)).roundToInt()
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(w.toFloat(), h.toFloat())) {
        drawRect(paper)
        drawImage(plate, dstOffset = IntOffset(x, 0), dstSize = IntSize(w - x, ih), filterQuality = FilterQuality.Medium)
    }
    return out
}




@Immutable
data class TvPlateKind(val spec: FrostSpec, val start: Dp, val scale: Float) {

    fun size(height: Dp): IntSize = IntSize(((1920f - start.value) * scale).roundToInt().coerceAtLeast(1), (height.value * scale).roundToInt().coerceAtLeast(1))

    fun job(height: Dp, paper: Color, poster: Boolean) = FrostJob(size(height), spec, paper, poster)
}


object TvPlates {




    val COVER = TvPlateKind(
        FrostSpec(
            left = FrostEdge(0.06f, 0.32f), right = FrostEdge(0f, 0.07f, 0.4f), top = FrostEdge(0.03f, 0.30f), bottom = FrostEdge(0.02f, 0.26f), from = -1f / 3f,

            framing = Framing(0.5f, 0.06f),
        ),
        480.dp, 0.85f,
    )


    val STORY = TvPlateKind(
        FrostSpec(
            left = FrostEdge(0f, 0.30f), right = FrostEdge(0f, 0.07f, 0.4f), top = FrostEdge(0f, 0.30f, 0.12f), bottom = FrostEdge(0.02f, 0.34f),
            stand = FrostStand(Rect(360f / 1080f, 112f / 460f, 984f / 1080f, 448f / 460f)), framing = Framing(0.5f, 0.12f),
        ),
        840.dp, 1f,
    )
}









@Composable
fun TvBleed(
    backdrop: String?,
    poster: String?,
    height: Dp,
    modifier: Modifier = Modifier,
    kind: TvPlateKind = TvPlates.STORY,
    grey: Boolean = false,
    plates: FrostPlates = remember { FrostPlates() },
    screenHeight: Dp = 1080.dp,
    reportBackdrop: Boolean = true,
) {
    val backdropUrl = remember(backdrop) { backdrop?.let(::tvBleedUrl) }
    val posterUrl = remember(poster, kind) { poster?.takeIf { kind.spec.stand != null }?.let(::tvBleedUrl) }

    val chain = remember(backdropUrl, posterUrl) { listOfNotNull(backdropUrl, posterUrl).distinct() }
    val got = rememberImageWithSource(chain, com.gugugaga.app.data.ImagePriority.FirstScreen)


    var hold by remember(chain) { mutableStateOf(true) }
    LaunchedEffect(chain) {
        kotlinx.coroutines.delay(TV_BLEED_HOLD_MS)
        hold = false
    }
    val mine = got != null && got.first in chain
    val heldPoster = remember { booleanArrayOf(backdrop == null) }
    if (mine) heldPoster[0] = got!!.first != backdropUrl
    val stands = heldPoster[0]
    val bmp = if (mine || hold && chain.isNotEmpty()) got?.second else null
    val paper = Guga.colors.paper

    val plate = rememberFrostPlate(bmp, remember(height, kind, paper, stands) { kind.job(height, paper, stands) }, plates, ready = mine)
    val cf = rememberCrossfade(plate, clearOnNull = true)
    TvBleedBackdrop(plate, height / screenHeight, start = kind.start.value / 1920f, active = reportBackdrop)
    val faint = if (grey) 0.5f else 1f
    Box(
        modifier
            .padding(start = kind.start)
            .fillMaxWidth()
            .height(height)
            .testTag(if (bmp == null) "tv-bleed-empty" else if (stands) "tv-bleed-poster" else "tv-bleed")

            .drawBehind {
                cf.previous?.let { drawPlate(it, faint) }
                cf.current?.let { drawPlate(it, faint * cf.alpha) }
            },
    )
}


private fun DrawScope.drawPlate(plate: ImageBitmap, alpha: Float) {
    if (alpha > 0f) drawImage(plate, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Low)
}





const val TV_BLEED_W = 1280


const val TV_BLEED_HOLD_MS = 800L


fun tvBleedUrl(url: String): String = if (TvFlipProbe.bleed == "full") url else com.gugaart.ui.data.ImageSizing.capWidth(url, TV_BLEED_W)





@Composable
fun TvChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, key: String? = null, default: Boolean = false, trailing: String? = null) {
    val colors = Guga.colors
    TvFocusable(onClick, modifier.testTag(if (selected) "tv-chip-on" else "tv-chip"), TvFocusKind.Chip, key, default, text) { focused ->
        val ink = if (focused) colors.onInk else if (selected) colors.spot else colors.ink
        Row(
            Modifier.then(if (focused) Modifier else Modifier.border(1.5.dp, if (selected) colors.spot else colors.faint)).height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selected) Box(Modifier.size(10.dp).background(if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot))
            BasicText(text, style = Guga.song(23.sp, FontWeight.SemiBold, ink), maxLines = 1)

            if (trailing != null) BasicText(trailing, style = if (trailing.all { it.code < 0x2E80 }) Guga.numeral(21.sp, ink.copy(alpha = 0.7f)) else Guga.song(18.sp, FontWeight.Medium, ink.copy(alpha = 0.7f)), maxLines = 1)
        }
    }
}
