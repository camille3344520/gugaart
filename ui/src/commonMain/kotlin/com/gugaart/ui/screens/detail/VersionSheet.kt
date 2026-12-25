package com.gugaart.ui.screens.detail

import com.gugaart.ui.components.SheetSpec
import com.gugaart.ui.presswork.columnMelt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.components.SheetHost
import com.gugaart.ui.components.SlipHeader
import com.gugaart.ui.components.ValueChevron
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState







@Composable
fun VersionRow(state: SourcesState, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val s = state.selected ?: return
    val r = state.rowText(s)
    SettingRow(state.sectionTitle, modifier, note = r.spec.takeIf { it.isNotEmpty() }, tag = "phone-version-row", onClick = onOpen) { ValueChevron(r.title) }
}





@Composable
fun SheetOptionRow(title: String, note: String, on: Boolean, tag: String, onClick: () -> Unit, lead: (@Composable () -> Unit)? = null, tags: (@Composable () -> Unit)? = null) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).pressGraphics(press)
            .pressable(press, label = title, onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag(if (on) "$tag-on" else tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioMark(on)
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                lead?.invoke()
                BasicText(title, Modifier.weight(1f, fill = false), style = Guga.song(type.row, if (on) FontWeight.Bold else FontWeight.Normal, if (on) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                tags?.invoke()
            }
            if (note.isNotEmpty()) BasicText(note, Modifier.padding(top = 3.dp), style = Guga.song(type.caption, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Rule()
}


@Composable
fun VersionSheet(state: SourcesState, onDismiss: () -> Unit) {
    val type = Guga.type
    SheetHost(onDismiss, tag = "version-sheet", bottom = true) {
        SlipHeader(state.sectionTitle, state.sectionEnglish, trailing = "${state.sources.size} 个")
        val list = rememberScrollState()
        Column(Modifier.padding(top = 4.dp).heightIn(max = 520.dp).columnMelt(list, SheetSpec.SLIP).verticalScroll(list)) {
            for (s in state.sources) {
                val r = state.rowText(s)
                SheetOptionRow(
                    r.title, r.spec, state.isSelected(s), "version-option",
                    onClick = {
                        state.pick(s)
                        onDismiss()
                    },
                    lead = { SourceDot(r, 7.dp, gap = 7.dp) },
                    tags = { SourceTags(r, type.kicker, 1.dp, gap = 8.dp) },
                )
            }

            SourceProgress(state, type.caption, 6.dp, Modifier.padding(top = 12.dp, start = 27.dp))
        }
    }
}
