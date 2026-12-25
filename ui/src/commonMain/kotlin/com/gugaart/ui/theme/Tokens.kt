package com.gugaart.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugugaga.ds.theme.UiMode










@Stable
class GugaColors private constructor(private val fixedSpot: Color, private val liveSpot: State<Color>?) {
    constructor(spot: Color = SPOT_FALLBACK) : this(spot, null)


    constructor(spot: State<Color>) : this(Color.Unspecified, spot)


    val paper: Color = Color(0xFF100E0B)

    val ink: Color = Color(0xFFEFE6D4)

    val dim: Color = Color(0xFFEFE6D4).copy(alpha = 0.64f)

    val faint: Color = Color(0xFFEFE6D4).copy(alpha = 0.52f)

    val line: Color = Color(0xFFEFE6D4).copy(alpha = 0.18f)

    val onInk: Color = Color(0xFF141109)

    val spot: Color get() = liveSpot?.value ?: fixedSpot

    val seal: Color = Color(0xFFD8432A)

    val inkWell: Color = Color(0xFF100E0B).copy(alpha = 0.52f)

    val badgePlate: Color = Color(0xFF100E0B).copy(alpha = 0.86f)

    val online: Color = Color(0xFF7DB07A)

    companion object {

        val SPOT_FALLBACK = Color(0xFFEA4E30)


        val SEAL_ON_INK = Color(0xFFB4381F)


        const val UNAVAILABLE_ALPHA = 0.42f
    }
}





@Immutable
data class GugaDimens(
    val uiMode: UiMode,

    val margin: Dp,

    val gutter: Dp,

    val mastheadHeight: Dp,

    val ruleStrong: Dp,

    val ruleHair: Dp,

    val statusBar: Dp,

    val sectionGap: Dp,

    val minTarget: Dp,

    val rem: Dp = 10.dp,

    val bottomBar: Dp = 18.dp,

    val sideInset: Dp = 0.dp,
) {

    val tabLift: Dp get() = bottomBar - 18.dp

    companion object {
        val Phone = GugaDimens(UiMode.Phone, margin = 24.dp, gutter = 16.dp, mastheadHeight = 44.dp, ruleStrong = 1.dp, ruleHair = 1.dp, statusBar = 46.dp, sectionGap = 36.dp, minTarget = 48.dp)





        fun phone(insets: PhoneInsets): GugaDimens = Phone.copy(
            statusBar = maxOf(46.dp, insets.top),
            bottomBar = maxOf(18.dp, insets.bottom),
            sideInset = maxOf(insets.left, insets.right),
        )
        val Tv = GugaDimens(UiMode.Tv, margin = 136.dp, gutter = 32.dp, mastheadHeight = 64.dp, ruleStrong = 2.dp, ruleHair = 1.dp, statusBar = 0.dp, sectionGap = 48.dp, minTarget = 64.dp)


        fun desktop(windowWidthDp: Float): GugaDimens {
            val rem = desktopRem(windowWidthDp)
            val margin = when {
                windowWidthDp <= 1440f -> 32f + (windowWidthDp - 1100f).coerceAtLeast(0f) * (49f - 32f) / (1440f - 1100f)
                else -> 49f + (windowWidthDp - 1440f).coerceAtMost(3168f - 1440f) * (136f - 49f) / (3168f - 1440f)
            }
            return GugaDimens(UiMode.Desktop, margin = margin.dp, gutter = (2.4f * rem).dp, mastheadHeight = 44.dp, ruleStrong = 1.dp, ruleHair = 1.dp, statusBar = 0.dp, sectionGap = (5.6f * rem).dp, minTarget = 32.dp, rem = rem.dp)
        }

        fun of(uiMode: UiMode, windowWidthDp: Float, insets: PhoneInsets = PhoneInsets()): GugaDimens = when (uiMode) {
            UiMode.Phone -> phone(insets)
            UiMode.Tv -> Tv
            UiMode.Desktop -> desktop(windowWidthDp)
        }
    }
}


fun desktopRem(windowWidthDp: Float): Float = (windowWidthDp / 144f).coerceIn(9.4f, 13f)





@Immutable
data class GugaType(

    val issue: TextUnit,

    val display: TextUnit,

    val title: TextUnit,

    val section: TextUnit,

    val lead: TextUnit,

    val leadLine: TextUnit,

    val row: TextUnit,

    val caption: TextUnit,

    val kicker: TextUnit,

    val fine: TextUnit,

    val masthead: TextUnit,
) {
    fun scaled(k: Float): GugaType = GugaType(issue * k, display * k, title * k, section * k, lead * k, leadLine * k, row * k, caption * k, kicker * k, fine * k, masthead * k)

    companion object {
        val Phone = GugaType(issue = 66.sp, display = 54.sp, title = 34.sp, section = 22.sp, lead = 15.sp, leadLine = 29.sp, row = 17.sp, caption = 12.5.sp, kicker = 10.5.sp, fine = 9.5.sp, masthead = 21.sp)
        val Desktop = GugaType(issue = 96.sp, display = 80.sp, title = 52.sp, section = 26.sp, lead = 17.sp, leadLine = 30.sp, row = 16.5.sp, caption = 12.5.sp, kicker = 11.sp, fine = 10.5.sp, masthead = 21.sp)
        val Tv = GugaType(issue = 150.sp, display = 124.sp, title = 88.sp, section = 38.sp, lead = 30.sp, leadLine = 46.sp, row = 26.sp, caption = 22.sp, kicker = 22.sp, fine = 22.sp, masthead = 34.sp)


        fun of(uiMode: UiMode, rem: Float = 10f): GugaType = when (uiMode) {
            UiMode.Phone -> Phone
            UiMode.Desktop -> if (rem == 10f) Desktop else Desktop.scaled(rem / 10f)
            UiMode.Tv -> Tv
        }
    }
}


object GugaMotion {

    const val SPOT_MS = 700

    const val COVER_FADE_MS = 420

    const val MASCOT_LINE_HOLD_MS = 3200

    const val BAND_SOLID_MS = 250
}








@Immutable
data class GugaPlayerType(

    val panelKicker: TextUnit,
    val panelTitle: TextUnit,

    val option: TextUnit,

    val number: TextUnit,
    val numberLong: TextUnit,

    val note: TextUnit,
    val label: TextUnit,
    val section: TextUnit,
    val body: TextUnit,

    val k: Float,

    val headline: TextUnit,
    val spec: TextUnit,

    val clock: TextUnit,
    val dock: TextUnit,
    val dockValue: TextUnit,
    val hint: TextUnit,
) {
    companion object {
        val Phone = GugaPlayerType(
            panelKicker = 10.sp, panelTitle = 24.sp, option = 13.sp, number = 13.sp, numberLong = 10.5.sp, note = 10.5.sp, label = 12.5.sp, section = 10.5.sp, body = 12.5.sp, k = 1f,
            headline = 16.sp, spec = 12.5.sp, clock = 15.sp, dock = 13.5.sp, dockValue = 12.sp, hint = 12.sp,
        )


        fun desktop(rem: Float): GugaPlayerType = GugaPlayerType(
            panelKicker = (1.25f * rem).sp, panelTitle = (3f * rem).sp, option = (1.7f * rem).sp, number = (1.7f * rem).sp, numberLong = (1.4f * rem).sp,
            note = (1.4f * rem).sp, label = (1.6f * rem).sp, section = (1.3f * rem).sp, body = (1.6f * rem).sp, k = 1.3f * rem / 10f,
            headline = (1.9f * rem).sp, spec = (1.55f * rem).sp, clock = (1.75f * rem).sp, dock = (1.6f * rem).sp, dockValue = (1.5f * rem).sp, hint = (1.4f * rem).sp,
        )

        fun of(uiMode: UiMode, rem: Float = 10f): GugaPlayerType = if (uiMode == UiMode.Desktop) desktop(rem) else Phone
    }
}
