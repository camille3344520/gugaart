package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvPlay
import com.gugaart.ui.player.PlaySession
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerFailure
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EngineId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first













object SpiderPanPrompt {
    data class Ask(val itemId: String, val pan: SpiderPan, val line: Int, val canSwitch: Boolean)

    var ask: Ask? by mutableStateOf(null)
        private set


    private val skipping = HashSet<String>()

    internal fun ask(a: Ask) {
        ask = a
    }

    fun clear() {
        ask = null
    }

    fun skipLogin(itemId: String) {
        TvBoxRef.parse(itemId)?.let { skipping.add(it.item.routeId) }
        ask = null
    }

    fun skips(ref: TvBoxRef): Boolean = ref.item.routeId in skipping

    internal fun reset() {
        ask = null
        skipping.clear()
    }
}





object TvBoxPlayNotice {

    class Said(val text: String)

    var last: Said? by mutableStateOf(null)
        private set

    fun say(t: String) {
        last = Said(t)
        TvBoxActionState.showToast(t)
    }


    fun clear() {
        last = null
        TvBoxActionState.clearToast()
    }
}


@Composable
fun TvBoxPlayNoticeHost(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, tv: Boolean = false) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    TvBoxActionToastHost(modifier, tv = tv)
}








object TvBoxLineHealth {
    private class Round {
        val bad = HashSet<String>()
        var skipBad = false
        var armed = false


        var using: String? = null


        var held: Held? = null


        var left: TvBoxLineKey? = null


        var picked: TvBoxLineKey? = null


        var lockBefore: TvBoxLineKey? = null


        var back: TvBoxLineKey? = null
        var note: String? = null
        val names = HashMap<String, String>()
        var spent = false


        var needLogin = false
    }





    internal class Held(val source: TvBoxRef, val line: Int, val play: TvPlay?, val engine: EngineId?, val sinceMs: Long, val lock: TvBoxLineKey?) {
        val key: String get() = TvBoxTries.key(source, line)
    }


    class Start(val skipBad: Boolean, val armed: Boolean)

    private val rounds = LinkedHashMap<String, Round>()

    private fun key(ref: TvBoxRef, episodeNo: Int) = ref.item.routeId + "#" + episodeNo

    private fun round(ref: TvBoxRef, episodeNo: Int): Round {
        val r = rounds.getOrPut(key(ref, episodeNo)) { Round() }
        while (rounds.size > 200) rounds.remove(rounds.keys.first())
        return r
    }


    internal fun start(ref: TvBoxRef, episodeNo: Int): Start {
        val r = rounds[key(ref, episodeNo)] ?: return Start(skipBad = false, armed = false)
        if (r.spent) {
            restart(ref, episodeNo)
            return Start(skipBad = false, armed = false)
        }
        r.needLogin = false
        return Start(r.skipBad, r.armed).also { r.armed = false }
    }

    fun markBad(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int) {
        val r = round(ref, episodeNo)
        val k = TvBoxTries.key(source, line)
        r.bad.add(k)
        if (r.held?.key == k) r.held = null
    }

    fun isBad(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int): Boolean =
        rounds[key(ref, episodeNo)]?.bad?.contains(TvBoxTries.key(source, line)) == true


    fun armAutoRetry(ref: TvBoxRef, episodeNo: Int) {
        round(ref, episodeNo).apply {
            skipBad = true
            armed = true
        }
    }


    internal fun passOver(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int) {
        markBad(ref, episodeNo, source, line)
        round(ref, episodeNo).skipBad = true
    }


    internal fun stepAside(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int) {
        markBad(ref, episodeNo, source, line)
        round(ref, episodeNo).left = TvBoxLineKey(source.item.routeId, line)
    }


    internal fun comeBack(ref: TvBoxRef, episodeNo: Int): Boolean {
        val r = rounds[key(ref, episodeNo)] ?: return false
        val left = r.left
        val picked = r.picked
        r.left = null
        left?.let { r.bad.remove(TvBoxTries.key(it)) }
        if (picked != null) {
            unpick(ref, r)
            if (left != null) {
                r.back = left
                r.note = "「${r.name(picked)}」无法播放，继续播放「${r.name(left)}」"
            }
        }
        return left != null
    }

    private fun Round.name(k: TvBoxLineKey): String = names[TvBoxTries.key(k)] ?: "此线路"

    private fun unpick(ref: TvBoxRef, r: Round) {
        if (r.picked == null) return
        TvBoxHistory.setLock(ref, r.lockBefore)
        r.picked = null
        r.lockBefore = null
    }





    internal fun pick(ref: TvBoxRef, episodeNo: Int, k: TvBoxLineKey, playing: TvBoxLineKey?, switching: Boolean) {
        if (rounds[key(ref, episodeNo)]?.spent == true) restart(ref, episodeNo)
        val r = round(ref, episodeNo)
        r.bad.remove(TvBoxTries.key(k))
        r.held = null
        r.back = null
        r.note = null

        if (r.picked == null) r.lockBefore = TvBoxHistory.lockOf(ref)
        r.picked = k
        if (!switching) r.left = playing
        r.skipBad = true
        r.armed = true
    }

    internal fun picked(ref: TvBoxRef, episodeNo: Int): TvBoxLineKey? = rounds[key(ref, episodeNo)]?.picked


    internal fun left(ref: TvBoxRef, episodeNo: Int): TvBoxLineKey? = rounds[key(ref, episodeNo)]?.left


    internal fun first(ref: TvBoxRef, episodeNo: Int): TvBoxLineKey? = rounds[key(ref, episodeNo)]?.let { it.picked ?: it.back }





    internal fun pickFailed(ref: TvBoxRef, episodeNo: Int, why: String): Boolean {
        val r = rounds[key(ref, episodeNo)] ?: return false
        val picked = r.picked ?: return false
        val left = r.left
        unpick(ref, r)
        r.left = null
        if (left == null) return false
        r.note = "「${r.name(picked)}」$why，继续播放「${r.name(left)}」"
        return true
    }


    internal fun takeNote(ref: TvBoxRef, episodeNo: Int): String? = rounds[key(ref, episodeNo)]?.let { r -> r.note.also { r.note = null } }

    internal fun name(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int, name: String) {
        round(ref, episodeNo).names[TvBoxTries.key(source, line)] = name
    }


    internal fun hold(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int, play: TvPlay, engine: EngineId?) {
        val r = round(ref, episodeNo)
        val since = r.held?.takeIf { it.key == TvBoxTries.key(source, line) && it.play != null }?.sinceMs ?: TvBoxTries.clock()
        r.held = Held(source, line, play, engine, since, TvBoxHistory.lockOf(ref))
    }


    internal fun held(ref: TvBoxRef, episodeNo: Int): Held? = rounds[key(ref, episodeNo)]?.held


    internal fun works(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int) {
        val r = rounds[key(ref, episodeNo)] ?: return
        val k = TvBoxTries.key(source, line)
        r.bad.remove(k)
        r.left?.let { if (TvBoxTries.key(it) == k) r.left = null }
        r.picked = null
        r.lockBefore = null
        r.back = null
        r.held?.let { h -> r.held = if (h.key == k) Held(h.source, h.line, null, h.engine, h.sinceMs, h.lock) else null }
        r.spent = false
    }


    internal fun goOn(ref: TvBoxRef, episodeNo: Int) {
        round(ref, episodeNo).skipBad = true
    }


    internal fun handOver(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int): Boolean {
        val r = round(ref, episodeNo)
        val k = TvBoxTries.key(source, line)
        return (r.using == k).also { r.using = k }
    }


    internal fun spent(ref: TvBoxRef, episodeNo: Int) {
        round(ref, episodeNo).spent = true
    }


    internal fun needLogin(ref: TvBoxRef, episodeNo: Int, lines: List<Pair<TvBoxRef, Int>>) {
        val r = round(ref, episodeNo)
        r.needLogin = true
        for ((source, line) in lines) r.bad.remove(TvBoxTries.key(source, line))
    }

    internal fun restart(ref: TvBoxRef, episodeNo: Int) {
        rounds.remove(key(ref, episodeNo))
    }


    internal fun leave(ref: TvBoxRef) {
        val mine = rounds.filterKeys { it.startsWith(ref.item.routeId + "#") }
        for ((k, r) in mine) {
            if (r.spent || r.needLogin) {
                rounds.remove(k)
                continue
            }
            r.skipBad = false
            r.armed = false
            r.using = null
            r.left = null
            r.held = null
            r.picked = null
            r.lockBefore = null
            r.back = null
            r.note = null
        }
    }


    internal fun forget(gone: (TvBoxRef) -> Boolean) {
        rounds.keys.removeAll { TvBoxRef.parse(it.substringBeforeLast('#'))?.let(gone) == true }
    }

    internal fun reset() {
        rounds.clear()
        TvBoxPlaying.reset()
        TvBoxTries.reset()
        com.gugaart.tvbox.TvBoxProbe.reset()
    }
}


object TvBoxPlaying {

    data class Now(val source: TvBoxRef, val line: Int, val episodeNo: Int, val switches: Int, val index: Int? = null)


    private val now = LinkedHashMap<String, Now>()
    private val durations = LinkedHashMap<String, Long>()

    fun set(itemId: String, n: Now) {
        now.remove(itemId)
        now[itemId] = n
        while (now.size > 50) now.remove(now.keys.first())
    }

    fun of(itemId: String): Now? = now[itemId]

    fun clear(itemId: String) {
        now.remove(itemId)
    }


    fun durationMs(itemId: String): Long? = durations[itemId]

    internal fun setDuration(itemId: String, ms: Long) {
        if (ms <= 0 || durations[itemId] == ms) return
        durations.remove(itemId)
        durations[itemId] = ms
        while (durations.size > 50) durations.remove(durations.keys.first())
    }

    internal fun reset() {
        now.clear()
        durations.clear()
    }
}








fun skipTvBoxLine(play: PlaySession): Boolean {
    val controller = play.controller
    val s = controller.value
    val ref = TvBoxRef.parse(s.itemId) ?: return false
    if (TvBoxTries.skip(s.itemId)) return true
    if (s.phase == PlayPhase.Error || s.phase == PlayPhase.Ended || s.betweenItems) return false
    val n = TvBoxPlaying.of(s.itemId) ?: return false
    TvBoxTries.renew(s.itemId)
    if (s.phase != PlayPhase.Ready || s.switching != null) TvBoxTries.mark(s.itemId, TvBoxTries.key(n.source, n.line), TvBoxTries.State.Skipped)

    if (s.phase == PlayPhase.Ready && s.switching == null) TvBoxLineHealth.stepAside(ref, n.episodeNo, n.source, n.line) else TvBoxLineHealth.markBad(ref, n.episodeNo, n.source, n.line)
    TvBoxLineHealth.armAutoRetry(ref, n.episodeNo)
    renegotiate(play, s)
    return true
}





private fun renegotiate(play: PlaySession, s: PlayerSnapshot) {
    if (s.phase == PlayPhase.Ready && s.switching == null) play.controller.reload(PlayController.ReloadPatch(), "切换线路") else play.retry()
}


private val PlayerSnapshot.betweenItems: Boolean get() = phase == PlayPhase.Ready && switching != null && item?.id != itemId










fun switchTvBoxLine(play: PlaySession, work: TvBoxRef, key: TvBoxLineKey?): Boolean {
    val controller = play.controller
    val s = controller.value
    val ref = TvBoxRef.parse(s.itemId)?.takeIf { it.item == work.item } ?: return false
    if (key == null) {
        TvBoxHistory.setLock(ref.item, null)
        return true
    }
    if (ref.no == null && key.source != ref.item.routeId) return false
    val no = TvBoxPlaying.of(s.itemId)?.episodeNo ?: episodeNoIn(ref) ?: return false
    val steady = s.phase == PlayPhase.Ready && s.switching == null
    val now = TvBoxPlaying.of(s.itemId)?.takeIf { steady }?.let { TvBoxLineKey(it.source.item.routeId, it.line) }
    if (now == key || s.phase == PlayPhase.Ended) {
        TvBoxHistory.setLock(ref.item, key)
        return true
    }
    if (s.betweenItems && !TvBoxTries.busy(s.itemId)) return false

    val untouched = s.betweenItems || TvBoxLineHealth.held(ref, no) == null
    TvBoxLineHealth.pick(ref, no, key, playing = now, switching = s.phase == PlayPhase.Ready && s.switching != null)
    TvBoxHistory.setLock(ref.item, key)
    if (untouched && TvBoxTries.repick(s.itemId, TvBoxTries.key(key))) return true
    TvBoxTries.renew(s.itemId)
    renegotiate(play, s)
    return true
}





internal fun tvboxLineAfter(table: TvBoxLineTable, from: String?): TvBoxLineKey? {
    val rows = table.all.filter { it.kind == TvBoxLineKind.Line && it.key != null && !it.missing }
    val at = rows.indexOfFirst { TvBoxTries.key(it.key!!) == from }
    val turn = (rows.drop(at + 1) + rows.take(at + 1)).filter { TvBoxTries.key(it.key!!) != from }
    return (turn.firstOrNull { !it.dead } ?: turn.firstOrNull())?.key
}


internal fun tryTvBoxLine(play: PlaySession, key: TvBoxLineKey): Boolean {
    val s = play.controller.value
    val ref = TvBoxRef.parse(s.itemId) ?: return false
    if (ref.no == null && key.source != ref.item.routeId) return false
    val no = TvBoxPlaying.of(s.itemId)?.episodeNo ?: episodeNoIn(ref) ?: return false
    TvBoxLineHealth.pick(ref, no, key, playing = null, switching = false)
    TvBoxTries.renew(s.itemId)
    play.retry()
    return true
}


private fun episodeNoIn(ref: TvBoxRef): Int? {
    ref.no?.let { return it }
    val i = ref.episode ?: return null
    val name = TvBoxDetails.get(ref)?.lines?.getOrNull(ref.line ?: 0)?.episodes?.getOrNull(i)?.name ?: return null
    return tvboxEpisodeKey(name, i)
}

class TvBoxAutoSwitchHandle(val switching: Boolean, val needLogin: SpiderPanPrompt.Ask?)










@Composable
fun rememberTvBoxAutoSwitch(play: PlaySession, snap: PlayerSnapshot, spiderWaiting: Boolean): TvBoxAutoSwitchHandle {
    val id = snap.itemId
    val isTvBox = TvBoxRef.isTvBox(id)
    val ask = SpiderPanPrompt.ask?.takeIf { isTvBox && it.itemId == id }
    val controller = play.controller
    val state = remember(play, id) { AutoSwitch(id) }

    val settled = isTvBox && snap.phase == PlayPhase.Ready && snap.switching == null
    LaunchedEffect(state, isTvBox, snap.phase, snap.failure, spiderWaiting, ask) {
        if (!isTvBox) return@LaunchedEffect
        if (snap.phase != PlayPhase.Error) {
            state.reopened()
            return@LaunchedEffect
        }
        if (spiderWaiting || ask != null) return@LaunchedEffect

        var seen: PlayerFailure? = null
        while (true) {
            val s = controller.snapshot.first { it.itemId != id || it.phase == PlayPhase.Ready || it.phase == PlayPhase.Error && it.failure != null && it.failure !== seen }
            if (s.itemId != id || s.phase != PlayPhase.Error) return@LaunchedEffect
            seen = s.failure
            if (state.next(s.failure)) play.retry()
        }
    }

    val opening = TvBoxTries.now?.takeIf { isTvBox && it.itemId == id && !it.resolving }?.index
    val scope = rememberCoroutineScope()
    val work = TvBoxRef.parse(id)
    LaunchedEffect(state, opening) {
        if (opening == null || work == null) return@LaunchedEffect

        val broken = brokenWhileOpening(controller, id) { if (TvBoxTries.now.let { it?.itemId == id && it.index >= it.total }) TvBoxElsewhere.ahead(scope, work) }
        if (broken == null) {
            TvBoxElsewhere.drop(work)
            return@LaunchedEffect
        }

        val last = TvBoxTries.now.let { it?.itemId == id && it.index >= it.total }
        val found = if (TvBoxElsewhere.early(work)) {
            TvBoxTries.renew(id)
            TvBoxElsewhere.await(work)
        } else false

        if (last && !found && broken != com.gugaart.tvbox.TvBoxProbe.Verdict.Dead) return@LaunchedEffect
        val s = controller.value
        if (s.opening(id) && state.broken()) renegotiate(play, s)
    }

    val gaveUp = if (settled) TvBoxTries.reasonOf(id) else null
    LaunchedEffect(state, settled, gaveUp) {
        if (!settled) return@LaunchedEffect
        state.settled()
        work?.let(TvBoxElsewhere::drop)
    }
    LaunchedEffect(state, isTvBox) {
        if (!isTvBox) return@LaunchedEffect
        controller.clock.collect { c ->
            val s = controller.value

            if (s.itemId != id || s.phase != PlayPhase.Ready || s.switching != null || s.holding) return@collect
            if (c.durationMs > 0) TvBoxPlaying.setDuration(id, c.durationMs.toLong())
            state.settled()
        }
    }

    val deadline = TvBoxTries.deadline
    LaunchedEffect(state, isTvBox, deadline) {
        if (!isTvBox || deadline == null) return@LaunchedEffect
        delay((deadline - TvBoxTries.clock()).coerceAtLeast(0))
        if (TvBoxTries.timeUp(id)) return@LaunchedEffect
        val s = controller.value
        if (s.itemId != id || s.phase == PlayPhase.Error || s.phase == PlayPhase.Ended || s.phase == PlayPhase.Ready && s.switching == null) return@LaunchedEffect
        state.timeUp()
        play.retry()
    }
    val runLog = LocalGraph.current.log
    DisposableEffect(isTvBox, runLog, controller) {
        if (isTvBox) {
            TvBoxTries.log = { runLog.add("perf", it) }
            TvBoxTries.opened = { controller.value.resolved?.url }
        }
        onDispose {}
    }
    val leaving by rememberUpdatedState(id)
    DisposableEffect(Unit) {
        onDispose {
            TvBoxTries.leave(leaving)
            TvBoxRef.parse(leaving)?.let(TvBoxLineHealth::leave)
        }
    }
    val failure = snap.failure
    val switching = when {
        !isTvBox || snap.phase == PlayPhase.Ready -> false
        snap.phase == PlayPhase.Error && failure != null -> state.switchingFrom === failure || !spiderWaiting && ask == null && state.canSwitch()
        else -> state.switchingFrom != null
    }
    return TvBoxAutoSwitchHandle(switching, ask)
}


private fun PlayerSnapshot.opening(id: String): Boolean =
    itemId == id && !betweenItems && (phase == PlayPhase.Preparing || phase == PlayPhase.Loading || phase == PlayPhase.Ready && switching != null)





private suspend fun brokenWhileOpening(controller: PlayController, id: String, firstBad: () -> Unit): com.gugaart.tvbox.TvBoxProbe.Verdict? {
    val ref = TvBoxRef.parse(id) ?: return null
    delay(TvBoxTries.earlyMs)
    var bad = 0
    while (true) {
        if (!controller.value.opening(id)) return null
        val now = TvBoxPlaying.of(id) ?: return null
        val play = TvBoxLineHealth.held(ref, now.episodeNo)?.play

        if (play == null || TvBoxTries.opened?.invoke() != play.url) {
            bad = 0
            delay(TvBoxTries.AGAIN_MS)
            continue
        }
        val saw = com.gugaart.tvbox.TvBoxProbe.look(play.url, play.headers)
        if (saw == com.gugaart.tvbox.TvBoxProbe.Verdict.Media || saw == com.gugaart.tvbox.TvBoxProbe.Verdict.Unknown) return null
        if (++bad == 1) firstBad()
        if (bad >= 2) return saw
        delay(TvBoxTries.AGAIN_MS)
    }
}


private class AutoSwitch(private val itemId: String) {
    private var count = 0


    private var playing: TvBoxPlaying.Now? = null


    private var stoppedAt: PlayerFailure? = null


    var switchingFrom: PlayerFailure? by mutableStateOf(null, referentialEqualityPolicy())
        private set


    fun canSwitch(): Boolean = count < MAX_AUTO && TvBoxPlaying.of(itemId) != null


    fun reopened() {
        if (stoppedAt == null) return
        stoppedAt = null
        count = 0
    }


    fun next(failure: PlayerFailure?): Boolean {
        if (failure !== stoppedAt) reopened()
        val ref = TvBoxRef.parse(itemId)
        val n = TvBoxPlaying.of(itemId)
        if (ref != null && n != null) {
            TvBoxLineHealth.markBad(ref, n.episodeNo, n.source, n.line)
            val k = TvBoxTries.key(n.source, n.line)

            if (TvBoxTries.lines.none { it.key == k && it.state == TvBoxTries.State.Dead }) TvBoxTries.mark(itemId, k, TvBoxTries.State.Failed)
        }
        if (ref == null || n == null || !canSwitch()) {

            if (n != null) {
                TvBoxTries.failed(itemId)
                TvBoxPlayNotice.clear()
            }
            switchingFrom = null
            stoppedAt = failure
            return false
        }
        count++
        switchingFrom = failure
        TvBoxLineHealth.comeBack(ref, n.episodeNo)
        TvBoxLineHealth.armAutoRetry(ref, n.episodeNo)
        return true
    }


    fun broken(): Boolean {
        val ref = TvBoxRef.parse(itemId) ?: return false
        val n = TvBoxPlaying.of(itemId) ?: return false
        if (count >= MAX_AUTO) return false
        count++
        TvBoxLineHealth.markBad(ref, n.episodeNo, n.source, n.line)
        TvBoxTries.mark(itemId, TvBoxTries.key(n.source, n.line), TvBoxTries.State.Dead)
        TvBoxLineHealth.comeBack(ref, n.episodeNo)
        TvBoxLineHealth.armAutoRetry(ref, n.episodeNo)
        return true
    }


    fun timeUp() {
        val ref = TvBoxRef.parse(itemId) ?: return
        val n = TvBoxPlaying.of(itemId) ?: return
        TvBoxLineHealth.markBad(ref, n.episodeNo, n.source, n.line)
        TvBoxTries.mark(itemId, TvBoxTries.key(n.source, n.line), TvBoxTries.State.Failed)
        TvBoxLineHealth.goOn(ref, n.episodeNo)
        if (TvBoxLineHealth.comeBack(ref, n.episodeNo)) {
            TvBoxLineHealth.armAutoRetry(ref, n.episodeNo)
            TvBoxTries.renew(itemId)
        }
    }


    fun settled() {
        count = 0
        stoppedAt = null
        switchingFrom = null
        val n = TvBoxPlaying.of(itemId)
        val before = playing
        if (n != null) {
            if (n !== before) works(n)
            playing = n
        } else if (before != null && TvBoxTries.reasonOf(itemId) != null) {

            TvBoxPlaying.set(itemId, before)
            works(before)
            TvBoxPlayNotice.say(TvBoxRef.parse(itemId)?.let { TvBoxLineHealth.takeNote(it, before.episodeNo) } ?: "切换失败，继续播放原线路")
        }
        TvBoxTries.done(itemId, TvBoxPlaying.of(itemId)?.let { TvBoxTries.key(it.source, it.line) })
    }

    private fun works(n: TvBoxPlaying.Now) {
        TvBoxRef.parse(itemId)?.let { TvBoxLineHealth.works(it, n.episodeNo, n.source, n.line) }
    }
}


private const val MAX_AUTO = 5
