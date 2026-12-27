package com.gugaart.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.HapticStyle
import com.gugaart.ui.theme.LetterRailSpec
import com.gugaart.ui.theme.LocalPhoneHost
import com.gugaart.ui.theme.feel

val RAIL_LETTERS: List<Char> = listOf('#') + ('A'..'Z').toList()


fun railFirsts(letters: List<Char>): IntArray {
    val out = IntArray(RAIL_LETTERS.size) { -1 }
    for ((i, c) in letters.withIndex()) {
        val at = if (c in 'A'..'Z') c - 'A' + 1 else 0
        if (out[at] < 0) out[at] = i
    }
    return out
}


fun railLanding(at: Int, firsts: IntArray): Int =
    (at until firsts.size).firstOrNull { firsts[it] >= 0 } ?: (at - 1 downTo 0).firstOrNull { firsts[it] >= 0 } ?: -1









@Composable
fun AlphabetRail(firsts: IntArray, current: () -> Int, nameAt: (Int) -> String, onJump: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val host = LocalPhoneHost.current
    val density = LocalDensity.current
    var held by remember { mutableIntStateOf(-1) }

    var last by remember { mutableIntStateOf(0) }
    val table by rememberUpdatedState(firsts)
    val jump by rememberUpdatedState(onJump)
    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterEnd) {
        val cell = minOf(LetterRailSpec.CELL, maxHeight / RAIL_LETTERS.size)
        val railH = cell * RAIL_LETTERS.size
        Column(
            Modifier.fillMaxWidth().height(railH).testTag("wall-az").semantics { contentDescription = "按首字母跳转" }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun at(y: Float) {
                            val to = railLanding((y / size.height * RAIL_LETTERS.size).toInt().coerceIn(0, RAIL_LETTERS.lastIndex), table)
                            if (to < 0 || to == held) return
                            held = to
                            last = to
                            host.feel(HapticStyle.Selection)
                            jump(table[to])
                        }
                        try {
                            down.consume()
                            at(down.position.y)
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                c.consume()
                                if (!c.pressed) break
                                at(c.position.y)
                            }
                        } finally {
                            held = -1
                        }
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val on = if (held >= 0) held else current()
            for ((i, c) in RAIL_LETTERS.withIndex()) {
                val size = with(density) { minOf(if (i == on) LetterRailSpec.LETTER_ON else LetterRailSpec.LETTER, cell * LetterRailSpec.LETTER_FILL).toSp() }
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    BasicText(
                        c.toString(), maxLines = 1, softWrap = false,
                        style = Guga.numeral(size, if (i == on) colors.spot else if (firsts[i] >= 0) colors.dim else colors.dim.copy(alpha = LetterRailSpec.NONE_ALPHA)),
                    )
                }
            }
        }

        AnimatedVisibility(
            held >= 0,

            Modifier.fillMaxHeight().layout { m, c ->
                val p = m.measure(c.copy(minWidth = 0, maxWidth = LetterRailSpec.CARD_MAX_W.roundToPx()))
                layout(c.maxWidth, p.height) { p.place(-p.width - LetterRailSpec.CARD_GAP.roundToPx(), 0) }
            },
            enter = fadeIn(tween(LetterRailSpec.CARD_MS)), exit = fadeOut(tween(LetterRailSpec.CARD_MS)),
        ) {
            Column(
                Modifier.layout { m, c ->
                    val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                    val rail = railH.toPx()
                    val top = (c.maxHeight - rail) / 2f
                    val y = top + rail * (last + 0.5f) / RAIL_LETTERS.size - p.height / 2f
                    layout(p.width, c.maxHeight) { p.place(0, y.toInt().coerceIn(0, (c.maxHeight - p.height).coerceAtLeast(0))) }
                }.widthIn(LetterRailSpec.CARD_MIN_W, LetterRailSpec.CARD_MAX_W).background(colors.ink)
                    .padding(horizontal = LetterRailSpec.CARD_PAD_H, vertical = LetterRailSpec.CARD_PAD_V).testTag("wall-az-card"),
            ) {
                BasicText(RAIL_LETTERS[last].toString(), style = Guga.numeral(LetterRailSpec.CARD_LETTER, colors.paper), maxLines = 1)
                BasicText(firsts[last].takeIf { it >= 0 }?.let(nameAt).orEmpty(), style = Guga.song(LetterRailSpec.CARD_NAME, FontWeight.Bold, colors.paper), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
