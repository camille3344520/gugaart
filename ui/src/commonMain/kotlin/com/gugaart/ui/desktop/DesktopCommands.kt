package com.gugaart.ui.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

import com.gugaart.ui.idle.IdleClock
import com.gugaart.ui.screens.PageChrome
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.wide.WideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayerKeyCommand
import kotlin.time.TimeSource






enum class DesktopCommand(val label: String, val ctrlHint: String?, val cmdHint: String?) {
    Search("搜索片库…", "Ctrl K", "⌘K"),
    Settings("设置…", "Ctrl ,", "⌘,"),
    Reprint("付印新刊", "F5", "⌘R"),
    Back("返回", null, "⌘["),
    Forward("前进", null, "⌘]"),
    GoHome("首页", null, "⌘1"),
    GoDiscover("发现", null, "⌘2"),
    GoLibs("片库", null, "⌘3"),
    GoMe("我的", null, "⌘4"),
    Filter("筛选", "Ctrl F", "⌘F"),
    Favorite("收藏 · 盖章", "V", "V"),
    Played("标记已看", "W", "W"),


    Servers("换服务器…", "Ctrl Shift S", "⌘⇧S"),
}


fun DesktopCommand.hint(m: ModifierGlyph): String? = when (m) {
    ModifierGlyph.Ctrl -> ctrlHint
    ModifierGlyph.Cmd -> cmdHint
}





object PlayerCommandSink {
    var sink: ((PlayerKeyCommand) -> Unit)? = null





    var castPanelRequested: Boolean by androidx.compose.runtime.mutableStateOf(false)


    var mark: ((DesktopCommand) -> Unit)? = null
}





object DesktopCommandSink {
    var sink: ((DesktopCommand) -> Unit)? = null





    var reprintReady: (() -> Boolean)? by androidx.compose.runtime.mutableStateOf(null)







    private var guardCmd: DesktopCommand? = null
    private var guardAtNs: Long = 0
    internal const val GUARD_WINDOW_NS: Long = 150_000_000L


    private val guardClockOrigin = TimeSource.Monotonic.markNow()
    private fun monotonicNowNs(): Long = guardClockOrigin.elapsedNow().inWholeNanoseconds


    fun claimOnce(cmd: DesktopCommand, nowNs: Long = monotonicNowNs()): Boolean {
        if (cmd == guardCmd && nowNs - guardAtNs < GUARD_WINDOW_NS) return false
        guardCmd = cmd
        guardAtNs = nowNs
        return true
    }


    internal fun resetOnceGuard() {
        guardCmd = null
        guardAtNs = 0
    }
}

object DesktopCommands {

    fun enabled(cmd: DesktopCommand, route: Route, tab: WideTab?): Boolean = when (cmd) {
        DesktopCommand.Forward -> false
        DesktopCommand.Filter -> route is Route.Library

        DesktopCommand.Servers -> route !is Route.Play
        else -> true
    }


    fun run(cmd: DesktopCommand, graph: AppGraph, nav: WideNav, chrome: PageChrome, idle: IdleClock? = null): Boolean {
        idle?.touch()

        if (graph.nav.route is Route.Play && (cmd == DesktopCommand.Favorite || cmd == DesktopCommand.Played)) {
            val mark = PlayerCommandSink.mark ?: return false
            mark(cmd)
            return true
        }
        return when (cmd) {
            DesktopCommand.Search -> {
                DesktopKeys.openSearch(graph)
                true
            }
            DesktopCommand.Settings -> {
                if (graph.nav.route !is Route.Settings) graph.nav.navigate(Route.Settings())
                true
            }
            DesktopCommand.Reprint -> {
                nav.onReprint?.invoke()
                nav.onReprint != null
            }
            DesktopCommand.Back -> {
                graph.nav.handleBack()
                true
            }
            DesktopCommand.Forward -> false
            DesktopCommand.GoHome -> go(nav, graph, WideTab.Home)
            DesktopCommand.GoDiscover -> go(nav, graph, WideTab.Discover)
            DesktopCommand.GoLibs -> go(nav, graph, WideTab.Libs)
            DesktopCommand.GoMe -> go(nav, graph, WideTab.Me)
            DesktopCommand.Filter -> DesktopKeys.onFilter?.invoke() ?: false
            DesktopCommand.Favorite -> DesktopKeys.target?.let { t ->
                val id = if (t.kind == com.gugaart.ui.data.Kind.Episode) t.seriesId ?: t.id else t.id
                graph.toggleFavorite(chrome, id, chrome.isFavorite(id, t.favorite && t.kind != com.gugaart.ui.data.Kind.Episode))
                true
            } ?: false
            DesktopCommand.Played -> DesktopKeys.target?.let { t ->
                graph.togglePlayed(chrome, t.id, chrome.isPlayed(t.id, t.played))
                true
            } ?: false
            DesktopCommand.Servers -> {
                if (graph.nav.route is Route.Play || graph.session.session.value == null) return false
                DesktopContextMenu.close()
                DesktopAccountMenu.closeAll()
                DesktopServerMenu.toggle()
                true
            }
        }
    }

    private fun go(nav: WideNav, graph: AppGraph, tab: WideTab): Boolean {
        nav.tab = tab
        if (graph.nav.route !is Route.Home) graph.nav.reset(Route.Home)
        return true
    }
}