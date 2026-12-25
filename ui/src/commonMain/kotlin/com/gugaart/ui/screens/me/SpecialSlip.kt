package com.gugaart.ui.screens.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.launch


fun specialHead(news: SpecialNews, owned: Set<String>): String = when {
    news.browse -> if (news.ids.all { it in owned }) "已经拿到" else "还没拿到"
    news.first && news.ids.size > 1 -> "你已经拿到 ${news.ids.size} 个特别称号"
    news.ids.size > 1 -> "新拿到 ${news.ids.size} 个特别称号"
    else -> "新拿到一个特别称号"
}





@Composable
fun SpecialSlip(news: SpecialNews, onClose: () -> Unit = { RankBoard.special = null }) {
    val colors = Guga.colors
    val type = Guga.type
    val owned = RankBoard.owned
    SheetHost(onClose, tag = "special-slip") {
        SlipHeader("特别称号", "SPECIAL · 观影称号", "${owned.size.coerceAtLeast(news.owned)} / ${Specials.COUNT}")
        BasicText(specialHead(news, owned), Modifier.padding(top = 14.dp), style = Guga.song(type.caption, FontWeight.Bold, colors.spot), maxLines = 1)
        val list = news.ids.mapNotNull(Specials::of)
        if (list.size <= 2 || news.browse) {
            for (t in list) {
                val locked = news.browse && t.id !in owned
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SpecialBadge(t.id, 92.dp, locked = locked)
                    Column(Modifier.padding(start = 14.dp).weight(1f)) {
                        BasicText(t.title, Modifier.testTag("special-title"), style = Guga.song(30.sp, FontWeight.Black, lineHeight = 38.sp), maxLines = 1)
                        BasicText(t.how, Modifier.padding(top = 4.dp), style = Guga.song(type.caption, FontWeight.Bold, colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (!locked) BasicText(t.line, Modifier.padding(top = 4.dp), style = Guga.song(type.caption, color = colors.faint), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {

            val dense = list.size > 8
            SpecialGrid(list.map { it.id }.toSet(), Modifier.padding(top = 14.dp), columns = if (dense) 6 else 4, badge = if (dense) 44.dp else 56.dp, only = list.map { it.id }, nameSize = if (dense) 11.sp else 12.sp, rows = 3)
        }
        PrimaryButton(if (news.browse) "好" else "收下", onClose, Modifier.padding(top = 18.dp).testTag("special-ok"), icon = null)
    }
}





fun specialPages(owned: Set<String>, perPage: Int, ids: List<String> = Specials.ALL.map { it.id }): List<List<String>> =
    (ids.filter { it in owned } + ids.filter { it !in owned }).chunked(perPage.coerceAtLeast(1)).ifEmpty { listOf(emptyList()) }






@Composable
fun SpecialGrid(
    owned: Set<String>,
    modifier: Modifier = Modifier,
    columns: Int = 4,
    badge: Dp = 52.dp,
    only: List<String>? = null,
    nameSize: TextUnit = 12.sp,
    rows: Int = 0,
    onPick: ((String) -> Unit)? = null,
) {
    val ids = only ?: Specials.ALL.map { it.id }
    if (rows <= 0) {
        SpecialRows(ids, owned, columns, badge, nameSize, 0, onPick, modifier.fillMaxWidth().testTag("special-grid"))
        return
    }
    val pages = remember(owned, ids, rows, columns) { specialPages(owned, rows * columns, ids) }
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth().testTag("special-grid")) {
        HorizontalPager(pager, Modifier.fillMaxWidth().testTag("special-pager"), pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { p ->
            SpecialRows(pages.getOrElse(p) { emptyList() }, owned, columns, badge, nameSize, if (pages.size > 1) rows else 0, onPick, Modifier.fillMaxWidth())
        }
        if (pages.size > 1) {
            PageDots(pager.currentPage, pages.size, Modifier.padding(top = 10.dp).align(Alignment.CenterHorizontally)) { to ->
                scope.launch { pager.animateScrollToPage(to.coerceIn(0, pages.size - 1)) }
            }
        }
    }
}


@Composable
private fun SpecialRows(
    ids: List<String>,
    owned: Set<String>,
    columns: Int,
    badge: Dp,
    nameSize: TextUnit,
    padRows: Int,
    onPick: ((String) -> Unit)?,
    modifier: Modifier,
) {
    val colors = Guga.colors
    val chunks = ids.chunked(columns)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in chunks) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (id in row) {
                    val t = Specials.of(id) ?: continue
                    val got = id in owned
                    val press = rememberPressState()
                    Column(
                        Modifier.weight(1f).then(if (onPick != null) Modifier.pressGraphics(press).pressable(press, label = "特别称号 ${t.title}" + if (got) "" else "（还没拿到）", onClick = { onPick(id) }) else Modifier),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        SpecialBadge(id, badge, locked = !got)
                        BasicText(t.title, Modifier.padding(top = 4.dp), style = Guga.song(nameSize, FontWeight.Bold, if (got) colors.ink else colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        repeat((padRows - chunks.size).coerceAtLeast(0)) {
            Column(Modifier.alpha(0f).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
                SpecialBadge(Specials.ALL.first().id, badge)
                BasicText(" ", Modifier.padding(top = 4.dp), style = Guga.song(nameSize, FontWeight.Bold), maxLines = 1)
            }
        }
    }
}


@Composable
private fun PageDots(current: Int, count: Int, modifier: Modifier = Modifier, onGo: (Int) -> Unit) {
    val colors = Guga.colors
    Row(modifier.testTag("special-dots"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PageArrow("‹", "上一页", current > 0) { onGo(current - 1) }
        repeat(count) { i ->
            Box(Modifier.size(if (i == current) 7.dp else 5.dp).background(if (i == current) colors.ink else colors.faint, CircleShape))
        }
        PageArrow("›", "下一页", current < count - 1) { onGo(current + 1) }
    }
}

@Composable
private fun PageArrow(glyph: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(
        Modifier.size(28.dp).alpha(if (enabled) 1f else 0.3f).pressGraphics(press).pressable(press, label = label, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(glyph, style = Guga.song(18.sp, FontWeight.Bold, colors.dim), maxLines = 1)
    }
}
