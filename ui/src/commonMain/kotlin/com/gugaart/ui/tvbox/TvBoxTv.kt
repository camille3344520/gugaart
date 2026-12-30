package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.detail.tvMember










fun tvboxRailLabel(key: String, label: String): String = when (key) {
    "discover" -> "直播"
    "libs" -> "站点"
    "history" -> "记录"
    else -> label
}


@Composable
internal fun TvLineRow(key: String, number: String, name: String, note: String?, default: Boolean = false, dim: Boolean = false, spotNote: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = Guga.colors

    val groups = com.gugaart.ui.tv.detail.LocalTvGroups.current

    TvFocusable(onClick = onClick, modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(groups, key)), kind = TvFocusKind.Row, key = key, default = default, label = name, onLongClick = onLongClick) { focused ->
        val ink = if (focused) colors.onInk else if (dim) colors.faint else colors.ink
        Row(
            Modifier.fillMaxWidth().heightIn(min = 84.dp).drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(number, Modifier.width(86.dp), style = Guga.numeral(30.sp, if (focused) colors.onInk.copy(alpha = 0.6f) else colors.faint), maxLines = 1)
            BasicText(name, Modifier.weight(1f), style = Guga.song(30.sp, FontWeight.Black, ink, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) BasicText(note, Modifier.padding(start = 24.dp), style = Guga.song(22.sp, FontWeight.SemiBold, if (focused) colors.onInk.copy(alpha = 0.75f) else if (spotNote) colors.spot else colors.faint), maxLines = 1)
        }
    }
}
