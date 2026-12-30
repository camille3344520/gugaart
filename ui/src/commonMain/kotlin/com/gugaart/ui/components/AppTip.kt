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
import androidx.compose.runtime.remember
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
fun <T : Any> rememberLast(now: T?): T? {
    val kept = remember { mutableListOf<T>() }
    if (now != null) {
        kept.clear()
        kept += now
    }
    return kept.firstOrNull()
}


@Composable
internal fun Modifier.noticePaper(tv: Boolean): Modifier = background(Guga.colors.paper).padding(if (tv) 4.dp else 2.dp).background(Guga.colors.ink)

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
    val shown = rememberLast(text).orEmpty()
    AnimatedVisibility(text != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(
            Modifier
                .noticePaper(tv)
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
