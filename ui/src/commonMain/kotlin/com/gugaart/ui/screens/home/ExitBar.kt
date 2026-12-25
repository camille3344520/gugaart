package com.gugaart.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.ExitConfirm
import kotlinx.coroutines.delay













@Stable
object ExitHint {

    var visible: Boolean by mutableStateOf(false)
        private set
    internal var shownCount by mutableIntStateOf(0)
        private set


    fun show() {
        visible = true
        shownCount++
    }

    fun hide() {
        visible = false
    }
}


@Composable
fun ExitBar(modifier: Modifier = Modifier) {
    val colors = Guga.colors
    LaunchedEffect(ExitHint.shownCount) {
        if (ExitHint.visible) {
            delay(ExitConfirm.EXIT_CONFIRM_WINDOW_MS)
            ExitHint.hide()
        }
    }
    AnimatedVisibility(ExitHint.visible, modifier, enter = fadeIn(), exit = fadeOut()) {
        Row(
            Modifier.background(colors.ink).padding(horizontal = 12.dp, vertical = 9.dp).testTag("exit-bar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText("EXIT", Modifier.border(1.dp, colors.onInk).padding(horizontal = 6.dp, vertical = 1.dp), style = Guga.numeral(10.sp, colors.onInk, letterSpacing = 0.2.em), maxLines = 1)
            BasicText("再按一次返回就散场", style = Guga.song(14.sp, FontWeight.Bold, colors.onInk, letterSpacing = 0.06.em), maxLines = 1)
        }
    }
}
