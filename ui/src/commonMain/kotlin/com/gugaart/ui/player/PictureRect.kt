package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.gugaart.ui.theme.LocalPhoneHost





@Composable
internal fun Modifier.reportPictureRect(): Modifier {
    val report = LocalPhoneHost.current.onPictureRect ?: return this
    val last = remember(report) { arrayOfNulls<Rect>(1) }
    DisposableEffect(report) { onDispose { report(null) } }
    return onGloballyPositioned { at ->
        val now = at.boundsInWindow()
        if (now != last[0]) {
            last[0] = now
            report(now)
        }
    }
}
