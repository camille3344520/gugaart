package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.gugugaga.ds.focus.routeDefault
import com.gugugaga.ds.focus.focusKey
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.nav.Route
import com.gugugaga.app.session.SessionManager
import com.gugugaga.app.settings.GLASS_STRENGTH_MAX
import com.gugugaga.app.settings.GLASS_STRENGTH_MIN
import com.gugugaga.app.settings.PerfPref
import com.gugugaga.app.settings.SETTINGS_GROUPS
import com.gugugaga.app.settings.SettingsSection as Section
import com.gugugaga.app.settings.SubtitleContext
import com.gugugaga.app.settings.ThemePref
import com.gugugaga.app.settings.EPISODE_PAGE_SIZES
import com.gugugaga.app.settings.effectivePerfLabel
import com.gugugaga.app.settings.jsNumberText
import com.gugugaga.app.settings.settingsSubtitle
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.LargeTitleHeader
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.SegmentedControl
import com.gugugaga.ds.components.SettingsGroup
import com.gugugaga.ds.components.SettingsRow
import com.gugugaga.ds.components.SettingsTrailing
import com.gugugaga.ds.components.Slider
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.platformGlassCaps
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.floor
import kotlin.math.roundToInt








@Composable
fun SettingsPage(sectionKey: String?) {
    val section = Section.of(sectionKey)
    if (section == null) SettingsIndex() else SettingsDetail(section)
}

@Composable
private fun SettingsIndex() {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val settings by g.settings.state.collectAsState()
    val ui = settings.uiSettings
    val session by g.session.session.collectAsState()

    val ctx = SubtitleContext(
        settings = settings, theme = ThemePref.Dark, perf = ui.perf,
        account = session?.let { it.userName to it.serverName }, appVersion = g.deps.appVersion,
    )
    Page(Modifier.testTag("settings"), maxWidth = d.r(46f)) {
        if (d.isTv) TvPageHeading("设置", bottom = d.r(1.8f)) else LargeTitleHeader("设置")
        SETTINGS_GROUPS.forEachIndexed { gi, group ->
            if (gi > 0) androidx.compose.foundation.layout.Spacer(Modifier.size(d.space1))
            SettingsGroup(Modifier.padding(bottom = d.space4)) {
                group.forEachIndexed { i, s ->
                    SettingsRow(
                        title = s.title, icon = s.icon, subtitle = settingsSubtitle(s, ctx), first = i == 0,
                        modifier = Modifier.routeDefault(gi == 0 && i == 0).focusKey("settings-row-${s.key}").testTag("settings-row-${s.key}"),
                        onClick = { g.nav.navigate(Route.Settings(s.key)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsDetail(section: Section) {
    val d = GuguTheme.dimens
    Page(Modifier.testTag("settings-${section.key}"), maxWidth = d.r(46f)) {


        if (d.isTv) TvPageHeading(section.title, tvSectionBlurb(section), bottom = d.r(0.6f))
        else if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) DesktopSettingsHeader(section)
        else LargeTitleHeader(section.title)
        when (section) {
            Section.Appearance -> AppearanceSection()
            Section.Interface -> InterfaceSection()
            Section.Playback -> PlaybackSection()
            Section.Danmaku -> DanmakuSection()
            Section.Cache -> CacheSection()
            Section.Extensions -> ExtensionsSection()
            Section.Account -> AccountSection()
            Section.About -> AboutSection()
        }
    }
}




@Composable
internal fun SettingsCard(title: String?, description: String? = null, dividedRows: Boolean = true, content: @Composable () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val rows = remember { SettingRowCounter() }
    Column(Modifier.fillMaxWidth().padding(bottom = if (d.isTv) 18.dp else d.r(1.5f)), verticalArrangement = Arrangement.spacedBy(d.space2)) {
        if (title != null) Text(title, Modifier.padding(horizontal = if (d.isTv) 6.dp else d.space4), style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.Bold)
        SettingsGroup {
            if (d.isTv && dividedRows) {

                TvDividedRows(noteFirst = description != null, modifier = Modifier.padding(horizontal = 20.dp)) {
                    if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textFaint)
                    content()
                }
            } else if (d.isTv) {

                Column(Modifier.fillMaxWidth()) {
                    if (description != null) Text(description, Modifier.padding(horizontal = d.space4, vertical = d.space3), style = GuguTheme.type.caption, color = c.textFaint)
                    content()
                }
            } else Column(Modifier.padding(d.space4), verticalArrangement = Arrangement.spacedBy(d.space4)) {
                if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textFaint)
                androidx.compose.runtime.CompositionLocalProvider(LocalSettingRows provides rows) { content() }
            }
        }
    }
}











@Composable
internal fun SettingRow(
    label: String,
    description: String? = null,
    inline: Boolean = false,
    controlWidth: androidx.compose.ui.unit.Dp? = null,
    value: String? = null,

    controlAtEnd: Boolean = false,
    content: @Composable () -> Unit,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val desktop = d.mode == com.gugugaga.ds.theme.UiMode.Desktop
    if (d.isTv && inline) {

        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space4)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.r(0.15f))) {
                Text(label, weight = FontWeight.SemiBold)
                if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textDim)
            }
            if (value != null) {
                Box(Modifier.width(d.r(13.3f))) { content() }
                Text(value, Modifier.width(d.r(3.6f)), color = c.textDim, weight = FontWeight.SemiBold, align = TextAlign.End, maxLines = 1)
            } else content()
        }
        return
    }
    val title = if (value != null) "$label：$value" else label
    val rows = LocalSettingRows.current
    val first = remember { rows == null || rows.next() == 0 }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (desktop) d.space3 else d.space2)) {
        if ((desktop || d.isPhone) && !first) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.hairline))
            if (d.isPhone) androidx.compose.foundation.layout.Spacer(Modifier.height(d.space1))
        }
        if (d.isPhone && controlAtEnd) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.space4), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.space1)) {
                    Text(title, weight = FontWeight.SemiBold)
                    if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textFaint)
                }
                content()
            }
        } else if (desktop && inline) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.space4), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.space1)) {
                    Text(title, weight = FontWeight.SemiBold)
                    if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textFaint)
                }
                Box(if (controlWidth != null) Modifier.width(controlWidth) else Modifier) { content() }
            }
        } else {

            if (d.isPhone && value != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), weight = FontWeight.SemiBold)
                Text(value, color = c.textDim, weight = FontWeight.SemiBold, maxLines = 1)
            } else Text(title, weight = FontWeight.SemiBold)
            if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textFaint)
            content()
        }
    }
}


internal class SettingRowCounter {
    private var n = 0
    fun next(): Int = n++
}

internal val LocalSettingRows = androidx.compose.runtime.compositionLocalOf<SettingRowCounter?> { null }






@Composable
private fun TvDividedRows(noteFirst: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val hairline = GuguTheme.colors.hairline
    val lines = remember { ArrayList<Float>() }
    Layout(
        content,
        modifier.drawBehind { for (y in lines) drawLine(hairline, Offset(-4.dp.toPx(), y), Offset(size.width + 4.dp.toPx(), y), 1.dp.toPx()) },
    ) { measurables, constraints ->
        val pad = 12.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        lines.clear()
        var y = 0
        var placed = 0
        val ys = IntArray(placeables.size)
        placeables.forEachIndexed { i, p ->
            if (p.height == 0) return@forEachIndexed
            if (placed > 0 && !(noteFirst && placed == 1)) lines += y.toFloat()
            y += pad
            ys[i] = y
            y += p.height + pad
            placed++
        }
        layout(constraints.maxWidth, y) { placeables.forEachIndexed { i, p -> p.placeRelative(0, ys[i]) } }
    }
}


private fun tvSectionBlurb(s: Section): String = when (s) {
    Section.Appearance -> "界面风格"
    Section.Interface -> "首页与详情页的显示方式"
    Section.Playback -> "引擎、字幕和播放行为"
    Section.Danmaku -> "外观、速度和样式"
    Section.Cache -> "图片、弹幕与临时数据"
    Section.Extensions -> "恢复默认设置"
    Section.Account -> "当前账号与已保存的服务器"
    Section.About -> "版本与更新"
}


@Composable
internal fun InfoRow(label: String, value: String?, mono: Boolean = false, tag: String? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Row(
        Modifier.fillMaxWidth().then(if (tag != null) Modifier.testTag(tag) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top,
    ) {
        Text(label, color = c.textDim, modifier = Modifier.padding(end = d.space4))
        Text(value ?: "—", weight = FontWeight.Medium, style = GuguTheme.type.body.let { if (mono) it.copy(fontFamily = FontFamily.Monospace) else it }, maxLines = 3, modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
internal fun TodoNote(task: String, what: String) {
    Text("TODO($task)：$what", style = GuguTheme.type.caption, color = GuguTheme.colors.textFaint, modifier = Modifier.testTag("todo-$task"))
}



@Composable
private fun AppearanceSection() {






    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val strength = settings.uiSettings.glassStrength
    SettingsCard("玻璃") {
        SettingRow("玻璃强度", inline = true, controlWidth = SLIDER_W, value = "${kotlin.math.round(strength * 100).toInt()}%") {
            RangeSlider(
                strength, { g.settings.patch("ui", "glass" to com.gugugaga.app.settings.jsNumber(it)) },
                com.gugugaga.app.settings.GLASS_STRENGTH_MIN, com.gugugaga.app.settings.GLASS_STRENGTH_MAX, 0.05, "set-glass", "玻璃强度",
            )
        }
    }
    SettingsCard("首页") {
        SettingRow("首页样式", inline = true) {
            SegmentedControl(
                listOf(Option(true, "沉浸", tag = "set-homeStyle-immersive"), Option(false, "紧凑", tag = "set-homeStyle-compact")),
                settings.uiSettings.interfacePrefs.homeCarousel, { g.settings.patch("ui", "homeCarousel" to JsonPrimitive(it)) },
                modifier = Modifier.testTag("set-homeStyle"),
            )
        }
    }


}



@Composable
private fun InterfaceSection() {
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val p = settings.uiSettings.interfacePrefs
    SettingsCard("首页", dividedRows = false) {
        SettingsRow("首页轮播图", trailing = SettingsTrailing.Toggle(p.homeCarousel) { g.settings.patch("ui", "homeCarousel" to JsonPrimitive(it)) }, first = true, modifier = Modifier.testTag("set-homeCarousel"))
        SettingsRow("媒体计数", trailing = SettingsTrailing.Toggle(p.mediaCount) { g.settings.patch("ui", "mediaCount" to JsonPrimitive(it)) }, modifier = Modifier.testTag("set-mediaCount"))
        SettingsRow("海报卡片文字居中", trailing = SettingsTrailing.Toggle(p.posterCenter) { g.settings.patch("ui", "posterCenter" to JsonPrimitive(it)) }, modifier = Modifier.testTag("set-posterCenter"))
    }
    SettingsCard("详情页") {
        SettingRow("详情页图片", inline = true) {
            SegmentedControl(listOf(Option("poster", "海报"), Option("backdrop", "横版背景")), p.detailImage, { g.settings.patch("ui", "detailImage" to JsonPrimitive(it)) }, modifier = Modifier.testTag("set-detailImage"))
        }
        SettingRow("单集分页数量") {
            SegmentedControl(EPISODE_PAGE_SIZES.map { Option(it, "每页 $it 集") }, p.episodePageSize, { g.settings.patch("ui", "episodePageSize" to JsonPrimitive(it)) }, modifier = Modifier.testTag("set-episodePageSize"))
        }
    }
    HomeShelvesCard()
}

@Composable
private fun CacheSection() {

    val g = LocalGraph.current
    val scope = rememberCoroutineScope()
    val history = remember { com.gugugaga.app.search.SearchHistoryStore(g.deps.local) }
    var historyCount by remember { mutableStateOf(history.load().size) }

    var imageCache by remember { mutableStateOf<com.gugugaga.app.platform.BlobCacheSize?>(null) }
    var clearingImages by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { imageCache = g.images.diskSize() }
    val cachedPictures = imageCache
    val cachedPicturesBytes = com.gugugaga.app.settings.formatBytes(cachedPictures?.bytes?.toDouble())?.replace(' ', '\u00A0')
    SettingsCard("清理") {
        SettingRow("界面数据缓存", inline = true) {
            GlassButton("清理", { g.queries.clear(); g.toasts.show("已清理界面数据缓存", tone = ToastTone.Success) }, size = ButtonSize.Sm, modifier = Modifier.testTag("cache-clear-queries"))
        }
        SettingRow(
            "图片缓存",
            if (cachedPictures != null && cachedPictures.entries > 0) {
                "已缓存 ${cachedPicturesBytes}（${cachedPictures.entries} 张海报、背景与剧照，最多 256\u00A0MB）。"
            } else {
                "还没有缓存的图片。"
            },
        ) {
            GlassButton(
                "清除",
                {
                    scope.launch {
                        clearingImages = true
                        try {
                            val freed = g.images.clearDisk()
                            imageCache = g.images.diskSize()
                            g.toasts.show(
                                if (freed.entries > 0) "已清除图片缓存（${com.gugugaga.app.settings.formatBytes(freed.bytes.toDouble())}）" else "图片缓存已经是空的",
                                tone = ToastTone.Success,
                            )
                        } finally {
                            clearingImages = false
                        }
                    }
                },
                size = ButtonSize.Sm,
                loading = clearingImages, enabled = (cachedPictures?.entries ?: 0) > 0, modifier = Modifier.testTag("cache-clear-images"),
            )
        }
        SettingRow("搜索历史", if (historyCount > 0) "最近搜索过的 $historyCount 个关键词。" else "还没有搜索记录。", inline = true) {
            GlassButton("清除", { history.clear(); historyCount = 0; g.toasts.show("已清除搜索历史", tone = ToastTone.Success) }, size = ButtonSize.Sm, enabled = historyCount > 0, modifier = Modifier.testTag("cache-clear-search"))
        }
    }
}

@Composable
private fun ExtensionsSection() {
    val g = LocalGraph.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }

    SettingsCard("维护") {
        SettingRow("恢复默认设置", inline = true) {
            GlassButton("恢复默认", { confirm = true }, variant = ButtonVariant.Danger, icon = GuguIcon.RotateCcw, modifier = Modifier.testTag("reset-settings"))
        }
    }
    Dialog(
        open = confirm, onDismiss = { confirm = false }, title = "恢复默认设置？", description = "播放、加速器、弹幕、外观等偏好将恢复为默认值。", narrow = true,
        footer = {
            GlassButton("取消", { confirm = false }, variant = ButtonVariant.Secondary)
            GlassButton("恢复默认", { g.settings.reset(); confirm = false; scope.launch { g.toasts.show("已恢复默认设置", tone = ToastTone.Success) } }, variant = ButtonVariant.Danger, modifier = Modifier.testTag("reset-confirm"))
        },
    )
}

@Composable
private fun AboutSection() {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    SettingsCard(g.deps.productName) {


        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            MascotAvatar(d.r(4.5f), modifier = Modifier.testTag("about-mascot"))
        }
        InfoRow("版本", g.deps.appVersion, tag = "about-version")

        UpdateAboutRow()
        InfoRow("平台", g.deps.platformLabel)
        InfoRow("设备名称", g.deps.identity.device)
        InfoRow("界面模式", when (g.deps.uiMode) { com.gugugaga.ds.theme.UiMode.Phone -> "手机"; com.gugugaga.ds.theme.UiMode.Desktop -> "桌面"; com.gugugaga.ds.theme.UiMode.Tv -> "电视" })
        InfoRow("令牌存储", g.deps.secureMode(), tag = "about-secure")

        InfoRow("设备 ID", g.deps.identity.deviceId.take(8) + "…", mono = true)
        g.session.session.collectAsState().value?.let { InfoRow("服务器", it.serverName) }
        if (g.deps.secureMode() == "plain-fallback") Text("注意：系统安全存储不可用，登录令牌以未加密形式保存在应用私有目录。", style = GuguTheme.type.caption, color = GuguTheme.colors.warning)
    }

    UpdateAutoDownloadCard()
    AboutCapabilities()
}



@Composable
private fun AccountSection() {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val scope = rememberCoroutineScope()
    val session by g.session.session.collectAsState()
    val saved = rememberSavedServers()
    var busyKey by remember { mutableStateOf<String?>(null) }
    var confirmOut by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<com.gugugaga.core.StoredServer?>(null) }
    val s = session


    val info by produceState<Pair<com.gugugaga.core.PublicSystemInfo, Long>?>(null, s?.serverId, s?.userId) {
        val cur = s ?: return@produceState
        try {
            val t0 = currentTimeMillis()
            val i = cur.client.getPublicInfo()
            value = i to (currentTimeMillis() - t0)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            value = null
        }
    }

    if (s != null) {
        SettingsCard("当前账号") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                UserAvatar(s.userName, d.r(3f), picture = s.avatarUrl(192), decorative = true)
                Column(Modifier.weight(1f)) {
                    Text(s.userName, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.testTag("account-name"))
                    Text(s.serverName, color = c.textDim, maxLines = 1, modifier = Modifier.testTag("account-server"))
                }
                Badge("已登录", tone = BadgeTone.Success)
            }
            InfoRow("服务器地址", s.serverUrl, mono = true)
            InfoRow("服务器版本", info?.first?.let { "${it.productName ?: "Emby Server"} ${it.version}" } ?: "读取中…")
            InfoRow("操作系统", info?.first?.operatingSystem)
            InfoRow("连接延迟", info?.second?.let { "$it ms" })
            Row(horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                GlassButton("切换账号 / 服务器", { g.nav.navigate(Route.Login(switch = true)) }, icon = GuguIcon.ArrowLeftRight, modifier = Modifier.testTag("switch-account"))
                GlassButton("退出登录", { confirmOut = true }, variant = ButtonVariant.Danger, icon = GuguIcon.LogOut, modifier = Modifier.testTag("sign-out"))
            }
        }
    }
    SettingsCard("已保存的服务器与账号", "令牌保存在系统安全存储中（${g.deps.secureMode()}）。") {
        if (saved == null) Text("读取中…", color = c.textFaint)
        else if (saved.servers.isEmpty()) Text("没有已保存的账号", color = c.textFaint)
        else SavedAccountsList(
            servers = saved.servers, active = saved.active, busyKey = busyKey,
            onPick = { sv, a ->
                if (saved.active?.serverId == sv.id && saved.active?.userId == a.userId) return@SavedAccountsList
                scope.launch {
                    busyKey = "${sv.id}:${a.userId}"
                    try {
                        g.session.switchAccount(sv.id, a.userId)
                        g.toasts.show("已切换到 ${a.userName}", sv.name, ToastTone.Success)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e is com.gugugaga.core.EmbyException && e.kind == com.gugugaga.core.EmbyException.Kind.Unauthorized) {
                            g.toasts.show("该账号登录已失效", "请重新输入密码", ToastTone.Warning)
                            g.nav.navigate(Route.Login(switch = true, server = apiBaseOf(sv.address), user = a.userName))
                        } else g.toasts.show("切换失败", describeEmbyError(e), ToastTone.Danger)
                    } finally {
                        busyKey = null
                    }
                }
            },
            onPickServer = { sv -> g.nav.navigate(Route.Login(switch = true, server = apiBaseOf(sv.address))) },
            onForgetAccount = { sv, a -> g.session.forgetAccount(sv.id, a.userId) },
            onForgetServer = { sv -> g.session.forgetServer(sv.id) },
            onEdit = { editing = it },
        )
        GlassButton("添加账号", { g.nav.navigate(Route.Login(switch = true)) }, icon = GuguIcon.Plus, modifier = Modifier.testTag("add-account"))
    }
    ServerEditDialog(editing) { editing = null }
    Dialog(
        open = confirmOut, onDismiss = { if (!busy) confirmOut = false }, title = "退出登录？", description = "将在服务器上注销本设备的登录令牌，并从本机移除该账号。", narrow = true,
        footer = {
            GlassButton("取消", { confirmOut = false }, variant = ButtonVariant.Secondary, enabled = !busy)
            GlassButton("退出登录", {
                scope.launch {
                    busy = true
                    try { g.session.signOut() } finally { busy = false; confirmOut = false }
                }
            }, variant = ButtonVariant.Prominent, loading = busy, modifier = Modifier.testTag("sign-out-confirm"))
        },
    )
}
