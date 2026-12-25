package com.gugugaga.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gugugaga.app.model.LibraryCommand
import com.gugugaga.app.model.LibraryMenuAction
import com.gugugaga.app.model.LibraryMenuDivider
import com.gugugaga.app.model.LibraryMenuEntry
import com.gugugaga.app.model.LibraryMenuIcon
import com.gugugaga.app.model.LibraryMenuSub
import com.gugugaga.app.player.EmbyQueueSource
import com.gugugaga.app.player.QUEUE_FIELDS
import com.gugugaga.app.player.QUEUE_LIMIT
import com.gugugaga.app.player.buildQueue
import com.gugugaga.app.player.startQueue
import com.gugugaga.app.nav.Route
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.describeEmbyError
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuEntry
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.MenuStyle
import com.gugugaga.ds.components.PopoverAlign
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.launch












val LocalAutoOpenLibraryMenu = androidx.compose.runtime.compositionLocalOf<String?> { null }


private fun LibraryMenuIcon.glyph(): GuguIcon = when (this) {
    LibraryMenuIcon.Play -> GuguIcon.Play
    LibraryMenuIcon.Shuffle -> GuguIcon.Shuffle
    LibraryMenuIcon.Sort -> GuguIcon.ArrowUpDown
    LibraryMenuIcon.Filter -> GuguIcon.SlidersHorizontal
    LibraryMenuIcon.View -> GuguIcon.LayoutGrid
}







@Composable
fun LibraryMoreButton(
    entries: () -> List<LibraryMenuEntry>,
    onCommand: (LibraryCommand) -> Unit,
    modifier: Modifier = Modifier,
    size: ButtonSize = ButtonSize.Md,
) {
    val anchor = remember { SceneAnchor() }
    val auto = LocalAutoOpenLibraryMenu.current
    var open by remember { mutableStateOf(auto != null) }

    if (GuguTheme.dimens.mode == com.gugugaga.ds.theme.UiMode.Desktop) BarCircle(GuguIcon.Ellipsis, "更多", { open = !open }, modifier.sceneAnchor(anchor).testTag("library-more"), pressed = open)

    else if (GuguTheme.dimens.isTv) CornerButton(GuguIcon.Ellipsis, "更多", modifier.focusKey("more").sceneAnchor(anchor), pressed = open, testTag = "library-more") { open = !open }
    else IconButton(GuguIcon.Ellipsis, "更多", { open = !open }, modifier.sceneAnchor(anchor).testTag("library-more"), size = size, pressed = open)


    LibraryMenu(open, anchor, { open = false }, entries(), onCommand)
}


@Composable
internal fun LibraryMenu(
    open: Boolean,
    anchor: SceneAnchor,
    onDismiss: () -> Unit,
    entries: List<LibraryMenuEntry>,
    onCommand: (LibraryCommand) -> Unit,
) {
    val phone = GuguTheme.dimens.isPhone
    Menu(open, anchor, onDismiss, entries.map { toMenuEntry(it, onCommand) }, style = if (phone) MenuStyle.Default else MenuStyle.Cascade, align = PopoverAlign.End)
}

private fun toMenuEntry(e: LibraryMenuEntry, onCommand: (LibraryCommand) -> Unit): MenuEntry = when (e) {
    LibraryMenuDivider -> MenuSeparator
    is LibraryMenuAction -> MenuItem(
        e.label, { onCommand(e.command) }, icon = e.icon?.glyph(), checked = e.checked, enabled = e.enabled, keepOpen = e.keepOpen,
        testTag = "library-menu-${e.id}",
    )
    is LibraryMenuSub ->
        MenuItem(e.label, {}, icon = e.icon?.glyph(), hint = e.hint, submenu = e.entries.map { toMenuEntry(it, onCommand) }, testTag = "library-menu-${e.id}")
}






@Composable
fun LibraryHeaderRow(strip: @Composable () -> Unit, more: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val d = GuguTheme.dimens


    if (d.isTv) return

    val rowMod = if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) modifier else modifier.fillMaxWidth()
    Row(rowMod.testTag("library-header"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3, if (d.isTv) Alignment.CenterHorizontally else Alignment.Start)) {
        if (d.isPhone) Box(Modifier.weight(1f, fill = false)) { strip() } else strip()
        more()
    }
}


class QueuePlayer(val starting: Boolean, val start: (random: Boolean) -> Unit)







@Composable
fun rememberQueuePlayer(title: String, query: LibraryQuery): QueuePlayer {
    val g = LocalGraph.current
    val session = rememberSession()
    val launcher = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    val start: (Boolean) -> Unit = start@{ random ->
        val s = session ?: return@start
        if (starting) return@start
        launcher.launch {
            starting = true
            try {
                val client = s.client
                val listing = client.getItems(query.copy(startIndex = 0, limit = QUEUE_LIMIT), QUEUE_FIELDS)
                val queue = buildQueue(title, listing.items, listing.totalRecordCount, shuffle = random)
                val target = startQueue(EmbyQueueSource(client), g.queue, queue, random)
                if (target != null) g.playback.play(Route.Play(target.id)) else {
                    g.queue.clear()
                    g.toasts.show("这里没有可以播放的内容", tone = ToastTone.Info)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                g.queue.clear()
                g.toasts.show("无法开始播放", describeEmbyError(e), tone = ToastTone.Danger)
            } finally {
                starting = false
            }
        }
    }
    return QueuePlayer(starting, start)
}
