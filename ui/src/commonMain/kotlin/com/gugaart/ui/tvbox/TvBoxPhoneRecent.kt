package com.gugaart.ui.tvbox

import com.gugaart.ui.presswork.railMelt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.rememberFrontRow
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp


internal data class PhoneWatchFacts(

    val episode: String?,

    val time: String?,

    val progress: Float?,
)


private const val SEEN_MIN_MS = 5_000L


private const val HOUR_MS = 3_600_000L


internal fun phoneWatchFacts(w: TvBoxWatch): PhoneWatchFacts {
    val ep = tvboxSeenEpisode(w)
    if (w.done) return PhoneWatchFacts(ep, "已看完", 1f)
    if (w.positionMs <= SEEN_MIN_MS) return PhoneWatchFacts(ep, null, null)
    val total = w.durationMs?.takeIf { it > w.positionMs } ?: return PhoneWatchFacts(ep, (if (ep == null) "已看至 " else "") + Rules.clock(w.positionMs), null)
    val at = Rules.clock(w.positionMs)
    return PhoneWatchFacts(ep, if (ep != null && total >= HOUR_MS) at else at + " / " + Rules.clock(total), (w.positionMs.toFloat() / total).coerceIn(0f, 1f))
}


@Composable
internal fun PhoneRecentRow(recent: List<TvBoxWatch>, busy: String?, modifier: Modifier = Modifier, onPlay: (TvBoxWatch) -> Unit) {
    val margin = Guga.dimens.margin

    val apis = recent.map { phoneSiteApi(TvBoxRef.parse(it.item)) }
    val titles = rememberTvBoxWatchTitles(LocalGraph.current, remember(recent, apis) { recent.mapIndexed { i, w -> w.copy(pic = tvboxPicUrl(w.pic, apis[i])) } })

    val room = LocalWindowDp.current.width - margin * 2
    val width = if (recent.size == 1) room else minOf(TvBoxPhoneSpec.RECENT_CARD, room * 0.72f)
    val list = rememberFrontRow(recent.map { it.item })
    Column(modifier.fillMaxWidth().testTag("tvbox-recent")) {
        PhoneHead("继续观看", Modifier.padding(horizontal = margin))
        LazyRow(
            Modifier.fillMaxWidth().padding(top = 12.dp).railMelt(list),
            state = list,
            contentPadding = PaddingValues(horizontal = margin),
            horizontalArrangement = Arrangement.spacedBy(TvBoxPhoneSpec.RECENT_GAP),
        ) {
            itemsIndexed(recent, key = { _, w -> w.item }) { i, w -> RecentCard(w, titles[i], width, w.item == busy) { onPlay(w) } }
        }
    }
}


@Composable
private fun RecentCard(w: TvBoxWatch, title: Title, width: Dp, busy: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val facts = phoneWatchFacts(w)
    val small = Guga.note(Guga.type.caption, colors.dim)
    Row(
        Modifier.width(width).heightIn(min = TvBoxPhoneSpec.RECENT_HEIGHT).pressable(press, label = "续看 " + listOfNotNull(w.name, facts.episode, facts.time).joinToString("，"), onClick = onClick).testTag("tvbox-recent-card"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.pressGraphics(press).size(TvBoxPhoneSpec.RECENT_POSTER, TvBoxPhoneSpec.RECENT_HEIGHT)) {
            CoverImage(rememberStandInPoster(title.art.poster, w.name, null), Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                HatchPlate(Rules.monogram(w.name, person = false), Modifier.fillMaxSize(), textSize = 15.sp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp).heightIn(min = TvBoxPhoneSpec.RECENT_HEIGHT), verticalArrangement = Arrangement.SpaceBetween) {
            BasicText(w.name, Modifier.testTag("tvbox-recent-name"), style = Guga.song(Guga.type.lead, FontWeight.Bold, lineHeight = 21.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    if (busy) {
                        BasicText("正在加载订阅", style = small, maxLines = 1)
                    } else {
                        facts.episode?.let { BasicText(it, Modifier.weight(1f, fill = false), style = small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        if (facts.time != null) BasicText((if (facts.episode != null) " · " else "") + facts.time, style = small, maxLines = 1)
                        if (facts.episode == null && facts.time == null) BasicText("最近打开", style = small, maxLines = 1)
                    }
                }

                val p = facts.progress
                Box(
                    Modifier.padding(top = 8.dp, bottom = 1.dp).fillMaxWidth().height(3.dp).then(
                        if (busy) Modifier.phoneWaitLine(true, 3.dp)
                        else if (p == null) Modifier
                        else Modifier.testTag("tvbox-recent-progress").drawBehind {
                            drawRect(colors.line)
                            drawRect(colors.spot, size = Size(size.width * p, size.height))
                        },
                    ),
                )
            }
        }
    }
}


@Composable
internal fun phoneWallCell(): Dp {
    val gaps = TvBoxPhoneSpec.WALL_GAP * (TvBoxPhoneSpec.WALL_COLUMNS - 1)
    return (LocalWindowDp.current.width - Guga.dimens.margin * 2 - gaps) / TvBoxPhoneSpec.WALL_COLUMNS - 0.5.dp
}


@Composable
internal fun PhoneGap(h: Dp) = Spacer(Modifier.height(h))
