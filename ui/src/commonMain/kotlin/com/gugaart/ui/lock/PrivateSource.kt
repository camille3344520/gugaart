package com.gugaart.ui.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.data.Privacy
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugaart.ui.servers.ServerEntry
import com.gugaart.ui.servers.SwitchResult
import com.gugaart.ui.servers.rememberServerSwitcher
import com.gugaart.ui.servers.serverTitle
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxHub
import com.gugaart.ui.tvbox.TvBoxSub
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.core.KeyValueStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch






object PrivateSource {

    fun inUse(serverId: String?): Boolean =
        Privacy.any && (TvBoxHub.active?.let { Privacy.privateSub(it.id) } == true || serverId != null && Privacy.privateServer(serverId))


    suspend fun openedWithApp(secure: KeyValueStore, serverId: String?, pin: String?) {
        if (inUse(serverId) && AppLock.pinSaved(secure) && (pin == null || AppLock.matches(secure, pin))) PrivateGate.openWithApp()
    }


    fun toggle(private: Boolean, lockOn: Boolean, set: (Boolean) -> Unit) {
        if (private) {
            if (!PrivateGate.open) return
            set(false)
            AppTip.show(PrivateCopy.SHOWN)
        } else {
            PrivateGate.ask(lockOn) {
                set(true)
                AppTip.show(PrivateCopy.HIDDEN_SOURCE)
            }
        }
    }
}


fun List<ServerEntry>.listedServers(): List<ServerEntry> = if (PrivateGate.open || !Privacy.any) this else filterNot { Privacy.privateServer(it.serverId) }

fun List<TvBoxSub>.listedSubs(): List<TvBoxSub> = if (PrivateGate.open || !Privacy.any) this else filterNot { Privacy.privateSub(it.id) }

private class Choice(val tag: String, val label: String, val go: () -> Unit)





@Composable
fun PrivateSourceGate(tv: Boolean, playing: Boolean) {
    if (!Privacy.any) return
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    if (PrivateGate.open || playing && PrivateGate.lingering || !PrivateSource.inUse(session?.serverId)) return
    val colors = Guga.colors
    val prefs by rememberGugaStore().prefs.collectAsState()
    val switcher = rememberServerSwitcher()
    val entries by switcher.entries.collectAsState()
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var sel by remember { mutableIntStateOf(0) }
    var keys by remember { mutableStateOf(tv) }
    val focus = remember { FocusRequester() }
    val back = LocalBackDispatcher.current
    val asking = AppLock.task != null || prefs.appLock && !AppLock.started

    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asking) {
        if (!asking && !asked) {
            asked = true
            PrivateGate.ask(prefs.appLock)
        }
    }
    LaunchedEffect(asking) {
        if (asking) return@LaunchedEffect
        repeat(10) {
            if (runCatching { focus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(16)
        }
    }
    DisposableEffect(Unit) {
        val un = back.push { true }
        onDispose { un() }
    }
    if (tv) com.gugaart.ui.tv.TvModal()

    val serverPrivate = session?.let { Privacy.privateServer(it.serverId) } == true
    val choices = buildList {
        add(Choice("private-source-pin", PrivateCopy.ENTER_PIN) { PrivateGate.ask(prefs.appLock) })
        for (e in entries) {
            if (Privacy.privateServer(e.serverId)) continue
            add(
                Choice("private-source-server", serverTitle(e)) {
                    if (!busy) {
                        busy = true
                        msg = null
                        TvBoxHub.setActive(null)
                        g.nav.reset(Route.Home)

                        g.scope.launch {
                            val r = if (e.isCurrent) SwitchResult.Ok else switcher.switchTo(e.serverId, e.userId)
                            msg = when (r) {
                                SwitchResult.Ok -> null
                                SwitchResult.NeedsLogin -> PrivateCopy.NEEDS_LOGIN
                                SwitchResult.Offline -> PrivateCopy.OFFLINE
                                is SwitchResult.Failed -> r.reason
                            }
                            busy = false
                        }
                    }
                },
            )
        }

        if (!serverPrivate) {
            for (s in TvBoxHub.subs) {
                if (Privacy.privateSub(s.id)) continue
                add(
                    Choice("private-source-sub", s.name) {
                        g.nav.reset(Route.Home)
                        TvBoxHub.setActive(s.id)
                    },
                )
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.paper)

            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .focusRequester(focus)
            .onPreviewKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                when (e.key) {
                    Key.DirectionUp -> { if (down) { keys = true; sel = (sel - 1).coerceAtLeast(0) }; true }
                    Key.DirectionDown -> { if (down) { keys = true; sel = (sel + 1).coerceAtMost(choices.lastIndex) }; true }
                    Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> { if (down) choices.getOrNull(sel)?.go?.invoke(); true }
                    Key.DirectionLeft, Key.DirectionRight, Key.Tab, Key.Escape -> true
                    else -> false
                }
            }
            .focusable()
            .testTag("private-source"),
        contentAlignment = Alignment.Center,
    ) {
        val text = if (tv) 26.sp else 15.sp
        Column(
            Modifier.widthIn(max = if (tv) 620.dp else 360.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (tv) 14.dp else 10.dp),
        ) {
            BasicText(PrivateSettingsCopy.TITLE, style = Guga.song(if (tv) 44.sp else 26.sp, FontWeight.Black), maxLines = 1)
            BasicText(msg ?: PrivateCopy.SOURCE_NOTE, style = Guga.song(text, color = if (msg != null) colors.seal else colors.dim), maxLines = 2)
            choices.forEachIndexed { i, c ->
                if (i == 1) BasicText(PrivateCopy.OTHERS, Modifier.padding(top = if (tv) 24.dp else 16.dp), style = Guga.song(if (tv) 22.sp else 13.sp, color = colors.faint), maxLines = 1)
                val on = keys && i == sel
                Box(
                    Modifier
                        .fillMaxWidth()
                        .then(if (i == 0) Modifier.background(colors.ink) else Modifier)
                        .border(if (on) 3.dp else 1.dp, if (on) colors.seal else colors.ink.copy(alpha = 0.4f))
                        .clickable { c.go() }
                        .padding(vertical = if (tv) 16.dp else 12.dp, horizontal = 16.dp)
                        .testTag(c.tag),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(c.label, style = Guga.song(text, FontWeight.Bold, if (i == 0) colors.paper else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
