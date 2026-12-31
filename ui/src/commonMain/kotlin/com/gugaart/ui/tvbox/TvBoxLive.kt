package com.gugaart.ui.tvbox

import com.gugaart.ui.lock.listedSubs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxLiveParser
import com.gugaart.tvbox.TvEpisode
import com.gugaart.tvbox.TvLiveChannel
import com.gugaart.tvbox.TvLiveGroup
import com.gugaart.tvbox.TvPlayLine
import com.gugaart.tvbox.TvBoxProbe
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.tvbox.asciiHeaderValue
import com.gugaart.tvbox.decodeText
import com.gugaart.tvbox.putHeader
import com.gugaart.ui.Today
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.StateView
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DeskPageHead
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull







internal const val LIVE_SITE = "live:"


internal const val LIVE_ONLY = "此订阅只有直播"
internal const val OPEN_LIVE = "打开直播"


internal const val NEXT_LIVE_SOURCE = "切换到下一个直播源"


internal class TvBoxLiveChoice(val sub: String, val index: Int, val name: String) {
    val key: String get() = "$sub|$index"
}




internal fun tvboxLiveChoices(active: TvBoxSub, subs: List<TvBoxSub>, configOf: (String) -> TvBoxConfig?): List<TvBoxLiveChoice> {
    fun of(id: String) = configOf(id)?.lives?.mapIndexed { i, l -> TvBoxLiveChoice(id, i, l.name) }
    return of(active.id).orEmpty() +
        subs.filter { it.liveOnly && it.id != active.id }.flatMap { of(it.id) ?: listOf(TvBoxLiveChoice(it.id, 0, it.name)) }
}


internal class TvBoxLivePick(val choices: List<TvBoxLiveChoice>, val from: String, val index: Int, val at: Int, val pick: (Int) -> Unit)


@Composable
internal fun rememberTvBoxLivePick(active: TvBoxSub): TvBoxLivePick {
    val choices = tvboxLiveChoices(active, TvBoxHub.subs.listedSubs()) { TvBoxHub.config(it) }
    var picked by rememberSaveable(active.id) { mutableStateOf("") }

    val chosen = choices.firstOrNull { it.key == picked } ?: choices.firstOrNull().takeIf { TvBoxHub.config(active.id) != null }
    val from = chosen?.sub ?: active.id
    LaunchedEffect(from) { if (from != active.id) TvBoxHub.load(from) }
    return TvBoxLivePick(choices, from, chosen?.index ?: 0, choices.indexOfFirst { it.key == chosen?.key }.coerceAtLeast(0)) { i ->
        choices.getOrNull(i)?.let { picked = it.key }
    }
}


internal fun nextLiveSource(index: Int, count: Int): Int? = if (count > 1) (index + 1) % count else null

object TvBoxLives {

    fun isChannel(itemId: String?): Boolean = itemId?.let(TvBoxRef::parse)?.site?.startsWith(LIVE_SITE) == true


    fun isFilm(itemId: String?): Boolean {
        val ref = itemId?.let(TvBoxRef::parse)?.takeIf { it.site.startsWith(LIVE_SITE) } ?: return false
        val urls = channelOf(ref)?.urls.orEmpty()
        return urls.isNotEmpty() && urls.all { com.gugaart.tvbox.TvBoxDirect.extensionOf(it) in FILM_EXTENSIONS }
    }


    fun isLive(itemId: String?): Boolean = isChannel(itemId) && !isFilm(itemId)

    private val FILM_EXTENSIONS = setOf("mp4", "mkv", "avi", "mov", "m4v", "wmv", "webm", "rmvb", "mpg", "mpeg", "mp3")

    private val cache = HashMap<String, List<TvLiveGroup>>()

    fun key(sub: String, index: Int) = "$sub|$index"

    fun cached(sub: String, index: Int): List<TvLiveGroup>? = cache[key(sub, index)]

    suspend fun load(sub: String, index: Int): List<TvLiveGroup> {
        cached(sub, index)?.let { return it }
        val config = TvBoxHub.config(sub) ?: throw fail("订阅尚未加载")
        val src = config.lives.getOrNull(index) ?: throw fail("直播源不存在")
        src.channels?.let { cache[key(sub, index)] = it; return it }
        val headers = src.ua?.let { mapOf("User-Agent" to it) }.orEmpty()
        val r = TvBoxHub.http.get(src.url, headers)
        if (r.status !in 200..299) throw fail("无法访问直播源（${r.status}）")
        val text = decodeText(r.body, r.headers["content-type"])
        val groups = TvBoxLiveParser.parse(text)
        TvBoxLiveParser.guideAddress(text)?.let { guides[key(sub, index)] = it }

        if (groups.isNotEmpty()) cache[key(sub, index)] = groups
        return groups
    }


    private val guides = HashMap<String, String>()

    fun guideAddress(sub: String, index: Int): String? = TvBoxHub.config(sub)?.lives?.getOrNull(index)?.epg?.takeIf { it.isNotBlank() } ?: guides[key(sub, index)]

    fun channel(sub: String, index: Int, name: String): TvLiveChannel? = cached(sub, index)?.firstNotNullOfOrNull { g -> g.channels.firstOrNull { it.name == name } }


    private val good = HashMap<String, Int>()


    var last: TvBoxRef? by mutableStateOf(null)
        private set

    fun opened(ref: TvBoxRef) {
        val was = last
        if (was != null && (was.sub != ref.sub || was.site != ref.site || was.vod != ref.vod)) previous = was
        last = ref
    }


    private var previous: TvBoxRef? by mutableStateOf(null)


    fun previousPlace(): Place? = previous?.let { placeOf(it.routeId) }


    private var gaveUp: String? by mutableStateOf(null)


    fun reconnects(itemId: String): Boolean = isLive(itemId) && placeOf(itemId) != null && gaveUp != TvBoxRef.parse(itemId)?.item?.routeId


    fun retryAfterCut(channel: String): Boolean {
        val again = cut(channel) < CUTS
        gaveUp = if (again) null else channel
        return again
    }

    private const val CUTS = 4


    internal fun clear() {
        cache.clear()
        guides.clear()
        TvBoxGuide.clear()
        good.clear()
        cuts.clear()
        cutOf = null
        last = null
        previous = null
        gaveUp = null
    }





    fun headersOf(ref: TvBoxRef, config: TvBoxConfig, url: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in headersFor(config, url)) putHeader(out, k, asciiHeaderValue(v))
        val ua = config.lives.getOrNull(ref.site.removePrefix(LIVE_SITE).toIntOrNull() ?: -1)?.ua?.trim()
        if (!ua.isNullOrEmpty() && out.keys.none { it.equals("User-Agent", ignoreCase = true) }) out["User-Agent"] = asciiHeaderValue(ua)
        for ((k, v) in channelOf(ref)?.headers?.get(url).orEmpty()) putHeader(out, k, v)
        return out
    }






    suspend fun aliveLine(channel: String, urls: List<String>, asked: Int, playable: (String) -> Boolean = { true }, headers: (String) -> Map<String, String>): Int {
        if (urls.size < 2) return asked
        val first = startLine(channel, urls.size, asked)
        val order = (listOf(first) + urls.indices.filter { it != first }).filter { playable(urls[it]) }.take(PROBES)
        if (order.isEmpty()) return asked
        val found = coroutineScope {
            val looks = order.map { i -> i to async { TvBoxProbe.check(urls[i], headers(urls[i])) } }
            val hit = looks.firstOrNull { (_, look) -> look.await() != TvBoxProbe.Verdict.Dead }?.first
            looks.forEach { it.second.cancel() }
            hit
        }
        if (found != null) good[channel] = found
        return found ?: if (playable(urls[asked])) asked else order.first()
    }


    fun startLine(channel: String, count: Int, asked: Int): Int = if (asked == 0) good[channel]?.takeIf { it < count } ?: 0 else asked

    private const val PROBES = 5


    data class Place(val ref: TvBoxRef, val no: Int, val name: String, val group: String, val line: Int, val lines: Int)


    private fun inOrder(groups: List<TvLiveGroup>): List<Pair<String, TvLiveChannel>> = groups.flatMap { g -> g.channels.map { g.name to it } }.distinctBy { it.second.name }


    fun numbers(groups: List<TvLiveGroup>): Map<String, Int> = inOrder(groups).withIndex().associate { (i, p) -> p.second.name to i + 1 }

    private fun groupsOf(ref: TvBoxRef): List<TvLiveGroup> = ref.site.removePrefix(LIVE_SITE).toIntOrNull()?.let { cached(ref.sub, it) }.orEmpty()

    private fun table(ref: TvBoxRef): List<Pair<String, TvLiveChannel>> = inOrder(groupsOf(ref))


    private fun channelOf(ref: TvBoxRef): TvLiveChannel? = groupsOf(ref).firstNotNullOfOrNull { g -> g.channels.firstOrNull { it.name == ref.vod } }


    fun placeOf(itemId: String): Place? {
        val ref = TvBoxRef.parse(itemId)?.takeIf { it.site.startsWith(LIVE_SITE) } ?: return null
        val all = table(ref)
        val i = all.indexOfFirst { it.second.name == ref.vod }.takeIf { it >= 0 } ?: return null
        return place(ref, all, i, TvBoxDetails.nowLine[ref.item.routeId] ?: ref.line ?: 0)
    }

    private fun place(ref: TvBoxRef, all: List<Pair<String, TvLiveChannel>>, i: Int, line: Int): Place {
        val (group, ch) = all[i]
        val l = line.coerceIn(0, (ch.urls.size - 1).coerceAtLeast(0))
        return Place(ref.copy(vod = ch.name).play(l, 0), i + 1, ch.name, group, l, ch.urls.size)
    }


    fun step(from: Place, by: Int): Place {
        val all = table(from.ref)
        if (all.isEmpty()) return from
        return place(from.ref, all, (from.no - 1 + by).mod(all.size), 0)
    }


    fun byNumber(from: Place, no: Int): Place? {
        val all = table(from.ref)
        return if (no in 1..all.size) place(from.ref, all, no - 1, 0) else null
    }


    fun otherLine(from: Place, by: Int): Place {
        if (from.lines < 2) return from
        val l = (from.line + by).mod(from.lines)
        return from.copy(ref = from.ref.play(l, 0), line = l)
    }

    private var cutOf: String? = null
    private val cuts = ArrayList<Long>()


    fun cut(channel: String, now: Long = com.gugugaga.core.currentTimeMillis()): Int {
        if (cutOf != channel) cuts.clear()
        cutOf = channel
        cuts.removeAll { now - it > 120_000 }
        cuts += now
        return cuts.size
    }


    fun pick(p: Place) {
        good[p.ref.item.routeId] = p.line
    }


    fun detailOf(ref: TvBoxRef): TvVodDetail? {
        val ch = channelOf(ref) ?: return null
        return TvVodDetail(
            siteKey = ref.site, id = ref.vod, name = ch.name, pic = ch.logo, typeName = "直播", year = null, area = null, actor = null,
            director = null, content = null, remarks = null,
            lines = ch.urls.mapIndexed { i, u -> TvPlayLine("线路 ${i + 1}", listOf(TvEpisode(ch.name, u))) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxDesktopLive(today: Today) {
    val sub = TvBoxHub.active ?: return
    val live = rememberTvBoxLivePick(sub)
    val from = live.from
    val index = live.index
    val config = TvBoxHub.config(from)
    val colors = Guga.colors
    val dimens = Guga.dimens
    val graph = LocalGraph.current
    var groups by remember(from, index) { mutableStateOf(TvBoxLives.cached(from, index)) }
    var error by remember(from, index) { mutableStateOf<String?>(null) }
    var attempt by remember(from, index) { mutableIntStateOf(0) }
    var group by rememberSaveable(from, index) { mutableIntStateOf(0) }
    LaunchedEffect(from, index, attempt, config) {
        if (config == null || groups != null || config.lives.isEmpty()) return@LaunchedEffect
        error = null
        groups = try {
            withTimeoutOrNull(20_000) { TvBoxLives.load(from, index) } ?: run { error = "直播源无响应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = tvboxPlainError(e.message, "无法访问直播源")
            null
        }
    }
    DesktopPage(Modifier.testTag("tvbox-live")) {
        val total = groups?.sumOf { it.channels.size }
        DeskPageHead("直播", "LIVE", count = total?.toString(), unit = if (total != null) "个频道" else null, note = live.choices.getOrNull(live.at)?.name)

        when {
            live.choices.isEmpty() && config == null -> LoadingView(seed = today.day)
            live.choices.isEmpty() -> StateView("tvbox-live-none", "摊手", "此订阅没有直播源", null)
            else -> {
                if (live.choices.size > 1) {
                    LazyRow(Modifier.fillMaxWidth().padding(top = Guga.rem(2f)), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                        items(live.choices.size) { i -> DeskChip(live.choices[i].name, { live.pick(i) }, solid = i == live.at, tag = "tvbox-live-source") }
                    }
                }
                val gs = groups
                val next = nextLiveSource(live.at, live.choices.size)
                val nextWord = NEXT_LIVE_SOURCE.takeIf { next != null }
                val failed = TvBoxHub.states[from] as? TvBoxState.Failed
                when {
                    config == null && failed != null ->
                        StateView("tvbox-live-error", "摊手", "订阅加载失败", failed.reason, action = "重试", onAction = { TvBoxHub.load(from, force = true) }, second = nextWord, onSecond = { next?.let(live.pick) })
                    config == null -> LoadingView(seed = today.day)
                    gs == null && error != null ->
                        StateView("tvbox-live-error", "摊手", "直播源加载失败", error, action = "重试", onAction = { attempt++ }, second = nextWord, onSecond = { next?.let(live.pick) })
                    gs == null -> LoadingView(seed = today.day)

                    gs.isEmpty() -> StateView("tvbox-live-empty", "摊手", "直播源暂无频道", null, action = "重试", onAction = { groups = null; attempt++ }, second = nextWord, onSecond = { next?.let(live.pick) })
                    else -> {
                        val g = gs.getOrNull(group) ?: gs.first()
                        LazyRow(Modifier.fillMaxWidth().padding(top = Guga.rem(2.4f), bottom = Guga.rem(1.6f)), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(2.2f))) {
                            items(gs.size) { i -> TvTab("${gs[i].name}（${gs[i].channels.size}）", gs[i] === g) { group = i } }
                        }
                        FlowRow(Modifier.padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                            for (ch in g.channels) {
                                DeskChip(ch.name, {
                                    val ref = TvBoxRef(from, LIVE_SITE + index, ch.name, line = 0, episode = 0)
                                    graph.nav.navigate(Route.Play(ref.routeId))
                                }, note = ch.urls.size.takeIf { it > 1 }?.let { "$it 条线路" }, tag = "tvbox-channel")
                            }
                        }
                        Spacer(Modifier.height(Guga.rem(2f)))
                    }
                }
            }
        }
    }
}
