package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch





internal object PictureShot {
    const val WORD = "截图"
    const val SAVED = "已保存截图"
    const val FAILED = "截图失败"
    const val LOADING = "画面加载中，暂时无法截图"


    private var busy = false

    fun take(g: AppGraph, play: PlaySession) {
        val shots = play.platform.screenshots ?: return

        if (busy || play.reopening) return
        when (play.controller.value.phase) {
            PlayPhase.Ready -> Unit

            PlayPhase.Preparing, PlayPhase.Loading -> return play.flash(LOADING)
            else -> return
        }
        busy = true
        g.scope.launch {
            val line = try {
                shots.save()
                SAVED
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                FAILED
            } finally {
                busy = false
            }
            play.flash(line)
        }
    }
}


@Composable
internal fun rememberPictureShot(play: PlaySession): (() -> Unit)? {
    val g = LocalGraph.current
    if (play.platform.screenshots == null || !rememberPictureTools(play, early = true)) return null
    return { PictureShot.take(g, play) }
}


@Composable
internal fun CopyPlayInfo(play: PlaySession) {
    val g = LocalGraph.current
    val copy = g.deps.copyText ?: return
    PanelLink("复制播放信息") {
        g.scope.launch {
            val debug = runCatching { play.controller.debug() }.getOrNull()
            val snap = play.controller.value
            val text = copiedPlayInfo(snap, debug, secret = PrivatePlay.covers(snap))

            val ok = runCatching { copy(text) }.isSuccess
            play.flash(if (ok) "播放信息已复制" else "复制失败")
        }
    }
}
