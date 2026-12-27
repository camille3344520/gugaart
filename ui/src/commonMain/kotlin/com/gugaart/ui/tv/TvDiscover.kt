package com.gugaart.ui.tv

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.rememberSpotColor
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.discover.Decade
import com.gugaart.ui.screens.discover.TOP_POOL
import com.gugaart.ui.screens.discover.loadDiscover
import com.gugaart.ui.screens.discover.loadLucky
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.detail.TvActionButton
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugaart.ui.tv.detail.TvLeadRow
import com.gugaart.ui.tv.detail.TvTitle
import com.gugaart.ui.tv.detail.tvFirstSentence
import com.gugaart.ui.tv.detail.tvKickOf
import com.gugaart.ui.tv.detail.tvKindName
import com.gugaart.ui.tv.detail.tvMember
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


object TvDiscoverSpec {

    val TOP_H = 706.dp

    val CARD_W = 280.dp
    val CARD_H = 158.dp


    const val PREVIEW_MS = 150L
    const val TEXT_FADE_MS = 220
}





fun tvDiscoverEdge(from: String, dir: TvDir, has: (String) -> Boolean): String? = when (from) {
    "disc-cta" -> when (dir) {
        TvDir.Down -> if (has("disc-top")) "disc-top" else TvGroups.STAY
        TvDir.Left -> null
        else -> TvGroups.STAY
    }
    "disc-top" -> when (dir) {
        TvDir.Up -> "disc-cta"
        TvDir.Left -> null
        else -> TvGroups.STAY
    }
    else -> null
}


fun <T> tvDiscoverRow(top: List<T>): List<T> = if (top.size < 2) top else top.drop(1) + top.first()


fun tvDecadeRange(decades: List<Decade>): String? = when {
    decades.isEmpty() -> null
    decades.size == 1 -> decades.single().label
    else -> "${decades.first().label} — ${decades.last().label}"
}












@Composable
fun TvDiscoverScreen(today: Today) {
    val g = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val scope = rememberCoroutineScope()
    val session by g.session.session.collectAsState()
    val groups = remember { TvGroups() }
    val load = rememberLoad("tv-discover") { loadDiscover(it) }
    val data = load.value

    var swapped by remember { mutableStateOf<Title?>(null) }
    var swapping by remember { mutableStateOf(false) }

    if (data == null || data.top.isEmpty()) {
        LaunchedEffect(Unit) { chrome.spot = null }
        Column(Modifier.fillMaxSize().testTag("tv-discover-state")) {
            TvPageHeader("发现", today = today)
            when {
                data != null -> TvStateView("tv-discover-empty", "捧白纸", "服务器暂无内容", null)
                load.error != null -> TvStateView("tv-discover-error", if (load.error!!.contains("网络")) "拔掉的电源插头" else "摊手", load.error!!, null, action = "重试", onAction = load::retry)
                load.showSkeleton -> TvStateView("tv-discover-loading", "摆稿纸", "正在加载", MascotLines.pick("wall.loading", hour = LocalHour.current, seed = today.day))
            }
        }
        return
    }


    var preview by remember(data) { mutableStateOf<Title?>(null) }
    val row = remember(data) { tvDiscoverRow(data.top) }
    LaunchedEffect(groups.current, row) {
        val t = row.firstOrNull { "top-${it.id}" == groups.current } ?: return@LaunchedEffect
        delay(TvDiscoverSpec.PREVIEW_MS)
        preview = t
    }
    val shown = preview ?: swapped ?: data.top.first()
    val poster = rememberImage(shown.art.poster, keepPrevious = true)
    val tvSpot = rememberSpotColor(poster, tv = true)
    LaunchedEffect(tvSpot) { chrome.spot = tvSpot }
    groups.edge = { from, dir -> tvDiscoverEdge(from, dir, groups::has) }

    TvGroupsRoot(groups, Modifier.testTag("tv-discover")) {
        TvBleed(shown.art.backdrop, shown.art.poster ?: shown.art.thumb, TvDiscoverSpec.TOP_H)
        Column(Modifier.fillMaxSize()) {
            TvMasthead(today, Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvSpec.TOP))
            Box(Modifier.fillMaxWidth().height(TvDiscoverSpec.TOP_H - TvSpec.TOP - Guga.dimens.mastheadHeight)) {

                Column(Modifier.padding(start = TvSpec.LEFT, top = 30.dp).width(1040.dp).testTag("tv-discover-pick")) {
                    val head = if (preview == null && swapped != null) "随机推荐" else data.ranks[shown.id]?.let { "高分榜 · 第 $it 名" } ?: "高分榜"
                    BasicText(head, style = Guga.song(24.sp, FontWeight.Bold, letterSpacing = 0.16.em), maxLines = 1)
                    val still = LocalMotionPrefs.current.reducedMotion

                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                        AnimatedContent(
                            shown,
                            transitionSpec = {
                                val ms = if (still) 0 else TvDiscoverSpec.TEXT_FADE_MS
                                (fadeIn(tween(ms, delayMillis = ms / 2)) togetherWith fadeOut(tween(ms / 2))) using SizeTransform(clip = false)
                            },
                            contentAlignment = Alignment.BottomStart,
                            contentKey = { it.id },
                            label = "tv-discover-text",
                        ) { t ->
                            Column {
                                TvTitle(t)
                                val facts = listOfNotNull(
                                    tvKickOf(t, tvKindName(t.kind)).takeIf { it.isNotEmpty() },
                                    if (t.kind == Kind.Series) t.count?.let { "全 $it 集" } else t.runtimeSec?.let { Rules.minutes(it) },
                                    t.rating?.let { "★ $it" },
                                )
                                BasicText(facts.joinToString(" · "), Modifier.padding(top = 16.dp), style = Guga.song(24.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.16.em), maxLines = 1, overflow = TextOverflow.Ellipsis)

                                BasicText(tvFirstSentence(t.overview), Modifier.padding(top = 14.dp).width(820.dp).height(86.dp), style = Guga.song(28.sp, FontWeight.SemiBold, lineHeight = 43.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    TvGroup("disc-cta", listOf("disc-play", "disc-swap", "disc-info"), default = "disc-play")
                    Row(Modifier.padding(top = 22.dp, bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {

                        TvActionButton(
                            "disc-play",
                            if (shown.kind == Kind.Series) "查看剧集" else "播放",
                            { if (shown.kind == Kind.Series) g.open(shown.id) else g.play(shown.id, shown.positionSec?.times(1000)) },
                            icon = GuguIcon.Play,
                            primary = true,
                            default = true,
                        )
                        TvActionButton(
                            "disc-swap",
                            if (swapping) "正在加载…" else "换一部",
                            {
                                val client = session?.client
                                if (client != null && !swapping) {
                                    swapping = true
                                    scope.launch {
                                        try {
                                            loadLucky(client)?.let {
                                                swapped = it
                                                preview = null
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (_: Exception) {

                                        } finally {
                                            swapping = false
                                        }
                                    }
                                }
                            },
                            icon = GuguIcon.RotateCcw,
                        )
                        TvActionButton("disc-info", "详情", { g.open(shown.id) }, icon = GuguIcon.Info)
                    }
                }
            }

            if (data.top.isNotEmpty()) {
                TvSectionHeader("高分榜", note = listOfNotNull("评分前 $TOP_POOL · 随机", tvDecadeRange(data.decades), data.total.takeIf { it > 0 }?.let { "媒体库共 $it 部" }).joinToString(" · "))
                TvLeadRow("disc-top", row, { "top-${it.id}" }, TvDiscoverSpec.CARD_W, 250.dp, Modifier.padding(top = 14.dp), gap = 28.dp) { t, key, _ ->
                    TvLandscapeCard(
                        image = t.art.thumb ?: t.art.backdrop ?: t.art.poster,
                        title = t.name,
                        sub = listOfNotNull(tvKindName(t.kind), t.year?.toString(), t.rating?.let { "★ $it" }).joinToString(" · "),
                        onClick = { g.open(t.id) },
                        modifier = Modifier.tvMember(groups, key),
                        key = key,
                        onLongClick = { TvLongPressMenu.open(t) },
                        width = TvDiscoverSpec.CARD_W,
                        height = TvDiscoverSpec.CARD_H,
                        cover = remember(t) { com.gugaart.ui.presswork.IssueCover(t.id, t) },
                        framing = Framing(0.5f, 0.3f),
                        origin = TransformOrigin(0f, 0.4f),
                    )
                }
            } else groups.remove("disc-top")
        }
    }
}
