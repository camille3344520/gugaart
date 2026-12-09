package com.gugaart.ui.screens.me

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.platform.localUtcOffsetMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * 观影统计（2026-12-08，CapyPlayer 借鉴清单第 6 项）：看完的片子一共多少小时、几部电影、几集剧，近 [CALENDAR_WEEKS] 周每天看完几部 / 集。
 * 数据就是称号用的那份「看完的记录」（[loadWatchFacts]，只读，Emby 记的已看 + 最后播放时间 + 片长）：不另外记，也不往外发。
 * 时长 = 看完的片长加起来（没看完的、重看的不算）；日历按最后一次播放的那天记。全是纯函数，有单测。
 */

/** 日历排几周。 */
const val CALENDAR_WEEKS = 16

data class WatchStats(
    val hours: Int,
    val films: Int,
    val episodes: Int,
    /** 日历：[CALENDAR_WEEKS] 列（旧 → 新），每列周一到周日 7 格，每格那天看完几部 / 集；今天以后 = null。 */
    val weeks: List<List<Int?>>,
    /** 日历那几周里看完的部 / 集数。 */
    val recent: Int,
)

/** [today] = 本地的第几天（1970-01-01 起，[WatchFacts.localDay]）。 */
fun watchStats(f: WatchFacts, today: Long, weeks: Int = CALENDAR_WEEKS): WatchStats {
    val perDay = f.records.mapNotNull { r -> r.lastPlayedMs?.let { f.localDay(it) } }.groupingBy { it }.eachCount()
    val grid = calendarWeeks(perDay, today, weeks)
    return WatchStats(
        hours = f.records.sumOf { it.runtimeMin ?: 0 } / 60,
        films = f.records.count { it.movie },
        episodes = f.records.count { !it.movie },
        weeks = grid,
        recent = grid.sumOf { w -> w.sumOf { it ?: 0 } },
    )
}

/** 近 [weeks] 周（含这一周）的格子：周一开头；1970-01-01 是周四，所以周一 = (day + 3) mod 7 == 0。 */
fun calendarWeeks(perDay: Map<Long, Int>, today: Long, weeks: Int): List<List<Int?>> {
    val monday = today - (today + 3).mod(7L)
    val first = monday - (weeks - 1) * 7L
    return List(weeks) { w -> List(7) { d -> (first + w * 7L + d).let { day -> if (day > today) null else perDay[day] ?: 0 } } }
}

/** 「我的」三端用的那份统计：先用根上数过的那份（[RankBoard.facts]），没有就自己取一次（只读）。 */
@Composable
fun rememberWatchStats(): WatchStats? {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val s = session ?: return null
    val account = RankStore.accountOf(s.serverId, s.userId)
    LaunchedEffect(account) {
        if (RankBoard.factsFor == account) return@LaunchedEffect
        try {
            val facts = withContext(Dispatchers.Default) { loadWatchFacts(s.client, ::localUtcOffsetMs) }
            RankBoard.keepFacts(account, facts)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // 取不到就不出这一块
        }
    }
    val facts = RankBoard.facts?.takeIf { RankBoard.factsFor == account }
    return remember(facts) { facts?.let { watchStats(it, it.localDay(com.gugugaga.core.currentTimeMillis())) } }
}

/** 三个数：小时 / 电影 / 剧集。 */
@Composable
fun WatchNumbers(st: WatchStats, number: TextUnit, label: TextUnit, gap: Dp, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Row(modifier.testTag("me-watch-numbers"), horizontalArrangement = Arrangement.spacedBy(gap)) {
        for ((n, word) in listOf(st.hours to "小时", st.films to "电影", st.episodes to "剧集")) {
            Column {
                BasicText(n.toString(), style = Guga.numeral(number), maxLines = 1)
                BasicText(word, style = Guga.song(label, color = colors.dim), maxLines = 1)
            }
        }
    }
}

/** 观影日历：一格一天，看完得越多朱红越深；没看 = 一格底线色；今天以后不画。 */
@Composable
fun WatchCalendar(st: WatchStats, cell: Dp, gap: Dp, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val cols = st.weeks.size
    Canvas(modifier.size(cell * cols + gap * (cols - 1), cell * 7 + gap * 6).testTag("me-watch-calendar")) {
        val c = cell.toPx()
        val step = c + gap.toPx()
        st.weeks.forEachIndexed { w, days ->
            days.forEachIndexed { d, n ->
                if (n == null) return@forEachIndexed
                val color = when {
                    n <= 0 -> colors.line
                    n == 1 -> colors.spot.copy(alpha = 0.45f)
                    n == 2 -> colors.spot.copy(alpha = 0.7f)
                    else -> colors.spot
                }
                drawRect(color, Offset(w * step, d * step), Size(c, c))
            }
        }
    }
}

/** 日历下面那一行小字。 */
fun calendarCaption(st: WatchStats): String = "近 $CALENDAR_WEEKS 周看完 ${st.recent} 部 / 集"
