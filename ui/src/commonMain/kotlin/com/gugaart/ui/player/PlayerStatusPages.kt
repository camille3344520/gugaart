package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.BoxButton
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.desktop.columnWidth
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.LocalPhoneInsets
import com.gugugaga.app.player.ErrorActionId
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


internal fun endedKicker(series: String?): String = if (series != null) "本集播放完毕 · THE END" else "播放完毕 · THE END"


internal fun endedHeadline(snap: PlayerSnapshot): String? =
    snap.item?.takeIf { it.seriesName != null }?.let { episodeHeadline(it.indexNumber, it.name.orEmpty()) }?.takeIf { it.isNotBlank() }

internal object EndedSpec {

    val START = 72.dp
    val TITLE = 220.dp
    val TITLE_TALL = 76.dp


    val NEXT = 230.dp
    val END = 40.dp


    private val STACK_LEAST = 420.dp


    fun stacked(width: Dp, height: Dp): Boolean = width < START + TITLE + NEXT + END && height >= STACK_LEAST


    private val LEAD = 8.dp
    private val FADE = 48.dp
    private const val LEFT_ENDS = 0.56f






    fun shade(width: Dp, right: Float = RIGHT): List<Pair<Float, Float>> {
        val full = ((width - END - NEXT - LEAD) / width).coerceIn(0.01f, 0.99f)
        val clear = (width - END - NEXT - LEAD - FADE) / width

        val open = ((width - END - NEXT - LEAD - FADE * (right / RIGHT)) / width).coerceAtLeast(LEFT_ENDS)
        val edge = right.coerceAtLeast(0.6f)
        return if (clear >= LEFT_ENDS) listOf(0f to 0.72f, 0.3f to 0.62f, LEFT_ENDS to 0f, open to 0f, full to right, 1f to edge)
        else listOf(0f to 0.72f, minOf(0.3f, full * 0.6f) to 0.62f, full to right, 1f to edge)
    }


    const val RIGHT = 0.5f
    const val RIGHT_ROW = 0.72f
}






@Composable
internal fun EndedPage(play: PlaySession, snap: PlayerSnapshot, art: Art) {
    val colors = Guga.colors
    val next = snap.next

    val face = com.gugaart.ui.tv.player.rememberPlayedArt(snap, art)
    val picture = rememberNextPicture(snap, face, remember(face) { setOfNotNull(face.backdrop ?: face.poster) })
    androidx.compose.runtime.DisposableEffect(play) { onDispose { play.clearSleepEnded() } }

    val asking = snap.stillWatching && next != null
    val more = rememberEndedSimilar(snap)
    val framing = Framing.of(snap.item?.seriesId ?: snap.itemId)
    val slept = rememberSleepEnded(play)

    val words: @Composable (Dp, Int) -> Unit = { title, lines ->
        BasicText(
            when {
                asking -> "继续观看？· STILL WATCHING"
                slept -> SLEEP_ENDED_LINE
                else -> endedKicker(snap.item?.seriesName)
            },

            style = Guga.kicker().copy(color = colors.ink), maxLines = lines.coerceAtMost(2),
        )
        TitleLogo(snap.item?.seriesName ?: snap.title, face.logo, title, EndedSpec.TITLE_TALL, Modifier.padding(top = 8.dp))
        endedHeadline(snap)?.let { BasicText(it, Modifier.padding(top = 8.dp).testTag("player-ended-episode"), style = Guga.song(15.sp, FontWeight.Bold), maxLines = lines, overflow = TextOverflow.Ellipsis) }
    }

    val label: @Composable (Int) -> Unit = { lines ->
        val said = episodeLines(next?.indexNumber, next?.name)
        if (next != null) {
            BasicText(said.number ?: "下一${stepWord(next)}", style = Guga.note(14.sp, colors.spot), maxLines = 1)
            if (said.title.isNotEmpty()) BasicText(said.title, Modifier.padding(top = 2.dp).testTag("player-ended-next-name"), style = Guga.song(15.sp, FontWeight.Bold), maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
    val actions: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            if (asking) {
                PrimaryButton("继续播放", { play.controller.answerStillWatching(true) }, Modifier.fillMaxWidth().testTag("still-watching-yes"))
                TextLink("退出播放", {
                    play.controller.answerStillWatching(false)
                    play.exit()
                }, Modifier.align(Alignment.End).padding(top = 6.dp).testTag("still-watching-no"), color = colors.dim)
            } else if (next != null) PrimaryButton("播放下一${stepWord(snap.item)}", { play.next() }, Modifier.fillMaxWidth().testTag("player-ended-next"))
            else PrimaryButton("返回详情", play.exit, Modifier.fillMaxWidth().testTag("player-ended-exit"), icon = null)
            if (!asking) TextLink(replayLabel(play), play::play, Modifier.align(Alignment.End).padding(top = 6.dp).testTag("player-ended-again"), color = colors.dim)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.paper).testTag("player-ended")) {
        if (EndedSpec.stacked(maxWidth, maxHeight)) {
            val image = picture.image
            val shape = when {
                next == null -> NextShape.None
                image != null -> if (picture.tall) NextShape.Tall else NextShape.Wide

                picture.waiting -> if (picture.kind == NextPictureKind.Cover) NextShape.Tall else NextShape.Wide
                else -> NextShape.None
            }

            val wide = maxWidth - EndedStackSpec.SIDE * 2
            val row: (@Composable () -> Unit)? = if (more.isEmpty()) null else ({ PhoneSimilar(more.take(EndedMoreSpec.PHONE_TALL), columnWidth(wide, EndedMoreSpec.PHONE_TALL, EndedMoreSpec.PHONE_GAP), colors.spot) })
            EndedUpright(maxHeight, face, framing, shape, picture, { words(wide, 3) }, { label(4) }, actions, row)
            BackKey(play, LocalPhoneInsets.current.top, onImage = true)
            return@BoxWithConstraints
        }
        FullBleed(Art(backdrop = face.backdrop, poster = face.poster), 412.dp, Modifier.fillMaxSize(), framing = framing)

        val row = remember { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().drawWithCache {
            val stops = EndedSpec.shade(size.width.toDp(), if (row.value) EndedSpec.RIGHT_ROW else EndedSpec.RIGHT).map { (at, alpha) -> at to colors.paper.copy(alpha = alpha) }.toTypedArray()
            val brush = Brush.horizontalGradient(*stops)
            onDrawBehind { drawRect(brush) }
        })
        BackKey(play, onImage = true)
        Row(Modifier.fillMaxSize().padding(start = EndedSpec.START, end = EndedSpec.END, top = 56.dp, bottom = 36.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                words(EndedSpec.TITLE, 1)
                if (LocalGugaPrefs.current.showMascot) {
                    com.gugaart.ui.mascot.MascotPose("G13", 64.dp, Modifier.padding(top = 18.dp), label = "鼓掌")
                }
            }
            Column(Modifier.width(EndedSpec.NEXT)) {
                if (next != null) {

                    NextPicturePlate(picture, EndedSpec.NEXT, PlayerSpec.NEXT_TALL, Modifier.weight(1f, fill = false))
                    Column(Modifier.padding(top = 10.dp, bottom = 12.dp)) { label(1) }
                } else if (more.isNotEmpty()) WholeOrNothing({ row.value = it }, Modifier.weight(1f, fill = false)) {
                    PhoneSimilar(more.take(EndedMoreSpec.PHONE_WIDE), EndedMoreSpec.PHONE_POSTER, colors.ink, Modifier.padding(bottom = EndedMoreSpec.TO_KEYS))
                }
                actions()
            }
        }
    }
}

@Composable
internal fun SpiderWaitPage(play: PlaySession) {
    val colors = Guga.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.paper).testTag("player-spider-wait")) {

        val tall = maxWidth < maxHeight
        val top = if (tall) LocalPhoneInsets.current.top else 0.dp
        Row(
            Modifier.fillMaxSize().padding(start = if (tall) 32.dp else 72.dp, end = if (tall) 32.dp else 48.dp, top = top + if (tall) 72.dp else 40.dp, bottom = if (tall) 72.dp else 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                BasicText(com.gugaart.ui.tvbox.SPIDER_WAIT_TITLE, style = Guga.song(30.sp, FontWeight.Black), maxLines = 1)
                BasicText(com.gugaart.ui.tvbox.SPIDER_WAIT_SUBTITLE, Modifier.padding(top = 10.dp), style = Guga.song(14.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 2)
                Row(Modifier.padding(top = 20.dp)) {
                    TextLink("返回", play.exit)
                }
            }
        }
        BackKey(play, top)
    }
}


@Composable
internal fun PanLoginPage(play: PlaySession, ask: com.gugaart.ui.tvbox.SpiderPanPrompt.Ask) {
    val colors = Guga.colors
    val h = com.gugaart.ui.tvbox.rememberSpiderPanLogin(ask.pan) {
        com.gugaart.ui.tvbox.SpiderPanPrompt.clear()
        play.retry()
    }
    val st = h.state
    val qr: @Composable () -> Unit = {
        Box(Modifier.size(200.dp).background(androidx.compose.ui.graphics.Color.White), contentAlignment = Alignment.Center) {
            val q = st.qr
            if (q != null) com.gugaart.ui.tvbox.SpiderPanQr(q, Modifier.size(188.dp))
            else BasicText("正在加载二维码", style = Guga.song(13.sp, color = androidx.compose.ui.graphics.Color(0xFF555555)))
        }
    }
    val text: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            BasicText("此线路需登录${ask.pan.label}", style = Guga.song(24.sp, FontWeight.Black), maxLines = 2)
            BasicText(st.line, Modifier.padding(top = 10.dp), style = Guga.song(14.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 3)
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (st.viaPage) TextLink("完成", h.recheck)
                if (st.canRetry) TextLink("刷新二维码", { st.retry() })
                if (ask.canSwitch) TextLink("切换线路", {
                    com.gugaart.ui.tvbox.SpiderPanPrompt.skipLogin(ask.itemId)
                    play.retry()
                })
                TextLink("返回", play.exit)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.paper).testTag("player-pan-login")) {
        val top = if (maxWidth < maxHeight) LocalPhoneInsets.current.top else 0.dp
        if (maxWidth < maxHeight) {
            Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 72.dp).padding(top = top), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                qr()
                text(Modifier.padding(top = 28.dp).fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize().padding(start = 72.dp, end = 48.dp, top = 40.dp, bottom = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                qr()
                text(Modifier.padding(start = 28.dp).weight(1f))
            }
        }
        BackKey(play, top)
    }
}





@Stable
internal class RetryHold(private val scope: CoroutineScope) {

    var page: PlayerSnapshot? by mutableStateOf(null)
        private set
    private var job: Job? = null

    fun start(snap: PlayerSnapshot) {
        page = snap
        job?.cancel()
        job = scope.launch {
            delay(HOLD_MS)
            page = null
        }
    }

    companion object {
        const val HOLD_MS = 700L
    }
}

private const val RETRYING = "正在重试…"


@Composable
private fun BoxScope.BackKey(play: PlaySession, top: Dp = 0.dp, onImage: Boolean = false) =
    BoxButton(GuguIcon.ChevronLeft, "返回", play.exit, Modifier.align(Alignment.TopStart).padding(start = PhoneTopBarSpec.EDGE, top = top + PhoneTopBarSpec.TOP), onImage = onImage)






@Composable
internal fun ErrorPage(play: PlaySession, snap: PlayerSnapshot, lines: com.gugaart.ui.tv.player.TvPanelLines? = null, retrying: Boolean = false, onManualRetry: () -> Unit = {}) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val controller = play.controller
    val retry = { onManualRetry(); play.retry() }

    val several = lines != null && lines.several
    var picking by remember(snap.itemId) { mutableStateOf(false) }
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {

            BasicText(PLAY_ERROR_TITLE, style = Guga.song(30.sp, FontWeight.Black), maxLines = 1)
            BasicText(playErrorReason(snap), Modifier.padding(top = 10.dp).testTag("player-error-reason"), style = Guga.song(14.sp, color = colors.dim, lineHeight = 24.sp), maxLines = 2)
            FlowRow(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                if (several) PrimaryButton(if (picking) "收起线路" else "切换线路", { picking = !picking }, Modifier.testTag("player-error-lines"), icon = null)
                for ((i, a) in playErrorActions(snap).withIndex()) {
                    val run: () -> Unit = {
                        when (a) {
                            ErrorActionId.Retry -> retry()
                            ErrorActionId.SwitchVersion -> snap.versions.firstOrNull { it.id != snap.sourceId }?.id?.let { controller.setSource(it) }
                            ErrorActionId.SwitchCore -> controller.switchCore()
                            ErrorActionId.UseEmbedded -> controller.useEmbedded()
                            ErrorActionId.External -> controller.openExternalNow()
                            ErrorActionId.Exit -> play.exit()
                            ErrorActionId.UseWeb -> {}
                        }
                    }
                    val busy = retrying && a == ErrorActionId.Retry
                    val said = if (busy) RETRYING else a.label
                    if (i == 0 && !several) PrimaryButton(said, run, icon = null, enabled = !busy) else TextLink(said, { if (!busy) run() })
                }
                g.deps.copyText?.let { copy -> snap.error?.let { raw -> TextLink("复制错误信息", { copy(raw) }, color = colors.dim) } }
            }
        }
    }
    val table: @Composable (Modifier) -> Unit = { m ->
        if (lines != null) Column(m.panelScroll()) { PhoneLinePanel(lines, { picking = false }, onAuto = retry) }
    }
    val her: @Composable () -> Unit = {

        Box(Modifier.width(210.dp), contentAlignment = Alignment.Center) { com.gugaart.ui.mascot.MascotPose("G21", 110.dp, label = "看印花稿纸") }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.paper).testTag("player-error")) {

        if (maxWidth < 560.dp) Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 72.dp + LocalPhoneInsets.current.top, bottom = 24.dp)) {
            words(Modifier.fillMaxWidth())
            if (picking) table(Modifier.fillMaxWidth().padding(top = 18.dp).weight(1f))
            else Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { her() }
        } else Row(Modifier.fillMaxSize().padding(start = 72.dp, end = if (picking) 24.dp else 48.dp, top = if (picking) 0.dp else 40.dp, bottom = if (picking) 0.dp else 28.dp), verticalAlignment = Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            if (picking) table(Modifier.padding(start = 24.dp).width(300.dp).fillMaxHeight().padding(vertical = 18.dp)) else her()
        }
        BackKey(play, if (maxWidth < 560.dp) LocalPhoneInsets.current.top else 0.dp)
    }
}
