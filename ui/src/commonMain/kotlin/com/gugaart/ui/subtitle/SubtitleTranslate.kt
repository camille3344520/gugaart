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

/*
 * AI 字幕翻译（2.2）的播放器这一半：字幕面板「AI 翻译」→ 取正在用的文字字幕，从现在的位置往后一批一批翻（[BATCH] 句一批、
 * [PARALLEL] 批同时发），翻好的当一条「仅本次」的本机字幕加进来并选上（换字幕 = 一次无缝换源，所以只换这几次：
 * 第一批到了、快放到没翻的地方、全部翻完）。没翻到的句子先显示原文。译文按字幕内容 + 模型记在进程里，同一条再翻不再花钱。
 */

/** 这条字幕本身就是 AI 翻出来的（面板上不再给「AI 翻译」）。 */
fun isAiTranslated(subtitleIndex: Int?): Boolean = subtitleIndex?.let { LocalSubtitles.find(it) }?.label?.contains(" · AI ") == true

/** 一次翻译的进度（字幕面板读）。 */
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

/** 批的顺序：从 [from] 往后一批批，再回头翻前面的。纯函数，有单测。 */
fun translateBatches(count: Int, from: Int, size: Int): List<IntRange> {
    if (count <= 0) return emptyList()
    val f = from.coerceIn(0, count - 1)
    val ahead = (f until count step size).map { it until minOf(it + size, count) }
    val behind = (0 until f step size).map { it until minOf(it + size, f) }
    return ahead + behind
}

/** 从 [from] 起连着翻好了的最后一句的结束时间（还一句没有 = null）。纯函数，有单测。 */
fun translatedFrontierMs(cues: List<Cue>, done: Array<String?>, from: Int): Long? {
    var i = from
    while (i < cues.size && done[i] != null) i++
    return if (i == from) null else cues[i - 1].endMs
}

/** 翻好的字幕（SRT）：没翻到的句子用原文；[bilingual] = 译文下面留原文。纯函数，有单测。 */
fun translatedSrt(cues: List<Cue>, done: Array<String?>, bilingual: Boolean): String =
    SubtitleCues.toSrt(cues.mapIndexed { i, c ->
        val t = done.getOrNull(i)
        c.copy(text = if (t == null) c.text else if (bilingual && t != c.text) "$t\n${c.text}" else t)
    })

object SubtitleTranslate {
    const val BATCH = 40
    const val PARALLEL = 3
    /** 放到离没翻的地方不到这么远时，把已经翻好的换上去。 */
    const val NEAR_MS = 60_000L

    var netFactory: () -> AiNet = { KtorAiNet() }

    var current: TranslateJob? by mutableStateOf(null)
        private set

    private val memo = LinkedHashMap<String, Array<String?>>()

    fun stop() {
        current?.job?.cancel()
        current = null
    }

    /** 播放器关了 / 换了一集：这一集的翻译停掉。 */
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
                play.flash("先在 设置 › 字幕 填好 AI 翻译接口")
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
                play.flash("这条字幕没有文字")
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
        // 几批同时回来：换字幕一次只一个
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
                // 用户换到别的字幕了：只换文字，不抢回来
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
                                play.flash("AI 翻译已换上 · 后面的边放边翻")
                            }
                        }
                    }
                }
                // 快放到没翻的地方：先把翻好的换上去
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
            if (stillHere()) play.flash("AI 翻译停了：${e.message}")
        }
    }
}
