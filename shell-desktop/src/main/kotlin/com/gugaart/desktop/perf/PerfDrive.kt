package com.gugaart.desktop.perf

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import com.gugaart.desktop.upstream.StageSession
import com.gugaart.ui.player.LocalPlaySessionSink
import com.gugaart.ui.player.PlaySession
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.parseRoute
import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.runBlocking


















internal class PerfDrive(private val steps: List<String>) {
    private val play = mutableStateOf<PlaySession?>(null)

    val wrap: @Composable (@Composable () -> Unit) -> Unit = { content ->
        CompositionLocalProvider(LocalPlaySessionSink provides { play.value = it }) { content() }
    }

    private fun say(s: String) = println("[perf] drive $s t=${currentTimeMillis()}")

    fun run(session: StageSession) {
        Thread({
            try {

                val deadline = System.currentTimeMillis() + 30_000
                while (session.graph.session.session.value == null && System.currentTimeMillis() < deadline) Thread.sleep(100)
                say("ready signedIn=${session.graph.session.session.value != null}")
                for (raw in steps) {
                    val step = raw.trim()
                    if (step.isEmpty()) continue
                    val name = step.substringBefore(':')
                    val arg = step.substringAfter(':', "")
                    when (name) {
                        "wait" -> { say("wait $arg"); Thread.sleep(arg.toLongOrNull() ?: 0L) }
                        "mark" -> say("mark $arg")
                        "nav" -> {
                            val r = parseRoute(arg) ?: Route.Home
                            javax.swing.SwingUtilities.invokeAndWait { session.graph.nav.navigate(r) }
                            say("nav $arg")
                        }
                        "switch" -> {
                            val saved = runBlocking { session.graph.session.saved() }
                            val srv = saved.servers.firstOrNull { it.id == arg }
                            if (srv == null) { say("switch $arg MISSING"); continue }
                            val uid = srv.activeUserId ?: srv.accounts.firstOrNull()?.userId
                            if (uid == null) { say("switch $arg NOACCOUNT"); continue }
                            val ok = runCatching { runBlocking { session.graph.session.switchAccount(arg, uid) } }
                            say("switch $arg ${if (ok.isSuccess) "ok" else "fail:" + ok.exceptionOrNull()?.message}")
                        }
                        "pause" -> { play.value?.controller?.pause(); say("pause") }
                        "resume" -> { play.value?.controller?.play(); say("resume") }
                        "quit" -> { say("quit"); session.quit(); return@Thread }
                        else -> say("unknown $step")
                    }
                }
                say("done")
            } catch (t: Throwable) {
                say("failed $t")
            }
        }, "gugaart-perf-drive").apply { isDaemon = true }.start()
    }

    companion object {

        fun parse(raw: String?): List<String> = raw.orEmpty().split('+').map { it.trim() }.filter { it.isNotEmpty() }
    }
}
