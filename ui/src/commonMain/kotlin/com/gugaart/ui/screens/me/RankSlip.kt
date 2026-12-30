package com.gugaart.ui.screens.me

import com.gugaart.ui.update.updater
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.components.progressLine
import com.gugaart.ui.screens.update.LocalUpdateStateOverride
import com.gugaart.ui.screens.update.extraView
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.gugugaga.app.platform.localUtcOffsetMs


object RankSpec {

    const val CHECK_DELAY_MS = 4_000L
}


fun levelNo(level: Int): String = level.toString().padStart(2, '0')


fun rankHead(news: RankNews): Pair<String, String> = when {
    news.browse -> "称号" to "当前称号"
    news.first -> "称号" to "获得观影称号"
    else -> "升级" to "升至第 ${news.level} 级"
}






internal suspend fun rankFacts(load: suspend () -> WatchFacts): Pair<WatchFacts, List<String>> = withContext(Dispatchers.Default) {
    val facts = load()
    facts to Specials.unlocked(facts)
}








@Composable
fun RankHost(live: Boolean, tv: Boolean) {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val s = session ?: return
    if (live) {

        LaunchedEffect(s.serverId, s.userId) {
            val account = RankStore.accountOf(s.serverId, s.userId)
            RankBoard.count = RankStore(g.deps.local).lastCount(account)

            RankBoard.restoreDot(RankStore(g.deps.local), account)
            RankBoard.owned = SpecialStore(g.deps.local).announced(account).orEmpty()

            if (RankBoard.featuredFor != account) {
                val recentStore = RecentTitleStore(g.deps.local)
                var recent = recentStore.recent(account)
                if (recent == null) {

                    val level = RankStore(g.deps.local).announced(account) ?: 0
                    if (level > 0 || RankBoard.owned.isNotEmpty()) recent = seedRecent(level, RankBoard.owned).also { recentStore.set(account, it) }
                }
                RankBoard.featured = recent?.let { pickChipTitle(it, kotlin.random.Random.Default) }
                RankBoard.featuredFor = account
            }
        }

        LaunchedEffect(s.serverId, s.userId, com.gugaart.ui.data.Privacy.stamp()) {
            delay(RankSpec.CHECK_DELAY_MS)
            val (facts, unlocked) = try {
                rankFacts { loadWatchFacts(s.client, ::localUtcOffsetMs) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@LaunchedEffect
            }
            val store = RankStore(g.deps.local)
            val account = RankStore.accountOf(s.serverId, s.userId)
            RankBoard.keepFacts(account, facts)
            val before = store.announced(account)
            val total = facts.total
            val level = Ranks.levelOf(total)
            val news = rankNews(before, level)
            store.mark(account, level)

            RankBoard.counted(total, store.lastCount(account))
            store.setLastCount(account, total)

            when (rankAnnounce(firstCheck = before == null, hasNews = news != null)) {
                RankAnnounce.Slip -> RankBoard.open(RankNews(news!!, total))
                RankAnnounce.Dot -> RankBoard.showDot(store, account)
                RankAnnounce.None -> Unit
            }

            val specials = SpecialStore(g.deps.local)
            val fresh = specialNews(specials.announced(account), unlocked)
            specials.mark(account, unlocked)
            RankBoard.owned = specials.announced(account).orEmpty()
            when (rankAnnounce(firstCheck = fresh?.first == true, hasNews = fresh != null)) {
                RankAnnounce.Slip -> RankBoard.special = fresh!!.copy(owned = RankBoard.owned.size)
                RankAnnounce.Dot -> RankBoard.showDot(store, account)
                RankAnnounce.None -> Unit
            }

            val ranksGained = if (news != null) ((before ?: (level - 1)).coerceAtLeast(0) + 1..level).map(::rankKey) else emptyList()
            val specialsGained = fresh?.ids.orEmpty().map(::specialKey)
            val gained = if (before == null) specialsGained + ranksGained else ranksGained + specialsGained
            if (gained.isNotEmpty()) {
                RankBoard.featured = RecentTitleStore(g.deps.local).push(account, gained).firstOrNull()
                RankBoard.featuredFor = account
            }
        }
    }
    val news = RankBoard.news
    val special = RankBoard.special
    if (news == null && special == null) return

    val override = LocalUpdateStateOverride.current
    val update by g.updater.state.collectAsState()
    val dismissed by g.updater.dismissedVersion.collectAsState()
    if (extraView(override ?: update, com.gugaart.ui.screens.update.UpdateConsent.dismissedFor(dismissed), com.gugaart.ui.screens.update.UpdateConsent.ignored) != null) return

    when {
        news != null -> if (tv) com.gugaart.ui.tv.system.TvRankSlip(news) else RankSlip(news)
        special != null -> if (tv) com.gugaart.ui.tv.system.TvSpecialSlip(special) else SpecialSlip(special)
    }
}





@Composable
fun RankSlip(news: RankNews, onClose: () -> Unit = RankBoard::close) {
    val colors = Guga.colors
    val type = Guga.type
    val rank = Ranks.of(news.level)
    val (badge, head) = rankHead(news)
    SheetHost(onClose, tag = "rank-slip") {
        SlipHeader(badge, "RANK · 观影称号", "No. ${levelNo(news.level)} / ${Ranks.MAX}")
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(head, style = Guga.song(type.caption, FontWeight.Bold, colors.spot), maxLines = 1)
                BasicText(rank?.title ?: "暂无称号", Modifier.padding(top = 6.dp).testTag("rank-title"), style = Guga.song(34.sp, FontWeight.Black, lineHeight = 42.sp), maxLines = 1)
                BasicText(rank?.line ?: "看完 1 部影片后获得「${Ranks.ALL.first().title}」", Modifier.padding(top = 8.dp), style = Guga.song(type.caption, color = colors.dim, lineHeight = 20.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            RankBadge(news.level, 104.dp, Modifier.padding(start = 10.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Bottom) {
            BasicText("已看 ${news.count} 部", style = Guga.song(type.row, FontWeight.Bold), maxLines = 1)
            Spacer(Modifier.weight(1f))
            BasicText(Ranks.nextLine(news.count), Modifier.padding(start = 12.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(2.dp).progressLine(Ranks.progress(news.count), colors.spot, track = colors.line, outside = false).testTag("rank-progress"))
        RankLadder(news.level, Modifier.padding(top = 18.dp))
        BasicText(Ranks.RULE, Modifier.padding(top = 12.dp), style = Guga.song(type.fine, color = colors.faint), maxLines = 2)
        PrimaryButton(if (news.browse) "关闭" else "确定", onClose, Modifier.padding(top = 16.dp).testTag("rank-ok"), icon = null)
    }
}


@Composable
fun RankLadder(level: Int, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Column(modifier.fillMaxWidth().testTag("rank-ladder"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in Ranks.ALL.chunked(5)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in row) {
                    val reached = r.level <= level
                    val current = r.level == level
                    val ink = when {
                        current -> colors.ink
                        reached -> colors.ink
                        else -> colors.faint
                    }
                    Column(
                        Modifier.weight(1f)
                            .then(if (current) Modifier.background(colors.seal.copy(alpha = 0.22f)).border(1.5.dp, colors.seal) else Modifier.border(1.dp, if (reached) colors.ink.copy(alpha = 0.55f) else colors.line))
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RankBadge(r.level, 38.dp, locked = !reached)
                        BasicText(r.title, Modifier.padding(top = 3.dp), style = Guga.song(12.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText("${r.at} 部", Modifier.padding(top = 2.dp), style = Guga.song(10.sp, color = if (current) colors.ink.copy(alpha = 0.8f) else colors.faint), maxLines = 1)
                    }
                }
            }
        }
    }
}
