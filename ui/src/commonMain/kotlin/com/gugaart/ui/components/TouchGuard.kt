package com.gugaart.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp





















fun Modifier.holdTouches(): Modifier = pointerInput(Unit) {
    val slop = com.gugugaga.ds.physics.PressConfig.TOUCH_SLOP_DP.dp.toPx()
    val downs = HashMap<PointerId, Offset>()
    val dragged = HashSet<PointerId>()
    awaitPointerEventScope {
        while (true) {
            val ev = awaitPointerEvent(PointerEventPass.Initial)
            for (ch in ev.changes) {
                when {
                    ch.changedToDownIgnoreConsumed() -> {
                        downs[ch.id] = ch.position
                        dragged -= ch.id
                    }
                    ch.changedToUpIgnoreConsumed() -> {
                        if (ch.id in dragged) ch.consume()
                        downs -= ch.id
                        dragged -= ch.id
                    }
                    ch.pressed -> downs[ch.id]?.let { d -> if ((ch.position - d).getDistance() > slop) dragged += ch.id }
                }
            }
        }
    }
}





@Composable
fun BoxScope.TapOutside(onTap: () -> Unit, modifier: Modifier = Modifier) {
    Box(Modifier.matchParentSize().closeOnTap(onTap).then(modifier))
}


fun Modifier.closeOnTap(onTap: () -> Unit): Modifier = composed {
    val tap = rememberUpdatedState(onTap)
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            var still = true
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (ch.changedToUpIgnoreConsumed()) {
                    ch.consume()
                    if (still) tap.value()
                    break
                }
                if ((ch.position - down.position).getDistance() > viewConfiguration.touchSlop) still = false
                ch.consume()
            }
        }
    }
}
