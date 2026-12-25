package com.gugaart.ui.subtitle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.SheetSpec
import com.gugaart.ui.components.TapOutside
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.closeOnTap
import com.gugaart.ui.components.holdTouches
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.screens.play
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyException
import com.gugugaga.core.describeEmbyError
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch








object SubtitleSearchBoard {

    var session: SubtitleSearchSession? by mutableStateOf(null)
        private set


    var play: PlaySession? by mutableStateOf(null)
        private set


    var preparing: String? by mutableStateOf(null)
        private set


    var problem: String? by mutableStateOf(null)
        private set


    var pinned: String? = null


    var pendingLocal: Pair<String, Int>? = null


    var openOnPlay: String? = null


    var netFactory: () -> SubtitleNet = { KtorSubtitleNet() }
        set(value) {
            field = value
            netCache = null
        }

    private var netCache: SubtitleNet? = null
    internal fun net(): SubtitleNet = netCache ?: netFactory().also { netCache = it }


    fun show(s: SubtitleSearchSession, fromPlayer: PlaySession?) {
        session = s
        play = fromPlayer
        preparing = null
        problem = null
    }

    fun close() {
        session = null
        play = null
        preparing = null
        problem = null
    }

    internal fun online(g: AppGraph): Boolean = GugaPrefs.parse(g.deps.local.get(com.gugaart.ui.data.GugaSettingsStore.KEY)).subtitleOnline


    internal fun langs(g: AppGraph): List<String> = com.gugaart.ui.data.effectiveSubtitleLangs(
        g.settings.state.value.playbackPrefs.subtitleLangs,
        GugaPrefs.parse(g.deps.local.get(com.gugaart.ui.data.GugaSettingsStore.KEY)).subLangsSeeded,
    ).ifEmpty { SmartMatch.DEFAULT_LANGS }


    internal fun aliasesFor(g: AppGraph, item: com.gugugaga.core.BaseItemDto): (suspend () -> List<String>)? {
        val series = item.seriesName?.takeIf { item.type == "Episode" && it.isNotBlank() } ?: return null
        return { SubtitleAliases.of(g, series) }
    }


    fun openInPlayer(play: PlaySession, g: AppGraph) {
        val snap = play.controller.value
        val item = snap.item ?: return
        val tvbox = com.gugaart.ui.tvbox.TvBoxRef.isTvBox(item.id)
        val client = if (tvbox) null else play.remote?.client ?: g.session.session.value?.client
        val r = snap.resolved
        val target = SubtitleTarget.of(item, r?.mediaSource ?: item.mediaSources.firstOrNull(), client, r?.strmTarget, r?.remoteHeaders)
        val s = SubtitleSearchSession(target, client, net(), online(g), langs(g), aliasesFor(g, item))
        show(s, play)
        g.scope.launch { s.run() }
    }


    fun openForItem(itemId: String, name: String, g: AppGraph) {
        close()
        preparing = name
        g.scope.launch {
            val client = g.session.session.value?.client
            if (client == null) {
                problem = "没有登录"
                return@launch
            }
            try {
                val item = client.getItem(itemId)
                val s = SubtitleSearchSession(SubtitleTarget.of(item, item.mediaSources.firstOrNull(), client), client, net(), online(g), langs(g), aliasesFor(g, item))
                if (preparing != name) return@launch
                show(s, null)
                s.run()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                problem = "加载失败：" + describeEmbyError(e)
            }
        }
    }






    fun choose(hit: SubtitleHit, g: AppGraph, scope: kotlinx.coroutines.CoroutineScope = g.scope) {
        val s = session ?: return
        chooseIn(s, play, hit, g, scope)
    }





    fun chooseIn(s: SubtitleSearchSession, player: PlaySession?, hit: SubtitleHit, g: AppGraph, scope: kotlinx.coroutines.CoroutineScope = g.scope, action: HitAction? = null) {
        if (s.apply is ApplyState.Working) return
        scope.launch {
            try {
                if (!hit.toEmby && (action == HitAction.Upload || action == HitAction.Retry)) {

                    try {
                        val idx = s.uploadToServer(hit)
                        com.gugaart.ui.data.ItemRevisions.bump(s.target.itemId)
                        s.apply = when {
                            idx != null && player != null -> {
                                pick(player, s.target.itemId, idx, "选上存到服务器的字幕")
                                ApplyState.Done(hit.key, "已保存到服务器")
                            }
                            idx != null -> ApplyState.Done(hit.key, "已保存到服务器")
                            else -> ApplyState.Done(hit.key, "已保存到服务器，处理中")
                        }
                        if (idx != null && player != null) close()
                    } catch (e: SubtitleUploadException) {
                        s.apply = ApplyState.Failed(hit.key, e.message ?: "保存失败", e.fail)
                    }
                } else if (hit.toEmby) {
                    val idx = s.downloadToEmby(hit)
                    s.apply = when {
                        idx != null && player != null -> {
                            pick(player, s.target.itemId, idx, "选上搜到的字幕")
                            ApplyState.Done(hit.key, "已存进 Emby，已选上")
                        }
                        idx != null -> ApplyState.Done(hit.key, "已存进 Emby")
                        else -> ApplyState.Done(hit.key, "已存进 Emby，处理中")
                    }
                    if (idx != null && player != null) close()
                } else {

                    val subs = s.fetchAll(hit)
                    val lang = if (hit.lang == SubLang.English) "eng" else "chi"
                    val sub = subs.map { a -> LocalSubtitles.add(s.target.itemId, a.text, a.format, if (subs.size == 1 && hit.format != ARCHIVE_ZIP) localLabel(hit) else archiveLabel(a.name), lang) }.first()
                    if (LocalSubtitles.urlOf(sub) == null) {
                        s.apply = ApplyState.Failed(hit.key, "加载失败")
                        return@launch
                    }
                    if (player != null) {
                        pick(player, s.target.itemId, sub.index, "加载搜到的字幕")
                        s.apply = ApplyState.Done(hit.key, "已加载 · 仅本次")
                        close()
                    } else {
                        pendingLocal = s.target.itemId to sub.index
                        s.apply = ApplyState.Done(hit.key, "开播后加载 · 仅本次")
                        close()
                        g.play(s.target.itemId)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmbyException) {
                s.apply = ApplyState.Failed(hit.key, if (e.status == 401 || e.status == 403) "账号没有下载字幕的权限" else "保存失败：" + describeEmbyError(e))
            } catch (e: DanmakuFileException) {

                s.apply = ApplyState.Failed(hit.key, DANMAKU_LABEL, danmaku = true)
            } catch (e: SubtitleFetchException) {
                s.apply = ApplyState.Failed(hit.key, e.message ?: "下载失败")
            } catch (e: Exception) {
                s.apply = ApplyState.Failed(hit.key, "出错了：" + (e.message ?: e::class.simpleName.orEmpty()))
            }
        }
    }


    internal fun pick(play: PlaySession, itemId: String, index: Int, why: String) {
        play.onSubtitleAdded?.invoke()
        select(play, itemId, index, why)
    }


    internal fun select(play: PlaySession, itemId: String, index: Int, why: String) {
        pinned = itemId
        play.subtitleWhy = "搜索"
        play.controller.reload(PlayController.ReloadPatch(subtitle = PlayController.Box(index)), why)
    }


    fun applyPending(play: PlaySession, itemId: String, phase: PlayPhase): Boolean {
        val p = pendingLocal ?: return false
        if (p.first != itemId || phase != PlayPhase.Ready) return false
        pendingLocal = null
        if (LocalSubtitles.find(p.second) == null) return false
        pick(play, itemId, p.second, "加载搜到的字幕")
        return true
    }


    fun localLabel(hit: SubtitleHit): String = "搜到的字幕 · ${hit.lang.short} · ${hit.source.label} · 仅本次"


    fun archiveLabel(name: String): String = "包里 · ${name.substringBeforeLast('.')} · 仅本次"
}


fun sourceLine(label: String, s: SourceState): String = when (s) {
    SourceState.Idle -> "$label · —"
    SourceState.Busy -> "$label · 搜索中…"
    is SourceState.Done -> if (s.count == 0) "$label · 没有" else "$label · ${s.count} 条"
    is SourceState.Off -> "$label：${s.why}"
    is SourceState.Failed -> "$label：${s.why}"
}


fun statusLine(s: SubtitleSearchSession): String = listOfNotNull(
    sourceLine("服务器", s.server),
    sourceLine("迅雷", s.thunder),
    sourceLine("射手", s.shooter),
    (if (s.print is PrintState.Got) "已取文件指纹" else printLine(s.print)).takeIf { s.online },
).joinToString("；")


fun printLine(p: PrintState): String? = when (p) {
    PrintState.Idle -> null
    PrintState.Busy -> "读取文件指纹…"
    is PrintState.Got -> "已取文件指纹 · ${listOfNotNull("迅雷".takeIf { p.prints.thunderCid != null }, "射手".takeIf { p.prints.shooterHash != null }).joinToString(" / ")}"
    is PrintState.Missing -> p.why
}


fun destinationOf(hit: SubtitleHit, inPlayer: Boolean): String = when {
    hit.toEmby -> "保存到服务器"
    inPlayer -> "仅本次播放"
    else -> "播放并加载"
}


@Composable
fun BoxScope.SubtitleSearchHost(play: PlaySession, width: Dp) {
    val snap by play.controller.snapshot.collectAsState()

    androidx.compose.runtime.LaunchedEffect(play, snap.itemId, snap.phase) { SubtitleSearchBoard.applyPending(play, snap.itemId, snap.phase) }
    DisposableEffect(play) { onDispose { if (SubtitleSearchBoard.play === play) SubtitleSearchBoard.close() } }
    val s = SubtitleSearchBoard.session ?: return
    if (SubtitleSearchBoard.play !== play) return
    SubtitleSearchLayer(s, width, inPlayer = true, onClose = { SubtitleSearchBoard.close() })
}





@Composable
fun BoxScope.SubtitleSearchLayer(s: SubtitleSearchSession, width: Dp, inPlayer: Boolean, onClose: () -> Unit) {
    TapOutside(onClose, Modifier.testTag("sub-search-outside"))
    SubtitleSearchDrawer(s, width, inPlayer, onClose)
}


@Composable
fun BoxScope.SubtitleSearchPageHost() {
    val s = SubtitleSearchBoard.session
    val preparing = SubtitleSearchBoard.preparing
    val problem = SubtitleSearchBoard.problem
    if (SubtitleSearchBoard.play != null) return
    if (s == null && preparing == null) return
    val width = if (Guga.uiMode == com.gugugaga.ds.theme.UiMode.Desktop) Guga.rem(48f) else 360.dp
    Box(

        Modifier.matchParentSize().background(Guga.colors.paper.copy(alpha = SheetSpec.SCRIM))
            .closeOnTap { SubtitleSearchBoard.close() }
            .testTag("sub-search-scrim"),
    )
    if (s != null) SubtitleSearchDrawer(s, width, inPlayer = false, onClose = { SubtitleSearchBoard.close() })
    else SubtitleSearchPreparing(preparing.orEmpty(), problem, width) { SubtitleSearchBoard.close() }
}

@Composable
private fun BoxScope.SubtitleSearchPreparing(name: String, problem: String?, width: Dp, onClose: () -> Unit) {
    val colors = Guga.colors
    BackHandlerOf(onClose)
    Box(Modifier.align(Alignment.CenterStart).width(width).fillMaxHeight().background(SheetSpec.SLIP.copy(alpha = 0.97f)).border(1.dp, colors.line).testTag("sub-search")) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            DrawerHead(onClose)
            BasicText(name, Modifier.padding(top = 12.dp), style = Guga.song(14.sp, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(problem ?: "加载中…", Modifier.padding(top = 8.dp), style = Guga.song(13.sp, color = if (problem != null) colors.seal else colors.dim), maxLines = 3)
        }
    }
}

@Composable
private fun BackHandlerOf(onClose: () -> Unit) {
    val back = LocalBackDispatcher.current
    val close = rememberUpdatedState(onClose)
    DisposableEffect(back) {
        val un = back.push {
            close.value()
            true
        }
        onDispose { un() }
    }
}

@Composable
private fun DrawerHead(onClose: () -> Unit) {
    val colors = Guga.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText("搜索字幕", style = Guga.song(22.sp, FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1)
        BasicText("SUBTITLES", Modifier.padding(start = 10.dp), style = Guga.note(13.sp, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
        Spacer(Modifier.weight(1f))
        TextLink("收起", onClose, Modifier.testTag("sub-search-close"), color = colors.dim)
    }
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(2.dp).background(colors.ink))
}

@Composable
fun BoxScope.SubtitleSearchDrawer(s: SubtitleSearchSession, width: Dp, inPlayer: Boolean, onClose: () -> Unit) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()

    val searchName: () -> Unit = {
        scope.launch {
            s.runName()
            if (s.best != null) scroll.animateScrollTo(0)
        }
    }
    BackHandlerOf(onClose)
    Box(
        Modifier.align(Alignment.CenterStart).width(width).fillMaxHeight()
            .background(SheetSpec.SLIP.copy(alpha = 0.97f))
            .border(1.dp, colors.line)


            .holdTouches()
            .testTag("sub-search"),
    ) {
        Column(Modifier.fillMaxHeight().verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 18.dp)) {
            DrawerHead(onClose)
            BasicText(s.target.title, Modifier.padding(top = 12.dp), style = Guga.song(14.sp, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(s.target.fileName, Modifier.padding(top = 2.dp), style = Guga.song(12.sp, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)

            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText("语言", style = Guga.song(13.sp, color = colors.dim), maxLines = 1)
                for (l in SearchLang.entries) {
                    val on = s.lang == l
                    val press = rememberPressState()
                    BasicText(
                        l.label,
                        Modifier.pressGraphics(press).pressable(press, label = "字幕语言 ${l.label}", onClick = {
                            if (!on && !s.searching) {
                                s.lang = l
                                scope.launch { s.run() }
                            }
                        }).border(1.dp, if (on) colors.spot else colors.line).padding(horizontal = 10.dp, vertical = 3.dp).testTag("sub-lang-${l.emby}"),
                        style = Guga.song(13.sp, if (on) FontWeight.Bold else FontWeight.Normal, if (on) colors.spot else colors.dim),
                        maxLines = 1,
                    )
                }
            }


            BasicText(
                statusLine(s),
                Modifier.padding(top = 10.dp).testTag("sub-status"),
                style = Guga.song(12.sp, color = colors.dim, lineHeight = 18.sp),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )

            val best = s.best

            if (best != null) BestCard(best, s.apply, inPlayer, hitActionsOf(best.hit, inPlayer, s.canUpload, s.apply)) { a ->
                SubtitleSearchBoard.chooseIn(s, SubtitleSearchBoard.play, best.hit, g, scope, a)
            }

            Column(Modifier.padding(top = 10.dp).testTag("sub-results")) {
                if (s.hits.isEmpty() && !s.searching) BasicText("没有结果", Modifier.padding(vertical = 10.dp), style = Guga.song(13.sp, color = colors.dim), maxLines = 2)
                s.hits.take(30).forEachIndexed { i, h ->
                    HitRow(h, i, s.apply, hitActionsOf(h, inPlayer, s.canUpload, s.apply), best = best?.takeIf { it.hit.key == h.key }) { a ->
                        SubtitleSearchBoard.chooseIn(s, SubtitleSearchBoard.play, h, g, scope, a)
                    }
                }
            }
            if (s.online) {

                BasicText("手动搜索", Modifier.padding(top = 18.dp), style = Guga.song(13.sp, FontWeight.Bold, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                Row(Modifier.padding(top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).heightIn(min = 44.dp).border(1.dp, colors.line).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                        if (s.query.isEmpty()) BasicText("片名或文件名", style = Guga.song(15.sp, color = colors.faint), maxLines = 1)
                        BasicTextField(
                            s.query,
                            { s.query = it },
                            Modifier.fillMaxWidth().testTag("sub-query").typingTarget(),
                            textStyle = Guga.song(15.sp, color = colors.ink),
                            singleLine = true,
                            cursorBrush = SolidColor(colors.spot),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { searchName() }),
                        )
                    }
                    PrimaryButton("搜索", searchName, Modifier.padding(start = 10.dp).testTag("sub-query-go"), icon = null, enabled = s.query.isNotBlank() && s.thunder != SourceState.Busy)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}






@Composable
private fun HitRow(h: SubtitleHit, index: Int, apply: ApplyState?, actions: List<HitAction>, best: ScoredHit? = null, onAction: (HitAction) -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val mine = when (apply) {
        is ApplyState.Working -> apply.key == h.key
        is ApplyState.Done -> apply.key == h.key
        is ApplyState.Failed -> apply.key == h.key
        null -> false
    }
    val single = actions.singleOrNull()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .then(if (single != null) Modifier.pressGraphics(press).pressable(press, label = "字幕 ${h.name}", onClick = { onAction(single) }) else Modifier)
            .then(if (mine) Modifier.background(colors.spot.copy(alpha = 0.14f)) else Modifier)
            .padding(vertical = 8.dp, horizontal = 6.dp).testTag("sub-hit-$index"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            if (best != null) BasicText(
                if (best.score.isExactHash) "最合适 · 精确" else "最合适",
                Modifier.padding(bottom = 2.dp).testTag("sub-hit-best"),
                style = Guga.song(11.sp, FontWeight.Black, colors.spot, letterSpacing = 0.2.em),
                maxLines = 1,
            )
            BasicText(h.name, style = Guga.song(14.sp, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = if (mine) when (apply) {
                is ApplyState.Working -> apply.step
                is ApplyState.Done -> apply.note
                is ApplyState.Failed -> apply.why
                null -> h.meta()
            } else h.meta()
            val tint = if (mine && apply is ApplyState.Failed) colors.seal else if (mine) colors.spot else colors.dim
            BasicText(line, Modifier.padding(top = 2.dp), style = Guga.song(12.sp, color = tint), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (single == null && actions.isNotEmpty()) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (a in actions) ActionStamp(a, enabled = apply !is ApplyState.Working, Modifier.testTag("sub-hit-$index-${a.name.lowercase()}")) { onAction(a) }
            }
        }
        if (single != null) BasicText(
            single.label,
            Modifier.padding(start = 8.dp).border(1.dp, if (h.toEmby) colors.spot else colors.line).padding(horizontal = 6.dp, vertical = 2.dp),
            style = Guga.song(11.sp, FontWeight.Bold, if (h.toEmby) colors.spot else colors.dim),
            maxLines = 1,
        )
    }
}


@Composable
private fun ActionStamp(a: HitAction, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val toServer = a == HitAction.Upload || a == HitAction.Retry
    Box(
        modifier.pressGraphics(press).pressable(press, enabled = enabled, label = a.label, onClick = onClick)
            .heightIn(min = 34.dp).border(1.dp, if (toServer) colors.spot else colors.line).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(a.label, style = Guga.song(12.sp, FontWeight.Bold, if (toServer) colors.spot else colors.dim), maxLines = 1)
    }
}
