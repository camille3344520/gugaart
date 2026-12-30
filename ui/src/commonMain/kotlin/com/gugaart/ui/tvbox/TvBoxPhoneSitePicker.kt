package com.gugaart.ui.tvbox

import com.gugaart.ui.presswork.railMelt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.ui.components.Rule
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState







internal class PhoneBarTab(val key: String, val text: String, val on: Boolean, val onClick: () -> Unit)

@Composable
internal fun PhoneSwitchBar(open: Boolean, onSwitch: () -> Unit, tabs: List<PhoneBarTab>, modifier: Modifier = Modifier, region: TvBoxRegion? = null, onRegion: () -> Unit = {}, filter: PhoneBarFilter? = null) {
    val colors = Guga.colors
    val margin = Guga.dimens.margin
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(TvBoxPhoneSpec.BAR), verticalAlignment = Alignment.CenterVertically) {
            val press = rememberPressState()
            Row(
                Modifier.fillMaxHeight().pressable(press, label = if (open) "收起站点" else "切换站点", onClick = onSwitch).testTag("tvbox-switch").padding(start = margin, end = 14.dp).pressGraphics(press),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText("站点", style = Guga.song(16.sp, FontWeight.Black, colors.spot), maxLines = 1)
                Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, colors.spot, 11.dp, Modifier.padding(start = 5.dp))
            }
            Box(Modifier.width(1.dp).height(18.dp).background(colors.line))
            if (region != null) {

                val flip = rememberPressState()
                Row(
                    Modifier.fillMaxHeight().pressable(flip, label = "当前${region.label}，点击切换到${region.other.label}", onClick = onRegion).testTag("tvbox-region").padding(horizontal = 12.dp).pressGraphics(flip),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (r in TvBoxRegion.entries) BasicText(r.label, style = Guga.song(16.sp, if (r == region) FontWeight.Black else FontWeight.Normal, if (r == region) colors.ink else colors.faint), maxLines = 1)
                }
                Box(Modifier.width(1.dp).height(18.dp).background(colors.line))
            }
            PhoneTabStrip(tabs, start = 14.dp, end = if (filter != null) 14.dp else margin, Modifier.weight(1f).testTag("tvbox-cats"))
            if (filter != null) {
                Box(Modifier.width(1.dp).height(18.dp).background(colors.line))
                PhoneFilterTab(filter, Modifier.padding(start = 12.dp, end = margin))
            }
        }

        Rule(Modifier.padding(horizontal = margin), strong = true)
    }
}


@Composable
internal fun PhoneTabStrip(tabs: List<PhoneBarTab>, start: Dp, end: Dp, modifier: Modifier = Modifier, tag: String = "tvbox-cat") {
    val at = tabs.indexOfFirst { it.on }
    val list = rememberLazyListState((at - 1).coerceAtLeast(0))

    val width by remember(list) { derivedStateOf { list.layoutInfo.viewportSize.width } }
    val melt = with(LocalDensity.current) { (PressSpec.RAIL_MELT - start).roundToPx() }
    LaunchedEffect(at, tabs.size, width) {
        if (at >= 0) list.showWhole(at, melt)
    }
    LazyRow(
        modifier.fillMaxWidth().height(TvBoxPhoneSpec.BAR).railMelt(list),
        state = list,
        contentPadding = PaddingValues(start = start - TAB_PAD, end = end - TAB_PAD),
    ) {
        itemsIndexed(tabs, key = { _, t -> t.key }) { _, t -> BarTab(t, tag) }
    }
}


internal suspend fun LazyListState.showWhole(at: Int, melt: Int) {
    fun room() = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    fun seen() = layoutInfo.visibleItemsInfo.firstOrNull { it.index == at }

    fun clear(size: Int) = if (at == 0) 0 else melt.coerceAtMost(room() - size).coerceAtLeast(0)
    fun cut(): Boolean = seen()?.let { it.offset < clear(it.size) || it.offset + it.size > room() } ?: true
    if (cut()) animateScrollToItem((at - 1).coerceAtLeast(0))
    if (cut()) animateScrollToItem(at, -clear(seen()?.size ?: room()))
}


private val TAB_PAD = 9.dp


@Composable
private fun BarTab(t: PhoneBarTab, tag: String) {
    val colors = Guga.colors
    val press = rememberPressState()
    Box(
        Modifier.height(TvBoxPhoneSpec.BAR).pressable(press, label = t.text, onClick = t.onClick).testTag(if (t.on) "$tag-on" else tag)
            .drawBehind {
                if (!t.on) return@drawBehind
                val side = TAB_PAD.toPx()
                val h = 2.dp.toPx()
                drawRect(colors.spot, Offset(side, size.height - h), Size(size.width - side * 2, h))
            }
            .padding(horizontal = TAB_PAD),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(t.text, Modifier.pressGraphics(press), style = Guga.song(16.sp, if (t.on) FontWeight.Black else FontWeight.Normal, if (t.on) colors.ink else colors.dim), maxLines = 1)
    }
}


internal class PhoneSiteGroup(val title: String?, val sites: List<TvBoxSite>)






internal fun phoneSiteGroups(sites: List<TvBoxSite>, current: String, picked: List<String>, watched: List<String>, group: (String) -> String?): List<PhoneSiteGroup> {
    val byKey = sites.associateBy { it.key }
    val recent = (listOf(current) + picked + watched).distinct().mapNotNull(byKey::get).take(TvBoxPhoneSpec.SITES_RECENT)
    val seen = recent.mapTo(HashSet()) { it.key }
    val rest = sites.filter { it.key !in seen }
    val groups = LinkedHashMap<String, MutableList<TvBoxSite>>()
    val loose = ArrayList<TvBoxSite>()
    for (s in rest) group(s.name)?.let { groups.getOrPut(it) { ArrayList() } += s } ?: run { loose += s }
    for (k in groups.filterValues { it.size == 1 }.keys) loose += groups.remove(k)!!
    if (sites.size <= TvBoxPhoneSpec.SITES_FLAT || groups.size < 2) return listOf(PhoneSiteGroup(null, recent + rest)).filter { it.sites.isNotEmpty() }
    val order = sites.withIndex().associate { (i, s) -> s.key to i }
    return buildList {
        if (recent.isNotEmpty()) add(PhoneSiteGroup("最近", recent))
        for ((k, v) in groups) add(PhoneSiteGroup(k, v))
        if (loose.isNotEmpty()) add(PhoneSiteGroup("其他", loose.sortedBy { order[it.key] }))
    }
}


@Composable
internal fun PhoneSitePicker(sub: TvBoxSub, groups: List<PhoneSiteGroup>, current: String, names: TvBoxNames?, onSubs: () -> Unit, onPick: (String) -> Unit) {
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).testTag("tvbox-site-picker")) {
        val press = rememberPressState()
        Row(
            Modifier.fillMaxWidth().height(TvBoxPhoneSpec.LINE).pressable(press, label = "切换订阅" + (sub.phoneName?.let { "，当前 $it" } ?: ""), onClick = onSubs).testTag("tvbox-subs").pressGraphics(press),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText("订阅", style = Guga.song(Guga.type.caption, color = colors.dim), maxLines = 1)
            BasicText(sub.phoneName.orEmpty(), Modifier.weight(1f).padding(horizontal = 12.dp), style = Guga.song(Guga.type.lead, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText("切换订阅", style = Guga.song(14.sp, FontWeight.Bold, colors.spot), maxLines = 1)
            Icon(GuguIcon.ChevronRight, colors.spot, 11.dp, Modifier.padding(start = 4.dp))
        }
        Rule()
        for ((i, g) in groups.withIndex()) {
            if (g.title != null) BasicText(g.title, Modifier.padding(top = if (i == 0) 14.dp else 20.dp), style = Guga.song(Guga.type.caption, FontWeight.Bold, colors.dim), maxLines = 1)
            PhoneCells(g.sites, TvBoxPhoneSpec.SITE_COLUMNS, Modifier.padding(top = if (g.title != null) 8.dp else 14.dp)) { s, m ->

                val name = if (names == null) s.name else if (g.title == null || i == 0) names.label(s.name) else names.display(s.name)
                PhoneCell(name, { onPick(s.key) }, m, selected = s.key == current, size = 13.sp, lines = 2, tag = if (s.key == current) "tvbox-site-on" else "tvbox-site")
            }
        }
        Rule(Modifier.padding(top = 18.dp))
    }
}
