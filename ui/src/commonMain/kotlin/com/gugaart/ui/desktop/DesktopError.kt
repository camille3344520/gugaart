package com.gugaart.ui.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.data.ErrorKind
import com.gugaart.ui.data.errorKindOf
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon


object DeskErrorSpec {

    const val H1 = 8f
    const val H1_LINE = 9.6f

    const val LEAD = 1.8f
    const val LEAD_LINE = 3.4f
    const val LEAD_MAX = 60f

    const val POSE = 22f

    val BOTTOM = 64.dp
}


internal class DeskErrorCopy(val kicker: String, val line1: String, val line2: String, val lead: String, val pose: String, val log: String)


internal class DeskNoticeAction(val label: String, val icon: GuguIcon? = null, val onClick: () -> Unit)


internal fun deskErrorCopy(kind: ErrorKind, server: String?): DeskErrorCopy {
    val name = server?.takeIf { it.isNotBlank() }?.let { "「$it」" } ?: "服务器"
    return when (kind) {
        ErrorKind.Offline -> DeskErrorCopy(
            "OFFLINE · 网络断开", "无法连接", "网络",

            "无法连接${name}，请检查网络或服务器地址",
            "拔掉的电源插头", "未收到服务器响应",
        )

        ErrorKind.Server -> DeskErrorCopy(
            "SERVER · 服务器无响应", "无法连接", server?.trim()?.takeIf { it.isNotEmpty() }?.let { "「$it」" } ?: "服务器",
            "服务器可能正在休眠、负载较高，或网络较慢",
            "摊手", "请求超时 / 服务器错误",
        )
        ErrorKind.Auth -> DeskErrorCopy(
            "SESSION · 登录已失效", "登录", "已失效",
            "收藏和进度仍保存在服务器上",
            "捧白纸", "401 Unauthorized · 令牌已失效",
        )
        ErrorKind.Private -> DeskErrorCopy(
            "PRIVATE · 私密内容", "私密设置", "无法读取",
            com.gugaart.ui.lock.PrivateSettingsCopy.RESET_NOTE,
            "捧白纸", "附加功能数据无法读取",
        )
    }
}





@Composable
internal fun DeskNotice(kind: ErrorKind, copy: DeskErrorCopy, actions: List<DeskNoticeAction>, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val prefs = LocalGugaPrefs.current
    Row(modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).testTag("desktop-error-${kind.name.lowercase()}"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(7f)) {
            DeskKick(copy.kicker)
            BasicText(
                "${copy.line1}\n${copy.line2}",
                Modifier.padding(top = Guga.rem(1.6f)).testTag("desktop-error-h1"),
                style = Guga.song(rsp(DeskErrorSpec.H1), FontWeight.Black, letterSpacing = 0.08.em, lineHeight = rsp(DeskErrorSpec.H1_LINE)),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                copy.lead,
                Modifier.padding(top = Guga.rem(2.4f)).widthIn(max = Guga.rem(DeskErrorSpec.LEAD_MAX)),
                style = Guga.song(rsp(DeskErrorSpec.LEAD), color = colors.dim, lineHeight = rsp(DeskErrorSpec.LEAD_LINE)),
            )
            Row(Modifier.padding(top = Guga.rem(3.2f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.8f))) {
                for ((i, a) in actions.withIndex()) {
                    if (i == 0) DeskButton(a.label, a.onClick, Modifier.testTag("desktop-error-primary"), icon = a.icon) else DeskLink(a.label, a.onClick)
                }
            }

            BasicText(
                copy.log,
                Modifier
                    .padding(top = Guga.rem(2.8f))
                    .fillMaxWidth()
                    .drawBehind { drawLine(colors.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
                    .padding(top = Guga.rem(1.6f)),
                style = Guga.note(rsp(1.3f), colors.faint),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(Guga.dimens.gutter * 2))
        Box(Modifier.weight(5f)) {
            if (prefs.showMascot) {
                Column(
                    Modifier
                        .drawBehind { drawLine(colors.line, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) }
                        .padding(start = Guga.dimens.gutter * 2, top = Guga.rem(1f), bottom = Guga.rem(1f))
                        .testTag("desktop-error-mascot"),
                ) {

                    MascotPoseNamed(copy.pose, Guga.rem(DeskErrorSpec.POSE))

                    if (kind == ErrorKind.Server && prefs.mascotSpeaks) {
                        com.gugaart.ui.mascot.MascotLines.pick("server", hour = com.gugaart.ui.mascot.LocalHour.current, seed = 0)?.let {
                            BasicText(it, Modifier.padding(top = Guga.rem(1.6f)).testTag("desktop-error-line"), style = Guga.song(rsp(1.6f), color = colors.dim).copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic))
                        }
                    }
                }
            }
        }
    }
}








@Composable
fun DesktopErrorPage(message: String, onRetry: () -> Unit) {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val kind = errorKindOf(message)
    val copy = deskErrorCopy(kind, session?.serverName)
    val reset = com.gugaart.ui.lock.rememberPrivateReset()
    val actions = if (kind == ErrorKind.Private) {
        listOf(DeskNoticeAction(reset.label, GuguIcon.Lock, reset.run))
    } else if (kind == ErrorKind.Auth) {
        listOf(
            DeskNoticeAction("重新登录", GuguIcon.User) { g.nav.navigate(Route.Login(switch = true, server = session?.serverUrl, user = session?.userName)) },
            DeskNoticeAction("切换账号") { g.nav.navigate(Route.Servers) },
            DeskNoticeAction("重试", onClick = onRetry),
        )
    } else {
        listOf(DeskNoticeAction("重试", GuguIcon.RotateCcw, onRetry), DeskNoticeAction("切换服务器") { g.nav.navigate(Route.Servers) })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val body = (maxHeight - Guga.rem(DesktopSpec.CONTENT_TOP) - DeskErrorSpec.BOTTOM).coerceAtLeast(0.dp)
        DesktopPage(bottom = DeskErrorSpec.BOTTOM) { DeskNotice(kind, copy, actions, Modifier.heightIn(min = body)) }
    }
}
