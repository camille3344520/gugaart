package com.gugaart.desktop.mac.accept

import com.gugaart.desktop.mac.SystemNowPlayingCenter
import com.gugaart.ui.update.updater
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerPrefsStore
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.LibraryQuery
import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.awt.event.KeyEvent
import kotlinx.coroutines.runBlocking
import kotlin.math.abs






internal object AcceptReplay {

    private const val TAIL_SEC = 5.0

    fun run(c: Ctx) {
        val base = runCatching { c.client().address.baseUrl }.getOrNull().orEmpty()
        if (!(base.startsWith("http://127.0.0.1:") || base.startsWith("http://localhost:"))) return c.skip("replay", "放完再放", "不是 Mock：加 --mock 再跑")
        c.graph.updater.dismiss()

        val sound = PlayerPrefsStore(c.graph.deps.local)
        sound.set { it.copy(muted = true) }
        try {
            body(c)
        } finally {
            sound.set { it.copy(muted = false) }
        }
    }

    private fun movie(c: Ctx): BaseItemDto? = runBlocking {
        c.client().getItems(LibraryQuery(includeItemTypes = listOf("Movie"), recursive = true, limit = 30)).items.firstNotNullOfOrNull { m ->
            runCatching { c.client().getItem(m.id) }.getOrNull()?.takeIf { full ->
                val src = full.mediaSources?.firstOrNull()
                src != null && src.isRemote != true && src.mediaStreams.orEmpty().any { it.type == "Video" && it.codec == "h264" }
            }
        }
    }

    private fun body(c: Ctx) {
        val d = c.d
        val item = movie(c) ?: return c.check("replay", "放完再放", Verdict.Fail, "Mock 里找不到本地文件的 h264 电影")
        c.nav(Route.Item(item.id), 2_000)
        val t0 = System.currentTimeMillis()
        c.nav(Route.Play(item.id), 200)
        if (c.awaitFirstFrame(t0) == null) return c.check("replay", "放完再放", Verdict.Fail, "没出首帧：${c.controller?.snapshot?.value?.error}")
        val muted = c.mpv("mute") == "yes"
        c.expect("replay-mute", "全程静音", muted, values = mapOf("mpv mute" to c.mpv("mute"), "片子" to item.name))
        if (!muted) return c.back(1_500)
        val dur = c.controller!!.clock.value.durationMs / 1000.0
        Thread.sleep(1_500)


        RemoteCommands.invoke("pauseCommand")
        val paused = d.waitFor(3_000) { c.mpv("pause") == "yes" }
        Thread.sleep(600)
        val p0 = pos(c)
        val card0 = card()
        RemoteCommands.invoke("playCommand")
        val resumed = d.waitFor(3_000) { c.mpv("pause") == "no" }
        Thread.sleep(1_500)
        val p1 = pos(c)
        c.expect(
            "replay-middle", "放到一半，从卡片暂停再播放：停住、接着放，不从头来",
            paused && resumed && card0.paused && card().playing && p0 != null && p1 != null && p1 > p0 && p1 < p0 + 5,
            values = mapOf("位置" to "$p0 → $p1", "停着时的卡片" to card0, "放着时的卡片" to card()),
        )

        RemoteCommands.send(RemoteCommands.PAUSE)
        val routed = d.waitFor(3_000) { c.mpv("pause") == "yes" }
        if (routed) {
            RemoteCommands.send(RemoteCommands.TOGGLE)
            val on = d.waitFor(3_000) { c.mpv("pause") == "no" }
            c.expect("replay-key-middle", "放到一半，按媒体键（系统的媒体服务转过来）：停住、再按接着放", on)
        } else c.skip("replay-key-middle", "媒体键（系统的媒体服务转过来）", "发出去的「暂停」没有到这个应用：后面不用这条路")


        val keys = spaceWorks(c)
        if (keys) c.expect("replay-space-middle", "放到一半，按空格：停住、再按接着放", true)


        if (!toEnd(c, "replay-end-1", "拖到片尾、放完：结束页出来，卡片写成停着", dur)) return c.back(1_500)
        RemoteCommands.invoke("playCommand")
        again(c, "replay-play", "放完以后，卡片上的「播放」：从头再放", 0.0)


        if (!toEnd(c, "replay-end-2", "第二次放完：结束页又出来", dur)) return c.back(1_500)
        if (routed) RemoteCommands.send(RemoteCommands.TOGGLE) else RemoteCommands.invoke("togglePlayPauseCommand")
        again(c, "replay-key", if (routed) "放完以后，按媒体键（系统的媒体服务转过来）：从头再放" else "放完以后，「播放 / 暂停」命令：从头再放", 0.0)


        if (!toEnd(c, "replay-end-3", "第三次放完：结束页又出来", dur)) return c.back(1_500)
        RemoteCommands.invoke("changePlaybackPositionCommand", 20.0)
        again(c, "replay-seek", "放完以后，在卡片上拖到 0:20：从那里放起", 20.0)


        if (!toEnd(c, "replay-end-4", "第四次放完：结束页又出来", dur)) return c.back(1_500)
        val button = d.tree().tag("player-ended-again")
        if (button != null) d.click(button)
        again(c, "replay-button", "放完以后，点「重新播放」：从头再放", 0.0, mapOf("按钮在" to (button != null)))
        if (keys) c.expect("replay-button-keys", "点过「重新播放」以后，空格键照样暂停、继续", spaceWorks(c))
        if (!toEnd(c, "replay-end-5", "第五次放完：结束页又出来", dur)) return c.back(1_500)
        if (keys) {
            d.key(KeyEvent.VK_SPACE, ' ')
            again(c, "replay-space", "放完以后，按空格键：从头再放", 0.0)
        } else {
            c.skip("replay-space", "放完以后，按空格键：从头再放", "放到一半时空格也没有反应：窗口在不在前面 = ${d.ui { d.window.isFocused }}")
            RemoteCommands.invoke("playCommand")
            d.waitFor(15_000, 50) { c.controller?.snapshot?.value?.phase == PlayPhase.Ready && !hasEnded(c) }
            Thread.sleep(1_500)
        }

        pip(c, dur)
        c.back(1_500)
        c.expect("replay-cleared", "离开播放器：卡片清空", SystemNowPlayingCenter.readBack()?.first == 0)
    }


    private fun pip(c: Ctx, dur: Double) {
        val d = c.d
        val pip = c.host.engines?.pictureInPicture ?: return c.skip("replay-pip", "画中画小窗里放完再放", "这次运行没有画中画")
        d.ui { pip.toggle() }
        if (!d.waitFor(6_000, 50) { pip.active }) return c.skip("replay-pip", "画中画小窗里放完再放", "小窗没有开出来：${c.host.engines.pipReport()?.get("error")}")
        Thread.sleep(1_500)
        if (toEnd(c, "replay-pip-end", "小窗开着放完", dur)) {
            val asked = PipWindow.paused(pip)
            c.host.engines.pipResetStats()
            PipWindow.press(pip, play = true)
            again(c, "replay-pip", "小窗里放完以后，按小窗上的播放：从头再放", 0.0, mapOf("放完时系统问「停着吗」" to asked, "小窗还开着" to pip.active, "小窗收到的帧" to { c.host.engines.pipReport()?.get("frames") }))
        }
        d.ui { if (pip.active) pip.toggle() }
        d.waitFor(6_000, 50) { !pip.active }
        Thread.sleep(1_000)
    }



    private fun pos(c: Ctx): Double? = c.mpv("time-pos")?.toDoubleOrNull()


    private fun spaceWorks(c: Ctx): Boolean {
        c.d.key(KeyEvent.VK_SPACE, ' ')
        if (!c.d.waitFor(3_000) { c.mpv("pause") == "yes" }) return false
        c.d.key(KeyEvent.VK_SPACE, ' ')
        return c.d.waitFor(3_000) { c.mpv("pause") == "no" }
    }

    private fun hasEnded(c: Ctx) = c.d.tree().has("player-ended")


    private data class Card(val rate: Double?, val elapsed: Double?, val state: Long?) {
        val paused get() = rate == 0.0 && state == 2L
        val playing get() = rate == 1.0 && state == 1L
        override fun toString() = "速率 $rate · 位置 $elapsed · 状态 $state"
    }

    private fun card(): Card {
        val info = SystemNowPlayingCenter.readBackInfo().orEmpty()
        fun of(key: String) = info.entries.firstOrNull { it.key.endsWith(key) }?.value?.toDoubleOrNull()
        return Card(of("InfoPropertyPlaybackRate"), of("ElapsedPlaybackTime"), SystemNowPlayingCenter.readBack()?.second)
    }


    private fun toEnd(c: Ctx, id: String, title: String, dur: Double): Boolean {
        val d = c.d
        RemoteCommands.invoke("changePlaybackPositionCommand", dur - TAIL_SEC)
        val near = d.waitFor(4_000) { (pos(c) ?: 0.0) > dur - TAIL_SEC - 3 }
        val ended = d.waitFor(20_000) { c.controller?.snapshot?.value?.phase == PlayPhase.Ended && hasEnded(c) }
        Thread.sleep(1_200)
        val now = card()
        c.expect(id, title, near && ended && now.paused, values = mapOf("拖到了片尾" to near, "结束页" to ended, "卡片" to now, "片长（秒）" to dur), shots = listOf(d.shot(id, title)))
        return ended
    }


    private fun again(c: Ctx, id: String, title: String, from: Double, extra: Map<String, Any?> = emptyMap()) {
        val d = c.d
        val t0 = System.currentTimeMillis()
        val up = d.waitFor(15_000, 50) { c.controller?.snapshot?.value?.let { it.phase == PlayPhase.Ready && it.switching == null } == true && !hasEnded(c) }
        val took = System.currentTimeMillis() - t0
        val seen = ArrayList<Double>()
        repeat(12) {
            pos(c)?.let { seen += it }
            Thread.sleep(250)
        }
        val now = card()
        val fps = c.mpv("estimated-vf-fps")?.toDoubleOrNull()
        val first = seen.firstOrNull()
        val rising = seen.size > 8 && seen.zipWithNext().all { (a, b) -> b >= a } && seen.last() > seen.first() + 1.5
        c.expect(
            id, title,
            up && first != null && abs(first - from) < 5 && rising && (fps ?: 0.0) > 5 && c.mpv("pause") == "no" && now.playing && !hasEnded(c),
            values = mapOf(
                "结束页收掉（毫秒）" to if (up) took else null, "位置（秒）" to seen.joinToString(" ") { "%.1f".format(it) }, "画面（帧 / 秒）" to fps?.let { "%.1f".format(it) }, "卡片" to now,
            ) + extra.mapValues { (_, v) -> if (v is Function0<*>) v() else v },
            shots = listOf(d.shot(id, title)),
        )
    }
}


internal object RemoteCommands {
    const val PLAY = 0
    const val PAUSE = 1
    const val TOGGLE = 2

    private fun interface Done : Callback {
        fun invoke(block: Pointer?, statuses: Pointer?)
    }

    private val done = Done { _, _ -> }


    private val completion: Memory by lazy {
        Memory(48).apply {
            setPointer(0, NativeLibrary.getInstance("System").getGlobalVariableAddress("_NSConcreteGlobalBlock"))
            setInt(8, 1 shl 28)
            setInt(12, 0)
            setPointer(16, CallbackReference.getFunctionPointer(done))
            setPointer(24, share(32))
            setLong(32, 0)
            setLong(40, 32)
        }
    }


    fun invoke(command: String, sec: Double? = null) = Objc.onMain {
        val cmd = Objc.msg(Objc.msg(Objc.cls("MPRemoteCommandCenter"), "sharedCommandCenter")!!, command)!!
        val event = if (sec == null) Objc.msg(cmd, "newCommandEvent") else Objc.msg(cmd, "newCommandEventWithPositionTime:", sec)
        Objc.send(cmd, "invokeCommandWithEvent:completion:", event, completion)
    }


    fun send(command: Int): Boolean = runCatching {
        NativeLibrary.getInstance("/System/Library/PrivateFrameworks/MediaRemote.framework/MediaRemote").getFunction("MRMediaRemoteSendCommand").invokeInt(arrayOf<Any?>(command, null)).and(0xff) != 0
    }.getOrDefault(false)
}


private object PipWindow {
    private fun field(o: Any, name: String): Any? = o.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(o)
    private fun ends(pip: Any): Pair<Pointer, Pointer> = field(pip, "host")!!.let { (field(it, "delegate") as Pointer) to (field(it, "controller") as Pointer) }

    fun press(pip: Any, play: Boolean) = ends(pip).let { (delegate, controller) ->
        Objc.onMain { Objc.send(delegate, "pictureInPictureController:setPlaying:", controller, if (play) 1 else 0) }
    }

    fun paused(pip: Any): Boolean = ends(pip).let { (delegate, controller) ->
        Objc.onMain { Objc.msgBool(delegate, "pictureInPictureControllerIsPlaybackPaused:", controller) }
    }
}
