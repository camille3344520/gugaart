package com.gugaart.ui.tvbox

import com.gugaart.tvbox.TvVod
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.MASTHEAD_TRACKING_EM
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.progressLine
import com.gugaart.ui.idle.LocalPageShown
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.presswork.unfoldIn
import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp


internal object TvBoxPhoneSpec {

    const val WALL_COLUMNS = 3
    val WALL_GAP = 16.dp
    val WALL_ROW_GAP = 22.dp


    val BAR = 48.dp


    val LOGO_W = 280.dp
    val LOGO_H = 92.dp


    const val SITE_COLUMNS = 4
    val CELL = 48.dp
    val CELL_GAP = 8.dp


    const val SITES_FLAT = 16


    const val SITES_RECENT = 8


    val FILTER_NAME = 58.dp


    val RECENT_POSTER = 60.dp
    val RECENT_HEIGHT = 90.dp
    val RECENT_CARD = 250.dp
    val RECENT_GAP = 20.dp


    val BUTTON = 52.dp
    val LINE = 48.dp


    val HERO_BARE = 260.dp
    const val EPISODE_COLUMNS = 6
    const val NAMED_COLUMNS = 2


    val TAB_ROOM = 140.dp
}


internal val TvVod.opensDetail: Boolean get() = !isAction && !isFolder && !id.startsWith("msearch:")


@Composable
internal fun PhoneMasthead(title: String, date: String, modifier: Modifier = Modifier) {
    val base = Guga.type.masthead
    val styles = TITLE_FITS.map { (scale, tracking) -> Guga.song(base * scale, FontWeight.Black, letterSpacing = tracking.em) }
    val measurer = rememberTextMeasurer()
    val room = with(LocalDensity.current) { (LocalWindowDp.current.width - Guga.dimens.margin * 2 - MASTHEAD_SIDES).roundToPx() }
    val fit = remember(title, room, styles, measurer) {
        TITLE_FITS[styles.indexOfFirst { measurer.measure(title, it, softWrap = false, maxLines = 1).size.width <= room }.let { if (it < 0) styles.lastIndex else it }]
    }
    Masthead(volume = "", date = date, modifier = modifier, title = title, leading = "TVBOX", titleSize = base * fit.first, titleTracking = fit.second)
}


private val TITLE_FITS = listOf(1f to MASTHEAD_TRACKING_EM, 1f to 0.04f, 0.84f to 0.04f, 0.7f to 0.02f)


private val MASTHEAD_SIDES = 152.dp


internal val TvBoxSub.phoneName: String? get() = name.takeIf { it.isNotBlank() && it != TvBoxHub.defaultName(url) }


@Composable
internal fun PhoneHead(title: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        BasicText(title, Modifier.weight(1f), style = Guga.song(20.sp, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) BasicText(trailing, Modifier.padding(start = 12.dp, bottom = 2.dp), style = Guga.note(Guga.type.caption, Guga.colors.dim), maxLines = 1)
    }
}


@Composable
internal fun <T> PhoneCells(items: List<T>, columns: Int, modifier: Modifier = Modifier, gap: Dp = TvBoxPhoneSpec.CELL_GAP, cell: @Composable (T, Modifier) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
        for (row in items.chunked(columns)) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (x in row) cell(x, Modifier.weight(1f).fillMaxHeight())
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}





@Composable
internal fun PhoneCell(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    dead: Boolean = false,
    note: String? = null,
    size: TextUnit = 14.sp,
    lines: Int = 1,
    numeral: Boolean = false,
    label: String = text,
    tag: String = "tvbox-cell",
) {
    val colors = Guga.colors
    val press = rememberPressState()

    val ink = (if (selected) colors.onInk else colors.ink).let { if (dead) it.copy(alpha = GugaColors.UNAVAILABLE_ALPHA) else it }
    Column(
        modifier
            .pressGraphics(press)
            .heightIn(min = TvBoxPhoneSpec.CELL)
            .then(if (selected) Modifier.background(colors.ink) else Modifier.border(1.dp, colors.line))
            .pressable(press, enabled = !dead, label = label, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text.replace(":", ":\u200B"),
            style = if (numeral) Guga.numeral(size, ink).copy(lineHeight = size * 1.25f)
            else Guga.song(size, if (selected) FontWeight.Black else FontWeight.SemiBold, ink, lineHeight = size * 1.25f).copy(textAlign = TextAlign.Center),
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
        )
        if (note != null) BasicText(note, style = Guga.song(10.sp, color = if (selected) colors.onInk.copy(alpha = 0.72f) else colors.dim, lineHeight = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}





@Composable
internal fun PhoneNotice(
    tag: String,
    pose: String?,
    title: String,
    line: String?,
    modifier: Modifier = Modifier,
    busy: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    other: String? = null,
    onOther: () -> Unit = {},
    brief: Boolean = false,
) {
    val colors = Guga.colors
    Column(modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).padding(top = 8.dp, bottom = if (pose != null) 32.dp else 8.dp).testTag(tag), horizontalAlignment = Alignment.CenterHorizontally) {
        if (pose != null) AnimatedVisibility(!brief, enter = unfoldIn(), exit = unfoldOut()) {
            Box(Modifier.padding(top = 24.dp, bottom = 18.dp)) { MascotPoseNamed(if (busy != null) "摆稿纸" else pose, 112.dp) }
        }
        BasicText(busy ?: title, style = Guga.song(Guga.type.section, FontWeight.Black, lineHeight = 30.sp).copy(textAlign = TextAlign.Center), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (line != null || busy != null) Box(Modifier.padding(top = 8.dp).heightIn(min = 22.dp), contentAlignment = Alignment.Center) {

            if (line != null) BasicText(line, Modifier.alpha(if (busy != null) 0f else 1f), style = Guga.song(14.sp, color = colors.dim, lineHeight = 22.sp).copy(textAlign = TextAlign.Center), maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (busy != null) Box(Modifier.size(160.dp, 2.dp).phoneWaitLine(true))
        }
        if (action != null || other != null) AnimatedVisibility(!brief, enter = unfoldIn(), exit = unfoldOut()) {
            Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                if (action != null) PrimaryButton(action, { if (busy == null) onAction() }, Modifier.heightIn(min = 48.dp).testTag("$tag-action"), icon = null)
                if (other != null) TextLink(other, onOther, Modifier.heightIn(min = 48.dp).testTag("$tag-other"))
            }
        }
    }
}


@Composable
internal fun PhoneMainButton(text: String, progress: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(
        modifier.fillMaxWidth().pressGraphics(press).heightIn(min = TvBoxPhoneSpec.BUTTON).background(colors.ink)
            .progressLine(progress, colors.spot, outside = false, thickness = 3.dp)
            .pressable(press, label = text, onClick = onClick).testTag("tvbox-play").padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Guga.song(16.sp, FontWeight.Bold, colors.onInk, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
internal fun PhoneMainWait(text: String?, busy: Boolean, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Box(
        modifier.fillMaxWidth().heightIn(min = TvBoxPhoneSpec.BUTTON).then(if (text != null) Modifier.border(1.dp, colors.line).phoneWaitLine(busy) else Modifier)
            .testTag("tvbox-play-wait").padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (text != null) BasicText(text, style = Guga.song(Guga.type.lead, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
internal fun PhoneDashedCell(width: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    val colors = Guga.colors
    Box(
        modifier.size(width, width * 1.5f).background(colors.paper)
            .drawBehind { drawRect(colors.line, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))) },
    ) { content() }
}


@Composable
internal fun PhoneWaitWords(verb: String, what: String) {
    val colors = Guga.colors
    Column(Modifier.fillMaxSize().padding(10.dp)) {
        BasicText(verb, style = Guga.song(Guga.type.caption, color = colors.dim, lineHeight = 18.sp), maxLines = 1)
        BasicText(what, style = Guga.song(16.sp, FontWeight.Black, lineHeight = 22.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(2.dp).phoneWaitLine(true))
    }
}





@Composable
internal fun Modifier.phoneWaitLine(on: Boolean, thickness: Dp = 2.dp): Modifier {
    if (!on || !LocalPageShown.current) return this
    val colors = Guga.colors
    val still = LocalMotionPrefs.current.reducedMotion
    val t = rememberInfiniteTransition(label = "tvbox-phone-wait").animateFloat(0f, 1f, infiniteRepeatable(tween(if (still) 1_200 else 600, easing = LinearEasing), RepeatMode.Reverse), label = "at")
    return drawWithContent {
        drawContent()
        val h = thickness.toPx()
        val y = size.height - h
        drawRect(colors.line, Offset(0f, y), Size(size.width, h))
        if (still) drawRect(colors.seal.copy(alpha = 0.35f + 0.65f * t.value), Offset(0f, y), Size(size.width, h))
        else drawRect(colors.seal, Offset(size.width * 2f / 3f * t.value, y), Size(size.width / 3f, h))
    }
}


@Composable
internal fun PhoneBackCloses(open: Boolean, close: () -> Unit) {
    val on = open && LocalPageShown.current
    val back = LocalBackDispatcher.current
    val now by rememberUpdatedState(close)
    DisposableEffect(back, on) {
        val off = if (on) back.push { now(); true } else null
        onDispose { off?.invoke() }
    }
}





internal fun phoneSiteApi(ref: TvBoxRef?): String? = ref?.let { r -> TvBoxHub.config(r.sub)?.sites?.firstOrNull { it.key == r.site }?.api }




internal object TvBoxPhonePosters {
    private val known = LinkedHashMap<String, String>()

    fun remember(ref: TvBoxRef, url: String?) {
        val key = ref.item.routeId
        if (url.isNullOrBlank()) return
        known.remove(key)
        known[key] = url
        while (known.size > 200) known.remove(known.keys.first())
    }

    fun of(ref: TvBoxRef): String? = known[ref.item.routeId]
}
