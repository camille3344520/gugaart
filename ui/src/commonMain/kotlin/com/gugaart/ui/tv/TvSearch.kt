package com.gugaart.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.highlighted
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Pinyin
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.search.SearchIndex
import com.gugaart.ui.screens.search.TitleHit
import com.gugaart.ui.screens.search.loadLibraryIndex
import com.gugaart.ui.screens.search.rememberAsyncSearch
import com.gugaart.ui.screens.search.rememberRecentTops
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.phone.PHONE_SEARCH
import com.gugaart.ui.tv.phone.PHONE_WORD
import com.gugaart.ui.tv.phone.TvPhonePanel
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.RemoteKey
import com.gugugaga.ds.focus.remoteKeyOf
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon


object TvSearchSpec {

    val LEFT_W = 656.dp
    val INPUT_H = 116.dp
    const val COLUMNS = 6
    val KEY_W = 100.dp
    val KEY_H = 80.dp
    val KEY_GAP = 11.dp

    val RIGHT_X = 880.dp
    val ROW_H = 128.dp

    const val MAX_QUERY = 12
    const val MAX_WORDS = 40


    const val QUERY = 76f
    const val QUERY_MIN = 44f
    val CARET_W = 5.dp
    val CARET_H = 70.dp
    val CARET_GAP = 8.dp
    val CARET_END = 14.dp

    const val MAX_TITLES = 60
    const val MAX_PEOPLE = 20

    val EDGE = 112.dp
}


fun tvSearchKeys(digits: Boolean): List<String> =
    (if (digits) "1234567890".map { it.toString() } else ('A'..'Z').map { it.toString() }) + listOf("del", "clr", "space", "mode")


fun tvSearchType(query: String, key: String): String = when (key) {
    "del" -> query.dropLast(1)
    "clr" -> ""
    "space" -> if (query.isEmpty() || query.endsWith(" ") || query.length >= TvSearchSpec.MAX_QUERY) query else "$query "
    "mode" -> query
    else -> if (query.length >= TvSearchSpec.MAX_QUERY) query else query + key
}


internal fun tvQueryLatin(query: String): Boolean = query.all { it.code <= 0x24F }


internal fun tvQuerySize(wide: Int, room: Int): Float =
    if (wide <= room) TvSearchSpec.QUERY else (TvSearchSpec.QUERY * room / wide * 0.985f).coerceAtLeast(TvSearchSpec.QUERY_MIN)

@Composable
private fun tvQueryStyle(query: String, room: Int): TextStyle {
    if (!tvQueryLatin(query)) return Guga.song(TvSearchSpec.QUERY_MIN.sp, FontWeight.Bold)
    val measurer = rememberTextMeasurer()
    val full = Guga.numeral(TvSearchSpec.QUERY.sp, letterSpacing = 0.08.em)
    val wide = remember(measurer, query, full) { measurer.measure(query, full, maxLines = 1, softWrap = false).size.width }
    return full.copy(fontSize = tvQuerySize(wide, room).sp)
}






@Composable
fun TvSearchScreen(q: String?, today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val preset = LocalPreset.current
    val chrome = LocalChrome.current
    val hour = LocalHour.current
    LaunchedEffect(Unit) { chrome.spot = null }
    val index = rememberLoad("tv-search-index") { loadLibraryIndex(it) }


    var query by rememberSaveable { mutableStateOf((preset.query ?: q).orEmpty().uppercase().take(TvSearchSpec.MAX_WORDS)) }
    var digits by rememberSaveable { mutableStateOf(false) }
    var lastKey by rememberSaveable { mutableStateOf("key-A") }
    val titles = index.value?.titles
    val peopleIndex = rememberLoad("tv-search-people") { com.gugaart.ui.screens.search.loadPeopleIndex(it) }
    val search = rememberAsyncSearch(query, index.value, peopleIndex.value, remote = null, titleLimit = TvSearchSpec.MAX_TITLES, peopleLimit = TvSearchSpec.MAX_PEOPLE, episodeLimit = 0)
    val snap = search.snapshot
    val hits = snap.hits
    val people = snap.people
    val peopleFirst = snap.peopleFirst
    val shownQuery = snap.query
    val recents = com.gugaart.ui.screens.search.rememberSearchRecents()
    fun openHit(id: String) {
        recents.add(query.trim())
        g.open(id)
    }

    val voice = TvVoice.host
    val voiceScope = rememberCoroutineScope()
    var listening by remember { mutableStateOf(false) }
    fun listen() {
        val h = voice ?: return
        if (listening) return
        listening = true
        voiceScope.launch {
            val heard = try { h() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null } finally { listening = false }
            tvVoiceQuery(heard)?.let { query = it }
        }
    }

    var phone by remember { mutableStateOf(false) }
    fun closePhone() {
        phone = false
        voiceScope.launch {
            repeat(12) {
                if (g.focus.request(PHONE_KEY)) return@launch
                kotlinx.coroutines.delay(25)
            }
        }
    }

    val backToKeys = Modifier.onKeyEvent { e ->
        if (e.type == KeyEventType.KeyDown && remoteKeyOf(e.key) == RemoteKey.Left) g.focus.request(lastKey) else false
    }

    var reachedEnd by remember(shownQuery) { mutableStateOf(false) }
    val homeSettled = query.isNotBlank() && index.value != null && !search.isSearching(query, index.value != null || peopleIndex.value != null)
    val other = com.gugaart.ui.screens.search.rememberOtherServerSearch(query, homeSettled && com.gugaart.ui.screens.search.OtherSearchRules.shouldAsk(hits.size, reachedEnd), hits.map { it.title })

    val list = rememberLazyListState()
    val listOf = remember { arrayOf(shownQuery) }
    SideEffect {
        if (listOf[0] != shownQuery) {
            listOf[0] = shownQuery
            list.requestScrollToItem(0)
        }
    }

    Column(
        Modifier.fillMaxSize().testTag("tv-search").onPreviewKeyEvent { e ->

            if (voice == null || (e.key != Key.Search && e.key != Key.VoiceAssist)) return@onPreviewKeyEvent false
            if (e.type == KeyEventType.KeyUp) listen()
            true
        },
    ) {
        TvPageHeader("搜索", today = today, trailing = index.value?.let { "共 ${it.total} 部" })
        Box(Modifier.fillMaxSize()) {

            Column(Modifier.padding(start = TvSpec.LEFT, top = 26.dp).width(TvSearchSpec.LEFT_W)) {
                Row(
                    Modifier.fillMaxWidth().height(TvSearchSpec.INPUT_H).drawBehind { drawLine(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }.testTag("tv-search-input"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TvSearchSpec.KEY_GAP),
                ) {
                    BoxWithConstraints(Modifier.weight(1f).padding(end = TvSearchSpec.CARET_END)) {
                        val room = constraints.maxWidth - with(LocalDensity.current) { (TvSearchSpec.CARET_GAP + TvSearchSpec.CARET_W).roundToPx() }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TvSearchSpec.CARET_GAP)) {
                            BasicText(query, Modifier.weight(1f, fill = false).testTag("tv-search-query"), style = tvQueryStyle(query, room), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(Modifier.size(TvSearchSpec.CARET_W, TvSearchSpec.CARET_H).background(colors.seal))
                            if (query.isEmpty()) BasicText("片名或拼音首字母", Modifier.padding(start = 14.dp), style = Guga.song(25.sp, color = colors.dim), maxLines = 1)
                        }
                    }
                    TvFocusable(
                        onClick = { phone = true },
                        modifier = Modifier.size(TvSearchSpec.KEY_W, TvSearchSpec.KEY_H).testTag("tv-search-phone"),
                        kind = TvFocusKind.Chip,
                        key = PHONE_KEY,
                        label = "手机输入",
                        contentAlignment = Alignment.Center,
                    ) { focused ->
                        val ink = if (focused) colors.onInk else colors.ink
                        Box(Modifier.fillMaxSize().then(if (focused) Modifier else Modifier.border(1.5.dp, colors.line)), contentAlignment = Alignment.Center) {
                            BasicText("手机", style = Guga.song(23.sp, FontWeight.Bold, ink), maxLines = 1)
                        }
                    }

                    if (voice != null) {
                        TvFocusable(
                            onClick = ::listen,
                            modifier = Modifier.size(TvSearchSpec.KEY_W, TvSearchSpec.KEY_H).testTag("tv-search-voice"),
                            kind = TvFocusKind.Chip,
                            key = "voice",
                            label = "语音",
                            contentAlignment = Alignment.Center,
                        ) { focused ->
                            val ink = if (focused) colors.onInk else colors.ink
                            Box(Modifier.fillMaxSize().then(if (focused) Modifier else Modifier.border(1.5.dp, colors.line)), contentAlignment = Alignment.Center) {
                                BasicText(if (listening) "聆听中" else "语音", style = Guga.song(23.sp, FontWeight.Bold, ink), maxLines = 1)
                            }
                        }
                    }
                }
                Column(Modifier.padding(top = 34.dp).testTag("tv-search-keys"), verticalArrangement = Arrangement.spacedBy(TvSearchSpec.KEY_GAP)) {
                    for (row in tvSearchKeys(digits).chunked(TvSearchSpec.COLUMNS)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(TvSearchSpec.KEY_GAP)) {
                            for (k in row) {
                                val fk = "key-$k"
                                TvFocusable(
                                    onClick = { if (k == "mode") digits = !digits else query = tvSearchType(query, k) },
                                    modifier = Modifier.size(TvSearchSpec.KEY_W, TvSearchSpec.KEY_H),
                                    kind = TvFocusKind.Chip,
                                    key = fk,
                                    default = k == "A",
                                    label = k,
                                    contentAlignment = Alignment.Center,
                                    onFocus = { lastKey = fk },
                                ) { focused ->
                                    val ink = if (focused) colors.onInk else colors.ink
                                    Box(Modifier.fillMaxSize().then(if (focused) Modifier else Modifier.border(1.5.dp, colors.line)), contentAlignment = Alignment.Center) {
                                        when (k) {
                                            "del" -> BasicText("‹ 删除", style = Guga.song(23.sp, FontWeight.Bold, ink), maxLines = 1)
                                            "clr" -> BasicText("清空", style = Guga.song(23.sp, FontWeight.Bold, ink), maxLines = 1)
                                            "space" -> BasicText("空格", style = Guga.song(23.sp, FontWeight.Bold, ink), maxLines = 1)
                                            "mode" -> BasicText(if (digits) "ABC" else "123", style = Guga.song(23.sp, FontWeight.Bold, ink), maxLines = 1)
                                            else -> BasicText(k, style = Guga.numeral(38.sp, ink).copy(fontStyle = FontStyle.Normal), maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Column(Modifier.padding(start = TvSearchSpec.RIGHT_X, end = TvSpec.RIGHT, top = 26.dp).fillMaxSize().testTag("tv-search-results")) {
                val best = hits.firstOrNull()?.takeIf { Pinyin.initials(it.title.name).equals(shownQuery, ignoreCase = true) || it.title.name.equals(shownQuery, ignoreCase = true) }
                when {
                    query.isBlank() -> TvSearchIdle(index.value, recents.items, today.day, backToKeys, recents::remove) { term ->
                        val next = term.take(TvSearchSpec.MAX_WORDS)
                        query = next
                        search.flush(next)
                    }
                    titles == null ->
                        if (index.error != null && !index.refreshing) TvStateView("tv-search-failed", "摊手", "媒体库加载失败", index.error, Modifier.padding(top = 60.dp).then(backToKeys), action = "重试", onAction = index::retry, inset = false)
                        else if (index.showSkeleton || index.error != null) BasicText("正在加载媒体库…", Modifier.padding(top = 30.dp).testTag("tv-search-loading"), style = Guga.note(27.sp, colors.dim), maxLines = 1)
                    hits.isEmpty() && people.isEmpty() && other.hits.isEmpty() ->
                        if (search.isSearching(query, index.value != null || peopleIndex.value != null) || other.searching) Unit
                        else TvStateView("tv-search-none", "摊手", "未找到「${query.trim()}」", MascotLines.pick("search.none", hour = hour, seed = today.day), Modifier.padding(top = 60.dp), inset = false)
                    else -> {
                        val rest = if (best != null) hits.drop(1) else hits

                        val peopleTop = best == null && (peopleFirst || hits.isEmpty())
                        TvKeepInView(TvSearchSpec.EDGE) {
                            LazyColumn(Modifier.fillMaxSize().fadeEnds(list, colors.paper).testTag("tv-search-list"), list, contentPadding = PaddingValues(bottom = 70.dp)) {
                                fun people() {
                                    if (people.isEmpty()) return
                                    item("people-head", "head") { TvSearchHeader("演员", "${people.size} 位") }
                                    items(people, { "person-${it.person.id}" }, { "person" }) { p -> TvPersonRow(p, backToKeys) { openHit(p.person.id) } }
                                }
                                if (best != null) item("best", "best") {
                                    Column {
                                        TvSearchHeader("最佳匹配", "共 ${countOf(hits.size, TvSearchSpec.MAX_TITLES)} 条")
                                        TvSearchBest(
                                            best, backToKeys,
                                            onPlay = {
                                                recents.add(query.trim())
                                                g.play(best.title.id, best.title.positionSec?.times(1000))
                                            },
                                            onOpen = ::openHit,
                                        )
                                    }
                                }
                                if (peopleTop) people()
                                if (rest.isNotEmpty()) {
                                    item("hits-head", "head") { TvSearchHeader(if (best != null) "其他包含「$shownQuery」" else "包含「$shownQuery」", "${countOf(rest.size, TvSearchSpec.MAX_TITLES)} 条") }

                                    itemsIndexed(rest, { _, h -> "hit-${h.title.id}" }, { _, _ -> "hit" }) { i, h ->
                                        TvSearchRow(h, backToKeys, onFocus = { if (i == rest.lastIndex) reachedEnd = true }) { openHit(h.direct?.id ?: h.title.id) }
                                    }
                                }
                                if (!peopleTop) people()
                                if (other.hits.isNotEmpty()) {
                                    item("other-head", "head") { TvSearchHeader("其他服务器", "${other.hits.size} 部") }
                                    items(other.hits, { "other-${it.routeId}" }, { "hit" }) { h ->
                                        TvSearchRow(TitleHit(h.title, h.range), backToKeys, trailing = h.label, key = "other-${h.routeId}") { openHit(h.routeId) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        TvPhonePanel(phone, PHONE_SEARCH, ::closePhone) { sent ->
            val word = tvVoiceQuery(sent.getValue(PHONE_WORD))
            if (word == null) "请填写片名" else {
                query = word
                closePhone()
                null
            }
        }
    }
}


private const val PHONE_KEY = "phone"


private fun countOf(n: Int, max: Int): String = if (n >= max - 1) "$n+" else "$n"


@Composable
private fun TvSearchBest(best: TitleHit, backToKeys: Modifier, onPlay: () -> Unit, onOpen: (String) -> Unit) {
    val colors = Guga.colors
    val preset = LocalPreset.current
    val t = best.title
    Row(Modifier.padding(top = 26.dp, bottom = 30.dp).testTag("tv-search-best"), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Box(Modifier.size(200.dp, 300.dp).border(1.dp, colors.line)) { CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) }
        Column(Modifier.weight(1f)) {
            TitleLogo(t.name, t.art.logo, 440.dp, 96.dp, baseSize = 60.sp, textOnly = preset.textTitles)
            BasicText(
                (t.kicker(com.gugaart.ui.screens.search.searchKindLabel(t.kind)) + listOfNotNull(t.rating?.let { "★ $it" })).joinToString(" · "),
                Modifier.padding(top = 16.dp, bottom = 8.dp), style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.16.em), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            com.gugaart.ui.screens.search.originalHitText(best, colors.spot)?.let {
                BasicText(it, Modifier.padding(bottom = 10.dp).testTag("search-original"), style = Guga.song(24.sp, FontWeight.SemiBold, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            t.lead?.let { BasicText(it, Modifier.padding(bottom = 22.dp), style = Guga.song(25.sp, FontWeight.SemiBold, colors.dim, lineHeight = 38.sp), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                if (t.kind == Kind.Movie) {
                    TvButton(if (t.progress > 0f) "续看" else "播放", onPlay, backToKeys, icon = GuguIcon.Play, key = "best-play", progress = t.progress)
                    TvButton("详情", { onOpen(t.id) }, icon = GuguIcon.Info, key = "best-detail")
                } else {
                    TvButton("打开", { onOpen(t.id) }, backToKeys, icon = GuguIcon.Info, key = "best-detail")
                }
                val direct = best.direct
                com.gugaart.ui.screens.search.directTag(best)?.let { tag -> if (direct != null) TvButton(tag, { onOpen(direct.id) }, icon = GuguIcon.Play, key = "best-direct") }
            }
        }
    }
}


internal fun pinyinHint(name: String): String? = if (name.none { it in '\u4e00'..'\u9fa5' }) null else Pinyin.initials(name).uppercase().take(10)

@Composable
private fun PinyinHint(name: String, ink: Color) {
    pinyinHint(name)?.let { BasicText(it, style = Guga.numeral(26.sp, ink.copy(alpha = 0.7f), letterSpacing = 0.14.em), maxLines = 1) }
}


@Composable
private fun TvSearchHeader(title: String, trailing: String?) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().height(TvKitSpec.SECTION_H).tvTwinRule(colors.ink).padding(top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(title, Modifier.weight(1f).alignByBaseline(), style = Guga.song(Guga.type.section, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) BasicText(trailing, Modifier.padding(start = 16.dp).alignByBaseline(), style = Guga.note(23.sp, colors.dim), maxLines = 1)
    }
}


@Composable
private fun TvSearchRow(hit: TitleHit, modifier: Modifier, trailing: String? = null, key: String? = null, onFocus: (() -> Unit)? = null, onOpen: () -> Unit) {
    val colors = Guga.colors
    val t = hit.title

    TvFocusable(onOpen, modifier.fillMaxWidth().height(TvSearchSpec.ROW_H), TvFocusKind.Row, key = key ?: "hit-${t.id}", label = t.name, onLongClick = if (trailing == null) ({ TvLongPressMenu.open(t) }) else null, onFocus = onFocus) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(
            Modifier.fillMaxSize().drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.size(66.dp, 99.dp).border(1.dp, colors.line)) { CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) }
            Column(Modifier.weight(1f)) {
                BasicText(highlighted(t.name, hit.range, if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot), style = Guga.song(34.sp, FontWeight.Black, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = if (focused) ink.copy(alpha = 0.7f) else colors.dim
                val mark = if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot
                BasicText(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(listOfNotNull(com.gugaart.ui.screens.search.searchKindLabel(t.kind), t.year?.toString(), t.rating?.let { "★ $it" }, com.gugaart.ui.screens.search.directTag(hit)?.let { "$it →" }).joinToString(" · "))
                        com.gugaart.ui.screens.search.originalHitText(hit, mark)?.let { o ->
                            append("　")
                            withStyle(androidx.compose.ui.text.SpanStyle(color = ink)) { append(o) }
                        }
                    },
                    Modifier.padding(top = 4.dp), style = Guga.song(22.sp, color = sub), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailing != null) BasicText(trailing, Modifier.widthIn(max = 260.dp).testTag("search-other-server"), style = Guga.song(26.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            else PinyinHint(t.name, ink)
        }
    }
}





@Composable
private fun TvSearchIdle(index: SearchIndex?, recents: List<com.gugaart.ui.screens.search.RecentSearch>, seed: Int, modifier: Modifier, onRemove: (String) -> Unit, onPick: (String) -> Unit) {
    val colors = Guga.colors
    val hour = LocalHour.current
    val now = remember { com.gugaart.ui.screens.search.SearchMemory.nowMs() }
    val offset = remember(now) { com.gugaart.ui.screens.search.SearchMemory.offsetMs(now) }
    val shown = recents.take(4)
    val tops = rememberRecentTops(index, shown.map { it.term })
    Column(Modifier.fillMaxWidth().testTag("tv-search-idle")) {
        if (recents.isNotEmpty()) {
            TvSearchHeader("最近搜索", null)
            for ((i, r) in shown.withIndex()) {
                val top = tops[r.term]

                val menu = {
                    TvLongPressMenu.openOnly(
                        com.gugaart.ui.data.Title(id = "search-term", name = r.term, kind = com.gugaart.ui.data.Kind.Movie),
                        listOf(
                            TvMenuAction("play", "搜索", GuguIcon.Search, stay = true) { onPick(r.term) },
                            TvMenuAction("forget", "删除这条记录", GuguIcon.Trash, stay = true) { onRemove(r.term) },
                        ),
                    )
                }
                TvFocusable({ onPick(r.term) }, modifier.fillMaxWidth().height(TvSearchSpec.ROW_H * 0.62f), TvFocusKind.Row, key = "recent-$i", label = r.term, onLongClick = menu) { focused ->
                    val ink = if (focused) colors.onInk else colors.ink
                    Row(
                        Modifier.fillMaxSize().drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 26.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        Icon(GuguIcon.History, ink.copy(alpha = 0.7f), 30.dp)
                        BasicText(r.term, style = Guga.numeral(34.sp, ink, letterSpacing = 0.1.em), maxLines = 1)
                        BasicText(top ?: "", Modifier.weight(1f), style = Guga.song(24.sp, color = if (focused) ink.copy(alpha = 0.75f) else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(com.gugaart.ui.screens.search.SearchMemory.whenLabel(r.at, now, offset), style = Guga.note(22.sp, if (focused) ink.copy(alpha = 0.7f) else colors.dim), maxLines = 1)
                    }
                }
            }
        }
        TvStateView("tv-search-ask", "举笔", "搜索影片", MascotLines.pick("search.idle", hour = hour, seed = seed), Modifier.padding(top = if (recents.isEmpty()) 40.dp else 26.dp), inset = false)
    }
}


@Composable
private fun TvPersonRow(hit: com.gugaart.ui.screens.search.PersonHit, modifier: Modifier, onOpen: () -> Unit) {
    val colors = Guga.colors
    val p = hit.person
    TvFocusable(onOpen, modifier.fillMaxWidth().height(TvSearchSpec.ROW_H * 0.8f), TvFocusKind.Row, key = "person-${p.id}", label = p.name) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(
            Modifier.fillMaxSize().drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).background(colors.line)) { CoverImage(p.photo, Modifier.fillMaxSize(), Framing(0.5f, 0.2f)) }
            Column(Modifier.weight(1f)) {
                BasicText(highlighted(p.name, hit.range, if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot), style = Guga.song(34.sp, FontWeight.Black, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText("演员", Modifier.padding(top = 4.dp), style = Guga.song(22.sp, color = if (focused) ink.copy(alpha = 0.7f) else colors.dim), maxLines = 1)
            }
            PinyinHint(p.name, ink)
        }
    }
}
