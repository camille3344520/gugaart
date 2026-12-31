package com.gugaart.ui.screens.update

import com.gugaart.ui.update.updater
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.progressLine
import com.gugaart.ui.data.upstreamText
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.update.ReleaseInfo
import com.gugugaga.app.update.UpdateState
import com.gugugaga.app.update.releaseNotesText
import com.gugugaga.ds.icons.GuguIcon
import kotlin.math.roundToInt


val LocalUpdateStateOverride = staticCompositionLocalOf<UpdateState?> { null }





val LocalExtraGoDriver = staticCompositionLocalOf<kotlinx.coroutines.flow.Flow<Unit>?> { null }


enum class ExtraPhase { Offer, Downloading, Ready, Installing, Permission, Failed }


data class ExtraView(
    val version: String,
    val forced: Boolean,
    val phase: ExtraPhase,

    val meta: String,

    val notes: List<String>,
    val done: Long = 0,
    val total: Long = 0,

    val message: String? = null,
) {
    val progress: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}


fun megabytes(bytes: Long): String {
    val tenths = (bytes / 104_857.6).roundToInt()
    return "${tenths / 10}.${tenths % 10} MB"
}


fun noteLines(notes: String, limit: Int): List<String> =
    notes.lines().map { it.trim().replace(Regex("^([-*•·]|\\d+[.、)])\\s*"), "").trim() }.filter { it.isNotEmpty() }.take(limit)





fun extraView(state: UpdateState, dismissed: Int, ignored: Int = 0): ExtraView? {
    fun view(r: ReleaseInfo, forced: Boolean, phase: ExtraPhase, size: Long? = null, done: Long = 0, total: Long = 0, message: String? = null): ExtraView? {
        if (!forced && r.versionCode == dismissed) return null

        if (!forced && phase == ExtraPhase.Offer && ignored != 0 && r.versionCode == ignored) return null
        val meta = listOfNotNull(size?.takeIf { it > 0 }?.let(::megabytes), r.publishedAt.take(10).takeIf { it.length == 10 }, "签名已校验").joinToString(" · ")
        return ExtraView(r.version, forced, phase, meta, noteLines(upstreamText(releaseNotesText(r.notes)), if (forced) 2 else 4), done, total, message)
    }
    return when (state) {
        is UpdateState.Available -> view(state.release, state.forced, ExtraPhase.Offer, state.asset.size, message = if (state.mobileData) "当前为移动网络，更新将消耗流量" else null)
        is UpdateState.Downloading -> view(state.release, state.forced, ExtraPhase.Downloading, state.total, state.done, state.total)
        is UpdateState.Downloaded -> view(state.release, state.forced, ExtraPhase.Ready, state.asset.size)
        is UpdateState.Installing -> view(state.release, state.forced, ExtraPhase.Installing)
        is UpdateState.NeedsPermission -> view(state.release, state.forced, ExtraPhase.Permission)
        is UpdateState.Failed -> state.release?.let { view(it, state.forced, ExtraPhase.Failed, message = upstreamText(state.message)) }
        else -> null
    }
}






@Composable
fun UpdateExtra() {
    val graph = LocalGraph.current
    val override = LocalUpdateStateOverride.current

    LaunchedEffect(graph) {
        if (override != null) return@LaunchedEffect
        graph.updater.startAutoCheck()
        graph.deps.updateInstallProblem?.invoke()?.let { graph.updater.reportInstallProblem(it) }



        kotlinx.coroutines.delay(UpdateNudge.FIRST_MS)
        var wait = UpdateNudge.AFTER_START_MS
        while (true) {
            if (graph.updater.enabled && graph.updater.dismissedVersion.value == 0 && UpdateNudge.due(graph.updater.status.value.lastCheckAt, UpdateNudge.nowMs(), wait)) {
                graph.updater.checkNow()
            }
            kotlinx.coroutines.delay(UpdateNudge.TICK_MS)
            wait = UpdateNudge.EVERY_MS
        }
    }
    val live by graph.updater.state.collectAsState()
    val dismissed by graph.updater.dismissedVersion.collectAsState()

    val sideload = com.gugaart.ui.theme.LocalPhoneHost.current.distribution == com.gugaart.ui.theme.Distribution.Sideload
    var laterThisRun by remember { mutableStateOf(0) }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    val view = extraView(override ?: live, UpdateConsent.dismissedFor(dismissed), UpdateConsent.ignored)?.takeUnless { sideload && it.forced && releaseCodeOf(override ?: live) == laterThisRun } ?: return
    var permissionHint by remember { mutableStateOf(false) }
    val release = ((override ?: live) as? UpdateState.Available)?.release
    if (sideload) {
        val go: () -> Unit = { runCatching { uri.openUri(releasePage(view.version)) } }

        LocalExtraGoDriver.current?.let { presses ->
            val latest by rememberUpdatedState(go)
            LaunchedEffect(presses) { presses.collect { latest() } }
        }
        ExtraSlip(
            view,
            permissionHint = false,
            onUpdate = go,
            onLater = {
                UpdateConsent.hideAgain()
                if (view.forced) laterThisRun = releaseCodeOf(override ?: live) else graph.updater.dismiss()
            },
            onIgnore = release?.takeUnless { view.forced }?.let { r -> { UpdateConsent.ignore(graph, r.versionCode) } },
            sideload = true,
        )
        return
    }
    ExtraSlip(
        view,
        permissionHint = permissionHint,
        dmg = graph.deps.uiMode == com.gugugaga.ds.theme.UiMode.Desktop && com.gugaart.ui.desktop.LocalDesktopHost.current.selfUpdate == com.gugaart.ui.desktop.SelfUpdate.OpenDmg,
        onUpdate = {
            when (view.phase) {

                ExtraPhase.Ready -> graph.updater.installDownloaded()
                ExtraPhase.Permission -> permissionHint = !graph.updater.requestInstallPermission()

                else -> UpdateConsent.downloadAndInstall(graph)
            }
        },
        onLater = { UpdateConsent.hideAgain(); graph.updater.dismiss() },
        onIgnore = release?.let { r -> { UpdateConsent.ignore(graph, r.versionCode) } },
    )
}





const val DMG_NOTE = "打开 .dmg，将「gugaart」拖入「应用程序」替换旧版本。应用程序里如有「咕咕嘎嘎」，是改名前的旧版，可以删除"


fun releasePage(version: String): String = "https://github.com/${com.gugaart.ui.update.GithubUpdate.REPO}/releases/tag/v$version"

private fun releaseCodeOf(state: UpdateState): Int = when (state) {
    is UpdateState.Available -> state.release.versionCode
    is UpdateState.Failed -> state.release?.versionCode ?: 0
    else -> 0
}


const val SIDELOAD_HINT = "在 GitHub 发布页下载 .ipa，使用自签工具覆盖安装"






@Composable
fun ExtraSlip(view: ExtraView, permissionHint: Boolean, onUpdate: () -> Unit, onLater: () -> Unit, onIgnore: (() -> Unit)? = null, dmg: Boolean = false, sideload: Boolean = false) {
    val colors = Guga.colors
    val canDismiss = !view.forced || sideload
    SheetHost(if (canDismiss) onLater else null, tag = "update-extra") {
        SlipHeader("更新", "UPDATE · ${if (view.forced) "必须更新" else "新版本"}", "No. ${view.version}")
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val head = when {
                    view.phase == ExtraPhase.Ready -> "下载完成\n是否安装？"

                    view.phase == ExtraPhase.Failed -> "更新\n未完成"
                    view.forced -> "需要更新\n才能使用"
                    else -> "新版本\n${view.version}"
                }
                BasicText(head, style = Guga.song(34.sp, FontWeight.Black, lineHeight = 42.sp), maxLines = 2)
                val sub = when {
                    sideload -> listOfNotNull(SIDELOAD_HINT, view.meta.takeIf { it.isNotEmpty() }).joinToString("\n")
                    view.phase == ExtraPhase.Failed -> view.message
                    permissionHint -> "请在系统设置中允许「gugaart」安装应用"
                    view.phase == ExtraPhase.Permission -> "需要允许安装更新"
                    view.forced && view.phase == ExtraPhase.Offer -> if (dmg) "当前版本已停止支持。$DMG_NOTE。" else "当前版本已停止支持。更新后保留登录和设置。"
                    dmg && (view.phase == ExtraPhase.Offer || view.phase == ExtraPhase.Ready) ->
                        listOfNotNull(view.meta.takeIf { it.isNotEmpty() }, DMG_NOTE, view.message).joinToString("\n")
                    else -> listOfNotNull(view.meta.takeIf { it.isNotEmpty() }, view.message).joinToString("\n")
                }
                if (!sub.isNullOrEmpty()) BasicText(sub, Modifier.padding(top = 10.dp), style = Guga.song(Guga.type.caption, color = if (view.phase == ExtraPhase.Failed) colors.seal else colors.dim, lineHeight = 20.sp), maxLines = 4, overflow = TextOverflow.Ellipsis)
            }

            if (LocalGugaPrefs.current.showMascot) MascotPoseNamed("号外", 84.dp, Modifier.padding(start = 12.dp))
        }
        if (view.phase != ExtraPhase.Ready && view.notes.isNotEmpty()) {
            Rule(Modifier.padding(top = 18.dp))
            for ((i, line) in view.notes.withIndex()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    BasicText("${i + 1}", Modifier.width(28.dp), style = Guga.numeral(15.sp, colors.spot), maxLines = 1)
                    BasicText(line, Modifier.weight(1f), style = Guga.song(14.sp, lineHeight = 22.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Rule()
            }
        }
        if (view.phase == ExtraPhase.Downloading && !sideload) {
            Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(2.dp).progressLine(view.progress, colors.spot, track = colors.line, outside = false).testTag("update-progress"))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText(if (view.total > 0) "${megabytes(view.done)} / ${megabytes(view.total)} · ${(view.progress * 100).roundToInt()}%" else megabytes(view.done), style = Guga.numeral(Guga.type.caption, colors.dim), maxLines = 1)
            }
        }
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            val (label, enabled) = if (sideload) "打开发布页" to true else when (view.phase) {
                ExtraPhase.Offer -> (if (dmg) "下载安装包" else "下载并安装") to true
                ExtraPhase.Downloading -> "正在下载…" to false
                ExtraPhase.Ready -> (if (dmg) "打开安装包" else "立即安装") to true
                ExtraPhase.Installing -> (if (dmg) "正在打开…" else "正在安装…") to false
                ExtraPhase.Permission -> "前往设置" to true
                ExtraPhase.Failed -> "重试" to true
            }
            PrimaryButton(label, onUpdate, Modifier.testTag("update-go"), icon = GuguIcon.Download.takeIf { view.phase == ExtraPhase.Offer && !sideload }, enabled = enabled)

            if (canDismiss) {
                if (view.phase == ExtraPhase.Offer && onIgnore != null) TextLink("忽略此版本", onIgnore, Modifier.testTag("update-ignore"), color = colors.dim)
                TextLink(
                    if (sideload) "稍后" else when (view.phase) {
                        ExtraPhase.Downloading -> "后台下载"
                        ExtraPhase.Ready -> "下次启动时安装"
                        else -> "稍后"
                    },
                    onLater,
                    Modifier.testTag("update-later"),
                )
            }
        }
    }
}
