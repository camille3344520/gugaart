package com.gugaart.ui.desktop.detail

import androidx.compose.foundation.layout.size
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import com.gugaart.ui.desktop.DeskSection
import com.gugaart.ui.desktop.SectionNote
import com.gugaart.ui.desktop.deskFocusRing
import com.gugaart.ui.components.ScrollArrows
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.gugaart.ui.desktop.isContextPress
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.BleedSource
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.VerticalCaption
import com.gugaart.ui.components.bleedSourceOf
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.hatch
import com.gugaart.ui.components.rememberCrossfade
import com.gugaart.ui.wide.FrostStand
import com.gugaart.ui.wide.drawStanding
import com.gugaart.ui.wide.rememberPosterRim
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.desktop.DesktopContextMenu
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.data.rememberImage
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.wide.CoverSlot
import com.gugaart.ui.wide.CoverStays
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.WhileOnTop
import com.gugaart.ui.wide.landsHere
import com.gugaart.ui.wide.rightPageSize
import androidx.compose.runtime.SideEffect




object DetailSpec {

    const val SERIES_HERO = 0.72f
    const val MOVIE_HERO = 0.66f
    const val HERO_MIN = 44f

    const val LOGO_W = 44f
    const val LOGO_H = 13f
    const val LOGO_MAX = 0.42f

    const val STAND_TOP = 12f
    const val STAND_RIGHT = 16f

    const val RATE = 8.4f

    const val WIDE = 2200f
    const val NARROW = 1280f

    const val EP_MIN = 27f
    const val EP_ROW_MIN = 38f

    const val FOLD = 330
    const val SHORT = 60

    const val CTA = 5.6f

    const val SECTION = 5.6f

    val FRAMING: Map<String, Framing> = mapOf("44983" to Framing(0.5f, 0.18f, shiftDown = 0.06f))

    const val ANCHOR = 5f

    const val POSTER_LIFT = 26f
}

enum class DWidth { Sm, Md, Xl }

@Composable
@ReadOnlyComposable
fun dWidth(): DWidth {
    val w = LocalWindowDp.current.width.value
    return if (w >= DetailSpec.WIDE) DWidth.Xl else if (w <= DetailSpec.NARROW) DWidth.Sm else DWidth.Md
}


@Composable
@ReadOnlyComposable
fun rsp(x: Float): TextUnit = (Guga.dimens.rem.value * x).sp


fun autoColumns(available: Float, min: Float, gap: Float): Int = ((available + gap) / (min + gap)).toInt().coerceAtLeast(1)



@Composable
fun rememberHover(): MutableState<Boolean> = remember { mutableStateOf(false) }


fun Modifier.hover(state: MutableState<Boolean>): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Enter) state.value = true
            if (e.type == PointerEventType.Exit) state.value = false
        }
    }
}


fun Modifier.contextClick(title: Title?): Modifier = if (title == null) this else composed {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val ctrlCtx by rememberUpdatedState(com.gugaart.ui.desktop.ctrlClickIsContext())
    onGloballyPositioned { origin = it.positionInWindow() }.pointerInput(title.id) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.isContextPress(ctrlCtx)) {
                    DesktopContextMenu.open(title, origin + e.changes.first().position)
                    e.changes.forEach { it.consume() }
                }
            }
        }
    }
}





object DesktopItemActions {

    @Composable
    fun Offer(favorite: (() -> Unit)?, played: (() -> Unit)?, play: (() -> Unit)?, previousSeason: (() -> Unit)? = null, nextSeason: (() -> Unit)? = null) {
        val on = LocalOnTop.current
        SideEffect {
            if (on) {
                this.favorite = favorite
                this.played = played
                this.previousSeason = previousSeason
                this.nextSeason = nextSeason
                this.play = play
            }
        }

        WhileOnTop { onDispose { clear() } }
    }

    var favorite: (() -> Unit)? = null
    var played: (() -> Unit)? = null
    var previousSeason: (() -> Unit)? = null
    var nextSeason: (() -> Unit)? = null
    var play: (() -> Unit)? = null

    fun clear() {
        favorite = null
        played = null
        previousSeason = null
        nextSeason = null
        play = null
    }


    fun handle(key: Key): Boolean {
        val action = when (key) {
            Key.V -> favorite
            Key.W -> played
            Key.LeftBracket -> previousSeason
            Key.RightBracket -> nextSeason
            Key.Enter, Key.NumPadEnter -> play
            else -> null
        } ?: return false
        action()
        return true
    }
}




@Composable
fun DSec(title: String, modifier: Modifier = Modifier, trailing: String? = null) = DeskSection(title, modifier) { if (trailing != null) SectionNote(trailing) }


@Composable
fun DFacts(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.testTag("d-facts")) {
        Rule(strong = true)
        content()
    }
}

@Composable
fun DFact(label: String, content: @Composable () -> Unit) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().padding(vertical = Guga.rem(1.15f))) {
        BasicText(label, Modifier.width(Guga.rem(8f)), style = Guga.song(rsp(1.4f), color = colors.dim), maxLines = 1)
        Box(Modifier.weight(1f)) { content() }
    }
    Rule()
}

@Composable
fun DFact(label: String, value: String?) {
    if (value.isNullOrEmpty()) return
    DFact(label) { BasicText(value, style = Guga.song(rsp(1.4f), FontWeight.Bold, lineHeight = rsp(2.1f)), maxLines = 3, overflow = TextOverflow.Ellipsis) }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DPeople(label: String, people: List<Person>, onOpen: (Person) -> Unit) {
    if (people.isEmpty()) return
    DFact(label) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.4f))) {
            for (p in people) {
                val hover = rememberHover()
                val press = rememberPressState()
                BasicText(
                    p.name,
                    Modifier.hover(hover).deskFocusRing(press).pressable(press, label = p.name, onClick = { onOpen(p) }).testTag("d-person-link"),
                    style = Guga.song(rsp(1.4f), FontWeight.Bold, if (hover.value) Guga.colors.spot else Guga.colors.ink, lineHeight = rsp(2.1f)),
                    maxLines = 1,
                )
            }
        }
    }
}





@Composable
fun DButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: String? = null, progress: Float? = null, icon: GuguIcon? = GuguIcon.Play, small: Boolean = false, line: Boolean = false, tag: String = "d-button") {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val scale by animateFloatAsState(if (hover.value) 1.03f else 1f, label = "btn-hover")
    val ink = if (line) colors.ink else colors.onInk
    val bar = Guga.rem(0.3f)
    val gap = Guga.rem(0.2f)
    Row(
        modifier
            .hover(hover)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .pressGraphics(press)
            .height(Guga.rem(if (small) 3.8f else DetailSpec.CTA))
            .drawWithContent {
                drawContent()
                if (progress != null) {
                    val y = size.height + gap.toPx() + bar.toPx() / 2
                    drawLine(colors.line, Offset(0f, y), Offset(size.width, y), bar.toPx())
                    if (progress > 0f) drawLine(colors.spot, Offset(0f, y), Offset(size.width * progress.coerceIn(0f, 1f), y), bar.toPx())
                }
            }
            .then(if (line) Modifier.border(1.dp, colors.faint) else Modifier.background(colors.ink))
            .deskFocusRing(press).pressable(press, label = text, onClick = onClick)
            .padding(start = Guga.rem(if (small) 1.5f else 2.4f), end = Guga.rem(if (small) 1.8f else 2.8f))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, ink, Guga.rem(if (small) 1.5f else 1.7f), filled = icon == GuguIcon.Play)
            Spacer(Modifier.width(Guga.rem(1f)))
        }
        BasicText(text, Modifier.weight(1f, fill = false), style = Guga.song(rsp(if (small) 1.4f else 1.7f), FontWeight.Bold, ink, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) BasicText(trailing, Modifier.padding(start = Guga.rem(1.4f)), style = Guga.note(rsp(1.25f), ink.copy(alpha = 0.7f)), maxLines = 1)
    }
}


@Composable
fun DAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tag: String = "d-action", leading: (@Composable () -> Unit)? = null) {
    val press = rememberPressState()
    val hover = rememberHover()
    Row(modifier.hover(hover).pressGraphics(press).deskFocusRing(press).pressable(press, label = label, onClick = onClick).testTag(tag), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f))) {
        leading?.invoke()
        BasicText(label, style = Guga.song(rsp(1.4f), FontWeight.SemiBold, if (hover.value) Guga.colors.spot else Guga.colors.ink), maxLines = 1)
    }
}


@Composable
fun DKbd(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier.border(1.dp, Guga.colors.line).padding(horizontal = Guga.rem(0.6f), vertical = Guga.rem(0.1f)), style = Guga.note(rsp(1.1f), Guga.colors.dim, letterSpacing = 0.04.em), maxLines = 1)
}


@Composable
fun DBox(onClick: (() -> Unit)?, modifier: Modifier = Modifier, open: Boolean = false, label: String = "", tag: String = "d-box", content: @Composable RowScope.() -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        modifier
            .height(Guga.rem(3.6f))
            .border(1.dp, if (open) colors.ink else colors.faint)
            .then(if (onClick != null) Modifier.deskFocusRing(press).pressable(press, label = label, onClick = onClick) else Modifier)
            .padding(start = Guga.rem(1.4f), end = Guga.rem(1.2f))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f)),
        content = content,
    )
}


@Composable
fun DSlip(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.background(SLIP).border(1.dp, Guga.colors.ink).padding(vertical = Guga.rem(0.6f)), content = content)
}

private val SLIP = Color(0xFF1B1814)





@Composable
fun DSlipRow(text: String, sub: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null, tags: (@Composable (onInk: Boolean) -> Unit)? = null, lead: (@Composable (onInk: Boolean) -> Unit)? = null) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val on = selected || hover.value
    val ink = if (on) colors.onInk else colors.ink
    Row(
        modifier.fillMaxWidth().hover(hover).then(if (on) Modifier.background(colors.ink) else Modifier).deskFocusRing(press).pressable(press, label = text, onClick = onClick).padding(horizontal = Guga.rem(1.6f), vertical = Guga.rem(0.8f)).testTag(if (selected) "d-slip-row-on" else "d-slip-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (tags == null && lead == null) BasicText(text, style = Guga.song(rsp(1.4f), FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                lead?.invoke(on)
                BasicText(text, Modifier.weight(1f, fill = false), style = Guga.song(rsp(1.4f), FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                tags?.invoke(on)
            }
            if (!note.isNullOrEmpty()) BasicText(note, style = Guga.song(rsp(1.2f), color = ink.copy(alpha = 0.6f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (sub != null) BasicText(sub, Modifier.padding(start = Guga.rem(2f)), style = Guga.song(rsp(1.2f), color = ink.copy(alpha = 0.6f)), maxLines = 1)
        if (selected) BasicText("✓", Modifier.padding(start = Guga.rem(1.2f)), style = Guga.numeral(rsp(1.4f), ink), maxLines = 1)
    }
}


@Composable
fun DRow(lead: String, title: String, sub: String?, onClick: () -> Unit, modifier: Modifier = Modifier, leadWidth: Float = 4.6f, context: Title? = null, current: Boolean = false, tag: String = "d-row", middle: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Column(modifier) {
        Row(Modifier.fillMaxWidth().hover(hover).contextClick(context).deskFocusRing(press).pressable(press, label = title, onClick = onClick).padding(vertical = Guga.rem(1.4f)).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
            BasicText(lead, Modifier.width(Guga.rem(leadWidth)), style = Guga.numeral(rsp(if (lead.length > 3) 2f else 2.6f), colors.faint), maxLines = 1, softWrap = false)
            Spacer(Modifier.width(Guga.rem(1.6f)))
            if (middle != null) {
                middle()
                Spacer(Modifier.width(Guga.rem(1.6f)))
            }
            Column(Modifier.weight(1f)) {
                BasicText(title, style = Guga.song(rsp(1.65f), FontWeight.Bold, if (hover.value || current) colors.spot else colors.ink, lineHeight = rsp(2.3f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!sub.isNullOrEmpty()) BasicText(sub, Modifier.padding(top = Guga.rem(0.3f)), style = Guga.note(rsp(1.25f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) {
                Spacer(Modifier.width(Guga.rem(1.6f)))
                trailing()
            }
        }
        Rule()
    }
}


@Composable
fun DMiniPoster(t: Title, width: Float = 5.4f) {
    Box(Modifier.width(Guga.rem(width)).aspectRatio(2f / 3f).border(1.dp, Guga.colors.line)) {
        CoverSlot(remember(t) { IssueCover(t.id, t) }, null, Modifier.matchParentSize()) { CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize(), textSize = rsp(1.6f)) } }
    }
}


@Composable
fun DEnd(text: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Column(modifier.padding(top = Guga.rem(7f))) {
        Rule(strong = true)
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(2.4f)), verticalAlignment = Alignment.CenterVertically) {
            BasicText("— 完 —", style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
            Spacer(Modifier.weight(1f))
            BasicText(text, style = Guga.note(rsp(1.2f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}




@Composable
fun DCastRow(people: List<Person>, onOpen: (Person) -> Unit, modifier: Modifier = Modifier) {
    if (people.isEmpty()) return
    val colors = Guga.colors
    val w = LocalWindowDp.current.width
    val m = Guga.dimens.margin
    val gut = Guga.dimens.gutter
    val n = when (dWidth()) {
        DWidth.Sm -> 6
        DWidth.Md -> 7
        DWidth.Xl -> 11
    }
    val card = (w - m * 2 - gut * (n + 1)) / (n + 2)


    val scroll = rememberScrollState()
    val page = with(androidx.compose.ui.platform.LocalDensity.current) { (w - m * 2 - card).toPx() }
    Box(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = m).testTag("d-cast"), horizontalArrangement = Arrangement.spacedBy(gut)) {
            for (p in people) {
                val hover = rememberHover()
                val press = rememberPressState()
                Column(Modifier.width(card).hover(hover).deskFocusRing(press).pressable(press, label = p.name, onClick = { onOpen(p) }).testTag("d-cast-card")) {
                    Box(Modifier.pressGraphics(press).fillMaxWidth().aspectRatio(3f / 4f).border(1.dp, colors.line)) {

                        CoverSlot(remember(p.id) { IssueCover(p.id) }, press, Modifier.matchParentSize()) { CoverImage(p.photo, Modifier.fillMaxSize(), Framing(0.5f, 0.2f)) { HatchPlate(Rules.monogram(p.name, person = true), Modifier.fillMaxSize(), textSize = rsp(4f)) } }
                    }
                    BasicText(p.name, Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(1.45f), FontWeight.Bold, if (hover.value) colors.spot else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(castRole(p), Modifier.padding(top = Guga.rem(0.2f)), style = Guga.note(rsp(1.2f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        ScrollArrows(scroll, page, top = card * (4f / 3f) / 2 - Guga.rem(2.4f), inset = m / 2, size = Guga.rem(4.8f), tag = "d-cast")
    }
}


fun castRole(p: Person): String = when (p.type) {
    null, "Actor", "GuestStar" -> p.role?.let { "饰 $it" } ?: if (p.type == "GuestStar") "客串" else "演员"
    "Director" -> "导演"
    "Writer" -> "编剧"
    "Producer" -> "制片"
    else -> p.type
}










@Composable
fun DHero(
    title: Title,
    fraction: Float,
    caption: String?,
    kicker: String,
    ratingNote: String?,
    modifier: Modifier = Modifier,
    startPad: Dp = 0.dp,
    nameOverride: String? = null,
    under: (@Composable () -> Unit)? = null,

    lands: Boolean = false,
) {
    val colors = Guga.colors
    val win = LocalWindowDp.current
    val m = Guga.dimens.margin
    val height = maxOf(win.height * fraction, Guga.rem(DetailSpec.HERO_MIN))
    val source = bleedSourceOf(title.art)
    val bmp = rememberImage(title.art.backdrop ?: title.art.poster, keepPrevious = true)
    val cf = rememberCrossfade(bmp, clearOnNull = true)
    val stands = source == BleedSource.PosterBlur
    val rim = rememberPosterRim(cf.current.takeIf { stands }, colors.paper)
    val over = DetailSpec.FRAMING[title.id] ?: Framing.of(title.id)

    val framing = if (over === Framing.DEFAULT) Framing(0.5f, 0.18f) else over.copy(shiftDown = 0f)

    val shift = if (over.shiftDown > 0f) Guga.rem(11.6f) else 0.dp
    val top1 = Guga.rem(6f)
    val top2 = Guga.rem(13f)

    val spot = with(LocalDensity.current) {
        val right = (win.width - m - Guga.rem(DetailSpec.STAND_RIGHT)).toPx()
        val box = Rect(right - height.toPx(), Guga.rem(DetailSpec.STAND_TOP).toPx(), right, height.toPx())
        FrostStand.frame(rim?.part?.width ?: 1000, rim?.part?.height ?: 1500, box)
    }
    val spotDp = with(LocalDensity.current) { Modifier.offset { IntOffset(spot.left.roundToInt(), spot.top.roundToInt()) }.size(spot.width.toDp(), spot.height.toDp()) }
    Box(modifier.fillMaxWidth().height(height).clipToBounds().testTag("d-hero-${source.name.lowercase()}")) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(colors.paper)
            val sh = shift.toPx()
            val img = cf.current
            if (stands) {
                if (img != null && rim != null) drawStanding(img, rim, spot, cf.alpha)
                return@Canvas
            }
            if (img == null) hatch(colors.line.copy(alpha = 0.08f), 9.dp.toPx(), 1.dp.toPx())
            else inset(0f, sh, 0f, 0f) {

                cf.previous?.let { drawCover(it, framing, 1f, quality = FilterQuality.Medium) }
                drawCover(img, framing, cf.alpha, quality = FilterQuality.Medium)
            }
            val p = colors.paper
            val h = size.height
            drawRect(
                Brush.verticalGradient(
                    0f to p.copy(alpha = 0.78f),
                    (top1.toPx() / h).coerceIn(0.01f, 0.2f) to p.copy(alpha = 0.5f),
                    (top2.toPx() / h).coerceIn(0.02f, 0.39f) to p.copy(alpha = 0.16f),
                    0.4f to Color.Transparent,
                    0.72f to p.copy(alpha = 0.55f),
                    1f to p,
                ),
            )
            drawRect(Brush.horizontalGradient(0f to p.copy(alpha = 0.5f), 0.55f to Color.Transparent, 1f to Color.Transparent))
        }
        if (lands) Box((if (stands) spotDp else Modifier.align(Alignment.TopEnd).rightPageSize()).landsHere()) { CoverStays(stay = if (stands) rim == null else bmp == null, Modifier.fillMaxSize()) }
        if (stands && rim != null) Box(spotDp.testTag("d-hero-poster"))
        if (caption != null) {
            val text = if (source == BleedSource.PosterBlur) "海报" else caption
            if (over.captionDown > 0f) VerticalCaption(text, Modifier.align(Alignment.BottomEnd).padding(end = m - Guga.rem(2.6f).coerceAtMost(m), bottom = height * 0.22f))
            else VerticalCaption(text, Modifier.align(Alignment.TopEnd).padding(end = m - Guga.rem(2.6f).coerceAtMost(m), top = Guga.rem(13.2f)))
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = m + startPad, end = m, bottom = Guga.rem(1f)), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(end = if (stands) with(LocalDensity.current) { spot.width.toDp() } + Guga.rem(DetailSpec.STAND_RIGHT) - Guga.rem(8f) else 0.dp)) {
                BasicText(
                    kicker,


                    Modifier.offset(x = -Guga.rem(0.8f)).background(colors.paper.copy(alpha = 0.9f)).padding(horizontal = Guga.rem(0.8f), vertical = Guga.rem(0.3f)).testTag("d-kicker"),
                    style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val name = nameOverride ?: title.name

                TitleLogo(
                    name,
                    title.art.logo.takeIf { nameOverride == null },
                    width = minOf(Guga.rem(DetailSpec.LOGO_W), win.width * DetailSpec.LOGO_MAX) * (if (title.art.logo == null || nameOverride != null) 1.7f else 1f),
                    height = Guga.rem(DetailSpec.LOGO_H),
                    modifier = Modifier.padding(top = Guga.rem(1.4f), bottom = Guga.rem(1.6f)),
                    alignX = 0f,
                    baseSize = rsp(if (name.length > 9) 4.6f else 5.6f),
                    textOnly = LocalPreset.current.textTitles,
                )
                under?.invoke()
            }
            Spacer(Modifier.width(Guga.rem(4f)))
            Column(horizontalAlignment = Alignment.End) {
                if (title.rating != null) BasicText(title.rating, Modifier.testTag("d-rating"), style = Guga.numeral(rsp(DetailSpec.RATE)).copy(lineHeight = rsp(DetailSpec.RATE * 0.9f)), maxLines = 1)
                if (ratingNote != null) BasicText(ratingNote, Modifier.padding(top = Guga.rem(0.4f)), style = Guga.song(rsp(1.4f), color = colors.dim, letterSpacing = 0.06.em), maxLines = 1)
                title.critic?.let { BasicText("影评人 $it", Modifier.padding(top = Guga.rem(0.4f)).testTag("d-critic"), style = Guga.song(rsp(1.4f), color = colors.dim, letterSpacing = 0.06.em), maxLines = 1) }
            }
        }
    }
}


fun ratingNote(t: Title): String = listOfNotNull(if (t.rating != null) "评分" else "暂无评分", t.officialRating).joinToString(" · ")


fun cnDate(iso: String?): String? {
    val d = iso?.take(10) ?: return null
    val m = Regex("""(\d{4})-(\d{2})-(\d{2})""").matchEntire(d) ?: return null
    val (y, mo, da) = m.destructured
    return "$y 年 ${mo.toInt()} 月 ${da.toInt()} 日"
}


@Composable
fun <T> DGrid(items: List<T>, columns: Int, modifier: Modifier = Modifier, gapX: Dp = Guga.dimens.gutter, gapY: Dp = 0.dp, cell: @Composable BoxScope.(T) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gapY)) {
        for (row in items.chunked(columns.coerceAtLeast(1))) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gapX)) {
                for (it in row) Box(Modifier.weight(1f)) { cell(it) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}


fun Modifier.readable(max: Dp): Modifier = widthIn(max = max)


@Composable
fun DStills(stills: List<com.gugugaga.app.model.Still>) {
    val w = LocalWindowDp.current.width
    val m = Guga.dimens.margin
    val card = (w - m * 2) / 4.5f
    com.gugaart.ui.screens.detail.StillsBand(
        stills,
        { com.gugaart.ui.screens.detail.StillsOverlay.open(stills, it) },
        Modifier.padding(top = Guga.rem(1.6f)),
        cardWidth = card,
        margin = m,
        header = false,
        arrows = true,
    )
}


@Composable
fun DExtras(extras: List<com.gugaart.ui.screens.detail.Extra>) {
    val graph = com.gugugaga.app.ui.LocalGraph.current
    val w = LocalWindowDp.current.width
    val m = Guga.dimens.margin
    com.gugaart.ui.screens.detail.ExtrasBand(extras, { graph.play(it.id) }, Modifier.padding(top = Guga.rem(1.6f)), cardWidth = (w - m * 2) / 4.5f, margin = m, header = false)
}
