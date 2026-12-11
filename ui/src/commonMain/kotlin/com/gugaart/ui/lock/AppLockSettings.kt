package com.gugaart.ui.lock

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.gugaart.ui.components.OnOff
import com.gugaart.ui.components.Segmented
import com.gugaart.ui.components.SettingGroup
import com.gugaart.ui.components.SettingRow
import com.gugaart.ui.components.ValueChevron
import com.gugaart.ui.data.GugaPrefs
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.tv.system.TvAction
import com.gugaart.ui.tv.system.TvChoice
import com.gugaart.ui.tv.system.TvHead
import com.gugaart.ui.tv.system.TvPick
import com.gugaart.ui.tv.system.TvSetting
import com.gugaart.ui.tv.system.TvToggle

/** 设置 › 账号 › 应用锁（手机 / 电脑）。开 = 设密码；关 = 先输密码。 */
@Composable
fun AppLockGroup() {
    val store = rememberGugaStore()
    val prefs by store.prefs.collectAsState()
    val bio = LocalBiometric.current?.takeIf { it.available() }
    SettingGroup("应用锁", "APP LOCK")
    SettingRow("应用锁", note = "启动时、离开一段时间后要输 4 位密码", tag = "set-appLock") {
        OnOff(prefs.appLock, { on -> AppLock.begin(if (on) LockTask.Set else LockTask.Disable) })
    }
    if (!prefs.appLock) return
    SettingRow("离开多久后上锁", tag = "set-appLockAfter") {
        Segmented(AppLock.AFTER_STEPS.map { it to AppLock.afterLabel(it) }, prefs.appLockAfterMin, { v -> store.update { it.copy(appLockAfterMin = v) } })
    }
    if (bio != null) {
        SettingRow("用${bio.label}解锁", tag = "set-appLockBio") {
            OnOff(prefs.appLockBio, { on -> store.update { it.copy(appLockBio = on) } })
        }
    }
    SettingRow("改密码", tag = "set-appLockChange", onClick = { AppLock.begin(LockTask.Change) }) { ValueChevron(null) }
}

/** 电视：同样几行（电视没有指纹）。 */
fun tvAppLockRows(prefs: GugaPrefs, store: GugaSettingsStore): List<TvSetting> = listOf(
    TvHead("应用锁", "APP LOCK"),
    TvToggle("appLock", "应用锁", "启动时、离开一段时间后要输 4 位密码", prefs.appLock) { on -> AppLock.begin(if (on) LockTask.Set else LockTask.Disable) },
) + if (!prefs.appLock) emptyList() else listOf(
    TvChoice(
        "appLockAfter", "离开多久后上锁", null, AppLock.afterLabel(prefs.appLockAfterMin),
        AppLock.AFTER_STEPS.map { TvPick(AppLock.afterLabel(it)) }, setOf(AppLock.AFTER_STEPS.indexOf(prefs.appLockAfterMin).coerceAtLeast(0)), "LOCK",
    ) { i -> store.update { it.copy(appLockAfterMin = AppLock.AFTER_STEPS[i]) } },
    TvAction("appLockChange", "改密码", null, "改") { AppLock.begin(LockTask.Change) },
)
