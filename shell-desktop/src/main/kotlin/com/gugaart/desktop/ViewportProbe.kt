package com.gugaart.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import com.gugaart.desktop.upstream.StageSession
import com.gugaart.ui.player.LocalPlayerPanelDriver
import kotlinx.serialization.json.JsonPrimitive
import java.awt.Rectangle
import java.awt.Robot
import java.io.File
import javax.imageio.ImageIO









internal class ViewportProbe(private val dir: File, private val engine: String?, private val route: com.gugugaga.app.nav.Route) {
    private val panel = mutableStateOf<String?>(null)

    val wrap: @Composable (@Composable () -> Unit) -> Unit = { content ->
        CompositionLocalProvider(LocalPlayerPanelDriver provides panel) { content() }
    }

    fun run(session: StageSession) {
        dir.mkdirs()
        Thread({
            val tag = engine ?: "auto"
            fun shot(name: String) {
                val ui = session.stage?.ui ?: return
                val r = Rectangle(ui.locationOnScreen, ui.size)
                val file = File(dir, "$tag-$name.png")
                ImageIO.write(Robot().createScreenCapture(r), "png", file)
                println("[probe] $name -> ${file.name} (${r.width} x ${r.height})")
            }

            try {

                val deadline = System.currentTimeMillis() + 20_000
                while (session.graph.session.session.value == null && System.currentTimeMillis() < deadline) Thread.sleep(200)
                check(session.graph.session.session.value != null) { "没有登录上 Mock" }
                engine?.let { session.graph.settings.patch("playback", "engine" to JsonPrimitive(it)) }
                javax.swing.SwingUtilities.invokeAndWait { session.graph.nav.navigate(route) }
                val facts = session.graph.deps.player?.platformFacts()
                println("[probe] signed in, engine=$tag, engines on this machine=${facts?.present?.map { it.id }}, setting=${com.gugugaga.app.player.PlaybackSettings.of(session.graph.settings.value).engine}, navigating")
                val waitMs = System.getProperty("gugaart.probe.waitMs")?.toLongOrNull() ?: 14_000L
                Thread.sleep(waitMs)
                shot("1-full")
                panel.value = "sub"
                Thread.sleep(2_500)
                shot("2-inset")
                panel.value = "dm"
                Thread.sleep(2_000)
                shot("3-inset-dm")
                panel.value = null
                Thread.sleep(2_500)
                shot("4-back")
            } catch (t: Throwable) {
                println("[probe] failed: $t")
            } finally {
                session.quit()
            }
        }, "gugaart-probe").apply { isDaemon = true }.start()
    }
}
