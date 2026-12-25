package com.gugaart.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PhoneLock {

    const val HOLD_MS = 600L


    const val SHOW_MS = 3_000L
    const val FADE_MS = 300
}





@Composable
internal fun PhoneLockChip(onHold: (Boolean) -> Unit, onUnlock: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val press = rememberPressState()
    val scope = rememberCoroutineScope()
    val fill = remember { Animatable(0f) }
    val hold by rememberUpdatedState(onHold)
    val unlock by rememberUpdatedState(onUnlock)
    Row(
        modifier.pressGraphics(press).background(hintPlate())
            .drawWithContent {
                drawContent()
                val h = 3.dp.toPx()
                if (fill.value > 0f) drawRect(colors.ink, Offset(0f, size.height - h), Size(size.width * fill.value, h))
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = "解锁"
                onClick("解锁") {
                    unlock()
                    true
                }
            }
            .pointerInput(Unit) {
                val slack = 24.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    press.press(down.position)
                    hold(true)

                    val due = scope.launch {
                        launch {
                            fill.snapTo(0f)
                            fill.animateTo(1f, tween(PhoneLock.HOLD_MS.toInt(), easing = LinearEasing))
                        }
                        delay(PhoneLock.HOLD_MS)
                        unlock()
                    }
                    try {
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            val p = ch.position

                            if (!ch.pressed || p.x < -slack || p.y < -slack || p.x > size.width + slack || p.y > size.height + slack) break
                        }
                    } finally {
                        due.cancel()
                        press.release()
                        hold(false)
                        scope.launch { fill.animateTo(0f, tween(160)) }
                    }
                }
            }
            .testTag("player-lock"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(GuguIcon.Lock, colors.ink, 18.dp) }
        BasicText("按住解锁", Modifier.padding(end = 16.dp), style = Guga.song(13.sp, FontWeight.Bold, letterSpacing = 0.1.em), maxLines = 1)
    }
}
