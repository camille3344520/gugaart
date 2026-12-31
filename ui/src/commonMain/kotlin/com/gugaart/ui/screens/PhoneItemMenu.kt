package com.gugaart.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.MenuRow
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.data.ItemManage
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.feel
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.launch







object PhoneItemMenu {
    var target: Title? by mutableStateOf(null)
        private set

    fun open(title: Title) {
        if (title.kind == Kind.Person) return
        target = title
    }

    fun close() {
        target = null
    }

    @Composable
    fun Host() {
        val t = target ?: return

        val host = com.gugaart.ui.theme.LocalPhoneHost.current
        androidx.compose.runtime.LaunchedEffect(t) { host.feel(com.gugaart.ui.theme.HapticStyle.Medium) }
        val g = LocalGraph.current
        val chrome = LocalChrome.current
        val colors = Guga.colors
        var stage by remember(t) { mutableStateOf("menu") }
        var status by remember(t) { mutableStateOf<String?>(null) }
        var busy by remember(t) { mutableStateOf(false) }
        val manage = ItemManage.canManage()
        val favId = if (t.kind == Kind.Episode) t.seriesId ?: t.id else t.id
        val fav = chrome.isFavorite(favId, t.favorite && t.kind != Kind.Episode)
        val seen = chrome.isPlayed(t.id, t.played)
        val playable = t.kind == Kind.Movie || t.kind == Kind.Episode

        val secret = com.gugaart.ui.lock.rememberPrivateMenu(t)

        val album = remember(t) { com.gugaart.ui.data.RemoteBrowse.contentClient(g)?.let { com.gugaart.ui.data.Albums.itemOf(it, t) } }
        SheetHost({ if (busy) Unit else if (secret?.asking != null) secret.back() else if (stage == "del" || stage == "album") stage = "menu" else close() }, tag = "phone-item-menu") {
            SlipHeader("选项", "OPTIONS")
            BasicText(
                if (t.kind == Kind.Episode && t.seriesName != null) "${t.seriesName} · ${t.episodeNo?.let { "第 $it 集 " }.orEmpty()}${t.name}" else t.name,
                Modifier.padding(top = 14.dp).testTag("phone-item-menu-title"),
                style = Guga.song(Guga.type.section, FontWeight.Black),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Rule(Modifier.padding(top = 12.dp, bottom = 4.dp))
            if (secret?.asking != null) Column(Modifier.testTag("phone-menu-private-ask")) {
                BasicText(com.gugaart.ui.lock.PrivateCopy.ASK, Modifier.padding(top = 8.dp, bottom = 8.dp), style = Guga.song(Guga.type.row, FontWeight.Black), maxLines = 1)
                MenuRow(com.gugaart.ui.lock.PrivateCopy.HERE, { secret.hide(false, ::close) }, Modifier.testTag("phone-menu-private-here"), icon = GuguIcon.Lock)
                MenuRow(com.gugaart.ui.lock.PrivateCopy.EVERYWHERE, { secret.hide(true, ::close) }, Modifier.testTag("phone-menu-private-all"), icon = GuguIcon.Lock)
                MenuRow("取消", secret::back, icon = GuguIcon.X)
            } else if (stage == "album" && album != null) {
                com.gugaart.ui.screens.albums.AlbumPicker(album, ::close)
            } else if (stage == "menu") {
                if (playable) {
                    MenuRow(if (t.progress > 0f) "续看" else "播放", { close(); g.play(t.id, t.positionSec?.times(1000)) }, Modifier.testTag("phone-menu-play"), icon = GuguIcon.Play)
                    if (t.progress > 0f) MenuRow("从头播放", { close(); g.play(t.id, 0L) }, icon = GuguIcon.RotateCcw)
                }
                if (t.kind == Kind.Series) MenuRow("随机播放", { close(); com.gugaart.ui.data.shuffleSeries(g, t) }, Modifier.testTag("phone-menu-shuffle"), icon = GuguIcon.Shuffle)
                MenuRow(if (t.kind == Kind.Episode) "查看剧集" else "查看详情", { close(); g.open(if (t.kind == Kind.Episode) t.seriesId ?: t.id else t.id) }, icon = GuguIcon.Info)
                MenuRow(if (fav) "取消收藏" else "收藏", { g.toggleFavorite(chrome, favId, fav); close() }, icon = GuguIcon.Heart)
                if (album != null) MenuRow(com.gugaart.ui.screens.albums.AlbumCopy.ADD, { stage = "album" }, Modifier.testTag("phone-menu-album"), icon = GuguIcon.FolderOpen)
                if (t.kind != Kind.BoxSet) MenuRow(if (seen) "标记未看" else "标记已看", { g.togglePlayed(chrome, t.id, seen); close() }, icon = GuguIcon.Check)

                if (playable && t.progress > 0f && !seen && g.canHideFromResume()) MenuRow("从继续观看移除", { g.hideFromResume(chrome, t.id); close() }, Modifier.testTag("phone-menu-hide-resume"), icon = GuguIcon.X)
                if (secret != null) MenuRow(secret.label, { secret.press(::close) }, Modifier.testTag("phone-menu-private"), icon = GuguIcon.Lock)

                if (playable) MenuRow("搜索字幕…", { close(); com.gugaart.ui.subtitle.SubtitleSearchBoard.openForItem(t.id, t.displayName, g) }, Modifier.testTag("phone-menu-subs"), icon = GuguIcon.Captions)

                if (playable) com.gugaart.ui.download.rememberDownloads()?.rowOf(t.id)?.let { r ->
                    val done = r.entry.status == com.gugaart.ui.download.DlStatus.Done
                    MenuRow(if (done) "删除下载…" else "取消下载…", { close(); com.gugaart.ui.download.DownloadSheet.remove(r) }, Modifier.testTag("phone-menu-download"), icon = GuguIcon.Trash, danger = true)
                }
                if (manage) {
                    MenuRow("刷新元数据", {
                        status = "正在请求…"
                        g.scope.launch { status = ItemManage.refresh(g, t.id) }
                    }, Modifier.testTag("phone-menu-refresh"), icon = GuguIcon.RefreshCw)
                    MenuRow("扫描文件", {
                        status = "正在请求…"
                        g.scope.launch { status = ItemManage.scan(g, t.id) }
                    }, Modifier.testTag("phone-menu-scan"), icon = GuguIcon.Radio)
                    MenuRow("删除…", { status = null; stage = "del" }, Modifier.testTag("phone-menu-delete"), icon = GuguIcon.Trash, danger = true)
                }
            } else {
                Column(Modifier.testTag("phone-menu-del-confirm")) {
                    BasicText("确定删除？", Modifier.padding(top = 8.dp), style = Guga.song(Guga.type.row, FontWeight.Black, colors.seal), maxLines = 1)
                    BasicText("将从服务器删除媒体文件，且无法恢复", Modifier.padding(top = 6.dp, bottom = 8.dp), style = Guga.song(Guga.type.lead * 0.94f, color = colors.dim), maxLines = 2)
                    MenuRow("取消", { if (!busy) stage = "menu" }, Modifier.testTag("phone-menu-del-cancel"), icon = GuguIcon.X)
                    MenuRow(if (busy) "正在删除…" else "删除文件", {
                        if (!busy) {
                            busy = true
                            status = null
                            g.scope.launch {
                                val err = ItemManage.delete(g, t)
                                busy = false
                                if (err == null) close() else status = err
                            }
                        }
                    }, Modifier.testTag("phone-menu-del-confirm-row"), icon = GuguIcon.Trash, danger = true)
                }
            }
            status?.let { BasicText(it, Modifier.padding(top = 10.dp).testTag("phone-menu-status"), style = Guga.note(Guga.type.caption, colors.ink), maxLines = 3) }
        }
    }
}
