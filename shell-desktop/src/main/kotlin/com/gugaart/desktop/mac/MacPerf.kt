package com.gugaart.desktop.mac

import com.gugaart.desktop.mac.accept.AcceptDriver
import com.gugaart.desktop.mac.accept.AcceptHost
import com.gugaart.desktop.mac.accept.Ctx
import com.gugaart.desktop.mac.accept.Scenario
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayController
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap














internal object PerfMarks {
    val enabled: Boolean = System.getProperty("gugaart.perf") == "true" || System.getenv("GUGAART_PERF") == "1"
    private val started: Instant? = runCatching { ProcessHandle.current().info().startInstant().orElse(null) }.getOrNull()
    private val marks = ConcurrentHashMap<String, Long>()


    fun sinceStartMs(): Long = started?.let { Duration.between(it, Instant.now()).toMillis() } ?: -1L


    fun mark(name: String) {
        if (enabled) marks.putIfAbsent(name, sinceStartMs())
    }

    fun all(): Map<String, Long> = marks.toSortedMap()


    fun startEpochMs(): Long = started?.toEpochMilli() ?: -1L
}





internal class MacPerfProbe(
    private val out: File,
    private val steps: List<String>,
    private val host: AcceptHost,
    private val controllerOf: () -> PlayController?,
    private val settingsOf: () -> com.gugaart.ui.data.GugaSettingsStore? = { null },
) {
    private val d = AcceptDriver(host.window, out)
    private val scenario = Scenario("perf", "性能实测", emptyList(), 3_600) {}
    private val c = Ctx(host, d, scenario, controllerOf)
    private val pid = ProcessHandle.current().pid()

    fun start() {
        Thread({ run() }, "gugu-perf").apply { isDaemon = false }.start()
    }

    private fun run() {
        out.mkdirs()
        val res = LinkedHashMap<String, Any?>()
        res["pid"] = pid
        res["processStartEpochMs"] = PerfMarks.startEpochMs()
        res["steps"] = steps
        res["mode"] = if (System.getProperty("gugaart.dev") == "true") "run" else "package"
        try {

            val windowOk = d.waitFor(120_000, 20) { host.window() != null }
            PerfMarks.mark("window")
            val sessionOk = d.waitFor(120_000, 20) { host.graph.session.session.value != null }
            PerfMarks.mark("session")
            val homeOk = d.waitFor(120_000, 20) { homeReady() }
            PerfMarks.mark("home")
            res["marks"] = PerfMarks.all()
            res["cold"] = mapOf(
                "windowOk" to windowOk, "sessionOk" to sessionOk, "homeOk" to homeOk,
                "toWindowMs" to PerfMarks.all()["window"], "toSessionMs" to PerfMarks.all()["session"],
                "toHomeMs" to PerfMarks.all()["home"], "mainMs" to PerfMarks.all()["main"],
            )
            write(res)
            if (!homeOk) {
                res["error"] = "首页 120 秒没出内容"
                write(res)
                return
            }

            Thread.sleep(5_000)

            if ("idle" in steps) {
                res["idleHome"] = idle("idle-home", 5 * 60_000L)
                write(res)
            }
            if ("play" in steps) {
                res["play"] = playRounds(3)
                write(res)
            }
            if ("idle" in steps) {

                val ff = playOnce()
                val paused = c.controller?.let { it.pause(); d.waitFor(5_000) { it.snapshot.value.paused } } == true
                res["pauseFirstFrameMs"] = ff
                res["paused"] = paused
                Thread.sleep(3_000)
                res["idlePaused"] = idle("idle-paused", 5 * 60_000L)
                write(res)
                c.back(1_500)
            }
            if ("switch" in steps) {
                res["switch"] = switchAwayBack()
                write(res)
            }
            if ("drag" in steps) {
                res["drag"] = dragWindow()
                write(res)
            }
            if ("idleprobe" in steps) {
                res["idleProbe"] = idleProbe()
                write(res)
            }
            if ("idlebg" in steps) {
                res["idleBg"] = idleBackground()
                write(res)
            }
        } catch (t: Throwable) {
            res["error"] = "${t::class.simpleName}: ${t.message}"
            t.printStackTrace()
        } finally {
            runCatching { write(res) }
            println("[perf] done -> ${File(out, "perf.json").path}")
            host.quit()
        }
    }

    private fun homeReady(): Boolean {
        val t = d.tree()
        return t.has("desktop-home") && (t.has("fold-title") || t.has("desktop-poster-row"))
    }






    private fun dragWindow(): Map<String, Any?> {
        c.reset()
        Thread.sleep(1_000)
        val b = d.ui { java.awt.Rectangle(d.window.bounds) }
        val cpu0 = cpuTimeMs()
        val t0 = System.currentTimeMillis()
        repeat(150) { i ->
            val x = b.x + (if (i % 2 == 0) 30 else 0)
            d.ui { d.window.setLocation(x, b.y) }
            Thread.sleep(20)
        }
        val wall = System.currentTimeMillis() - t0
        val cpu = cpuTimeMs() - cpu0
        d.ui { d.window.setLocation(b.x, b.y) }
        Thread.sleep(500)
        return mapOf(
            "moves" to 150, "wallMs" to wall, "cpuMs" to cpu,
            "cpuPct" to if (wall > 0) "%.2f".format(cpu * 100.0 / wall) else null,
        )
    }





    private fun idleProbe(): Map<String, Any?> {
        val store = settingsOf() ?: return mapOf("skip" to "拿不到画报设置 store")
        c.reset()
        Thread.sleep(3_000)
        val before = store.prefs.value.coverAutoFlip
        store.update { it.copy(coverAutoFlip = false) }
        Thread.sleep(3_000)
        val off = idle("probe-noflip", 60_000)
        store.update { it.copy(coverAutoFlip = before) }
        Thread.sleep(1_000)
        return mapOf("coverAutoFlipWas" to before, "noFlip" to off)
    }





    private fun idleBackground(): Map<String, Any?> {
        c.reset()
        Thread.sleep(3_000)
        val fg = idle("bg-foreground", 120_000)
        val how = d.deactivate()
        Thread.sleep(2_000)
        val bg = idle("bg-background", 120_000)
        d.activate()
        return mapOf("deactivate" to how, "foreground" to fg, "background" to bg)
    }


    private fun idle(label: String, ms: Long): Map<String, Any?> {
        val wall0 = System.currentTimeMillis()
        val cpu0 = cpuTimeMs()
        val fp0 = d.physFootprint()
        val rss0 = rssKb()

        val sampleAt = ms / 2
        Thread.sleep(sampleAt)
        val sampleFile = File(out, "${label}-sample.txt")
        runCatching {
            ProcessBuilder("sample", pid.toString(), "3", "-file", sampleFile.path)
                .redirectErrorStream(true).start().let { it.inputStream.readAllBytes(); it.waitFor() }
        }
        Thread.sleep(ms - sampleAt)
        val wall = System.currentTimeMillis() - wall0
        val cpu = cpuTimeMs() - cpu0
        return mapOf(
            "wallMs" to wall, "cpuMs" to cpu,
            "cpuPct" to if (wall > 0) "%.2f".format(cpu * 100.0 / wall) else null,
            "footprintStartMb" to mb(fp0), "footprintEndMb" to mb(d.physFootprint()),
            "rssStartMb" to mb(rss0 * 1024), "rssEndMb" to mb(rssKb() * 1024),
            "sample" to sampleFile.name,
        )
    }

    private fun mb(bytes: Long): String? = if (bytes <= 0) null else "%.1f".format(bytes / 1024.0 / 1024.0)


    private fun cpuTimeMs(): Long = runCatching {
        val s = ProcessBuilder("ps", "-o", "time=", "-p", pid.toString()).redirectErrorStream(true).start()
            .let { it.inputStream.bufferedReader().readText().trim().also { _ -> it.waitFor() } }
        parseClock(s)
    }.getOrDefault(-1L)

    private fun rssKb(): Long = runCatching {
        ProcessBuilder("ps", "-o", "rss=", "-p", pid.toString()).redirectErrorStream(true).start()
            .let { it.inputStream.bufferedReader().readText().trim().also { _ -> it.waitFor() } }.toLong()
    }.getOrDefault(-1L)


    private fun playRounds(n: Int): List<Map<String, Any?>> = (1..n).map {
        c.reset()
        Thread.sleep(1_200)
        val r = playOnce()
        c.back(1_500)
        Thread.sleep(1_200)
        mapOf("round" to it, "firstFrameMs" to r)
    }

    private fun playOnce(): Long? {
        val t0 = System.currentTimeMillis()
        d.ui { host.graph.nav.navigate(Route.Play(PLAY_ITEM)) }
        return c.awaitFirstFrame(t0, 40_000)
    }


    private fun switchAwayBack(): Map<String, Any?> {
        val sw = com.gugaart.ui.servers.sharedServerSwitcher(host.graph)
        val es = sw.entries.value
        if (es.size < 2) return mapOf("skip" to "要 --mock-servers 预存 ≥2 台 Mock（现在 ${es.size} 台）")
        fun port(): String? = host.graph.session.session.value?.serverUrl?.substringAfterLast(':')?.takeWhile { it.isDigit() }
        val first = port() ?: return mapOf("skip" to "读不到当前服务器端口")
        val e2 = es.firstOrNull { !it.isCurrent } ?: return mapOf("skip" to "没有别台")
        val second = e2.address.substringAfterLast(':').takeWhile { it.isDigit() }
        c.reset()
        d.waitFor(15_000) { homeReady() }
        Thread.sleep(1_000)
        val tAway = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking { sw.switchTo(e2.serverId, e2.userId) }
        val awayOk = d.waitFor(20_000, 20) { port() == second }
        val awayHome = d.waitFor(20_000, 20) { homeReady() }
        val awayMs = System.currentTimeMillis() - tAway
        Thread.sleep(1_500)
        val e1 = sw.entries.value.firstOrNull { ":$first" in it.address } ?: return mapOf("awayMs" to awayMs, "skip" to "切回找不到第一台")
        val tBack = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking { sw.switchTo(e1.serverId, e1.userId) }
        var skeleton = false
        val backOk = d.waitFor(20_000, 20) {
            if (d.tree().has("desktop-home-loading")) skeleton = true
            port() == first && homeReady()
        }
        val backMs = System.currentTimeMillis() - tBack
        return mapOf(
            "awayMs" to awayMs, "awayOk" to awayOk, "awayHomeOk" to awayHome,
            "backMs" to backMs, "backOk" to backOk, "backSkeleton" to skeleton,
        )
    }

    private fun write(res: Map<String, Any?>) {
        File(out, "perf.json").writeText(json(res) + "\n")
    }

    companion object {

        const val PLAY_ITEM = "990202"


        fun parseClock(s: String): Long {
            val parts = s.trim().split(":")
            if (parts.isEmpty() || parts.size > 4 || parts.any { it.toDoubleOrNull() == null }) return -1

            val mult = longArrayOf(1L, 60L, 3600L, 86400L)
            var sec = 0.0
            for ((i, p) in parts.reversed().withIndex()) sec += p.toDouble() * mult[i]
            return (sec * 1000).toLong()
        }


        fun json(v: Any?): String = when (v) {
            null -> "null"
            is Boolean, is Int, is Long, is Double -> v.toString()
            is Map<*, *> -> v.entries.joinToString(",", "{", "}") { (k, x) -> "\"$k\":${json(x)}" }
            is List<*> -> v.joinToString(",", "[", "]") { json(it) }
            else -> "\"" + v.toString().replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""
        }
    }
}