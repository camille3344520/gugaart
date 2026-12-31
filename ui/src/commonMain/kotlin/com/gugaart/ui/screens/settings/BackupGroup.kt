package com.gugaart.ui.screens.settings

import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.backup.BackupController
import com.gugaart.ui.backup.LocalBackupFiles
import com.gugaart.ui.backup.WebDavConfig
import com.gugaart.ui.backup.pendingText
import com.gugaart.ui.components.ActionWord
import com.gugaart.ui.components.InputLine
import com.gugaart.ui.components.SettingGroup
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.components.ValueChevron
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph






@Composable
internal fun BackupGroup(startOpen: Boolean = false) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val scope = rememberCoroutineScope()
    val files = LocalBackupFiles.current
    val prefs = LocalGugaSettings.current ?: remember(g) { GugaSettingsStore(g.deps.local) }
    val platformName = com.gugaart.ui.desktop.LocalDesktopHost.current.platformName
    val c = remember(g, files, platformName) { BackupController(g, prefs, files, scope, platformName) }
    LaunchedEffect(c) { c.load() }

    SettingGroup("备份与恢复", "BACKUP")
    val pending = c.pending
    if (pending != null) {
        SettingRow("使用此备份覆盖本设备的设置？", note = pendingText(pending), tag = "backup-confirm") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActionWord("取消", { c.cancel() }, enabled = c.busy == null)
                ActionWord("恢复", { c.apply() }, enabled = c.busy == null, danger = true, modifier = Modifier.testTag("backup-apply"))
            }
        }
    }


    val saved = c.webdav
    var open by remember { mutableStateOf(startOpen) }
    SettingRow("WebDAV", note = "设置、弹幕服务器、媒体服务器地址", tag = "backup-dav", onClick = { open = !open }) { ValueChevron(if (saved.complete) "已配置" else "未配置", open) }
    AnimatedVisibility(open, enter = unfoldIn(), exit = unfoldOut()) {
        Column(
            Modifier.fillMaxWidth()
                .drawBehind { drawLine(colors.seal, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), 2.dp.toPx()) }
                .testTag("backup-dav-list"),
        ) { WebDavRows(c) }
    }

    if (files != null) {
        SettingRow("导出到文件", note = "保存为 gugaart-backup.json", tag = "backup-export") {
            ActionWord(if (c.busy == "file-out") "导出中…" else "导出", { c.exportFile() }, enabled = c.busy == null)
        }
        SettingRow("从文件恢复", tag = "backup-import") {
            ActionWord(if (c.busy == "file-in") "读取中…" else "选择文件", { c.importFile() }, enabled = c.busy == null)
        }
    }

    val msg = c.message
    if (msg != null) BasicText(msg, Modifier.padding(top = 10.dp).testTag("backup-message"), style = Guga.note(Guga.type.caption, colors.ink), maxLines = 3)
}


@Composable
private fun WebDavRows(c: BackupController) {
    val colors = Guga.colors
    val saved = c.webdav
    BasicText(
        "备份至所填目录下的 gugaart-backup.json，包含设置、弹幕服务器地址和令牌、TMDB 令牌、媒体服务器地址和用户名",
        Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
        style = Guga.note(Guga.type.caption, colors.dim),
        maxLines = 4,
    )
    var url by remember(saved) { mutableStateOf(saved.url) }
    var user by remember(saved) { mutableStateOf(saved.user) }
    var password by remember(saved) { mutableStateOf(saved.password) }
    val dirty = url != saved.url || user != saved.user || password != saved.password
    InputLine(url, { url = it }, "https://dav.example.com/backup/", Modifier.fillMaxWidth().padding(start = 20.dp), tag = "backup-dav-url")
    InputLine(user, { user = it }, "用户名", Modifier.fillMaxWidth().padding(start = 20.dp), tag = "backup-dav-user")
    InputLine(password, { password = it }, "密码 / 应用密码", Modifier.fillMaxWidth().padding(start = 20.dp), secret = true, tag = "backup-dav-pass")
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        if (dirty) ActionWord("保存", { c.saveWebdav(WebDavConfig(url, user, password)) }, enabled = c.busy == null, modifier = Modifier.testTag("backup-dav-save"))
        ActionWord(if (c.busy == "dav-test") "测试中…" else "测试连接", { c.testWebdav() }, enabled = !dirty && saved.complete && c.busy == null)
    }

    val ready = !dirty && saved.complete && c.busy == null
    FlowRow(Modifier.fillMaxWidth().padding(start = 20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        ActionWord(if (c.busy == "dav-up") "备份中…" else "备份到 WebDAV", { c.upload() }, enabled = ready, modifier = Modifier.testTag("backup-dav-up"))
        ActionWord(if (c.busy == "dav-down") "读取中…" else "从 WebDAV 恢复", { c.download() }, enabled = ready, modifier = Modifier.testTag("backup-dav-down"))
    }
}
