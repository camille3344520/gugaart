package com.gugaart.ui.screens.detail

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.OutlineTag
import com.gugaart.ui.data.EmbySourceRepository
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.OtherServerHealth
import com.gugaart.ui.data.OtherServerProgress
import com.gugaart.ui.data.ServerSearchState
import com.gugaart.ui.data.PlaySource
import com.gugaart.ui.data.SourceKind
import com.gugaart.ui.data.SourceRepository
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.VersionPick
import com.gugaart.ui.data.VersionPickStore
import com.gugaart.ui.data.defaultSource
import com.gugaart.ui.data.pickMatchLevel
import com.gugaart.ui.data.playSourceSpecLine
import com.gugaart.ui.player.AvCaps
import com.gugaart.ui.player.DeviceAv
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlaybackSettings
import com.gugugaga.app.player.StrmSettings
import com.gugugaga.app.player.detailPrefetchPrefs
import com.gugugaga.app.player.primaryEngineStep
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.CancellationException














val LocalSourceRepository = staticCompositionLocalOf<SourceRepository?> { null }


internal fun sameSource(a: PlaySource, b: PlaySource): Boolean {
    if (a.itemId != b.itemId) return false
    val ids = a.mediaSource.id.isNotEmpty() || b.mediaSource.id.isNotEmpty()
    if (if (ids) a.mediaSource.id != b.mediaSource.id else a.mediaSource != b.mediaSource) return false
    return a.serverId == b.serverId || (a.kind != SourceKind.OtherServer && b.kind != SourceKind.OtherServer)
}


fun sourceTitle(s: PlaySource, caps: AvCaps? = DeviceAv.caps): String =
    s.mediaSource.name?.trim()?.takeIf { it.isNotEmpty() }
        ?: playSourceSpecLine(s, caps).substringBefore(" · ").takeIf { it.isNotEmpty() }
        ?: "默认版本"






data class SourceRowText(
    val title: String,
    val spec: String,
    val duplicate: Boolean,
    val recommended: Boolean,
    val server: String? = null,
    val offline: Boolean = false,
)


fun sourceSpecLine(s: PlaySource, caps: AvCaps? = DeviceAv.caps): String {
    val spec = playSourceSpecLine(s, caps)
    val ms = s.latencyMs?.takeIf { s.kind == SourceKind.OtherServer } ?: return spec
    return if (spec.isEmpty()) "$ms ms" else "$spec · $ms ms"
}


fun serverMissWord(p: OtherServerProgress): String? = when (p.state) {
    ServerSearchState.Searching -> null
    ServerSearchState.Found -> "没有这部片".takeIf { p.found == 0 }
    ServerSearchState.NotFound -> "没有这部片"
    ServerSearchState.Offline -> "连不上"
    ServerSearchState.TimedOut -> "无应答"
    ServerSearchState.NeedsLogin -> "要重新登录"
}





data class SourceProgressText(val searching: List<String>, val summary: String?)

fun sourceProgressText(servers: List<OtherServerProgress>): SourceProgressText = SourceProgressText(
    searching = servers.filter { it.state == ServerSearchState.Searching }.map { "正在查询 ${it.server.name}…" },
    summary = servers.mapNotNull { p -> serverMissWord(p)?.let { "${p.server.name} $it" } }.joinToString(" · ").takeIf { it.isNotEmpty() },
)






@Stable
class SourcesState(
    val itemId: String,
    private val providerIds: Map<String, String?>,
    private val store: VersionPickStore?,
    private val currentServerId: String?,
    initial: List<PlaySource> = emptyList(),
    private val caps: () -> AvCaps? = { DeviceAv.caps },
    private val maxBitrateBps: () -> Long? = { null },
) {

    var sources: List<PlaySource> by mutableStateOf(initial)
        private set





    var servers: List<OtherServerProgress> by mutableStateOf(emptyList())
        private set


    fun progress(list: List<OtherServerProgress>) {
        if (list != servers) servers = list
    }


    var health: Map<String, OtherServerHealth> by mutableStateOf(emptyMap())


    val hasOtherServers: Boolean get() = sources.any { it.kind == SourceKind.OtherServer }


    val crossServer: Boolean get() = servers.isNotEmpty() || hasOtherServers

    val sectionTitle: String get() = if (crossServer) "源" else "版本"

    val sectionEnglish: String get() = if (crossServer) "SOURCES" else "VERSIONS"


    val progressText: SourceProgressText get() = sourceProgressText(servers)


    private var chosen: PlaySource? by mutableStateOf(null)


    private val stored: VersionPick? = store?.pickFor(providerIds)


    val userPicked: Boolean by derivedStateOf {
        chosen?.let { c -> sources.any { sameSource(it, c) } } == true ||
            (stored != null && sources.any { pickMatchLevel(stored, it) > 0 })
    }


    val selected: PlaySource? by derivedStateOf {
        chosen?.let { c -> sources.firstOrNull { sameSource(it, c) } }
            ?: defaultSource(sources, pick = stored, caps = caps(), maxBitrateBps = maxBitrateBps(), currentServerId = currentServerId)
    }

    fun isSelected(s: PlaySource): Boolean = selected?.let { sameSource(it, s) } == true


    fun isRecommended(s: PlaySource): Boolean = sources.size > 1 && !userPicked && isSelected(s)


    fun rowText(s: PlaySource): SourceRowText {
        val title = sourceTitle(s, caps())
        val server = if (hasOtherServers) s.serverName.trim().ifEmpty { if (s.kind == SourceKind.OtherServer) "别的服务器" else "本台" } else null
        val h = health[s.serverId]
        return SourceRowText(
            if (server != null) "$server · $title" else title,
            sourceSpecLine(s, caps()),
            s.kind == SourceKind.Duplicate,
            isRecommended(s),
            server,
            offline = server != null && (h == OtherServerHealth.Offline || h == OtherServerHealth.NeedsLogin),
        )
    }


    fun pick(s: PlaySource) {
        chosen = s
        store?.remember(providerIds, s)
    }






    fun merge(fetched: List<PlaySource>, replace: Boolean = true) {
        if (fetched.isEmpty()) return
        val out = sources.toMutableList()
        for (f in fetched) {
            val i = out.indexOfFirst { sameSource(it, f) }
            when {
                i >= 0 -> if (replace) out[i] = f
                f.kind == SourceKind.OtherServer -> out += f
                else -> out.indexOfFirst { it.kind == SourceKind.OtherServer }.let { at -> if (at < 0) out += f else out.add(at, f) }
            }
        }
        if (out != sources) sources = out
    }





    fun playRoute(resumeMs: Long?, audio: Int? = null, subtitle: Int? = null): Route.Play {
        val s = selected ?: return Route.Play(itemId, startMs = resumeMs, audio = audio, subtitle = subtitle)
        if (s.kind == SourceKind.OtherServer) {



            val ownPage = s.serverId == currentServerId && s.itemId == com.gugaart.ui.data.RemoteRef.plain(itemId)
            com.gugaart.ui.player.RemotePlay.handOff(
                com.gugaart.ui.player.RemoteHandoff(itemId, s.serverId, s.serverName, s.itemId, s.mediaSource.id.takeIf { it.isNotEmpty() }, startMs = if (ownPage) resumeMs else null),
            )
            return Route.Play(itemId)
        }
        val same = s.itemId == itemId
        val choose = sources.size > 1 || !same
        return Route.Play(
            s.itemId,
            mediaSourceId = s.mediaSource.id.takeIf { it.isNotEmpty() && choose },
            startMs = if (same) resumeMs else null,
            audio = audio,
            subtitle = subtitle,
        )
    }
}


fun ownSources(itemId: String, own: List<MediaSourceInfo>, serverId: String, serverName: String, kind: SourceKind = SourceKind.SameItem): List<PlaySource> =
    own.map { PlaySource(serverId, serverName, itemId, it, kind) }

private fun typeOf(kind: Kind): String? = when (kind) {
    Kind.Movie -> "Movie"
    Kind.Episode -> "Episode"
    else -> null
}


private fun AppGraph.sourcePrefs(itemId: String, mediaSourceId: String): PlaybackPrefs? {
    val platform = deps.player ?: return null
    val json = settings.value
    val playback = PlaybackSettings.of(json)
    val step = primaryEngineStep(playback.engine, platform, null, mediaSourceId, null, playback.audioLangs) ?: return null
    return detailPrefetchPrefs(itemId, mediaSourceId, step.engine, playback, StrmSettings.of(json))
}


@Composable
fun rememberSourceRepository(): SourceRepository? {
    LocalSourceRepository.current?.let { return it }
    val g = LocalGraph.current

    val browse = com.gugaart.ui.data.LocalBrowseServer.current
    if (browse != null) {
        val c = browse.client ?: return null
        return remember(browse.serverId, c) {
            com.gugaart.ui.data.RemoteOwnSources(EmbySourceRepository(c, browse.serverId, browse.name, prefs = { id: String, ms: String -> g.sourcePrefs(id, ms) }))
        }
    }
    val session = g.session.session.collectAsState().value ?: return null
    return remember(session) {
        val prefs = { id: String, ms: String -> g.sourcePrefs(id, ms) }
        val local = EmbySourceRepository(session.client, session.serverId, session.serverName, prefs = prefs)

        com.gugaart.ui.data.CrossServerSourceRepository(
            local, session.client,
            com.gugaart.ui.data.OtherServerSourceFinder(com.gugaart.ui.data.OtherServers.poolFor(g), prefs),
        )
    }
}


@Composable
fun rememberSourcesState(movie: Title): SourcesState =
    rememberSourcesState(movie.id, typeOf(movie.kind), movie.providerIds, movie.sources, movie.name)





@Composable
fun rememberSourcesState(routeItemId: String, type: String?, providerIds: Map<String, String?>, own: List<MediaSourceInfo>, name: String = ""): SourcesState {
    val g = LocalGraph.current
    val session = g.session.session.collectAsState().value

    val browse = com.gugaart.ui.data.LocalBrowseServer.current
    val itemId = com.gugaart.ui.data.RemoteRef.plain(routeItemId)
    val stateId = if (browse != null) com.gugaart.ui.data.RemoteRef.encode(browse.serverId, itemId) else routeItemId
    val serverId = browse?.serverId ?: session?.serverId.orEmpty()
    val serverName = browse?.name ?: session?.serverName.orEmpty()
    val ownKind = if (browse != null) SourceKind.OtherServer else SourceKind.SameItem
    val repo = rememberSourceRepository()


    val rev = com.gugaart.ui.data.ItemRevisions.of(itemId)
    val state = remember(itemId, serverId, com.gugaart.ui.data.providerKeyOf(providerIds), rev) {
        SourcesState(
            stateId, providerIds, VersionPickStore(g.deps.local), serverId,
            initial = ownSources(itemId, own, serverId, serverName, ownKind),
            maxBitrateBps = { PlaybackSettings.of(g.settings.value).maxBitrateMbps.takeIf { it > 0 }?.let { (it * 1_000_000).toLong() } },
        )
    }
    LaunchedEffect(state, own) { state.merge(ownSources(itemId, own, serverId, serverName, ownKind), replace = false) }

    LaunchedEffect(state) { com.gugaart.ui.data.OtherServers.poolFor(g).health.collect { state.health = it } }
    LaunchedEffect(state, repo, providerIds) {
        if (repo == null) return@LaunchedEffect
        val item = BaseItemDto(id = itemId, name = name, type = type, mediaSources = own, providerIds = providerIds)

        try {
            repo.search(item).collect { r ->
                state.merge(r.sources)
                state.progress(r.servers)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }
    return state
}





@Composable
fun SourceTags(row: SourceRowText, size: TextUnit, line: Dp, modifier: Modifier = Modifier, onInk: Boolean = false, gap: Dp = 6.dp, leadingGap: Boolean = true) {
    if (!row.recommended && !row.duplicate) return
    val colors = Guga.colors
    Row(modifier.padding(start = if (leadingGap) gap else 0.dp), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        if (row.recommended) OutlineTag("推荐", size, line, if (onInk) GugaColors.SEAL_ON_INK else colors.spot, Modifier.testTag("source-tag-recommended"))
        if (row.duplicate) OutlineTag("另一份文件", size, line, if (onInk) colors.onInk.copy(alpha = 0.72f) else colors.dim, Modifier.testTag("source-tag-duplicate"))
    }
}





@Composable
fun SourceDot(row: SourceRowText, size: Dp, modifier: Modifier = Modifier, onInk: Boolean = false, gap: Dp = size) {
    if (row.server == null) return
    val colors = Guga.colors
    val ink = if (onInk) colors.onInk else colors.ink
    Box(modifier.padding(end = gap).size(size).background(if (row.offline) ink.copy(alpha = 0.32f) else colors.online, CircleShape).testTag(if (row.offline) "source-dot-off" else "source-dot"))
}






@Composable
fun SourceProgress(state: SourcesState, text: TextUnit, dot: Dp, modifier: Modifier = Modifier, lineGap: Dp = 4.dp) {
    val p = state.progressText
    if (p.searching.isEmpty() && p.summary == null) return
    val colors = Guga.colors
    val breathing = p.searching.isNotEmpty() && !LocalMotionPrefs.current.reducedMotion
    val pulse = if (breathing) {
        val t = rememberInfiniteTransition(label = "source-search-pulse")
        t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "source-search-alpha").value
    } else 1f
    Column(modifier.testTag("source-progress"), verticalArrangement = Arrangement.spacedBy(lineGap)) {
        for (line in p.searching) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(end = dot).size(dot).alpha(pulse).background(colors.ink.copy(alpha = 0.5f), CircleShape))
                BasicText(line, Modifier.testTag("source-searching"), style = Guga.song(text, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        p.summary?.let { BasicText(it, Modifier.testTag("source-missed"), style = Guga.song(text, color = colors.faint), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    }
}
