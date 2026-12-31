package com.gugaart.ui.screens

import androidx.compose.ui.platform.LocalDensity
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.presswork.meltingRail
import com.gugaart.ui.presswork.topMelt
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.gugaart.ui.presswork.paperStock
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.wholeOrNone
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState





val LocalPageState = staticCompositionLocalOf<String?> { null }


fun pageStateOf(raw: String?, key: String): String? =
    raw?.split(';')?.map { it.trim() }?.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.takeIf { it.isNotEmpty() }


val TITLE_BAR = 50.dp


val TITLE_BAR_ONCE = 62.dp







@Composable
fun TitlePage(
    kicker: String,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    barTitle: String = "",
    action: GuguIcon? = null,
    actionLabel: String = "",
    onAction: (() -> Unit)? = null,
    scroll: ScrollState = rememberPresetScroll(),
    tag: String = "title-page",
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val type = Guga.type
    val once = barTitle.isEmpty() || barTitle == title
    val bar = if (once) TITLE_BAR_ONCE else TITLE_BAR
    Box(modifier.fillMaxSize().testTag(tag)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).paperStock()) {
            Spacer(Modifier.height(dimens.statusBar + bar + if (once) 0.dp else 6.dp))
            if (!once) Column(Modifier.padding(horizontal = dimens.margin)) {
                Rule()
                BasicText(kicker, Modifier.padding(top = 20.dp), style = Guga.kicker(), maxLines = 1, overflow = TextOverflow.Ellipsis)

                val size = when {
                    title.length <= 4 -> type.display * 0.86f
                    title.length <= 6 -> type.display * 0.68f
                    else -> type.display * 0.56f
                }
                BasicText(title, Modifier.padding(top = 12.dp, bottom = 18.dp), style = Guga.song(size, FontWeight.Black, letterSpacing = 0.08.em, lineHeight = size * 1.2f), maxLines = 2)
            }
            content()
            Spacer(Modifier.height(72.dp))
        }

        val melt = with(LocalDensity.current) { PressSpec.TOP_MELT.toPx() }
        Box(Modifier.fillMaxWidth().topMelt(dimens.statusBar + bar, { 1f }, { scroll.value / melt })) {
            Row(Modifier.padding(top = dimens.statusBar).fillMaxWidth().height(bar).padding(horizontal = dimens.margin - 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BoxButton(GuguIcon.ChevronLeft, "返回", onBack)
                if (once) {
                    val size = type.display * (if (title.length <= 4) 0.62f else 0.5f)
                    Row(Modifier.weight(1f).padding(start = 12.dp)) {
                        BasicText(title, Modifier.alignByBaseline().semantics { heading() }, style = Guga.song(size, FontWeight.Black, letterSpacing = 0.08.em, lineHeight = size * 1.2f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(kicker.substringAfterLast(" · "), Modifier.alignByBaseline().wholeOrNone().padding(start = 10.dp), style = Guga.numeral(type.kicker * 1.05f, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
                    }
                } else Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BasicText(barTitle, style = Guga.song(type.row, FontWeight.Black, letterSpacing = 0.2.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (action != null && onAction != null) BoxButton(action, actionLabel, onAction) else if (!once) Spacer(Modifier.size(48.dp))
            }
        }
    }
}


data class PageTab(val id: String, val label: String, val count: Int? = null)





@Composable
fun TabsRow(
    tabs: List<PageTab>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    onTrailing: (() -> Unit)? = null,
    scrollable: Boolean = false,
    initialScroll: Int = 0,
) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val type = Guga.type
    val sort: @Composable (String) -> Unit = { word ->
        val press = rememberPressState()
        BasicText(
            word,
            Modifier.then(if (onTrailing != null) Modifier.pressGraphics(press).heightIn(min = 44.dp).pressable(press, label = word, onClick = onTrailing).padding(top = 12.dp) else Modifier),
            style = Guga.note(type.caption * 1.1f, colors.dim),
            maxLines = 1,
        )
    }

    val under = Guga.room < 390.dp
    Column(modifier.fillMaxWidth()) {
        Rule(Modifier.padding(horizontal = dimens.margin), strong = true)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 50.dp).then(if (scrollable) Modifier.meltingRail(rememberScrollState(initialScroll)) else Modifier).padding(horizontal = dimens.margin).testTag("page-tabs"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (scrollable) 22.dp else 18.dp),
        ) {
            for (t in tabs) {
                val on = t.id == selected
                val press = rememberPressState()
                Row(
                    Modifier.pressGraphics(press).heightIn(min = 44.dp).pressable(press, label = t.label, onClick = { onSelect(t.id) }).testTag(if (on) "page-tab-selected" else "page-tab"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(t.label, style = Guga.song(type.row * 0.98f, if (on) FontWeight.Black else FontWeight.Normal, if (on) colors.spot else colors.dim), maxLines = 1)
                    if (t.count != null) BasicText(" ${t.count}", Modifier.padding(top = 5.dp), style = Guga.numeral(type.caption, if (on) colors.spot else colors.faint), maxLines = 1)
                }
            }
            if (trailing != null && !scrollable && !under) {
                Spacer(Modifier.weight(1f))
                sort(trailing)
            }
        }
        if (trailing != null && !scrollable && under) Box(Modifier.fillMaxWidth().padding(horizontal = dimens.margin), contentAlignment = Alignment.CenterEnd) { sort(trailing) }
        Box(Modifier.fillMaxWidth().padding(horizontal = if (scrollable) 0.dp else dimens.margin).height(dimens.ruleHair).background(colors.line))
    }
}


@Composable
fun PageEnd(name: String, modifier: Modifier = Modifier) {
    BasicText("—  $name · 完  —", modifier.fillMaxWidth().padding(top = 40.dp), style = Guga.note(Guga.type.caption, Guga.colors.faint, letterSpacing = 0.2.em).copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1)
}


@Composable
fun GroupLabel(text: String, modifier: Modifier = Modifier, first: Boolean = false) {
    BasicText(text, modifier.padding(top = if (first) 16.dp else 26.dp, bottom = 6.dp), style = Guga.note(Guga.type.caption * 1.05f, Guga.colors.faint, letterSpacing = 0.2.em), maxLines = 1)
}


fun Modifier.leftRule(color: androidx.compose.ui.graphics.Color, width: androidx.compose.ui.unit.Dp = 2.dp): Modifier = drawBehind {
    drawLine(color, Offset(width.toPx() / 2, 0f), Offset(width.toPx() / 2, size.height), width.toPx())
}





@Composable
fun rememberPresetScroll(): ScrollState {
    val target = LocalPreset.current.scroll
    val scroll = rememberScrollState(target)
    ScrollsToTop { scroll.animateScrollTo(0) }
    if (target > 0) {
        androidx.compose.runtime.LaunchedEffect(scroll.maxValue) {
            val to = minOf(target, scroll.maxValue)
            if (scroll.value < to) scroll.scrollTo(to)
        }
    }
    return scroll
}
