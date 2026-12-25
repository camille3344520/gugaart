package com.gugugaga.app.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp














@Stable
class OnScreenState internal constructor() {

    var visible by mutableStateOf(false)
        internal set

    internal var marginPx: Float = 0f
    internal var windowWidth: Int = 0
    internal var windowHeight: Int = 0





    val modifier: Modifier
        get() = Modifier.onGloballyPositioned { coords ->
            if (windowWidth <= 0 || windowHeight <= 0) {

                if (!visible) visible = true
                return@onGloballyPositioned
            }
            if (coords.size.width == 0 || coords.size.height == 0) {

                if (visible) visible = false
                return@onGloballyPositioned
            }
            val b = coords.boundsInWindow()
            val onScreen = b.right > -marginPx && b.left < windowWidth + marginPx &&
                b.bottom > -marginPx && b.top < windowHeight + marginPx
            if (onScreen != visible) visible = onScreen
        }
}


@Composable
fun rememberOnScreen(margin: Dp = 0.dp): OnScreenState {
    val density = LocalDensity.current
    val container = LocalWindowInfo.current.containerSize
    val state = remember { OnScreenState() }
    state.marginPx = with(density) { margin.toPx() }
    state.windowWidth = container.width
    state.windowHeight = container.height
    return state
}