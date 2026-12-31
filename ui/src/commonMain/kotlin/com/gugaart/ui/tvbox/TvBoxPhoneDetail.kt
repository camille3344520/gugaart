package com.gugaart.ui.tvbox

import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import com.gugaart.ui.presswork.typeset
import com.gugaart.ui.presswork.rememberIssueSeed
import com.gugaart.ui.presswork.IssueBody
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.ui.Today
import com.gugaart.ui.components.BleedSpec
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.components.Kicker
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.TitleSwap
import com.gugaart.ui.components.phoneHeroHeight
import com.gugaart.ui.components.rememberLogoSwap
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Rules
import com.gugaart.ui.screens.BackRow
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.detail.Overview
import com.gugaart.ui.screens.detail.PHONE_FOLD_CHARS
import com.gugaart.ui.screens.rememberPresetScroll
import com.gugaart.ui.screens.scrolledPast
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugugaga.app.data.rememberImageWithSource
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first








private data class PhoneDetailWhy(val title: String, val line: String)


internal fun phoneDetailWhy(raw: String?): String = raw?.trim()?.takeIf { it in OWN_WORDS } ?: "站点访问失败"

private val OWN_WORDS = setOf("站点未收录此影片", "站点无响应", "站点未提供可播放线路")

@Composable
fun TvBoxPhoneDetail(ref: TvBoxRef, today: Today) {
    if (PanPlace.parse(ref.site) != null) TvBoxPhonePanFolder(ref, today) else PhoneVodDetail(ref)
}

@Composable
private fun PhoneVodDetail(ref: TvBoxRef) {
    val g = LocalGraph.current
    val dimens = Guga.dimens
    var detail by remember(ref.item) { mutableStateOf(TvBoxDetails.get(ref)) }
    var why by remember(ref.item) { mutableStateOf<PhoneDetailWhy?>(null) }
    var busy by remember(ref.item) { mutableStateOf(true) }
    var attempt by remember(ref.item) { mutableIntStateOf(0) }

    var reread by remember(ref.item) { mutableIntStateOf(0) }
    var moveTo by remember(ref.item) { mutableStateOf<TvBoxRef?>(null) }
    TvBoxMoveWhenOnTop(ref, moveTo)
    val ready = TvBoxHub.config(ref.sub) != null

    val failed = TvBoxHub.states[ref.sub] as? TvBoxState.Failed

    LaunchedEffect(ref.item, attempt, ready, failed) {
        if (detail != null) return@LaunchedEffect
        busy = true
        if (!ready) {
            if (TvBoxHub.removed(ref.sub)) {

                why = PhoneDetailWhy("影片加载失败", TvBoxHub.REMOVED)
                busy = false
            } else if (failed != null && reread == attempt) {
                why = PhoneDetailWhy("订阅加载失败", failed.reason)
                busy = false
            } else {
                reread = attempt
                TvBoxHub.load(ref.sub, force = failed != null)
            }
            return@LaunchedEffect
        }
        val got = try {

            val (used, d, reason) = TvBoxDetails.loadFirstWorking(ref)
            if (d != null && used.routeId != ref.item.routeId) {
                TvBoxPhonePosters.remember(used, knownPosterOf(ref))
                moveTo = used
                return@LaunchedEffect
            }
            if (d == null) why = PhoneDetailWhy("影片加载失败", phoneDetailWhy(reason))
            d
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            why = PhoneDetailWhy("影片加载失败", "站点访问失败")
            null
        }
        detail = got
        busy = false
    }

    val d = detail
    val name = (d?.let { TvBoxDetails.displayTitle(ref, it) } ?: TvBoxDetails.titleOf(ref) ?: TvBoxDetails.knownName(ref) ?: TvBoxHistory.of(ref.item)?.name)?.let(::tvboxHeroTitle)

    val api = phoneSiteApi(ref)
    val given = rememberTvBoxPic(d?.pic, api)
    val known = remember(ref.item, api) { knownPosterOf(ref) }
    val pics = remember(given, known) { listOfNotNull(given, known).distinct() }

    val look = rememberTvBoxArtwork(TvBoxIdentities.lookOf(ref))
    val gone = rememberLivePic(pics) >= pics.size
    val own = rememberImageWithSource(pics)?.first?.takeIf { it in pics } ?: known ?: given
    val year = d?.year?.let { YEAR.find(it)?.value?.toIntOrNull() }
    val found = if (gone && look == null && d != null) rememberTvBoxFound(g, d.name, year, "tv") else null
    val pic = if (gone) look?.poster ?: found?.url?.takeIf { found.tall } ?: own.takeIf { look?.wide == null && found?.wide == null } else own
    val art = Art(poster = pic, backdrop = (look?.wide ?: found?.wide).takeIf { pic == null })
    val heroH = phoneHeroHeight(art, TvBoxPhoneSpec.HERO_BARE)
    val scroll = rememberPresetScroll()
    val chrome = LocalChrome.current
    var image by remember(ref.item) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(image) { chrome.spot = image?.spot() }
    val late = rememberLate(d == null && busy, 150)
    val opening = TvBoxElsewhere.progress(ref)?.let { "正在查找其他站点 · ${it.done} / ${it.total}" } ?: if (ready) "正在加载" else "正在加载订阅"
    Box(Modifier.fillMaxSize().testTag("tvbox-phone-detail")) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            PhoneHero(art, heroH, name, d, look, noPicture = rememberIssueSeed() == null && rememberLate(image == null, 1_500), onImage = { image = it })

            IssueBody { val w = why
            when {
                d != null -> PhoneDetailBody(ref, d, scroll, heroH)
                w != null -> {
                    val search = { name?.let { g.nav.navigate(Route.Search(it)) }; Unit }

                    val lost = w.line == TvBoxHub.REMOVED && name != null
                    PhoneNotice(
                        "tvbox-detail-error", if (pic == null) "摊手" else null, w.title, w.line, Modifier.padding(top = 16.dp),
                        busy = if (!busy) null else opening,
                        action = if (lost) "搜索此影片" else "重试", onAction = { if (lost) search() else attempt++ },
                        other = if (name != null && !lost) "搜索此影片" else null, onOther = search,
                    )
                }
                else -> PhoneMainWait(if (!late) null else opening, busy = true, Modifier.padding(horizontal = dimens.margin).padding(top = BUTTON_TOP).typeset(0))
            } }
            Spacer(Modifier.height(72.dp + dimens.tabLift))
        }

        val solidAt = with(LocalDensity.current) { (heroH - dimens.statusBar - BACK_ROW - 70.dp).coerceAtLeast(24.dp).toPx() }

        val keepable = d != null && TvBoxFavorites.canKeep(ref)
        val kept = keepable && TvBoxFavorites.has(ref)
        BackRow(
            name.orEmpty(), solid = scrolledPast(scroll, solidAt), onBack = { if (!g.nav.pop()) g.nav.reset(Route.Home) },
            favorite = kept.takeIf { keepable },
            onFavorite = if (keepable) ({ if (!TvBoxFavorites.set(ref, !kept)) TvBoxActionState.showToast("收藏失败") }) else null,
        )
    }
}

private val YEAR = Regex("""(19|20)\d{2}""")


private fun knownPosterOf(ref: TvBoxRef): String? =
    TvBoxPhonePosters.of(ref)
        ?: TvBoxSearchStore.current?.groupFor(ref.item)?.picVod?.let { v -> tvboxPicUrl(v.pic, phoneSiteApi(TvBoxRef(ref.sub, v.siteKey, v.id))) }
        ?: TvBoxHistory.of(ref.item)?.let { w -> tvboxPicUrl(w.pic, phoneSiteApi(TvBoxRef.parse(w.item))) }


@Composable
private fun PhoneHero(art: Art, height: Dp, name: String?, d: TvVodDetail?, look: TvBoxArtwork?, noPicture: Boolean, onImage: (ImageBitmap) -> Unit) {
    val colors = Guga.colors
    val margin = Guga.dimens.margin
    FullBleed(art, height, Modifier.testTag("tvbox-hero"), poster = true, onImage = onImage) {
        if (noPicture && name != null && height > TvBoxPhoneSpec.HERO_BARE) BasicText(
            Rules.monogram(name, person = false), Modifier.align(Alignment.Center).padding(bottom = 60.dp),
            style = Guga.song(88.sp, FontWeight.Black, colors.ink.copy(alpha = 0.14f), lineHeight = 110.sp), maxLines = 1,
        )

        val scrim = Modifier.drawBehind {
            val veil = phoneWordsVeil(size.height, height.toPx())
            if (noPicture || veil <= 0f) return@drawBehind
            val rise = 72.dp.toPx()
            val dark = colors.paper.copy(alpha = veil)
            drawRect(Brush.verticalGradient(0f to Color.Transparent, rise / (rise + size.height) to dark, 1f to dark, startY = -rise, endY = size.height), Offset(0f, -rise), Size(size.width, size.height + rise))
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().then(scrim).padding(horizontal = margin)) {
            val kicker = d?.let { phoneKicker(it) }.orEmpty()
            if (kicker.isNotEmpty()) Kicker(kicker, Modifier.padding(bottom = 6.dp).testTag("tvbox-kicker"))
            val room = LocalWindowDp.current.width - margin * 2
            val swap = rememberLogoSwap(look?.logo)
            if (name != null) TitleSwap(swap, minOf(room, TvBoxPhoneSpec.LOGO_W), TvBoxPhoneSpec.LOGO_H) { PhoneBigTitle(name, room) }

            val plain = name.takeIf { swap.image != null && look?.chinese == false }
            val line = listOfNotNull(plain, d?.let { listOfNotNull(it.area?.trim()?.takeIf(String::isNotEmpty), it.remarks?.trim()?.takeIf(String::isNotEmpty)).joinToString(" · ") }?.takeIf(String::isNotEmpty)).joinToString(" · ")

            BasicText(line, Modifier.padding(top = 6.dp).heightIn(min = 20.dp), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}





internal fun phoneWordsVeil(words: Float, height: Float): Float {
    val f = 1f - words / (height * BleedSpec.POSTER_FADE)
    val has = when {
        f <= 0f -> 0f
        f < 0.45f -> 0.62f * f / 0.45f
        f < BleedSpec.TEXT_FROM -> 0.62f + 0.32f * (f - 0.45f) / (BleedSpec.TEXT_FROM - 0.45f)
        else -> 0.94f
    }
    return (1f - (1f - WORDS_ON) / (1f - has)).coerceAtLeast(0f)
}

private const val WORDS_ON = 0.74f


private fun phoneKicker(d: TvVodDetail): List<String> =
    d.typeName.orEmpty().split(',', '，', '/', '、', '|', ' ').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3) +
        listOfNotNull(d.year?.let { YEAR.find(it)?.value })


@Composable
internal fun PhoneBigTitle(text: String, width: Dp, modifier: Modifier = Modifier) {
    val styles = TITLE_SIZES.map { Guga.song(it.sp, FontWeight.Black, lineHeight = (it * 1.22f).sp) }
    val measurer = rememberTextMeasurer()
    val px = with(LocalDensity.current) { width.roundToPx() }
    val at = remember(text, px, styles, measurer) {
        styles.dropLast(1).indexOfFirst { !measurer.measure(text, it, maxLines = 2, constraints = Constraints(maxWidth = px)).hasVisualOverflow }.let { if (it < 0) styles.lastIndex else it }
    }
    BasicText(text, modifier.testTag("tvbox-detail-title"), style = styles[at], maxLines = if (at == styles.lastIndex) 4 else 2, overflow = TextOverflow.Ellipsis)
}

private val TITLE_SIZES = listOf(34, 28, 24, 22)

@Composable
private fun PhoneDetailBody(ref: TvBoxRef, d: TvVodDetail, scroll: ScrollState, heroH: Dp) {
    val g = LocalGraph.current
    val margin = Guga.dimens.margin

    val work = rememberTvBoxWork(ref, d)
    val list = work.list
    val watch = TvBoxHistory.of(ref.item)
    val resume = tvboxResumeEpisode(list, watch, d)
    val button = tvboxPlayButton(ref, d, list, resume)
    val many = list.episodes.size > 1
    val target = (resume ?: list.playable.firstOrNull())?.number
    val side = Modifier.padding(horizontal = margin)


    val at = resume?.let { TvBoxHistory.positionMs(ref.item.episodeNo(it.number)) }?.takeIf { it > 0 }
    val late = rememberTvBoxLateStart(work, resume)
    val searching = rememberLate((!button.canPlay || late) && work.loading, 150)
    val main = side.padding(top = BUTTON_TOP).typeset(0)
    when {
        button.canPlay && !late -> PhoneMainButton(button.label + (at?.let { " · " + Rules.clock(it) } ?: ""), if (at == null) 0f else watch?.durationMs?.takeIf { it > 0 }?.let { at.toFloat() / it } ?: 0f, { button.onClick(g) }, main)
        work.loading || late -> PhoneMainWait(if (searching) "正在查找其他来源" else null, busy = true, main)
        else -> PhoneMainWait("站点未提供可播放线路", busy = false, main)
    }


    if (list === TvBoxEpisodeList.EMPTY && work.loading) {

        val kept = remember(scroll) { Snapshot.withoutReadObservation { scroll.value } }
        if (kept > 0) Spacer(Modifier.height(LocalWindowDp.current.height + with(LocalDensity.current) { kept.toDp() }))
        return
    }

    if (!many) PhoneAbout(d, side.padding(top = 24.dp).typeset(1))
    if (list.lines.isNotEmpty()) PhoneLines(ref, work, target, Modifier.padding(top = if (many) LINES_TOP else 20.dp).typeset(2))
    if (many) PhoneEpisodes(ref, work, resume, scroll, heroH)

    if (list.extras.isNotEmpty()) {
        PhoneHead("预告花絮", side.padding(top = 32.dp))
        PhoneCells(list.extras.withIndex().toList(), TvBoxPhoneSpec.NAMED_COLUMNS, side.padding(top = 12.dp)) { (i, c), m ->
            PhoneCell(tvboxFileTitle(c.name).ifEmpty { "花絮 ${i + 1}" }, { playTvBoxCandidate(g, c) }, m, lines = 2, tag = "tvbox-extra")
        }
    }
    if (many) PhoneAbout(d, side.padding(top = 32.dp), head = true)
}


@Composable
private fun PhoneAbout(d: TvVodDetail, modifier: Modifier, head: Boolean = false) {
    val colors = Guga.colors
    val fold = Rules.fold(d.content?.let(::plainText), PHONE_FOLD_CHARS)
    val people = listOfNotNull(
        d.director?.let(::names)?.takeIf { it.isNotBlank() }?.let { "导演" to it },
        d.actor?.let(::names)?.takeIf { it.isNotBlank() }?.let { "主演" to it },
    )
    if (fold.text.isEmpty() && people.isEmpty()) return
    Column(modifier.fillMaxWidth().testTag("tvbox-about")) {
        if (head) PhoneHead(if (fold.text.isEmpty()) "演职人员" else "简介", Modifier.padding(bottom = 14.dp))
        Overview(fold)
        for ((i, p) in people.withIndex()) Row(Modifier.fillMaxWidth().padding(top = if (i == 0 && fold.text.isEmpty()) 0.dp else if (i == 0) 16.dp else 6.dp)) {
            BasicText(p.first, Modifier.width(44.dp), style = Guga.song(14.sp, color = colors.dim, lineHeight = 22.sp), maxLines = 1)
            BasicText(p.second, Modifier.weight(1f), style = Guga.song(14.sp, lineHeight = 22.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}




@Composable
private fun PhoneLines(ref: TvBoxRef, work: TvBoxWorkState, target: Int?, modifier: Modifier) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val list = work.list
    val lock = TvBoxHistory.lockOf(ref)
    val table = rememberTvBoxLineTable(work, episode = target)

    val rows = if (table.lineCount == 0) table.rows.filter { it.kind != TvBoxLineKind.Auto } else table.rows
    val choice = table.lineCount > 1 || rows.any { it.kind == TvBoxLineKind.Share || it.kind == TvBoxLineKind.Shares }
    var open by rememberSaveable(ref.item.routeId) { mutableStateOf(false) }
    var page by rememberSaveable(ref.item.routeId) { mutableStateOf("") }
    fun close() {
        open = false
        page = ""
    }
    PhoneBackCloses(open) { if (page.isNotEmpty()) page = "" else close() }
    Column(modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin)) {
        val press = rememberPressState()
        Row(
            Modifier.fillMaxWidth().heightIn(min = TvBoxPhoneSpec.LINE)
                .then(if (choice) Modifier.pressable(press, label = if (open) "收起线路" else "切换线路") { if (open) close() else open = true } else Modifier)
                .testTag("tvbox-line-pick").pressGraphics(press),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText("线路", style = Guga.song(16.sp, FontWeight.Black), maxLines = 1)
            val ink = if (choice) colors.spot else colors.dim
            val style = Guga.song(14.sp, FontWeight.Bold, ink)
            Row(Modifier.weight(1f).padding(start = 20.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                val auto = table.rows.firstOrNull { it.kind == TvBoxLineKind.Auto }
                when {
                    table.lineCount == 0 -> BasicText("网盘分享", style = style, maxLines = 1)
                    list.line(lock) != null -> BasicText(tvboxLockLabel(list, lock), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    else -> {
                        val keep = auto?.keep.orEmpty()
                        val who = auto?.note.orEmpty().removePrefix("当前").removeSuffix(keep).trim()

                        BasicText(listOf("自动", who).filter { it.isNotEmpty() }.joinToString(" · "), Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (keep.isNotEmpty()) BasicText(" $keep", style = style, maxLines = 1)
                    }
                }
            }
            if (choice) Icon(if (open) GuguIcon.ChevronUp else GuguIcon.ChevronDown, colors.spot, 11.dp, Modifier.padding(start = 6.dp))
        }
        Rule()
        AnimatedVisibility(open && choice, enter = unfoldIn(), exit = unfoldOut()) {
            Column(Modifier.fillMaxWidth().testTag("tvbox-line-table")) {
                val shown = when (page) {
                    "all" -> table.all
                    "shares" -> table.shares
                    else -> rows
                }
                if (page.isNotEmpty()) PhoneLineBack(if (page == "all") "全部线路" else "网盘分享") { page = "" }
                for (row in shown) PhoneLineRow(row, target) {
                    when (row.kind) {
                        TvBoxLineKind.All -> page = "all"
                        TvBoxLineKind.Shares -> page = "shares"
                        TvBoxLineKind.Auto -> {
                            pickTvBoxLine(g, ref, null)
                            close()
                        }
                        TvBoxLineKind.Heading -> {}
                        else -> list.line(row.key)?.let {
                            pickTvBoxLine(g, ref, it)
                            close()
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun PhoneLineBack(title: String, onBack: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = TvBoxPhoneSpec.LINE).pressable(press, label = "返回线路列表", onClick = onBack).testTag("tvbox-line-back").lineBelow().pressGraphics(press),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GuguIcon.ChevronLeft, colors.spot, 11.dp)
        BasicText(title, Modifier.padding(start = 10.dp), style = Guga.song(Guga.type.lead, FontWeight.Black, colors.spot), maxLines = 1)
    }
}


@Composable
private fun PhoneLineRow(row: TvBoxLineRow, episode: Int?, onPick: () -> Unit) {
    val colors = Guga.colors
    if (row.kind == TvBoxLineKind.Heading) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
            BasicText(row.name, Modifier.weight(1f), style = Guga.song(Guga.type.caption, FontWeight.Bold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(row.note, Modifier.padding(start = 12.dp), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 1)
        }
        return
    }
    val press = rememberPressState()
    val can = !row.missing
    Row(
        Modifier.fillMaxWidth().heightIn(min = TvBoxPhoneSpec.LINE)
            .pressable(press, enabled = can, label = (listOf(row.name) + row.vias + row.note.removeSuffix(" ›")).filter { it.isNotEmpty() }.joinToString("，"), onClick = onPick)
            .testTag(if (row.selected) "tvbox-line-on" else "tvbox-line").lineBelow().pressGraphics(press)
            .then(if (row.dead) Modifier.alpha(GugaColors.UNAVAILABLE_ALPHA) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        Box(Modifier.width(21.dp)) { if (row.kind.choice) RadioMark(row.selected) }
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            BasicText(tvboxNameBesideVia(row.name, row.vias), Modifier.weight(1f, fill = false), style = Guga.song(Guga.type.lead, if (row.selected) FontWeight.Black else FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (row.kind != TvBoxLineKind.Auto) ViaTags(row.vias, colors.dim, colors.spot, 11.sp, 19.dp, Modifier.padding(start = 9.dp))
        }
        val note = when {
            row.missing && episode != null -> "暂无${tvboxNumberLabel(episode)}"

            row.note.endsWith("›") -> row.note.removeSuffix("›").trim()
            else -> row.note
        }
        if (note.isNotEmpty()) BasicText(note, Modifier.padding(start = 14.dp).widthIn(max = 190.dp), style = Guga.song(Guga.type.caption, color = if (row.playing) colors.spot else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (row.kind == TvBoxLineKind.All || row.kind == TvBoxLineKind.Shares || row.kind == TvBoxLineKind.Share) Icon(GuguIcon.ChevronRight, colors.dim, 11.dp, Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun Modifier.lineBelow(): Modifier {
    val line = Guga.colors.line
    return drawBehind { drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
}




private val LAST_ROOM = 40.dp


private val HEAD_ROOM = 112.dp


private val BUTTON_TOP = 16.dp
private val LINES_TOP = 12.dp


private val BACK_ROW = 50.dp


private val TITLE_ROOM = 170.dp


private data class EpisodeSpot(val number: Int, val top: Float, val bottom: Float)


@Composable
private fun PhoneEpisodes(ref: TvBoxRef, work: TvBoxWorkState, resume: TvBoxUnifiedEpisode?, scroll: ScrollState, heroH: Dp) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val margin = Guga.dimens.margin
    val eps = work.list.episodes
    val named = remember(eps) { tvEpisodesNamed(eps) }
    val per = if (named) TvEpisodeGridSpec.NAMED_PER else TvEpisodeGridSpec.PER
    val parts = remember(eps, per) { eps.chunked(per) }

    var picked by rememberSaveable(ref.item.routeId) { mutableIntStateOf(-1) }
    val home = resume?.let { r -> parts.indexOfFirst { p -> p.any { it.number == r.number } } }?.coerceAtLeast(0) ?: 0
    val segment = (if (picked >= 0) picked else home).coerceIn(0, parts.lastIndex)

    val needs = remember(eps, work.status) { eps.associate { e -> e.number to tvboxEpisodeNeeds(e, work.status) } }
    val unit = remember(eps) { listOf('期', '话').firstOrNull { u -> eps.count { u in it.label } * 2 > eps.size } ?: '集' }



    var cell by remember(ref.item) { mutableStateOf<EpisodeSpot?>(null) }
    var followed by rememberSaveable(ref.item.routeId) { mutableIntStateOf(0) }
    val room = with(LocalDensity.current) { LAST_ROOM.toPx() }
    val above = with(LocalDensity.current) { HEAD_ROOM.toPx() }

    val bar = with(LocalDensity.current) { (Guga.dimens.statusBar + BACK_ROW).roundToPx() }
    val blocks = with(LocalDensity.current) {
        val button = heroH + BUTTON_TOP + TvBoxPhoneSpec.BUTTON
        val lines = button + LINES_TOP + TvBoxPhoneSpec.LINE + Guga.dimens.ruleHair
        listOf(heroH - TITLE_ROOM, heroH, button, lines).map { it.roundToPx() }.zipWithNext()
    }
    val last = resume?.number
    if (last != null) LaunchedEffect(ref.item, last) {
        if (last == followed) return@LaunchedEffect

        picked = -1
        followed = last
        val c = snapshotFlow { cell }.first { it?.number == last } ?: return@LaunchedEffect
        val want = when {
            c.bottom + room > scroll.value + scroll.viewportSize -> c.bottom + room - scroll.viewportSize
            c.top < scroll.value + bar -> c.top - above - bar
            else -> return@LaunchedEffect
        }.toInt()
        val edge = want + bar
        val clear = blocks.firstOrNull { (from, to) -> edge > from && edge < to }?.second ?: edge
        if (!scroll.isScrollInProgress) scroll.scrollTo((clear - bar).coerceIn(0, scroll.maxValue))
    }

    PhoneHead("选集", Modifier.padding(horizontal = margin).padding(top = 28.dp), trailing = "${eps.size} $unit")
    if (parts.size > 1) {
        PhoneTabStrip(
            parts.mapIndexed { i, p -> PhoneBarTab("$i", tvSegmentText(p.first(), p.last(), named), i == segment) { picked = i } },
            start = margin, end = margin, Modifier.padding(top = 4.dp).testTag("tvbox-segments"), tag = "tvbox-segment",
        )
    }
    tvboxNeedsNote(needs)?.let { BasicText(it, Modifier.padding(horizontal = margin).padding(top = 8.dp), style = Guga.note(Guga.type.caption, colors.dim).copy(lineHeight = 19.sp), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    PhoneCells(parts[segment], if (named) TvBoxPhoneSpec.NAMED_COLUMNS else TvBoxPhoneSpec.EPISODE_COLUMNS, Modifier.padding(horizontal = margin).padding(top = 12.dp)) { e, m ->
        val on = resume?.number == e.number
        val pan = needs[e.number]?.let(::tvboxPanShort)
        PhoneCell(
            if (named) e.label else "${e.number}", { playTvBoxEpisode(g, ref, e.number) },
            if (on) m.onGloballyPositioned { c -> (c.positionInRoot().y + scroll.value).let { top -> cell = EpisodeSpot(e.number, top, top + c.size.height) } } else m,
            selected = on, dead = e.missing, note = pan,
            size = if (named) 14.sp else if (e.number > 999) 14.sp else 17.sp, lines = if (named) 2 else 1, numeral = !named,
            label = listOfNotNull(e.label, if (e.missing) "暂无资源" else pan?.let { "需登录$it" }).joinToString("，"),
            tag = if (e.missing) "tvbox-ep-missing" else if (on) "tvbox-ep-on" else "tvbox-ep",
        )
    }
}



@Composable
private fun TvBoxPhonePanFolder(ref: TvBoxRef, today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    remember(g) { PanAccounts.bind(g) }
    val place = PanPlace.parse(ref.site) ?: return
    val turn = PanAccounts.turn(place)
    var files by remember(ref.site, ref.vod, turn) { mutableStateOf(PanFolders.cached(ref.site, ref.vod)) }
    var error by remember(ref.site, ref.vod) { mutableStateOf<String?>(null) }
    var attempt by remember(ref.site, ref.vod) { mutableIntStateOf(0) }
    var confirm by remember(ref.site, ref.vod) { mutableStateOf<Int?>(null) }
    LaunchedEffect(ref.site, ref.vod, attempt, turn) {
        if (files != null) return@LaunchedEffect
        error = null
        files = try {
            PanFolders.load(place, ref.vod)
        } catch (e: CancellationException) {
            throw e
        } catch (e: com.gugaart.tvbox.pan.PanException) {
            error = panProblem(e)
            null
        } catch (_: Exception) {
            error = "目录加载失败"
            null
        }
    }
    val title = PanFolders.titles[ref.site + "|" + ref.vod] ?: if (place.share != null) "分享" else panName(place.kind)
    fun play(i: Int) = g.nav.navigate(Route.Play(ref.play(0, i).routeId, startMs = TvBoxHistory.positionMs(ref.play(0, i))))
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = dimens.margin)) {
            Spacer(Modifier.height(dimens.statusBar + 58.dp))
            BasicText(title, style = Guga.song(26.sp, FontWeight.Black), maxLines = 2)
            Rule(Modifier.padding(top = 12.dp), strong = true)
            val list = files
            when {
                list == null && error != null -> StateView("tvbox-pan-error", "摊手", "目录加载失败", error, action = "重试", onAction = { attempt++ })
                list == null -> LoadingView(seed = today.day)
                list.isEmpty() -> StateView("tvbox-pan-empty", "摊手", "目录为空", null)
                else -> {
                    val vids = list.filter { it.isVideo }
                    for ((i, f) in list.withIndex()) {
                        val vi = vids.indexOf(f)
                        PhoneRow(Rules.episodeNo(i + 1), f.name, if (f.isFolder) "目录" else f.size?.let(::sizeText), dim = !f.isFolder && !f.isVideo, onClick = when {
                            f.isFolder -> ({
                                PanFolders.titles[ref.site + "|" + f.id] = f.name
                                g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, ref.site, f.id).routeId))
                            })
                            f.isVideo -> ({
                                PanFolders.titles[ref.site + "|" + ref.vod] = title
                                PanLoginPrompt.ask(place.kind) {
                                    val needsSave = place.share != null && !PanAccounts.drive(place.kind).shareStreamsWithoutSave && !PanAccounts.saveOk(place.kind)
                                    if (needsSave) confirm = vi else play(vi)
                                }
                            })
                            else -> null
                        })
                        if (confirm != null && confirm == vi && f.isVideo) {
                            Column(Modifier.padding(vertical = 12.dp)) {
                                BasicText("需先转存到网盘根目录的「gugaart-temp」，播放下一部影片时自动删除", style = Guga.song(13.5.sp, lineHeight = 21.sp), maxLines = 4)
                                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Chip("转存并播放", true, { PanAccounts.allowSave(place.kind); confirm = null; play(vi) })
                                    Chip("取消", false, { confirm = null })
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(140.dp))
        }
        BackRow(title, solid = scroll.value > 120, onBack = { if (!g.nav.pop()) g.nav.reset(Route.Home) })
    }
}
