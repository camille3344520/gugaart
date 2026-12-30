package com.gugaart.ui.lock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ActionWord
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.components.ConfirmSheet
import com.gugaart.ui.components.OnOff
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.components.ValueChevron
import com.gugaart.ui.data.EXTRA_ENTRIES
import com.gugaart.ui.data.ExtraStore
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.PRIVATE_UNREADABLE
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.data.extraSummary
import com.gugaart.ui.data.friendlyError
import com.gugaart.ui.data.loadLibraryViews
import com.gugaart.ui.presswork.unfoldIn
import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.system.TvAction
import com.gugaart.ui.tv.system.TvInfo
import com.gugaart.ui.tv.system.TvSetting
import com.gugaart.ui.tv.system.TvSub
import com.gugaart.ui.tv.system.TvToggle
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.ds.theme.UiMode
import com.gugaart.ui.screens.search.SearchMemory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch


object PrivateSettingsCopy {
    const val TITLE = "私密内容"
    const val NOTE = "选择不在首页、搜索等页面显示的媒体库"


    const val LIMITS_SEEN = "仅在本应用中隐藏。服务器网页、其他应用和能读取本设备文件的人仍可看到"
    const val LIMITS_BACKUP = "不包含私密内容的选择"
    const val LIMITS = "$LIMITS_SEEN。备份$LIMITS_BACKUP。"


    const val SETS_NOTE = "合集中的影片仍会显示，需单独设置"
    const val CLEAR_ALL = "取消所有私密内容"
    const val RESET = "重置私密设置"


    const val RESET_NOTE = "影片列表暂不显示，可重启应用后再试。重置后，私密内容会重新显示"
    const val RESET_ASK = "重置私密设置？"
    const val CLEAR_ASK = "取消所有私密内容？"


    const val AGAIN = "再按一次确定"
    const val BACK_AGAIN = "私密内容会重新显示"
    const val EXTRA = "附加功能数据"
    const val EXTRA_KEEPS = "登录和设置不受影响。"
    const val LOCK_IN_USE = "请先取消私密内容"


    fun extraClear(any: Boolean): String = if (any) "清除后，$BACK_AGAIN。$EXTRA_KEEPS" else EXTRA_KEEPS
}

private val LibraryEntry.privateNote: String? get() = PrivateSettingsCopy.SETS_NOTE.takeIf { kind == "boxsets" }


fun toggleAppLock(on: Boolean) {
    if (!on && Privacy.any) AppTip.show(PrivateSettingsCopy.LOCK_IN_USE) else AppLock.begin(if (on) LockTask.Set else LockTask.Disable)
}


class PrivateReset internal constructor(val label: String, val run: () -> Unit)


internal object PrivateResetSheet {
    var open by mutableStateOf(false)

    @Composable
    fun Host() {
        if (open && Privacy.unreadable) ConfirmSheet(
            title = PrivateSettingsCopy.RESET_ASK,
            text = "${PrivateSettingsCopy.BACK_AGAIN}。",
            confirm = "重置",
            onConfirm = { open = false; Privacy.reset() },
            onDismiss = { open = false },
            danger = true,
        )
    }
}





@Composable
fun rememberPrivateReset(): PrivateReset {
    val g = LocalGraph.current
    val prefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
    val tv = Guga.uiMode == UiMode.Tv
    var sure by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { PrivateResetSheet.open = false } }
    return PrivateReset(if (sure) PrivateSettingsCopy.AGAIN else PrivateSettingsCopy.RESET) {
        if (sure) Privacy.reset() else g.scope.launch {

            val saved = prefs.appLock || try {
                AppLock.pinSaved(g.deps.secure)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                true
            }
            if (saved) PrivateGate.ask(prefs.appLock) { Privacy.reset() } else if (tv) sure = true else PrivateResetSheet.open = true
        }
    }
}


internal fun setPrivateLibrary(g: com.gugugaga.app.AppGraph, client: EmbyClient, id: String, on: Boolean) {
    Privacy.setLibrary(client, id, on)
    if (!on) return
    g.scope.launch {
        for (r in SearchMemory.load(g.deps.local)) {
            val hit = try {
                client.searchItems(r.term, com.gugugaga.core.LibraryQuery(parentId = id, limit = 1)).items.isNotEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (hit) SearchMemory.forget(g.deps.local, listOf(r.term))
        }
    }
}


@Stable
class PrivateLibraries {
    var list: List<LibraryEntry>? by mutableStateOf(null)
        internal set
    var error: String? by mutableStateOf(null)
        internal set
    internal var tries by mutableIntStateOf(0)

    fun retry() {
        tries++
    }
}

@Composable
fun rememberPrivateLibraries(client: EmbyClient?, wanted: Boolean): PrivateLibraries {
    val s = remember(client) { PrivateLibraries() }
    if (client != null && wanted) LaunchedEffect(client, s.tries) {
        if (s.list != null) return@LaunchedEffect
        s.error = null
        try {
            s.list = loadLibraryViews(client)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            s.error = friendlyError(e)
        }
    }
    return s
}


@Composable
internal fun PrivateRows(lockOn: Boolean) {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val client = session?.client
    val any = Privacy.any
    if (client == null && !any) return
    var open by rememberSaveable { mutableStateOf(false) }
    val shown = open && PrivateGate.open
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(PrivateGate.open) {
        if (!PrivateGate.open) {
            open = false
            confirm = false
        }
    }
    val libs = rememberPrivateLibraries(client, shown)
    val colors = Guga.colors
    SettingRow(
        PrivateSettingsCopy.TITLE,
        note = if (Privacy.unreadable) PRIVATE_UNREADABLE else PrivateSettingsCopy.NOTE,
        tag = "set-private",
        onClick = { if (shown) open = false else PrivateGate.ask(lockOn) { open = true } },
    ) { ValueChevron(null, shown) }
    AnimatedVisibility(shown, enter = unfoldIn(), exit = unfoldOut()) {
        Column(
            Modifier.fillMaxWidth()
                .drawBehind { drawLine(colors.seal, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 2.dp.toPx()) }
                .padding(start = 20.dp)
                .testTag("set-private-list"),
        ) {
            BasicText(PrivateSettingsCopy.LIMITS, Modifier.padding(vertical = 14.dp), style = Guga.song(Guga.type.caption, color = colors.dim))
            if (client != null && !Privacy.unreadable) {
                val list = libs.list
                when {
                    list == null && libs.error != null -> SettingRow("媒体库", note = libs.error, tag = "set-private-error") { ActionWord("重试", libs::retry) }
                    list == null -> SettingRow("媒体库", note = "正在加载…")
                    else -> for (lib in list) SettingRow(lib.name, note = lib.privateNote, tag = "set-private-${lib.id}") {
                        OnOff(Privacy.hidesLibrary(client, lib.id) == true, { on -> setPrivateLibrary(g, client, lib.id, on) })
                    }
                }
            }
            if (any) SettingRow(if (Privacy.unreadable) PrivateSettingsCopy.RESET else PrivateSettingsCopy.CLEAR_ALL, note = "包括其他账号的选择", tag = "set-private-clear") {
                ActionWord(if (Privacy.unreadable) "重置" else "全部取消", { confirm = true }, danger = true)
            }
        }
    }

    if (confirm && PrivateGate.open) ConfirmSheet(
        title = if (Privacy.unreadable) PrivateSettingsCopy.RESET_ASK else PrivateSettingsCopy.CLEAR_ASK,
        text = "${PrivateSettingsCopy.BACK_AGAIN}。",
        confirm = if (Privacy.unreadable) "重置" else "全部取消",
        onConfirm = { confirm = false; Privacy.reset() },
        onDismiss = { confirm = false },
        danger = true,
        cancel = "保留",
    )
}


@Composable
internal fun ExtraDataRow() {
    val prefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
    var version by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val any = Privacy.any
    val summary = remember(version, Privacy.stamp()) { extraDataNote() }
    val folder = ExtraStore.place?.openFolder
    LaunchedEffect(PrivateGate.open) { if (!PrivateGate.open && any) confirm = false }
    SettingRow(PrivateSettingsCopy.EXTRA, note = summary, tag = "extra-data") {
        androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)) {
            if (folder != null) ActionWord("打开文件夹", folder)
            ActionWord("清除", { if (any) PrivateGate.ask(prefs.appLock) { confirm = true } else confirm = true }, enabled = extraDataPresent())
        }
    }
    if (confirm && (PrivateGate.open || !any)) ConfirmSheet(
        title = "清除附加功能数据？",
        text = PrivateSettingsCopy.extraClear(any),
        confirm = "清除",
        onConfirm = {
            confirm = false
            clearExtraData()
            version++
        },
        onDismiss = { confirm = false },
        danger = true,
    )
}

private fun extraDataPresent(): Boolean = Privacy.any || EXTRA_ENTRIES.any { ExtraStore.get(it.key) != null }

private fun extraDataNote(): String = extraSummary(ExtraStore.state, EXTRA_ENTRIES.filter { ExtraStore.get(it.key) != null }.map { it.label }, ExtraStore.place?.bytes())

private fun clearExtraData() {
    ExtraStore.clearAll()
    Privacy.changed(light = true)
}




const val TV_PRIVATE = "private"


fun tvPrivateRows(account: Boolean, lockOn: Boolean, onClear: () -> Unit): List<TvSetting> = listOfNotNull(
    if (account || Privacy.any) TvSub(TV_PRIVATE, PrivateSettingsCopy.TITLE, if (Privacy.unreadable) PRIVATE_UNREADABLE else PrivateSettingsCopy.NOTE, "选择") else null,
    extraDataPresent().let { has ->
        val again = "${PrivateSettingsCopy.AGAIN}：清除" + if (Privacy.any) "，${PrivateSettingsCopy.BACK_AGAIN}" else ""

        TvAction("extra-data", PrivateSettingsCopy.EXTRA, extraDataNote(), if (has) "清除" else "", confirm = again.takeIf { has }) {
            if (extraDataPresent()) {
                if (Privacy.any) PrivateGate.ask(lockOn) { clearExtraData(); onClear() } else { clearExtraData(); onClear() }
            }
        }
    },
)


fun tvPrivateLibraryRows(g: com.gugugaga.app.AppGraph, client: EmbyClient?, libs: PrivateLibraries): List<TvSetting> {
    val rows = ArrayList<TvSetting>()
    if (client != null && !Privacy.unreadable) {
        val list = libs.list
        when {
            list == null && libs.error != null -> rows += TvAction("private-retry", "媒体库", libs.error, "重试") { libs.retry() }

            list == null -> rows += TvAction("private-loading", "媒体库", "正在加载…", "") {}
            else -> for (lib in list) rows += TvToggle("private-${lib.id}", lib.name, lib.privateNote, Privacy.hidesLibrary(client, lib.id) == true) { on -> setPrivateLibrary(g, client, lib.id, on) }
        }
    }
    val waiting = client != null && !Privacy.unreadable && libs.list == null && libs.error == null
    if (Privacy.any && !waiting) rows += TvAction(
        "private-clear", if (Privacy.unreadable) PrivateSettingsCopy.RESET else PrivateSettingsCopy.CLEAR_ALL, "包括其他账号的选择", if (Privacy.unreadable) "重置" else "全部取消",
        confirm = "${PrivateSettingsCopy.AGAIN}：${PrivateSettingsCopy.BACK_AGAIN}",
    ) { Privacy.reset() }
    rows += TvInfo("private-limits", "说明", null, PrivateSettingsCopy.LIMITS_SEEN)
    rows += TvInfo("private-backup", "备份", null, PrivateSettingsCopy.LIMITS_BACKUP)
    return rows
}
