package com.gugugaga.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import com.gugugaga.app.AppGraph
import com.gugugaga.app.net.detectSystemProxy
import com.gugugaga.app.player.MEDIA_PRELOAD_DWELL_MS
import com.gugugaga.app.player.MediaPreloadPlanner
import com.gugugaga.app.player.MediaPreloads
import com.gugugaga.core.EmbyClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.gugugaga.app.model.DetailKind
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.detailKindOf
import com.gugugaga.app.model.resumeMs
import com.gugugaga.app.player.EmbyPlayerClient
import com.gugugaga.app.player.PlaybackSettings
import com.gugugaga.app.player.StrmSettings
import com.gugugaga.app.player.detailPrefetchPrefs
import com.gugugaga.app.player.primaryEngineStep
import com.gugugaga.core.BaseItemDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


private val PREFETCHABLE_KINDS = setOf(DetailKind.Movie, DetailKind.Episode, DetailKind.Video)






private const val RELEASE_GRACE_MS = 1_500L











@Composable
fun PlaybackPrefetchEffect(target: BaseItemDto?, selection: PlaySelection) {
    val g = LocalGraph.current
    val session = rememberSession()
    val settings by g.settings.state.collectAsState()
    val platform = g.deps.player
    val wanted = g.playbackPrefetchEnabled && target != null && detailKindOf(target) in PREFETCHABLE_KINDS &&
        target.locationType != "Virtual" && selection.audio == null && selection.subtitle == null
    val itemId = target?.id
    val identity = session?.identity
    DisposableEffect(wanted, itemId, identity, selection.mediaSourceId, settings) {
        val lease = if (wanted && session != null && platform != null && itemId != null && identity != null) {
            val playback = PlaybackSettings.of(settings)


            val step = primaryEngineStep(playback.engine, platform, target, selection.mediaSourceId, selection.audio, playback.audioLangs)
            if (step == null) {
                null
            } else {
                val prefs = detailPrefetchPrefs(itemId, selection.mediaSourceId, step.engine, playback, StrmSettings.of(settings))
                g.playbackPrefetch.prefetch(identity, EmbyPlayerClient(session.client), prefs, platform.caps(step.engine))
            }
        } else {
            null
        }
        onDispose {
            if (lease != null) {
                g.scope.launch {
                    delay(RELEASE_GRACE_MS)
                    lease.release()
                }
            }
        }
    }
}







internal fun AppGraph.mediaPreloadPlanner(client: EmbyClient, identity: String): MediaPreloadPlanner? {
    val platform = deps.player ?: return null
    val pc = EmbyPlayerClient(client)
    return MediaPreloadPlanner(
        client = pc,
        platform = platform,
        playback = { PlaybackSettings.of(settings.value) },
        strm = { StrmSettings.of(settings.value) },
        systemProxy = { withContext(Dispatchers.Default) { detectSystemProxy() } },
        redirects = strmRedirects,
        answer = { p, caps -> playbackPrefetch.peek(identity, p, caps) ?: pc.preparePlayback(p, caps) },
        log = { line -> log.add("perf", line) },
    )
}







@Composable
fun MediaPreloadEffect(target: BaseItemDto?, selection: PlaySelection) {

    val startMs = target?.let(::preloadStartOf) ?: -1L
    val g = LocalGraph.current
    val session = rememberSession()
    val wanted = target != null && detailKindOf(target) in PREFETCHABLE_KINDS && target.locationType != "Virtual" &&
        selection.audio == null && selection.subtitle == null && g.deps.player?.preloader != null
    val itemId = target?.id
    DisposableEffect(wanted, itemId, session?.identity, selection.mediaSourceId, startMs) {
        val planner = if (wanted && session != null) g.mediaPreloadPlanner(session.client, session.identity) else null
        val lease = if (planner != null && itemId != null) {
            g.mediaPreloads.hold(g.mediaPreloads.keyOf(itemId, selection.mediaSourceId, startMs), MEDIA_PRELOAD_DWELL_MS) {
                planner.plan(itemId, selection.mediaSourceId, startMs)
            }
        } else {
            null
        }
        onDispose { lease?.release() }
    }
}






@Composable
fun Modifier.preloadWhileFocused(item: BaseItemDto): Modifier {
    val g = LocalGraph.current
    val session = rememberSession()
    val playable = item.type in setOf("Movie", "Episode", "Video") && item.locationType != "Virtual"
    val lease = remember(item.id) { arrayOfNulls<MediaPreloads.Lease>(1) }
    DisposableEffect(item.id) {
        onDispose {
            lease[0]?.release()
            lease[0] = null
        }
    }
    if (!playable || session == null || g.deps.player?.preloader == null) return this
    return onFocusChanged { f ->
        if (f.hasFocus) {
            if (lease[0] == null) {
                val planner = g.mediaPreloadPlanner(session.client, session.identity)
                val start = preloadStartOf(item)
                lease[0] = planner?.let { p -> g.mediaPreloads.hold(g.mediaPreloads.keyOf(item.id, null, start), MEDIA_PRELOAD_DWELL_MS) { p.plan(item.id, null, start) } }
            }
        } else {
            lease[0]?.release()
            lease[0] = null
        }
    }
}


internal fun preloadStartOf(item: BaseItemDto): Long = resumeMs(item).takeIf { it > 0 } ?: -1L
