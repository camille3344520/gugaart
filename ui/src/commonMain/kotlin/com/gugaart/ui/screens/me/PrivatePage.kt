package com.gugaart.ui.screens.me

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.KeepCardsInMargin
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.PosterCard
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.ScrollArrows
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.desktop.DeskPageHead
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.detail.contextClick
import com.gugaart.ui.desktop.deskFocusFrame
import com.gugaart.ui.lock.PrivateDoor
import com.gugaart.ui.lock.PrivateGate
import com.gugaart.ui.lock.PrivateSettingsCopy
import com.gugaart.ui.presswork.meltingRail
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.screens.open
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay


private object PrivateSpec {

    val CARD = 128.dp


    val DESK_CARD = 150.dp
    val DESK_CARDS = 5..11


    const val TYPING_MS = 350L
}





@Composable
fun PrivatePage() = PrivateDoor {
    val g = LocalGraph.current
    if (Guga.uiMode == UiMode.Desktop) DesktopPage(Modifier.testTag("private-page")) {
        DeskPageHead(PrivateSettingsCopy.TITLE)
        PrivateBody()
    } else TitlePage("我的 · PRIVATE", PrivateSettingsCopy.TITLE, onBack = { g.nav.backOrHome() }, barTitle = PrivateSettingsCopy.TITLE, tag = "private-page") {
        PrivateBody()
        Spacer(Modifier.height(60.dp))
    }
}

@Composable
private fun PrivateBody() {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val margin = Guga.dimens.margin
    val load = rememberLoad("private") { loadPrivate(it) }
    var query by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query.isNotBlank()) delay(PrivateSpec.TYPING_MS)
        asked = query.trim()
    }
    val found = rememberPrivateSearch(asked)
    val data = load.value

    Row(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) BasicText("搜索私密内容", style = Guga.song(type.row, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth().testTag("private-search").typingTarget(),
                textStyle = Guga.song(type.row, FontWeight.Bold),
                singleLine = true,
                cursorBrush = SolidColor(colors.spot),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { asked = query.trim() }),
            )
        }
        if (query.isNotEmpty()) TextLink("清空", { query = "" }, Modifier.padding(start = 12.dp), color = colors.dim)
        TextLink("立即锁定", { PrivateGate.close(); g.nav.reset(Route.Home) }, Modifier.padding(start = 16.dp).testTag("private-lock"), icon = GuguIcon.Lock)
    }
    Rule(Modifier.padding(horizontal = margin))
    when {
        asked.isNotEmpty() -> PrivateResults(asked, found)
        data == null && load.error != null -> ErrorView(load.error!!, load::retry, Modifier.padding(horizontal = margin))
        data == null -> if (load.showSkeleton) LoadingView()
        data.empty -> StateView("state-private-empty", "捧白纸", "暂无私密内容", null)
        else -> {
            if (data.resume.isNotEmpty()) PrivateRail("继续观看", "RESUME", data.resume.map { if (it.kind == Kind.Episode) it.copy(name = it.displayName) else it }, null, null)
            for (s in data.shelves) PrivateRail(
                s.library.name, "LIBRARY", s.titles,
                if (s.total > s.titles.size) "全部 ${s.total} 部 →" else "${s.total} 部",
            ) { g.nav.navigate(Route.Library(s.library.id)) }
            if (data.singles.isNotEmpty()) PrivateRail("单独设置的影片", "TITLES", data.singles, "${data.singles.size} 部", null)
        }
    }
}


@Composable
private fun PrivateRail(title: String, english: String, titles: List<Title>, trailing: String?, onAll: (() -> Unit)?) {
    val g = LocalGraph.current
    val margin = Guga.dimens.margin
    val gutter = Guga.dimens.gutter
    val desk = Guga.uiMode == UiMode.Desktop
    val card = if (desk) deskCard(margin, gutter).second else PrivateSpec.CARD
    val scroll = rememberScrollState()
    Column(Modifier.padding(top = 26.dp).testTag("private-rail")) {
        SectionHeader(title, english, Modifier.padding(horizontal = margin), trailing = trailing, onTrailing = onAll)
        if (titles.isEmpty()) BasicText("暂无影片", Modifier.padding(horizontal = margin, vertical = 18.dp), style = Guga.song(Guga.type.caption, color = Guga.colors.dim), maxLines = 1)
        else Box(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            if (desk) {
                KeepCardsInMargin(margin) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                        for (t in titles) PosterCard(t, card, { g.open(t.id) }, Modifier.contextClick(t).deskFocusFrame(card * 1.5f), subtitle = privateLine(t))
                    }
                }
                ScrollArrows(scroll, card, gutter, margin, top = card * 0.75f - ARROW / 2, size = ARROW, tag = "private")
            } else Row(Modifier.meltingRail(scroll).padding(horizontal = margin), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                for (t in titles) PosterCard(t, card, { g.open(t.id) }, subtitle = privateLine(t))
            }
        }
    }
}

private val ARROW: Dp = 44.dp


@Composable
private fun PrivateResults(word: String, found: PrivateSearch) {
    val g = LocalGraph.current
    val margin = Guga.dimens.margin
    val gutter = Guga.dimens.gutter
    val desk = Guga.uiMode == UiMode.Desktop
    val (cols, card) = if (desk) deskCard(margin, gutter) else 3 to (LocalWindowDp.current.width - margin * 2 - gutter * 2) / 3
    val titles = found.titles ?: found.before.takeIf { it.isNotEmpty() }
    when {
        found.error != null -> ErrorView(found.error, found.retry, Modifier.padding(horizontal = margin))
        titles == null -> if (found.slow) LoadingView()
        titles.isEmpty() -> BasicText("未找到「$word」", Modifier.padding(horizontal = margin, vertical = 28.dp).testTag("private-none"), style = Guga.song(Guga.type.caption, color = Guga.colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        else -> Column(Modifier.padding(horizontal = margin).testTag("private-results")) {
            for (row in titles.chunked(cols)) Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(gutter)) {
                for (t in row) PosterCard(t, card, { g.open(t.id) }, if (desk) Modifier.contextClick(t).deskFocusFrame(card * 1.5f) else Modifier, subtitle = privateLine(t))
            }
        }
    }
}

@Composable
private fun deskCard(margin: Dp, gutter: Dp): Pair<Int, Dp> {
    val room = LocalWindowDp.current.width - margin * 2
    val n = ((room + gutter) / (PrivateSpec.DESK_CARD + gutter)).toInt().coerceIn(PrivateSpec.DESK_CARDS)
    return n to (room - gutter * (n - 1)) / n
}


fun privateLine(t: Title): String = listOfNotNull(
    if (t.kind == Kind.Episode) t.episodeNo?.let { "第 $it 集" } else t.year?.toString(),
    if (t.kind == Kind.BoxSet) "合集" else null,
    if (t.progress > 0f) t.pct?.let { "已看 $it%" } else null,
).joinToString(" · ")
