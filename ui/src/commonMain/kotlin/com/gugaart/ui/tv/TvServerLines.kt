package com.gugaart.ui.tv

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.servers.LineRow
import com.gugaart.ui.servers.LineStep
import com.gugaart.ui.servers.MAX_LINES
import com.gugaart.ui.servers.ManageStage
import com.gugaart.ui.servers.PingState
import com.gugaart.ui.servers.ServerLinesState
import com.gugaart.ui.servers.ServerListState
import com.gugaart.ui.servers.pingText
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.phone.PhoneAsk
import com.gugaart.ui.tv.phone.PhoneField
import com.gugaart.ui.tv.phone.TvPhoneAsk
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.delay

private val LINE_PHONE_ASK = PhoneAsk(
    title = "添加备用线路",
    fields = listOf(PhoneField("url", "线路地址", mode = PhoneField.URL), PhoneField("name", "名称（选填）", required = false)),
    button = "添加",
    lead = "手机扫码填写线路地址",
)


internal fun tvLinesBack(state: ServerListState) {
    val lines = state.lines
    when {
        lines == null -> state.closeManage()
        lines.step != LineStep.List -> lines.back()
        lines.opened != null -> lines.opened = null
        else -> state.stage = ManageStage.Menu
    }
}


@Composable
internal fun TvServerLines(lines: ServerLinesState, editing: String?, onEditing: (String?) -> Unit, onBack: () -> Unit) {
    val colors = Guga.colors
    val g = LocalGraph.current
    var phone by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(lines) { lines.ping() }

    val step = lines.step
    val opened = lines.opened
    val ask = lines.ask
    LaunchedEffect(step, opened, ask) {
        val want = when {
            step == LineStep.Add && ask != null -> "mng-line-anyway"
            step == LineStep.Add -> "mng-line-address"
            step == LineStep.Rename -> "mng-line-name"
            opened != null -> "mng-line-$opened"
            else -> "mng-line-${last ?: 0}"
        }
        if (step != LineStep.Add) phone = false
        last = opened ?: last
        repeat(30) {
            if (g.focus.request("$TV_SERVERS_ZONE/$want")) return@LaunchedEffect
            delay(16)
        }
    }
    Column(Modifier.fillMaxWidth().testTag("tv-server-lines")) {
        when (step) {
            LineStep.List -> {
                lines.rows().forEach { row ->
                    TvManageRow("mng-line-${row.index}", null, row.name, hint = tvLineHint(row)) { lines.toggle(row.index) }
                    if (lines.opened == row.index) TvLineActions(lines, row)
                }
                TvManageRow("mng-line-add", GuguIcon.Plus, "添加线路", enabled = lines.count < MAX_LINES, hint = if (lines.count >= MAX_LINES) "最多添加 $MAX_LINES 条线路" else null) {
                    if (lines.count < MAX_LINES) lines.startAdd()
                }
                TvManageRow("mng-line-back", GuguIcon.ChevronLeft, "返回", onClick = onBack)
            }
            LineStep.Add -> {
                TvLineField("mng-line-address", "线路地址", lines.draft, "例如 192.168.1.10:8096", editing == "mng-line-address", { onEditing(if (editing == "mng-line-address") null else "mng-line-address") }, { lines.draft = it }) { onEditing(null) }
                TvLineField("mng-line-name", "名称（选填）", lines.draftName, "名称", editing == "mng-line-name", { onEditing(if (editing == "mng-line-name") null else "mng-line-name") }, { lines.draftName = it }) { onEditing(null) }
                if (ask != null) {
                    BasicText(ask, Modifier.padding(vertical = 10.dp), style = Guga.song(23.sp, FontWeight.Bold), maxLines = 2)
                    TvManageRow("mng-line-anyway", GuguIcon.Check, "仍然保存") { lines.addAnyway() }
                } else {
                    TvManageRow("mng-line-save", GuguIcon.Check, "添加") { lines.add() }
                }
                TvManageRow("mng-line-phone", GuguIcon.MonitorSmartphone, "用手机输入") { phone = !phone }
                if (phone) TvPhoneAsk(LINE_PHONE_ASK, Modifier.fillMaxWidth().padding(vertical = 10.dp)) { sent ->
                    lines.draft = sent["url"].orEmpty()
                    lines.draftName = sent["name"].orEmpty()
                    phone = false
                    lines.add()
                    null
                }
                TvManageRow("mng-line-cancel", GuguIcon.X, "取消") { lines.back() }
            }
            LineStep.Rename -> {
                TvLineField("mng-line-name", "线路名称", lines.draftName, "名称", editing == "mng-line-name", { onEditing(if (editing == "mng-line-name") null else "mng-line-name") }, { lines.draftName = it }) {
                    onEditing(null)
                    lines.saveName()
                }
                TvManageRow("mng-line-save", GuguIcon.Check, "保存") { lines.saveName() }
                TvManageRow("mng-line-cancel", GuguIcon.X, "取消") { lines.back() }
            }
        }
        lines.note?.let {
            BasicText(it, Modifier.padding(vertical = 8.dp).testTag("tv-server-line-note"), style = Guga.song(22.sp, color = if (lines.busy) colors.dim else colors.seal), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun tvLineHint(row: LineRow): String {
    val state = if (row.state == PingState.Unknown) "" else pingText(row.state).orEmpty()
    return listOf(row.shown, state, if (row.inUse) "正在使用" else "").filter { it.isNotEmpty() }.joinToString("　·　")
}

@Composable
private fun TvLineActions(lines: ServerLinesState, row: LineRow) {
    Column(Modifier.fillMaxWidth().padding(start = 30.dp)) {
        if (!row.inUse && (row.index > 0 || lines.signedIn)) {
            TvManageRow("mng-act-use", GuguIcon.Check, if (lines.signedIn) "使用此线路" else "设为主地址") { lines.use(row.index) }
        }
        if (row.index > 0) {
            TvManageRow("mng-act-rename", GuguIcon.Pencil, "改名") { lines.startRename(row.index) }
            if (row.index > 1) TvManageRow("mng-act-up", GuguIcon.ChevronUp, "上移") { lines.move(row.index, -1) }
            if (row.index < lines.count) TvManageRow("mng-act-down", GuguIcon.ChevronDown, "下移") { lines.move(row.index, 1) }
            TvManageRow("mng-act-del", GuguIcon.Trash, "删除线路", danger = true) { lines.delete(row.index) }
        }
    }
}
