package com.gugaart.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.gugaart.ui.screens.open
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.trakt.CalendarDay
import com.gugaart.ui.trakt.TraktService
import com.gugaart.ui.trakt.TraktState
import com.gugugaga.app.platform.localUtcOffsetMs
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch








class TraktFollowUi(val following: Boolean, val busy: Boolean, val toggle: () -> Unit)


@Composable
fun rememberTraktFollow(seriesId: String): TraktFollowUi? {
    val g = LocalGraph.current
    LaunchedEffect(Unit) {
        TraktService.bind(g)
        if (TraktService.follows.value == null) TraktService.loadFollows()
    }
    val state by TraktService.state.collectAsState()
    val follows by TraktService.follows.collectAsState()
    val client = g.session.session.collectAsState().value?.client
    val ids by produceState<Map<String, String?>?>(null, seriesId, client, state is TraktState.Connected) {
        value = if (client == null || state !is TraktState.Connected) null else try {
            client.getItem(seriesId, ItemsRequestOptions(fields = listOf("ProviderIds"), enableImages = false, enableUserData = false)).providerIds
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pid = ids
    if (state !is TraktState.Connected || client == null || pid.isNullOrEmpty()) return null
    val following = TraktService.isFollowing(follows, pid)
    return TraktFollowUi(following, busy) {
        if (!busy) {
            busy = true
            scope.launch {
                try {
                    TraktService.setFollow(client, seriesId, !following)
                } finally {
                    busy = false
                }
            }
        }
    }
}


@Composable
fun rememberTraktCalendar(): Pair<Boolean, List<CalendarDay>?> {
    val g = LocalGraph.current
    LaunchedEffect(Unit) { TraktService.bind(g) }
    val state by TraktService.state.collectAsState()
    val client = g.session.session.collectAsState().value?.client
    val connected = state is TraktState.Connected && client != null
    val stamp = com.gugaart.ui.data.Privacy.stamp()
    val days by produceState<List<CalendarDay>?>(null, connected, client, stamp) {

        if (stamp.isNotEmpty()) value = null
        if (connected && client != null) {
            val now = currentTimeMillis()
            value = TraktService.calendar(client, now, { localUtcOffsetMs(it) }) ?: emptyList()
        }
    }
    return connected to days
}





@Composable
fun TraktCalendarSection(modifier: Modifier = Modifier, titleSize: TextUnit = Guga.type.row, timeWidth: Dp = 56.dp) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val (connected, days) = rememberTraktCalendar()
    if (!connected) return
    Column(modifier.fillMaxWidth().testTag("trakt-calendar")) {
        SectionHeader("追更日历", "TRAKT CALENDAR", trailing = "未来两周")
        when {
            days == null -> BasicText("正在加载…", Modifier.padding(vertical = 18.dp), style = Guga.note(Guga.type.caption, colors.faint), maxLines = 1)
            days.isEmpty() -> BasicText("两周内暂无更新", Modifier.padding(vertical = 18.dp), style = Guga.note(Guga.type.caption, colors.dim), maxLines = 3)
            else -> for (day in days) {
                BasicText(day.label, Modifier.padding(top = 18.dp, bottom = 6.dp), style = Guga.song(Guga.type.caption * 1.1f, FontWeight.Bold, if (day.label == "今天") colors.spot else colors.ink), maxLines = 1)
                for (e in day.entries) {
                    val press = rememberPressState()
                    val sid = e.seriesId
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).then(if (sid != null) Modifier.pressGraphics(press).pressable(press, label = e.show, onClick = { g.open(sid) }) else Modifier),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BasicText(e.time, Modifier.width(timeWidth), style = Guga.numeral(Guga.type.caption * 1.1f, colors.dim), maxLines = 1)
                        Column(Modifier.weight(1f)) {
                            BasicText(e.show, style = Guga.song(titleSize, FontWeight.Bold, if (sid != null) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val line = listOfNotNull(e.season?.let { "第 $it 季" }, e.number?.let { "第 $it 集" }, e.title).joinToString(" · ")
                            if (line.isNotEmpty()) BasicText(line, Modifier.padding(top = 2.dp), style = Guga.song(Guga.type.caption, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        BasicText(if (sid != null) "打开" else "未入库", style = Guga.note(Guga.type.caption, if (sid != null) colors.spot else colors.faint), maxLines = 1)
                    }
                    Rule()
                }
            }
        }
    }
}
