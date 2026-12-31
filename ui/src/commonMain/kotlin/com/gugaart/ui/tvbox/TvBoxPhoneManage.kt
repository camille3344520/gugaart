package com.gugaart.ui.tvbox

import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.lock.PrivateCopy
import com.gugaart.ui.lock.PrivateSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.tvbox.pan.PanKind
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.ConfirmSheet
import com.gugaart.ui.components.MenuRow
import com.gugaart.ui.components.PaperField
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SheetSpec
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.presswork.columnMelt
import com.gugaart.ui.servers.ServerSheet
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.HapticStyle
import com.gugaart.ui.theme.LocalPhoneHost
import com.gugaart.ui.theme.feel
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon

private object TvBoxPhoneManageSpec {
    val TITLE_TOP = 14.dp
    val RULE_TOP = 12.dp
    val RULE_BOTTOM = 4.dp
    val BUTTONS_TOP = 16.dp
    val BUTTON_GAP = 10.dp


    val DEPOTS_MAX = 420.dp
}





object TvBoxPhoneManage {
    private sealed interface Target {
        data object Sub : Target
        data class Pan(val kind: PanKind) : Target
        data class Seen(val watch: TvBoxWatch) : Target
        data object AllSeen : Target
    }

    private var target: Target? by mutableStateOf(null)
    private val manage = TvBoxSubManage()

    fun sub(id: String) {
        manage.open(id)
        target = Target.Sub
    }

    fun pan(k: PanKind) {
        target = Target.Pan(k)
    }

    fun seen(w: TvBoxWatch) {
        target = Target.Seen(w)
    }

    fun allSeen() {
        target = Target.AllSeen
    }

    fun close() {
        target = null
        manage.close()
    }

    @Composable
    fun Host() {
        if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
        val t = target ?: return
        val host = LocalPhoneHost.current
        LaunchedEffect(t) { if (t != Target.AllSeen) host.feel(HapticStyle.Medium) }
        when (t) {
            is Target.Sub -> manage.sub?.let { SubSheet(it) }
            is Target.Pan -> ConfirmSheet(panOutTitle(t.kind), PAN_OUT_NOTE, PAN_OUT, onConfirm = { PanAccounts.signOut(t.kind); close() }, onDismiss = ::close, danger = true)
            is Target.Seen -> SheetHost(::close, tag = "tvbox-phone-seen", bottom = true) {
                SlipHeader("选项", "OPTIONS")
                Title(t.watch.name)
                MenuRow(FORGET_SEEN, { TvBoxHistory.remove(t.watch.item); close() }, Modifier.testTag("tvbox-seen-remove"), icon = GuguIcon.X)
            }
            Target.AllSeen -> ConfirmSheet("清空观看记录？", confirm = "清空", onConfirm = { TvBoxHistory.removeAll(); close() }, onDismiss = ::close, danger = true)
        }
    }

    @Composable
    private fun Title(name: String) {
        BasicText(name, Modifier.padding(top = TvBoxPhoneManageSpec.TITLE_TOP), style = Guga.song(Guga.type.section, FontWeight.Black), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Rule(Modifier.padding(top = TvBoxPhoneManageSpec.RULE_TOP, bottom = TvBoxPhoneManageSpec.RULE_BOTTOM))
    }

    @Composable
    private fun SubSheet(sub: TvBoxSub) {
        val g = LocalGraph.current
        val wide = LocalWideNav.current
        val session by g.session.session.collectAsState()
        val using = sub.id == TvBoxHub.activeId
        if (manage.step == TvBoxManageStep.Remove) {
            ConfirmSheet(
                TvBoxManageCopy.removeTitle(sub.name), TvBoxManageCopy.removeNotes(using, emby = session != null).joinToString("\n"), TvBoxManageCopy.REMOVE_OK,
                onConfirm = {
                    close()
                    removeTvBox(sub.id, g.nav, wide)

                    if (using) {
                        ServerSheet.close()
                        TvBoxPhoneNav.goHome()
                    }
                },
                onDismiss = { manage.go(TvBoxManageStep.Menu) }, danger = true,
            )
            return
        }
        manage.ReadDepots()

        SheetHost({ if (manage.step == TvBoxManageStep.Menu) close() else manage.go(TvBoxManageStep.Menu) }, tag = "tvbox-phone-manage", bottom = true) {
            SlipHeader("订阅", "TVBOX")
            Title(sub.name)
            when (manage.step) {
                TvBoxManageStep.Rename -> Rename(sub)
                TvBoxManageStep.Depot -> Depots(sub)
                else -> {
                    MenuRow(TvBoxManageCopy.RENAME, { manage.go(TvBoxManageStep.Rename) }, Modifier.testTag("tvbox-manage-rename"), icon = GuguIcon.Pencil)
                    MenuRow(TvBoxManageCopy.RELOAD, { TvBoxHub.load(sub.id, force = true); close() }, Modifier.testTag("tvbox-manage-reload"), icon = GuguIcon.RefreshCw)
                    if (sub.pick != null) {
                        val note = manage.depotNote()
                        MenuRow(TvBoxManageCopy.DEPOT, { manage.askDepots() }, Modifier.testTag("tvbox-manage-depot"), icon = GuguIcon.Layers, trailing = note, failed = manage.depotFailed(note))
                    }
                    val prefs by rememberGugaStore().prefs.collectAsState()
                    MenuRow(if (Privacy.privateSub(sub.id)) PrivateCopy.SHOW else PrivateCopy.HIDE, {
                        close()
                        PrivateSource.toggle(Privacy.privateSub(sub.id), prefs.appLock) { Privacy.setSub(sub.id, it) }
                    }, Modifier.testTag("tvbox-manage-private"), icon = GuguIcon.Lock)
                    MenuRow(TvBoxManageCopy.REMOVE, { manage.go(TvBoxManageStep.Remove) }, Modifier.testTag("tvbox-manage-remove"), icon = GuguIcon.Trash, danger = true)
                }
            }
        }
    }

    @Composable
    private fun Rename(sub: TvBoxSub) {
        fun save() {
            TvBoxHub.rename(sub.id, manage.draft)
            close()
        }
        PaperField(TvBoxManageCopy.NAME, manage.draft, { manage.draft = it }, Modifier.padding(top = TvBoxPhoneManageSpec.RULE_TOP), placeholder = sub.name, ime = ImeAction.Done, onIme = ::save, tag = "tvbox-manage-name")
        Row(Modifier.padding(top = TvBoxPhoneManageSpec.BUTTONS_TOP), horizontalArrangement = Arrangement.spacedBy(TvBoxPhoneManageSpec.BUTTON_GAP)) {
            Chip("保存", true, ::save)
            Chip("取消", false, { manage.go(TvBoxManageStep.Menu) })
        }
    }

    @Composable
    private fun Depots(sub: TvBoxSub) {
        val list = manage.depots.orEmpty()
        val names = remember(list) { TvBoxNames(list.map { it.name }) }
        val scroll = rememberScrollState()
        Column(Modifier.heightIn(max = TvBoxPhoneManageSpec.DEPOTS_MAX).columnMelt(scroll, SheetSpec.SLIP).verticalScroll(scroll)) {
            for (e in list) MenuRow(names.label(e.name), {
                if (e.url != sub.pick) TvBoxHub.pickDepot(sub.id, e.url)
                close()
            }, Modifier.testTag("tvbox-manage-depot-row"), trailing = if (e.url == sub.pick) "使用中" else null)
        }
    }
}

internal const val FORGET_SEEN = "从观看记录移除"


internal const val PAN_OUT = "退出登录"
internal const val PAN_OUT_NOTE = "退出后，播放此网盘的资源需要重新扫码登录"

internal fun panOutTitle(k: PanKind): String = "退出「${panName(k)}」登录？"
