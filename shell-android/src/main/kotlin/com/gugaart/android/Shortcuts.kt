package com.gugaart.android

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.util.Log
import androidx.compose.runtime.snapshotFlow
import com.gugaart.ui.cast.Cast
import com.gugaart.ui.download.Downloads
import com.gugaart.ui.launch.AppShortcuts
import com.gugaart.ui.launch.ContinueItem
import com.gugaart.ui.launch.ContinueNote
import com.gugaart.ui.launch.LauncherMoment
import com.gugaart.ui.launch.Newest
import com.gugaart.ui.launch.ShortcutEntry
import com.gugaart.ui.launch.ShortcutPlan
import com.gugaart.ui.launch.clockIsOwn
import com.gugaart.ui.launch.launcherStillWanted
import com.gugaart.ui.launch.openFromLauncher
import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.tvbox.TvBoxHistory
import com.gugaart.ui.tvbox.TvBoxHub
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.tvbox.TvBoxState
import com.gugaart.ui.tvbox.TvBoxWatch
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.session.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull





internal class Shortcuts(private val context: Context, private val graph: AppGraph, private val scope: CoroutineScope) {

    private var play: PlaySession? = null
    private var sent: ShortcutPlan? = null
    private var opening: Job? = null

    fun start() {

        scope.launch(Dispatchers.Main) {
            var was = false
            snapshotFlow { graph.nav.route is Route.Play }.collect { open ->
                if (was && !open) note()
                was = open
            }
        }
    }

    fun playing(session: PlaySession) {
        play = session
    }


    fun update() {
        if (graph.session.status.value == SessionStatus.Restoring) return
        if (graph.nav.route is Route.Play) note()
        val account = account()
        val sub = TvBoxHub.active?.id
        val newest = if (sub == null) ContinueNote.newest(account) else Newest(true, latest(sub)?.let { ContinueItem(sub, it.item, it.name) })
        val plan = AppShortcuts.plan(account, sub, newest, downloads = Downloads.host != null, locked = AppLock.enabled)
        if (plan == sent) return
        sent = plan
        scope.launch(Dispatchers.Default) {
            val ok = runCatching { give(plan) }.getOrDefault(false)

            if (!ok) launch(Dispatchers.Main) { if (sent === plan) sent = null }
            Log.i(TAG, "[shortcuts] ${plan.entries.joinToString("|") { it.id }} keep=${plan.keepContinue} ok=$ok")
        }
    }


    fun open(intent: Intent?) {
        if (intent?.action != ACTION) return
        val what = intent.getStringExtra(WHAT)
        val key = intent.getStringExtra(KEY)

        intent.action = Intent.ACTION_MAIN
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        opening?.cancel()
        opening = scope.launch(Dispatchers.Main) {
            withTimeoutOrNull(WAIT_MS) { graph.session.status.first { it != SessionStatus.Restoring } }

            while (!AppLock.started) delay(50)
            snapshotFlow { covered() }.first { !it }
            val from = moment()
            val sub = from.subscription
            val asked = AppShortcuts.target(what, key, account(), sub, sub?.let { latest(it)?.route }, downloads = Downloads.host != null)
            Log.i(TAG, "[shortcuts] open $what -> ${asked?.let { it::class.simpleName } ?: "app only"}")
            val target = if (asked is Route.Play && TvBoxRef.isTvBox(asked.id) && !ready(sub)) Route.Home else asked ?: return@launch

            if (!launcherStillWanted(from, moment())) return@launch

            if (graph.nav.openFromLauncher(target) && target is Route.Play && Cast.active == null) play?.carryOn()
        }
    }


    fun left() {
        if (!covered()) opening?.cancel()
    }

    private fun covered(): Boolean = AppLock.shown || AppLock.task != null

    private fun moment() = LauncherMoment(graph.nav.current, TvBoxHub.active?.id, covered())


    private suspend fun ready(sub: String?): Boolean =
        sub != null && withTimeoutOrNull(WAIT_MS) { snapshotFlow { TvBoxHub.states[sub] }.first { it != null && it != TvBoxState.Loading } } is TvBoxState.Ready

    private fun account(): String? = graph.session.session.value?.let { "${it.serverId}|${it.userId}" }


    private fun latest(sub: String): TvBoxWatch? = TvBoxHistory.recent(sub).firstOrNull { !it.done && it.route != null }

    private fun note() {
        val p = play ?: return

        if (p.remote != null) return
        val snap = p.controller.value
        if (!clockIsOwn(snap)) return
        val item = snap.item?.takeIf { it.id == snap.itemId && !TvBoxRef.isTvBox(it.id) } ?: return

        if (com.gugaart.ui.player.PrivatePlay.covers(snap)) return
        val clock = p.controller.clock.value
        val name = item.seriesName?.takeIf { it.isNotBlank() } ?: item.name
        ContinueNote.watched(ContinueItem(account() ?: return, item.id, name), clock.positionMs.toLong(), clock.durationMs.toLong(), ended = snap.phase == PlayPhase.Ended)
    }

    private fun give(plan: ShortcutPlan): Boolean {
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return true

        val old = sm.dynamicShortcuts.firstOrNull { it.id == AppShortcuts.CONTINUE }?.intent?.getStringExtra(KEY)
        val gone = listOf(AppShortcuts.CONTINUE, AppShortcuts.SEARCH, AppShortcuts.DOWNLOADS)
            .filter { id -> plan.entries.none { it.id == id } && !(id == AppShortcuts.CONTINUE && plan.keeps(old)) }
        if (gone.isNotEmpty()) sm.removeDynamicShortcuts(gone)
        return plan.entries.isEmpty() || sm.addDynamicShortcuts(plan.entries.map(::info))
    }

    private fun info(e: ShortcutEntry): ShortcutInfo {
        val intent = Intent(context, MainActivity::class.java).setAction(ACTION).putExtra(WHAT, e.id)

            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        e.key?.let { intent.putExtra(KEY, it) }
        return ShortcutInfo.Builder(context, e.id)
            .setShortLabel(e.short)
            .setLongLabel(e.long)
            .setIcon(Icon.createWithResource(context, icon(e.id)))
            .setIntent(intent)

            .setRank(RANK.indexOf(e.id))
            .build()
    }

    private fun icon(id: String): Int = when (id) {
        AppShortcuts.CONTINUE -> R.drawable.ic_shortcut_continue
        AppShortcuts.SEARCH -> R.drawable.ic_shortcut_search
        else -> R.drawable.ic_shortcut_downloads
    }

    private companion object {
        const val TAG = "GugaArt"
        const val ACTION = "com.gugaart.android.SHORTCUT"
        const val WHAT = "what"
        const val KEY = "key"
        const val WAIT_MS = 15_000L
        val RANK = listOf(AppShortcuts.CONTINUE, AppShortcuts.SEARCH, AppShortcuts.DOWNLOADS)
    }
}
