package com.gugaart.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.data.ErrorKind
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.errorKindOf
import com.gugaart.ui.download.Downloads
import com.gugaart.ui.theme.Guga


fun showsOfflineWord(hasContent: Boolean, error: String?, online: Boolean): Boolean =
    hasContent && error != null && (!online || errorKindOf(error) == ErrorKind.Offline)


@Composable
fun OfflineWord(load: Load<*>, modifier: Modifier = Modifier, boxed: Boolean = false) {

    val net by Downloads.network.collectAsState()
    if (!showsOfflineWord(load.value != null, load.error, net.online)) return
    BasicText(
        "当前离线",
        modifier.testTag("offline-word").then(if (boxed) Modifier.background(Guga.colors.paper).padding(horizontal = 10.dp, vertical = 5.dp) else Modifier),
        style = Guga.song(Guga.type.caption, color = Guga.colors.dim),
    )
}
