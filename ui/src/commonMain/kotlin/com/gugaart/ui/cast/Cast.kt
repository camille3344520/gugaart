package com.gugaart.ui.cast

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.servers.jellyfinUrl
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.buildStaticStreamUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch









fun castable(itemId: String?): Boolean = !TvBoxRef.isTvBox(itemId)


internal fun castPanelFits(itemId: String?): Boolean = castable(itemId) || Cast.active != null

object Cast {

    var host: CastHost? = null

    var devices by mutableStateOf<List<CastDevice>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    var active by mutableStateOf<CastDevice?>(null)
        private set
    var status by mutableStateOf<CastStatus?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private var poller: Job? = null
    private var lastPosSec = 0L
    private val inst = listOf("InstanceID" to "0")


    suspend fun search() {
        val h = host ?: return
        if (searching) return
        searching = true
        message = null
        devices = try {
            h.discover(3_500)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        } finally {
            searching = false
        }
        if (devices.isEmpty()) message = "未找到电视" + (runCatching { h.emptyHint() }.getOrNull() ?: "")
    }


    fun start(scope: CoroutineScope, play: PlaySession, client: EmbyClient, device: CastDevice) {
        val h = host ?: return
        val c = play.controller
        if (!castable(c.currentItemId)) return
        val snap = c.value
        val source = snap.resolved?.mediaSource ?: run {
            message = "片源未就绪"
            return
        }
        val url = client.jellyfinUrl(buildStaticStreamUrl(client.urlContext, c.currentItemId, source, useExtension = true))

        val title = if (com.gugaart.ui.player.PrivatePlay.covers(snap)) com.gugaart.ui.player.PRIVATE_VIDEO else snap.item?.name ?: "gugaart"
        val startSec = (c.clock.value.positionMs / 1000).toLong().coerceAtLeast(0)
        c.pause()
        poller?.cancel()
        active = device
        status = null
        lastPosSec = startSec
        message = "正在投屏到「${device.name}」…"
        poller = scope.launch {
            val loaded = h.action(device, "SetAVTransportURI", inst + listOf("CurrentURI" to url, "CurrentURIMetaData" to didl(title, url, mimeOf(source.container)))) != null
            val playing = loaded && h.action(device, "Play", inst + ("Speed" to "1")) != null
            if (!playing) {
                message = "「${device.name}」拒绝播放此片源"
                active = null
                return@launch
            }

            var sought = startSec < 5
            var sawPlaying = false
            var polls = 0
            while (isActive) {
                polls++

                if (!sawPlaying && polls == 5) message = "正在投屏到「${device.name}」… 如电视上出现提示，请选择「允许」"
                val st = statusOf(h, device)
                if (st != null) {
                    status = st
                    st.positionSec?.let { if (sought) lastPosSec = it }
                    if (st.playing) sawPlaying = true
                    if (!sought && st.playing) {
                        h.action(device, "Seek", inst + listOf("Unit" to "REL_TIME", "Target" to hms(startSec)))
                        sought = true
                    }
                    if (sawPlaying && message?.startsWith("正在投屏到") == true) message = null

                    if (sawPlaying && sought && st.stopped) {
                        message = "电视已停止播放"
                        active = null
                        status = null
                        c.seekTo(lastPosSec * 1000.0)
                        return@launch
                    }
                }
                delay(1_000)
            }
        }
    }

    private suspend fun statusOf(h: CastHost, d: CastDevice): CastStatus? =
        parseStatus(h.action(d, "GetTransportInfo", inst), h.action(d, "GetPositionInfo", inst))

    fun togglePause(scope: CoroutineScope) {
        val d = active ?: return
        val h = host ?: return
        val pausing = status?.playing == true
        scope.launch { if (pausing) h.action(d, "Pause", inst) else h.action(d, "Play", inst + ("Speed" to "1")) }
    }

    fun seekBy(scope: CoroutineScope, deltaSec: Long) {
        val d = active ?: return
        val h = host ?: return
        val target = (lastPosSec + deltaSec).coerceAtLeast(0)
        lastPosSec = target
        scope.launch { h.action(d, "Seek", inst + listOf("Unit" to "REL_TIME", "Target" to hms(target))) }
    }


    fun stop(scope: CoroutineScope, play: PlaySession?, resume: Boolean) {
        val d = active ?: return
        poller?.cancel()
        poller = null
        active = null
        status = null
        message = null
        val pos = lastPosSec
        scope.launch { host?.action(d, "Stop", inst) }
        play?.controller?.let { c ->
            c.seekTo(pos * 1000.0)
            if (resume) c.play()
        }
    }

    internal fun resetForTest() {
        poller?.cancel()
        poller = null
        devices = emptyList()
        active = null
        status = null
        message = null
    }
}
