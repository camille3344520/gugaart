package com.gugaart.ui.tv.detail

import androidx.compose.ui.graphics.FilterQuality
import com.gugaart.ui.tv.tv
import com.gugugaga.app.nav.Route
import com.gugaart.ui.wide.PosterRim
import com.gugaart.ui.wide.drawStanding
import com.gugaart.ui.wide.rememberPictureRect
import com.gugaart.ui.wide.landsHere
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.theme.GugaMotion
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.components.HatchPlate
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.components.Seal
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.hatch
import com.gugaart.ui.components.rememberDarkLogo
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvClock
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.openRail
import com.gugaart.ui.wide.CoverStays
import com.gugaart.ui.wide.rightPageSize
import com.gugugaga.app.data.rememberImage
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlin.math.roundToInt




object TvDetailSpec {

    val LEAD_LINE = 43.dp

    val HERO_WIDTH = 1080.dp

    val SIDE_HEAD_AIR = 16.dp
    val HERO_BOTTOM = 112.dp

    val LOGO_W = 620.dp
    val LOGO_H = 180.dp

    val TITLE_TIERS = listOf(100.sp, 72.sp, 52.sp, 44.sp)

    val RATING = 68.sp

    val DOWN_BOTTOM = 42.dp

    val EH_HEIGHT = 136.dp
    val EH_LOGO_W = 300.dp
    val EH_LOGO_H = 76.dp

    val CARD_GAP = 32.dp

    val EP_H = 225.dp
    val PERSON_H = 226.dp
    val POSTER_H = 321.dp

    val CHIP_H = 58.dp

    const val PAGE_MS = 320

    const val DEEP_ALPHA = 0.13f

    val SIDE_LEFT = 1280.dp

    val CTA_WIDTH = SIDE_LEFT - TvSpec.LEFT

    val CHIP_PAD = 22.dp
    val CHIP_AIR = 10.dp
    val CHIP_GAP = 14.dp
    val COSTAR_FACE = 60.dp
    val PERSON_W = 1000.dp

    val BTN_H = 76.dp
    val BTN_PAD = 24.dp
    val BTN_GAP = 14.dp
    val BTN_ICON = 30.dp
    val BTN_SLOT = 42.dp
    val BTN_TEXT = 30.sp
    val BTN_NOTE = 23.sp



    val STAND = Rect(1240f, 104f, 1824f, 884f)

    const val NO_POSTER_MS = 1_500L
}


fun tvTitleTier(name: String): Int {
    val n = name.trim().length
    return when {
        n <= 5 -> 0
        n <= 7 -> 1
        n <= 10 -> 2
        else -> 3
    }
}


fun tvFirstSentence(overview: String, max: Int = 92): String {
    val t = overview.trim()
    if (t.isEmpty()) return ""
    val end = t.indexOfFirst { it == '。' || it == '！' || it == '？' || it == '!' || it == '?' }
    val first = if (end in 0 until t.length) t.substring(0, end + 1) else t
    return if (first.length <= max) first else first.take(max - 1).trimEnd('，', '、', ' ') + "…"
}


private class TvPrint(val image: ImageBitmap, val plates: TvPagePlates)








@Composable
fun TvBackdrop(art: Art, deep: Boolean, modifier: Modifier = Modifier, heavy: Boolean = false, framing: Framing = Framing(0.5f, 0.12f), text: TvTextAt = TvTextAt.Bottom) {
    val colors = Guga.colors
    val graph = com.gugugaga.app.ui.LocalGraph.current
    val tv = LocalWideNav.current.tv
    val work = LocalIssueLayer.current?.page?.work
    val onTop = LocalOnTop.current
    val playing = (graph.nav.route as? Route.Play)?.id
    val from = tv.pageArt?.takeIf { work == null && playing != null && tvSameWork(it.work, RemoteRef.plain(playing), under = tv.stage?.top?.page?.work, card = tv.playedCard) { id -> graph.queries.cachedItem(id)?.seriesId } }
    val show = from?.art ?: art

    val posterFirst = remember(show.poster) { show.backdrop == null && show.poster != null }
    val wide = pagePicture(show.backdrop)
    val stands = show.backdrop == null || posterFirst && wide == null
    val url = if (stands) show.poster else show.backdrop
    if (work != null && onTop) SideEffect { tv.pageArt = TvPageArt(work, if (stands) art.copy(backdrop = null) else art, heavy, framing, text) }
    val frame = from?.framing ?: framing
    val textAt = from?.text ?: text
    val image = if (stands) pagePicture(show.poster) else wide
    val p = colors.paper
    val plates = rememberTvPagePlates(image, url?.let { TvPageLook(it, stands, from?.heavy ?: heavy, frame, textAt) }, p)

    val print = remember(image, plates) { plates?.let { image?.let { i -> TvPrint(i, it) } } }
    val kept = remember { arrayOfNulls<TvPrint>(1) }
    if (print != null || url == null) kept[0] = print
    val target = kept[0]
    var now by remember { mutableStateOf(target) }
    var before by remember { mutableStateOf<TvPrint?>(null) }
    val fade = remember { Animatable(1f) }
    val reduced = LocalMotionPrefs.current.reducedMotion
    LaunchedEffect(target) {
        if (target !== now) {
            before = now
            now = target
            fade.snapTo(0f)
        }
        fade.animateTo(1f, tween(GugaMotion.COVER_FADE_MS))
        before = null
    }
    val tone = (now ?: target)?.plates?.tone
    if (work != null && onTop) {
        SideEffect { tv.sideTone = tone }
        DisposableEffect(tv) { onDispose { tv.sideTone = null } }
    }
    val down = animateFloatAsState(if (deep) 1f else 0f, tween(if (reduced) 0 else TvDetailSpec.PAGE_MS), label = "tv-bd")

    val under by remember { derivedStateOf { down.value < 1f || now == null || before != null } }
    val lineColor = colors.line
    Box(modifier.fillMaxSize().testTag("tv-backdrop")) {

        Box(
            Modifier.fillMaxSize().graphicsLayer { }.drawBehind {
                if (!under) return@drawBehind
                drawRect(p)
                if (url == null) {
                    hatch(lineColor.copy(alpha = 0.06f), 9.dp.toPx(), 1.dp.toPx())
                    drawWhole(tvShade(TvShadeKind(heavy, bright = false, text), p))
                }
                before?.let { drawPrint(it, frame, 1f) }
                now?.let { drawPrint(it, frame, fade.value) }
            },
        )

        CoverStays(stay = target == null, if (stands) Modifier.standsAt(tvStandFrame(target?.plates?.part?.size)) else Modifier.align(Alignment.TopEnd).rightPageSize())
        now?.plates?.frame?.let { Box(Modifier.standsAt(it).testTag("tv-backdrop-poster")) }

        Box(
            Modifier.fillMaxSize().graphicsLayer { }.drawBehind {
                val t = down.value
                if (t <= 0f) return@drawBehind

                before?.let { drawDeep(it, p, t) }
                val n = now
                if (n != null) drawDeep(n, p, if (before != null) t * fade.value else t) else drawRect(p, alpha = t * (1f - TvDetailSpec.DEEP_ALPHA))
            },
        )
    }
}


@Composable
private fun pagePicture(url: String?): ImageBitmap? {
    val images = com.gugugaga.app.ui.LocalGraph.current.images
    val own = rememberImage(url)
    val low = remember(url) { url?.let { com.gugaart.ui.tv.tvBleedUrl(it) }?.takeIf { it != url }?.let { images.peek(it) } }
    return own ?: low
}


private fun DrawScope.drawDeep(print: TvPrint, paper: Color, alpha: Float) {
    print.plates.deep?.let { drawWhole(it, alpha) } ?: drawRect(paper, alpha = alpha)
}

private fun DrawScope.drawPrint(print: TvPrint, framing: Framing, alpha: Float) {
    val at = print.plates.frame
    val part = print.plates.part
    if (at != null && part != null) {
        val k = size.width / 1920f
        drawStanding(print.image, PosterRim(part, print.plates.first), Rect(at.left * k, at.top * k, at.right * k, at.bottom * k), alpha)
        return
    }
    drawCover(print.image, framing, alpha, quality = FilterQuality.Medium)
    drawWhole(print.plates.first, alpha)
}


private fun Modifier.standsAt(at: Rect): Modifier = padding(start = at.left.dp, top = at.top.dp).size(at.width.dp, at.height.dp)





@Composable
fun BoxScope.TvStandPoster(url: String?, title: String, modifier: Modifier = Modifier, fallback: Boolean = true, bare: Boolean = false) {
    if (url == null) {
        val plate = com.gugaart.ui.tvbox.rememberLate(bare, TvDetailSpec.NO_POSTER_MS)
        AnimatedVisibility(plate && bare, Modifier.align(Alignment.TopStart).standsAt(tvStandFrame(null)), enter = fadeIn(tween(GugaMotion.COVER_FADE_MS)), exit = fadeOut(tween(GugaMotion.COVER_FADE_MS))) {
            HatchPlate(Rules.monogram(title, person = false), Modifier.fillMaxSize().testTag("tv-detail-bare"), caption = title)
        }
        Box(Modifier.landsHere(false))
        return
    }
    val image = rememberImage(url, keepPrevious = true)
    val part = rememberPictureRect(image)
    val kept = remember(title) { arrayOfNulls<IntRect>(1) }
    if (part != null) kept[0] = part
    val late = com.gugaart.ui.tvbox.rememberLate(kept[0] == null && fallback, TvDetailSpec.NO_POSTER_MS)
    Box(Modifier.align(Alignment.TopStart).standsAt(tvStandFrame(kept[0]?.size)).then(modifier).landsHere()) {
        if (late) HatchPlate(Rules.monogram(title, person = false), Modifier.fillMaxSize(), caption = title)
    }
}


@Composable
fun TvRunHead(english: String = "", caption: String?, today: Today, modifier: Modifier = Modifier, badges: List<com.gugaart.ui.player.FormatBadge> = emptyList()) {
    val colors = Guga.colors


    Row(
        modifier.fillMaxWidth().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvSpec.TOP).heightIn(min = 52.dp).testTag("tv-run-head"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText("咕咕嘎嘎", style = Guga.song(24.sp, FontWeight.Black, letterSpacing = 0.3.em), maxLines = 1)

        if (english.isNotEmpty()) Box(Modifier.padding(start = 4.dp, end = 18.dp).width(1.dp).height(22.dp).background(colors.line))
        if (english.isNotEmpty()) BasicText(english, style = Guga.numeral(20.sp, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (badges.isNotEmpty()) com.gugaart.ui.player.FormatBadgeRow(badges, 1.5f, Modifier.padding(end = 30.dp), notes = false)
        else if (caption != null) BasicText(caption, Modifier.padding(end = 30.dp), style = Guga.song(28.sp, FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        TvClock(today, 34.sp)
    }
}





@Composable
fun TvTitle(title: Title, modifier: Modifier = Modifier, small: Boolean = false, width: Dp = if (small) TvDetailSpec.EH_LOGO_W else TvDetailSpec.LOGO_W, height: Dp = if (small) TvDetailSpec.EH_LOGO_H else TvDetailSpec.LOGO_H) {
    val textOnly = LocalPreset.current.textTitles
    val logo = if (textOnly) null else com.gugaart.ui.components.rememberLogoImage(title.art.logo)
    if (title.art.logo != null && !textOnly) {

        val dark = rememberDarkLogo(logo)
        Box(modifier.testTag(if (logo == null) "tv-title-text" else if (dark) "tv-title-backed" else "tv-title-logo")) {
            TitleLogo(title.name, title.art.logo, width, if (dark && !small) height - 10.dp else height, baseSize = if (small) 44.sp else TvDetailSpec.TITLE_TIERS[tvTitleTier(title.name)] / Rules.TITLE_SCALE[Rules.titleTier(title.name)])
        }
    } else {
        val tier = tvTitleTier(title.name)
        val size = if (small) 44.sp else TvDetailSpec.TITLE_TIERS[tier]
        BasicText(
            title.name,
            modifier.then(if (small) Modifier else Modifier.width(TvDetailSpec.HERO_WIDTH)).testTag("tv-title-text"),
            style = Guga.song(size, FontWeight.Black, lineHeight = size * 1.12f, letterSpacing = 0.04.em),
            maxLines = if (small) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}


@Composable
fun TvMeta(rating: String?, facts: List<String>, modifier: Modifier = Modifier, critic: Int? = null) {
    val colors = Guga.colors
    val line = listOfNotNull(critic?.let { "影评人 $it" }) + facts
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (rating != null) {
            BasicText(rating, style = Guga.numeral(TvDetailSpec.RATING), maxLines = 1)
            BasicText("TMDB\n评分", Modifier.padding(start = 14.dp), style = Guga.song(18.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 2)
        } else {
            BasicText("暂无\n评分", style = Guga.song(18.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 2)
        }
        if (line.isNotEmpty()) {
            BasicText(line.joinToString("　·　"), Modifier.padding(start = 32.dp), style = Guga.song(25.sp, FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
fun BoxScope.TvDownHint(parts: List<String>) {
    if (parts.isEmpty()) return
    val colors = Guga.colors
    Row(Modifier.align(Alignment.BottomStart).padding(start = TvSpec.LEFT, bottom = TvDetailSpec.DOWN_BOTTOM), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(GuguIcon.ChevronDown, colors.spot, 26.dp)
        BasicText(parts.joinToString("　·　"), style = Guga.song(22.sp, color = colors.dim, letterSpacing = 0.06.em), maxLines = 1)
    }
}


@Composable
fun TvSecHead(title: String, english: String = "", modifier: Modifier = Modifier, trailing: String? = null, small: Boolean = false) {
    val colors = Guga.colors
    Row(modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        BasicText(title, style = Guga.song(if (small) 30.sp else 38.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
        if (english.isNotEmpty()) BasicText(english, Modifier.padding(top = 10.dp), style = Guga.numeral(20.sp, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
        Box(Modifier.weight(1f).height(1.dp).background(colors.line))
        if (trailing != null) BasicText(trailing, style = Guga.note(23.sp, colors.dim), maxLines = 1)
    }
}


@Composable
fun TvSectionTop(title: Title, note: String, today: Today, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = TvSpec.LEFT, end = TvSpec.RIGHT)
            .height(TvDetailSpec.EH_HEIGHT)
            .drawBehind { drawLine(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
            .padding(top = TvSpec.TOP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvTitle(title, small = true)
        Spacer(Modifier.weight(1f))
        BasicText(note, style = Guga.note(24.sp, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.width(24.dp))
        TvClock(today)
    }
}





@Composable
fun TvScreens(screen: Int, count: Int, modifier: Modifier = Modifier, content: @Composable (index: Int) -> Unit) {
    val reduced = LocalMotionPrefs.current.reducedMotion
    val at = animateFloatAsState(screen.toFloat(), tween(if (reduced) 0 else TvDetailSpec.PAGE_MS), label = "tv-screens")
    val live = com.gugaart.ui.idle.LocalIdleClock.current != null
    var extraReady by remember { mutableStateOf(!live) }

    val landed = com.gugaart.ui.presswork.LocalIssueLayer.current?.landed != false
    if (!extraReady) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            extraReady = true
        }
    }
    Layout(
        content = {
            for (i in 0 until count) Box(Modifier.fillMaxSize().testTag("tv-screen-$i")) {
                if (i == 0 || i == screen || (extraReady && landed)) content(i)
            }
        },
        modifier = modifier.fillMaxSize().clipToBounds().testTag("tv-screens-$screen"),
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {

            placeables.forEachIndexed { i, p -> p.placeWithLayer(0, 0) { translationY = ((i - at.value) * constraints.maxHeight).roundToInt().toFloat() } }
        }
    }
}






@Composable
fun <T> TvLeadRow(
    group: String,
    items: List<T>,
    keyOf: (T) -> String,
    itemWidth: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    gap: Dp = TvDetailSpec.CARD_GAP,
    start: Dp = TvSpec.LEFT,
    default: String? = null,

    visible: Int = 6,
    content: @Composable (item: T, key: String, focused: Boolean) -> Unit,
) {
    val groups = LocalTvGroups.current
    val keys = remember(items) { items.map(keyOf) }
    TvGroup(group, keys, horizontal = true, default = default)
    val leadKey = groups.lastOf(group)?.takeIf { it in keys } ?: default?.takeIf { it in keys }
    val lead = (if (leadKey != null) keys.indexOf(leadKey) else 0).coerceAtLeast(0)
    val reduced = LocalMotionPrefs.current.reducedMotion
    val at by animateFloatAsState(lead.toFloat(), tween(if (reduced) 0 else 220), label = "tv-lead")

    val push = animateFloatAsState(if (groups.current in keys) 1f else 0f, tween(if (reduced) 0 else 160), label = "tv-lead-push")
    val from = (lead - 2).coerceAtLeast(0)
    val to = (lead + visible + 1).coerceAtMost(items.size - 1)
    Layout(
        content = {
            for (i in from..to) key(keys[i]) {
                val past by animateFloatAsState(if (i < lead) 0f else 1f, tween(if (reduced) 0 else 200), label = "tv-past")
                Box(Modifier.graphicsLayer { alpha = past; translationX = if (i > lead) push.value * (size.width * (com.gugaart.ui.tv.TvFocusSpec.CARD_LIFT - 1f) + com.gugaart.ui.tv.TvKitSpec.PUSH.toPx()) else 0f }) { content(items[i], keys[i], groups.current == keys[i]) }
            }
        },
        modifier = modifier.fillMaxWidth().height(height).testTag("tv-row-$group"),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity)
        val placeables = measurables.map { it.measure(loose) }
        val step = (itemWidth + gap).toPx()
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { n, p -> p.place((start.toPx() + (from + n - at) * step).roundToInt(), 0) }
        }
    }
}


@Composable
fun TvCardFocus(key: String, onClick: () -> Unit, modifier: Modifier = Modifier, label: String? = null, default: Boolean = false, onLongClick: (() -> Unit)? = null, origin: androidx.compose.ui.graphics.TransformOrigin = com.gugaart.ui.tv.TvKitSpec.LEAD_ORIGIN, content: @Composable BoxScope.(focused: Boolean) -> Unit) {
    val groups = LocalTvGroups.current
    TvFocusable(onClick, modifier.tvMember(groups, key), TvFocusKind.Card, key, default, label, onLongClick = onLongClick, origin = origin, content = content)
}


@Composable
fun TvBlockFocus(key: String, onClick: () -> Unit, modifier: Modifier = Modifier, label: String? = null, default: Boolean = false, kind: TvFocusKind = TvFocusKind.Block, onLongClick: (() -> Unit)? = null, content: @Composable BoxScope.(focused: Boolean) -> Unit) {
    val groups = LocalTvGroups.current
    TvFocusable(onClick, modifier.tvMember(groups, key), kind, key, default, label, onLongClick = onLongClick, content = content)
}





@Composable
fun TvActionButton(
    key: String,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: GuguIcon? = null,
    primary: Boolean = false,
    sub: String? = null,
    progress: Float = 0f,
    default: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    slot: (@Composable (focused: Boolean) -> Unit)? = null,
) {
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val focusedNow = groups.current == key
    TvFocusable(
        onClick,
        modifier
            .tvMember(groups, key)
            .then(if (focusedNow) Modifier else Modifier.background(colors.paper.copy(alpha = 0.5f)).border(2.dp, colors.ink.copy(alpha = 0.5f)))
            .drawBehind {
                if (progress > 0f) {
                    val y = size.height + 10.dp.toPx()
                    drawLine(colors.line, Offset(0f, y), Offset(size.width, y), 5.dp.toPx())
                    drawLine(colors.spot, Offset(0f, y), Offset(size.width * progress.coerceIn(0f, 1f), y), 5.dp.toPx())
                }
            },
        TvFocusKind.Block, key, default, text,
        onLongClick = onLongClick,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(Modifier.height(TvDetailSpec.BTN_H).padding(horizontal = TvDetailSpec.BTN_PAD), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TvDetailSpec.BTN_GAP)) {
            if (icon != null) Icon(icon, if (focused) colors.onInk else if (primary) colors.spot else colors.ink, TvDetailSpec.BTN_ICON, filled = icon == GuguIcon.Play)
            BasicText(text, style = buttonText(ink), maxLines = 1)

            if (sub != null) BasicText(sub, Modifier.weight(1f, fill = false), style = buttonNote(if (focused) colors.onInk.copy(alpha = 0.66f) else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            slot?.invoke(focused)
        }
    }
}

@Composable
private fun buttonText(color: Color) = Guga.song(TvDetailSpec.BTN_TEXT, FontWeight.Bold, color, letterSpacing = 0.06.em)

@Composable
private fun buttonNote(color: Color) = Guga.note(TvDetailSpec.BTN_NOTE, color)


data class TvCta(val text: String, val notes: List<String> = emptyList(), val slot: Boolean = false)





@Composable
fun rememberCtaNotes(buttons: List<TvCta?>, room: Dp = TvDetailSpec.CTA_WIDTH): List<String?> {
    val measurer = rememberTextMeasurer()
    val name = buttonText(Color.Unspecified)
    val note = buttonNote(Color.Unspecified)
    val density = LocalDensity.current
    return remember(buttons, room, name, note, density) {
        with(density) {
            val gap = TvDetailSpec.BTN_GAP.roundToPx()
            fun width(text: String, style: TextStyle) = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width
            val shown = buttons.filterNotNull()
            val bare = shown.sumOf { b ->
                2 * TvDetailSpec.BTN_PAD.roundToPx() + TvDetailSpec.BTN_ICON.roundToPx() + gap + width(b.text, name) + if (b.slot) gap + TvDetailSpec.BTN_SLOT.roundToPx() else 0
            } + (shown.size - 1) * TvFocusSpec.BUTTON_GAP.roundToPx()
            val picks = notesThatFit(buttons.map { b -> b?.notes.orEmpty().map { gap + width(it, note) } }, room.roundToPx() - bare)
            buttons.mapIndexed { i, b -> picks[i]?.let { b?.notes?.get(it) } }
        }
    }
}





internal fun notesThatFit(notes: List<List<Int>>, room: Int): List<Int?> {
    var left = room
    val picks = notes.map { w -> w.indices.lastOrNull { w[it] <= left }?.also { left -= w[it] } }.toMutableList()
    for ((i, w) in notes.withIndex()) {
        val short = picks[i] ?: continue
        val best = w.indices.first { w[it] <= left + w[short] }
        left += w[short] - w[best]
        picks[i] = best
    }
    return picks
}


@Composable
fun TvSealSlot(sealed: Boolean, focused: Boolean) {
    com.gugaart.ui.components.SealSlot(sealed, size = TvDetailSpec.BTN_SLOT)
}

@Composable
internal fun chipText(color: Color) = Guga.song(25.sp, FontWeight.SemiBold, color)


@Composable
fun TvChip(key: String, text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, count: String? = null, numeral: Boolean = false, leading: (@Composable () -> Unit)? = null, height: Dp = TvDetailSpec.CHIP_H) {
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val focusedNow = groups.current == key
    TvFocusable(
        onClick,
        modifier.tvMember(groups, key).then(if (focusedNow) Modifier else Modifier.border(1.5.dp, if (selected) colors.spot else colors.faint)),
        TvFocusKind.Block, key, false, text,
    ) { focused ->
        val ink = if (focused) colors.onInk else if (selected) colors.spot else colors.ink
        Row(Modifier.height(height).padding(horizontal = TvDetailSpec.CHIP_PAD), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TvDetailSpec.CHIP_AIR)) {
            leading?.invoke()
            if (selected) Box(Modifier.size(10.dp).background(if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot))
            BasicText(text, style = if (numeral) Guga.numeral(25.sp, ink) else chipText(ink), maxLines = 1)
            if (count != null) BasicText(count, style = Guga.numeral(21.sp, ink.copy(alpha = 0.7f)), maxLines = 1)
        }
    }
}


@Composable
fun TvChipRow(group: String, keys: List<String>, modifier: Modifier = Modifier, default: String? = null, gap: Dp = 14.dp, trailing: (@Composable RowScope.() -> Unit)? = null, chip: @Composable (index: Int, key: String) -> Unit) {
    val groups = LocalTvGroups.current
    TvGroup(group, keys, horizontal = true, default = default)
    val leadKey = groups.lastOf(group)?.takeIf { it in keys } ?: default
    val lead = keys.indexOf(leadKey).coerceAtLeast(0)

    val reduced = LocalMotionPrefs.current.reducedMotion
    var widths = remember(keys) { IntArray(keys.size) }
    val firstShown = (lead - 3).coerceAtLeast(0)
    val at by animateFloatAsState(firstShown.toFloat(), tween(if (reduced) 0 else 220), label = "tv-chips")
    Layout(
        content = {
            for (i in keys.indices) key(keys[i]) { Box { chip(i, keys[i]) } }
            if (trailing != null) Row(verticalAlignment = Alignment.CenterVertically, content = trailing)
        },
        modifier = modifier.fillMaxWidth().height(TvDetailSpec.CHIP_H).testTag("tv-chips-$group"),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity)
        val placeables = measurables.map { it.measure(loose) }
        if (widths.size != keys.size) widths = IntArray(keys.size)
        val g = gap.roundToPx()
        val xs = IntArray(placeables.size)
        var x = 0
        placeables.forEachIndexed { i, p ->
            xs[i] = x
            x += p.width + g
        }
        val i0 = at.toInt().coerceIn(0, (keys.size - 1).coerceAtLeast(0))
        val frac = at - i0
        val shift = if (keys.isEmpty()) 0f else xs[i0] + (xs.getOrElse(i0 + 1) { xs[i0] } - xs[i0]) * frac
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { i, p ->
                val px = TvSpec.LEFT.roundToPx() + xs[i] - shift.roundToInt()

                if (px >= TvSpec.LEFT.roundToPx() - 2) p.place(px, (constraints.maxHeight - p.height) / 2)
            }
        }
    }
}





@Composable
fun TvEpisodeCard(e: Title, key: String, played: Boolean, current: Boolean, subtitle: String?, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier, fallback: String? = null) {
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val focused = groups.current == key
    val no = e.episodeNo
    val name = e.name.ifEmpty { no?.let { "第 $it 集" } ?: "" }

    Column(modifier.width(TvSpec.EPISODE_W).alpha(if (e.unaired) com.gugaart.ui.theme.GugaColors.UNAVAILABLE_ALPHA else 1f).then(if (e.unaired) Modifier.testTag("tv-ep-unaired") else Modifier)) {
        TvCardFocus(key, if (e.unaired) ({}) else onClick, label = name, onLongClick = if (e.unaired) ({}) else onLongClick) {
            Box(Modifier.width(TvSpec.EPISODE_W).height(TvDetailSpec.EP_H).border(1.dp, colors.ink.copy(alpha = 0.16f)).testTag(if (e.art.still == null) "tv-ep-nopic" else "tv-ep-pic")) {

                val img = e.art.still ?: fallback
                if (img != null) {
                    CoverImage(img, Modifier.fillMaxSize(), Framing(0.5f, 0.3f), knownSize = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.unit.IntSize(TvSpec.EPISODE_W.roundToPx(), TvDetailSpec.EP_H.roundToPx()) })
                } else {

                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2A251C), Color(0xFF17140F)))).padding(18.dp)) {
                        BasicText(no?.toString() ?: "—", style = Guga.numeral(92.sp, colors.spot), maxLines = 1)
                        BasicText(name, Modifier.align(Alignment.BottomStart), style = Guga.song(28.sp, FontWeight.Black, lineHeight = 35.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (e.progress > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(6.dp).background(colors.paper.copy(alpha = 0.6f)))
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(e.progress.coerceIn(0f, 1f)).height(6.dp).background(colors.spot))
                }
                if (played) ProofTick(true, Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 10.dp), size = 26.dp, box = false)
            }
        }
        Row(Modifier.padding(top = 14.dp).graphicsLayer { translationX = if (focused) 4.dp.toPx() else 0f; translationY = if (focused) 10.dp.toPx() else 0f }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (no != null) BasicText(no.toString(), style = Guga.numeral(25.sp, colors.spot), maxLines = 1)
            BasicText(name, style = Guga.song(25.sp, FontWeight.Bold, if (focused) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (e.unaired) {
            com.gugaart.ui.components.OutlineTag("未播出", 20.sp, 2.dp, colors.dim, Modifier.padding(top = 8.dp).graphicsLayer { translationX = if (focused) 4.dp.toPx() else 0f; translationY = if (focused) 10.dp.toPx() else 0f })
        } else if (!subtitle.isNullOrEmpty()) {
            BasicText(
                subtitle,
                Modifier.padding(top = 4.dp).graphicsLayer { translationX = if (focused) 4.dp.toPx() else 0f; translationY = if (focused) 10.dp.toPx() else 0f },
                style = Guga.song(22.sp, color = if (current) colors.spot else colors.dim),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}


@Composable
fun TvPersonCard(p: Person, key: String, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = TvSpec.PERSON_W, height: Dp = TvDetailSpec.PERSON_H) {
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val focused = groups.current == key
    Column(modifier.width(width)) {
        TvCardFocus(key, onClick, label = p.name) {
            Box(Modifier.width(width).height(height).border(1.dp, colors.ink.copy(alpha = 0.16f)).testTag(if (p.photo == null) "tv-person-nopic" else "tv-person-pic")) {
                if (p.photo != null) {
                    CoverImage(p.photo, Modifier.fillMaxSize(), Framing(0.5f, 0.2f), knownSize = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.unit.IntSize(width.roundToPx(), height.roundToPx()) }) { TvMonogram(p.name) }
                } else {
                    TvMonogram(p.name)
                }
            }
        }
        BasicText(p.name, Modifier.padding(top = 14.dp), style = Guga.song(23.sp, FontWeight.Bold, if (focused) colors.ink else colors.dim, lineHeight = 30.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        p.role?.let { BasicText("饰 $it", Modifier.padding(top = 4.dp), style = Guga.song(20.sp, color = colors.dim, lineHeight = 26.sp), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun TvMonogram(name: String) {
    val colors = Guga.colors
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2A251C), Color(0xFF17140F)))), contentAlignment = Alignment.Center) {
        BasicText(Rules.monogram(name, person = true), style = Guga.song(64.sp, FontWeight.Black, colors.faint), maxLines = 1)
    }
}


@Composable
fun TvPosterCard(t: Title, key: String, onClick: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = listOfNotNull(t.year?.toString(), t.rating?.let { "★ $it" }).joinToString(" · "), number: String? = null, onLongClick: (() -> Unit)? = null, favorite: Boolean = t.favorite, default: Boolean = false, width: Dp = TvSpec.POSTER) {
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val focused = groups.current == key
    val height = width * 1.5f
    Column(modifier.width(width)) {
        TvCardFocus(key, onClick, label = t.name, default = default, onLongClick = onLongClick) {
            Box(Modifier.width(width).height(height).border(1.dp, colors.ink.copy(alpha = 0.16f))) {
                val plate: @Composable () -> Unit = {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF2A251C), Color(0xFF17140F)))).padding(18.dp), contentAlignment = Alignment.BottomStart) {
                        BasicText(t.name, style = Guga.song(30.sp, FontWeight.Black, lineHeight = 38.sp), maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (t.art.poster != null) CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f), knownSize = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.unit.IntSize(width.roundToPx(), height.roundToPx()) }, placeholder = plate) else plate()
                if (favorite) Seal(Modifier.align(Alignment.TopEnd).padding(10.dp).graphicsLayer { rotationZ = -7f }, size = 46.dp)
                if (t.progress > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(6.dp).background(colors.paper.copy(alpha = 0.6f)))
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(t.progress.coerceIn(0f, 1f)).height(6.dp).background(colors.spot))
                }
            }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (number != null) BasicText(number, style = Guga.numeral(25.sp, colors.spot), maxLines = 1)
            BasicText(t.name, style = Guga.song(25.sp, FontWeight.Bold, if (focused) colors.ink else colors.dim, lineHeight = 32.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!subtitle.isNullOrEmpty()) BasicText(subtitle, Modifier.padding(top = 4.dp), style = Guga.song(22.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
fun TvKick(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style = Guga.song(24.sp, FontWeight.Bold, Guga.colors.spot, letterSpacing = 0.16.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
}


fun tvKickOf(t: Title, kind: String): String =
    listOfNotNull(kind, t.genres.take(3).joinToString(" ").takeIf { it.isNotEmpty() }, t.year?.toString()).joinToString(" · ")


@Composable
fun TvGroupsRoot(groups: TvGroups, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val registry = com.gugugaga.ds.focus.LocalFocusRegistry.current
    val wide = com.gugaart.ui.wide.LocalWideNav.current
    CompositionLocalProvider(LocalTvGroups provides groups) {
        Box(modifier.fillMaxSize().tvGroupKeys(groups, registry, onRail = { wide.openRail(registry.lastFocusedPress) }), content = content)
    }
}


fun tvKindName(kind: Kind): String = when (kind) {
    Kind.Movie -> "电影"
    Kind.Series -> "剧集"
    Kind.Episode -> "单集"
    Kind.BoxSet -> "合集"
    Kind.Person -> "人物"
    else -> "条目"
}

@Suppress("unused")
private val keepSize = Size.Zero
