package com.gugaart.ui.tv.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayerNoticeFlash
import com.gugaart.ui.subtitle.AutoBestFlash








@Composable
internal fun BoxScope.TvPlayerNotice(play: PlaySession, controls: Boolean, on: Boolean, opening: Boolean, left: Dp, top: Dp) {
    val cover = animateFloatAsState(if (opening) 1f else 0f, if (opening) snap() else tween(openingFadeMs() + AFTER_FADE_MS), label = "opening-cover")
    val covered by remember { derivedStateOf { cover.value > 0f } }
    Box(Modifier.align(Alignment.TopStart).padding(start = left, top = top)) {
        Box(if (on && !play.noticeShowing) Modifier else Modifier.alpha(0f).clearAndSetSemantics {}) {
            AutoBestFlash(play, controls = controls, scale = SCALE, tv = true, maxWidth = MAX_W)
        }
        PlayerNoticeFlash(play, SCALE, maxWidth = MAX_W, on = on, lines = true, opening = opening || covered)
    }
}


internal const val AFTER_FADE_MS = 80
private const val SCALE = 1.9f
private val MAX_W = 1100.dp
