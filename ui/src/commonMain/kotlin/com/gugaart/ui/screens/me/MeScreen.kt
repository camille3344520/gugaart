package com.gugaart.ui.screens.me

import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import com.gugaart.ui.presswork.meltingRail
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.presswork.issueSlot
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.ConfirmSheet
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.OnNewFront
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.components.backToStart
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.publicCount
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicRest
import com.gugaart.ui.data.roomFor
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.serverProblem
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.ReportScroll
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.screens.open
import com.gugaart.ui.servers.ServerSheet
import com.gugaart.ui.servers.currentServerTitle
import com.gugaart.ui.servers.namelessServer
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.session.AppSession
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyException
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer
import com.gugugaga.core.apiBaseOf
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch


val LocalMePanel = staticCompositionLocalOf<String?> { null }


private object MeSpec {
    val CARD_PHOTO = 76.dp
    val STAT = 34.sp
    val STRIP_THUMB = 124.dp
}





data class MeData(val played: Int?, val watching: Int, val favorites: Int?, val resume: List<Title>) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): MeData = resume.filterNot(hidden).let { left -> copy(watching = maxOf(watching - (resume.size - left.size), left.size), resume = left) }
}


suspend fun loadMe(client: EmbyClient): MeData {
    suspend fun count(types: List<String>, status: String): Int? = try {
        client.publicCount(LibraryQuery(includeItemTypes = types, recursive = true, status = listOf(status)))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    val resume = client.getResume(limit = client.roomFor(12, 100), o = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio")))
    val open = client.publicOnly(resume.items)
    return MeData(
        played = try {
            countWatched(client).total
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        },
        watching = publicRest(resume, open),
        favorites = count(listOf("Movie", "Series", "Episode", "BoxSet"), "IsFavorite"),
        resume = open.take(12).map { client.titleOf(it) },
    )
}


fun subscriberNo(volume: Int): String = volume.coerceAtLeast(0).toString().padStart(6, '0')


fun othersLabel(total: Int, unit: String): String = if (total > 1) "另有 ${total - 1} $unit · 切换" else "仅 1 $unit"









@Composable
fun MeScreen(today: Today, onOpenFavs: (() -> Unit)? = null, onOpenSets: (() -> Unit)? = null) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val session by graph.session.session.collectAsState()
    val s = session ?: return
    val revision by graph.session.revision.collectAsState()
    val scope = rememberCoroutineScope()
    val load: Load<MeData> = rememberLoad("me", s.userId) { loadMe(it) }
    val data = load.value
    var servers by remember { mutableStateOf<List<StoredServer>>(emptyList()) }
    LaunchedEffect(revision, s.userId) {

        servers = try {
            graph.session.saved().servers
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@LaunchedEffect
        }
    }
    val current = servers.firstOrNull { it.id == s.serverId || it.serverId == s.serverId || apiBaseOf(it.address) == s.serverUrl }
    val accounts = current?.accounts.orEmpty()
    val startPanel = LocalMePanel.current

    var open by remember { mutableStateOf(startPanel?.takeIf { it != "server" }) }
    LaunchedEffect(startPanel) { if (startPanel == "server") ServerSheet.show() }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    val scroll = rememberScrollState(LocalPreset.current.scroll)
    ReportScroll(scroll)

    androidx.compose.runtime.LaunchedEffect(Unit) { RankBoard.seen() }

    fun switchTo(server: StoredServer, account: StoredAccount) {
        if (busy != null) return
        busy = server.id + "|" + account.userId
        problem = null
        scope.launch {
            try {
                graph.session.switchAccount(server.id, account.userId)
                open = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is EmbyException && e.kind == EmbyException.Kind.Unauthorized) {

                    graph.nav.navigate(Route.Login(switch = true, server = apiBaseOf(server.address), user = account.userName))
                } else {
                    problem = serverProblem(e)
                }
            } finally {
                busy = null
            }
        }
    }

    Box(Modifier.fillMaxSize().testTag("me-screen")) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = dimens.margin)) {
            Spacer(Modifier.height(dimens.statusBar + 8.dp))
            Masthead(
                volume = "",
                date = "",
                title = "我的",
                leading = "MEMBER",
                trailing = {
                    val press = rememberPressState()
                    Box(Modifier.size(40.dp).pressGraphics(press).pressable(press, label = "设置") { graph.nav.navigate(Route.Settings()) }, contentAlignment = Alignment.CenterEnd) {
                        Icon(GuguIcon.SlidersHorizontal, colors.ink, 17.dp)
                    }
                },
            )
            ReaderCard(s, today, data?.played, Modifier.padding(top = 26.dp))
            Stats(data)
            Rule()

            SectionHeader("常用", "SHORTCUTS", Modifier.padding(top = 26.dp))
            var n = 0
            PageRow(++n, "记录", data?.let { if (it.watching > 0) "继续观看 ${it.watching} 部" else "暂无" }) { graph.nav.navigate(Route.History()) }
            val resume = data?.resume.orEmpty()
            if (resume.isNotEmpty()) {


                val rail = rememberScrollState()
                OnNewFront(remember(resume) { resume.map { it.id } }) { rail.backToStart() }
                Row(Modifier.padding(bottom = 18.dp).meltingRail(rail), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (t in resume.take(8)) {
                        val press = rememberPressState()
                        Column(Modifier.testTag("me-resume-card").width(MeSpec.STRIP_THUMB).pressGraphics(press).pressable(press, label = t.displayName) { graph.open(t.id) }) {
                            Thumb(t.art.thumb, t.displayName, MeSpec.STRIP_THUMB, Modifier.issueSlot(remember(t) { IssueCover(t.id, t) }), progress = t.progress)
                            BasicText(t.displayName, Modifier.padding(top = 8.dp), style = Guga.song(13.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Rule()
            PageRow(++n, "收藏", data?.favorites?.let { if (it > 0) "$it 部收藏" else "暂无收藏" }) { (onOpenFavs ?: { graph.nav.navigate(Route.History("favorites")) })() }
            Rule()
            val albums = com.gugaart.ui.data.Albums.all().size
            PageRow(++n, com.gugaart.ui.screens.albums.AlbumCopy.TITLE, if (albums > 0) "$albums 个专辑" else com.gugaart.ui.screens.albums.AlbumCopy.EMPTY) { graph.nav.navigate(Route.History(com.gugaart.ui.screens.albums.ALBUMS_TAB)) }
            Rule()

            if (com.gugaart.ui.data.Privacy.any) {
                PageRow(++n, com.gugaart.ui.lock.PrivateSettingsCopy.TITLE, null) { graph.nav.navigate(Route.History(com.gugaart.ui.lock.PRIVATE_TAB)) }
                Rule()
            }

            com.gugaart.ui.download.rememberDownloads()?.takeIf { it.allowed || it.mine.isNotEmpty() }?.let { dl ->
                PageRow(++n, "下载", com.gugaart.ui.download.downloadsHint(dl.mine.map { it.entry })) { graph.nav.navigate(Route.History(com.gugaart.ui.download.DOWNLOADS_TAB)) }
                Rule()
            }

            rememberWatchStats()?.let { st ->
                SectionHeader("观影统计", "STATS", Modifier.padding(top = 26.dp))
                WatchNumbers(st, MeSpec.STAT, Guga.type.caption, 28.dp, Modifier.padding(top = 14.dp))
                WatchCalendar(st, 13.dp, 3.dp, Modifier.padding(top = 16.dp))
                BasicText(calendarCaption(st), Modifier.padding(top = 8.dp, bottom = 18.dp), style = Guga.song(Guga.type.caption, color = colors.dim), maxLines = 1)
                Rule()
                rememberEntryYear()?.let { year ->
                    PageRow(++n, yearEntryLabel(year), null) { graph.nav.navigate(Route.History(YEAR_TAB)) }
                    Rule()
                }
            }

            SectionHeader("特别称号", "SPECIAL", Modifier.padding(top = 26.dp), trailing = "${RankBoard.owned.size} / ${Specials.COUNT}")
            SpecialGrid(RankBoard.owned, Modifier.padding(top = 16.dp).testTag("me-specials"), columns = if (Guga.room < 340.dp) 4 else 6, badge = 46.dp, nameSize = 11.sp, rows = 2) { id -> RankBoard.special = SpecialNews(listOf(id), browse = true) }
            Rule(Modifier.padding(top = 18.dp))


            SwitchRow("服务器", currentServerTitle() ?: s.serverName.ifBlank { s.client.namelessServer() }, othersLabel(servers.size.coerceAtLeast(1), "台"), false, tag = "me-server-row") { ServerSheet.show() }
            Rule()


            SwitchRow("账　号", s.userName, othersLabel(accounts.size.coerceAtLeast(1), "个"), open == "account", tag = "me-account-row") { open = if (open == "account") null else "account" }
            AnimatedVisibility(open == "account", enter = unfoldIn(), exit = unfoldOut()) {
                SwitchPanel("me-account-panel") {
                    for (a in accounts) {
                        val isCurrent = a.userId == s.userId
                        PanelOption(
                            title = a.userName,
                            sub = when {
                                isCurrent -> "使用中"
                                busy == current?.id + "|" + a.userId -> "切换中…"
                                else -> "已保存在本设备"
                            },
                            selected = isCurrent,
                        ) {
                            val server = current
                            if (isCurrent || server == null) open = null else switchTo(server, a)
                        }
                        Rule()
                    }
                    PanelAction("添加账号") { graph.nav.navigate(Route.Login(switch = true, server = current?.let { apiBaseOf(it.address) } ?: s.serverUrl)) }
                    Rule()
                    val press = rememberPressState()
                    Column(Modifier.fillMaxWidth().pressGraphics(press).pressable(press, label = "退出登录") { leaving = true }.padding(vertical = 14.dp).testTag("me-sign-out")) {
                        BasicText("退出登录", style = Guga.song(Guga.type.row, FontWeight.Black, colors.seal), maxLines = 1)
                        BasicText("从本设备移除「${s.userName}」", Modifier.padding(top = 4.dp), style = Guga.note(Guga.type.caption, colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Rule()
            problem?.let { BasicText("切换失败：$it", Modifier.padding(top = 10.dp), style = Guga.note(Guga.type.caption, colors.seal), maxLines = 2) }
            Spacer(Modifier.height(26.dp))
            if (onOpenSets != null) {
                PageRow(++n, "合集", null, onOpenSets)
                Rule()
            }
            PageRow(++n, "设置", "播放、字幕、弹幕、外观") { graph.nav.navigate(Route.Settings()) }
            Rule()
            PageRow(++n, "关于", graph.deps.appVersion) { graph.nav.navigate(Route.Settings("about")) }
            Rule()
            BasicText("gugaart · 第三方 Emby 客户端", Modifier.fillMaxWidth().padding(top = 30.dp), style = Guga.song(Guga.type.caption, color = colors.faint, letterSpacing = 0.2.em).copy(textAlign = TextAlign.Center), maxLines = 1)

            Spacer(Modifier.height(150.dp + dimens.tabLift))
        }
        StatusBand(solid = com.gugaart.ui.screens.scrolledPast(scroll, 2f))
        if (leaving) {
            ConfirmSheet(
                title = "退出登录？",
                confirm = "退出登录",
                onConfirm = {
                    leaving = false

                    graph.scope.launch { graph.session.signOut() }
                },
                onDismiss = { leaving = false },
                danger = true,
            )
        }
    }
}





@Composable
private fun ReaderCard(s: AppSession, today: Today, played: Int?, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Row(modifier.fillMaxWidth().border(1.dp, colors.ink).padding(horizontal = 16.dp, vertical = 20.dp).testTag("reader-card"), verticalAlignment = Alignment.CenterVertically) {
        if (LocalGugaPrefs.current.showMascot) {
            Byline(MeSpec.CARD_PHOTO, live = false)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            BasicText("MEMBER · No. ${subscriberNo(today.volume)}", style = Guga.note(Guga.type.kicker, colors.spot, letterSpacing = 0.2.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText("账号", Modifier.padding(top = 4.dp), style = Guga.song(Guga.type.section, FontWeight.Black, letterSpacing = 0.14.em), maxLines = 1)
            BasicText(s.userName, Modifier.padding(top = 8.dp), style = Guga.song(Guga.type.row, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText("已使用 ${today.volume} 天", Modifier.padding(top = 5.dp), style = Guga.song(Guga.type.caption, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (played != null) RankLine(played, Modifier.padding(top = 10.dp))
        }
    }
}


@Composable
private fun RankLine(played: Int, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val level = Ranks.levelOf(played)
    val press = rememberPressState()
    Row(
        modifier.fillMaxWidth().heightIn(min = 36.dp).pressGraphics(press).pressable(press, label = "称号 ${Ranks.badge(played)}", onClick = { RankBoard.open(RankNews(level, played, browse = true)) }).testTag("me-rank"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankBadge(level, 34.dp)

        FlowRow(Modifier.padding(start = 8.dp).weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicText(Ranks.of(level)?.title ?: "暂无称号", Modifier.align(Alignment.CenterVertically), style = Guga.song(Guga.type.row, FontWeight.Black), maxLines = 1)
            BasicText(Ranks.nextLine(played), Modifier.align(Alignment.CenterVertically), style = Guga.song(Guga.type.fine, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}


@Composable
private fun Stats(data: MeData?) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).testTag("me-stats")) {
        val cells = listOf("已看" to data?.played, "收藏" to data?.favorites)
        for ((i, c) in cells.withIndex()) {
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(colors.line))
            Column(Modifier.weight(1f).padding(start = if (i == 0) 0.dp else 16.dp, top = 14.dp, bottom = 12.dp)) {
                BasicText(c.second?.toString() ?: "—", style = Guga.numeral(MeSpec.STAT), maxLines = 1)
                BasicText(c.first, Modifier.padding(top = 2.dp), style = Guga.song(Guga.type.caption, color = colors.dim), maxLines = 1)
            }
        }
    }
}


@Composable
private fun SwitchRow(label: String, value: String, hint: String, expanded: Boolean, tag: String, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).pressGraphics(press).pressable(press, label = "$label $value", onClick = onClick).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, Modifier.widthIn(min = 64.dp).padding(end = 6.dp), style = Guga.song(Guga.type.caption, color = colors.spot, letterSpacing = 0.2.em), maxLines = 1)
        BasicText(value, Modifier.weight(1f), style = Guga.song(Guga.type.row, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(hint, Modifier.padding(start = 8.dp, end = 6.dp), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 1)
        Icon(if (expanded) GuguIcon.ChevronUp else GuguIcon.ChevronDown, colors.dim, 12.dp)
    }
}


@Composable
private fun SwitchPanel(tag: String, content: @Composable () -> Unit) {
    val colors = Guga.colors
    Column(
        Modifier.fillMaxWidth().drawBehind {
            drawLine(colors.spot, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 2.dp.toPx())
            drawLine(colors.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
        }.padding(start = 18.dp).testTag(tag),
    ) { content() }
}


@Composable
private fun PanelOption(title: String, sub: String, selected: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).pressGraphics(press).pressable(press, label = title, onClick = onClick).padding(vertical = 10.dp).testTag("me-option"), verticalAlignment = Alignment.CenterVertically) {
        RadioMark(selected, Modifier.padding(end = 14.dp), size = 8.dp)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = Guga.song(Guga.type.row * 0.94f, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(sub, Modifier.padding(top = 4.dp), style = Guga.note(Guga.type.caption, colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PanelAction(text: String, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).pressGraphics(press).pressable(press, label = text, onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(GuguIcon.Plus, colors.ink, 13.dp)
        BasicText(text, style = Guga.song(Guga.type.row * 0.94f, FontWeight.Bold), maxLines = 1)
    }
}


@Composable
private fun PageRow(number: Int, title: String, hint: String?, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).pressGraphics(press).pressable(press, label = title, onClick = onClick).testTag("me-page-row"), verticalAlignment = Alignment.CenterVertically) {
        BasicText("0$number", Modifier.width(42.dp), style = Guga.numeral(19.sp, colors.spot), maxLines = 1)
        BasicText(title, Modifier.weight(1f), style = Guga.song(22.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
        if (hint != null) BasicText(hint, Modifier.padding(start = 8.dp, end = 6.dp), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(GuguIcon.ChevronRight, colors.dim, 12.dp)
    }
}
