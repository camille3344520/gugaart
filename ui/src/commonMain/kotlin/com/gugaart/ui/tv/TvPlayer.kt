package com.gugaart.ui.tv

import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.theme.PressSpec
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.tv.player.TvPlayerScreen
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerSlots





@Composable
fun TvPlayer(play: PlaySession, danmaku: PlayerDanmaku, slots: PlayerSlots) {
    TvPlayerScreen(play, danmaku, slots)
    PageLeaves()
}





@Composable
private fun PageLeaves() {
    val picture = remember { arrayOf(null as GraphicsLayer?) }
    val tv = LocalWideNav.current.tv
    var on by remember { mutableStateOf(tv.pagesPicture.also { picture[0] = it }?.let { it.size.width > 0 } == true) }
    if (!on) return
    val ink = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        ink.animateTo(0f, tween(PressSpec.PLAY_MS))
        on = false
    }
    val page = picture[0] ?: return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = ink.value }.drawBehind { if (!page.isReleased) drawLayer(page) }.testTag("tv-page-leaves"))
}
