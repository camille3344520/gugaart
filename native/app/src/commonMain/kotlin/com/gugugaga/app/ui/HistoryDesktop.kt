package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.GuguTheme











@Composable
internal fun DesktopHistoryHeader(count: Int?, tabs: (@Composable () -> Unit)?, trailing: (@Composable RowScope.() -> Unit)?) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(top = d.space4, bottom = d.space4).testTag("history-header")) {
        Column(Modifier.align(Alignment.CenterStart), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                "记录", weight = FontWeight.Bold, size = remSp(2f), maxLines = 1,
                style = GuguTheme.type.heading.copy(letterSpacing = (-0.02f).em, lineHeight = 1.2f.em),
            )
            if (count != null) Text("共 $count 条", Modifier.testTag("history-count"), style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.SemiBold, maxLines = 1)
        }
        if (tabs != null) Box(Modifier.align(Alignment.Center)) { tabs() }
        if (trailing != null) Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.CenterVertically, content = trailing)
    }
}





@Composable
internal fun DesktopRowActions(
    playable: Boolean,
    resume: Boolean,
    onPlay: () -> Unit,
    menuOpen: Boolean,
    onMore: () -> Unit,
    anchor: SceneAnchor,
    id: String,
    modifier: Modifier = Modifier,

    circle: androidx.compose.ui.unit.Dp? = null,
) {
    Row(
        modifier.padding(end = 6.dp, bottom = 14.dp).testTag("hrow-actions-$id"),
        horizontalArrangement = Arrangement.spacedBy(ROW_ACTION_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (playable) IconButton(GuguIcon.Play, if (resume) "继续播放" else "播放", onPlay, size = ButtonSize.Sm, sizeOverride = circle, modifier = Modifier.testTag("hrow-play-$id"))
        IconButton(GuguIcon.Ellipsis, "更多操作", onMore, Modifier.sceneAnchor(anchor).testTag("hrow-more-$id"), size = ButtonSize.Sm, sizeOverride = circle, pressed = menuOpen)
    }
}
