package com.gugaart.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugaart.ui.mascot.smallPicture
import com.gugaart.ui.res.Res
import com.gugaart.ui.res.pose_g01
import com.gugaart.ui.theme.Guga


const val EMBLEM_PER_CAP = 1.15f


const val APP_NAME = "gugaart"


const val MASTHEAD_TRACKING_EM = 0.34f













@Composable
fun Masthead(
    volume: String,
    date: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,

    issue: Int? = null,

    leading: String? = null,

    dateSlot: (@Composable (androidx.compose.ui.text.TextStyle) -> Unit)? = null,

    leadingInset: Dp = 0.dp,

    contentAlpha: Float = 1f,

    titleSize: TextUnit = Guga.type.masthead,
    titleTracking: Float = MASTHEAD_TRACKING_EM,
) {

    val density = LocalDensity.current
    val most = mastheadFontScale(LocalWindowDp.current.width)
    if (density.fontScale > most) {
        return CompositionLocalProvider(LocalDensity provides Density(density.density, most)) {
            Masthead(volume, date, modifier, title, trailing, issue, leading, dateSlot, leadingInset, contentAlpha, titleSize, titleTracking)
        }
    }
    val colors = Guga.colors
    val dimens = Guga.dimens
    val type = Guga.type
    val strong = with(LocalDensity.current) { dimens.ruleStrong.toPx() }
    val hair = with(LocalDensity.current) { dimens.ruleHair.toPx() }
    Box(
        modifier
            .fillMaxWidth()
            .height(dimens.mastheadHeight)
            .drawBehind {
                drawLine(colors.ink, Offset(0f, strong / 2), Offset(size.width, strong / 2), strong)
                drawLine(colors.line, Offset(0f, size.height - hair / 2), Offset(size.width, size.height - hair / 2), hair)
            },
    ) {
        val side = Guga.numeral(type.kicker, colors.dim, letterSpacing = 0.14.em)
        if (issue != null && leading == null) {
            val rolled by animateFloatAsState(issue.toFloat(), tween(900), label = "volume")
            Row(Modifier.align(Alignment.CenterStart).padding(start = leadingInset).alpha(contentAlpha).testTag("masthead-volume"), verticalAlignment = Alignment.CenterVertically) {
                BasicText("VOL. ", style = side, maxLines = 1)
                RollingNumber(rolled, side, minDigits = 1)
            }
        } else {
            BasicText(leading ?: volume, Modifier.align(Alignment.CenterStart).padding(start = leadingInset).alpha(contentAlpha), style = side, maxLines = 1)
        }
        Row(
            Modifier.align(Alignment.Center)
                .then(if (title != null) Modifier.padding(horizontal = 76.dp) else Modifier)
                .alpha(contentAlpha)
                .semantics(mergeDescendants = true) { heading(); contentDescription = title ?: "咕咕嘎嘎" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val word = Guga.song(if (title != null) titleSize else type.masthead, FontWeight.Black, colors.ink, letterSpacing = titleTracking.em)
            if (title != null) {
                BasicText(title, style = word, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {

                val emblem = with(LocalDensity.current) { (type.masthead.toPx() * EMBLEM_PER_CAP).toDp() }
                MastheadWordmark(Guga.song(type.masthead, FontWeight.Black, colors.ink), type.masthead.value * MASTHEAD_TRACKING_EM) {
                    Image(
                        smallPicture(Res.drawable.pose_g01, emblem),
                        contentDescription = null,
                        modifier = Modifier.size(emblem).clip(CircleShape).border(1.dp, colors.ink, CircleShape),
                    )
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd).alpha(contentAlpha), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(dimens.gutter / 2)) {
            val dateStyle = Guga.song(type.kicker, FontWeight.Normal, colors.dim, letterSpacing = 0.14.em)
            if (dateSlot != null) dateSlot(dateStyle) else BasicText(date, style = dateStyle, maxLines = 1)
            trailing?.invoke()
        }
    }
}






@Composable
private fun MastheadWordmark(style: androidx.compose.ui.text.TextStyle, trackingSp: Float, emblem: @Composable () -> Unit) {
    val gap = with(LocalDensity.current) { trackingSp.sp.roundToPx() }
    androidx.compose.ui.layout.Layout(
        content = {
            BasicText("咕", style = style, maxLines = 1)
            BasicText("咕", style = style, maxLines = 1)
            emblem()
            BasicText("嘎", style = style, maxLines = 1)
            BasicText("嘎", style = style, maxLines = 1)
        },
        modifier = Modifier.testTag("masthead-wordmark"),
    ) { measurables, _ ->
        val ps = measurables.map { it.measure(androidx.compose.ui.unit.Constraints()) }

        val left = maxOf(ps[0].width + ps[1].width, ps[3].width + ps[4].width) + gap * 2
        val w = left * 2 + ps[2].width
        val h = ps.maxOf { it.height }
        layout(w, h) {
            ps[2].place(left, (h - ps[2].height) / 2)
            ps[1].place(left - gap - ps[1].width, (h - ps[1].height) / 2)
            ps[0].place(left - gap - ps[1].width - gap - ps[0].width, (h - ps[0].height) / 2)
            ps[3].place(left + ps[2].width + gap, (h - ps[3].height) / 2)
            ps[4].place(left + ps[2].width + gap + ps[3].width + gap, (h - ps[4].height) / 2)
        }
    }
}





internal fun mastheadFontScale(width: Dp): Float = ((width.value - 56f) / 304.4f).coerceIn(1f, 1.2f)

private val CN_DIGITS = charArrayOf('〇', '一', '二', '三', '四', '五', '六', '七', '八', '九')


fun cnNumber(n: Int): String {
    require(n in 1..99) { "cnNumber 只管 1..99，得到 $n" }
    val tens = n / 10
    val ones = n % 10
    return buildString {
        if (tens > 1) append(CN_DIGITS[tens])
        if (tens >= 1) append('十')
        if (ones > 0) append(CN_DIGITS[ones])
    }
}


fun cnMonthDay(month: Int, day: Int): String = "${cnNumber(month)}月${cnNumber(day)}日"


fun civilFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
    val z = epochDay + 719468
    val era = (if (z >= 0) z else z - 146096) / 146097
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    val y = (yoe + era * 400 + if (m <= 2) 1 else 0).toInt()
    return Triple(y, m, d)
}


fun cnMonthDayOf(epochMs: Long, utcOffsetMs: Long): String {
    val (_, m, d) = civilFromEpochDay((epochMs + utcOffsetMs).floorDiv(86_400_000L))
    return cnMonthDay(m, d)
}
