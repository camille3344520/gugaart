package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.theme.UiMode

/**
 * 只听声音（2.2，安卓手机 / iPhone）：画面那一路关掉（不解码、不画），声音照放；锁屏、切到别的应用也接着放
 * （安卓壳看着 [on] 起一个媒体通知的前台服务；iPhone 本来就在后台放声音）。离开播放器就关。
 */
object AudioOnly {
    var on by mutableStateOf(false)
        private set

    fun set(value: Boolean) {
        on = value
    }
}

/** 引擎一换（或开关一动）就交给引擎；离开播放器关掉。 */
@Composable
fun RememberAudioOnlyApply(play: PlaySession) {
    val engine by play.controller.engineFlow.collectAsState()
    val on = AudioOnly.on
    LaunchedEffect(engine, on) { engine?.audioOnly?.set(on) }
    DisposableEffect(play) { onDispose { AudioOnly.set(false) } }
}

/** 这台、这个内核能不能只听声音：手机版式、引擎做得了。 */
@Composable
fun rememberAudioOnlyAvailable(play: PlaySession): Boolean {
    val engine by play.controller.engineFlow.collectAsState()
    return Guga.uiMode == UiMode.Phone && engine?.audioOnly != null
}

/** 画面关着时盖在画面位置上的那一块：海报压暗 + 两行字。[caption] = false（控件出来了）时两行字先隐去，不和中间的播放键叠（v22c）。 */
@Composable
fun BoxScope.AudioOnlyCover(art: com.gugaart.ui.data.Art, caption: Boolean = true) {
    if (!AudioOnly.on) return
    val colors = Guga.colors
    Box(Modifier.matchParentSize().background(colors.paper).testTag("player-audio-only"), contentAlignment = Alignment.Center) {
        com.gugaart.ui.components.CoverImage(art.backdrop ?: art.thumb ?: art.poster, Modifier.matchParentSize(), alpha = 0.3f)
        androidx.compose.animation.AnimatedVisibility(caption, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("只听声音", style = Guga.song(22.sp, FontWeight.Bold))
                BasicText("锁屏、切走都接着放 · 音轨里打开画面", Modifier.padding(top = 8.dp), style = Guga.song(13.sp, color = colors.dim))
            }
        }
    }
}

/** 面板那一行：开 / 关，顺手说一句。 */
fun toggleAudioOnly(play: PlaySession) {
    AudioOnly.set(!AudioOnly.on)
    play.flash(if (AudioOnly.on) "只听声音 · 锁屏也接着放" else "画面已打开")
}
