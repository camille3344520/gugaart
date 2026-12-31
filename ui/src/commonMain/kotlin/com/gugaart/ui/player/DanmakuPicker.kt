package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.SheetSpec
import com.gugaart.ui.components.TapOutside
import com.gugaart.ui.components.holdTouches
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.upstreamText
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.danmaku.match.DanmakuAnime
import com.gugugaga.danmaku.match.DanmakuPhase
import com.gugugaga.danmaku.match.MatchCandidate
import com.gugugaga.danmaku.match.danmakuFailureText
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch













object DanmakuPickerBoard {
    var open: Boolean by mutableStateOf(false)
    var autoFor: String? = null


    var stateOverride: com.gugugaga.danmaku.match.DanmakuState? by mutableStateOf(null)


    fun autoOpen(asks: Boolean, itemId: String?): Boolean {
        if (!asks || itemId == null || autoFor == itemId) return false
        autoFor = itemId
        open = true
        return true
    }


    var manualFor: String? = null


    var currentItem: String? = null


    fun repickByHand(d: com.gugugaga.app.player.PlayerDanmaku) {
        manualFor = currentItem
        DanmakuLinks.drop(currentItem)
        DanmakuFinder.forget(currentItem)
        d.repick()
    }


    fun retry(d: com.gugugaga.app.player.PlayerDanmaku) {
        DanmakuLinks.drop(currentItem)
        DanmakuFinder.forget(currentItem)
        d.run()
    }





    suspend fun settle(d: com.gugugaga.app.player.PlayerDanmaku, itemId: String?): MatchCandidate? {
        currentItem = itemId
        if (!d.asksChoice || itemId == null) return null
        if (manualFor != itemId) confidentCandidate(d.state, DanmakuSeasonGuard.targetSeason(itemId), DanmakuSeasonGuard.seasonFacts(itemId))?.let { c ->
            autoFor = itemId
            if (!DanmakuFinder.adopt(d, itemId, c)) d.pick(c)
            return c
        }
        autoOpen(true, itemId)
        return null
    }
}








fun confidentCandidate(st: com.gugugaga.danmaku.match.DanmakuState, season: Int? = null, facts: SeasonFacts? = null): MatchCandidate? {
    if (st.phase != DanmakuPhase.Ambiguous || st.candidates.isEmpty()) return null

    if (season != null && (season >= 2 || (facts?.lastSeason ?: 1) >= 2)) {
        val last = facts?.lastSeason
        st.candidates.firstOrNull { !it.eliminated && danmakuSeasonOf(it.title, last) == season }?.let { return it }
        if (st.candidates.firstOrNull { !it.eliminated }?.let { danmakuSeasonOf(it.title, last) != season } == true) return null
    }
    st.explain.firstOrNull { it.startsWith("回退：服务器 /match") }?.let { line ->
        val title = Regex("返回 “([^”]+)”").find(line)?.groupValues?.get(1)
        st.candidates.firstOrNull { it.title == title }?.let { return it }
    }
    val viable = st.candidates.filter { !it.eliminated }
    val top = viable.firstOrNull() ?: return null
    val second = viable.getOrNull(1) ?: return top.takeIf { it.score >= 50.0 }
    val lead = top.score - second.score
    return top.takeIf { (it.score >= 65.0 && lead >= 12.0) || (it.score >= 75.0 && lead >= 6.0) }
}


fun danmakuSourceName(s: String): String? = when (s.lowercase()) {
    "" -> null
    "tencent", "qq" -> "腾讯"
    "iqiyi" -> "爱奇艺"
    "youku" -> "优酷"
    "bilibili", "bilibili1" -> "B 站"
    "mgtv" -> "芒果"
    "renren" -> "人人"
    "sohu" -> "搜狐"
    "letv", "le" -> "乐视"
    "migu" -> "咪咕"
    else -> s
}





fun candidateMeta(c: MatchCandidate, season: Boolean = false): String = listOfNotNull(
    candidateSeason(c).takeIf { season },
    c.year?.toString(),
    c.kind.ifBlank { c.typeLabel }.takeIf { it.isNotBlank() },
    c.episodeCount.takeIf { it > 0 }?.let { "$it 集" },
    danmakuSourceName(c.source),
).joinToString(" · ")


fun candidateSeason(c: MatchCandidate): String? {
    if (c.kind.contains("电影") || c.kind.contains("剧场版")) return null
    return when (val w = seasonWordOf(c.title)) {
        is SeasonWord.Num -> "第 ${w.n} 季"
        SeasonWord.Final -> "最终季"
        null -> "第 1 季"
    }
}


fun pickerHead(phase: DanmakuPhase): String = when (phase) {
    DanmakuPhase.Ambiguous -> "多个匹配"
    DanmakuPhase.Ready -> "已匹配"
    DanmakuPhase.None, DanmakuPhase.Empty -> "无匹配结果"
    DanmakuPhase.Unconfigured -> "未配置弹幕服务器"
    DanmakuPhase.Failed -> "加载失败"
    DanmakuPhase.Unrecognized -> "服务器未收录本集"
    DanmakuPhase.Matching, DanmakuPhase.Loading, DanmakuPhase.Busy -> "匹配中…"
    else -> "未匹配"
}


internal fun pickerPhase(d: PlayerDanmaku, itemId: String?, upstream: DanmakuPhase): DanmakuPhase = if (DanmakuFinder.showing(d, itemId)) DanmakuPhase.Ready else upstream


class DanmakuSearch {
    var query by mutableStateOf("")
    var hits by mutableStateOf<List<DanmakuAnime>?>(null)
    var searching by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)


    private var auto: String? = null





    fun prefill(q: String?) {
        if (query.isNotEmpty() && query != auto) return
        val next = q.orEmpty()
        if (next != query) {
            query = next
            hits = null
            error = null
        }
        auto = q
    }


    val links: List<String> get() = danmakuLinks(query)


    suspend fun load(d: PlayerDanmaku, itemId: String?): Boolean {
        val found = links
        if (itemId == null || found.isEmpty() || searching) return false
        searching = true
        error = null
        hits = null
        try {
            error = DanmakuLinks.load(d, itemId, found)
            return error == null
        } finally {
            searching = false
        }
    }

    suspend fun run(d: PlayerDanmaku) {

        if (links.isNotEmpty()) return
        val q = query.trim()
        if (q.isEmpty() || searching) return
        searching = true
        error = null
        try {

            if (d.state.phase == com.gugugaga.danmaku.match.DanmakuPhase.Idle) {
                DanmakuFinder.standAside()
                d.run()
                kotlinx.coroutines.withTimeoutOrNull(5_000) {
                    androidx.compose.runtime.snapshotFlow { d.state.phase }.first { it != com.gugugaga.danmaku.match.DanmakuPhase.Idle }
                }
            }
            hits = d.search(q)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {

            error = if (e.message.isNullOrBlank()) "搜索失败" else upstreamText(danmakuFailureText(e))
            hits = null
        } finally {
            searching = false
        }
    }
}


internal fun linkHint(count: Int): String =
    if (count > 1) "识别到 $count 个链接：从本集起按顺序对应" else "用于本集，链接只发给已配置的弹幕服务器"


val LocalDanmakuSearchSink = androidx.compose.runtime.staticCompositionLocalOf<((DanmakuSearch) -> Unit)?> { null }





@Composable
fun BoxScope.DanmakuPickerHost(d: PlayerDanmaku, itemId: String?, width: Dp) {
    LaunchedEffect(d.asksChoice, itemId) { DanmakuPickerBoard.settle(d, itemId) }

    LaunchedEffect(d.state.phase, d.state.title, itemId, DanmakuSeasonGuard.known(itemId)) { DanmakuSeasonGuard.check(d, itemId) }
    DisposableEffect(Unit) { onDispose { DanmakuPickerBoard.open = false } }
    if (!DanmakuPickerBoard.open) return
    DanmakuPickerDrawer(d, itemId, width, onClose = { DanmakuPickerBoard.open = false })
}

@Composable
private fun BoxScope.DanmakuPickerDrawer(d: PlayerDanmaku, itemId: String?, width: Dp, onClose: () -> Unit) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val back = LocalBackDispatcher.current
    val close = rememberUpdatedState(onClose)
    DisposableEffect(back) {
        val un = back.push {
            close.value()
            true
        }
        onDispose { un() }
    }
    val scope = rememberCoroutineScope()
    val search = remember { DanmakuSearch() }

    LocalDanmakuSearchSink.current?.let { sink -> androidx.compose.runtime.LaunchedEffect(search) { sink(search) } }
    val st = DanmakuPickerBoard.stateOverride ?: d.state

    val season = remember(itemId, st) { DanmakuSeasonGuard.seasonKey(itemId) }
    val main = remember(season) { DanmakuSeasonGuard.manualQuery(itemId) }
    LaunchedEffect(main) { search.prefill(main) }
    val shown = remember(st.candidates, season) { candidatesSeasonFirst(st.candidates, season) }
    val inUse = st.candidates.firstOrNull()?.animeId?.takeIf { st.phase == DanmakuPhase.Ready }
    val quick = remember(st.candidates, season, main) { seasonAltQueries(st.candidates, season, main) }

    TapOutside(onClose, Modifier.testTag("dm-picker-outside"))
    Box(
        Modifier.align(Alignment.CenterStart).width(width).fillMaxHeight()
            .background(SheetSpec.SLIP.copy(alpha = 0.97f))
            .border(1.dp, colors.line)
            .holdTouches()
            .testTag("dm-picker"),
    ) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("弹幕来源", style = Guga.song(22.sp, FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1)
                BasicText("DANMAKU", Modifier.padding(start = 10.dp), style = Guga.note(13.sp, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                Spacer(Modifier.weight(1f))
                TextLink("收起", onClose, Modifier.testTag("dm-picker-close"), color = colors.dim)
            }
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(2.dp).background(colors.ink))
            BasicText(pickerHead(pickerPhase(d, itemId, st.phase)), Modifier.padding(top = 12.dp), style = Guga.song(14.sp, FontWeight.Bold, if (st.phase == DanmakuPhase.Ambiguous) colors.spot else colors.dim, lineHeight = 21.sp), maxLines = 2)
            when (st.phase) {
                DanmakuPhase.Unconfigured -> PrimaryButton("设置弹幕服务器", {
                    onClose()
                    g.nav.navigate(com.gugugaga.app.nav.Route.Settings("danmaku"))
                }, Modifier.padding(top = 12.dp), icon = GuguIcon.Settings)
                DanmakuPhase.Failed, DanmakuPhase.Unrecognized -> {
                    st.error?.let { BasicText(upstreamText(it), Modifier.padding(top = 6.dp), style = Guga.song(13.sp, color = colors.seal), maxLines = 3, overflow = TextOverflow.Ellipsis) }
                    PrimaryButton("重试", { DanmakuPickerBoard.retry(d) }, Modifier.padding(top = 10.dp), icon = GuguIcon.RotateCcw)
                }
                else -> {}
            }

            if (st.candidates.isNotEmpty()) {
                Column(Modifier.padding(top = 12.dp).testTag("dm-candidates")) {
                    shown.forEachIndexed { i, c ->
                        CandidateRow(c, i, current = c.animeId == inUse) {
                            DanmakuLinks.drop(itemId)
                            DanmakuSeasonGuard.userChose = DanmakuPickerBoard.currentItem
                            d.pick(c)
                            onClose()
                        }
                    }
                }
            }
            if (st.phase != DanmakuPhase.Unconfigured) {

                BasicText("手动搜索", Modifier.padding(top = 20.dp), style = Guga.song(13.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                val links = search.links
                val submit: () -> Unit = {
                    scope.launch {
                        if (links.isEmpty()) search.run(d) else if (search.load(d, itemId)) onClose()
                    }
                }
                Row(Modifier.padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).border(1.dp, colors.line).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        if (search.query.isEmpty()) BasicText("片名或视频网页链接", style = Guga.song(15.sp, color = colors.faint), maxLines = 1)
                        BasicTextField(
                            search.query,
                            { search.query = it },
                            Modifier.fillMaxWidth().testTag("dm-search").typingTarget(),
                            textStyle = Guga.song(15.sp, color = colors.ink),
                            singleLine = true,
                            cursorBrush = SolidColor(colors.spot),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { submit() }),
                        )
                    }
                    if (links.isEmpty()) PrimaryButton(if (search.searching) "搜索中…" else "搜索", submit, Modifier.padding(start = 10.dp).testTag("dm-search-go"), icon = null, enabled = search.query.isNotBlank() && !search.searching)
                }
                if (links.isNotEmpty()) {
                    PrimaryButton(if (search.searching) "加载中…" else "按链接加载弹幕", submit, Modifier.padding(top = 10.dp).testTag("dm-link-go"), icon = null, enabled = !search.searching)
                    BasicText(linkHint(links.size), Modifier.padding(top = 6.dp), style = Guga.song(12.sp, color = colors.dim, lineHeight = 18.sp), maxLines = 3)
                }
                if (quick.isNotEmpty()) QuickQueries(quick, search.query.trim()) { q ->
                    search.query = q
                    scope.launch { search.run(d) }
                }
                search.error?.let { BasicText(it, Modifier.padding(top = 6.dp), style = Guga.song(13.sp, color = colors.seal), maxLines = 2) }
                search.hits?.let { hits ->
                    if (hits.isEmpty()) BasicText("无结果", Modifier.padding(top = 8.dp), style = Guga.song(13.sp, color = colors.dim), maxLines = 1)
                    for ((i, a) in hitsSeasonFirst(hits, season).take(30).withIndex()) {
                        HitRow(a, i) {
                            DanmakuLinks.drop(itemId)
                            DanmakuSeasonGuard.userChose = DanmakuPickerBoard.currentItem
                            d.pickManual(a)
                            onClose()
                        }
                    }
                }
                TextLink("重新自动匹配", { DanmakuPickerBoard.repickByHand(d) }, Modifier.padding(top = 16.dp).testTag("dm-repick"), icon = GuguIcon.RotateCcw, color = colors.dim)
            }
        }
    }
}


@Composable
private fun CandidateRow(c: MatchCandidate, index: Int, current: Boolean, onPick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).pressGraphics(press).pressable(press, label = "弹幕 ${c.base}", onClick = onPick)
            .then(if (current) Modifier.background(colors.spot.copy(alpha = 0.14f)) else Modifier)
            .padding(vertical = 8.dp, horizontal = 6.dp).testTag("dm-cand-$index"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText("${index + 1}", Modifier.width(26.dp), style = Guga.numeral(20.sp, colors.spot), maxLines = 1)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(c.base.ifBlank { c.title }, Modifier.weight(1f, fill = false), style = Guga.song(16.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val tag = when {
                    current -> "使用中"
                    index == 0 -> "推荐"
                    else -> null
                }
                if (tag != null) BasicText(tag, Modifier.padding(start = 8.dp).background(colors.seal).padding(horizontal = 5.dp, vertical = 1.dp), style = Guga.song(11.sp, FontWeight.Bold, colors.ink), maxLines = 1)
            }
            BasicText(candidateMeta(c, season = index == 0), Modifier.padding(top = 2.dp), style = Guga.song(12.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickQueries(quick: List<String>, current: String, onPick: (String) -> Unit) {
    FlowRow(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        quick.forEachIndexed { i, q ->
            Box { Chip(q, selected = current == q, onClick = { onPick(q) }, Modifier.testTag("dm-quick-$i")) }
        }
    }
}


@Composable
private fun HitRow(a: DanmakuAnime, index: Int, onPick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).pressGraphics(press).pressable(press, label = "弹幕 ${a.title}", onClick = onPick).padding(vertical = 6.dp, horizontal = 6.dp).testTag("dm-hit-$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(a.title, Modifier.weight(1f), style = Guga.song(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (a.episodeCount > 0) BasicText("${a.episodeCount} 集", style = Guga.song(12.sp, color = colors.dim), maxLines = 1)
    }
}
