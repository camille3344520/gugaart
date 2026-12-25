package com.gugugaga.app.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.gugugaga.app.platform.AppLog
import com.gugugaga.app.settings.updateAutoDownload
import com.gugugaga.app.update.ReleaseInfo
import com.gugugaga.app.update.UpdateState
import com.gugugaga.app.update.releaseNotesText
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassSurface
import com.gugugaga.ds.components.ProgressBar
import com.gugugaga.ds.components.SettingsRow
import com.gugugaga.ds.components.SettingsTrailing
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt














@Composable
@OptIn(ExperimentalLayoutApi::class)
fun UpdateBanner(modifier: Modifier = Modifier, compact: Boolean = false) {
    val g = LocalGraph.current
    val st by g.update.state.collectAsState()
    val hidden by g.update.dismissedVersion.collectAsState()
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    var notes by remember { mutableStateOf(false) }
    var permissionHint by remember { mutableStateOf(false) }


    val offer = st.offer()?.takeIf { !it.second && it.first.versionCode != hidden } ?: return
    val release = offer.first
    GlassSurface(modifier.fillMaxWidth().testTag("update-banner").focusGroup(), material = MaterialName.Panel, radius = d.radiusLg) {
        Column(Modifier.padding(horizontal = if (compact) d.space3 else d.space4, vertical = if (compact) d.space2 else d.space3), verticalArrangement = Arrangement.spacedBy(if (compact) d.space2 else d.space3)) {
            if (compact) {


                Row(horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (st is UpdateState.Failed) GuguIcon.TriangleAlert else GuguIcon.RefreshCw,
                        if (st is UpdateState.Failed) c.warning else c.text,
                        d.r(1.15f),
                    )
                    Text("新版本 ${release.version}", weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.testTag("update-title"))
                    Text(
                        if (permissionHint) "请在系统设置里允许「咕咕嘎嘎」安装未知应用。" else st.statusLine(),
                        style = GuguTheme.type.caption,
                        color = if (st is UpdateState.Failed) c.warning else c.onGlassDim,


                        maxLines = 3,
                        modifier = Modifier.weight(1f).testTag("update-status"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.CenterVertically) {
                        BannerButtons(g, st, notes = { notes = true }, permission = { permissionHint = !g.update.requestInstallPermission() })
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (st is UpdateState.Failed) GuguIcon.TriangleAlert else GuguIcon.RefreshCw,
                        if (st is UpdateState.Failed) c.warning else c.text,
                        d.r(1.35f),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.space1)) {
                        Text("新版本 ${release.version}", weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.testTag("update-title"))
                        Text(
                            st.statusLine(),
                            style = GuguTheme.type.caption,
                            color = if (st is UpdateState.Failed) c.warning else c.onGlassDim,
                            maxLines = 3,
                            modifier = Modifier.testTag("update-status"),
                        )
                        if (permissionHint) {

                            Text(
                                "请在系统设置里允许「咕咕嘎嘎」安装未知应用，然后回到这里。",
                                style = GuguTheme.type.caption, color = c.textDim, maxLines = 3, modifier = Modifier.testTag("update-permission-hint"),
                            )
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                    BannerButtons(g, st, notes = { notes = true }, permission = { permissionHint = !g.update.requestInstallPermission() })
                }
            }
            val s = st
            if (s is UpdateState.Downloading) {
                ProgressBar(
                    if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f,
                    Modifier.fillMaxWidth().testTag("update-progress"),
                    thin = compact,
                )
            }
        }
    }
    Dialog(
        open = notes, onDismiss = { notes = false }, title = "新版本 ${release.version}", description = "更新说明（来自更新清单，签名已验证）。",
        footer = { GlassButton("知道了", { notes = false }, variant = ButtonVariant.Secondary, modifier = Modifier.testTag("update-notes-close")) },
    ) {
        Text(releaseNotesText(release.notes), style = GuguTheme.type.body, color = c.textDim, modifier = Modifier.testTag("update-notes-text"))
    }
}


@Composable
private fun BannerButtons(g: com.gugugaga.app.AppGraph, st: UpdateState, notes: () -> Unit, permission: () -> Unit) {
    when (st) {
        is UpdateState.Available -> {
            GlassButton("查看更新说明", notes, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("update-notes"))
            GlassButton("稍后", { g.update.dismiss() }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("update-later"))
            GlassButton("更新", { g.update.downloadAndInstall() }, variant = ButtonVariant.Prominent, size = ButtonSize.Sm, icon = GuguIcon.RefreshCw, modifier = Modifier.testTag("update-install"))
        }

        is UpdateState.Downloading -> {
            GlassButton("稍后", { g.update.dismiss() }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("update-later"))
        }

        is UpdateState.Downloaded -> {
            GlassButton("查看更新说明", notes, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("update-notes"))
            GlassButton("稍后", { g.update.dismiss() }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("update-later"))
            GlassButton("安装", { g.update.installDownloaded() }, variant = ButtonVariant.Prominent, size = ButtonSize.Sm, icon = GuguIcon.CircleCheck, modifier = Modifier.testTag("update-install-now"))
        }
        is UpdateState.NeedsPermission -> {
            GlassButton("去设置", permission, variant = ButtonVariant.Prominent, size = ButtonSize.Sm, icon = GuguIcon.Settings, modifier = Modifier.testTag("update-permission"))
            GlassButton("稍后", { g.update.dismiss() }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("update-later"))
        }
        is UpdateState.Failed -> {
            GlassButton("重试", { g.update.downloadAndInstall() }, variant = ButtonVariant.Prominent, size = ButtonSize.Sm, icon = GuguIcon.RefreshCw, modifier = Modifier.testTag("update-retry"))
            GlassButton("稍后", { g.update.dismiss() }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, modifier = Modifier.testTag("update-later"))
        }
        else -> Unit
    }
}


@Composable
fun ForcedUpdateDialog() {
    val g = LocalGraph.current
    val st by g.update.state.collectAsState()
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    var permissionHint by remember { mutableStateOf(false) }
    val offer = st.offer()?.takeIf { it.second } ?: return
    val release = offer.first
    Dialog(
        open = true,

        onDismiss = {},


        dismissible = false,
        title = "需要更新到 ${release.version}",
        description = "这个版本已不再支持，更新后继续使用。",
        narrow = true,
        footer = {
            when (st) {
                is UpdateState.Available -> GlassButton("更新", { g.update.downloadAndInstall() }, variant = ButtonVariant.Prominent, icon = GuguIcon.RefreshCw, modifier = Modifier.testTag("forced-update-install"))

                is UpdateState.Downloaded -> GlassButton("安装", { g.update.installDownloaded() }, variant = ButtonVariant.Prominent, icon = GuguIcon.CircleCheck, modifier = Modifier.testTag("forced-update-install-now"))
                is UpdateState.NeedsPermission -> GlassButton("去设置", { permissionHint = !g.update.requestInstallPermission() }, variant = ButtonVariant.Prominent, icon = GuguIcon.Settings, modifier = Modifier.testTag("forced-update-permission"))

                is UpdateState.Failed -> GlassButton("重试", { g.update.downloadAndInstall() }, variant = ButtonVariant.Prominent, icon = GuguIcon.RefreshCw, modifier = Modifier.testTag("forced-update-retry"))
                else -> GlassButton("正在下载…", {}, variant = ButtonVariant.Secondary, enabled = false, modifier = Modifier.testTag("forced-update-busy"))
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(d.space3), modifier = Modifier.padding(horizontal = d.space2)) {
            Text(releaseNotesText(release.notes), style = GuguTheme.type.body, color = c.textDim, maxLines = 12, modifier = Modifier.testTag("forced-update-notes"))
            val s = st
            if (s is UpdateState.Downloading) {
                ProgressBar(if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f, Modifier.fillMaxWidth().testTag("forced-update-progress"))
                Text("正在下载 ${(if (s.total > 0) 100f * s.done / s.total else 0f).roundToInt()}%（${s.done / 1024 / 1024} / ${s.total / 1024 / 1024} MB）", style = GuguTheme.type.caption, color = c.textFaint)
            }
            if (s is UpdateState.Downloaded) Text("新版本已经下载好了，点「安装」继续。", Modifier.testTag("forced-update-downloaded"), style = GuguTheme.type.caption, color = c.textFaint)
            if (s is UpdateState.Installing) Text("正在安装…", Modifier.testTag("forced-update-installing"), style = GuguTheme.type.caption, color = c.textFaint)
            if (s is UpdateState.NeedsPermission) Text("需要允许本应用安装应用，然后回到这里继续。", style = GuguTheme.type.caption, color = c.textDim)
            if (s is UpdateState.Failed) Text(s.message, style = GuguTheme.type.caption, color = c.warning, modifier = Modifier.testTag("forced-update-error"))
            if (permissionHint) {
                Text("请在系统设置里允许「咕咕嘎嘎」安装未知应用，然后回到这里。", style = GuguTheme.type.caption, color = c.textDim, modifier = Modifier.testTag("forced-update-permission-hint"))
            }
        }
    }
}


internal fun UpdateState.offer(): Pair<ReleaseInfo, Boolean>? = when (this) {
    is UpdateState.Available -> release to forced
    is UpdateState.Downloading -> release to forced
    is UpdateState.Downloaded -> release to forced
    is UpdateState.Installing -> release to forced
    is UpdateState.NeedsPermission -> release to forced
    is UpdateState.Failed -> release?.let { it to forced }
    else -> null
}


private fun UpdateState.statusLine(): String = when (this) {

    is UpdateState.Available -> if (mobileData) "当前是移动网络，更新会使用流量。" else "可以现在更新，也可以稍后再说。"
    is UpdateState.Downloading -> if (total > 0) "正在下载 ${(100f * done / total).roundToInt()}%，可以稍后再说。" else "正在下载…"
    is UpdateState.Downloaded -> "已下载，可以安装。"
    is UpdateState.Installing -> "正在安装…"
    is UpdateState.NeedsPermission -> "需要允许本应用安装应用。"
    is UpdateState.Failed -> message
    is UpdateState.Checking -> "正在检查更新…"
    is UpdateState.UpToDate -> "已是最新。"
    is UpdateState.Idle -> ""
}


fun updateTimeLabel(atMs: Long?): String {
    if (atMs == null || atMs <= 0L) return "还没有"
    val offset = com.gugugaga.app.platform.localUtcOffsetMs(atMs)
    val iso = AppLog.isoUtc(atMs + offset)
    return iso.take(16).replace('T', ' ')
}





@Composable
internal fun UpdateAboutRow() {
    val g = LocalGraph.current
    val status by g.update.status.collectAsState()
    val installProblem by g.update.installProblem.collectAsState()
    val st by g.update.state.collectAsState()
    val d = GuguTheme.dimens
    InfoRow("更新渠道", g.update.channelLabel, tag = "about-channel")
    InfoRow("上次检查", updateTimeLabel(status.lastCheckAt), tag = "about-lastcheck")
    InfoRow("检查结果", status.lastResult.ifEmpty { "—" }, tag = "about-checkresult")
    installProblem?.let {
        Text(it, style = GuguTheme.type.caption, color = GuguTheme.colors.warning, modifier = Modifier.testTag("about-install-problem"))
    }

    Column(Modifier.fillMaxWidth().padding(vertical = d.space2)) {

        Row(
            horizontalArrangement = Arrangement.spacedBy(if (d.mode == UiMode.Tv) d.space4 else d.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassButton(
                "检查更新",
                { g.update.checkNow() },
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Sm,
                icon = GuguIcon.RefreshCw,
                loading = st is UpdateState.Checking,
                enabled = g.update.enabled && st !is UpdateState.Checking,
                modifier = Modifier.testTag("about-check-update"),
            )
            if (!g.update.enabled) Text("这个版本不检查更新", style = GuguTheme.type.caption, color = GuguTheme.colors.textFaint, modifier = Modifier.testTag("about-update-disabled"))
            val s = st
            if (s is UpdateState.UpToDate) Badge("已是最新", tone = BadgeTone.Success, small = true)

            if (s is UpdateState.Downloaded) {
                GlassButton("安装", { g.update.installDownloaded() }, variant = ButtonVariant.Prominent, size = ButtonSize.Sm, icon = GuguIcon.CircleCheck, modifier = Modifier.testTag("about-install-update"))
                Badge("已下载", tone = BadgeTone.Success, small = true, modifier = Modifier.testTag("about-update-downloaded"))
            }
        }
    }
}





@Composable
internal fun UpdateAutoDownloadCard(modifier: Modifier = Modifier) {
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val on = settings.updateAutoDownload
    Box(modifier.testTag("about-card-update")) {
        SettingsCard("更新") {
            SettingsRow(
                "自动下载更新",
                trailing = SettingsTrailing.Toggle(on) { g.settings.patch("update", "autoDownload" to JsonPrimitive(it)) },
                first = true,
                modifier = Modifier.testTag("set-autoDownload"),
            )
        }
    }
}
