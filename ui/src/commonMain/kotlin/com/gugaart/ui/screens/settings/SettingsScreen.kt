package com.gugaart.ui.screens.settings

import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.presswork.topMelt
import com.gugaart.ui.presswork.paperStock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.components.Rule
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.screens.LocalPageState
import com.gugaart.ui.screens.PageEnd
import com.gugaart.ui.screens.PageTab
import com.gugaart.ui.screens.TITLE_BAR
import com.gugaart.ui.screens.TabsRow
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.screens.pageStateOf
import com.gugaart.ui.screens.rememberPresetScroll
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.settings.formatBytes
import com.gugaart.ui.update.updater
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState






@Composable
fun SettingsScreen(section: String?) {

    if (section == OpenSourceLicenses.KEY) return LicensesPage()
    val sec = GugaSection.of(section)
    if (sec == null) SettingsIndexPage() else SettingsSectionPage(sec, section)
}


@Composable
internal fun rememberGugaStore(): GugaSettingsStore {
    val g = LocalGraph.current
    return LocalGugaSettings.current ?: remember(g) { GugaSettingsStore(g.deps.local) }
}


@Composable
private fun SettingsIndexPage() {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val facts = rememberSummaryFacts()
    val dimens = Guga.dimens
    val scroll = rememberPresetScroll()
    Box(Modifier.fillMaxSize().testTag("settings-index")) {

        val latin = Guga.room >= 390.dp
        Column(Modifier.fillMaxSize().verticalScroll(scroll).paperStock().padding(horizontal = dimens.margin)) {
            Spacer(Modifier.height(dimens.statusBar + TITLE_BAR + 6.dp))
            Rule(strong = true)
            for (s in GugaSection.entries) {
                val press = rememberPressState()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 78.dp).pressGraphics(press).pressable(press, label = s.title, onClick = { g.nav.navigate(Route.Settings(s.key)) }).padding(vertical = 10.dp).testTag("settings-row-${s.key}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(s.number, Modifier.width(48.dp), style = Guga.numeral(type.section * 1.05f, colors.spot), maxLines = 1)
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        BasicText(s.title, style = Guga.song(type.section * 0.92f, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(sectionSummary(s, facts), Modifier.padding(top = 4.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (latin) BasicText(s.english, style = Guga.numeral(type.kicker, colors.faint, letterSpacing = 0.2.em), maxLines = 1)
                    Spacer(Modifier.width(12.dp))
                    Icon(GuguIcon.ChevronRight, colors.dim, 13.dp)
                }
                Rule()
            }
            Spacer(Modifier.height(72.dp))
        }

        val melt = with(LocalDensity.current) { PressSpec.TOP_MELT.toPx() }
        Box(Modifier.fillMaxWidth().topMelt(dimens.statusBar + TITLE_BAR, { 1f }, { scroll.value / melt })) {
            Row(Modifier.padding(top = dimens.statusBar).fillMaxWidth().height(TITLE_BAR).padding(horizontal = dimens.margin - 4.dp), verticalAlignment = Alignment.CenterVertically) {
                BoxButton(GuguIcon.ChevronLeft, "返回", { g.nav.backOrHome() })
                Row(Modifier.weight(1f).padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BasicText("设置", Modifier.alignByBaseline(), style = Guga.song(type.display * 0.5f, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
                    BasicText("SETTINGS", Modifier.alignByBaseline(), style = Guga.numeral(type.kicker, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                }
                BoxButton(GuguIcon.Search, "搜索", { g.nav.navigate(Route.Search()) })
            }
        }
    }
}


@Composable
internal fun rememberSummaryFacts(): SummaryFacts {
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val prefs by rememberGugaStore().prefs.collectAsState()
    val session by g.session.session.collectAsState()
    val update by g.updater.status.collectAsState()

    val cache by produceState<String?>(null) {
        value = g.images.diskSize().bytes.takeIf { it > 0 }?.let { formatBytes(it.toDouble()) }?.let { "图片 $it" }
    }
    val source = com.gugaart.ui.tvbox.TvBoxHub.active
    return SummaryFacts(
        settings,
        prefs,
        session?.let { it.userName to it.serverName },
        g.deps.appVersion,
        cache,
        danmakuConfigured = com.gugaart.ui.danmaku.rememberDanmakuConfigured(),
        source = source?.let { it.name to com.gugaart.ui.tvbox.TvBoxHub.config(it.id)?.sites?.size },
        update = update.lastResult,
    )
}


@Composable
private fun SettingsSectionPage(section: GugaSection, wanted: String?) {
    val g = LocalGraph.current
    val pick = pageStateOf(LocalPageState.current, "pick")
    val initial = with(LocalDensity.current) { ((section.ordinal - 1).coerceAtLeast(0) * 74).dp.toPx().toInt() }
    TitlePage(
        "设置 · ${section.number} / 0${GugaSection.entries.size} · ${section.english}",
        section.title,
        onBack = { g.nav.backOrHome() },
        barTitle = "设置",
        action = GuguIcon.Search,
        actionLabel = "搜索",
        onAction = { g.nav.navigate(Route.Search()) },
        tag = "settings-${section.key}",
    ) {
        TabsRow(
            GugaSection.entries.map { PageTab(it.key, it.title) },
            section.key,
            { key -> if (key != section.key) g.nav.replace(Route.Settings(key)) },
            scrollable = true,
            initialScroll = initial,
        )
        Column(Modifier.padding(horizontal = Guga.dimens.margin), verticalArrangement = Arrangement.Top) { SectionBody(section, wanted, pick) }
        PageEnd(section.title)
    }
}


@Composable
internal fun SectionBody(section: GugaSection, wanted: String?, pick: String?) {
    when (section) {
        GugaSection.Account -> AccountSection(pick)
        GugaSection.Playback -> PlaybackSection()
        GugaSection.Picture -> PictureSection(pick)
        GugaSection.Subs -> SubsSection(pick)
        GugaSection.Danmaku -> DanmakuSection(pick)
        GugaSection.Appearance -> AppearanceSection(pick)
        GugaSection.Network -> NetworkSection(pick)
        GugaSection.System -> SystemSection(if (pick == "diag") SettingsPart.DIAGNOSTICS else wanted)
    }
}
