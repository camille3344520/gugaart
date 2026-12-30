package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.tvbox.pan.PanKind
import com.gugaart.ui.Today
import com.gugaart.ui.data.Rules
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvManageRow
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.tv.fadeEnds
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.delay




private object TvBoxTvSitesSpec {
    val OUT_IN = 84.dp
    val OUT_W = 700.dp
}

private const val PAN_STAY_KEY = "pan-stay"


internal fun toSiteHome(wide: com.gugaart.ui.wide.WideNav, nav: com.gugugaga.app.nav.NavController) {
    wide.tab = WideTab.Home
    if (nav.route != Route.Home) nav.reset(Route.Home)
}

@Composable
fun TvBoxTvSites(today: Today) {
    val sub = TvBoxHub.active ?: return
    val nav = LocalWideNav.current
    val g = LocalGraph.current
    remember(g) { PanAccounts.bind(g) }
    val config = TvBoxHub.config(sub.id)
    val sites = config?.sites.orEmpty()
    var qrFor by remember { mutableStateOf<PanKind?>(null) }

    var leaving by remember { mutableStateOf<PanKind?>(null) }
    var asked by remember { mutableStateOf<PanKind?>(null) }
    TvBack(leaving != null) { leaving = null }
    LaunchedEffect(leaving) {
        val was = asked
        asked = leaving
        val to = if (leaving != null) PAN_STAY_KEY else was?.let { "pan-${it.ordinal}" } ?: return@LaunchedEffect
        repeat(30) {
            if (g.focus.request(to)) return@LaunchedEffect
            delay(16)
        }
    }
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-sites")) {
        TvPageHeader("站点", "SITES", today, trailing = if (config != null) "${sites.size} 个 · 可用 ${sites.count { it.usableHere() }} 个" + (if (TvBoxHub.stale(sub.id)) " · 订阅刷新失败，已使用缓存" else "") else null)
        val list = rememberScrollState()
        Column(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 18.dp).fadeEnds(list, Guga.colors.paper).verticalScroll(list)) {

            TvSecHead("网盘", "CLOUD", Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR))
            for ((i, k) in PanKind.entries.withIndex()) {
                val signed = PanAccounts.signedIn(k)
                TvLineRow(
                    "pan-$i", Rules.episodeNo(i + 1), panName(k), if (signed) "已登录 · ${PanAccounts.names[k]}" else if (qrFor == k) "扫码中" else "扫码登录", default = i == 0, spotNote = signed,
                    onLongClick = if (signed) ({ leaving = if (leaving == k) null else k }) else null,
                ) {
                    if (signed) g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, PanPlace(k, null).site, "").routeId))
                    else qrFor = if (qrFor == k) null else k
                }
                if (leaving == k) TvBoxPushed("tvbox-pan-out", Modifier.padding(start = TvBoxTvSitesSpec.OUT_IN).width(TvBoxTvSitesSpec.OUT_W)) {
                    val close = { leaving = null }
                    TvBoxPushedAsk(panOutTitle(k), listOf(PAN_OUT_NOTE))
                    TvManageRow(PAN_STAY_KEY, GuguIcon.X, "取消", onLongClick = close, onClick = close)
                    TvManageRow("pan-out", GuguIcon.LogOut, PAN_OUT, danger = true, onLongClick = close) {
                        PanAccounts.signOut(k)
                        leaving = null
                    }
                }
                if (qrFor == k) Box(Modifier.padding(start = 106.dp, top = 18.dp, bottom = 24.dp)) { QrLoginBlock(k) { qrFor = null } }
            }
            Spacer(Modifier.height(36.dp))
            TvSecHead("站点", "SITES", Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR), trailing = TvBoxSpiderSwitch.note(sites))

            if (TvBoxSpiderSwitch.show(sites)) {
                val on = com.gugaart.tvbox.TvBoxSpiders.enabled
                TvLineRow("spider-switch", "", "运行订阅中的爬虫", if (on) "已开启" else "已关闭", spotNote = on) {
                    com.gugaart.tvbox.TvBoxSpiders.setEnabled(!on)
                }
            }
            when (val st = TvBoxHub.states[sub.id]) {
                null, TvBoxState.Loading -> TvLineRow("sub-loading", "", "正在加载订阅", "切换订阅") { com.gugaart.ui.tv.TvServerPanel.show() }
                is TvBoxState.Failed -> TvLineRow("reload", "", "订阅加载失败", st.reason) { TvBoxHub.load(sub.id, force = true) }
                is TvBoxState.Depot -> TvLineRow("depot-go", "", "多仓订阅", "返回首页") { toSiteHome(nav, g.nav) }
                is TvBoxState.Ready -> {
                    val ordered = sites.sortedBy { if (it.usableHere()) 0 else 1 }
                    if (ordered.isEmpty()) TvLineRow("sites-empty", "", "此订阅没有站点", "切换订阅") { com.gugaart.ui.tv.TvServerPanel.show() }
                    val current = TvBoxHub.site(sub.id, st.config)?.key
                    val names = TvBoxNames.of(st.config)
                    for ((i, s) in ordered.withIndex()) {
                        val why = unsupportedNote(s)
                        val note = listOfNotNull(names.group(s.name), kindLabel(s.kind), why ?: when {
                            s.kind == com.gugaart.tvbox.TvBoxSiteKind.PanSearch -> "用于搜索"
                            s.kind == com.gugaart.tvbox.TvBoxSiteKind.MyDrive -> if (TvBoxHub.driveAvailable(s, st.config)) "订阅网盘配置" else "使用上方网盘"
                            s.key == current -> "使用中"
                            else -> null
                        }).joinToString(" · ")
                        TvLineRow("site-$i", Rules.episodeNo(i + 1), names.display(s.name), note, dim = why != null, spotNote = why == null) {
                            when {
                                why != null -> {}
                                s.kind == com.gugaart.tvbox.TvBoxSiteKind.MyDrive && !TvBoxHub.driveAvailable(s, st.config) -> g.focus.request("pan-0")
                                s.kind == com.gugaart.tvbox.TvBoxSiteKind.PanSearch -> g.nav.navigate(Route.Search())
                                else -> {
                                    TvBoxHub.pickSite(sub.id, s.key)
                                    toSiteHome(nav, g.nav)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
    }
}
