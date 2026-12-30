package com.gugaart.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.theme.LocalPhoneInsets
import com.gugaart.ui.theme.PressSpec


internal enum class NextShape { None, Wide, Tall }






internal data class EndedStack(
    val hero: Dp, val words: Dp, val her: Dp, val herTop: Dp, val herMiddle: Boolean,
    val next: Dp, val picture: DpSize, val beside: Boolean, val actions: Dp, val tall: Dp, val more: Boolean = false,
)

internal object EndedStackSpec {

    val SIDE = 24.dp
    val FOOT = 24.dp


    val BACK = 56.dp


    val GROUP = 28.dp


    val BESIDE = 16.dp
    val BELOW = 10.dp
    val TO_KEYS = 14.dp


    val SMALL = DpSize(128.dp, 72.dp)
    val TALL = DpSize(PlayerSpec.NEXT_TALL * 2 / 3, PlayerSpec.NEXT_TALL)
    val TALL_SMALL = DpSize(72.dp, 108.dp)


    val HER = 64.dp
    val HER_ABOVE = 16.dp
    val HER_BIG = 110.dp


    const val HERO_MOST = 1.1f
    const val HERO_LEAST = 0.7f
    const val HERO_TIGHT = 0.45f
}








internal fun endedStack(
    width: Dp, height: Dp, clear: Dp, foot: Dp, words: Dp, shape: NextShape, below: Dp, beside: (Dp) -> Dp, actions: Dp, her: Boolean, more: Dp = 0.dp,
): EndedStack {
    val s = EndedStackSpec
    val wide = width - s.SIDE * 2

    class Block(val picture: DpSize, val side: Boolean, val tall: Dp)
    fun side(p: DpSize) = Block(p, true, maxOf(p.height, beside(p.width)) + s.TO_KEYS)
    val bare = Block(DpSize.Zero, false, if (below > 0.dp) below + s.TO_KEYS else 0.dp)
    val blocks = when (shape) {
        NextShape.None -> listOf(bare)
        NextShape.Wide -> listOf(DpSize(wide, wide * 9 / 16).let { Block(it, false, it.height + s.BELOW + below + s.TO_KEYS) }, side(s.SMALL), bare)
        NextShape.Tall -> listOf(side(s.TALL), side(s.TALL_SMALL), bare)
    }
    val herRow = s.HER_ABOVE + s.HER
    val tall = maxOf(height, clear + words + s.GROUP + bare.tall + actions + foot)
    fun top(b: Block, withHer: Boolean) = tall - foot - actions - b.tall - s.GROUP - words - (if (withHer) herRow else 0.dp)
    fun fits(b: Block, withHer: Boolean, least: Float) = top(b, withHer) >= width * least * PressSpec.TITLE_AT
    val shown = blocks.filter { it !== bare || shape == NextShape.None }
    val row = Block(DpSize.Zero, false, more + s.TO_KEYS).takeIf { shape == NextShape.None && more > 0.dp }
    val (block, stays) = row?.takeIf { fits(it, her, s.HERO_LEAST) }?.let { it to her }
        ?: shown.firstNotNullOfOrNull { b -> listOf(true, false).filter { !it || her }.firstOrNull { fits(b, it, s.HERO_LEAST) }?.let { b to it } }
        ?: shown.firstOrNull { fits(it, false, s.HERO_TIGHT) }?.let { it to false }
        ?: (bare to false)
    val room = top(block, stays)
    val at = room.coerceAtMost(width * s.HERO_MOST * PressSpec.TITLE_AT)
    val actionsTop = tall - foot - actions
    val next = actionsTop - block.tall

    val free = next - at - words
    val big = her && free >= s.HER_BIG + s.GROUP * 2
    return EndedStack(
        hero = at / PressSpec.TITLE_AT, words = at,
        her = if (big) s.HER_BIG else if (stays) s.HER else 0.dp,
        herTop = if (big) at + words + (free - s.HER_BIG) / 2 else at + words + s.HER_ABOVE, herMiddle = big,
        next = next, picture = block.picture, beside = block.side, actions = actionsTop, tall = tall, more = block === row,
    )
}





@Composable
internal fun EndedUpright(
    height: Dp, face: Art, framing: Framing, shape: NextShape, picture: NextPictureState,
    words: @Composable () -> Unit, label: @Composable () -> Unit, actions: @Composable () -> Unit, more: (@Composable () -> Unit)? = null,
) {
    val foot = LocalPhoneInsets.current.bottom + EndedStackSpec.FOOT
    val clear = LocalPhoneInsets.current.top + EndedStackSpec.BACK
    val her = LocalGugaPrefs.current.showMascot

    var flat by remember(face.poster) { mutableStateOf(false) }
    Layout(
        contents = listOf(
            {
                FullBleed(
                    Art(backdrop = face.backdrop, poster = face.poster), 412.dp, framing = framing, poster = face.backdrop == null && !flat,
                    onImage = { if (face.backdrop == null) flat = it.width >= it.height * PressSpec.UPRIGHT },
                )
            },
            { Column { words() } },
            { Column { label() } },
            { Column { actions() } },

            { Box { NextPicturePlate(picture, 560.dp, PlayerSpec.NEXT_TALL) } },
            { if (her) MascotPose("G13", EndedStackSpec.HER_BIG, label = "鼓掌") },
            { if (more != null) Box { more() } },
        ),
        modifier = Modifier.testTag("player-ended-upright").verticalScroll(rememberScrollState()),
    ) { parts, c ->
        val (heroIn, wordsIn, labelIn, actionsIn, pictureIn) = parts
        val herIn = parts[5]
        val moreIn = parts[6]
        val side = EndedStackSpec.SIDE.roundToPx()
        val wide = c.maxWidth - side * 2
        fun List<Measurable>.high(width: Int) = first().maxIntrinsicHeight(width)
        val beside = { w: Dp -> labelIn.high(wide - (w + EndedStackSpec.BESIDE).roundToPx()).toDp() }
        val plan = endedStack(
            c.maxWidth.toDp(), height, clear, foot, wordsIn.high(wide).toDp(), shape, labelIn.high(wide).toDp(), beside, actionsIn.high(wide).toDp(), her = herIn.isNotEmpty(),
            more = if (moreIn.isEmpty()) 0.dp else moreIn.high(wide).toDp(),
        )
        val hero = heroIn.first().measure(Constraints.fixed(c.maxWidth, plan.hero.roundToPx()))
        val said = wordsIn.first().measure(Constraints(maxWidth = wide))
        val keys = actionsIn.first().measure(Constraints(minWidth = wide, maxWidth = wide))
        val pw = plan.picture.width.roundToPx()
        val ph = plan.picture.height.roundToPx()
        val shot = pictureIn.first().takeIf { pw > 0 }?.measure(Constraints(maxWidth = pw, maxHeight = ph))
        val textX = if (plan.beside) pw + EndedStackSpec.BESIDE.roundToPx() else 0
        val named = labelIn.first().measure(Constraints(maxWidth = wide - textX))
        val row = moreIn.firstOrNull()?.takeIf { plan.more }?.measure(Constraints(maxWidth = wide))
        val pose = herIn.firstOrNull()?.takeIf { plan.her > 0.dp }?.measure(plan.her.roundToPx().let { Constraints(maxWidth = it, maxHeight = it) })
        layout(c.maxWidth, plan.tall.roundToPx()) {
            hero.place(0, 0)
            said.place(side, plan.words.roundToPx())
            pose?.place(if (plan.herMiddle) (c.maxWidth - pose.width) / 2 else side, plan.herTop.roundToPx())
            val next = plan.next.roundToPx()
            shot?.place(side, next)
            row?.place(side, next)

            named.place(side + textX, if (plan.beside) next + ((ph - named.height) / 2).coerceAtLeast(0) else next + if (ph > 0) ph + EndedStackSpec.BELOW.roundToPx() else 0)
            keys.place(side, plan.actions.roundToPx())
        }
    }
}
