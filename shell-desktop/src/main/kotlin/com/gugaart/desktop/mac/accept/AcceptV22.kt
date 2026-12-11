package com.gugaart.desktop.mac.accept

import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.update.updater
import com.gugaart.ui.player.PersonMasking
import com.gugaart.ui.subtitle.AiConfig
import com.gugaart.ui.subtitle.AiConfigState
import com.gugaart.ui.subtitle.LocalSubtitles
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.core.LibraryQuery
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.InetSocketAddress

/**
 * 2.2 在 Mac 上能验的几项（只在 Mock 上跑；数据目录是全新的 Mock 目录）：
 *  - 6 转成简体、7 AI 翻译（本机 18000–19999 起一个假的 OpenAI 兼容接口，回「译：原文」）；
 *  - 10 预告与花絮 + 防剧透；11 应用锁（只走密码，不弹触控 ID）；15 弹幕避开人物（真取帧 + Vision）；5 对白增强 / 增益（包里的 libmpv 真放）。
 *  9（触屏手势）/ 12（换线路）/ 13（电视）/ 14（手机）不在 Mac 上：记 skip。
 */
internal object AcceptV22 {
    fun run(c: Ctx) {
        c.reset()
        val base = runCatching { c.client().address.baseUrl }.getOrNull().orEmpty()
        if (!(base.startsWith("http://127.0.0.1:") || base.startsWith("http://localhost:"))) {
            c.skip("v22", "2.2 新功能", "不是 Mock：加 --mock 再跑")
            return
        }
        c.graph.updater.dismiss()
        val store = c.settingsStoreOf() ?: com.gugaart.ui.data.GugaSettingsStore(c.graph.deps.local)
        val orig = store.prefs.value
        try {
            subtitles(c)
            extras(c, store)
            lock(c, store)
            personMask(c, store)
            audioBoost(c, store)
        } finally {
            store.update {
                it.copy(
                    spoilerGuard = orig.spoilerGuard, danmakuAvoidPeople = orig.danmakuAvoidPeople, appLock = orig.appLock,
                    dialogueBoost = orig.dialogueBoost, audioGainDb = orig.audioGainDb,
                )
            }
        }
        c.skip("v22-gestures", "9 长按倍速滑动 / 双指缩放", "触屏手势，Mac 上没有（夹具 PlayerShotsTest 在 Windows 跑）")
        c.skip("v22-lines", "12 自动换线路", "会话层公共代码，LineCandidatesTest 覆盖；真机换线在 Windows 模拟器上测")
        c.skip("v22-phone-login", "13 手机扫码登录电视", "只有电视版式；局域网小网页 PhoneFormTest 在本机真跑过一来一回")
        c.skip("v22-audio-only", "14 只听声音", "只在安卓手机 / iPhone")
    }

    private fun openSubPanel(c: Ctx): Boolean {
        val d = c.d
        c.wakeControls()
        if (!d.tree().has("panel-sub")) {
            d.tree().nodes.firstOrNull { (it.tag == "word" || it.tag == "word-on") && it.desc.any { s -> s.startsWith("字幕") } }?.let { d.click(it) }
            d.waitFor(3_000) { d.tree().has("panel-sub") }
        }
        Thread.sleep(500)
        return d.tree().has("panel-sub")
    }

    private fun clickLink(c: Ctx, text: String): Boolean {
        val n = c.d.tree().nodes.firstOrNull { node -> node.desc.any { it == text } || node.texts.any { it == text } } ?: return false
        c.d.click(n)
        return true
    }

    /** 假的 OpenAI 兼容接口：每行「n|原文」回「n|译：原文」。 */
    private fun fakeAi(): HttpServer? {
        val json = Json { ignoreUnknownKeys = true }
        for (i in 0 until 20) {
            val port = 18000 + kotlin.random.Random.nextInt(2000)
            val server = runCatching { HttpServer.create(InetSocketAddress("127.0.0.1", port), 0) }.getOrNull() ?: continue
            server.createContext("/v1/chat/completions") { ex ->
                val body = ex.requestBody.readBytes().decodeToString()
                val user = runCatching {
                    json.parseToJsonElement(body).jsonObject["messages"]!!.jsonArray.last().jsonObject["content"]!!.jsonPrimitive.content
                }.getOrDefault("")
                val lines = user.substringAfter("要翻译的：\n", "").lines().filter { it.contains('|') }
                val out = lines.joinToString("\n") { l -> l.substringBefore('|') + "|译：" + l.substringAfter('|') }
                val resp = buildJsonObject {
                    put("choices", buildJsonArray {
                        add(buildJsonObject { put("message", buildJsonObject { put("role", "assistant"); put("content", out) }) })
                    })
                }.toString().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json")
                ex.sendResponseHeaders(200, resp.size.toLong())
                ex.responseBody.use { it.write(resp) }
            }
            server.start()
            return server
        }
        return null
    }

    /** 6 转成简体、7 AI 翻译：一部带外挂文字字幕的片。 */
    private fun subtitles(c: Ctx) {
        val d = c.d
        val client = c.client()
        val pick = runCatching {
            val list = runBlocking { client.getItems(LibraryQuery(includeItemTypes = listOf("Movie", "Episode"), recursive = true, limit = 80)).items }
            list.take(60).firstNotNullOfOrNull { m ->
                val st = runCatching { runBlocking { client.getItem(m.id).mediaSources.firstOrNull()?.mediaStreams.orEmpty() } }.getOrNull().orEmpty()
                st.firstOrNull { it.type == "Subtitle" && it.isExternal == true && it.codec in setOf("srt", "subrip", "ass", "ssa") }?.let { m to it.index }
            }
        }.getOrNull()
        if (pick == null) {
            c.skip("v22-simplify", "6 转成简体", "Mock 里没有带外挂文字字幕的片")
            c.skip("v22-ai", "7 AI 翻译", "Mock 里没有带外挂文字字幕的片")
            return
        }
        val (item, subIdx) = pick
        c.nav(Route.Play(item.id), 1_500)
        c.awaitFirstFrame(System.currentTimeMillis())
        c.controller?.selectSubtitle(subIdx)
        d.waitFor(10_000) { c.mpv("sid").let { it != null && it != "no" } }
        // ---- 6：Mock 的字幕本来就是简体（会回「已经是简体」）——先挂一条繁体的（仅本次），再转
        val trad = buildString {
            for (i in 0 until 3600) {
                fun t(sec: Int) = "%02d:%02d:%02d,000".format(sec / 3600, sec / 60 % 60, sec % 60)
                append(i + 1).append('\n').append(t(i * 2)).append(" --> ").append(t(i * 2 + 2)).append('\n').append("這是繁體字幕，測試轉換第 ").append(i + 1).append(" 句\n\n")
            }
        }
        val tradSub = LocalSubtitles.add(item.id, trad, com.gugaart.ui.subtitle.SubFormat.Srt, "繁體 · 验收 · 仅本次", "chi")
        c.controller?.reload(com.gugugaga.app.player.PlayController.ReloadPatch(subtitle = com.gugugaga.app.player.PlayController.Box(tradSub.index)), "验收：繁体字幕")
        val tradShown = d.waitFor(20_000, pollMs = 250) { c.mpv("sub-text").orEmpty().contains("繁體") }
        val opened = openSubPanel(c)
        val clicked = clickLink(c, "转成简体")
        val local = d.waitFor(20_000) { (c.controller?.snapshot?.value?.subtitleIndex ?: -1) > tradSub.index }
        val text6 = d.waitFor(15_000, pollMs = 250) { c.mpv("sub-text").orEmpty().contains("这是繁体字幕，测试转换") }
        val sh6 = d.shot("v22-simplify", "转成简体：繁体那条转好、本次加载并选上，画面上是简体")
        c.expect(
            "v22-simplify", "6 字幕面板「转成简体」→ 繁体字幕转好的一条当本次外挂加载并选上，画面上是简体",
            tradShown && opened && clicked && local && text6,
            values = mapOf("片" to item.name, "繁体上屏" to tradShown, "面板" to opened, "点到" to clicked, "字幕序号" to c.controller?.snapshot?.value?.subtitleIndex, "sub-text" to c.mpv("sub-text")?.take(40)),
            shots = listOf(sh6),
        )
        // ---- 7
        c.controller?.selectSubtitle(subIdx)
        d.waitFor(8_000) { c.controller?.snapshot?.value?.subtitleIndex == subIdx }
        val server = fakeAi()
        if (server == null) {
            c.skip("v22-ai", "7 AI 翻译", "18000–19999 没有空端口")
            c.back(1_500)
            return
        }
        val secure = c.graph.deps.secure
        val before = runBlocking { AiConfig.load(secure) }
        try {
            runBlocking { AiConfigState.save(secure, AiConfig("http://127.0.0.1:${server.address.port}/v1", "test-key", "fake-model")) }
            val opened7 = openSubPanel(c)
            val clicked7 = clickLink(c, "AI 翻译成中文")
            val shown = d.waitFor(45_000, pollMs = 300) { c.mpv("sub-text").orEmpty().contains("译：") }
            val sh7 = d.shot("v22-ai", "AI 翻译：假接口回的「译：」行出现在画面上")
            c.expect(
                "v22-ai", "7 字幕面板「AI 翻译成中文」→ 调 OpenAI 兼容接口（本机假接口），译文加载并显示",
                opened7 && clicked7 && shown,
                values = mapOf(
                    "面板" to opened7, "点到" to clicked7, "sub-text" to c.mpv("sub-text")?.take(60),
                    "进度" to com.gugaart.ui.subtitle.SubtitleTranslate.current?.let { "${it.done}/${it.total} ${it.failed ?: ""}" },
                ),
                shots = listOf(sh7),
            )
        } finally {
            com.gugaart.ui.subtitle.SubtitleTranslate.stop()
            runBlocking { AiConfigState.save(secure, before) }
            server.stop(0)
        }
        c.back(1_500)
    }

    /** 10 预告与花絮（详情页一排卡）+ 防剧透（没看过的集简介隐藏）。 */
    private fun extras(c: Ctx, store: com.gugaart.ui.data.GugaSettingsStore) {
        val d = c.d
        val client = c.client()
        val movie = runCatching {
            val list = runBlocking { client.getItems(LibraryQuery(includeItemTypes = listOf("Movie"), recursive = true, limit = 80)).items }
            list.firstOrNull { m -> runCatching { runBlocking { client.getSpecialFeatures(m.id).isNotEmpty() || client.getLocalTrailers(m.id).isNotEmpty() } }.getOrDefault(false) }
        }.getOrNull()
        if (movie == null) {
            c.skip("v22-extras", "10 预告与花絮", "Mock 里没有带花絮 / 预告的电影")
        } else {
            c.nav(Route.Item(movie.id), 2_500)
            // 详情页往下滚到那一排
            var found = d.waitFor(4_000) { d.tree().has("detail-extras") }
            repeat(8) {
                if (found) return@repeat
                val (w, h) = d.ui { d.window.width to d.window.height }
                d.wheel(w / 2.0, h / 2.0, 5)
                found = d.waitFor(800) { d.tree().has("detail-extras") }
            }
            Thread.sleep(800)
            val sh = d.shot("v22-extras", "详情页：预告与花絮一排")
            c.expect(
                "v22-extras", "10 详情页有「预告与花絮」一排（LocalTrailers / SpecialFeatures）",
                found && d.tree().has("extra-0"),
                values = mapOf("片" to movie.name, "卡" to d.tree().tags { it.startsWith("extra-") }.size, "文字" to d.tree().textUnder("detail-extras")?.take(120)),
                shots = listOf(sh),
            )
            c.back(800)
        }
        // 防剧透
        store.update { it.copy(spoilerGuard = true) }
        val series = runCatching { runBlocking { client.getItems(LibraryQuery(includeItemTypes = listOf("Series"), recursive = true, limit = 20)).items }.firstOrNull() }.getOrNull()
        if (series == null) {
            c.skip("v22-spoiler", "10 防剧透", "Mock 里没有剧")
            return
        }
        c.nav(Route.Item(series.id), 3_000)
        var hidden = d.waitFor(5_000) { d.tree().allText().contains(com.gugaart.ui.data.SPOILER_NOTE) }
        repeat(6) {
            if (hidden) return@repeat
            val (w, h) = d.ui { d.window.width to d.window.height }
            d.wheel(w / 2.0, h / 2.0, 5)
            hidden = d.waitFor(800) { d.tree().allText().contains(com.gugaart.ui.data.SPOILER_NOTE) }
        }
        val sh = d.shot("v22-spoiler", "防剧透开：没看过的集简介隐藏、分集图糊")
        c.expect("v22-spoiler", "10 防剧透开：剧详情里没看过的集写「${com.gugaart.ui.data.SPOILER_NOTE}」", hidden, values = mapOf("剧" to series.name), shots = listOf(sh))
        c.human("v22-spoiler-blur", "防剧透：分集图打糊", "看 v22-spoiler（没看过的集的图是糊的）", shots = listOf(sh))
        store.update { it.copy(spoilerGuard = false) }
        c.back(800)
    }

    /** 11 应用锁：设了 4 位密码、离开「立即」上锁 → 回来出锁屏；错一次提示；对了解开。只点数字键，不弹触控 ID。 */
    private fun lock(c: Ctx, store: com.gugaart.ui.data.GugaSettingsStore) {
        val d = c.d
        val secure = c.graph.deps.secure
        val pin = "2580"
        runBlocking { AppLock.save(secure, pin) }
        store.update { it.copy(appLock = true, appLockAfterMin = 0, appLockBio = false) }
        d.ui {
            AppLock.enabled = true
            AppLock.afterMin = 0
            AppLock.onHidden()
            AppLock.onShown()
        }
        val shown = d.waitFor(5_000) { d.tree().has("app-lock") }
        val sh1 = d.shot("v22-lock", "应用锁：回到应用出锁屏")
        fun press(digits: String) = digits.forEach { ch -> d.tree().tag("lock-key-$ch")?.let { d.click(it) }; Thread.sleep(150) }
        press("1111")
        val wrong = d.waitFor(3_000) { d.tree().has("lock-msg") }
        val msg = d.tree().textUnder("lock-msg")
        val sh2 = d.shot("v22-lock-wrong", "应用锁：输错一次")
        press(pin)
        val open = d.waitFor(5_000) { !d.tree().has("app-lock") }
        c.expect(
            "v22-lock", "11 应用锁：离开「立即」后回来上锁；错的密码有提示；对的密码解开",
            shown && wrong && open,
            values = mapOf("锁屏" to shown, "错了的提示" to msg, "解开" to open),
            shots = listOf(sh1, sh2),
        )
        store.update { it.copy(appLock = false) }
        runBlocking { AppLock.clear(secure) }
        d.ui { AppLock.enabled = false }
    }

    /** 15 弹幕避开人物：开着时播放器里那一路真跑（取帧 → Vision）。Mock 的样片没有人，只看出遮罩、不崩。 */
    private fun personMask(c: Ctx, store: com.gugaart.ui.data.GugaSettingsStore) {
        val d = c.d
        val seg = PersonMasking.segmenter
        if (seg == null) {
            c.skip("v22-people", "15 弹幕避开人物", "这台 Mac 没装分割器（macOS 12 以下？）")
            return
        }
        store.update { it.copy(danmakuAvoidPeople = true) }
        val client = c.client()
        val movie = runCatching { runBlocking { client.getItems(LibraryQuery(includeItemTypes = listOf("Movie"), recursive = true, limit = 5)).items }.firstOrNull() }.getOrNull()
        if (movie == null) {
            c.skip("v22-people", "15 弹幕避开人物", "Mock 里没有电影")
            return
        }
        c.nav(Route.Play(movie.id), 1_500)
        c.awaitFirstFrame(System.currentTimeMillis())
        Thread.sleep(2_000)
        val engine = c.controller?.engineFlow?.value
        val t0 = System.nanoTime()
        val frame = runCatching { runBlocking { engine?.frameSource?.sample(PersonMasking.SAMPLE_WIDTH) } }.getOrNull()
        val tFrame = (System.nanoTime() - t0) / 1_000_000
        val t1 = System.nanoTime()
        val mask = frame?.let { f -> runCatching { runBlocking { seg.segment(f) } }.getOrNull() }
        val tMask = (System.nanoTime() - t1) / 1_000_000
        val share = mask?.let { m -> (0 until m.width * m.height).count { (m.alpha[it].toInt() and 0xFF) > 128 }.toDouble() / (m.width * m.height) }
        val sh = d.shot("v22-people", "避开人物开着播放（Mock 样片没有人）")
        c.expect(
            "v22-people", "15 避开人物开着：播放器取得到 256 宽小帧，Vision 回遮罩，播放照常",
            frame != null && mask != null && c.controller?.snapshot?.value?.phase == PlayPhase.Ready,
            values = mapOf(
                "帧" to frame?.let { "${it.width}x${it.height}" }, "取帧ms" to tFrame, "遮罩" to mask?.let { "${it.width}x${it.height}" },
                "分割ms" to tMask, "人占" to share?.let { "%.2f".format(it) },
            ),
            shots = listOf(sh),
        )
        c.back(1_500)
        store.update { it.copy(danmakuAvoidPeople = false) }
    }

    /**
     * 5 对白增强 / 音量增益：用包里那份 libmpv 真放。MPVKit 的 FFmpeg 没有 dynaudnorm / alimiter，缺一个滤镜整条音频就没了
     * （Audio: no audio）；这里看开着两样时 audio-out-params 还在、时间在走、af 只有 equalizer、增益走 volume-gain。
     */
    private fun audioBoost(c: Ctx, store: com.gugaart.ui.data.GugaSettingsStore) {
        val client = c.client()
        val movie = runCatching { runBlocking { client.getItems(LibraryQuery(includeItemTypes = listOf("Movie"), recursive = true, limit = 5)).items }.firstOrNull() }.getOrNull()
        if (movie == null) {
            c.skip("v22-audio-boost", "5 对白增强 / 音量增益", "Mock 里没有电影")
            return
        }
        store.update { it.copy(dialogueBoost = true, audioGainDb = 6) }
        c.nav(Route.Play(movie.id), 1_500)
        c.awaitFirstFrame(System.currentTimeMillis())
        Thread.sleep(2_500)
        val af = c.host.mpv("af")
        val gain = c.host.mpv("volume-gain")?.toDoubleOrNull()
        val rate = c.host.mpv("audio-out-params/samplerate")
        // 48 kHz 的样片：MPVKit 的 coreaudio 在 MacBook Air 扬声器上打不开，退到 avfoundation（MpvAppleOptions.ao）
        val ao = c.host.mpv("current-ao")
        val p1 = c.host.mpv("time-pos")?.toDoubleOrNull()
        Thread.sleep(2_000)
        val p2 = c.host.mpv("time-pos")?.toDoubleOrNull()
        // 中途关掉：af 清掉、增益回 0，声音还在
        store.update { it.copy(dialogueBoost = false, audioGainDb = 0) }
        Thread.sleep(1_000)
        val afOff = c.host.mpv("af")
        val gainOff = c.host.mpv("volume-gain")?.toDoubleOrNull()
        val rateOff = c.host.mpv("audio-out-params/samplerate")
        c.expect(
            "v22-audio-boost", "5 对白增强 + 增益 6 dB 开着：有声音（audio-out-params 在）、时间在走；af 只有 equalizer，增益走 volume-gain；关掉后复原",
            rate != null && p1 != null && p2 != null && p2 > p1 + 1 && af.orEmpty().contains("equalizer") && !af.orEmpty().contains("dynaudnorm") &&
                gain == 6.0 && gainOff == 0.0 && rateOff != null && !afOff.orEmpty().contains("gugaboost"),
            values = mapOf("ao" to ao, "af" to af, "volume-gain" to gain, "采样率" to rate, "time-pos" to "$p1 → $p2", "关后 af" to afOff, "关后增益" to gainOff, "关后采样率" to rateOff),
        )
        c.back(1_500)
    }
}
