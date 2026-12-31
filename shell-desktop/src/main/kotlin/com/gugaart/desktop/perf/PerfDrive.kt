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
import java.awt.Component
import java.awt.Dialog
import java.awt.EventQueue
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import javax.swing.SwingUtilities






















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
                            SwingUtilities.invokeAndWait { session.graph.nav.navigate(r) }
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
                        "click", "hover", "wheel" -> say("$step ${pointer(name, arg)}")
                        "key" -> say("$step ${key(arg)}")
                        "type" -> { arg.forEach { c -> typed(c); Thread.sleep(40) }; say("type ${arg.length}") }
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


    private fun front(): Window? = Window.getWindows().filter { it.isShowing && it.width > 300 }.let { all -> all.firstOrNull { it is Dialog } ?: all.firstOrNull() }

    private fun pointer(what: String, arg: String): String {
        val n = arg.split(',').mapNotNull { it.trim().toIntOrNull() }
        if (n.size < 2) return "BAD"
        val w = front() ?: return "NOWINDOW"
        val at = Point(n[0], n[1])
        var on = "NOTHING"
        fun send(pause: Long, make: (Component, Point) -> MouseEvent) {
            EventQueue.invokeAndWait {
                val c = SwingUtilities.getDeepestComponentAt(w, at.x, at.y) ?: return@invokeAndWait
                on = c.javaClass.simpleName
                c.dispatchEvent(make(c, SwingUtilities.convertPoint(w, at, c)))
            }
            Thread.sleep(pause)
        }
        fun mouse(id: Int, mods: Int, button: Int, clicks: Int) = { c: Component, p: Point -> MouseEvent(c, id, System.currentTimeMillis(), mods, p.x, p.y, clicks, false, button) }
        send(120, mouse(MouseEvent.MOUSE_MOVED, 0, MouseEvent.NOBUTTON, 0))
        when (what) {
            "click" -> {
                send(80, mouse(MouseEvent.MOUSE_PRESSED, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1, 1))
                send(0, mouse(MouseEvent.MOUSE_RELEASED, 0, MouseEvent.BUTTON1, 1))
            }
            "wheel" -> repeat(kotlin.math.abs(n.getOrElse(2) { 1 })) {
                send(60) { c, p -> MouseWheelEvent(c, MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), 0, p.x, p.y, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, if (n.getOrElse(2) { 1 } > 0) 1 else -1) }
            }
        }
        return on
    }


    private fun send(make: (Component) -> KeyEvent): String {
        var on = "NOTHING"
        EventQueue.invokeAndWait {
            val w = front() ?: return@invokeAndWait
            val c = w.mostRecentFocusOwner ?: SwingUtilities.getDeepestComponentAt(w, w.width / 2, w.height / 2) ?: return@invokeAndWait
            on = c.javaClass.simpleName
            KeyboardFocusManager.getCurrentKeyboardFocusManager().redispatchEvent(c, make(c))
        }
        return on
    }

    private fun key(name: String): String {
        val code = runCatching { KeyEvent::class.java.getField("VK_" + name.uppercase()).getInt(null) }.getOrNull() ?: return "BAD"
        val char = if (code in 32..126) code.toChar().lowercaseChar() else if (code == KeyEvent.VK_ENTER) '\n' else KeyEvent.CHAR_UNDEFINED
        val on = send { KeyEvent(it, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, char) }
        Thread.sleep(60)
        send { KeyEvent(it, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, code, char) }
        return on
    }

    private fun typed(c: Char) = send { KeyEvent(it, KeyEvent.KEY_TYPED, System.currentTimeMillis(), 0, KeyEvent.VK_UNDEFINED, c) }

    companion object {

        fun parse(raw: String?): List<String> = raw.orEmpty().split('+').map { it.trim() }.filter { it.isNotEmpty() }
    }
}
