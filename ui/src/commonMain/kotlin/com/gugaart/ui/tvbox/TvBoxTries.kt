package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.SpiderPlayback
import com.gugaart.tvbox.TvBoxSpiders
import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch











object TvBoxTries {

    const val LINE_MS = 8_000L


    const val ROUND_MS = 45_000L


    const val EARLY_MS = 5_000L
    const val AGAIN_MS = 1_500L





    data class Now(val itemId: String, val line: String, val index: Int, val total: Int, val startedAtMs: Long, val resolving: Boolean = true, val movesOnAtMs: Long? = null)


    enum class State(val label: String) {
        Asking("正在获取地址"),
        Opening("正在连接"),
        Playing("播放中"),

        Dead("无法打开"),
        Silent("无响应"),
        NeedLogin("需登录"),

        Failed("无法播放"),
        Skipped("已跳过"),
    }


    data class Line(val key: String, val name: String, val state: State, val ms: Long = 0)


    class Ticket internal constructor(val itemId: String) {
        internal var live = true


        internal var busy = false
        internal var body: Job? = null


        internal var repicked = false


        internal fun check() {
            if (!live) throw fail("又开始找了一次，这一次作废")
        }
    }


    internal sealed interface Answer<out T> {
        class Got<T>(val value: T) : Answer<T>

        data object Skipped : Answer<Nothing>

        data object Silent : Answer<Nothing>

        data object TimeUp : Answer<Nothing>
    }

    private enum class End { Skipped, Silent, TimeUp, Stale }

    private class Running(val itemId: String, val key: String, val job: Job) {
        var end: End? = null
    }

    var now: Now? by mutableStateOf(null)
        private set


    var lastReason: String? by mutableStateOf(null)
        private set


    var lines: List<Line> by mutableStateOf(emptyList())
        private set


    internal var deadline: Long? by mutableStateOf(null)
        private set

    private var item: String? = null
    private var ticket: Ticket? = null
    private var expired = false


    private val tried = LinkedHashSet<String>()
    private val known = LinkedHashSet<String>()
    private var running: Running? = null


    internal var log: ((String) -> Unit)? = null





    internal var opened: (() -> String?)? = null


    internal var lineMs = LINE_MS
    internal var roundMs = ROUND_MS
    internal var earlyMs = EARLY_MS
    internal var clock: () -> Long = ::currentTimeMillis


    fun reasonOf(itemId: String): String? = lastReason.takeIf { item == itemId }

    internal fun key(source: TvBoxRef, line: Int): String = source.item.routeId + "|" + line

    internal fun key(k: TvBoxLineKey): String = k.source + "|" + k.line


    internal fun start(itemId: String): Ticket {
        ticket?.live = false
        running?.let {
            it.end = End.Stale
            it.job.cancel()
        }
        running = null
        if (item != itemId || lastReason != null) {
            forget()
            item = itemId
        }
        SpiderPlayback.on = true
        if (deadline == null && !expired && !TvBoxSpiders.isDialogOpen) deadline = clock() + roundMs
        return Ticket(itemId).also { ticket = it }
    }


    internal suspend fun <T> negotiate(ticket: Ticket, body: suspend () -> T): T {
        ticket.busy = true
        while (true) {
            ticket.repicked = false
            val got = coroutineScope {
                val job = async(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        Result.success(body())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                ticket.body = job
                try {
                    job.await().takeUnless { ticket.repicked }
                } catch (e: CancellationException) {
                    if (!ticket.repicked || !isActive) throw e
                    null
                }
            }
            if (got != null) return got.getOrThrow()
        }
    }





    internal fun close(ticket: Ticket, stopped: Boolean) {
        ticket.busy = false
        ticket.body = null
        if (!stopped || !ticket.live || item != ticket.itemId || lastReason != null) return
        deadline = null
        expired = false
    }


    internal fun busy(itemId: String): Boolean = ticket?.let { it.live && it.busy && it.itemId == itemId } == true





    internal fun repick(itemId: String, key: String): Boolean {
        val t = ticket?.takeIf { it.live && it.busy && it.itemId == itemId } ?: return false
        renew(itemId)
        val r = running?.takeIf { it.itemId == itemId }
        if (r != null && r.key == key && r.end == null) return true
        if (r != null) mark(itemId, r.key, State.Skipped)
        t.repicked = true
        t.body?.cancel()
        return true
    }


    internal fun renew(itemId: String) {
        if (item != itemId) return
        expired = false
        deadline = if (TvBoxSpiders.isDialogOpen) null else clock() + roundMs
    }


    internal fun expired(itemId: String): Boolean {
        if (item != itemId) return false
        if (!expired && deadline?.let { clock() >= it } == true) expired = true
        return expired
    }


    internal fun timeUp(itemId: String): Boolean {
        if (item != itemId) return false
        expired = true
        val r = running?.takeIf { it.itemId == itemId } ?: return false
        r.end = End.TimeUp
        r.job.cancel()
        return true
    }


    internal fun plan(itemId: String, keys: Collection<String>) {
        if (item == itemId) known += keys
    }


    internal suspend fun <T : Any> attempt(itemId: String, key: String, line: String, limitMs: Long? = null, block: suspend () -> T): T? =
        (ask(itemId, key, line, limitMs, null, block = block) as? Answer.Got<T>)?.value





    internal suspend fun <T : Any> ask(
        itemId: String,
        key: String,
        line: String,
        limitMs: Long?,
        ticket: Ticket?,
        gave: (T) -> Boolean = { true },
        block: suspend () -> T,
    ): Answer<T> {
        ticket?.check()
        if (item == null) item = itemId
        if (item != itemId) return Answer.Got(block())
        tried += key
        known += key
        val index = tried.indexOf(key) + 1

        val since = now?.takeIf { it.itemId == itemId && it.index == index }?.startedAtMs ?: clock()
        now = Now(itemId, line, index, known.size, since, movesOnAtMs = limitMs?.let { clock() + it })
        note(Line(key, line, State.Asking))
        val began = clock()
        return coroutineScope {
            val job = async {
                try {
                    Result.success(block())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            val r = Running(itemId, key, job)
            running = r
            val watch = if (limitMs != null || TvBoxSpiders.host != null) launch { countDown(itemId, limitMs, r) } else null
            var end: State? = null
            var got = false
            try {
                val v = job.await().getOrThrow()
                val answer: Answer<T> = ended(r) ?: Answer.Got(v)
                got = answer is Answer.Got<*>
                end = if (got && gave(v)) State.Opening else stateOf(r)
                answer
            } catch (e: CancellationException) {
                if (r.end == null || !isActive) throw e
                end = stateOf(r)
                ended(r) ?: throw e
            } catch (e: Exception) {
                end = if (TvBoxSpiders.isDialogOpen) State.NeedLogin else State.Failed
                throw e
            } finally {
                watch?.cancel()
                if (running === r) {
                    running = null
                    now = if (got) now?.copy(resolving = false, movesOnAtMs = null) else null

                    if (TvBoxSpiders.isDialogOpen) deadline = null
                    else if (deadline == null && lastReason == null && !expired) renew(itemId)
                    end?.let { mark(itemId, key, it, clock() - began) }
                }
            }
        }
    }


    internal fun answering(itemId: String, key: String, limitMs: Long) {
        if (running?.let { it.itemId == itemId && it.key == key } == true) now = now?.copy(movesOnAtMs = clock() + limitMs)
    }

    private fun stateOf(r: Running): State = when (r.end) {
        End.Skipped -> State.Skipped
        End.Silent -> State.Silent
        else -> State.Failed
    }

    private fun ended(r: Running): Answer<Nothing>? = when (r.end) {
        null -> null
        End.Skipped -> Answer.Skipped
        End.Silent -> Answer.Silent
        End.TimeUp -> Answer.TimeUp
        End.Stale -> throw fail("又开始找了一次，这一次作废")
    }


    private suspend fun countDown(itemId: String, limitMs: Long?, r: Running) {
        var left = limitMs ?: Long.MAX_VALUE
        while (left > 0) {
            if (TvBoxSpiders.isDialogOpen) {
                if (item == itemId) deadline = null
                delay(TICK_MS)
                if (!TvBoxSpiders.isDialogOpen) renew(itemId)
                continue
            }
            val step = minOf(left, TICK_MS)
            delay(step)
            left -= step
        }
        if (r.end == null) r.end = End.Silent
        r.job.cancel()
    }


    fun skip(itemId: String): Boolean {
        val r = running?.takeIf { it.itemId == itemId } ?: return false
        r.end = End.Skipped
        r.job.cancel()
        renew(itemId)
        return true
    }


    internal fun dropped(itemId: String) {
        if (item == itemId) now = null
    }


    internal fun mark(itemId: String, key: String, state: State, ms: Long? = null) {
        if (item != itemId) return
        val old = lines.firstOrNull { it.key == key } ?: return
        if (old.state == state && ms == null) return
        val index = tried.indexOf(key) + 1
        val took = ms ?: now?.takeIf { it.index == index }?.let { clock() - it.startedAtMs } ?: old.ms
        note(old.copy(state = state, ms = took))
        log?.invoke(tvboxTriesLog(index, known.size, state, took))
    }

    private fun note(l: Line) {
        lines = if (lines.any { it.key == l.key }) lines.map { if (it.key == l.key) l else it } else lines + l
    }





    internal fun failed(itemId: String, missing: Boolean = false, pan: SpiderPan? = null, silent: String? = null): String {
        val mine = item == itemId
        val text = tvboxTriesReason(if (mine) tried.size else 0, missing, pan, silent)
        if (mine) {
            now = null
            deadline = null
            lastReason = text
        }
        return text
    }


    internal fun unreachable(itemId: String, text: String) {
        if (item != null && item != itemId) forget()
        item = itemId
        now = null
        deadline = null
        lastReason = text
    }


    internal fun untimed(itemId: String) {
        if (item == itemId) deadline = null
    }


    internal fun done(itemId: String, key: String? = null) {
        if (item != itemId) return
        if (key != null && lines.any { it.key == key && it.state != State.Playing }) mark(itemId, key, State.Playing)
        if (now != null) now = null
        if (lastReason != null) lastReason = null
        if (deadline != null) deadline = null
        expired = false
    }


    internal fun leave(itemId: String) {
        if (item != null && item != itemId) return
        ticket?.live = false
        forget()
        log = null
        opened = null
    }

    internal fun reset() {
        forget()
        ticket = null
        log = null
        opened = null
        lineMs = LINE_MS
        roundMs = ROUND_MS
        earlyMs = EARLY_MS
        clock = ::currentTimeMillis
    }

    private fun forget() {
        item = null
        tried.clear()
        known.clear()
        running = null
        now = null
        lastReason = null
        lines = emptyList()
        deadline = null
        expired = false
        SpiderPlayback.on = false
    }

    private const val TICK_MS = 250L
}


internal fun tvboxTriesReason(tried: Int, missing: Boolean, pan: SpiderPan?, silent: String? = null): String = when {
    pan != null -> "${pan.label}未登录"
    missing -> "暂无可播放资源"
    !silent.isNullOrBlank() -> "${silent}无响应"
    tried > 1 -> "已尝试 $tried 条线路，均无法播放"
    tried == 1 -> "已尝试 1 条线路，无法播放"
    else -> "无法播放"
}


internal fun tvboxTriesLog(index: Int, total: Int, state: TvBoxTries.State, ms: Long): String {
    val tenths = (ms.coerceAtLeast(0) + 50) / 100
    val what = if (state == TvBoxTries.State.Opening) "拿到地址" else if (state == TvBoxTries.State.Playing) "出画面" else state.label
    return "TVBox 线路 $index / $total：$what，${tenths / 10}.${tenths % 10} 秒"
}
