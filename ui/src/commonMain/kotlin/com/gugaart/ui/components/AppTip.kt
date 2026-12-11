package com.gugaart.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import kotlinx.coroutines.delay

/**
 * 页面上的一句短提示（2.2）：写服务器失败、做不到的事（「没能从继续观看移除 · 这台服务器不支持」）。几秒后自己消失；
 * 三端的根各画一个 [AppTipHost]。
 */
object AppTip {
    var text: String? by mutableStateOf(null)
        private set
    var tick by mutableIntStateOf(0)
        private set

    fun show(text: String) {
        this.text = text
        tick++
    }

    fun clear() {
        text = null
    }
}

@Composable
fun AppTipHost(modifier: Modifier = Modifier, tv: Boolean = false) {
    val colors = Guga.colors
    val text = AppTip.text
    LaunchedEffect(AppTip.tick) {
        if (AppTip.text != null) {
            delay(3_500L)
            AppTip.clear()
        }
    }
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        val shown = text.orEmpty()
        Row(
            Modifier
                .background(colors.ink)
                .drawBehind { drawRect(colors.seal, size = Size((if (tv) 8 else 4).dp.toPx(), size.height)) }
                .padding(start = if (tv) 40.dp else 16.dp, end = if (tv) 36.dp else 14.dp, top = if (tv) 16.dp else 10.dp, bottom = if (tv) 16.dp else 10.dp)
                .testTag("app-tip"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                shown,
                style = if (tv) Guga.song(26.sp, FontWeight.Bold, colors.onInk, letterSpacing = 0.04.em) else Guga.song(14.sp, FontWeight.Bold, colors.onInk),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
