package com.gugaart.ui.tv.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.player.listenAgain
import com.gugaart.ui.player.BITRATES
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayWait
import com.gugaart.ui.player.RATES
import com.gugaart.ui.player.ShaderPreset
import com.gugaart.ui.player.WaitKind
import com.gugaart.ui.player.episodeHeadline
import com.gugaart.ui.player.playEpisode
import com.gugaart.ui.player.rateLabel
import com.gugaart.ui.player.shaderEntryVisible
import com.gugaart.ui.screens.detail.specLine
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tvbox.TvBoxCandidate
import com.gugaart.ui.tvbox.TvBoxEpisodeGridState
import com.gugaart.ui.tvbox.TvBoxLineKey
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.TvBoxUnifiedEpisode
import com.gugaart.ui.tvbox.TvLineList
import com.gugaart.ui.tvbox.TvLineListState
import com.gugaart.ui.tvbox.tvboxEpisodeNeeds
import com.gugaart.ui.tvbox.tvboxPanShort
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerSlots
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.SLEEP_CHOICES
import com.gugugaga.app.player.SleepChoice
import com.gugugaga.app.player.sleepChoiceLabel
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive










fun stepIndex(i: Int, n: Int, dir: Int): Int = if (n <= 0) 0 else (i + dir).coerceIn(0, n - 1)


internal enum class TvPanelItem(val id: String, val word: String, val english: String) {
    Eps("eps", "选集", "EPISODES"),
    Line("line", "线路", "LINES"),
    Guide("guide", "节目单", "GUIDE"),
    Sub("sub", "字幕", "SUBTITLES"),
    Audio("audio", "音轨", "AUDIO"),
    Speed("speed", "倍速", "SPEED"),
    Quality("quality", "画质", "QUALITY"),
    Core("core", "内核", "ENGINE"),
    Dm("dm", "弹幕", "DANMAKU");


    val key: String get() = "pr-$id"

    companion object {
        fun of(id: String?): TvPanelItem? = entries.firstOrNull { it.id == id }
    }
}




internal fun tvPanelItems(tvbox: Boolean, episodes: Boolean, lines: Boolean, cores: Boolean, guide: Boolean = false, live: Boolean = false): List<TvPanelItem> = TvPanelItem.entries.filter {
    when (it) {
        TvPanelItem.Speed, TvPanelItem.Dm -> !live
        TvPanelItem.Guide -> guide
        TvPanelItem.Eps -> episodes
        TvPanelItem.Line -> lines
        TvPanelItem.Quality -> !tvbox
        TvPanelItem.Core -> cores
        else -> true
    }
}


internal fun tvPanelLanding(rows: List<TvPanelItem>, lineTrouble: Boolean): TvPanelItem = when {
    lineTrouble && TvPanelItem.Line in rows -> TvPanelItem.Line
    TvPanelItem.Eps in rows -> TvPanelItem.Eps
    TvPanelItem.Line in rows -> TvPanelItem.Line
    else -> TvPanelItem.Sub
}





internal class TvEpisodeCells(val ids: List<String?>, val home: Int)


internal fun tvEpisodeCells(ids: List<String>, current: String, next: String?): TvEpisodeCells {
    val c = ids.indexOf(current)
    val cells: List<String?> = if (c < 0) listOf<String?>(null) + ids else ids.mapIndexed { i, id -> id.takeIf { i != c } }
    val all = c.coerceAtLeast(0)
    val home = next?.let(cells::indexOf)?.takeIf { it >= 0 } ?: if (c in 0 until ids.lastIndex) c + 1 else all
    return TvEpisodeCells(cells, home)
}


internal object TvPanelSpec {
    val W = 396.dp
    val RULE_H = 4.dp

    val TITLE_TOP = 54.dp
    val ROWS_TOP = 112.dp
    val ROW_H = 112.dp
    val PAD = 18.dp


    val VALUE_LINE = 29.sp
    val NOTE = 21.sp
    val NOTE_LINE = 25.sp
    val STATUS_TOP = 918.dp
    val STATUS_H = 36.dp
    val LINE_TOP = 966.dp


    const val FADE_MS = 200


    val SHEET_W = 520.dp
}


@Stable
internal class TvSidePanel(row: TvPanelItem?, strip: Boolean) {

    var row: TvPanelItem? by mutableStateOf(row)
        private set


    var page: TvPanelItem? by mutableStateOf(null)
        private set


    var strip: Boolean by mutableStateOf(strip)
        private set


    var from: String? = null


    private var direct = false

    var lines = TvLineListState()
        private set
    var sheet = TvPanelListState()
        private set
    var grid = TvBoxEpisodeGridState()
        private set

    fun open(row: TvPanelItem?, from: String? = null) {
        strip = false
        page = null
        direct = false
        this.from = from
        this.row = row
    }

    fun openPage(p: TvPanelItem) {
        row = p
        lines = TvLineListState()
        sheet = TvPanelListState()
        page = p
    }

    fun openLines(from: String?) {
        openPage(TvPanelItem.Line)
        strip = false
        direct = true
        this.from = from
    }

    fun openStrip() {
        grid = TvBoxEpisodeGridState()
        row = null
        page = null
        strip = true
    }


    fun backToRows() {
        if (direct) close() else page = null
    }

    fun close() {
        row = null
        page = null
        strip = false
        direct = false
    }
}






internal class TvPanelRow(
    val value: String, val end: String? = null, val arrows: Boolean = false, val less: Boolean = false, val more: Boolean = false,
    val now: String? = null, val note: String? = null,
)


private fun valueRow(values: List<String>, at: Int, end: String? = "${at + 1} / ${values.size}"): TvPanelRow =
    TvPanelRow(values.getOrNull(at) ?: "—", end.takeIf { values.size > 1 }, values.size > 1, at > 0, at < values.lastIndex)


private fun trackRow(names: List<com.gugaart.ui.data.TrackName?>, at: Int): TvPanelRow =
    valueRow(names.map { n -> if (n == null) "关" else if (n.apart == null) n.line else n.plain }, at).let { r ->
        TvPanelRow(r.value, r.end, r.arrows, r.less, r.more, note = names.getOrNull(at)?.takeIf { it.apart != null }?.below)
    }


private fun TextStyle.tight(line: TextUnit): TextStyle = copy(lineHeight = line, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))


private fun nearestScale(scale: Double): Int = com.gugaart.ui.data.SUB_SCALES.indices.minBy { kotlin.math.abs(com.gugaart.ui.data.SUB_SCALES[it] - scale) }


private class PanelEpisode(val id: String, val number: Int?, val name: String, val season: Int?)


internal class TvPanelGrid(val episodes: List<TvBoxUnifiedEpisode>, val current: Int?, val needs: Map<Int, String>, val play: (Int) -> Unit)


internal interface TvPanelModel {

    val rows: List<TvPanelItem>
    fun rowOf(p: TvPanelItem): TvPanelRow


    fun step(p: TvPanelItem, dir: Int)
    fun ok(p: TvPanelItem)


    fun sheetOf(p: TvPanelItem): TvPanelSheet


    fun step(e: TvPanelEntry?, dir: Int)
    fun releaseStep()


    fun fresh()


    val lines: TvPanelLines?


    fun pickLine(key: TvBoxLineKey?)


    val grid: TvPanelGrid?


    fun osdRows(open: (TvPanelItem) -> Unit): List<TvOsdRow>
}





@Composable
internal fun rememberTvPanelModel(
    play: PlaySession,
    snapState: State<PlayerSnapshot>,
    danmaku: PlayerDanmaku,
    slots: PlayerSlots,
    side: TvSidePanel,
    wait: PlayWait,
    sleepLeft: String?,
    close: () -> Unit,
    retry: () -> Unit,
): TvPanelModel {
    val g = LocalGraph.current
    val controller = play.controller
    val scope = rememberCoroutineScope()
    val snap by snapState
    val open = side.row != null
    val tvbox = TvBoxRef.isTvBox(snap.itemId)
    val eps = com.gugaart.ui.player.LocalPlayerEpisodes.current
    val engine by controller.engineFlow.collectAsState()
    val panelLines = rememberTvPanelLines(play, snap, wait, g, active = open)


    val unified = panelLines?.takeIf { TvBoxRef.parse(snap.itemId)?.no != null }
    val merged = unified?.list?.playable.orEmpty()
    val episodes = remember(merged, snap.episodes, eps?.episodes, snap.itemId) {
        when {
            merged.isNotEmpty() -> merged.map { PanelEpisode(unified!!.work.episodeNo(it.number).routeId, com.gugaart.ui.tvbox.tvboxPlainNumber(it.number), it.label, null) }


            snap.episodes.isNotEmpty() && play.queueLine?.label(snap.itemId) == null -> snap.episodes.filter { it.locationType != "Virtual" || it.id == snap.itemId }.mapIndexed { i, e -> PanelEpisode(e.id, e.indexNumber ?: (i + 1).takeIf { tvbox }, e.name, e.parentIndexNumber) }
            else -> eps?.episodes.orEmpty().filter { !it.unaired }.map { PanelEpisode(it.id, it.episodeNo, it.name, null) }
        }
    }
    val cells = remember(episodes, snap.itemId, snap.next?.id) { tvEpisodeCells(episodes.map { it.id }, snap.itemId, snap.next?.id) }
    val byId = remember(episodes) { episodes.associateBy { it.id } }
    val nowEpisode = byId[snap.itemId]
    val nowWord = nowEpisode?.number?.let { com.gugaart.ui.player.episodeWord(it, nowEpisode.name) }

    var pendingEp by remember(snap.itemId) { mutableStateOf<Pair<String?, Boolean>?>(null) }
    fun epAt(): Int = pendingEp?.let { (id, all) -> if (all) cells.ids.indexOf(null) else cells.ids.indexOf(id) }?.takeIf { it >= 0 } ?: cells.home
    fun epText(e: PanelEpisode): String {
        val season = e.season?.takeIf { s -> nowEpisode?.season.let { it != null && it != s } }
        val head = episodeHeadline(e.number, e.name)
        return when {
            season == null -> head
            season == 0 -> "特别篇 $head"
            else -> "第 $season 季 $head"
        }
    }



    var pendingLine by remember(panelLines?.work) { mutableStateOf<TvBoxLineKey?>(null) }

    fun lineAt(): Int = pendingLine?.let { k -> panelLines?.others?.indexOfFirst { it.key == k } }?.let { it + 1 } ?: 0


    val store = com.gugaart.ui.screens.settings.rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val subs = remember(snap.subtitles, snap.resolved) { com.gugaart.ui.player.orderedSubtitles(snap) }
    val subAt = if (snap.subtitleIndex == null) 0 else subs.indexOfFirst { it.index == snap.subtitleIndex } + 1
    val subStyle = prefs.subStyle
    val subFonts = com.gugaart.ui.player.rememberSubtitleFontChoices()

    val second = com.gugaart.ui.player.rememberSecondSubtitleRow(play, snap)

    val bestHint = com.gugaart.ui.subtitle.AutoBestBoard.hintFor(snap.itemId)

    var timingDown by remember { mutableStateOf<kotlin.time.TimeSource.Monotonic.ValueTimeMark?>(null) }
    val boost = com.gugaart.ui.player.rememberAudioBoostRows(play)

    val hand = com.gugaart.ui.player.rememberHandMarkEditor(play, snap)



    val shaderVisible = shaderEntryVisible(engine?.shaders != null, com.gugaart.ui.data.LocalFontImport.current != null)
    val shaderKey = com.gugaart.ui.data.shaderItemKey(snap.item?.seriesId, snap.itemId)
    val shader = prefs.shaderFor(shaderKey)

    val shapes = com.gugaart.ui.player.rememberPictureTools(play)
    val shape = com.gugaart.ui.player.rememberShownShape(play)

    val sources = if (open && !tvbox) com.gugaart.ui.player.rememberPlayerSources(play, snap) else null


    val coreOpts = remember(play) { com.gugaart.ui.player.coreOptionsFor(play, g) }

    val settingsNow by g.settings.state.collectAsState()
    val coreGlobal = remember(settingsNow) { com.gugaart.ui.player.currentEnginePref(g) }
    val corePref = remember(settingsNow, snap.itemId, play) { com.gugaart.ui.player.filmEnginePref(play, g) }

    val coreShown = com.gugaart.ui.player.shownEnginePref(corePref, snap.engineId)


    val settings by danmaku.settingsState.collectAsState()
    val render = remember(settings) { danmaku.prefsNow().render }
    val dmFonts = com.gugaart.ui.player.rememberDanmakuFontChoices(danmaku, render.font)
    val dmConfigured = com.gugaart.ui.danmaku.rememberDanmakuConfigured()
    val dmOff = (danmaku.state.phase == com.gugugaga.danmaku.match.DanmakuPhase.Unconfigured || !dmConfigured) &&
        com.gugaart.ui.player.LocalDanmakuSlotOverride.current == null &&
        com.gugaart.ui.player.DanmakuPickerBoard.stateOverride == null
    fun setDanmaku(on: Boolean) = danmaku.updateRender("enabled" to JsonPrimitive(on))


    val live = remember(snap.itemId) { com.gugaart.ui.tvbox.TvBoxLives.placeOf(snap.itemId)?.takeIf { com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId) } }
    val guide = live?.let { p -> p.ref.site.removePrefix(com.gugaart.ui.tvbox.LIVE_SITE).toIntOrNull()?.let { com.gugaart.ui.tvbox.rememberTvGuide(p.ref.sub, it, p.name)?.takeIf { g -> g.channel == p.name } } }

    val shown = tvPanelItems(
        tvbox,
        episodes = eps != null || episodes.size > 1,
        lines = panelLines != null,
        cores = com.gugaart.ui.player.coreWordVisible(coreOpts),
        guide = guide?.list?.isNotEmpty() == true,
        live = live != null,
    )
    val needs = remember(merged, unified?.status) { merged.mapNotNull { e -> tvboxEpisodeNeeds(e, unified?.status)?.let { e.number to tvboxPanShort(it) } }.toMap() }
    val gridOf = remember(merged, needs, episodes, eps, snap.itemId, unified?.list) {
        when {
            eps != null || episodes.isEmpty() -> null

            merged.isNotEmpty() -> TvPanelGrid(unified!!.list.episodes, TvBoxRef.parse(snap.itemId)?.no, needs) { n -> g.playEpisode(unified.work.episodeNo(n).routeId) }

            else -> {
                val twice = episodes.map { it.number }.let { ns -> ns.any { it == null } || ns.toSet().size < ns.size }
                val ref = TvBoxRef.parse(snap.itemId) ?: TvBoxRef("", "", "")
                fun no(i: Int) = if (twice) i + 1 else episodes[i].number!!
                TvPanelGrid(
                    episodes.mapIndexed { i, e -> TvBoxUnifiedEpisode(no(i), e.name.ifBlank { "第 ${no(i)} 集" }, listOf(TvBoxCandidate(ref.item, 0, i, "", e.name, "", 1, null, i))) },
                    episodes.indexOfFirst { it.id == snap.itemId }.takeIf { it >= 0 }?.let(::no), emptyMap(),
                ) { n -> episodes.indices.firstOrNull { no(it) == n }?.let { g.playEpisode(episodes[it].id) } }
            }
        }
    }

    return object : TvPanelModel {
        override val rows = shown
        override val lines = panelLines
        override val grid = gridOf

        override fun fresh() {
            pendingEp = null
            pendingLine = null
            timingDown = null
        }

        override fun rowOf(p: TvPanelItem): TvPanelRow = when (p) {
            TvPanelItem.Eps -> {
                val at = epAt()
                val e = cells.ids.getOrNull(at)?.let(byId::get)
                TvPanelRow(
                    e?.let(::epText) ?: "全部选集", nowWord?.let { "正在播放 $it" },
                    arrows = cells.ids.size > 1, less = at > 0, more = at < cells.ids.lastIndex, now = nowWord,
                )
            }
            TvPanelItem.Line -> {
                val all = listOf(panelLines?.current ?: "—") + panelLines?.others.orEmpty().map { it.text }
                val at = lineAt()
                valueRow(all, at).let { r -> TvPanelRow(r.value, if (at == 0) "正在播放".takeIf { panelLines?.steady == true } else r.end, r.arrows, r.less, r.more, now = all.first()) }
            }
            TvPanelItem.Sub -> trackRow(
                listOf(null) + subs.map { com.gugaart.ui.player.trackLabel(snap, it, "Subtitle") }, subAt.coerceAtLeast(0),
            ).let { r ->
                val hint = when (bestHint?.action) {
                    com.gugaart.ui.subtitle.HintAction.Use -> "找到匹配字幕"
                    com.gugaart.ui.subtitle.HintAction.Undo -> "已自动加载"
                    else -> null
                }
                if (hint == null) r else TvPanelRow(r.value, hint, r.arrows, r.less, r.more, note = r.note)
            }
            TvPanelItem.Audio -> trackRow(snap.audio.map { com.gugaart.ui.player.trackLabel(snap, it, "Audio") }, snap.audio.indexOfFirst { it.selected }.coerceAtLeast(0))
            TvPanelItem.Speed -> valueRow(RATES.map(::rateLabel), rateAt())
            TvPanelItem.Guide -> TvPanelRow(guide?.now?.title ?: guide?.next?.title ?: "—")
            TvPanelItem.Quality -> TvPanelRow(if (snap.maxBitrateMbps > 0) "${snap.maxBitrateMbps.toInt()} Mbps" else "原画")
            TvPanelItem.Core -> TvPanelRow(com.gugaart.ui.player.engineShort(snap.engineId))
            TvPanelItem.Dm -> if (dmOff) TvPanelRow("未配置") else valueRow(listOf("关", "开"), if (render.enabled) 1 else 0, end = null)
        }

        override fun step(p: TvPanelItem, dir: Int) {
            when (p) {
                TvPanelItem.Eps -> stepIndex(epAt(), cells.ids.size, dir).let { i -> pendingEp = cells.ids.getOrNull(i) to (cells.ids.getOrNull(i) == null) }
                TvPanelItem.Line -> pendingLine = panelLines?.others?.getOrNull(stepIndex(lineAt(), 1 + panelLines.others.size, dir) - 1)?.key
                TvPanelItem.Sub -> stepIndex(subAt, 1 + subs.size, dir).let { i -> if (i != subAt) play.chooseSubtitle(if (i == 0) null else subs.getOrNull(i - 1)?.index) }
                TvPanelItem.Audio -> {
                    val at = snap.audio.indexOfFirst { it.selected }.coerceAtLeast(0)
                    val i = stepIndex(at, snap.audio.size, dir)
                    if (i != at) snap.audio.getOrNull(i)?.index?.let(controller::selectAudio)
                }
                TvPanelItem.Speed -> stepIndex(rateAt(), RATES.size, dir).let { i -> if (i != rateAt()) controller.setRate(RATES[i]) }
                TvPanelItem.Dm -> if (!dmOff && render.enabled != (dir > 0)) setDanmaku(dir > 0)
                TvPanelItem.Quality, TvPanelItem.Core, TvPanelItem.Guide -> Unit
            }
        }

        override fun ok(p: TvPanelItem) {
            when (p) {
                TvPanelItem.Eps -> cells.ids.getOrNull(epAt())?.let { id ->
                    g.playEpisode(id)
                    close()
                } ?: side.openStrip()
                TvPanelItem.Line -> {
                    val k = panelLines?.others?.getOrNull(lineAt() - 1)?.key

                    if (k == null) side.openPage(p) else if (panelLines.switch(k)) pendingLine = null
                }
                TvPanelItem.Dm -> if (dmOff) g.nav.navigate(Route.Settings("danmaku")) else side.openPage(p)
                else -> side.openPage(p)
            }
        }

        override fun pickLine(key: TvBoxLineKey?) {
            val l = panelLines ?: return
            if (key == null) {
                l.auto()

                if (snap.phase == PlayPhase.Error) {
                    close()
                    retry()
                }
                return
            }
            if (l.openShare(key) || !l.switch(key)) return
            pendingLine = null
            if (snap.phase == PlayPhase.Error) close() else side.backToRows()
        }

        override fun sheetOf(p: TvPanelItem): TvPanelSheet = when (p) {
            TvPanelItem.Sub -> TvPanelSheet(p.word, p.english, "${subs.size} 条".takeIf { subs.isNotEmpty() }, subEntries())
            TvPanelItem.Audio -> TvPanelSheet(p.word, p.english, "${snap.audio.size} 条".takeIf { snap.audio.isNotEmpty() }, audioEntries())
            TvPanelItem.Speed -> TvPanelSheet(p.word, p.english, null, speedEntries())
            TvPanelItem.Quality -> qualityEntries().let { list -> TvPanelSheet(p.word, p.english, null, list, home = list.firstOrNull { it.selected }?.key) }
            TvPanelItem.Core -> coreEntries().let { list -> TvPanelSheet(p.word, p.english, null, list, home = list.firstOrNull { it.selected }?.key, info = true) }
            TvPanelItem.Dm -> TvPanelSheet(p.word, p.english, null, dmEntries())
            TvPanelItem.Guide -> guideEntries().let { list -> TvPanelSheet(p.word, p.english, null, list, home = list.firstOrNull { it.selected }?.key) }
            TvPanelItem.Eps, TvPanelItem.Line -> TvPanelSheet(p.word, p.english, null, emptyList())
        }

        private fun rateAt(): Int = com.gugaart.ui.player.rateIndex(snap.rate)


        private fun dial(key: String, title: String, values: List<String>, at: Int, note: String? = null, ok: (() -> Unit)? = null, apply: (Int) -> Unit) = TvPanelEntry(
            key, TvEntryKind.Value, title, values.getOrNull(at), note, less = at > 0, more = at < values.lastIndex, ok = ok,
            step = { d -> stepIndex(at, values.size, d).let { i -> if (i != at) apply(i) } },
        )

        private fun subEntries(): List<TvPanelEntry> = buildList {

            if (snap.item != null) add(
                TvPanelEntry("pr-sub-search", TvEntryKind.Action, "搜索字幕", "›", com.gugaart.ui.subtitle.tvSubRowDetail(bestHint)) { com.gugaart.ui.subtitle.SubtitleSearchBoard.openInPlayer(play, g) },
            )

            if (snap.subtitleIndex != null) add(
                TvPanelEntry(
                    "pr-sub-timing", TvEntryKind.Value, "字幕时间", com.gugaart.ui.player.subtitleTimingText(snap.subtitleDelayMs), less = true, more = true,
                    step = { d ->
                        val mark = timingDown ?: kotlin.time.TimeSource.Monotonic.markNow().also { timingDown = it }
                        play.stepSubtitleTiming(d * com.gugaart.ui.player.subtitleTimingStep(mark.elapsedNow().inWholeMilliseconds))
                    },
                    ok = { play.setSubtitleTiming(0) },
                ),
            )
            add(
                dial("pr-sub-scale", "字号", com.gugaart.ui.data.SUB_SCALES.map { com.gugaart.ui.data.subScaleText(it) }, nearestScale(subStyle.scale)) { i ->
                    store.update { it.copy(subStyle = it.subStyle.copy(scale = com.gugaart.ui.data.SUB_SCALES[i])) }
                },
            )
            val fine = com.gugaart.ui.player.subFineRows(engine?.id, com.gugaart.ui.player.isHdrPicture(snap))
            if (fine.position) {
                val max = com.gugaart.ui.player.subMarginMaxPercent(subStyle, engine?.id)
                add(dial("pr-sub-position", "字幕位置", (0..max).map { "$it%" }, com.gugaart.ui.player.subMarginPercent(subStyle, engine?.id)) { i -> store.update { it.copy(subStyle = it.subStyle.copy(marginY = i / 100.0)) } })
            }
            if (fine.outline) {
                val all = com.gugaart.ui.data.SubOutline.entries
                add(dial("pr-sub-outline", "描边", all.map { it.label }, all.indexOf(subStyle.outline)) { i -> store.update { it.copy(subStyle = it.subStyle.copy(outline = all[i])) } })
            }
            if (fine.brightness) {
                val all = com.gugaart.ui.data.SUB_HDR_LEVELS
                add(dial("pr-sub-hdr", "HDR 调暗", all.map { com.gugaart.ui.data.subHdrText(it) }, all.indexOf(subStyle.hdrDim).coerceAtLeast(0)) { i -> store.update { it.copy(subStyle = it.subStyle.copy(hdrDim = all[i])) } })
            }
            add(dial("pr-sub-font", "字体", subFonts.map { it.label }, subFonts.indexOfFirst { it.selected }.coerceAtLeast(0), subFonts.firstOrNull { it.selected }?.note) { i -> subFonts.getOrNull(i)?.pick?.invoke() })
            second?.let { r -> add(dial("pr-sub-second", "第二字幕", listOf("关") + r.names.map { it.plain }, r.at, r.below) { i -> r.pick(i) }) }
            if (snap.subtitleIndex != null) addAll(translateEntries())
            add(TvPanelEntry("pr-sub-off", TvEntryKind.Choice, "关", selected = snap.subtitleIndex == null) { play.chooseSubtitle(null) })
            for (t in subs) {
                val name = com.gugaart.ui.player.trackLabel(snap, t, "Subtitle")
                add(
                    TvPanelEntry("pr-sub-${t.index}", TvEntryKind.Choice, name.plain, note = name.below, selected = t.index == snap.subtitleIndex) { play.chooseSubtitle(t.index) },
                )
            }

            if (subs.isNotEmpty()) add(TvPanelEntry("pr-sub-again", TvEntryKind.Action, "回听 10 秒") { play.listenAgain() })
        }


        private fun translateEntries(): List<TvPanelEntry> = buildList {
            val client = g.session.session.value?.client
            val can = com.gugaart.ui.subtitle.SubtitleSimplify.available(play, client)
            if (can) add(
                TvPanelEntry("pr-sub-simplify", TvEntryKind.Action, "转换为简体") { scope.launch { play.flash(com.gugaart.ui.subtitle.SubtitleSimplify.run(play, client)) } },
            )
            val job = com.gugaart.ui.subtitle.SubtitleTranslate.current?.takeIf { it.itemId == snap.itemId }
            if (job?.running == true) {
                add(TvPanelEntry("pr-sub-ai-stop", TvEntryKind.Action, "AI 翻译", "停止", "已翻译 ${job.done} / ${job.total} 句") { com.gugaart.ui.subtitle.SubtitleTranslate.stop() })
            } else if (can && !com.gugaart.ui.subtitle.isAiTranslated(snap.subtitleIndex)) {
                fun start(both: Boolean): () -> Unit = { com.gugaart.ui.subtitle.SubtitleTranslate.start(play, g.session.session.value?.client, g.deps.secure, both, g.scope) }
                add(TvPanelEntry("pr-sub-ai", TvEntryKind.Action, "AI 翻译为中文", note = job?.failed, ok = start(false)))
                add(TvPanelEntry("pr-sub-ai2", TvEntryKind.Action, "AI 翻译 · 双语", ok = start(true)))
            }
        }

        private fun audioEntries(): List<TvPanelEntry> = buildList {

            boost?.let { r ->
                if (r.canDialogue) add(dial("pr-dialogue", "对白增强", listOf("关", "开"), if (r.dialogue) 1 else 0, r.note, ok = { r.setDialogue(!r.dialogue) }) { i -> r.setDialogue(i == 1) })
                add(dial("pr-gain", "音量增益", r.gainLabels, r.gainAt, r.note) { i -> r.setGain(i) })
            }
            for ((i, t) in snap.audio.withIndex()) {
                val name = com.gugaart.ui.player.trackLabel(snap, t, "Audio")
                add(TvPanelEntry("pr-audio-${t.index ?: "x$i"}", TvEntryKind.Choice, name.plain, note = name.below, selected = t.selected) { t.index?.let(controller::selectAudio) })
            }
        }


        private fun guideEntries(): List<TvPanelEntry> = guide?.list.orEmpty().filter { it.start < 24 * 60 }.mapIndexed { i, e ->
            TvPanelEntry("pr-guide-$i", TvEntryKind.Choice, e.title, value = com.gugaart.tvbox.TvBoxEpg.clock(e.start), selected = e == guide?.now) {}
        }

        private fun speedEntries(): List<TvPanelEntry> = buildList {

            val at = SLEEP_CHOICES.indexOf(snap.sleep?.choice ?: SleepChoice.Off).coerceAtLeast(0)
            add(dial("pr-sleep", "定时关闭", SLEEP_CHOICES.map { com.gugaart.ui.data.upstreamText(sleepChoiceLabel(it)) }, at, sleepLeft?.takeIf { snap.sleep?.deadlineMs != null }?.let { "剩余 $it" }) { i -> controller.setSleepTimer(SLEEP_CHOICES[i]) })
            for ((i, r) in RATES.withIndex()) add(TvPanelEntry("pr-rate-$i", TvEntryKind.Choice, rateLabel(r), selected = i == rateAt()) { controller.setRate(r) })
            hand?.let { h -> addAll(markEntries(h)) }
        }


        private fun markEntries(h: com.gugaart.ui.player.HandMarkEditor): List<TvPanelEntry> = buildList {
            fun now() = controller.clock.value.positionMs.toLong()
            for ((part, title) in com.gugaart.ui.player.MARK_TITLES) {
                val set = h.at(part)
                add(
                    TvPanelEntry(
                        "pr-mark-${part.name}", TvEntryKind.Value, title,
                        if (set == null) "记为当前位置" else com.gugaart.ui.player.markValueText(part, h.mark, set), less = set != null, more = set != null,
                        ok = { h.set(part, now()) },
                        step = { d -> if (set != null) h.set(part, set + d * 1000L, quiet = true) },
                    ),
                )
            }
            if (!h.mark.empty) add(TvPanelEntry("pr-mark-clear", TvEntryKind.Action, "清除片头片尾标记") { h.clear() })
        }

        private fun qualityEntries(): List<TvPanelEntry> = buildList {
            val spec = specLine(snap.resolved?.mediaSource)?.substringBefore(" · ")
            for ((i, b) in BITRATES.withIndex()) {
                add(TvPanelEntry("pr-q-$i", TvEntryKind.Choice, if (b == 0.0) "原画" else "${b.toInt()} Mbps", if (b == 0.0) spec else "转码", selected = b == snap.maxBitrateMbps) { controller.setMaxBitrate(b) })
            }

            sources?.takeIf { it.sources.size > 1 }?.let { st ->
                add(TvPanelEntry("pr-source", TvEntryKind.Heading, st.sectionTitle, st.progressText.searching.firstOrNull() ?: st.progressText.summary))
                for ((i, s) in st.sources.withIndex()) {
                    val t = st.rowText(s)
                    val playing = com.gugaart.ui.player.isPlayingSource(play, snap, s)
                    add(
                        TvPanelEntry("pr-source-$i", TvEntryKind.Choice, t.title, "推荐".takeIf { t.recommended && !playing }, t.spec.ifEmpty { null }, selected = playing) {
                            if (!playing) {
                                st.pick(s)
                                com.gugaart.ui.player.choosePlayerSource(play, g, snap, s)
                            }
                        },
                    )
                }
            }
            if (shaderVisible) add(shaderEntry())
            if (shapes) add(shapeEntry())
        }


        private fun shapeEntry() = com.gugaart.ui.player.PictureShape.of(shape).let { now ->
            val all = com.gugaart.ui.player.PictureShape.entries
            dial("pr-shape", com.gugaart.ui.player.SHAPE_WORD, all.map { it.label }, now.ordinal, now.note) { i -> controller.setAspect(all[i].mode) }
        }


        private fun shaderEntry() = dial("pr-shader", "着色器增强", ShaderPreset.entries.map { it.label.replace(" 模式 ", " ") }, ShaderPreset.entries.indexOf(shader).coerceAtLeast(0), shader.note) { i -> store.update { it.withItemShader(shaderKey, ShaderPreset.entries[i]) } }

        private fun coreEntries(): List<TvPanelEntry> = buildList {
            for (o in coreOpts) {
                val auto = o.pref == com.gugugaga.app.player.EnginePref.Auto
                add(
                    TvPanelEntry("pr-core-${o.pref.id}", TvEntryKind.Choice, o.label, if (auto) "当前 ${com.gugaart.ui.player.engineShort(snap.engineId)}" else null, o.note, selected = o.pref == coreShown) {
                        com.gugaart.ui.player.PlayerRestart.switchEngine(play, g, o.pref)
                    },
                )
            }
            if (corePref != coreGlobal) add(
                TvPanelEntry("pr-core-default", TvEntryKind.Action, "设为默认", coreOpts.firstOrNull { it.pref == corePref }?.label) { com.gugaart.ui.player.setEngineDefault(play, g, corePref) },
            )

            if (tvbox && shaderVisible) add(shaderEntry())
            if (tvbox && shapes) add(shapeEntry())
        }


        private fun dmEntries(): List<TvPanelEntry> = listOf(
            TvPanelEntry("pr-dm-source", TvEntryKind.Action, "弹幕来源", "›", com.gugaart.ui.player.DanmakuSeasonGuard.status(snap.itemId) ?: slots.danmakuStatus?.invoke()) { com.gugaart.ui.player.DanmakuPickerBoard.open = true },
            dial("pr-dm-size", "字号", com.gugaart.ui.data.SUB_SCALES.map { com.gugaart.ui.screens.settings.scaleText(it) }, nearestScale(render.fontScale)) { i -> danmaku.updateRender("fontScale" to JsonPrimitive(com.gugaart.ui.data.SUB_SCALES[i])) },
            dial("pr-dm-font", "字体", dmFonts.map { it.label }, dmFonts.indexOfFirst { it.selected }.coerceAtLeast(0), dmFonts.firstOrNull { it.selected }?.note) { i -> dmFonts.getOrNull(i)?.pick?.invoke() },
        )

        override fun step(e: TvPanelEntry?, dir: Int) {
            e?.step?.invoke(dir)
        }

        override fun releaseStep() {
            timingDown = null
        }

        override fun osdRows(open: (TvPanelItem) -> Unit): List<TvOsdRow> = rows.map { p ->
            val value = when (p) {
                TvPanelItem.Eps -> nowWord ?: snap.item?.let { e -> e.indexNumber?.let { com.gugaart.ui.player.episodeWord(it, e.name) } }
                TvPanelItem.Line -> panelLines?.current
                TvPanelItem.Sub -> com.gugaart.ui.player.subtitleWordValue(snap, brief = true)
                TvPanelItem.Audio -> com.gugaart.ui.player.audioWordValue(snap, brief = true)
                else -> rowOf(p).value
            }
            TvOsdRow(p.id, p.word, value) { if (p == TvPanelItem.Dm && dmOff) g.nav.navigate(Route.Settings("danmaku")) else open(p) }
        }
    }
}


@Composable
internal fun TvPanelPaper() {
    val dark = TvPlayerSpec.DARK
    Box(
        Modifier.fillMaxSize().drawBehind {
            val x = TvPlayerSpec.INSET.toPx()
            val w = TvPlayerSpec.VIDEO_W.toPx()
            val h = TvPlayerSpec.VIDEO_H.toPx()
            drawRect(dark, Offset.Zero, Size(size.width, x))
            drawRect(dark, Offset(0f, x), Size(x, h))
            drawRect(dark, Offset(x + w, x), Size(size.width - x - w, h))
            drawRect(dark, Offset(0f, x + h), Size(size.width, size.height - x - h))
        },
    )
}





@Composable
internal fun TvPanelPage(
    play: PlaySession,
    snap: PlayerSnapshot,
    model: TvPanelModel,
    side: TvSidePanel,
    clock: StateFlow<ClockSnapshot>,
    duration: Double,
    heat: FloatArray,
    speed: State<String?>,
    changing: PlayWait,
    picture: @Composable BoxScope.() -> Unit,
) {
    val colors = Guga.colors
    Box(Modifier.padding(start = TvPlayerSpec.INSET, top = TvPlayerSpec.INSET).size(TvPlayerSpec.VIDEO_W, TvPlayerSpec.VIDEO_H).border(1.dp, colors.line).testTag("tv-player-inset"), content = picture)
    TvLiveTimeline(clock, duration, heat, snap, focused = false, modifier = Modifier.padding(start = TvPlayerSpec.INSET, top = 842.dp + 56.dp).width(TvPlayerSpec.VIDEO_W))
    Box(Modifier.fillMaxSize().testTag("tv-player-margin")) {
        val page = side.page



        val still = LocalMotionPrefs.current.reducedMotion
        val first = remember { booleanArrayOf(true) }
        key(page) {
            val cover = remember { Animatable(if (first[0] || still) 0f else 1f) }
            LaunchedEffect(Unit) {
                first[0] = false
                cover.animateTo(0f, tween(TvPanelSpec.FADE_MS))
            }
            Box(
                Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    val x = (TvPlayerSpec.INSET + TvPlayerSpec.VIDEO_W).toPx()
                    if (cover.value > 0f) drawRect(TvPlayerSpec.DARK.copy(alpha = cover.value), Offset(x, 0f), Size(size.width - x, size.height))
                },
            ) {
                val at = Modifier.padding(start = TvPlayerSpec.PANEL_LEFT, top = TvPlayerSpec.INSET).width(TvPanelSpec.W)
                when (page) {
                    null -> TvPanelRows(model, side)
                    TvPanelItem.Line -> TvLineList(model.lines?.table ?: com.gugaart.ui.tvbox.TvBoxLineTable.EMPTY, model::pickLine, at, side.lines)
                    else -> {
                        val sheet = model.sheetOf(page)
                        TvPanelList(sheet, side.sheet, at, footer = if (sheet.info) ({ TvPlayInfo(play.controller, snap, speed.value) }) else null)
                    }
                }
            }
        }
        if (side.page == null) TvPanelStatus(model.lines, changing)
    }
}


@Composable
internal fun BoxScope.TvErrorLines(model: TvPanelModel, side: TvSidePanel) {
    val line = Guga.colors.line
    Box(Modifier.align(Alignment.TopEnd).width(TvPanelSpec.SHEET_W).fillMaxHeight().background(TvPlayerSpec.DARK).drawBehind { drawLine(line, Offset(0.5f, 0f), Offset(0.5f, size.height), 1.dp.toPx()) })
    TvLineList(
        model.lines?.table ?: com.gugaart.ui.tvbox.TvBoxLineTable.EMPTY, model::pickLine,
        Modifier.padding(start = TvPlayerSpec.PANEL_LEFT, top = TvPlayerSpec.INSET).width(TvPanelSpec.W), side.lines,
    )
}


@Composable
private fun TvPanelRows(model: TvPanelModel, side: TvSidePanel) {
    val colors = Guga.colors
    val rows = model.rows
    TvGroup("panel", rows.map { it.key }, horizontal = false, default = side.row?.key)
    Box(Modifier.offset(TvPlayerSpec.PANEL_LEFT, TvPlayerSpec.INSET).size(TvPanelSpec.W, TvPanelSpec.RULE_H).background(colors.ink))
    Box(Modifier.offset(TvPlayerSpec.PANEL_LEFT, TvPanelSpec.TITLE_TOP).size(TvPanelSpec.W, 44.dp), contentAlignment = Alignment.CenterStart) {
        BasicText("播放设置", style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.08.em), maxLines = 1)
    }
    for ((i, p) in rows.withIndex()) key(p) {
        TvPanelRowBox(p, model.rowOf(p), Modifier.offset(TvPlayerSpec.PANEL_LEFT, TvPanelSpec.ROWS_TOP + TvPanelSpec.ROW_H * i)) { model.ok(p) }
    }
}




@Composable
private fun TvPanelRowBox(p: TvPanelItem, row: TvPanelRow, modifier: Modifier, onOk: () -> Unit) {
    val colors = Guga.colors
    TvBlockFocus(
        p.key, onOk, modifier.size(TvPanelSpec.W, TvPanelSpec.ROW_H).panelRule(colors.line),
        label = listOfNotNull(p.word, row.value, row.note, row.end).joinToString(" "), kind = TvFocusKind.Row,
    ) { focused ->
        val text = if (focused) row.value else row.now ?: row.value
        val ink = if (focused) colors.onInk else colors.ink
        Box(Modifier.size(TvPanelSpec.W, TvPanelSpec.ROW_H).testTag(if (focused) "tv-panel-row-focused" else "tv-panel-row").padding(horizontal = TvPanelSpec.PAD)) {
            BasicText(p.word, Modifier.align(Alignment.TopStart).padding(top = 16.dp), style = Guga.song(29.sp, FontWeight.Black, ink, letterSpacing = 0.06.em), maxLines = 1)
            if (focused && row.end != null) BasicText(row.end, Modifier.align(Alignment.TopEnd).padding(top = 22.dp).testTag("tv-panel-row-end"), style = Guga.note(23.sp, GugaColors.SEAL_ON_INK), maxLines = 1)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(58.dp)) {
                if (focused && row.arrows) {
                    fun side(on: Boolean) = ink.copy(alpha = if (on) 1f else 0.22f)
                    BasicText("‹", Modifier.align(Alignment.CenterStart), style = Guga.numeral(38.sp, side(row.less)).copy(fontStyle = FontStyle.Normal), maxLines = 1)
                    BasicText("›", Modifier.align(Alignment.CenterEnd), style = Guga.numeral(38.sp, side(row.more)).copy(fontStyle = FontStyle.Normal), maxLines = 1)
                }
                val quiet = if (focused) colors.onInk else colors.dim
                Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp)) {
                    BasicText(
                        text, Modifier.fillMaxWidth().testTag("tv-panel-row-value"), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = Guga.song(25.sp, FontWeight.SemiBold, quiet).copy(textAlign = TextAlign.Center).let { if (row.note == null) it else it.tight(TvPanelSpec.VALUE_LINE) },
                    )
                    if (row.note != null) BasicText(
                        row.note, Modifier.fillMaxWidth().testTag("tv-panel-row-note"), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = Guga.song(TvPanelSpec.NOTE, color = quiet).copy(textAlign = TextAlign.Center).tight(TvPanelSpec.NOTE_LINE),
                    )
                }
            }
        }
    }
}





@Composable
private fun TvPanelStatus(lines: TvPanelLines?, changing: PlayWait) {
    val colors = Guga.colors
    val doing = when (changing.kind) {

        WaitKind.Moving -> changing.headline?.let { if (it.startsWith("切换")) "正在$it" else "正在切换到 $it" }
        WaitKind.Opening -> changing.fact?.let { "正在加载 $it" }
        else -> null
    }
    val arrived = lines?.arrived?.takeIf { doing == null }
    val text = doing ?: arrived?.let { "已切换到 $it" } ?: lines?.full
    val at = Modifier.offset(TvPlayerSpec.PANEL_LEFT, TvPanelSpec.STATUS_TOP)
    if (text != null) Box(at.size(TvPanelSpec.W, TvPanelSpec.STATUS_H).testTag("tv-panel-status"), contentAlignment = Alignment.CenterStart) {
        BasicText(text, style = Guga.song(24.sp, color = if (doing != null || arrived != null) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val line = Modifier.offset(TvPlayerSpec.PANEL_LEFT, TvPanelSpec.LINE_TOP)
    if (doing != null) TvWaitLine(TvPanelSpec.W, TvPanelSpec.W / 3, line)
    else if (lines != null) Box(line.size(TvPanelSpec.W, TvPanelSpec.RULE_H).background(colors.ink.copy(alpha = 0.25f)))
}
