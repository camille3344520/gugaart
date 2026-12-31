package com.gugaart.ui.tv.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.rememberCrossfade
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.mascot.EditorNote
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.detail.PersonData
import com.gugaart.ui.screens.detail.loadPerson
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.sets.SetData
import com.gugaart.ui.screens.sets.loadSet
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvErrorView
import com.gugaart.ui.tv.TvFocusSpec
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvPage
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.tv
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon


private fun totalRuntime(sec: Long?): String? = sec?.takeIf { it > 0 }?.let { "共 ${Rules.minutes(it)}" }


internal fun wholeInRow(widths: List<Int>, gap: Int, room: Int): Int {
    var x = 0
    widths.forEachIndexed { i, w ->
        x += w + if (i > 0) gap else 0
        if (x > room) return i
    }
    return widths.size
}


@Composable
private fun rememberWholeCostars(people: List<Person>): List<Person> {
    val measurer = rememberTextMeasurer()
    val style = chipText(Color.Unspecified)
    val density = LocalDensity.current
    return remember(people, style, density) {
        with(density) {
            val around = (TvDetailSpec.CHIP_PAD * 2 + TvDetailSpec.COSTAR_FACE + TvDetailSpec.CHIP_AIR).roundToPx()
            val widths = people.map { around + measurer.measure(it.name, style, maxLines = 1, softWrap = false).size.width }
            people.take(wholeInRow(widths, TvDetailSpec.CHIP_GAP.roundToPx(), TvDetailSpec.PERSON_W.roundToPx()))
        }
    }
}


fun twoRowEdge(from: String, dir: TvDir, top: String, bottom: String, has: (String) -> Boolean): String? = when {
    dir == TvDir.Left -> null
    dir == TvDir.Right -> TvGroups.STAY
    from == top && dir == TvDir.Down && has(bottom) -> bottom
    from == bottom && dir == TvDir.Up && has(top) -> top
    else -> TvGroups.STAY
}





@Composable
fun TvCollection(set: Title, today: Today) {
    val graph = LocalGraph.current
    val tv = com.gugaart.ui.wide.LocalWideNav.current.tv
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val groups = remember { TvGroups() }
    val load = rememberLoad("tv-set", set.id) { loadSet(it, set) }
    val data = load.value ?: SetData(set, emptyList())
    val members = data.members
    val firstPoster = rememberImage(members.firstOrNull()?.art?.poster ?: set.art.poster, keepPrevious = true)
    val tvSpot = com.gugaart.ui.components.rememberSpotColor(firstPoster, tv = true)
    LaunchedEffect(tvSpot) { chrome.spot = tvSpot }
    val fav = chrome.isFavorite(set)
    val borrowed = data.borrowed
    val art = if (borrowed != null) set.art.copy(backdrop = borrowed.art.backdrop) else set.art
    groups.edge = { from, dir -> twoRowEdge(from, dir, "cta", "members", groups::has) }

    TvGroupsRoot(groups, Modifier.testTag("tv-collection")) {

        TvBackdrop(if (art.backdrop == null) art.copy(poster = null) else art, deep = false, text = TvTextAt.Top)
        TvRunHead(caption = when {
            borrowed != null -> "剧照｜《${borrowed.name}》"
            set.art.backdrop != null -> "剧照｜合集题图"
            else -> null
        }, today = today)
        Column(Modifier.padding(start = TvSpec.LEFT, top = 128.dp).width(980.dp)) {
            TvKick(listOfNotNull("合集", "${data.count} 部".takeIf { data.count > 0 }, data.years, totalRuntime(data.runtimeSec)).joinToString(" · "))
            val tier = tvTitleTier(set.name)
            val size = TvDetailSpec.TITLE_TIERS[tier]
            Box(Modifier.padding(top = 14.dp, bottom = 18.dp).height(if (tier == 3) 110.dp else 124.dp), contentAlignment = Alignment.BottomStart) {
                BasicText(set.name, Modifier.testTag("tv-title-text"), style = Guga.song(size, FontWeight.Black, lineHeight = size * 1.12f, letterSpacing = 0.04.em), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (set.overview.isNotEmpty()) {
                BasicText(set.overview, Modifier.height(132.dp), style = Guga.song(28.sp, FontWeight.SemiBold, lineHeight = 43.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            } else Spacer(Modifier.height(20.dp))
            TvGroup("cta", listOfNotNull("cta-play", "cta-shuffle".takeIf { members.size > 1 }, "cta-fav", "cta-played"), default = "cta-play")
            Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                val start = data.startWith
                TvActionButton(
                    "cta-play", if (start != null && start.id != members.firstOrNull()?.id) "续看《${start.name.take(8)}》" else "连续播放",
                    { if (start != null) com.gugaart.ui.data.playSet(graph, set, members, shuffle = false) },
                    icon = GuguIcon.Play, primary = true, default = true,
                )
                if (members.size > 1) TvActionButton("cta-shuffle", "随机播放", { com.gugaart.ui.data.playSet(graph, set, members, shuffle = true) }, icon = GuguIcon.Shuffle)
                TvActionButton("cta-fav", "收藏", { graph.toggleFavorite(chrome, set.id, fav) }, icon = GuguIcon.Heart) { TvSealSlot(fav, it) }
                val all = members.isNotEmpty() && members.all { chrome.isPlayed(it.id, it.played) }
                TvActionButton("cta-played", if (all) "全部已看" else "全部标记已看", { for (m in members) if (chrome.isPlayed(m.id, m.played) == all) graph.togglePlayed(chrome, m.id, all) }, icon = GuguIcon.Check)
            }
        }
        Column(Modifier.padding(top = 566.dp).fillMaxWidth()) {
            TvSecHead("本合集", modifier = Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT), trailing = if (data.count > 0) "${data.count} 部" else null)
            Spacer(Modifier.height(24.dp))
            TvAfterRetry("members", "tv-set-error-action", ready = load.value != null, otherwise = "cta")
            when {
                load.value == null && load.error != null -> TvErrorView("tv-set-error", load.error!!, load::retry, group = "members")
                members.isEmpty() -> groups.remove("members")
                else -> TvLeadRow("members", members, { "member-${it.id}" }, TvSpec.POSTER, 430.dp, visible = 8) { m, key, _ ->
                    TvPosterCard(
                        m, key, { graph.open(m.id) },
                        subtitle = listOfNotNull(m.year?.toString(), m.runtimeSec?.let { "${((it + 30) / 60)} 分钟" }).joinToString(" · "),
                        number = (members.indexOf(m) + 1).toString(),
                        onLongClick = { TvLongPressMenu.open(m) },
                        favorite = chrome.isFavorite(m),
                    )
                }
            }
        }
    }
}

@Composable
fun TvPersonScreen(id: String, today: Today) {
    val load = rememberLoad("tv-person", id) { loadPerson(it, id) }
    val data = load.value
    when {
        data != null -> TvPerson(data, today)
        load.error != null -> TvPage("", "PROFILE", today) { ErrorView(load.error!!, load::retry) }
        else -> TvPage("", "PROFILE", today) {}
    }
}






@Composable
fun TvPerson(data: PersonData, today: Today) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val p = data.person
    val groups = remember { TvGroups() }
    LaunchedEffect(Unit) { chrome.spot = null }
    val works = data.works
    val few = works.size in 1..3
    groups.edge = { from, dir -> if (few) twoRowEdge(from, dir, "cta", "costars", groups::has) else if (dir == TvDir.Left) null else TvGroups.STAY }

    TvGroupsRoot(groups, Modifier.testTag(if (few) "tv-person-few" else "tv-person")) {

        val photo = rememberImage(p.art.poster, keepPrevious = true)
        val cf = rememberCrossfade(photo, clearOnNull = true)
        Canvas(Modifier.align(Alignment.TopEnd).width(740.dp).fillMaxHeight().testTag("tv-person-photo")) {

            cf.previous?.let { drawCover(it, Framing(0.5f, 0.12f), 1f) }
            cf.current?.let { drawCover(it, Framing(0.5f, 0.12f), cf.alpha) }
            val pc = colors.paper
            drawRect(Brush.horizontalGradient(0f to pc, 0.16f to pc.copy(alpha = 0.5f), 0.40f to Color.Transparent, 1f to Color.Transparent))
            drawRect(Brush.verticalGradient(0f to pc.copy(alpha = 0.8f), 0.15f to Color.Transparent, 0.74f to Color.Transparent, 1f to pc.copy(alpha = 0.7f)))
        }
        TvRunHead(caption = null, today = today)
        Column(Modifier.padding(start = TvSpec.LEFT, top = 128.dp).width(900.dp)) {
            TvKick("人物 · ${data.roles}")

            val long = Rules.titleUnits(p.name) > 6
            BasicText(
                p.name,
                Modifier.padding(top = 6.dp, bottom = 14.dp).testTag("tv-person-name"),
                style = Guga.song(if (long) 72.sp else 124.sp, FontWeight.Black, lineHeight = if (long) 84.sp else 136.sp, letterSpacing = if (long) 0.em else 0.06.em),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(works.size.toString(), style = Guga.numeral(TvDetailSpec.RATING), maxLines = 1)
                BasicText("部\n作品", Modifier.padding(start = 14.dp), style = Guga.song(18.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 2)
                val span = data.years?.let { (a, b) -> if (a == b) "$a" else "$a — $b" }
                val best = works.mapNotNull { w -> w.title.rating?.toDoubleOrNull()?.let { r -> r to w.title } }.maxByOrNull { it.first }?.second
                BasicText(
                    listOfNotNull(span, best?.let { "最高分《${it.name}》★ ${it.rating}" }).joinToString("　·　"),
                    Modifier.padding(start = 32.dp),
                    style = Guga.song(25.sp, FontWeight.SemiBold, colors.dim),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }


            if (!few || p.overview.isNotEmpty()) Box(
                if (few) Modifier.padding(top = 14.dp).width(860.dp).height(52.dp)
                else Modifier.padding(top = 24.dp).width(860.dp).height(92.dp).drawBehind {
                    drawLine(colors.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                    drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                },
                contentAlignment = Alignment.CenterStart,
            ) {
                if (p.overview.isEmpty()) {
                    EditorNote("暂无${p.name}的简介，以下为媒体库中的作品", label = "说明", english = "NOTES", photo = 56.dp)
                } else {
                    BasicText(tvFirstSentence(p.overview, 60), style = Guga.song(26.sp, color = colors.dim), maxLines = if (few) 1 else 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (!few) {
            groups.remove("cta"); groups.remove("costars")
            Column(Modifier.padding(top = 584.dp).width(1160.dp).fillMaxHeight()) {
                TvSecHead("作品", modifier = Modifier.padding(start = TvSpec.LEFT, end = 20.dp), trailing = "按年份 · ${works.size} 部")
                Spacer(Modifier.height(24.dp))
                if (works.isNotEmpty()) {
                    TvLeadRow("works", works, { "work-${it.title.id}" }, TvSpec.POSTER, 430.dp, default = "work-${works.first().title.id}", visible = 4) { w, key, _ ->
                        TvPosterCard(
                            w.title, key, { graph.open(w.title.id) },
                            subtitle = listOfNotNull(w.title.year?.toString(), w.role).joinToString(" · "),
                            onLongClick = { TvLongPressMenu.open(w.title) },
                            default = key == "work-${works.first().title.id}",
                        )
                    }
                }
            }
        } else {
            groups.remove("works")
            val w = works.first()

            val full = rememberLoad("tv-person-work", w.title.id) { c -> c.titleOf(c.getItem(w.title.id)) }
            val d = full.value ?: w.title
            Column(Modifier.padding(start = TvSpec.LEFT, top = 520.dp).width(TvDetailSpec.PERSON_W)) {
                TvSecHead("作品", trailing = if (works.size == 1) "仅 1 部" else "${works.size} 部")
                Row(Modifier.padding(top = 22.dp, bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    Box(Modifier.width(160.dp).height(240.dp).border(1.dp, colors.line)) { CoverImage(d.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) }
                    Column(Modifier.weight(1f)) {
                        TvTitle(d, small = true, width = 360.dp, height = 76.dp)
                        TvKick(listOfNotNull(w.role, tvKindName(d.kind), d.year?.toString()).joinToString(" · "), Modifier.padding(top = 16.dp, bottom = 8.dp))
                        val lead = tvFirstSentence(d.overview, 60)
                        if (lead.isNotEmpty()) BasicText(lead, Modifier.padding(bottom = 16.dp), style = Guga.song(25.sp, FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TvGroup("cta", listOf("cta-play", "cta-info"), default = "cta-play")
                        Row(horizontalArrangement = Arrangement.spacedBy(TvFocusSpec.BUTTON_GAP)) {
                            TvActionButton(
                                "cta-play", if (d.kind == Kind.Movie) (if (d.progress > 0f) "续看" else "播放") else "查看剧集",
                                { if (d.kind == Kind.Movie) graph.play(d.id, d.positionSec?.times(1000)) else graph.open(d.id) },
                                icon = GuguIcon.Play, primary = true, default = true,
                                sub = if (d.kind == Kind.Movie && d.progress > 0f) Rules.remaining(d.progress, d.runtimeSec) else null, progress = if (d.kind == Kind.Movie) d.progress else 0f,
                            )
                            TvActionButton("cta-info", "详情", { graph.open(d.id) }, icon = GuguIcon.Info)
                        }
                    }
                }

                val others = rememberWholeCostars(d.people.filter { it.id != p.id }.distinctBy { it.id }.take(5))
                if (others.isNotEmpty()) {
                    TvSecHead("同剧演员", small = true)
                    TvGroup("costars", others.map { "costar-${it.id}" })
                    Row(Modifier.padding(top = 16.dp).testTag("tv-costars"), horizontalArrangement = Arrangement.spacedBy(TvDetailSpec.CHIP_GAP)) {
                        for (o in others) {
                            TvChip("costar-${o.id}", o.name, false, { graph.open(o.id) }, height = 76.dp, leading = {
                                Box(Modifier.size(TvDetailSpec.COSTAR_FACE).clip(CircleShape).background(Color(0xFF2A251C))) { CoverImage(o.photo, Modifier.fillMaxSize(), Framing(0.5f, 0.2f)) }
                            })
                        }
                    }
                } else groups.remove("costars")
            }
        }
    }
}
