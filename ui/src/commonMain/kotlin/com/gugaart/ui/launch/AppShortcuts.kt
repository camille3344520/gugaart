package com.gugaart.ui.launch

import com.gugaart.ui.data.Privacy
import androidx.compose.runtime.Immutable
import com.gugaart.ui.data.Title
import com.gugaart.ui.download.DOWNLOADS_TAB
import com.gugaart.ui.download.DownloadSheet
import com.gugaart.ui.player.PlayerRestart
import com.gugaart.ui.screens.PhoneItemMenu
import com.gugaart.ui.servers.ServerSheet
import com.gugaart.ui.subtitle.SubtitleSearchBoard
import com.gugaart.ui.tvbox.PanLoginPrompt
import com.gugaart.ui.tvbox.TvBoxActionState
import com.gugaart.ui.tvbox.TvBoxPhoneManage
import com.gugaart.ui.tvbox.TvBoxTmdbPrompt
import com.gugugaga.app.nav.NavController
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot







@Immutable
data class ContinueItem(val account: String, val itemId: String, val name: String) {

    val key: String get() = "$account|$itemId"
}


@Immutable
data class Newest(val known: Boolean, val item: ContinueItem?)





object ContinueNote {

    const val STARTED_MS = 10_000L


    private const val FINISHED = 0.9

    private var account: String? = null
    private var list: List<ContinueItem>? = null


    private var dropped = false


    private fun hidden(account: String) = Privacy.privateServer(account.substringBefore('|'))

    fun homeLoaded(account: String, resume: List<Title>) {
        this.account = account
        list = if (hidden(account)) emptyList() else resume.map { ContinueItem(account, it.id, it.displayName) }
        dropped = false
    }

    fun forget() {
        list = null
        dropped = true
    }


    fun watched(item: ContinueItem, positionMs: Long, durationMs: Long, ended: Boolean) {
        if (item.account != account) {
            account = item.account
            list = null
        }
        if (hidden(item.account)) {
            list = emptyList()
            return
        }
        val rest = list?.filter { it.itemId != item.itemId }
        when {
            ended || durationMs > 0 && positionMs >= durationMs * FINISHED -> list = rest
            positionMs >= STARTED_MS -> list = listOf(item) + rest.orEmpty()
        }
    }

    fun newest(account: String?): Newest {
        val mine = list?.takeIf { account != null && account == this.account }
        return Newest(mine != null || dropped, mine?.firstOrNull())
    }


    internal fun reset() {
        account = null
        list = null
        dropped = false
    }
}


@Immutable
data class ShortcutEntry(val id: String, val short: String, val long: String, val key: String? = null)


@Immutable
data class ShortcutPlan(val entries: List<ShortcutEntry>, val keepContinue: Boolean = false, val owner: String? = null) {

    fun keeps(key: String?): Boolean = keepContinue && key != null && owner != null && (key == owner || key.startsWith("$owner|"))
}

object AppShortcuts {
    const val CONTINUE = "continue"
    const val SEARCH = "search"
    const val DOWNLOADS = "downloads"


    private const val NAME_WIDTH = 12


    private const val TVBOX = "tvbox|"





    fun plan(account: String?, subscription: String?, newest: Newest, downloads: Boolean, locked: Boolean): ShortcutPlan {
        val signedIn = account != null || subscription != null

        val private = if (subscription != null) Privacy.privateSub(subscription) else account != null && Privacy.privateServer(account.substringBefore('|'))
        val item = newest.item?.takeIf { signedIn && !private }
        val entries = listOfNotNull(
            item?.let {
                ShortcutEntry(CONTINUE, "继续观看", if (locked || it.name.isBlank()) "继续观看" else "继续观看 · ${shortName(it.name)}", if (subscription != null) TVBOX + subscription else it.key)
            },
            ShortcutEntry(SEARCH, "搜索", "搜索").takeIf { signedIn },
            ShortcutEntry(DOWNLOADS, "下载", "下载").takeIf { account != null && downloads },
        )

        return ShortcutPlan(entries, keepContinue = signedIn && !newest.known && !locked && !private, owner = if (subscription != null) TVBOX + subscription else account)
    }


    internal fun shortName(name: String): String {
        val full = name.trim()
        fun width(c: Char) = if (c.code < 0x2E80) 1 else 2
        if (full.sumOf(::width) <= NAME_WIDTH) return full
        var used = 0

        val end = full.indexOfFirst { c ->
            used += width(c)
            used > NAME_WIDTH - 2
        }

        val cut = if (full[end - 1].isHighSurrogate()) end - 1 else end
        return full.substring(0, cut).trimEnd() + "…"
    }




    fun target(id: String?, key: String?, account: String?, subscription: String?, tvboxNewest: Route?, downloads: Boolean): Route? = when (id) {
        SEARCH -> if (account != null || subscription != null) Route.Search() else null
        DOWNLOADS -> if (account != null && downloads) Route.History(DOWNLOADS_TAB) else null
        CONTINUE -> when {
            key == null -> null
            key.startsWith(TVBOX) -> if (subscription != null && key == TVBOX + subscription) tvboxNewest ?: Route.Home else null
            account != null && key.startsWith("$account|") -> key.substring(account.length + 1).takeIf { it.isNotBlank() }?.let { Route.Play(it) }
            else -> null
        }
        else -> null
    }
}


data class LauncherMoment(val entry: NavController.Entry, val subscription: String?, val covered: Boolean)


fun launcherStillWanted(from: LauncherMoment, now: LauncherMoment): Boolean = !now.covered && now == from


fun clockIsOwn(snap: PlayerSnapshot): Boolean = snap.phase == PlayPhase.Ended || snap.switching == null && snap.framedItemId == snap.itemId





fun NavController.openFromLauncher(target: Route): Boolean {
    closeSheets()
    val now = route
    val there = when (target) {
        is Route.Play -> now is Route.Play && now.id == target.id
        is Route.Search -> now is Route.Search
        else -> now == target
    }
    if (there) return true
    if (now is Route.Play && target is Route.Play) PlayerRestart.renew()
    reset(Route.Home)
    if (target != Route.Home) navigate(target)
    return false
}


private fun closeSheets() {
    PhoneItemMenu.close()
    DownloadSheet.ask = null
    ServerSheet.close()
    TvBoxPhoneManage.close()

    if (SubtitleSearchBoard.play == null) SubtitleSearchBoard.close()
    PanLoginPrompt.cancel()
    if (TvBoxTmdbPrompt.open) TvBoxTmdbPrompt.later()
    if (TvBoxActionState.active != null) TvBoxActionState.cancel()
}
