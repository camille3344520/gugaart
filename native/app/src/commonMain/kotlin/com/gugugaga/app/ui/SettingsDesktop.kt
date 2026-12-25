package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugugaga.app.settings.SettingsSection
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.theme.GuguTheme






private fun blurb(section: SettingsSection): String = when (section) {
    SettingsSection.Appearance -> "主题与界面外观"
    SettingsSection.Interface -> "首页与详情页的显示方式"
    SettingsSection.Playback -> "引擎、画质和自动播放"
    SettingsSection.Danmaku -> "弹幕的来源、样式和性能"
    SettingsSection.Cache -> "清理本机的缓存数据"
    SettingsSection.Extensions -> "恢复默认设置"
    SettingsSection.Account -> "当前账号与已保存的服务器"
    SettingsSection.About -> "版本、更新与运行环境"
}

@Composable
internal fun DesktopSettingsHeader(section: SettingsSection) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Column(
        Modifier.fillMaxWidth().heightIn(min = d.r(3.5f)).padding(top = d.space4, bottom = d.r(1.25f)).testTag("settings-header"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            section.title, weight = FontWeight.Bold, size = remSp(2f), maxLines = 1,
            style = GuguTheme.type.heading.copy(letterSpacing = (-0.02f).em, lineHeight = 1.2f.em),
        )
        Text(blurb(section), style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
    }
}
