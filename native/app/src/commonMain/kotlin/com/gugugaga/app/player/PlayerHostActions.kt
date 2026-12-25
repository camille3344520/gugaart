package com.gugugaga.app.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.components.ToastTone
import kotlinx.coroutines.launch











@Composable
fun rememberScreenshotAction(snap: PlayerSnapshot): (() -> Unit)? {
    val g = LocalGraph.current
    val shots = g.deps.player?.screenshots ?: return null
    if (snap.phase != PlayPhase.Ready) return null
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    return {
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    val where = shots.save()
                    g.toasts.show("已保存截图", where, ToastTone.Success)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    g.toasts.show("截图失败", e.message?.take(120), ToastTone.Danger)
                } finally {
                    busy = false
                }
            }
        }
    }
}





@Composable
fun rememberCopyPlayInfo(controller: PlayController, snap: PlayerSnapshot, debugOn: Boolean): (() -> Unit)? {
    val g = LocalGraph.current
    val copy = g.deps.copyText ?: return null
    val scope = rememberCoroutineScope()
    return {
        scope.launch {

            val debug = if (debugOn) runCatching { controller.debug() }.getOrNull() else null
            copy(playInfoText(snap, debug))
            g.toasts.show("播放信息已复制", "只有引擎、来源与画质，不含链接与令牌", ToastTone.Success)
        }
    }
}


@Composable
fun rememberExternalPlayers(platform: PlayerPlatform? = LocalGraph.current.deps.player): List<ExternalPlayerInfo> {
    val bridge = platform?.externalPlayers ?: return emptyList()
    val list by produceState(emptyList<ExternalPlayerInfo>(), bridge) {
        value = runCatching { bridge.list() }.getOrDefault(emptyList())
    }
    return list
}





@Composable
fun rememberExternalPick(controller: PlayController, snap: PlayerSnapshot): ((ExternalPlayerInfo) -> Unit)? {
    if (!snap.canExternal) return null
    val g = LocalGraph.current
    return { player ->

        g.settings.patch("playback", "externalPlayerId" to kotlinx.serialization.json.JsonPrimitive(player.id))
        controller.openExternalNow()
    }
}





@Composable
fun rememberChapterThumb(itemId: String): ((com.gugugaga.core.ChapterEntry) -> String?)? {
    val ctx = com.gugugaga.app.ui.rememberUrlContext() ?: return null
    return remember(ctx, itemId) {
        { c: com.gugugaga.core.ChapterEntry ->
            c.imageTag?.takeIf { it.isNotEmpty() }?.let {
                com.gugugaga.core.chapterImageUrl(ctx, itemId, c.sourceIndex, it, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Chapter))
            }
        }
    }
}