package com.gugaart.ui.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.InputLine
import com.gugaart.ui.components.MoveKeys
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.icons.GuguIcon


@Composable
internal fun ServerLinesPanel(lines: ServerLinesState, spec: ServerLookSpec, look: ServerListLook, onBack: () -> Unit) {
    val colors = Guga.colors
    LaunchedEffect(lines) { lines.ping() }
    Column(Modifier.fillMaxWidth().testTag("server-lines")) {
        when (lines.step) {
            LineStep.List -> {
                lines.rows().forEach { row ->
                    LineRowView(row, spec) { lines.toggle(row.index) }
                    if (lines.opened == row.index) LineActions(lines, row, spec, look)
                }
                ManageRow(GuguIcon.Plus, "添加线路", spec, look, enabled = lines.count < MAX_LINES, hint = if (lines.count >= MAX_LINES) "最多添加 $MAX_LINES 条线路" else null, tag = "server-line-add") { lines.startAdd() }
                ManageRow(GuguIcon.ChevronLeft, "返回", spec, look, tag = "server-line-back", onClick = onBack)
            }
            LineStep.Add -> {
                BasicText("线路地址", Modifier.padding(top = spec.rowPad * 0.6f), style = Guga.song(spec.sub, color = colors.dim), maxLines = 1)
                InputLine(lines.draft, { lines.draft = it }, "例如 192.168.1.10:8096", Modifier.padding(top = spec.rowPad * 0.4f), tag = "server-line-address")
                InputLine(lines.draftName, { lines.draftName = it }, "名称（选填）", Modifier.padding(top = spec.rowPad), tag = "server-line-name")
                val ask = lines.ask
                if (ask != null) {
                    BasicText(ask, Modifier.padding(top = spec.rowPad).testTag("server-line-ask"), style = Guga.song(spec.sub, FontWeight.Bold), maxLines = 2)
                    ManageButtons(look, "仍然保存", { lines.addAnyway() }, danger = false) { lines.back() }
                } else {
                    ManageButtons(look, "添加", { lines.add() }, danger = false) { lines.back() }
                }
            }
            LineStep.Rename -> {
                BasicText("线路名称", Modifier.padding(top = spec.rowPad * 0.6f), style = Guga.song(spec.sub, color = colors.dim), maxLines = 1)
                InputLine(lines.draftName, { lines.draftName = it }, "名称", Modifier.padding(top = spec.rowPad * 0.4f), tag = "server-line-name")
                ManageButtons(look, "保存", { lines.saveName() }, danger = false) { lines.back() }
            }
        }
        lines.note?.let {
            BasicText(it, Modifier.padding(vertical = spec.rowPad * 0.6f).testTag("server-line-note"), style = Guga.song(spec.sub, color = if (lines.busy) colors.dim else colors.seal), maxLines = 2)
        }
    }
}


@Composable
private fun LineRowView(row: LineRow, spec: ServerLookSpec, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = spec.rowMin * 0.86f).pressGraphics(press).pressable(press, label = row.name, onClick = onClick).testTag("server-line"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spec.markGap),
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(row.name + if (row.inUse) "　· 正在使用" else "", style = Guga.song(spec.title * 0.9f, FontWeight.Bold, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(row.shown, style = Guga.song(spec.sub * 0.92f, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        ServerPingMark(row.state, spec.dot, spec.ping)
    }
}


@Composable
private fun LineActions(lines: ServerLinesState, row: LineRow, spec: ServerLookSpec, look: ServerListLook) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp).testTag("server-line-actions")) {
        if (!row.inUse && (row.index > 0 || lines.signedIn)) {
            ManageRow(GuguIcon.Check, if (lines.signedIn) "使用此线路" else "设为主地址", spec, look, tag = "server-line-use") { lines.use(row.index) }
        }
        if (row.index > 0) {
            ManageRow(GuguIcon.Pencil, "改名", spec, look, tag = "server-line-rename") { lines.startRename(row.index) }
            MoveKeys(row.index > 1, row.index < lines.count, { lines.move(row.index, -1) }, { lines.move(row.index, 1) }, Modifier.padding(vertical = 6.dp))
            ManageRow(GuguIcon.Trash, "删除线路", spec, look, danger = true, tag = "server-line-delete") { lines.delete(row.index) }
        }
    }
}
