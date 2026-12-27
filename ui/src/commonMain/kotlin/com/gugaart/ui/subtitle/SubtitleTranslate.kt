package com.gugaart.ui.subtitle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.player.PlaySession
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.KeyValueStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit








fun isAiTranslated(subtitleIndex: Int?): Boolean = subtitleIndex?.let { LocalSubtitles.find(it) }?.label?.contains(" · AI ") == true


class TranslateJob(val itemId: String, val total: Int, val bilingual: Boolean) {
    var done by mutableIntStateOf(0)
        internal set
    var failed: String? by mutableStateOf(null)
        internal set
    var finished by mutableStateOf(false)
        internal set
    internal var job: Job? = null

    val running: Boolean get() = !finished && failed == null
}


fun translateBatches(count: Int, from: Int, size: Int): List<IntRange> {
    if (count <= 0) return emptyList()
    val f = from.coerceIn(0, count - 1)
    val ahead = (f until count step size).map { it until minOf(it + size, count) }
    val behind = (0 until f step size).map { it until minOf(it + size, f) }
    return ahead + behind
}


fun translatedFrontierMs(cues: List<Cue>, done: Array<String?>, from: Int): Long? {
    var i = from
    while (i < cues.size && done[i] != null) i++
    return if (i == from) null else cues[i - 1].endMs
}


fun translatedSrt(cues: List<Cue>, done: Array<String?>, bilingual: Boolean): String =
    SubtitleCues.toSrt(cues.mapIndexed { i, c ->
        val t = done.getOrNull(i)
        c.copy(text = if (t == null) c.text else if (bilingual && t != c.text) "$t\n${c.text}" else t)
    })

object SubtitleTranslate {
    const val BATCH = 40
    const val PARALLEL = 3

    const val NEAR_MS = 60_000L

    var netFactory: () -> AiNet = { KtorAiNet() }

    var current: TranslateJob? by mutableStateOf(null)
        private set

    private val memo = LinkedHashMap<String, Array<String?>>()

    fun stop() {
        current?.job?.cancel()
        current = null
    }


    fun stopUnless(itemId: String?) {
        if (current?.itemId != itemId) stop()
    }

    fun start(play: PlaySession, client: EmbyClient?, secure: KeyValueStore, bilingual: Boolean, scope: CoroutineScope) {
        stop()
        val itemId = play.controller.snapshot.value.itemId
        val title = play.controller.snapshot.value.let { s -> s.item?.seriesName ?: s.item?.name ?: s.title }
        scope.launch {
            val cfg = AiConfigState.ensure(secure)
            if (!cfg.complete) {
                play.flash("请在「设置 › 字幕」中配置 AI 翻译接口")
                return@launch
            }
            val cur = SubtitleSimplify.current(play, client)
            if (cur is SubtitleSimplify.Current.No) {
                play.flash(cur.why)
                return@launch
            }
            val (text, format, label) = cur as SubtitleSimplify.Current.Ok
            val cues = SubtitleCues.parse(text, format)
            if (cues.isEmpty()) {
                play.flash("此字幕不含文本")
                return@launch
            }
            val key = "${cfg.model}|${text.length}|${text.hashCode()}"
            val done = memo.getOrPut(key) { arrayOfNulls(cues.size) }.let { if (it.size == cues.size) it else arrayOfNulls(cues.size) }
            memo[key] = done
            while (memo.size > 6) memo.remove(memo.keys.first())
            val job = TranslateJob(itemId, cues.size, bilingual)
            job.done = done.count { it != null }
            current = job
            job.job = coroutineContext[Job]
            run(play, job, cfg, cues, done, label, title)
        }
    }

    private suspend fun run(play: PlaySession, job: TranslateJob, cfg: AiConfig, cues: List<Cue>, done: Array<String?>, label: String, title: String?) {
        val pos = play.controller.clock.value.positionMs.toLong()
        val from = cues.indexOfFirst { it.endMs >= pos - 2_000 }.let { if (it < 0) 0 else it }
        val net = netFactory()
        var loaded: Int? = null
        var loadedCount = -1
        fun stillHere() = play.controller.snapshot.value.itemId == job.itemId && current === job

        val loadLock = kotlinx.coroutines.sync.Mutex()

        suspend fun load(force: Boolean) = loadLock.withLock {
            val n = done.count { it != null }
            if (n == loadedCount || !stillHere()) return@withLock
            val srt = translatedSrt(cues, done, job.bilingual)
            val idx = loaded
            val name = "$label · AI ${if (job.bilingual) "双语" else "中文"} · 仅本次"
            if (idx == null) {
                val sub = LocalSubtitles.add(job.itemId, srt, SubFormat.Srt, name, "chi")
                if (LocalSubtitles.urlOf(sub) == null) {
                    job.failed = "加载失败"
                    return@withLock
                }
                loaded = sub.index
                SubtitleSearchBoard.select(play, job.itemId, sub.index, "AI 翻译")
            } else {
                LocalSubtitles.replace(idx, srt)

                if (force && play.controller.snapshot.value.subtitleIndex == idx) SubtitleSearchBoard.select(play, job.itemId, idx, "AI 翻译")
            }
            loadedCount = n
        }

        val batches = translateBatches(cues.size, from, BATCH).filter { r -> r.any { done[it] == null } }
        if (batches.isEmpty()) {
            load(force = true)
            job.finished = true
            play.flash("已加载 AI 翻译")
            return
        }
        play.flash("AI 翻译中…")
        val gate = Semaphore(PARALLEL)
        try {
            kotlinx.coroutines.coroutineScope {
                val first = batches.first()
                val tasks = batches.map { r ->
                    async {
                        gate.withPermit {
                            val lines = r.map { cues[it].text }
                            val context = (maxOf(0, r.first - 3) until r.first).map { cues[it].text }
                            val got = try {
                                AiTranslator.translate(net, cfg, lines, title, context)
                            } catch (e: AiTranslateException) {
                                throw e
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                AiTranslator.translate(net, cfg, lines, title, context)
                            }
                            got.forEachIndexed { k, t -> if (t != null) done[r.first + k] = t }
                            job.done = done.count { it != null }
                            if (r == first) {
                                load(force = true)
                                play.flash("AI 翻译已加载 · 其余字幕翻译中")
                            }
                        }
                    }
                }

                val watcher = launch {
                    while (true) {
                        delay(3_000)
                        val edge = translatedFrontierMs(cues, done, from) ?: continue
                        val now = play.controller.clock.value.positionMs.toLong()
                        if (loaded != null && edge - now < NEAR_MS && done.count { it != null } - loadedCount >= BATCH) load(force = true)
                    }
                }
                tasks.awaitAll()
                watcher.cancel()
            }
            load(force = true)
            job.finished = true
            if (stillHere()) play.flash("AI 翻译完成")
        } catch (e: AiTranslateException) {
            job.failed = e.message
            if (loaded != null) load(force = true)
            if (stillHere()) play.flash("AI 翻译已停止：${e.message}")
        }
    }
}
