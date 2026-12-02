package com.gugaart.ui.tvbox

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
import com.gugaart.tvbox.TvBoxLiveParser
import com.gugaart.tvbox.TvEpisode
import com.gugaart.tvbox.TvLiveGroup
import com.gugaart.tvbox.TvPlayLine
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.tvbox.decodeText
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
import kotlinx.coroutines.withTimeoutOrNull

/*
 * 直播（TVBox 模式下导航的第二格）：订阅里的 lives（m3u / txt）→ 分组 → 频道；点频道 = 用我们的播放器放（一个频道几条线路 = 几条「线路」）。
 * 频道列表按订阅 + 直播源记在内存里（每次打开应用重新取）。
 */

/** 直播频道的「站点」key 前缀：`live:<直播源序号>`。 */
internal const val LIVE_SITE = "live:"

object TvBoxLives {
    private val cache = HashMap<String, List<TvLiveGroup>>()

    fun key(sub: String, index: Int) = "$sub|$index"

    fun cached(sub: String, index: Int): List<TvLiveGroup>? = cache[key(sub, index)]

    suspend fun load(sub: String, index: Int): List<TvLiveGroup> {
        cached(sub, index)?.let { return it }
        val config = TvBoxHub.config(sub) ?: throw fail("订阅还没读好")
        val src = config.lives.getOrNull(index) ?: throw fail("没有这个直播源")
        val headers = src.ua?.let { mapOf("User-Agent" to it) }.orEmpty()
        val r = TvBoxHub.http.get(src.url, headers)
        if (r.status !in 200..299) throw fail("直播源打不开（${r.status}）")
        val groups = TvBoxLiveParser.parse(decodeText(r.body, r.headers["content-type"]))
        cache[key(sub, index)] = groups
        return groups
    }

    /** 播放器要的：一个频道 = 一部「片」，它的每个地址 = 一条线路（每条一集）。 */
    fun detailOf(ref: TvBoxRef): TvVodDetail? {
        val index = ref.site.removePrefix(LIVE_SITE).toIntOrNull() ?: return null
        val groups = cached(ref.sub, index) ?: return null
        val ch = groups.asSequence().flatMap { it.channels.asSequence() }.firstOrNull { it.name == ref.vod } ?: return null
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
    val config = TvBoxHub.config(sub.id)
    val colors = Guga.colors
    val dimens = Guga.dimens
    val graph = LocalGraph.current
    var index by rememberSaveable(sub.id) { mutableIntStateOf(0) }
    var groups by remember(sub.id, index) { mutableStateOf(TvBoxLives.cached(sub.id, index)) }
    var error by remember(sub.id, index) { mutableStateOf<String?>(null) }
    var attempt by remember(sub.id, index) { mutableIntStateOf(0) }
    var group by rememberSaveable(sub.id, index) { mutableIntStateOf(0) }
    LaunchedEffect(sub.id, index, attempt, config) {
        if (config == null || groups != null || config.lives.isEmpty()) return@LaunchedEffect
        error = null
        groups = try {
            withTimeoutOrNull(20_000) { TvBoxLives.load(sub.id, index) } ?: run { error = "直播源没有回应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "直播源打不开"
            null
        }
    }
    DesktopPage(Modifier.testTag("tvbox-live")) {
        val total = groups?.sumOf { it.channels.size }
        DeskPageHead("直播", "LIVE", count = total?.toString(), unit = if (total != null) "个频道" else null, note = config?.lives?.getOrNull(index)?.name)
        when {
            config == null -> LoadingView(seed = today.day)
            config.lives.isEmpty() -> StateView("tvbox-live-none", "摊手", "这个订阅没有直播源", null)
            else -> {
                if (config.lives.size > 1) {
                    LazyRow(Modifier.fillMaxWidth().padding(top = Guga.rem(2f)), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                        items(config.lives.size) { i -> DeskChip(config.lives[i].name, { index = i }, solid = i == index, tag = "tvbox-live-source") }
                    }
                }
                val gs = groups
                when {
                    gs == null && error != null -> StateView("tvbox-live-error", "摊手", "直播源没打开", error, action = "再试一次", onAction = { attempt++ })
                    gs == null -> LoadingView(seed = today.day)
                    gs.isEmpty() -> StateView("tvbox-live-empty", "摊手", "这个直播源是空的", null)
                    else -> {
                        val g = gs.getOrNull(group) ?: gs.first()
                        LazyRow(Modifier.fillMaxWidth().padding(top = Guga.rem(2.4f), bottom = Guga.rem(1.6f)), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(2.2f))) {
                            items(gs.size) { i -> TvTab("${gs[i].name}（${gs[i].channels.size}）", gs[i] === g) { group = i } }
                        }
                        FlowRow(Modifier.padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                            for (ch in g.channels) {
                                DeskChip(ch.name, {
                                    val ref = TvBoxRef(sub.id, LIVE_SITE + index, ch.name, line = 0, episode = 0)
                                    graph.nav.navigate(Route.Play(ref.routeId))
                                }, note = ch.urls.size.takeIf { it > 1 }?.let { "$it 线" }, tag = "tvbox-channel")
                            }
                        }
                        Spacer(Modifier.height(Guga.rem(2f)))
                    }
                }
            }
        }
    }
}
