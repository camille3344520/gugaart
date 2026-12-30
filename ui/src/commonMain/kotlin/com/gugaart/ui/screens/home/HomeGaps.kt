package com.gugaart.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.hatch
import com.gugaart.ui.theme.Guga







@Immutable
class HomeRetry(val busy: Boolean, val go: () -> Unit)


@Composable
fun rememberHomeRetry(refreshing: Boolean, onRetry: () -> Unit): HomeRetry {
    var busy by remember { mutableStateOf(false) }
    val again by rememberUpdatedState(onRetry)
    LaunchedEffect(refreshing) { if (!refreshing) busy = false }
    return remember(busy) {
        HomeRetry(busy) {
            if (!busy) {
                busy = true
                again()
            }
        }
    }
}


internal fun staleNote(gap: HomeGap?, busy: Boolean): String? = if (gap != HomeGap.Failed) null else if (busy) RETRYING else "未更新 · 重试"


internal fun staleLink(busy: Boolean): String? = RETRY.takeIf { !busy }

internal const val GAP_FAILED = "加载失败"
internal const val RETRY = "重试"
internal const val RETRYING = "正在重试…"


@Composable
internal fun Modifier.gapPlate(): Modifier {
    val line = Guga.colors.line
    return clipToBounds().drawBehind { hatch(line.copy(alpha = 0.10f), 7.dp.toPx(), 1.dp.toPx()) }
}




@Composable
internal fun RetrySlot(style: TextStyle, pad: Dp = 0.dp, button: @Composable () -> Unit) {
    Box {
        BasicText(RETRY, Modifier.padding(horizontal = pad).clearAndSetSemantics { }, style = style.copy(color = Color.Transparent), maxLines = 1)
        Box(Modifier.matchParentSize().wrapContentSize(Alignment.CenterStart, unbounded = true)) { button() }
    }
}


@Composable
internal fun PhoneGap(row: String, gap: HomeGap, retry: HomeRetry, card: Dp, space: Dp, wide: Boolean, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val type = Guga.type
    val shape = if (wide) 16f / 9f else 2f / 3f
    val margin = Guga.dimens.margin
    Column(modifier.fillMaxWidth().testTag("home-gap-$row")) {
        if (gap == HomeGap.Failed) {
            Row(
                Modifier.padding(horizontal = margin).fillMaxWidth().height(card / shape).gapPlate(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            ) {
                BasicText(GAP_FAILED, style = Guga.song(type.caption, color = colors.dim), maxLines = 1)
                RetrySlot(Guga.song(14.sp, FontWeight.Bold)) { TextLink(if (retry.busy) RETRYING else RETRY, retry.go, Modifier.testTag("home-gap-retry")) }
            }
        } else {

            Box(Modifier.fillMaxWidth().height(card / shape).clipToBounds()) {
                Row(Modifier.padding(start = margin), horizontalArrangement = Arrangement.spacedBy(space)) { repeat(GAP_CARDS) { Skeleton(Modifier.width(card).aspectRatio(shape)) } }
            }
        }

        val none = Color.Transparent
        if (wide) {
            BasicText(" ", Modifier.padding(top = 8.dp), style = Guga.song(type.caption * 1.12f, FontWeight.Bold, none))
            BasicText(" ", Modifier.padding(top = 2.dp), style = Guga.song(type.kicker * 1.05f, color = none))
        } else {
            BasicText(" \n ", Modifier.padding(top = 9.dp), style = Guga.song(type.caption * 1.12f, FontWeight.Bold, none, lineHeight = type.caption * 1.5f))
            BasicText(" ", Modifier.padding(top = 3.dp), style = Guga.note(type.fine * 1.1f, none))
        }
    }
}


private const val GAP_CARDS = 3
