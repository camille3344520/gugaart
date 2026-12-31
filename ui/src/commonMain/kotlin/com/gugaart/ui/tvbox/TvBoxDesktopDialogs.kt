package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import com.gugaart.ui.data.Rules
import com.gugaart.ui.desktop.DeskButton
import com.gugaart.ui.desktop.DesktopKeys
import com.gugaart.ui.desktop.PaperDialog
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.launch




@Composable
fun TvBoxDesktopDialogsHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    TmdbPromptDialog()
    DepotDialog()
}


object TvBoxDesktopDepot {
    internal val manage = TvBoxSubManage()

    fun open(id: String) {
        manage.open(id)
        manage.askDepots()
    }

    fun close() = manage.close()
}


@Composable
internal fun DialogEscape(onEscape: () -> Unit) {
    val now by rememberUpdatedState(onEscape)
    DisposableEffect(Unit) {
        val before = DesktopKeys.onEscape
        DesktopKeys.onEscape = {
            now()
            true
        }
        onDispose { DesktopKeys.onEscape = before }
    }
}


@Composable
internal fun DialogTitle(text: String) {
    BasicText(text, style = Guga.song(rsp(2.6f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun DialogButtons(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = Guga.rem(2.8f)),
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f), Alignment.End),
        content = content,
    )
}


@Composable
internal fun rememberDialogFocus(key: Any? = Unit): FocusRequester {
    val focus = remember { FocusRequester() }
    LaunchedEffect(key) { runCatching { focus.requestFocus() } }
    return focus
}

@Composable
private fun DepotDialog() {
    val manage = TvBoxDesktopDepot.manage
    val id = manage.id ?: return
    val sub = manage.sub
    if (sub == null) {
        LaunchedEffect(id) { manage.close() }
        return
    }
    val colors = Guga.colors
    manage.ReadDepots()
    DialogEscape { manage.close() }
    PaperDialog("tvbox-desktop-depot", onDismiss = { manage.close() }, width = 56f) {
        DialogTitle(TvBoxManageCopy.DEPOT)
        BasicText(sub.name, Modifier.padding(top = Guga.rem(0.6f)), style = Guga.note(rsp(1.3f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val list = manage.depots
        val cancel = rememberDialogFocus()
        if (list == null) {
            val note = manage.depotNote()
            BasicText(
                note.orEmpty(), Modifier.padding(top = Guga.rem(2f)).heightIn(min = Guga.rem(2.4f)).testTag("tvbox-desktop-depot-note"),
                style = Guga.song(rsp(1.45f), color = if (manage.depotFailed(note)) colors.seal else colors.dim), maxLines = 2,
            )
        } else {
            val names = remember(list) { TvBoxNames(list.map { it.name }) }
            Column(Modifier.padding(top = Guga.rem(1.6f)).heightIn(max = Guga.rem(32f)).verticalScroll(rememberScrollState()).testTag("tvbox-desktop-depot-list")) {
                for ((i, e) in list.withIndex()) {
                    val current = e.url == sub.pick
                    TvRow(Rules.episodeNo(i + 1), names.label(e.name), if (current) "使用中" else null, noteSpot = current) {
                        manage.close()
                        if (!current) TvBoxHub.pickDepot(sub.id, e.url)
                    }
                }
            }
        }
        DialogButtons {
            if (list == null && !manage.reading) DeskButton("重试", { manage.askDepots() }, Modifier.testTag("tvbox-desktop-depot-retry"), icon = null, small = true)
            DeskButton("取消", { manage.close() }, Modifier.focusRequester(cancel).testTag("tvbox-desktop-depot-cancel"), icon = null, small = true, outline = true)
        }
    }
}


@Composable
private fun TmdbPromptDialog() {
    val g = LocalGraph.current
    val active = TvBoxHub.active
    LaunchedEffect(active != null) { if (active != null) TvBoxTmdbPrompt.maybeShow(g) }
    if (!TvBoxTmdbPrompt.open) return
    val colors = Guga.colors
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun save() {
        if (busy) return
        busy = true
        note = "正在验证"
        scope.launch {
            val ok = TvBoxTmdbPrompt.save(g, token)
            busy = false
            note = if (ok) null else "验证失败，请检查令牌和网络"
        }
    }
    DialogEscape { TvBoxTmdbPrompt.later() }
    PaperDialog("tvbox-desktop-tmdb", onDismiss = { TvBoxTmdbPrompt.later() }, width = 52f) {
        DialogTitle("添加 TMDB 令牌")
        BasicText("提高搜索、集数、弹幕和字幕的匹配准确度", Modifier.padding(top = Guga.rem(1.2f)), style = Guga.song(rsp(1.4f), color = colors.dim), maxLines = 3)
        if (adding) {
            SubField(token, "TMDB 令牌", "tvbox-desktop-tmdb-key", Modifier.fillMaxWidth().padding(top = Guga.rem(2f)), onChange = { token = it; note = null }, onEnter = ::save)
            note?.let { BasicText(it, Modifier.padding(top = Guga.rem(0.8f)), style = Guga.note(rsp(1.2f), if (busy) colors.dim else colors.seal), maxLines = 2) }
            DialogButtons {
                DeskButton("取消", { adding = false; note = null }, Modifier.testTag("tvbox-desktop-tmdb-back"), icon = null, small = true, outline = true)
                DeskButton("保存", ::save, Modifier.testTag("tvbox-desktop-tmdb-save"), icon = null, small = true)
            }
        } else {
            val add = rememberDialogFocus()
            DialogButtons {
                DeskButton("忽略", { TvBoxTmdbPrompt.ignore(g) }, Modifier.testTag("tvbox-desktop-tmdb-ignore"), icon = null, small = true, outline = true)
                DeskButton("添加", { adding = true }, Modifier.focusRequester(add).testTag("tvbox-desktop-tmdb-add"), icon = null, small = true)
            }
        }
    }
}
