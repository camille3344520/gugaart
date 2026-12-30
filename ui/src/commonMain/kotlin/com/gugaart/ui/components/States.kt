package com.gugaart.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.data.ErrorKind
import com.gugaart.ui.data.errorKindOf
import com.gugaart.ui.data.unreachableTitle
import com.gugaart.ui.mascot.LineFacts
import com.gugaart.ui.servers.currentServerTitle
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.theme.Guga






@Composable
fun StateView(
    tag: String,
    pose: String,
    title: String,
    line: String?,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    second: String? = null,
    onSecond: (() -> Unit)? = null,
    plain: Boolean = false,
) {
    val colors = Guga.colors
    val type = Guga.type
    val speaks = plain || LocalGugaPrefs.current.mascotSpeaks
    Column(modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin, vertical = 36.dp).testTag(tag), horizontalAlignment = Alignment.CenterHorizontally) {
        MascotPoseNamed(pose, 112.dp)
        BasicText(title, Modifier.padding(top = 20.dp), style = Guga.song(type.section, FontWeight.Black).copy(textAlign = TextAlign.Center))
        if (line != null && speaks) {
            BasicText(line, Modifier.padding(top = 10.dp), style = Guga.song(type.lead * 0.96f, color = colors.dim, lineHeight = type.leadLine * 0.9f).copy(textAlign = TextAlign.Center, fontStyle = if (plain) FontStyle.Normal else FontStyle.Italic))
        }
        if (action != null && onAction != null) {
            PrimaryButton(action, onAction, Modifier.padding(top = 24.dp), icon = null)
        }
        if (second != null && onSecond != null) TextLink(second, onSecond, Modifier.padding(top = 12.dp).testTag("$tag-second"))
    }
}


@Composable
fun LoadingView(modifier: Modifier = Modifier, seed: Int = 0) {
    StateView("state-loading", "摆稿纸", "正在加载", MascotLines.pick("wall.loading", hour = LocalHour.current, seed = seed), modifier)
}


@Composable
fun SearchNoneView(query: String, onClear: () -> Unit, modifier: Modifier = Modifier) {
    StateView("state-search-none", "摊手", "未找到「$query」", MascotLines.pick("search.none", hour = LocalHour.current, seed = query.hashCode()), modifier, "清空", onClear)
}


@Composable
fun SearchIdleView(modifier: Modifier = Modifier, seed: Int = 0) {
    StateView("state-search-idle", "举笔", "搜索影片", MascotLines.pick("search.idle", hour = LocalHour.current, seed = seed), modifier)
}


@Composable
fun FilterNoneView(conditions: Int, onClear: () -> Unit, modifier: Modifier = Modifier) {
    StateView("state-filter-none", "摊手", "无匹配结果", MascotLines.pick("wall.none", hour = LocalHour.current, seed = conditions), modifier, "清除 $conditions 个筛选条件", onClear)
}


@Composable
fun EmptyLibraryView(modifier: Modifier = Modifier) {
    StateView("state-empty-library", "捧白纸", "暂无内容", "请先在服务器中添加影片", modifier)
}


@Composable
fun ErrorView(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    if (errorKindOf(message) == ErrorKind.Private) {

        val reset = com.gugaart.ui.lock.rememberPrivateReset()
        return StateView("state-private-unreadable", "捧白纸", message, com.gugaart.ui.lock.PrivateSettingsCopy.RESET_NOTE, modifier, reset.label, reset.run, plain = true)
    }
    val copy = errorCopy(message)
    StateView("state-error", copy.pose, copy.title, copy.line, modifier, "重试", onRetry)
}


internal class ErrorCopy(val pose: String, val title: String, val line: String?)

@Composable
internal fun errorCopy(message: String): ErrorCopy {
    val offline = message.contains("网络")

    val expired = message.contains("登录已失效")

    val server = errorKindOf(message) == ErrorKind.Server
    val serverName = if (server) currentServerTitle() else null
    return ErrorCopy(
        if (offline) "拔掉的电源插头" else if (expired) "捧白纸" else "摊手",
        if (server) unreachableTitle(serverName) else message,
        when {
            offline -> MascotLines.pick("offline", hour = LocalHour.current, seed = 0)
            server -> MascotLines.pick("server", hour = LocalHour.current, seed = 0)
            else -> null
        },
    )
}







@Composable
fun OfflineBar(modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null, cachedList: Boolean = true, busy: Boolean = false) {
    val colors = Guga.colors
    Row(modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).padding(bottom = 10.dp).testTag("offline-bar"), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("离线", Modifier.background(colors.seal).padding(horizontal = 6.dp, vertical = 2.dp), style = Guga.song(Guga.type.kicker, FontWeight.Black, colors.ink, letterSpacing = 0.2.em), maxLines = 1)
        if (cachedList) BasicText("无法连接服务器，显示缓存内容", Modifier.weight(1f), style = Guga.song(Guga.type.caption, color = colors.dim), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        else Spacer(Modifier.weight(1f))
        if (onRetry != null) TextLink(if (busy) "正在重试…" else "重试", onRetry)
    }
}


@Composable
fun EndOfPage(modifier: Modifier = Modifier, seed: Int = 0) {
    val colors = Guga.colors
    Column(modifier.fillMaxWidth().padding(top = 28.dp).testTag("end-of-page"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(40.dp).height(1.dp).background(colors.line))
        MascotPoseNamed("打盹", 96.dp, Modifier.padding(top = 22.dp))
        if (LocalGugaPrefs.current.mascotSpeaks) {
            MascotLines.pick("home.end", LineFacts(), LocalHour.current, seed)?.let {
                BasicText(it, Modifier.padding(top = 10.dp), style = Guga.song(Guga.type.caption, color = colors.dim).copy(fontStyle = FontStyle.Italic))
            }
        }
    }
}
