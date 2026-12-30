package com.gugaart.ui.subtitle

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.player.PanelLink
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull








const val AUTO_BEST_DELAY_MS = 6_000L


data class BestCardText(

    val kicker: String,

    val exact: Boolean,
    val name: String,

    val reasons: String,

    val meta: String,
)





fun bestCardText(best: ScoredHit, inPlayer: Boolean, withDestination: Boolean = true): BestCardText {
    val h = best.hit
    val source = if (h.source == SubSource.Server) h.provider?.let { "服务器 · $it" } ?: h.source.label else h.source.label
    return BestCardText(
        kicker = "最佳匹配",
        exact = best.score.isExactHash,
        name = h.name,
        reasons = best.score.reasons.take(2).joinToString(" · "),
        meta = listOfNotNull(h.lang.short, h.format.uppercase().takeIf { it.isNotBlank() }, source, destinationOf(h, inPlayer).takeIf { withDestination }).joinToString(" · "),
    )
}


enum class HintAction { Use, Undo, None }





data class AutoBestHint(
    val key: String,
    val text: String,
    val tvText: String,
    val detail: String,
    val action: HintAction,
    val actionLabel: String?,
    val exact: Boolean,
    val persistent: Boolean,
)





fun autoBestHintOf(state: AutoBestState, stateItem: String?, playing: String, apply: ApplyState?, dismissed: String?): AutoBestHint? {
    if (stateItem == null || stateItem != playing) return null
    val hint = when (state) {
        is AutoBestState.Found -> {
            val exact = state.score.isExactHash
            val head = if (exact) "找到精确匹配的字幕" else "找到匹配的字幕"
            val mine = when (apply) {
                is ApplyState.Working -> apply.key == state.hit.key
                is ApplyState.Done -> apply.key == state.hit.key
                is ApplyState.Failed -> apply.key == state.hit.key
                null -> false
            }
            when {
                mine && apply is ApplyState.Working -> AutoBestHint("using:${state.hit.key}", "${apply.step}　${state.hit.name}", "${apply.step}　${state.hit.name}", "${apply.step}　${state.hit.name}", HintAction.None, null, exact, persistent = true)

                mine && apply is ApplyState.Done -> null
                mine && apply is ApplyState.Failed -> AutoBestHint("failed:${state.hit.key}", apply.why, apply.why, apply.why, HintAction.None, null, exact, persistent = false)
                else -> AutoBestHint(
                    "found:${state.hit.key}", head, "$head · 下键 › 字幕 › 确定",

                    "$head：${state.hit.name}", HintAction.Use, if (state.hit.toEmby) "保存到服务器" else "使用", exact, persistent = true,
                )
            }
        }
        is AutoBestState.Loaded -> if (state.index != null) AutoBestHint(
            "loaded:${state.hit.key}", "已自动加载：${state.hit.name}", "已自动加载：${state.hit.name}",
            state.note, HintAction.Undo, "撤销", state.score.isExactHash, persistent = false,
        ) else AutoBestHint(
            "loaded:${state.hit.key}", "已保存到服务器，处理中", "已保存到服务器，处理中", state.note, HintAction.None, null, state.score.isExactHash, persistent = false,
        )
        is AutoBestState.Burned -> AutoBestHint(
            "burned:${state.hit.key}", "画面已含字幕，外部字幕已关闭", "画面已含字幕，外部字幕已关闭", "画面已含字幕，外部字幕已关闭", HintAction.None, null, exact = false, persistent = false,
        )
        is AutoBestState.NoChinese -> (if (state.better) "未找到中文字幕，部分线路含中文字幕" else "未找到中文字幕").let {
            AutoBestHint("nochinese:$stateItem", it, it, it, HintAction.None, null, exact = false, persistent = false)
        }
        else -> null
    } ?: return null
    return hint.takeIf { it.key != dismissed }
}





object AutoBestBoard {

    var dismissed: String? by mutableStateOf(null)
        private set


    private var undoTo: Pair<String, Int?>? = null

    fun reset() {
        dismissed = null
        undoTo = null
        SubtitleAutoBest.reset()
    }


    internal fun preview(item: String, s: AutoBestState, search: SubtitleSearchSession? = null, undo: Int? = null) {
        dismissed = null
        undoTo = item to undo
        SubtitleAutoBest.preview(item, s, search)
    }


    fun hintFor(playing: String): AutoBestHint? =
        autoBestHintOf(SubtitleAutoBest.state, SubtitleAutoBest.itemId, playing, SubtitleAutoBest.session?.apply, dismissed)


    fun use(play: PlaySession, g: com.gugugaga.app.AppGraph, scope: kotlinx.coroutines.CoroutineScope) {
        val st = SubtitleAutoBest.state as? AutoBestState.Found ?: return
        val s = SubtitleAutoBest.session ?: return
        if (SubtitleAutoBest.itemId != play.controller.value.itemId) return
        SubtitleSearchBoard.chooseIn(s, play, st.hit, g, scope)
    }


    fun undo(play: PlaySession) {
        val st = SubtitleAutoBest.state as? AutoBestState.Loaded ?: return
        val (item, prev) = undoTo ?: return
        if (item != play.controller.value.itemId) return
        play.chooseSubtitle(prev)
        dismissed = "loaded:${st.hit.key}"
    }


    internal fun select(play: PlaySession, itemId: String, index: Int) {
        undoTo = itemId to play.controller.value.subtitleIndex
        SubtitleSearchBoard.select(play, itemId, index, "匹配字幕")
        play.subtitleWhy = "自动加载"
    }


    internal fun loadedAhead(itemId: String, a: AheadSubtitle) {
        undoTo = itemId to null
        SubtitleAutoBest.show(itemId, a.found, a.quietIndex)
    }
}


private suspend fun dropIfBurned(play: PlaySession, g: com.gugugaga.app.AppGraph, itemId: String, index: Int, cues: List<Cue>) {
    if (!BurnedIn.watch(play, itemId, index, cues, g.deps.platformLabel) { g.log.add("perf", "字幕：$it") }) return
    val now = play.controller.value
    val item = now.item ?: return
    val source = now.resolved?.mediaSource
    if (now.itemId != itemId || now.subtitleIndex != index || play.hasUserChosenSubtitle(itemId, source?.id ?: return)) return
    BurnedIn.remember(item, source)
    play.controller.selectSubtitle(null)
    play.subtitleWhy = "画面内嵌"
    SubtitleAutoBest.burned()
}


private const val LATE_RELOAD_MS = 60_000L


private const val LATE_WAIT_MS = 45_000L


internal fun subtitleSourceKey(r: com.gugugaga.core.ResolvedPlayback): String =
    if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(r.mediaSource.id)) r.mediaSource.id + "|" + r.url else r.mediaSource.id


internal fun durationOf(play: PlaySession): Long? = play.controller.clock.value.durationMs.takeIf { it.isFinite() && it > 0 }?.toLong()







private suspend fun fillMissing(
    play: PlaySession, g: com.gugugaga.app.AppGraph, item: com.gugugaga.core.BaseItemDto, resolved: com.gugugaga.core.ResolvedPlayback,
    since: kotlin.time.TimeMark, hasTracks: () -> Boolean, canSelect: () -> Boolean,
): Boolean {
    val ahead = play.ahead ?: return false
    val quiet = quietSubtitles(resolved).firstOrNull()?.index

    withTimeoutOrNull(8_000) {
        while (com.gugaart.ui.player.knownTracks(play.controller.engineFlow.value?.tracks?.value) == null && play.controller.value.framedItemId != item.id) delay(200)
        if (quiet != null && !hasTracks()) while (play.controller.value.subtitleIndex != quiet && canSelect()) delay(100)
    }
    if (quiet != null && play.controller.value.subtitleIndex == quiet) {
        ahead.now(item.id)?.let { AutoBestBoard.loadedAhead(item.id, it) }
        return true
    }
    if (!canSelect() || hasTracks() || missingSkipWhy(missingFactsNow(g, item, resolved.mediaSource)) != null) return false
    ahead.start(item.id)
    val got = ahead.await(item.id, LATE_WAIT_MS)?.found
    val length = durationOf(play)
    val wrong = got != null && !subtitleFits(got.cues, length)
    val wanted = { canSelect() && !hasTracks() && missingAllowed(g, item) }
    val found = when {
        !wanted() -> null
        got != null && !wrong -> got
        else -> {

            val tvbox = com.gugaart.ui.tvbox.TvBoxRef.isTvBox(item.id)
            val target = SubtitleTarget.of(
                item, resolved.mediaSource, if (tvbox) null else play.remote?.client ?: g.session.session.value?.client, resolved.strmTarget, resolved.remoteHeaders,
            )
            if (!wrong && target.read == null) null
            else findMissingSubtitle(target, SubtitleSearchBoard.net(), SubtitleSearchBoard.langs(g), missingAliases(g, item), length, setOfNotNull(got?.hit?.key), wanted)
        }
    }
    if (found == null) {
        if (wanted()) SubtitleAutoBest.noChinese(item.id, com.gugaart.ui.tvbox.tvboxSubbedElsewhere(item.id))
        return false
    }
    if (!wanted()) return false
    if (since.elapsedNow().inWholeMilliseconds > LATE_RELOAD_MS) {
        SubtitleAutoBest.show(item.id, found, null)
        return true
    }
    val sub = LocalSubtitles.add(item.id, found.text, found.format, SubtitleAutoBest.autoLocalLabel(found.hit), localLang(found.hit))
    if (LocalSubtitles.urlOf(sub) == null) return false
    AutoBestBoard.select(play, item.id, sub.index)
    SubtitleAutoBest.show(item.id, found, sub.index)
    return true
}


@Composable
fun RememberAutoBest(play: PlaySession, explicit: Boolean) {
    val g = LocalGraph.current
    LaunchedEffect(play) {
        snapshotFlow { (SubtitleAutoBest.state as? AutoBestState.Loaded)?.index?.let { i -> SubtitleAutoBest.itemId?.let { it to i } } }
            .collectLatest { at ->
                val cues = SubtitleAutoBest.cues
                if (at != null && cues.isNotEmpty()) dropIfBurned(play, g, at.first, at.second, cues)
            }
    }
    LaunchedEffect(play) {
        val outer = this
        var seen: Pair<String, String?>? = null
        var job: Job? = null
        try {
            play.controller.snapshot.collect { snap ->
                if (seen != null && seen?.first != snap.itemId) {
                    job?.cancel()
                    AutoBestBoard.reset()
                    seen = null
                }
                if (snap.phase != PlayPhase.Ready) return@collect
                val item = snap.item ?: return@collect
                val resolved = snap.resolved ?: return@collect
                val source = resolved.mediaSource

                val key = snap.itemId to subtitleSourceKey(resolved)
                if (seen == key) return@collect
                seen = key

                if (SubtitleSearchBoard.pinned == snap.itemId && SubtitleAutoBest.itemId == snap.itemId) return@collect
                job?.cancel()
                AutoBestBoard.reset()
                if (explicit) return@collect
                val since = kotlin.time.TimeSource.Monotonic.markNow()
                job = outer.launch {

                    if (com.gugaart.ui.player.PrivatePlay.settled(snap.itemId)) return@launch
                    fun settings() = GugaPrefs.parse(g.deps.local.get(GugaSettingsStore.KEY))
                    fun canSelect(): Boolean {
                        val now = play.controller.value
                        return now.phase == PlayPhase.Ready && now.itemId == item.id &&
                            now.resolved?.mediaSource?.id == source.id && now.resolved?.url == resolved.url &&
                            !play.hasUserChosenSubtitle(item.id, source.id) &&
                            SubtitleSearchBoard.pinned != item.id && SubtitleSearchBoard.pendingLocal?.first != item.id &&
                            SubtitleSearchBoard.session?.target?.itemId != item.id
                    }
                    fun hasTracks(): Boolean {
                        val now = play.controller.value
                        val r = now.resolved ?: return true
                        return r.mediaSource.mediaStreams.any { it.type.equals("Subtitle", true) } ||
                            r.externalSubtitles.any { it.index > -LocalSubtitles.BASE_INDEX } || LocalSubtitles.of(item.id).isNotEmpty() ||
                            play.controller.engineFlow.value?.tracks?.value?.subtitle.orEmpty().any { !it.external } ||
                            (now.subtitleIndex ?: -1) >= 0
                    }

                    if (missingAllowed(g, item) && fillMissing(play, g, item, resolved, since, ::hasTracks, ::canSelect)) return@launch
                    delay(AUTO_BEST_DELAY_MS - since.elapsedNow().inWholeMilliseconds)
                    val prefs = settings()
                    if (!canSelect() || !prefs.subtitleAutoBest || prefs.subtitleDefault == com.gugaart.ui.data.SubtitleDefault.Off) return@launch
                    val tvbox = com.gugaart.ui.tvbox.TvBoxRef.isTvBox(item.id)
                    val client = if (tvbox) null else play.remote?.client ?: g.session.session.value?.client
                    val target = SubtitleTarget.of(item, source, client, resolved.strmTarget, resolved.remoteHeaders)
                    SubtitleAutoBest.consider(
                        target, client, SubtitleSearchBoard.net(),
                        online = prefs.subtitleOnline,
                        enabled = prefs.subtitleAutoBest,
                        langs = SubtitleSearchBoard.langs(g),
                        hasChinese = hasChineseSubtitle(source.mediaStreams, LocalSubtitles.of(item.id)),
                        select = { idx -> if (canSelect()) AutoBestBoard.select(play, item.id, idx) },
                        aliases = SubtitleSearchBoard.aliasesFor(g, item),
                        stillWanted = { canSelect() && settings().subtitleAutoBest },
                    )
                }
            }
        } finally {
            job?.cancel()
            AutoBestBoard.reset()
        }
    }
}








@Composable
fun AutoBestFlash(play: PlaySession, controls: Boolean, scale: Float, modifier: Modifier = Modifier, tv: Boolean = false, maxWidth: Dp = 420.dp) {
    val g = LocalGraph.current
    val snap by play.controller.snapshot.collectAsState()
    val hint = AutoBestBoard.hintFor(snap.itemId)
    var flashing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(hint?.key) {
        val k = hint?.key ?: return@LaunchedEffect
        flashing = k
        delay(if (hint.persistent) AutoBestSpec.FLASH_MS else AutoBestSpec.LOADED_MS)
        if (flashing == k) flashing = null
    }
    val visible = hint != null && (flashing == hint.key || (controls && hint.persistent))
    val scope = rememberCoroutineScope()

    val kept = com.gugaart.ui.components.rememberLast(hint)
    AnimatedVisibility(visible, modifier, enter = fadeIn(tween(260)), exit = fadeOut(tween(600))) {
        val h = kept ?: return@AnimatedVisibility
        AutoBestChip(h, scale, tv, maxWidth) {
            if (h == hint) when (h.action) {
                HintAction.Use -> AutoBestBoard.use(play, g, scope)
                HintAction.Undo -> AutoBestBoard.undo(play)
                HintAction.None -> {}
            }
        }
    }
}


@Composable
fun AutoBestChip(h: AutoBestHint, scale: Float, tv: Boolean, maxWidth: Dp, onAction: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.widthIn(max = maxWidth).background(colors.inkWell).border(1.dp, colors.line)
            .padding(horizontal = 12.dp * scale, vertical = 7.dp * scale).testTag("sub-best-hint"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp * scale),
    ) {
        BasicText(
            if (tv) h.tvText else h.text,
            Modifier.weight(1f, fill = false),
            style = Guga.song(12.sp * scale, FontWeight.Bold, colors.ink, letterSpacing = 0.04.em),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!tv && h.actionLabel != null) {
            BasicText(
                h.actionLabel,
                Modifier.pressGraphics(press).pressable(press, label = h.actionLabel, onClick = onAction).border(1.dp, colors.ink).padding(horizontal = 9.dp * scale, vertical = 2.dp * scale)
                    .testTag("sub-best-hint-action"),
                style = Guga.song(12.sp * scale, FontWeight.Black, colors.ink, letterSpacing = 0.1.em),
                maxLines = 1,
            )
        }
    }
}


@Composable
fun AutoBestPanelLine(play: PlaySession) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val t = Guga.player
    val scope = rememberCoroutineScope()
    val snap by play.controller.snapshot.collectAsState()
    val h = AutoBestBoard.hintFor(snap.itemId) ?: return
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp * t.k).testTag("sub-best-panel")) {
        BasicText(if (h.exact) "智能匹配 · 精确" else "智能匹配", style = Guga.song(t.section, color = colors.spot, letterSpacing = 0.3.em), maxLines = 1)
        BasicText(h.detail, Modifier.padding(top = 2.dp * t.k, bottom = 2.dp * t.k), style = Guga.song(t.note, color = colors.ink, lineHeight = t.note * 1.5f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        when (h.action) {
            HintAction.Use -> PanelLink(h.actionLabel ?: "使用") { AutoBestBoard.use(play, g, scope) }
            HintAction.Undo -> PanelLink("撤销") { AutoBestBoard.undo(play) }
            HintAction.None -> Spacer(Modifier.padding(top = 2.dp))
        }
    }
}


@Composable
fun BestCard(best: ScoredHit, apply: ApplyState?, inPlayer: Boolean, actions: List<HitAction>, onUse: (HitAction) -> Unit) {
    val colors = Guga.colors

    val c = bestCardText(best, inPlayer, withDestination = actions.size < 2)
    val mine = applyLineOf(best.hit, apply)
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().border(1.dp, colors.ink).padding(horizontal = 14.dp, vertical = 12.dp).testTag("sub-best")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(c.kicker, style = Guga.song(13.sp, FontWeight.Black, colors.spot, letterSpacing = 0.3.em), maxLines = 1)
            BasicText("BEST MATCH", Modifier.padding(start = 8.dp), style = Guga.note(11.sp, colors.faint, letterSpacing = 0.2.em), maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (c.exact) ExactTag(11.sp, 1.dp)
        }
        BasicText(c.name, Modifier.padding(top = 6.dp), style = Guga.song(15.sp, FontWeight.Bold, lineHeight = 21.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (c.reasons.isNotEmpty()) BasicText(c.reasons, Modifier.padding(top = 4.dp), style = Guga.song(12.5.sp, color = colors.ink, lineHeight = 18.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        BasicText(c.meta, Modifier.padding(top = 2.dp), style = Guga.song(12.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (mine != null) BasicText(mine.first, Modifier.padding(top = 6.dp).testTag("sub-best-apply"), style = Guga.song(12.sp, color = if (mine.second) colors.seal else colors.spot), maxLines = 2)
        val single = actions.singleOrNull()
        if (single != null) PrimaryButton(

            if (best.hit.toEmby) "保存到服务器" else "使用",
            { onUse(single) },
            Modifier.padding(top = 10.dp).fillMaxWidth().testTag("sub-best-use"),
            icon = null,
            enabled = apply !is ApplyState.Working,
        ) else Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {

            actions.forEachIndexed { i, a ->
                if (i == 0) PrimaryButton(a.label, { onUse(a) }, Modifier.weight(1f).testTag("sub-best-${a.name.lowercase()}"), icon = null, enabled = apply !is ApplyState.Working)
                else SecondaryAction(a.label, apply !is ApplyState.Working, Modifier.weight(1f).testTag("sub-best-${a.name.lowercase()}")) { onUse(a) }
            }
        }
    }
}


@Composable
private fun SecondaryAction(text: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    androidx.compose.foundation.layout.Box(
        modifier.pressGraphics(press).heightIn(min = 46.dp).border(1.dp, colors.line)
            .pressable(press, enabled = enabled, label = text, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Guga.song(Guga.type.lead, FontWeight.Bold, if (enabled) colors.ink else colors.faint, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
fun ExactTag(size: androidx.compose.ui.unit.TextUnit, line: Dp, onInk: Boolean = false) {
    val colors = Guga.colors
    val ink = if (onInk) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot
    com.gugaart.ui.components.OutlineTag("精确匹配", size, line, ink, Modifier.testTag("sub-best-exact"))
}


fun applyLineOf(hit: SubtitleHit, apply: ApplyState?): Pair<String, Boolean>? = when (apply) {
    is ApplyState.Working -> if (apply.key == hit.key) apply.step to false else null
    is ApplyState.Done -> if (apply.key == hit.key) apply.note to false else null
    is ApplyState.Failed -> if (apply.key == hit.key) apply.why to true else null
    null -> null
}


object AutoBestSpec {

    const val FLASH_MS = 8_000L


    const val LOADED_MS = 6_000L
}


fun tvSubRowDetail(hint: AutoBestHint?): String? = when (hint?.action) {
    HintAction.Use -> hint.text.removePrefix("找到")
    HintAction.Undo -> "已自动加载"
    else -> null
}
