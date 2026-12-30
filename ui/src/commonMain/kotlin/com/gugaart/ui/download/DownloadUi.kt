package com.gugaart.ui.download

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ConfirmSheet
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Season
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.session.AppSession
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch









class DownloadUi(val session: AppSession, val allowed: Boolean, val rows: List<DownloadRow>) {

    fun rowOf(itemId: String): DownloadRow? =
        rows.firstOrNull { it.entry.itemId == itemId && it.entry.serverId == session.serverId && it.entry.userId == session.userId }


    val mine: List<DownloadRow> get() = rows.filter { it.entry.serverId == session.serverId && it.entry.userId == session.userId }
}


object DownloadPermission {
    private val byKey = mutableStateMapOf<String, Boolean>()


    fun set(serverId: String, userId: String, allowed: Boolean) {
        byKey["$serverId/$userId"] = allowed
    }

    @Composable
    fun allowed(s: AppSession): Boolean {
        val key = "${s.serverId}/${s.userId}"
        LaunchedEffect(key) {
            if (byKey.containsKey(key)) return@LaunchedEffect
            try {
                byKey[key] = s.client.getCurrentUser().policy?.enableContentDownloading == true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
        return byKey[key] == true
    }
}


@Composable
fun rememberDownloads(): DownloadUi? {
    if (!Downloads.available || Guga.uiMode != UiMode.Phone) return null
    val g = LocalGraph.current
    val s by g.session.session.collectAsState()
    val session = s ?: return null
    val rows by Downloads.rows.collectAsState()
    return DownloadUi(session, DownloadPermission.allowed(session), rows)
}


object DownloadSheet {
    sealed interface Ask {

        data class Remove(val row: DownloadRow) : Ask


        data class Season(val session: AppSession, val seasonNo: Int?, val titles: List<Title>) : Ask
    }

    var ask: Ask? by mutableStateOf(null)

    fun remove(row: DownloadRow) {
        ask = Ask.Remove(row)
    }

    @Composable
    fun Host() {
        when (val a = ask) {
            null -> Unit
            is Ask.Remove -> {
                val done = a.row.entry.status == DlStatus.Done
                ConfirmSheet(

                    title = (if (done) "删除" else "取消") + (if (a.row.entry.private) "这一项${PRIVATE_NAME}" else "「${a.row.entry.fullName}」") + "的下载？",
                    confirm = if (done) "删除下载" else "取消下载",
                    onConfirm = {
                        Downloads.delete(a.row.key)
                        ask = null
                    },
                    onDismiss = { ask = null },
                    danger = true,
                    cancel = if (done) "取消" else "继续下载",
                )
            }
            is Ask.Season -> ConfirmSheet(
                title = seasonDownloadTitle(a.seasonNo, a.titles.size),
                confirm = "下载",
                onConfirm = {
                    Downloads.enqueue(a.session, a.titles)
                    ask = null
                },
                onDismiss = { ask = null },
            )
        }
    }
}


private fun onTap(ui: DownloadUi, row: DownloadRow?, title: Title, mediaSourceId: String?) {
    when {
        row == null -> Downloads.enqueue(ui.session, listOf(title), mediaSourceId)
        row.entry.status == DlStatus.Failed -> Downloads.retry(row.key)
    }
}





@Composable
fun DownloadLink(title: Title, mediaSourceId: String?, modifier: Modifier = Modifier) {
    val ui = rememberDownloads() ?: return
    val row = ui.rowOf(title.id)
    if (row == null && !ui.allowed) return
    if (title.kind != Kind.Movie && title.kind != Kind.Episode) return
    TextLink(
        downloadLabel(row),
        { onTap(ui, row, title, mediaSourceId) },
        modifier.testTag("download-link"),
        icon = GuguIcon.Download,
        onLongClick = row?.let { r -> { DownloadSheet.remove(r) } },
    )
}

private val CELL = 40.dp


@Composable
fun EpisodeDownloadCell(episode: Title) {
    val ui = rememberDownloads() ?: return
    val row = ui.rowOf(episode.id)
    if (row == null && !ui.allowed) return
    if (episode.unaired) {
        Spacer(Modifier.width(CELL))
        return
    }
    val colors = Guga.colors
    val press = rememberPressState()
    val label = downloadLabel(row)
    Box(
        Modifier.widthIn(min = CELL).height(48.dp)
            .pressable(press, label = "第 ${episode.episodeNo ?: ""} 集 $label", onLongClick = row?.let { r -> { DownloadSheet.remove(r) } }) { onTap(ui, row, episode, null) }
            .testTag(if (row == null) "episode-download" else "episode-download-${row.entry.status.id}"),
        contentAlignment = Alignment.Center,
    ) {
        if (row == null) {
            Icon(GuguIcon.Download, colors.dim, 15.dp)
        } else {
            val done = row.entry.status == DlStatus.Done
            BasicText(label, style = Guga.song(Guga.type.fine, if (done) FontWeight.Bold else FontWeight.Normal, if (done) colors.ink else colors.dim), maxLines = 1)
        }
    }
}





@Composable
fun SeasonDownloadLink(seriesId: String, season: Season?, modifier: Modifier = Modifier) {
    val ui = rememberDownloads() ?: return
    if (!ui.allowed) return
    val scope = rememberCoroutineScope()
    var busy by androidx.compose.runtime.remember(seriesId, season?.id) { mutableStateOf(false) }
    val have = ui.mine.count { it.entry.seriesId == seriesId && it.entry.seasonNo == season?.number }
    val total = season?.episodes ?: 0
    val missing = (total - have).coerceAtLeast(0)
    TextLink(
        if (busy) "正在加载分集…" else seasonDownloadLink(missing, total),
        {
            if (busy || (total > 0 && missing == 0)) return@TextLink
            busy = true
            scope.launch {
                try {
                    val items = ui.session.client.getEpisodes(seriesId, seasonId = season?.id, isMissing = false, limit = 2000).items
                    val titles = items.map { ui.session.client.titleOf(it) }.filter { !it.unaired && ui.rowOf(it.id)?.entry?.status != DlStatus.Done }
                    if (titles.isNotEmpty()) DownloadSheet.ask = DownloadSheet.Ask.Season(ui.session, season?.number, titles)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {

                } finally {
                    busy = false
                }
            }
        },
        modifier.testTag("season-download"),
        icon = GuguIcon.Download,
    )
}
