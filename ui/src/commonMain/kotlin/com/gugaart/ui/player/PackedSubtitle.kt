package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.gugaart.ui.subtitle.MkvLine
import com.gugaart.ui.subtitle.MkvReader
import com.gugaart.ui.subtitle.ReadPlan
import com.gugaart.ui.subtitle.SubtitleSearchBoard
import com.gugaart.ui.subtitle.SubtitleTarget
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EngineId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map










object PackedSubtitle {

    var track: Long? by mutableStateOf(null)


    @kotlin.concurrent.Volatile
    var shown: Shown? = null
        internal set


    class Shown(val ass: Boolean, val header: ByteArray?, val lines: List<MkvLine>, val delayMs: Long) {

        fun at(positionMs: Long): List<MkvLine> {
            val t = positionMs - delayMs
            return lines.filter { t >= it.startMs && t < it.endMs }
        }
    }





    fun looksPacked(text: CharSequence): Boolean {
        if (text.length < 2 || text[0] != 'x') return false
        return when (val c = text[1]) {
            '\uFFFD', '\u0001' -> true

            '^', in '\u0680'..'\u06BF' -> text.drop(2).any { it == '\uFFFD' || (it < ' ' && it != '\n' && it != '\t') }
            else -> c < ' ' && c != '\n' && c != '\t'
        }
    }
}

private const val BEHIND_MS = 12_000L


private const val SOON_MS = 15_000L
private const val AHEAD_MS = 75_000L

private const val OPEN_TRIES = 8
private const val FIRST_WAIT_MS = 1_500L
private const val MAX_WAIT_MS = 20_000L


private data class PackedFile(val itemId: String, val url: String)


private fun planOf(play: PlaySession, g: AppGraph, snap: PlayerSnapshot): ReadPlan? {
    val r = snap.resolved ?: return null
    val item = snap.item ?: return null
    if (r.isHls) return null
    if (!com.gugaart.ui.tvbox.TvBoxRef.isTvBox(item.id)) {
        return SubtitleTarget.of(item, r.mediaSource, play.remote?.client ?: g.session.session.value?.client, r.strmTarget, r.remoteHeaders).read
    }
    val first = r.candidates.firstOrNull()
    val url = first?.url ?: r.url
    return if (url.startsWith("http")) ReadPlan(url, first?.headers ?: r.headers, viaEmby = false) else null
}


@Composable
internal fun DrawPackedSubtitles(play: PlaySession) {
    val g = LocalGraph.current
    LaunchedEffect(play) {
        var opened: Pair<PackedFile, MkvReader?>? = null
        try {
            combine(
                snapshotFlow { PackedSubtitle.track },
                play.controller.snapshot.map { s ->
                    s.resolved?.takeIf { s.engineId == EngineId.Exoplayer && s.phase == PlayPhase.Ready }?.let { PackedFile(s.itemId, it.url) }
                }.distinctUntilChanged(),
            ) { t, f -> if (t == null || f == null) null else t to f }.distinctUntilChanged().collectLatest { at ->
                PackedSubtitle.shown = null
                val (track, file) = at ?: return@collectLatest
                val reader = opened?.takeIf { it.first == file }?.second ?: openPatiently(
                    look = { planOf(play, g, play.controller.value)?.let { MkvReader.look(SubtitleSearchBoard.net(), it) } ?: MkvReader.Opening.Other },
                    again = { g.log.add("perf", "内嵌字幕没读回来，第 $it 次") },
                    givenUp = { play.flash("这条字幕没有读回来，「内核」换成 MPV 就有") },
                ) ?: return@collectLatest
                opened = file to reader
                followPacked(reader, track, { play.controller.clock.value.positionMs.toLong() }, { play.controller.value.subtitleDelayMs }) {
                    play.flash("这条字幕压缩过，EXO 读不出来，「内核」换成 MPV 就有")
                }
            }
        } finally {
            PackedSubtitle.shown = null
        }
    }
}





internal suspend fun openPatiently(look: suspend () -> MkvReader.Opening, again: (Int) -> Unit = {}, givenUp: () -> Unit = {}): MkvReader? {
    var wait = FIRST_WAIT_MS
    for (n in 1..OPEN_TRIES) {
        when (val r = look()) {
            is MkvReader.Opening.Ready -> return r.reader
            MkvReader.Opening.Other -> return null
            is MkvReader.Opening.Unread -> {
                again(n)

                if (n == OPEN_TRIES && r.packed) givenUp()
            }
        }
        if (n < OPEN_TRIES) delay(wait)
        wait = (wait * 2).coerceAtMost(MAX_WAIT_MS)
    }
    return null
}


internal suspend fun followPacked(reader: MkvReader, track: Long, position: () -> Long, delayMs: () -> Long, unreadable: () -> Unit) {
    val t = reader.head.track(track)?.takeIf { it.isText && it.packed } ?: return
    fun show() {
        PackedSubtitle.shown = PackedSubtitle.Shown(t.isAss, t.header, reader.lines(track), delayMs())
    }
    show()
    if (!reader.indexed(track)) {
        unreadable()
        return
    }
    while (true) {
        val pos = position() - delayMs()

        val near = reader.load(track, pos - BEHIND_MS, pos + SOON_MS)
        show()
        val far = near && reader.load(track, pos, pos + AHEAD_MS)
        if (far) show()
        delay(if (far) 1_000L else 2_500L)
    }
}
