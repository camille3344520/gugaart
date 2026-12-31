package com.gugaart.ui.tv.system

import com.gugaart.ui.data.librariesOf
import com.gugaart.ui.data.withLibraries
import com.gugaart.ui.data.publicLibraries
import com.gugaart.ui.tv.TvSidePanel
import com.gugugaga.app.settings.danmakuPrefs
import com.gugaart.ui.update.updater
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.data.GugaSettingsStore
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.settings.GugaSection
import com.gugaart.ui.screens.settings.LocalGugaSettings
import com.gugaart.ui.screens.settings.SettingsPart
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugaart.ui.tv.detail.TvOption
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon


private const val ROWS_FULL = 816
private const val ROWS_ROOM = 760
private const val PICKS_VISIBLE = 8


private const val PICKS_VISIBLE_WITH_PREVIEW = 5





fun windowStart(focus: Int, total: Int, visible: Int, next: Int = focus): Int =
    if (total <= visible) 0 else maxOf(focus - visible + 3, next - visible + 1).coerceIn(0, total - visible)






fun rowsWindow(heights: List<Int>, focus: Int, next: Int, full: Int, room: Int, prev: Int = focus): IntRange {
    if (heights.isEmpty()) return IntRange.EMPTY
    if (heights.sum() <= full) return heights.indices
    var end = maxOf(next, minOf(focus + 2, heights.lastIndex))
    while (end > next && (prev..end).sumOf { heights[it] } > room) end--
    var used = (0..end).sumOf { heights[it] }
    var first = 0
    while (first < prev && used > room) used -= heights[first++]
    var last = end
    while (last < heights.lastIndex && used + heights[last + 1] <= room) used += heights[++last]
    return first..last
}






@Composable
fun TvSettings(section: String?, today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val preset = LocalPreset.current
    val back = LocalBackDispatcher.current
    val groups = remember { TvGroups() }
    val store = LocalGugaSettings.current ?: remember(g) { GugaSettingsStore(g.deps.local) }
    val prefs by store.prefs.collectAsState()
    val settings by g.settings.state.collectAsState()
    val status by g.updater.status.collectAsState()


    val openLicenses = section == com.gugaart.ui.screens.settings.OpenSourceLicenses.KEY

    var current by rememberSaveable(stateSaver = Saver({ it.key }, { GugaSection.of(it) })) { mutableStateOf(GugaSection.of(section) ?: GugaSection.Account) }
    var lastRow by rememberSaveable { mutableStateOf<String?>(null) }
    val restore = remember { lastRow }
    var rowsDefault by remember { mutableStateOf(restore) }

    var sub by remember { mutableStateOf(TV_BACKUP.takeIf { section == SettingsPart.BACKUP && restore == null }) }
    var diagOpen by remember { mutableStateOf(section == SettingsPart.DIAGNOSTICS || preset.state == "diag") }
    var queriesCleared by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(preset.state?.takeIf { it.startsWith("pick:") }?.removePrefix("pick:") ?: TV_LICENSES.takeIf { openLicenses }) }
    var confirming by remember { mutableStateOf<String?>(null) }
    var ran by remember { mutableStateOf<String?>(null) }

    val secrets by g.secrets.state.collectAsState()
    LaunchedEffect(Unit) { g.secrets.load() }

    val dmServers by com.gugaart.ui.danmaku.DanmakuServers.state.collectAsState()
    LaunchedEffect(Unit) {
        com.gugaart.ui.danmaku.DanmakuServers.bind(g.deps.secure, g.deps.debug.defaultSecrets?.danmakuApiUrl)
        com.gugaart.ui.danmaku.DanmakuServers.load()
    }

    val backupScope = androidx.compose.runtime.rememberCoroutineScope()
    val backupFiles = com.gugaart.ui.backup.LocalBackupFiles.current
    val backup = remember(g, backupFiles) { com.gugaart.ui.backup.BackupController(g, store, backupFiles, backupScope) }
    LaunchedEffect(backup) { backup.load() }

    LaunchedEffect(Unit) { com.gugaart.ui.trakt.TraktService.bind(g) }
    val traktState by com.gugaart.ui.trakt.TraktService.state.collectAsState()
    val traktPrefs by com.gugaart.ui.trakt.TraktService.prefs.collectAsState()
    val traktSync by com.gugaart.ui.trakt.TraktService.syncMessage.collectAsState()
    val traktMark by com.gugaart.ui.trakt.TraktService.lastMark.collectAsState()
    val traktCalendar = com.gugaart.ui.components.rememberTraktCalendar()
    var traktJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var traktMessage by remember { mutableStateOf<String?>(null) }
    val trakt = TvTrakt(
        traktState, traktPrefs, traktSync, traktMessage,
        connect = { traktMessage = null; traktJob = backupScope.launch { traktMessage = com.gugaart.ui.trakt.TraktService.connect() } },
        cancel = { traktJob?.cancel(); traktJob = null },
        disconnect = { backupScope.launch { com.gugaart.ui.trakt.TraktService.disconnect() } },
        setPrefs = { com.gugaart.ui.trakt.TraktService.setPrefs(g.deps.local, it) },
        sync = { g.session.session.value?.client?.let { c -> backupScope.launch { com.gugaart.ui.trakt.TraktService.syncToEmby(c) } } },
        calendar = traktCalendar.second,
        openSeries = { id -> g.nav.navigate(com.gugugaga.app.nav.Route.Item(id)) },
        lastMark = traktMark,
    )

    val styleFonts = com.gugaart.ui.player.rememberStyleFonts()
    val fontStates by styleFonts.states.collectAsState()
    val importedStore = com.gugaart.ui.screens.settings.rememberImportedFonts()
    val imported by importedStore.state.collectAsState()
    val fontScope = androidx.compose.runtime.rememberCoroutineScope()
    val fonts = remember(prefs, settings, fontStates, imported) {
        val prefetch: (com.gugaart.ui.data.StyleFont) -> Unit = { f -> fontScope.launch { styleFonts.ensure(f) } }
        com.gugaart.ui.tv.system.TvFontChoices(
            subtitle = com.gugaart.ui.data.subtitleFontChoices(prefs.subStyle.font, imported, fontStates, { id -> store.update { it.copy(subStyle = it.subStyle.copy(font = id)) } }, prefetch),
            danmaku = com.gugaart.ui.data.danmakuFontChoices(
                settings.danmakuPrefs.render.font, prefs.danmakuFont, imported, fontStates,
                setUpstream = { f ->
                    val cur = ((g.settings.value["danmaku"] as? kotlinx.serialization.json.JsonObject)?.get("render") as? kotlinx.serialization.json.JsonObject) ?: kotlinx.serialization.json.JsonObject(emptyMap())
                    g.settings.patch("danmaku", "render" to kotlinx.serialization.json.JsonObject(LinkedHashMap(cur).also { it["font"] = kotlinx.serialization.json.JsonPrimitive(f.id) }))
                },
                setExtra = { id -> store.update { it.copy(danmakuFont = id) } },
                selectImported = importedStore::select,
                prefetch = prefetch,
            ),
            subtitleStatus = com.gugaart.ui.screens.settings.subtitleFontStatus(prefs.subStyle.styleFont, prefs.subStyle.styleFont?.let { fontStates[it] }, styleFonts.available),
        )
    }

    val serverSwitcher = com.gugaart.ui.servers.currentServerSwitcher()
    val otherStore = com.gugaart.ui.servers.currentOtherServersPrefs(serverSwitcher)
    val otherPrefs by otherStore.prefs.collectAsState()
    val savedServers by serverSwitcher.entries.collectAsState()

    androidx.compose.runtime.LaunchedEffect(Unit) { com.gugaart.ui.subtitle.AiConfigState.ensure(g.deps.secure) }
    val aiConfig = com.gugaart.ui.subtitle.AiConfigState.config
    val aiTest = com.gugaart.ui.tv.system.TvAiTest.message to com.gugaart.ui.tv.system.TvAiTest.busy

    var images by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var comments by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    val history = remember(g) { com.gugugaga.app.search.SearchHistoryStore(g.deps.local) }
    var historyCount by remember { mutableStateOf(history.load().size) }
    LaunchedEffect(g) {
        images = g.images.diskSize().let { it.entries to it.bytes }
        comments = g.danmaku.commentCacheSize()?.let { it.entries to it.bytes } ?: (0 to 0L)
    }
    val caches = TvCaches(
        images, comments, historyCount,
        clearImages = { backupScope.launch { images = g.images.clearDisk().let { it.entries to it.bytes } } },
        clearComments = { backupScope.launch { comments = g.danmaku.clearCommentCache()?.let { it.entries to it.bytes } ?: (0 to 0L) } },
        clearHistory = { history.clear(); historyCount = 0 },
    )

    val session by g.session.session.collectAsState()
    val source = com.gugaart.ui.tvbox.TvBoxHub.active
    val sites = com.gugaart.ui.tvbox.TvBoxHub.config(source?.id)?.sites?.size
    val hasServer = session != null || savedServers.isNotEmpty()
    val sources = if (!com.gugaart.tvbox.TvBoxFeature.enabled) null else TvSources(
        source?.name, sites, session?.serverName ?: savedServers.firstOrNull()?.let { com.gugaart.ui.servers.serverTitle(it) },
        openServers = { com.gugaart.ui.tv.TvServerPanel.show(g.focus.lastFocusedPress) },
        openSites = { g.nav.navigate(com.gugugaga.app.nav.Route.Settings(com.gugaart.ui.screens.settings.SETTINGS_SITES)) },
        openEmby = { if (hasServer) com.gugaart.ui.tv.TvServerPanel.show(g.focus.lastFocusedPress) else g.nav.navigate(com.gugugaga.app.nav.Route.Login(switch = true)) },
    )

    var dmFirst by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(dmServers == null) { if (dmFirst == null) dmFirst = dmServers?.isEmpty() }
    val serverFirst = dmFirst ?: (dmServers?.isEmpty() == true)

    val privateLibs = com.gugaart.ui.lock.rememberPrivateLibraries(session?.client, sub == com.gugaart.ui.lock.TV_PRIVATE)

    val libraryPref = prefs.librariesOf(session?.client)
    val libraryList = if (current == GugaSection.Appearance && session != null) com.gugaart.ui.data.rememberLoad("settings-libraries") { c -> c.publicLibraries(com.gugaart.ui.data.loadLibraryViews(c)) } else null
    val rows = remember(libraryPref, libraryList?.value, libraryList?.error, com.gugaart.ui.data.Privacy.stamp(), privateLibs.list, privateLibs.error, current, sub, session, source, sites, images, comments, historyCount, serverFirst, settings, prefs, status, secrets, dmServers, backup.webdav, backup.pending, backup.message, backup.busy, traktState, traktPrefs, traktSync, traktMessage, traktMark, traktCalendar.second, fonts, otherPrefs, savedServers, diagOpen, queriesCleared, aiConfig, aiTest) {
        if (sub == TV_BACKUP) tvBackupRows(backup) else if (sub == TV_BLOCK_WORDS) tvBlockWordRows(settings, g) else if (sub == com.gugaart.ui.lock.TV_PRIVATE) com.gugaart.ui.lock.tvPrivateLibraryRows(g, session?.client, privateLibs) else tvSettingRows(
            current, settings, prefs, g, store, secrets,
            saveSecret = { tmdb, dm -> g.scope.launch { g.secrets.save(tmdbToken = tmdb, danmakuApiUrl = dm) } },
            danmakuServers = dmServers?.map { it.url },
            backup = backup,
            trakt = trakt,
            fonts = fonts,
            otherServers = TvOtherServers(savedServers, otherPrefs, otherStore::setEnabled, otherStore::setIncluded),
            sources = sources,
            caches = caches,
            danmakuServerFirst = serverFirst,
            saveDanmakuServers = { urls ->
                g.scope.launch {
                    com.gugaart.ui.danmaku.DanmakuServers.save(urls)
                    g.secrets.load()
                }
            },
            diagOpen = diagOpen,
            libraries = session?.client?.let { client ->
                TvLibraries(libraryList?.value, libraryList?.error, libraryPref, { libraryList?.retry() }) { next ->
                    store.update { it.withLibraries(client, next) }
                    com.gugaart.ui.screens.home.CoverDeck.requestNew()
                }
            },
            queriesCleared = queriesCleared,
            onToggleDiag = { diagOpen = !diagOpen },
            onClearQueries = { queriesCleared = true },
        )
    }
    val focusRows = rows.filter { it.focusable }
    val picked = rows.firstOrNull { it.id == picker } as? TvChoice
    val panel = rows.firstOrNull { it.id == picker } as? TvPanel


    val ordering = rows.firstOrNull { it.id == picker } as? TvOrder
    var order by remember(ordering?.items) { mutableStateOf(ordering?.items?.map { it.first }.orEmpty()) }
    var held by remember(picker) { mutableStateOf<String?>(null) }

    groups.intercept = if (ordering != null && held != null) { dir ->
        if (dir == TvDir.Up || dir == TvDir.Down) held?.let { order = tvMoved(order, it, dir == TvDir.Down) }
        true
    } else null


    var editing by remember { mutableStateOf(preset.state?.takeIf { it.startsWith("edit:") }?.removePrefix("edit:")) }
    val edit = rows.firstOrNull { it.id == editing } as? TvText
    var draft by remember(editing) { mutableStateOf(edit?.value.orEmpty()) }
    var typing by remember(editing) { mutableStateOf(editing != null) }
    var reveal by remember(editing) { mutableStateOf(false) }
    var edited by remember { mutableStateOf(false) }


    val cur = groups.current
    LaunchedEffect(cur) {
        if (cur?.startsWith("sec-") == true) {
            lastRow = null
            GugaSection.entries.firstOrNull { "sec-${it.key}" == cur }?.let { if (it != current) { current = it; sub = null; rowsDefault = null; groups.forget("rows"); confirming = null } }
        }
        if (cur?.startsWith("row-") == true) {
            if (sub == null) lastRow = cur
            if (cur != "row-$confirming") confirming = null
        }
    }

    var follow by remember { mutableStateOf(false) }
    fun openSub(id: String?) {
        rowsDefault = if (id == null) sub?.let { "row-$it" } else null
        sub = id
        follow = true
        groups.forget("rows")
    }
    LaunchedEffect(com.gugaart.ui.lock.PrivateGate.open) { if (!com.gugaart.ui.lock.PrivateGate.open && sub == com.gugaart.ui.lock.TV_PRIVATE) openSub(null) }

    LaunchedEffect(sub) {
        if (follow) {
            follow = false
            groups.enterWhenReady("rows", g.focus)
        }
    }

    LaunchedEffect(privateLibs.list == null, privateLibs.error == null) {
        if (sub == com.gugaart.ui.lock.TV_PRIVATE) {
            groups.forget("rows")
            groups.enterWhenReady("rows", g.focus)
        }
    }

    LaunchedEffect(rows, ran) {
        if (ran != null && rows.none { it.id == ran }) {
            rows.lastOrNull { it.focusable }?.let { "row-${it.id}" }?.let { to ->
                rowsDefault = to
                groups.forget("rows")
                for (i in 0 until 40) {
                    if (g.focus.request(to)) break
                    kotlinx.coroutines.delay(25)
                }
            }
            ran = null
        }
    }

    fun openPicker(id: String) {
        groups.forget("picker")
        picker = id
    }
    fun closePicker() {
        val id = picker
        picker = null
        if (id != null) g.focus.request("row-$id")
    }
    groups.edge = { from, dir ->
        when {
            from == "sections" -> if (dir == TvDir.Right && groups.has("rows")) "rows" else if (dir == TvDir.Left) null else TvGroups.STAY
            from == "rows" -> if (dir != TvDir.Left) TvGroups.STAY else if (sub == null) "sections" else {
                openSub(null)
                TvGroups.STAY
            }
            from == TvSettingsEdit.FIELD -> if (dir == TvDir.Down) TvSettingsEdit.ACTIONS else TvGroups.STAY
            from == TvSettingsEdit.ACTIONS -> {

                if (dir == TvDir.Up) typing = true
                TvGroups.STAY
            }
            else -> {
                if (dir == TvDir.Left) closePicker()
                TvGroups.STAY
            }
        }
    }
    DisposableEffect(picker != null, held != null, editing != null, sub != null) {
        val un = when {

            editing != null -> back.push { editing = null; true }

            held != null -> back.push {
                held = null
                order = ordering?.items?.map { it.first }.orEmpty()
                true
            }
            picker != null -> back.push { closePicker(); true }

            sub != null -> back.push { (groups.currentGroup == "rows").also { if (it) openSub(null) } }
            else -> null
        }
        onDispose { un?.invoke() }
    }
    LaunchedEffect(picker) { if (picker != null) groups.enterWhenReady("picker", g.focus) }
    LaunchedEffect(editing) {
        if (editing != null) {
            edited = true
            groups.forget(TvSettingsEdit.ACTIONS)
        } else if (edited) {

            TvSettingsEdit.typing = false
            groups.enterWhenReady("rows", g.focus)
        }
    }

    TvGroupsRoot(groups, Modifier.testTag("tv-settings-${current.key}")) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader("设置", today = today)
            if (edit != null) {

                groups.remove("sections")
                groups.remove("rows")
                TvSettingsEditPane(
                    "${current.title} · ${edit.label}",
                    edit,
                    draft,
                    onDraft = { draft = it },
                    typing = typing,
                    onTyping = { typing = it },
                    reveal = reveal,
                    onReveal = { reveal = !reveal },
                    onSave = {
                        edit.write(draft.trim())
                        editing = null
                    },
                    groups = groups,
                    focus = g.focus,
                )
            } else Row(Modifier.fillMaxSize().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 26.dp)) {

                TvGroup("sections", GugaSection.entries.map { "sec-${it.key}" }, horizontal = false, default = "sec-${current.key}")
                Column(Modifier.width(440.dp)) {
                    for (s in GugaSection.entries) {
                        val on = s == current
                        TvBlockFocus(
                            "sec-${s.key}",
                            { groups.enter("rows", g.focus) },
                            Modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
                            label = s.title,
                            default = on && panel == null && focusRows.none { "row-${it.id}" == restore },
                        ) { focused ->
                            val ink = if (focused) colors.onInk else if (on) colors.spot else colors.ink
                            Row(Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                                BasicText(s.number, Modifier.width(64.dp), style = Guga.numeral(25.sp, if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot), maxLines = 1)
                                BasicText(s.title, Modifier.weight(1f), style = Guga.song(30.sp, FontWeight.Bold, ink), maxLines = 1)
                                Icon(GuguIcon.ChevronRight, ink.copy(alpha = if (on) 1f else 0.5f), 26.dp)
                            }
                        }
                    }
                }
                Spacer(Modifier.width(84.dp))

                Column(Modifier.weight(1f).padding(end = if (picked != null || ordering != null || panel != null) 604.dp else 0.dp)) {
                    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        BasicText(current.number, style = Guga.numeral(36.sp, colors.spot), maxLines = 1)
                        BasicText(sub?.let { tvSubTitle(it).first } ?: current.title, style = Guga.song(38.sp, FontWeight.Black), maxLines = 1)
                        BasicText(sub?.let { tvSubTitle(it).second } ?: current.english, Modifier.padding(top = 10.dp), style = Guga.numeral(20.sp, colors.spot, letterSpacing = androidx.compose.ui.unit.TextUnit(0.24f, androidx.compose.ui.unit.TextUnitType.Em)), maxLines = 1)
                        Box(Modifier.weight(1f).height(1.dp).background(colors.line))

                        if (picked == null && ordering == null && panel == null) BasicText(if (sub == TV_BLOCK_WORDS) (focusRows.size - 1).takeIf { it > 0 }?.let { "$it 个词" }.orEmpty() else "${focusRows.size} 项", style = Guga.note(23.sp, colors.dim), maxLines = 1)
                    }
                    TvGroup("rows", focusRows.map { "row-${it.id}" }, horizontal = false, default = rowsDefault)

                    val focusAt = rows.indexOfFirst { "row-${it.id}" == (groups.lastOf("rows") ?: rowsDefault) }.coerceAtLeast(0)
                    val window = rowsWindow(rows.map { it.height }, focusAt, rows.indices.firstOrNull { it > focusAt && rows[it].focusable } ?: focusAt, ROWS_FULL, ROWS_ROOM)


                    for (r in rows.slice(window)) key(r.id) {
                        when (r) {
                            is TvHead -> Row(Modifier.fillMaxWidth().height(r.height.dp).padding(start = 26.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                BasicText(r.label, style = Guga.song(24.sp, FontWeight.Black, colors.dim), maxLines = 1)
                                BasicText(r.english, style = Guga.numeral(18.sp, colors.spot), maxLines = 1)
                            }
                            else -> TvSettingLine(r, confirming == r.id, open = picker == r.id, default = "row-${r.id}" == restore) {
                                when (r) {
                                    is TvToggle -> r.set(!r.on)
                                    is TvChoice, is TvOrder, is TvPanel -> openPicker(r.id)
                                    is TvText -> editing = r.id
                                    is TvLink -> r.run()
                                    is TvSub -> if (r.id == com.gugaart.ui.lock.TV_PRIVATE) com.gugaart.ui.lock.PrivateGate.ask(prefs.appLock) { openSub(r.id) } else openSub(r.id)
                                    is TvAction -> if (r.confirm != null && confirming != r.id) confirming = r.id else {
                                        confirming = null
                                        ran = r.id
                                        r.run()
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                    val below = rows.drop(window.last + 1).count { it.focusable }
                    if (below > 0) BasicText("⌄ 下方还有 $below 项", Modifier.padding(start = 26.dp, top = 12.dp), style = Guga.song(22.sp, color = colors.faint), maxLines = 1)
                }
            }
        }

        TvSidePanel(picked != null || panel != null || ordering != null) { if (picked != null) {
            Column(Modifier.fillMaxSize().padding(start = 48.dp, end = TvSpec.RIGHT, top = 150.dp).testTag("tv-settings-picker")) {

                TvSecHead(picked.label, picked.english, Modifier.padding(bottom = if (picked.preview == null) TvDetailSpec.SIDE_HEAD_AIR else 0.dp))
                val keys = picked.options.indices.map { "pick-$it" }

                val firstPick = picked.selected.filter { !picked.options[it].locked }.minOrNull() ?: picked.options.indices.firstOrNull { !picked.options[it].locked } ?: 0
                TvGroup("picker", keys, horizontal = false, default = "pick-$firstPick")
                val at = keys.indexOf(groups.lastOf("picker") ?: "pick-$firstPick").coerceAtLeast(0)

                val preview = picked.preview?.invoke(at)
                if (preview != null) {
                    com.gugaart.ui.screens.settings.SubtitlePreview(
                        preview, com.gugaart.ui.player.rememberChoiceFamily(preview.font), Modifier.padding(top = 8.dp, bottom = 18.dp),
                        height = com.gugaart.ui.theme.SubtitlePreviewSpec.TV_HEIGHT, text = com.gugaart.ui.theme.SubtitlePreviewSpec.TV_TEXT,
                    )
                }
                val visible = if (preview != null) PICKS_VISIBLE_WITH_PREVIEW else PICKS_VISIBLE
                val first = windowStart(at, keys.size, visible)
                for (i in first until minOf(keys.size, first + visible)) key(keys[i]) {
                    val o = picked.options[i]
                    TvOption(keys[i], o.label, o.note.orEmpty(), i in picked.selected, dim = o.locked, tags = o.tag?.let { t -> { focused -> com.gugaart.ui.components.OutlineTag(t, 18.sp, 2.dp, if (focused) colors.onInk else colors.dim, Modifier.padding(start = 12.dp)) } }) {
                        picked.pick(i)
                        if (!picked.multi) closePicker()
                    }
                }
            }
        } else if (panel != null) {

            TvLicensesPanel(groups)
        } else if (ordering != null) {

            Column(Modifier.fillMaxSize().padding(start = 48.dp, end = TvSpec.RIGHT, top = 150.dp).testTag("tv-settings-order")) {
                TvSecHead(ordering.label, ordering.english, Modifier.padding(bottom = TvDetailSpec.SIDE_HEAD_AIR))
                val names = ordering.items.toMap()
                val reset = ordering.reset
                TvGroup("picker", order.map { "ord-$it" } + listOfNotNull("ord-reset".takeIf { reset != null }), horizontal = false)
                for ((i, id) in order.withIndex()) key(id) {
                    TvOrderRow("ord-$id", i + 1, names[id] ?: id, held == id) {
                        if (held == id) {
                            held = null
                            ordering.write(order)
                        } else held = id
                    }
                }
                if (reset != null) TvOption("ord-reset", "恢复默认顺序", "", false) {
                    held = null
                    reset()
                }

            }
        } }
        if (picked == null && panel == null && ordering == null) groups.remove("picker")
    }
}


@Composable
private fun TvOrderRow(key: String, number: Int, label: String, held: Boolean, onOk: () -> Unit) {
    val colors = Guga.colors
    TvBlockFocus(
        key, onOk,
        Modifier.fillMaxWidth().drawBehind {
            drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            if (held) drawRect(colors.seal, Offset(-14.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(8.dp.toPx(), size.height))
        }.testTag(if (held) "tv-order-row-held" else "tv-order-row"),
        label = label,
        kind = com.gugaart.ui.tv.TvFocusKind.Row,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(Modifier.fillMaxWidth().height(74.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(if (number < 10) "0$number" else "$number", Modifier.width(60.dp), style = Guga.numeral(28.sp, if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.spot), maxLines = 1)
            BasicText(label, Modifier.weight(1f), style = Guga.song(29.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (held) BasicText("↕ 移动中", style = Guga.song(23.sp, FontWeight.Bold, if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.seal), maxLines = 1)
        }
    }
}


@Composable
private fun TvSettingLine(r: TvSetting, confirming: Boolean, open: Boolean, default: Boolean, onOk: () -> Unit) {
    val colors = Guga.colors
    val body: @Composable (Boolean) -> Unit = { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        val soft = if (focused) colors.onInk.copy(alpha = 0.7f) else colors.faint
        Row(Modifier.fillMaxWidth().height(r.height.dp).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(r.label, style = Guga.song(29.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val note = if (confirming && r is TvAction) r.confirm else r.note
                if (!note.isNullOrEmpty()) BasicText(note, style = Guga.song(22.sp, color = if (confirming) (if (focused) com.gugaart.ui.theme.GugaColors.SEAL_ON_INK else colors.seal) else soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(30.dp))
            when (r) {
                is TvToggle -> Box(Modifier.width(58.dp).height(30.dp).border(2.dp, ink).testTag(if (r.on) "tv-switch-on" else "tv-switch-off")) {
                    Box(Modifier.align(if (r.on) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 3.dp).size(20.dp).background(ink.copy(alpha = if (r.on) 1f else 0.4f)))
                }
                is TvChoice -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BasicText(r.value, style = Guga.song(26.sp, color = if (focused) colors.onInk else colors.dim), maxLines = 1)
                    Icon(if (open) GuguIcon.ChevronRight else GuguIcon.ChevronDown, ink.copy(alpha = 0.6f), 26.dp)
                }
                is TvAction -> BasicText(r.value, style = Guga.song(26.sp, FontWeight.Bold, if (focused) colors.onInk else colors.spot), maxLines = 1)
                is TvPanel -> BasicText(r.value, style = Guga.song(26.sp, FontWeight.Bold, if (focused) colors.onInk else colors.spot), maxLines = 1)
                is TvLink, is TvSub -> Row(Modifier.widthIn(max = 420.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BasicText(if (r is TvLink) r.value else (r as TvSub).value, Modifier.weight(1f, fill = false), style = Guga.song(26.sp, color = if (focused) colors.onInk else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(GuguIcon.ChevronRight, ink.copy(alpha = 0.6f), 26.dp)
                }
                is TvOrder -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BasicText("${r.items.size} 项", style = Guga.song(26.sp, color = if (focused) colors.onInk else colors.dim), maxLines = 1)
                    Icon(if (open) GuguIcon.ChevronRight else GuguIcon.ChevronDown, ink.copy(alpha = 0.6f), 26.dp)
                }
                is TvText -> Row(Modifier.widthIn(max = 420.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {

                    BasicText(if (r.secret) tvSecretSummary(r.value) else r.value.ifEmpty { if (r.words) "" else "未配置" }, Modifier.weight(1f, fill = false), style = Guga.song(26.sp, color = if (focused) colors.onInk else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(GuguIcon.ChevronRight, ink.copy(alpha = 0.6f), 26.dp)
                }

                is TvInfo -> if (r.value != null || r.note == null) BasicText(r.value ?: "—", style = Guga.song(26.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else -> Unit
            }
        }
    }
    val line = Modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
    if (r.focusable) TvBlockFocus("row-${r.id}", onOk, line, label = r.label, default = default) { body(it) } else Box(line) { body(false) }
}


private sealed interface TvLicenseItem {
    val key: String
    data class Head(override val key: String, val title: String, val english: String) : TvLicenseItem
    data class Note(override val key: String, val text: String) : TvLicenseItem
    data class Line(override val key: String, val entry: com.gugaart.ui.screens.settings.LicenseEntry) : TvLicenseItem
}


private object TvLicenseSpec {




    const val LINES = 3
    const val LICENSE_LINES = 2
    const val ENTRY_NOTE_LINES = 12
    const val NOTE_LINES = 3

    val INSET = 22.dp
    val ROW_AIR = 10.dp
    val ROW_MIN = 84.dp
    val LINE_AIR = 2.dp


    val HEAD = 70.dp
    val HEAD_AIR = 14.dp
    val NOTE_TOP = 8.dp
    val NOTE_BOTTOM = 6.dp
}


private class TvLicenseStyles(val name: TextStyle, val license: TextStyle, val note: TextStyle, val groupNote: TextStyle) {
    override fun equals(other: Any?) = other is TvLicenseStyles && name == other.name && license == other.license && note == other.note && groupNote == other.groupNote
    override fun hashCode() = name.hashCode() + 31 * note.hashCode()
}


@Composable
private fun licenseHeights(items: List<TvLicenseItem>, styles: TvLicenseStyles, width: androidx.compose.ui.unit.Dp): List<Int> {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    return remember(items, styles, width, density, measurer) {
        with(density) {
            fun tall(text: String, style: TextStyle, lines: Int) =
                measurer.measure(text, style, TextOverflow.Ellipsis, maxLines = lines, constraints = Constraints(maxWidth = (width - TvLicenseSpec.INSET * 2).roundToPx())).size.height.toDp()
            items.map { item ->
                val h = when (item) {
                    is TvLicenseItem.Head -> TvLicenseSpec.HEAD
                    is TvLicenseItem.Note -> tall(item.text, styles.groupNote, TvLicenseSpec.NOTE_LINES) + TvLicenseSpec.NOTE_TOP + TvLicenseSpec.NOTE_BOTTOM
                    is TvLicenseItem.Line -> maxOf(
                        TvLicenseSpec.ROW_MIN,
                        tall(item.entry.name, styles.name, TvLicenseSpec.LINES) + TvLicenseSpec.LINE_AIR + tall(item.entry.license, styles.license, TvLicenseSpec.LICENSE_LINES) +
                            (item.entry.note?.let { TvLicenseSpec.LINE_AIR + tall(it, styles.note, TvLicenseSpec.ENTRY_NOTE_LINES) } ?: 0.dp) + TvLicenseSpec.ROW_AIR * 2,
                    )
                }
                kotlin.math.ceil(h.value).toInt()
            }
        }
    }
}





@Composable
private fun TvLicensesPanel(groups: TvGroups) {
    val colors = Guga.colors
    val styles = TvLicenseStyles(
        name = Guga.song(27.sp, FontWeight.Bold),
        license = Guga.note(23.sp),
        note = Guga.song(20.sp),
        groupNote = Guga.song(21.sp, color = colors.faint, lineHeight = 32.sp),
    )
    val (platform, list) = com.gugaart.ui.screens.settings.rememberLicenses()
    val items = remember(list) {
        buildList<TvLicenseItem> {
            list.forEachIndexed { gi, group ->
                add(TvLicenseItem.Head("lic-h$gi", group.title, group.english))
                group.note?.let { add(TvLicenseItem.Note("lic-n$gi", it)) }
                group.entries.forEachIndexed { i, e -> add(TvLicenseItem.Line("lic-$gi-$i", e)) }
            }
        }
    }
    val keys = items.filterIsInstance<TvLicenseItem.Line>().map { it.key }
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = TvSpec.RIGHT, top = 150.dp).testTag("tv-settings-licenses")) {
        TvSecHead("开源许可", "LICENSES")
        TvGroup("picker", keys, horizontal = false, default = keys.firstOrNull())
        val focusKey = groups.lastOf("picker") ?: keys.firstOrNull()
        val at = items.indexOfFirst { it.key == focusKey }.coerceAtLeast(0)
        val next = items.indices.firstOrNull { it > at && items[it] is TvLicenseItem.Line } ?: at
        val prev = items.indices.lastOrNull { it < at && items[it] is TvLicenseItem.Line } ?: at

        val heights = licenseHeights(items, styles, 1920.dp - com.gugaart.ui.tv.detail.TvDetailSpec.SIDE_LEFT - 48.dp - TvSpec.RIGHT)
        val window = rowsWindow(heights, at, next, ROWS_ROOM, ROWS_ROOM, prev)
        for (item in items.slice(window)) key(item.key) {
            when (item) {
                is TvLicenseItem.Head -> Row(Modifier.fillMaxWidth().height(TvLicenseSpec.HEAD).padding(start = TvLicenseSpec.INSET, bottom = TvLicenseSpec.HEAD_AIR), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BasicText(item.title, style = Guga.song(26.sp, FontWeight.Black, colors.dim), maxLines = 1)
                    BasicText(item.english, style = Guga.numeral(19.sp, colors.spot), maxLines = 1)
                }
                is TvLicenseItem.Note -> BasicText(item.text, Modifier.padding(start = TvLicenseSpec.INSET, end = TvLicenseSpec.INSET, top = TvLicenseSpec.NOTE_TOP, bottom = TvLicenseSpec.NOTE_BOTTOM), style = styles.groupNote, maxLines = TvLicenseSpec.NOTE_LINES, overflow = TextOverflow.Ellipsis)
                is TvLicenseItem.Line -> TvBlockFocus(
                    item.key, {},
                    Modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) },
                    label = item.entry.name,

                    default = item.key == keys.firstOrNull(),
                    kind = com.gugaart.ui.tv.TvFocusKind.Row,
                ) { focused ->
                    val ink = if (focused) colors.onInk else colors.ink

                    Column(Modifier.fillMaxWidth().heightIn(min = TvLicenseSpec.ROW_MIN).padding(horizontal = TvLicenseSpec.INSET, vertical = TvLicenseSpec.ROW_AIR)) {
                        BasicText(item.entry.name, style = styles.name.copy(color = ink), maxLines = TvLicenseSpec.LINES, overflow = TextOverflow.Ellipsis)
                        BasicText(item.entry.license, Modifier.padding(top = TvLicenseSpec.LINE_AIR), style = styles.license.copy(color = if (focused) colors.onInk else colors.dim), maxLines = TvLicenseSpec.LICENSE_LINES, overflow = TextOverflow.Ellipsis)
                        item.entry.note?.let { BasicText(it, Modifier.padding(top = TvLicenseSpec.LINE_AIR), style = styles.note.copy(color = if (focused) colors.onInk.copy(alpha = 0.7f) else colors.faint), maxLines = TvLicenseSpec.ENTRY_NOTE_LINES, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
        val below = items.drop(window.last + 1).count { it is TvLicenseItem.Line }
        (if (below > 0) "⌄ 下方还有 $below 项" else com.gugaart.ui.screens.settings.OpenSourceLicenses.footer(platform))?.let {
            BasicText(
                it,
                Modifier.padding(top = 24.dp),
                style = Guga.song(21.sp, color = colors.faint),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
