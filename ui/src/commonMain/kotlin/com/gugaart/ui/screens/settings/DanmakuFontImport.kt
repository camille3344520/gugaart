package com.gugaart.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ActionWord
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.SettingGroup
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.data.FontImportError
import com.gugaart.ui.data.ImportedFontStore
import com.gugaart.ui.data.LocalFontImport
import com.gugaart.ui.data.fileFontFamily
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.launch





@Composable
fun rememberImportedFonts(): ImportedFontStore {
    val local = LocalGraph.current.deps.local
    val host = LocalFontImport.current
    return remember(local, host) { ImportedFontStore.of(local, host) }
}


const val FONT_IMPORT_UNAVAILABLE = "这台设备不能导入字体"







@Composable
fun DanmakuFontImportGroup() {
    val colors = Guga.colors
    val store = rememberImportedFonts()
    val host = LocalFontImport.current
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<FontImportError?>(null) }
    var busy by remember { mutableStateOf(false) }

    SettingGroup("弹幕字体", "FONTS")
    SettingRow("导入字体", note = if (!store.canImport) FONT_IMPORT_UNAVAILABLE else "ttf / otf", tag = "set-dm-font-import") {
        if (store.canImport) {
            ActionWord(
                if (busy) "正在导入…" else "导入字体…",
                {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            val picked = host?.pick()
                            if (picked != null) error = store.import(picked)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.testTag("set-dm-font-pick"),
            )
        }
    }
    error?.let { BasicText(it.text, Modifier.padding(start = 20.dp, bottom = 8.dp).testTag("set-dm-font-error"), style = Guga.note(Guga.type.caption * 1.04f, colors.seal), maxLines = 2) }
    for (f in state.fonts) {
        val on = f.id == state.selected
        val family = remember(f.path) { fileFontFamily(f.path) }
        SettingRow(f.name, tag = if (on) "set-dm-font-on" else "set-dm-font-off", onClick = { store.select(f.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RadioMark(on)
                ActionWord("删除", { store.remove(f.id) }, danger = true)
            }
        }

        BasicText(
            "弹幕预览 · 前方高能 233 awsl",
            Modifier.fillMaxWidth().padding(start = 20.dp, bottom = 10.dp).testTag("set-dm-font-sample"),
            style = Guga.song(Guga.type.row, color = if (on) colors.ink else colors.dim).let { if (family != null) it.copy(fontFamily = family) else it },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (state.fonts.isNotEmpty()) {
        SettingRow("用内置字体", tag = "set-dm-font-builtin", onClick = { store.select(null) }) { RadioMark(state.selected == null) }

    }
}
