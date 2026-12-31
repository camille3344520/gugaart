package com.gugaart.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.cast.Cast
import com.gugaart.ui.cast.castPanelFits
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.rememberBlankLogo
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Rules
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.detail.specLine
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.LocalPhoneHost
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.defaultVideoStream
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.pow






internal object PhoneTopBarSpec {

    val EDGE = 12.dp
    val TOP = 8.dp
    val ROW = 48.dp


    val SPILL = 4.dp


    val SECOND_ROW = 52.dp


    val BLEED = 4.dp

    val LOGO = 78.dp
    val LOGO_HEIGHT = 40.dp


    val NAME_MAX = 120.dp


    val SEAT_WORDS_FROM = 780.dp
}


internal fun phoneTopBarBottom(portrait: Boolean, topInset: Dp): Dp =
    PhoneTopBarSpec.TOP + PhoneTopBarSpec.ROW + if (portrait) topInset + PhoneTopBarSpec.SECOND_ROW else 0.dp





internal class EdgeFade(private val deep: Float, private val middle: Float, private val soft: Float, private val skew: Float, val end: Float) {
    private fun s(out: Float): Float = (1f + exp((out - middle) / soft)).pow(-skew)


    fun alpha(out: Float): Float = deep * (s(out) - s(end)).coerceAtLeast(0f)


    fun stops(inside: Float): List<Pair<Float, Float>> {
        val length = inside + end
        val n = ceil(length / STEP).toInt()
        return List(n + 1) { i -> (i.toFloat() / n).let { it to alpha(it * length - inside) } }
    }

    private companion object {
        const val STEP = 4f
    }
}





internal object PhoneScrim {

    val TOP = EdgeFade(deep = 0.72f, middle = 3.2f, soft = 7f, skew = 0.8f, end = 44f)





    val FOOT = EdgeFade(deep = 0.866f, middle = -1.5f, soft = 15.3f, skew = 1.76f, end = 44f)
}


@Composable
internal fun PhoneEdgeScrim(bar: Dp, strip: Dp, modifier: Modifier, ink: () -> Float = { 1f }) {
    val paper = Guga.colors.paper
    val top = remember(bar, paper) { PhoneScrim.TOP.stops(bar.value).map { (at, alpha) -> at to paper.copy(alpha = alpha) }.toTypedArray() }
    val foot = remember(strip, paper) { PhoneScrim.FOOT.stops(strip.value).map { (at, alpha) -> 1f - at to paper.copy(alpha = alpha) }.reversed().toTypedArray() }
    Canvas(modifier) {
        val down = bar.toPx() + PhoneScrim.TOP.end.dp.toPx()
        val a = ink()
        drawRect(Brush.verticalGradient(*top, startY = 0f, endY = down), size = Size(size.width, down), alpha = a)
        val up = strip.toPx() + PhoneScrim.FOOT.end.dp.toPx()
        drawRect(Brush.verticalGradient(*foot, startY = size.height - up, endY = size.height), Offset(0f, size.height - up), Size(size.width, up), alpha = a)
    }
}







@Composable
internal fun BoxScope.PhoneTopBar(
    play: PlaySession,
    snap: PlayerSnapshot,
    art: Art,
    speed: State<String?>,
    positionMs: () -> Double,
    inset: Boolean,
    portrait: Boolean,
    topInset: Dp,
    side: Dp,
    casting: Boolean,
    inPip: Boolean,
    onCast: () -> Unit,
    onLock: () -> Unit,
    onUse: () -> Unit,
) {
    val edge = PhoneTopBarSpec.EDGE + if (inset) 0.dp else side
    val top = PhoneTopBarSpec.TOP + if (inset) 0.dp else topInset
    val airPlay = LocalPhoneHost.current.airPlay
    val seated = !inset && !casting
    val paused = snap.paused && snap.phase == PlayPhase.Ready && !inPip
    val words = airPlay == null && LocalWindowDp.current.width - side * 2 >= PhoneTopBarSpec.SEAT_WORDS_FROM
    Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = edge, top = top, end = edge).height(PhoneTopBarSpec.ROW), verticalAlignment = Alignment.CenterVertically) {
        BoxButton(GuguIcon.ChevronLeft, "返回", play.exit, onImage = true)
        if (inset || portrait) Spacer(Modifier.weight(1f)) else TitleBlock(play, snap, art, speed, casting, Modifier.weight(1f).padding(start = 8.dp, end = 12.dp))
        Buttons(play, snap, airPlay, { if (seated && !portrait) PauseSeat(paused, positionMs, compact = !words) }, portrait, casting, onCast, onLock, onUse)
    }
    if (portrait && !inset) {
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth().padding(start = edge + PhoneTopBarSpec.BLEED, top = top + PhoneTopBarSpec.SECOND_ROW, end = edge).height(PhoneTopBarSpec.ROW),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TitleBlock(play, snap, art, speed, casting, Modifier.weight(1f).padding(end = 8.dp))
            if (seated) PauseSeat(paused, positionMs, compact = true)
        }
    }
}


@Composable
private fun Buttons(
    play: PlaySession,
    snap: PlayerSnapshot,
    airPlay: (() -> Unit)?,
    seat: @Composable () -> Unit,
    portrait: Boolean,
    casting: Boolean,
    onCast: () -> Unit,
    onLock: () -> Unit,
    onUse: () -> Unit,
) {
    val controller = play.controller
    Row(verticalAlignment = Alignment.CenterVertically) {

        if (airPlay != null) BoxButton(GuguIcon.Airplay, "AirPlay", airPlay, share().testTag("player-airplay"), onImage = true)
        seat()

        if (Cast.host != null && castPanelFits(snap.itemId)) BoxButton(GuguIcon.Tv, "投屏", onCast, share(), onImage = true, selected = Cast.active != null)
        BoxButton(GuguIcon.Heart, if (snap.favorite == true) "取消收藏" else "收藏", { controller.toggleFavorite() }, share(), onImage = true, selected = snap.favorite == true)

        play.platform.pictureInPicture?.takeIf { LocalPhoneHost.current.pipInPage && !casting }?.let { pip -> PipBoxButton(pip.active, share()) { pip.toggle(); onUse() } }

        if (!portrait) rememberPictureShot(play)?.let { shot -> BoxButton(GuguIcon.Camera, PictureShot.WORD, { shot(); onUse() }, share().testTag("player-shot"), onImage = true) }

        if (play.platform.canRotate) BoxButton(GuguIcon.RotateCw, if (portrait) "横屏" else "竖屏", { play.platform.rotate(); onUse() }, share().testTag("player-rotate"), onImage = true)
        BoxButton(GuguIcon.Lock, "锁屏", onLock, share(), onImage = true)
    }
}


private fun RowScope.share(): Modifier = Modifier.weight(1f, fill = false)


private fun Modifier.spill(): Modifier = layout { text, c ->
    val p = text.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val h = p.height.coerceAtMost(c.maxHeight)
    layout(p.width, h) { p.place(0, ((h - p.height) / 2).coerceAtLeast(-PhoneTopBarSpec.SPILL.roundToPx())) }
}


@Composable
private fun TitleBlock(play: PlaySession, snap: PlayerSnapshot, art: Art, speed: State<String?>, casting: Boolean, modifier: Modifier) {
    val textOnly = LocalPreset.current.textTitles
    val series = snap.item?.seriesName
    val hasLogo = art.logo != null && !textOnly && !rememberBlankLogo(art.logo)

    val first = series ?: snap.title.takeIf { hasLogo }
    Row(modifier.spill(), verticalAlignment = Alignment.CenterVertically) {
        if (first != null) TitleLogo(first, art.logo, if (hasLogo) PhoneTopBarSpec.LOGO else seriesNameWidth(first), PhoneTopBarSpec.LOGO_HEIGHT, textOnly = textOnly, baseSize = NAME_SP.sp)
        Column(Modifier.weight(1f, fill = false).padding(start = if (first != null) 14.dp else 0.dp)) {
            BasicText(
                listOfNotNull(episodeHeadline(snap.item?.indexNumber, snap.item?.name ?: snap.title), play.queueLine?.label(snap.itemId)).joinToString("　"),
                Modifier.testTag("player-title"),
                style = Guga.song(15.sp, FontWeight.Bold, letterSpacing = 0.06.em),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!casting) Facts(play, snap, speed)
        }
    }
}





@Composable
private fun Facts(play: PlaySession, snap: PlayerSnapshot, speed: State<String?>) {
    val source = snap.resolved?.mediaSource
    val picture = remember(source) { phoneSpecLine(source) }

    val local = snap.resolved?.url?.startsWith("file:") == true
    val sleep = rememberSleepLeft(play, snap)?.let(::sleepBadgeText)
    val colors = Guga.colors

    val style = Guga.note(10.5.sp, colors.ink.copy(alpha = PlayerSpec.SOFT_INK))
    val measurer = rememberTextMeasurer()
    fun width(text: String) = measurer.measure(text, style, softWrap = false, maxLines = 1).size.width
    val gap = 10.dp
    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    BoxWithConstraints(Modifier.padding(top = 2.dp)) {
        val room = constraints.maxWidth - if (sleep == null) 0 else width(sleep) + gapPx
        val (left, right) = phoneFacts(picture, if (local) null else speed.value) { width(it) <= room }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (left != null || right != null) BasicText(
                buildAnnotatedString {
                    left?.let { append(it) }
                    if (left != null && right != null) append(" · ")
                    right?.let { withStyle(SpanStyle(color = colors.ink)) { append(it) } }
                },
                Modifier.testTag("player-spec"), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )

            sleep?.let { BasicText(it, Modifier.weight(1f, fill = false).padding(start = gap).testTag("player-sleep"), style = style.copy(color = colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}





internal fun phoneFacts(picture: String?, speed: String?, fits: (String) -> Boolean): Pair<String?, String?> {
    val said = speed?.let(::phoneSpeedText)
    val number = said?.substringAfterLast(" · ")
    return listOf(picture to said, picture to number, picture?.substringBefore(' ') to number).firstOrNull { (p, s) ->
        val steady = if (s == null || number == null || number.length > SPEED_SAMPLE.length) s else s.removeSuffix(number) + SPEED_SAMPLE
        fits(listOfNotNull(p, steady).joinToString(" · "))
    } ?: (null to number)
}

private const val SPEED_SAMPLE = "88.8 MB/s"





fun phoneSpecLine(source: MediaSourceInfo?): String? {
    val size = specLine(source)?.substringBefore(" · ") ?: return null
    val kind = hdrKind(defaultVideoStream(source?.mediaStreams.orEmpty()))
    return if (kind == null) size else "$size ${if (kind == "Dolby Vision") "杜比视界" else kind}"
}


fun phoneSpeedText(label: String): String = label.replace(NODE, "")

private val NODE = Regex("节点 \\S+ · ")

private const val NAME_SP = 20


internal fun seriesNameWidth(name: String): Dp =
    (Rules.titleUnits(name) * NAME_SP * Rules.TITLE_SCALE[Rules.titleTier(name)] * 1.08f + 2f).dp.coerceIn(24.dp, PhoneTopBarSpec.NAME_MAX)






@Composable
fun PauseSeat(paused: Boolean, positionMs: () -> Double, compact: Boolean = false) {
    if (!paused) {
        Spacer((if (compact) Modifier.size(PhoneTopBarSpec.ROW) else Modifier.size(1.dp)).testTag("pause-seat-empty"))
        return
    }
    val colors = Guga.colors
    val mascot = LocalGugaPrefs.current.showMascot
    if (compact) {
        Box(Modifier.size(PhoneTopBarSpec.ROW), contentAlignment = Alignment.Center) {
            Box(Modifier.size(40.dp).background(colors.inkWell).testTag("pause-seat"), contentAlignment = Alignment.Center) {
                if (mascot) Byline(34.dp, live = false) else BasicText("暂停", style = Guga.song(12.sp, color = colors.ink), maxLines = 1)
            }
        }
        return
    }
    Row(Modifier.padding(end = 6.dp).height(40.dp).background(colors.inkWell).padding(horizontal = 8.dp).testTag("pause-seat"), verticalAlignment = Alignment.CenterVertically) {
        if (mascot) Byline(34.dp, Modifier.padding(end = 8.dp), live = false)
        BasicText("暂停 · ${Rules.clock(positionMs().toLong())}", style = Guga.song(12.sp, color = colors.ink), maxLines = 1)
    }
}


@Composable
private fun PipBoxButton(active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(modifier.size(48.dp).pressable(press, label = if (active) "退出画中画" else "画中画", onClick = onClick).testTag("player-pip"), contentAlignment = Alignment.Center) {
        Box(Modifier.pressGraphics(press).size(40.dp).background(colors.inkWell).border(1.dp, colors.ink.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
            com.gugaart.ui.desktop.PipGlyph(if (active) colors.seal else colors.ink, 20.dp)
        }
    }
}
