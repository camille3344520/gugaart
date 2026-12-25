package com.gugaart.ui.tv.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.TvBoxQuality
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayWait
import com.gugaart.ui.player.WaitKind
import com.gugaart.ui.tvbox.LIVE_SITE
import com.gugaart.ui.tvbox.PanPlace
import com.gugaart.ui.tvbox.TvBoxDetails
import com.gugaart.ui.tvbox.TvBoxEpisodeList
import com.gugaart.ui.tvbox.TvBoxLineKey
import com.gugaart.ui.tvbox.TvBoxLineKind
import com.gugaart.ui.tvbox.TvBoxLineNow
import com.gugaart.ui.tvbox.TvBoxLineTable
import com.gugaart.ui.tvbox.TvBoxPlaying
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.TvBoxTries
import com.gugaart.ui.tvbox.TvBoxWorks
import com.gugaart.ui.tvbox.pickTvBoxLine
import com.gugaart.ui.tvbox.rememberTvBoxLineTable
import com.gugaart.ui.tvbox.rememberTvBoxWork
import com.gugaart.ui.tvbox.switchTvBoxLine
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.core.resolutionLabel
import kotlinx.coroutines.delay










internal const val MAX_OTHERS = 5


private const val AUTO_MS = 15_000.0


private const val ARRIVED_MS = 4_000L


internal data class TvLineChoice(val key: TvBoxLineKey, val text: String)

private fun joined(vararg parts: String?): String = parts.filter { !it.isNullOrBlank() }.joinToString(" · ")


internal fun tvOtherLines(table: TvBoxLineTable, now: TvBoxLineKey?, max: Int = MAX_OTHERS): List<TvLineChoice> {
    val here = now?.let { k -> table.order.firstOrNull { k in it.second }?.first }
    return table.order.asSequence().map { it.first }.filter { it != here }.mapNotNull { site ->
        val row = table.rows.firstOrNull { it.id == "site:$site" }
        if (row != null) return@mapNotNull row.key?.takeIf { !row.dead }?.let { TvLineChoice(it, joined(row.name, row.note)) }

        val at = table.all.indexOfFirst { it.id == "head:$site" }
        if (at < 0) return@mapNotNull null
        val best = table.all.drop(at + 1).takeWhile { it.kind == TvBoxLineKind.Line }.firstOrNull { !it.dead } ?: return@mapNotNull null
        best.key?.let { TvLineChoice(it, joined(table.all[at].name, best.note.ifEmpty { TvBoxQuality.label(TvBoxQuality.tier(best.name)) ?: best.name })) }
    }.take(max).toList()
}


internal fun tvHasLines(itemId: String): Boolean {
    val ref = TvBoxRef.parse(itemId) ?: return false
    return (ref.no != null || ref.episode != null) && PanPlace.parse(ref.site) == null && !ref.site.startsWith(LIVE_SITE)
}


@Stable
internal class LineMemo {

    var asked: TvBoxLineKey? by mutableStateOf(null)


    var picked: TvBoxLineKey? = null


    var settled: TvBoxLineKey? by mutableStateOf(null)


    var autoAt = Double.NEGATIVE_INFINITY

    var arrived: String? by mutableStateOf(null)
}


@Stable
internal class TvPanelLines(
    val work: TvBoxRef,

    val list: TvBoxEpisodeList,
    val status: Map<com.gugaart.tvbox.SpiderPan, Boolean>?,
    val table: TvBoxLineTable,

    val current: String?,
    val others: List<TvLineChoice>,

    val full: String?,

    val steady: Boolean,

    val several: Boolean,
    private val memo: LineMemo,
    private val play: PlaySession,
    private val g: AppGraph,
) {

    val arrived: String? get() = memo.arrived


    val justChanged: Boolean get() = PlayerTime.now() - memo.autoAt < AUTO_MS


    fun switch(key: TvBoxLineKey): Boolean {
        if (!switchTvBoxLine(play, work, key)) return false
        memo.picked = key
        if (!steady || key != memo.settled) memo.asked = key
        return true
    }


    fun auto(): Boolean = switchTvBoxLine(play, work, null)


    fun openShare(key: TvBoxLineKey): Boolean {
        val c = list.line(key)?.takeIf { it.share != null } ?: return false
        pickTvBoxLine(g, work, c)
        return true
    }
}




@Composable
internal fun rememberTvPanelLines(play: PlaySession, snap: PlayerSnapshot, wait: PlayWait, g: AppGraph, active: Boolean): TvPanelLines? {
    val id = snap.itemId
    val ref = remember(id) { if (tvHasLines(id)) TvBoxRef.parse(id) else null } ?: return null
    val work = ref.item
    val memo = remember(id) { LineMemo() }
    val tries = TvBoxTries.now?.takeIf { it.itemId == id }
    val steady = snap.phase == PlayPhase.Ready && snap.switching == null && wait.kind != WaitKind.Opening

    val playing = remember(id, snap.resolved, snap.phase, snap.switching, tries) { TvBoxPlaying.of(id) }
    val playingKey = playing?.let { TvBoxLineKey(it.source.item.routeId, it.line) }


    var wanted by remember(work) { mutableStateOf(false) }
    if (!wanted && (active || steady || snap.phase == PlayPhase.Error)) wanted = true
    var main by remember(work) { mutableStateOf<TvVodDetail?>(null) }
    if (main == null) main = remember(work, snap.phase, snap.item, tries, active) {

        TvBoxDetails.get(work) ?: TvBoxWorks.alternatives(work).firstNotNullOfOrNull(TvBoxDetails::get)?.copy(lines = emptyList())
    }
    val detail = main
    val st = if (wanted && detail != null) rememberTvBoxWork(ref, detail) else null

    val quality = if (steady) resolutionLabel(snap.videoSize?.width, snap.videoSize?.height).ifEmpty { null } else null

    val shown = if (snap.phase == PlayPhase.Ready) memo.settled ?: playingKey.takeIf { steady } else null

    val table = if (active && st != null) {
        rememberTvBoxLineTable(st, playing?.episodeNo ?: ref.no, shown?.let { TvBoxLineNow(it, quality) }, siteName = SITE_NAME)
            .let { t -> if (ref.no != null) t else remember(t, work) { ownSite(t, work) } }
    } else {
        TvBoxLineTable.EMPTY
    }
    val list = st?.list ?: TvBoxEpisodeList.EMPTY

    fun siteOf(k: TvBoxLineKey): String? = TvBoxRef.parse(k.source)?.let(TvBoxWorks::siteName)?.ifBlank { null }
    fun flagOf(k: TvBoxLineKey): String? = TvBoxRef.parse(k.source)?.let(TvBoxDetails::get)?.lines?.getOrNull(k.line)?.flag?.trim()?.ifEmpty { null }
    fun qualityOf(k: TvBoxLineKey): String? = quality?.takeIf { k == playingKey } ?: list.line(k)?.let { TvBoxQuality.label(it.tier) }
    fun text(k: TvBoxLineKey): String = joined(siteOf(k) ?: flagOf(k), qualityOf(k))

    val asked = memo.asked
    val trying = if (steady || tries == null) null else TvBoxTries.lines.lastOrNull()?.key?.let { k -> list.lines.firstOrNull { TvBoxTries.key(it.key) == k }?.key }
    val current = when {
        asked != null -> text(asked)
        trying != null -> text(trying)
        !steady && tries != null -> tries.line
        playingKey != null -> text(playingKey)
        else -> null
    }?.ifEmpty { null }

    val others = remember(table, shown, asked, trying, playingKey) { tvOtherLines(table, asked ?: shown ?: trying ?: playingKey) }
    val full = playingKey?.takeIf { steady }?.let { k ->
        val flag = flagOf(k)

        joined(siteOf(k), flag, quality ?: qualityOf(k)?.takeIf { flag == null || TvBoxQuality.tier(flag) == 1 })
    }?.ifEmpty { null }
    val several = remember(id, snap.phase, tries, list) { knownLines(work, own = ref.no == null) > 1 }

    LaunchedEffect(memo, steady, playingKey) {
        memo.arrived = null
        if (!steady || playingKey == null) return@LaunchedEffect
        val was = memo.settled
        val mine = playingKey == memo.picked
        memo.settled = playingKey
        memo.asked = null
        if (!mine && (if (was == null) playing.switches > 0 else was != playingKey)) memo.autoAt = PlayerTime.now()
        if (was != null && was != playingKey) {
            memo.arrived = text(playingKey)
            delay(ARRIVED_MS)
            memo.arrived = null
        }
    }
    return TvPanelLines(work, list, st?.status, table, current, others, full, steady, several, memo, play, g)
}


private fun knownLines(work: TvBoxRef, own: Boolean): Int =
    (if (own) listOf(work) else listOf(work) + TvBoxWorks.alternatives(work)).sumOf { TvBoxDetails.get(it)?.lines?.size ?: 1 }

private fun ownSite(t: TvBoxLineTable, work: TvBoxRef): TvBoxLineTable {
    val mine = t.order.filter { o -> o.second.any { it.source == work.routeId } }
    val keys = mine.flatMap { it.second }.toSet()
    val all = t.all.filter { r -> r.key in keys || mine.any { "head:${it.first}" == r.id } }
    return TvBoxLineTable(t.rows.filter { it.kind == TvBoxLineKind.Auto } + all, all, emptyList(), mine.size, keys.size, direct = true, order = mine)
}


private val SITE_NAME: (String) -> String = { it }
