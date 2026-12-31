package com.gugaart.desktop.mac

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import com.gugaart.ui.desktop.DesktopCommand
import com.gugaart.ui.desktop.DesktopCommandSink
import com.gugaart.ui.desktop.DesktopCommands
import com.gugaart.ui.desktop.PlayerCommandSink
import com.gugaart.ui.servers.PingState
import com.gugaart.ui.servers.ServerEntry
import com.gugaart.ui.servers.key
import com.gugaart.ui.servers.serverTitle
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayerKeyCommand












data class MacMenuItem(
    val label: String,
    val cmd: DesktopCommand? = null,
    val playerCmd: PlayerKeyCommand? = null,

    val action: String? = null,
    val enabled: Boolean = true,

    val checked: Boolean = false,

    val keys: String? = null,

    val submenu: List<MacMenuItem>? = null,
) {

    val shortcut: String? get() = cmd?.cmdHint ?: keys
}

data class MacMenu(val title: String, val items: List<MacMenuItem>)

object MacMenuModel {

    const val SERVER_ACTION = "server:"





    fun serverItems(servers: List<ServerEntry>): List<MacMenuItem> {
        val repeated = servers.groupingBy { it.serverId }.eachCount().filterValues { it > 1 }.keys
        return servers.map { e ->
            val name = serverTitle(e) + (if (e.serverId in repeated) " · ${e.userName}" else "") + (if (e.ping == PingState.Offline) "（无法连接）" else "")
            MacMenuItem(name, action = SERVER_ACTION + e.key, checked = e.isCurrent)
        } + MacMenuItem("添加服务器…", action = "add-server")
    }





    fun items(route: Route, tab: WideTab?, playing: Boolean, pip: Boolean = false, pipActive: Boolean = false, reprint: Boolean = true, servers: List<ServerEntry> = emptyList()): List<MacMenu> {
        val play = playing
        return listOf(
            MacMenu(
                "文件",
                listOf(
                    MacMenuItem("刷新首页", cmd = DesktopCommand.Reprint, enabled = reprint),
                    MacMenuItem("切换账号 / 服务器…", action = "switch-server"),
                    MacMenuItem("退出登录", action = "logout"),

                    MacMenuItem("关闭窗口", action = "close-window", keys = "⌘W"),
                ),
            ),
            MacMenu(
                "编辑",
                listOf(MacMenuItem("搜索媒体库…", cmd = DesktopCommand.Search)),
            ),
            MacMenu(
                "显示",
                listOf(
                    MacMenuItem("首页", cmd = DesktopCommand.GoHome),
                    MacMenuItem("发现", cmd = DesktopCommand.GoDiscover),
                    MacMenuItem("片库", cmd = DesktopCommand.GoLibs),
                    MacMenuItem("我的", cmd = DesktopCommand.GoMe),
                    MacMenuItem("返回", cmd = DesktopCommand.Back),
                    MacMenuItem("前进", cmd = DesktopCommand.Forward, enabled = DesktopCommands.enabled(DesktopCommand.Forward, route, tab)),
                    MacMenuItem("筛选", cmd = DesktopCommand.Filter, enabled = DesktopCommands.enabled(DesktopCommand.Filter, route, tab)),
                ),
            ),

            MacMenu(
                "服务器",
                listOf(
                    MacMenuItem("切换服务器", submenu = serverItems(servers), enabled = !play),
                    MacMenuItem("服务器列表…", cmd = DesktopCommand.Servers, enabled = DesktopCommands.enabled(DesktopCommand.Servers, route, tab)),
                ),
            ),
            MacMenu(
                "播放",
                listOf(
                    MacMenuItem("播放 / 暂停", playerCmd = PlayerKeyCommand.PlayPause, enabled = play),
                    MacMenuItem("快退 10 秒", playerCmd = PlayerKeyCommand.Seek(-1), enabled = play),
                    MacMenuItem("快进 10 秒", playerCmd = PlayerKeyCommand.Seek(1), enabled = play),
                    MacMenuItem("上一集", playerCmd = PlayerKeyCommand.Prev, enabled = play),
                    MacMenuItem("下一集", playerCmd = PlayerKeyCommand.Next, enabled = play),
                    MacMenuItem("音量 +", playerCmd = PlayerKeyCommand.Volume(0.05), enabled = play),
                    MacMenuItem("音量 −", playerCmd = PlayerKeyCommand.Volume(-0.05), enabled = play),
                    MacMenuItem("字幕", playerCmd = PlayerKeyCommand.Subtitles, enabled = play),
                    MacMenuItem("倍速 +", playerCmd = PlayerKeyCommand.Rate(1), enabled = play),
                    MacMenuItem("倍速 −", playerCmd = PlayerKeyCommand.Rate(-1), enabled = play),
                    MacMenuItem("弹幕开 / 关", playerCmd = PlayerKeyCommand.Danmaku, enabled = play),
                    MacMenuItem("收藏", cmd = DesktopCommand.Favorite, enabled = play),
                    MacMenuItem("标记已看", cmd = DesktopCommand.Played, enabled = play),
                ) + listOfNotNull(

                    MacMenuItem("画中画", action = "pip", enabled = play, checked = pipActive).takeIf { pip },
                ) + listOf(
                    MacMenuItem("投屏（DLNA）…", action = "cast", enabled = play),
                    MacMenuItem("播放器全屏", playerCmd = PlayerKeyCommand.Fullscreen, enabled = play),
                ),
            ),
            MacMenu(
                "窗口",
                listOf(
                    MacMenuItem("最小化", action = "minimize"),
                    MacMenuItem("窗口置顶", action = "always-on-top"),
                ),
            ),
            MacMenu(
                "帮助",
                listOf(
                    MacMenuItem("gugaart 帮助", action = "help"),
                    MacMenuItem("快捷键", action = "shortcuts"),
                    MacMenuItem("检查更新…", action = "check-update"),
                    MacMenuItem("开源许可", action = "licenses"),
                ),
            ),
        )
    }
}





@Composable
fun FrameWindowScope.MacMenuBar(route: Route, tab: WideTab?, playing: Boolean, onAction: (String) -> Unit, pip: Boolean = false, pipActive: Boolean = false, servers: List<ServerEntry> = emptyList()) {

    val reprint = DesktopCommandSink.reprintReady?.invoke() == true
    val menus = MacMenuModel.items(route, tab, playing, pip, pipActive, reprint, servers)
    MenuBar {
        for (m in menus) {
            Menu(m.title) {
                for (item in m.items) {

                    val sub = item.submenu
                    if (sub != null) {
                        Menu(item.label, enabled = item.enabled) {
                            for (s in sub) {
                                val action = s.action ?: continue
                                if (action.startsWith(MacMenuModel.SERVER_ACTION)) {
                                    CheckboxItem(s.label, checked = s.checked, onCheckedChange = { onAction(action) })
                                } else {
                                    Separator()
                                    Item(s.label, onClick = { onAction(action) })
                                }
                            }
                        }
                        continue
                    }

                    if (item.action == "pip") {
                        CheckboxItem(item.label, checked = item.checked, enabled = item.enabled, onCheckedChange = { onAction("pip") })
                        continue
                    }
                    Item(
                        item.label,
                        enabled = item.enabled,


                        shortcut = macCmdShortcut(item.cmd) ?: if (item.keys == "⌘W") KeyShortcut(Key.W, meta = true) else null,
                        onClick = {
                            when {
                                item.cmd != null -> if (DesktopCommandSink.claimOnce(item.cmd)) DesktopCommandSink.sink?.invoke(item.cmd)
                                item.playerCmd != null -> PlayerCommandSink.sink?.invoke(item.playerCmd)
                                item.action != null -> onAction(item.action)
                            }
                        },
                    )
                }
            }
        }
    }
}





internal fun macCmdShortcut(cmd: DesktopCommand?): KeyShortcut? {
    val hint = cmd?.cmdHint ?: return null
    if (!hint.startsWith("⌘")) return null

    val shift = hint.startsWith("⌘⇧")
    val key = when (hint.removePrefix("⌘").removePrefix("⇧")) {
        "K" -> Key.K
        "," -> Key.Comma
        "R" -> Key.R
        "[" -> Key.LeftBracket
        "]" -> Key.RightBracket
        "F" -> Key.F
        "1" -> Key.One
        "2" -> Key.Two
        "3" -> Key.Three
        "4" -> Key.Four
        "5" -> Key.Five
        "S" -> Key.S
        else -> null
    } ?: return null
    return KeyShortcut(key, meta = true, shift = shift)
}