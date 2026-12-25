package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.theme.GuguTheme
import androidx.compose.ui.unit.dp









@Composable
internal fun DesktopLibraryHead(left: @Composable () -> Unit, centre: @Composable () -> Unit, wall: Boolean = true) {


    val spec = posterGridSpec()
    val shift = if (wall) ((spec.padEnd - spec.pad) / 2.0).dp else 0.dp
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.CenterStart)) { left() }

        Box(Modifier.align(Alignment.TopCenter).offset(x = shift)) { centre() }
    }
}


@Composable
internal fun DesktopLibraryTitle(title: String) {
    Text(
        title, Modifier.testTag("browser-title"), weight = FontWeight.Bold, size = remSp(2f), maxLines = 1,
        style = GuguTheme.type.heading.copy(letterSpacing = (-0.02f).em, lineHeight = 1.2f.em),
    )
}
