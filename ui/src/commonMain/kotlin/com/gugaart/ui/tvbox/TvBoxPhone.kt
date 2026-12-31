package com.gugaart.ui.tvbox

import com.gugaart.ui.lock.listedSubs
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.presswork.meltingRail
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.presswork.issueSlot
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.pan.PanKind
import com.gugaart.ui.Today
import com.gugaart.ui.chrome.PhoneTabBarSpec
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.PaperField
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.ReportScroll
import com.gugaart.ui.screens.ScrollsToTop
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.screens.scrolledPast
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.launch










fun tvboxPhoneTabLabel(key: String, label: String): String = when (key) {
    "Discover" -> "直播"
    "Library" -> "站点"
    else -> label
}


@Composable
internal fun PhonePoster(name: String, pic: String?, remarks: String?, width: Dp, item: String? = null, find: Boolean = true, onLong: (() -> Unit)? = null, onOpen: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Column(Modifier.width(width).pressable(press, label = name, onLongClick = onLong, onClick = onOpen).testTag("tvbox-phone-card")) {
        Box(Modifier.pressGraphics(press).fillMaxWidth().aspectRatio(2f / 3f).issueSlot(remember(item) { item?.let { IssueCover(it) } })) {
            CoverImage(rememberCardPoster(rememberTvBoxPic(pic), name, find), Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {

                HatchPlate(Rules.monogram(name, person = false), Modifier.fillMaxSize())
            }
        }
        BasicText(name, Modifier.padding(top = 8.dp), style = Guga.song(Guga.type.caption * 1.12f, FontWeight.Bold, lineHeight = Guga.type.caption * 1.5f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!remarks.isNullOrBlank()) BasicText(remarks, Modifier.padding(top = 2.dp), style = Guga.note(Guga.type.caption * 0.9f, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
internal fun PhoneTabs(items: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().meltingRail().padding(top = 16.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        for ((i, it) in items.withIndex()) {
            val (text, on) = it
            val press = rememberPressState()
            BasicText(
                text,
                Modifier.pressGraphics(press).pressable(press, label = text) { onPick(i) }
                    .drawBehind { if (on) drawLine(colors.spot, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
                    .padding(bottom = 10.dp),
                style = Guga.song(if (on) 20.sp else 16.sp, if (on) FontWeight.Black else FontWeight.Normal, if (on) colors.ink else colors.dim),
                maxLines = 1,
            )
        }
    }
}


@Composable
internal fun PhonePage(title: String, english: String, onBack: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val dimens = Guga.dimens
    val scroll = rememberScrollState()
    ReportScroll(scroll)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = dimens.margin)) {
            Spacer(Modifier.height(dimens.statusBar + 8.dp))
            if (onBack != null) com.gugaart.ui.components.BoxButton(com.gugugaga.ds.icons.GuguIcon.ChevronLeft, "返回", onBack, Modifier.offset(x = (-4).dp))
            PhoneMasthead(title, english)
            content()
            Spacer(Modifier.height(140.dp))
        }
        StatusBand(scrolledPast(scroll, 24f), Modifier.align(Alignment.TopCenter))
    }
}


@Composable
internal fun PhoneListPage(title: String, english: String, list: LazyListState, head: @Composable () -> Unit = {}, rows: LazyListScope.() -> Unit) {
    val dimens = Guga.dimens
    val chrome = LocalChrome.current
    val returnPx = with(LocalDensity.current) { PhoneTabBarSpec.RETURN_DP.toPx() }
    LaunchedEffect(list, chrome, returnPx) {
        snapshotFlow { list.firstVisibleItemIndex * 2000f + list.firstVisibleItemScrollOffset }.collect { chrome.reportScroll(it, 0f, returnPx) }
    }
    ScrollsToTop { list.animateScrollToItem(0) }
    val solid by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 24 } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 140.dp)) {
            item(key = "head", contentType = "head") {
                Column(Modifier.fillMaxWidth().padding(horizontal = dimens.margin)) {
                    Spacer(Modifier.height(dimens.statusBar + 8.dp))
                    PhoneMasthead(title, english)
                    head()
                }
            }
            rows()
        }
        StatusBand(solid, Modifier.align(Alignment.TopCenter))
    }
}


@Composable
internal fun PhoneRow(number: String, name: String, note: String?, dim: Boolean = false, spotNote: Boolean = false, onLong: (() -> Unit)? = null, end: (@Composable () -> Unit)? = null, onClick: (() -> Unit)?) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.pressGraphics(press).pressable(press, label = name, onLongClick = onLong, onClick = onClick) else Modifier)
            .drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(vertical = if (end == null) 10.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number.isNotEmpty()) BasicText(number, Modifier.width(36.dp), style = Guga.numeral(15.sp, colors.faint), maxLines = 1)
        BasicText(name, Modifier.weight(1f), style = Guga.song(17.sp, FontWeight.Bold, if (dim) colors.faint else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note != null) BasicText(note, Modifier.padding(start = 12.dp).widthIn(max = 170.dp), style = Guga.song(12.5.sp, color = if (spotNote) colors.spot else colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (end != null) Box(Modifier.padding(start = 16.dp)) { end() }
    }
}




@Composable
fun TvBoxPhoneSites(today: Today, onBack: (() -> Unit)? = null) {
    val sub = TvBoxHub.active ?: return
    val g = LocalGraph.current
    val colors = Guga.colors
    remember(g) { PanAccounts.bind(g) }
    val config = TvBoxHub.config(sub.id)
    val sites = config?.sites.orEmpty()
    var qrFor by remember { mutableStateOf<PanKind?>(null) }
    PhonePage("站点", "SITES", onBack) {
        BasicText("网盘", Modifier.padding(top = 22.dp, bottom = 6.dp), style = Guga.song(20.sp, FontWeight.Black, letterSpacing = 0.08.em))
        Rule(strong = true)
        for ((i, k) in PanKind.entries.withIndex()) {
            val signed = PanAccounts.signedIn(k)
            PhoneRow(Rules.episodeNo(i + 1), panName(k), if (signed) "已登录 · ${PanAccounts.names[k]}" else if (qrFor == k) "扫码中" else "扫码登录", spotNote = signed, onLong = if (signed) ({ TvBoxPhoneManage.pan(k) }) else null) {
                if (signed) g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, PanPlace(k, null).site, "").routeId))
                else qrFor = if (qrFor == k) null else k
            }
            if (qrFor == k) Box(Modifier.padding(vertical = 16.dp)) { PhoneQrBlock(k) { qrFor = null } }
        }
        BasicText("站点", Modifier.padding(top = 28.dp, bottom = 6.dp), style = Guga.song(20.sp, FontWeight.Black, letterSpacing = 0.08.em))
        Rule(strong = true)
        if (TvBoxSpiderSwitch.show(sites)) {
            val on = com.gugaart.tvbox.TvBoxSpiders.enabled
            PhoneRow("", "运行订阅中的爬虫", if (on) "已开启" else "已关闭", spotNote = on) { com.gugaart.tvbox.TvBoxSpiders.setEnabled(!on) }
        }
        when (val st = TvBoxHub.states[sub.id]) {
            null, TvBoxState.Loading -> LoadingView(seed = today.day)
            is TvBoxState.Failed -> StateView("tvbox-failed", "摊手", "订阅加载失败", st.reason, action = "重试", onAction = { TvBoxHub.load(sub.id, force = true) })
            is TvBoxState.Depot -> BasicText("多仓订阅", Modifier.padding(vertical = 16.dp), style = Guga.note(Guga.type.caption, colors.dim))
            is TvBoxState.Ready -> {
                val current = TvBoxHub.site(sub.id, st.config)?.key
                val names = remember(st.config) { TvBoxNames.of(st.config) }
                for ((i, s) in sites.sortedBy { if (it.usableHere()) 0 else 1 }.withIndex()) {
                    val why = unsupportedNote(s)
                    val note = listOfNotNull(kindLabel(s.kind), why ?: when {
                        s.kind == TvBoxSiteKind.PanSearch -> "用于搜索"
                        s.kind == TvBoxSiteKind.MyDrive -> if (TvBoxHub.driveAvailable(s, st.config)) "订阅网盘配置" else "使用上方网盘"
                        s.key == current -> "使用中"
                        else -> null
                    }).joinToString(" · ")
                    PhoneRow(Rules.episodeNo(i + 1), names.label(s.name), note, dim = why != null, spotNote = why == null, onClick = when {
                        why != null || (s.kind == TvBoxSiteKind.MyDrive && !TvBoxHub.driveAvailable(s, st.config)) -> null
                        s.kind == TvBoxSiteKind.PanSearch -> ({ g.nav.navigate(Route.Search()) })
                        else -> ({
                            TvBoxHub.pickSite(sub.id, s.key)
                            TvBoxPhoneNav.goHome()
                            if (g.nav.route != Route.Home) g.nav.reset(Route.Home)
                        })
                    })
                }
            }
        }
    }
}


object TvBoxPhoneNav {
    var goHome: () -> Unit = {}
    var goLive: () -> Unit = {}
}


@Composable
internal fun PhoneQrBlock(k: PanKind, onSignedIn: () -> Unit) {
    val colors = Guga.colors
    val state = rememberQrLogin(k, onSignedIn)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(232.dp).background(Color.White), contentAlignment = Alignment.Center) {
            val q = state.qr
            if (q != null && state.problem == null) com.gugaart.ui.qr.QrImage(q.content, Modifier.size(220.dp))
            else if (state.problem == null) BasicText("正在加载二维码", style = Guga.note(13.sp, Color(0xFF555555)))
        }
        BasicText(state.line(k), Modifier.padding(top = 12.dp), style = Guga.song(16.sp, FontWeight.Black).copy(textAlign = TextAlign.Center), maxLines = 2)
        BasicText("使用另一台手机扫码，或截图后在「${panApp(k)}」中识别", Modifier.padding(top = 6.dp), style = Guga.note(12.sp, colors.faint).copy(textAlign = TextAlign.Center), maxLines = 2)
        if (state.canRetry) Chip("刷新二维码", false, { state.retry() }, Modifier.padding(top = 10.dp))
    }
}


@Composable
fun PhonePanLoginHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val k = PanLoginPrompt.kind ?: return
    val colors = Guga.colors
    SheetHost({ PanLoginPrompt.cancel() }, tag = "tvbox-phone-pan-login", bottom = true) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("登录${panName(k)}后播放", Modifier.weight(1f), style = Guga.song(20.sp, FontWeight.Black), maxLines = 1)
                Chip("取消", false, { PanLoginPrompt.cancel() })
            }
            Spacer(Modifier.height(18.dp))
            PhoneQrBlock(k) { PanLoginPrompt.done() }
        }
    }
}


@Composable
fun PhoneTmdbPromptHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val active = TvBoxHub.active
    LaunchedEffect(active != null) { if (active != null) TvBoxTmdbPrompt.maybeShow(g) }
    if (!TvBoxTmdbPrompt.open) return
    val colors = Guga.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun save() {
        if (busy) return
        busy = true
        note = "正在验证"
        scope.launch {
            val ok = TvBoxTmdbPrompt.save(g, key)
            busy = false
            note = if (ok) null else "验证失败，请检查令牌和网络"
        }
    }
    SheetHost({ TvBoxTmdbPrompt.later() }, tag = "tvbox-phone-tmdb", bottom = true) {
        Column(Modifier.fillMaxWidth()) {
            BasicText("添加 TMDB 令牌", style = Guga.song(20.sp, FontWeight.Black), maxLines = 1)
            BasicText("提高搜索、集数、弹幕和字幕的匹配准确度", Modifier.padding(top = 10.dp), style = Guga.song(14.sp, color = colors.dim, lineHeight = 22.sp), maxLines = 3)
            if (adding) {
                PaperField("TMDB 令牌", key, { key = it; note = null }, Modifier.padding(top = 14.dp), keyboard = KeyboardType.Ascii, ime = ImeAction.Done, onIme = { save() }, error = note != null && !busy, tag = "tvbox-phone-tmdb-key")
                note?.let { BasicText(it, Modifier.padding(top = 8.dp), style = Guga.song(13.sp, color = if (busy) colors.dim else colors.seal), maxLines = 1) }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("保存", true, { save() })
                    Chip("取消", false, { adding = false; note = null })
                }
            } else {
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("添加", true, { adding = true })
                    Chip("忽略", false, { TvBoxTmdbPrompt.ignore(g) })
                }
            }
        }
    }
}




@Composable
fun TvBoxPhoneMe(today: Today) {
    val g = LocalGraph.current
    val seen = TvBoxHistory.entries
    val cardW = phoneWallCell()
    val margin = Guga.dimens.margin
    val rows = remember(seen) { seen.chunked(TvBoxPhoneSpec.WALL_COLUMNS) }
    PhoneListPage("我的", "MINE", rememberLazyListState(), head = {
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(if (TvBoxFavorites.entries.isEmpty()) "收藏" else "收藏 ${TvBoxFavorites.entries.size}", false, { g.nav.navigate(Route.History("favorites")) })
            Chip("设置", false, { g.nav.navigate(Route.Settings()) })
            Chip("登录媒体服务器", false, { TvBoxHub.setActive(null); g.nav.reset(Route.Home) })
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("观看记录 · ${seen.size} 部", Modifier.weight(1f), style = Guga.song(18.sp, FontWeight.Black), maxLines = 1)
            if (seen.isNotEmpty()) TextLink("清空", TvBoxPhoneManage::allSeen, Modifier.testTag("tvbox-seen-clear"))
        }
        if (seen.isEmpty()) StateView("tvbox-me-empty", "摊手", "暂无观看记录", null)
    }) {
        items(rows, key = { it.first().item }, contentType = { "seen" }) { row ->
            Row(Modifier.padding(start = margin, end = margin, top = 10.dp, bottom = TvBoxPhoneSpec.WALL_ROW_GAP - 10.dp), horizontalArrangement = Arrangement.spacedBy(TvBoxPhoneSpec.WALL_GAP)) {
                for (w in row) PhonePoster(w.name, w.pic, tvboxSeenWords(w), cardW, onLong = { TvBoxPhoneManage.seen(w) }) {
                    w.route?.let { g.nav.navigate(it) }
                }
            }
        }
    }
}


@Composable
fun TvBoxPhoneSubs(onEnter: () -> Unit) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val wide = com.gugaart.ui.wide.LocalWideNav.current
    val colors = Guga.colors
    remember(g) { TvBoxHub.bind(g) }
    var adding by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    fun submit() {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) {
            problem = "地址需以 http:// 或 https:// 开头"
            return
        }
        val sub = TvBoxHub.add(u, null)
        url = ""
        adding = false
        enterTvBox(sub.id, g.nav, wide)
        TvBoxPhoneNav.goHome()
        onEnter()
    }
    val none = TvBoxHub.subs.isEmpty()
    Column(Modifier.fillMaxWidth().padding(top = if (none) 12.dp else 26.dp).testTag("tvbox-phone-subs")) {
        if (!none) {
            BasicText("TVBOX · 无需媒体服务器", style = Guga.song(12.sp, FontWeight.SemiBold, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
            Spacer(Modifier.height(6.dp))
        }
        for ((i, s) in TvBoxHub.subs.listedSubs().withIndex()) {
            val using = s.id == TvBoxHub.activeId
            val manage = { TvBoxPhoneManage.sub(s.id) }
            PhoneRow(
                Rules.episodeNo(i + 1), s.name, tvboxSubNote(s), spotNote = using, onLong = manage,
                end = if (using) ({ TextLink("管理", manage, Modifier.testTag("tvbox-sub-manage")) }) else null,
            ) {
                enterTvBox(s.id, g.nav, wide)
                TvBoxPhoneNav.goHome()
                onEnter()
            }
        }
        if (adding) {
            PaperField("订阅地址", url, { url = it; problem = null }, Modifier.padding(top = 12.dp), placeholder = "订阅、直播列表或采集站地址", keyboard = KeyboardType.Uri, ime = ImeAction.Done, onIme = { submit() }, error = problem != null, tag = "tvbox-phone-url")
            problem?.let { BasicText(it, Modifier.padding(top = 6.dp), style = Guga.note(12.sp, colors.seal)) }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("进入", true, { submit() })
                Chip("取消", false, { adding = false; url = ""; problem = null })
            }
        } else if (none) {

            val press = com.gugugaga.ds.physics.rememberPressState()
            Row(
                Modifier.fillMaxWidth().pressGraphics(press).heightIn(min = 54.dp).background(colors.ink).pressable(press, label = "TVBox 订阅") { adding = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                BasicText("TVBox 订阅", style = Guga.song(Guga.type.lead, FontWeight.Bold, colors.onInk, letterSpacing = 0.06.em), maxLines = 1)
            }
        } else {
            Chip("＋ 使用 TVBox 订阅", false, { adding = true }, Modifier.padding(top = 12.dp))
        }
    }
}
