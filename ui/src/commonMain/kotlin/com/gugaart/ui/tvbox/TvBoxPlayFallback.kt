package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.SpiderPan
import com.gugaart.ui.player.PlaySession
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot

/*
 * 「点开就能看」（主理人 2026-12-01）：
 *  - 这条线路要某家网盘、爬虫那边没登 → 播放器里弹那一家的扫码（[SpiderPanPrompt]，TvBoxSpiderPanLogin.kt 画）；
 *  - 线路拿不到地址 → TvBoxPlayerClient 当场换下一条 / 下一个来源（[TvBoxPlayNotice] 说一句）；
 *  - 起播之后出错 → [rememberTvBoxAutoSwitch] 把这条记成放不了、自动重试一次 = 换下一条。
 */

/** 播放器要的网盘登录：preparePlayback 发现这条线路要 [Ask.pan] 但没登，记在这里再报错；播放器的错误页认出来就画扫码框。 */
object SpiderPanPrompt {
    data class Ask(val itemId: String, val pan: SpiderPan, val line: Int, val canSwitch: Boolean)

    var ask: Ask? by mutableStateOf(null)
        private set

    /** 用户按过「换一条线路」的片（详情页那一级）：这次播放不再问，跳过要登录的线路。 */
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

/** 播放器上方的一句短话（「这条放不了，换到 xx」）：走 ACT 的那条短提示（TvBoxActionState），播放器里另挂一个显示的地方。 */
object TvBoxPlayNotice {
    fun say(t: String) = TvBoxActionState.showToast(t)
}

/** 播放器里显示短提示（页面那一层被播放器盖住了）。 */
@Composable
fun TvBoxPlayNoticeHost(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier, tv: Boolean = false) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    TvBoxActionToastHost(modifier, tv = tv)
}

/** 这一轮放不了的线路（按片 + 集号记）：自动换的时候跳过。只在内存里。 */
object TvBoxLineHealth {
    private val bad = HashMap<String, MutableSet<String>>()

    /** 下一次 preparePlayback 是自动重试（起播出错后）：连点开时选的那条也跳过。 */
    private val autoRetry = HashSet<String>()

    private fun key(ref: TvBoxRef, episodeNo: Int) = ref.item.routeId + "#" + episodeNo

    fun markBad(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int) {
        bad.getOrPut(key(ref, episodeNo)) { HashSet() }.add(source.item.routeId + "|" + line)
        while (bad.size > 200) bad.remove(bad.keys.first())
    }

    fun isBad(ref: TvBoxRef, episodeNo: Int, source: TvBoxRef, line: Int): Boolean =
        bad[key(ref, episodeNo)]?.contains(source.item.routeId + "|" + line) == true

    fun armAutoRetry(ref: TvBoxRef) {
        autoRetry.add(ref.item.routeId)
    }

    /** 取走「这次是自动重试」的标记（一次性）。 */
    fun takeAutoRetry(ref: TvBoxRef): Boolean = autoRetry.remove(ref.item.routeId)

    internal fun reset() {
        bad.clear()
        autoRetry.clear()
    }
}

/** 这一集现在实际在放哪个来源的哪条线路（自动换过之后和路由里的不一样）。键 = 路由里的 itemId。 */
object TvBoxPlaying {
    /** [index] = 那条线路里的第几个（合成选集的一集要记，观看记录用）。 */
    data class Now(val source: TvBoxRef, val line: Int, val episodeNo: Int, val switches: Int, val index: Int? = null)

    private val now = HashMap<String, Now>()

    fun set(itemId: String, n: Now) {
        now[itemId] = n
        while (now.size > 50) now.remove(now.keys.first())
    }

    fun of(itemId: String): Now? = now[itemId]

    fun clear(itemId: String) {
        now.remove(itemId)
    }
}

class TvBoxAutoSwitchHandle(val switching: Boolean, val needLogin: SpiderPanPrompt.Ask?)

/**
 * 起播之后出错（不是等扫码、不是要网盘登录）：把正在放的线路记成放不了，自动重试一次 = preparePlayback 换下一条；
 * 一部片一集最多自动换 [MAX_AUTO] 次，起播成功就清零。
 */
@Composable
fun rememberTvBoxAutoSwitch(play: PlaySession, snap: PlayerSnapshot, spiderWaiting: Boolean): TvBoxAutoSwitchHandle {
    val isTvBox = TvBoxRef.isTvBox(snap.itemId)
    val ask = SpiderPanPrompt.ask?.takeIf { isTvBox && it.itemId == snap.itemId }
    val state = remember(play) { AutoSwitchCount() }
    var switching by remember(play) { mutableStateOf(false) }
    LaunchedEffect(isTvBox, snap.phase, snap.itemId, spiderWaiting, ask) {
        if (!isTvBox) return@LaunchedEffect
        when {
            snap.phase == PlayPhase.Ready -> {
                state.count = 0
                switching = false
            }
            snap.phase == PlayPhase.Error && !spiderWaiting && ask == null -> {
                val id = snap.itemId ?: return@LaunchedEffect
                val ref = TvBoxRef.parse(id) ?: return@LaunchedEffect
                val n = TvBoxPlaying.of(id)
                // 地址都没拿到（preparePlayback 自己已经把能换的都换过了）→ 不再自动重试
                if (n == null || state.count >= MAX_AUTO) {
                    switching = false
                    return@LaunchedEffect
                }
                state.count++
                switching = true
                TvBoxLineHealth.markBad(ref, n.episodeNo, n.source, n.line)
                TvBoxLineHealth.armAutoRetry(ref)
                TvBoxPlayNotice.say("这条放不了，换一条")
                play.controller.retry()
            }
            else -> {}
        }
    }
    return TvBoxAutoSwitchHandle(switching && snap.phase != PlayPhase.Ready, ask)
}

private class AutoSwitchCount {
    var count = 0
}

private const val MAX_AUTO = 6
