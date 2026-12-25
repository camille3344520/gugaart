package com.gugugaga.app.player

import com.gugugaga.app.net.StrmRedirectCache
import com.gugugaga.app.net.SystemProxyInfo
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.PlayerLoadOptions
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.pickMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex







interface MediaPreloader {

    val engine: EngineId


    fun preload(opts: PlayerLoadOptions)


    fun cancel()
}


const val MEDIA_PRELOAD_GRACE_MS: Long = 5_000L


const val MEDIA_PRELOAD_DWELL_MS: Long = 1_500L


const val NEXT_EPISODE_PRELOAD_LEAD_MS: Long = 120_000L





const val PRELOAD_ANALYSIS_WAIT_MS: Long = 6_000L











class MediaPreloadPlanner(
    private val client: PlayerClient,
    private val platform: PlayerPlatform,
    private val playback: () -> PlaybackSettings,
    private val strm: () -> StrmSettings,
    private val systemProxy: suspend () -> SystemProxyInfo?,
    private val redirects: StrmRedirectCache,

    private val answer: suspend (PlaybackPrefs, PlaybackCapsPatch?) -> ResolvedPlayback? = { _, _ -> null },

    private val log: (String) -> Unit = {},
) {





    suspend fun plan(itemId: String, mediaSourceId: String? = null, startMs: Long = -1, liveEngine: EngineId? = null): PlayerLoadOptions? {
        val preloader = platform.preloader ?: return null
        var item = client.getItem(itemId)
        val s = playback()
        val st = strm()
        val pref = s.engine
        val ctx = EngineSelect.selectContext(platform.platformFacts())

        val chain = EngineSelect.planForSource(pref, ctx, pickMediaSource(item.mediaSources, mediaSourceId))


        fun indexFor(it: com.gugugaga.core.BaseItemDto): Int {
            val source = pickMediaSource(it.mediaSources, mediaSourceId)
            if (liveEngine != null && !(liveEngine == EngineId.Mpv && EngineSelect.mpvTooLargeOnTv(ctx.kind, source))) {
                return chain.indexOfFirst { x -> x is EngineStep.Engine && x.engine == liveEngine && !x.transcode && !x.retry }
            }
            return if (source == null) 0 else EngineSelect.startIndex(chain, pref, source, null, s.audioLangs, platform.caps(EngineId.Exoplayer), ctx.kind)
        }
        var index = indexFor(item)
        val step = chain.getOrNull(index) as? EngineStep.Engine ?: return null
        if (step.engine != preloader.engine || step.transcode) return null
        val start = FirstAttempt.resumeFrom(item, startMs)
        val prefs = FirstAttempt.prefs(item.id, step, mediaSourceId, null, null, start, s.maxBitrateMbps, false, s, st)
        val caps = platform.caps(step.engine)
        val fast = client.resolveUnprobedStrm(item, prefs, caps)
        var r: ResolvedPlayback? = fast
        if (fast != null && liveEngine == null) {



            val analysed = kotlinx.coroutines.withTimeoutOrNull(PRELOAD_ANALYSIS_WAIT_MS) { answer(prefs, caps) }
            if (analysed != null) {
                item = client.getItem(itemId)
                index = indexFor(item)
                val now = chain.getOrNull(index) as? EngineStep.Engine ?: return null
                if (now.engine != preloader.engine || now.transcode) {
                    log("媒体预加载：分析后改由 ${now.engine.id} 播放，不预加载")
                    return null
                }
                r = analysed
            }
        } else if (fast == null) {
            r = answer(prefs, caps)
        }
        if (r == null) return null
        if (r.mode != PlaybackMode.Direct) return null

        val facts = ResolvedFacts(r.mode, r.transcodeReasons, r.subtitleDelivery.stream?.codec, r.subtitleDelivery.method)
        if (EngineSelect.shouldSwitchEngine(pref, chain, index, facts, false) != null) return null
        val c = FirstAttempt.candidates(r, st).firstOrNull()?.takeIf { it.kind == "strm-target" } ?: return null


        val hopHeaders = FirstAttempt.headers(r, c.copy(headers = FirstAttempt.strmCandidateHeaders(r, c, st)), st)
        val (hopProxy, _) = FirstAttempt.route(c.kind, c.url, st, systemProxy)
        val t0 = PlayerTime.now()
        val hopped = redirects.resolveAhead(c.url, hopHeaders, hopProxy)
        log("媒体预加载：strm ${if (hopped != null) "已跳转一次" else "未跳转"}（${(PlayerTime.now() - t0).toLong()} ms，${com.gugugaga.app.net.lastStrmHopOutcome}）")
        val redirected = hopped != null && hopped != c.url
        val url = if (redirected) hopped!! else c.url
        val headers = if (redirected) hopHeaders else FirstAttempt.headers(r, c, st)
        val (proxy, _) = FirstAttempt.route(c.kind, url, st, systemProxy)
        return FirstAttempt.loadOptions(r, url, headers, PlayerFormat.titleLines(item).title, null, start).copy(httpProxy = proxy)
    }
}










class MediaPreloads(
    private val scope: CoroutineScope,
    private val preloader: () -> MediaPreloader?,
    private val graceMs: Long = MEDIA_PRELOAD_GRACE_MS,
    private val log: (String) -> Unit = {},
    private val now: () -> Double = PlayerTime::now,
) {

    class Lease internal constructor(private val onRelease: () -> Unit) {
        private var released = false

        fun release() {
            if (released) return
            released = true
            onRelease()
        }
    }

    private inner class Active(val key: String) {
        var holders = 0
        var job: Job? = null
        var graceJob: Job? = null
        var sent = false
    }

    private var active: Active? = null
    private val lock = Mutex()


    var sent = 0
        private set

    private inline fun <T> locked(block: () -> T): T {
        while (!lock.tryLock()) {

        }
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }


    fun keyOf(itemId: String, mediaSourceId: String?, startMs: Long): String = "$itemId|${mediaSourceId.orEmpty()}|$startMs"


    val activeKey: String? get() = locked { active?.key }





    fun hold(key: String, dwellMs: Long, plan: suspend () -> PlayerLoadOptions?): Lease? {
        val p = preloader() ?: return null
        var fresh = false
        val a = locked {
            val cur = active
            if (cur != null && cur.key == key) {
                cur.graceJob?.cancel()
                cur.graceJob = null
                cur.holders++
                cur
            } else {
                if (cur != null) drop(cur)
                fresh = true
                Active(key).also {
                    it.holders = 1
                    active = it
                }
            }
        }
        if (fresh) {
            val job = scope.launch {
                if (dwellMs > 0) delay(dwellMs)
                if (locked { active !== a }) return@launch
                val t0 = now()
                val opts = try {
                    plan()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log("媒体预加载：没有规划出来（${e::class.simpleName}）")
                    null
                } ?: return@launch
                val handed = locked {
                    if (active === a) {
                        a.sent = true
                        sent++
                        p.preload(opts)
                        true
                    } else {
                        false
                    }
                }
                if (handed) log("媒体预加载：已交给 ${p.engine.id}（规划 ${(now() - t0).toLong()} ms${if ((opts.startMs ?: 0L) > 0) "，从 ${(opts.startMs ?: 0L) / 1000} s" else ""}）")
            }
            locked { if (active === a) a.job = job else job.cancel() }
        }
        return Lease { release(a) }
    }

    private fun release(a: Active) {
        locked {
            if (a.holders > 0) a.holders--
            if (a.holders > 0 || active !== a) return

            if (!a.sent) {
                drop(a)
                active = null
                return
            }
            a.graceJob?.cancel()
            a.graceJob = scope.launch {
                delay(graceMs)
                locked {
                    if (active === a && a.holders == 0) {
                        drop(a)
                        active = null
                    }
                }
            }
        }
    }


    private fun drop(a: Active) {
        a.job?.cancel()
        a.graceJob?.cancel()
        if (a.sent) preloader()?.cancel()
    }


    fun cancelAll() = locked {
        active?.let(::drop)
        active = null
    }
}
