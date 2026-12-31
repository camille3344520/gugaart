package com.gugaart.desktop.win

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.player.CardArtOwner
import com.gugaart.ui.player.LocalPlaySessionSink
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.mediaCardLine
import com.gugaart.ui.player.mediaCardPictures
import com.gugaart.ui.player.mediaCardText
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.sun.jna.Native
import com.sun.jna.Pointer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference








internal enum class CardStatus(val native: Int) { Stopped(2), Playing(3), Paused(4) }


internal data class SystemCard(val title: String, val line: String, val status: CardStatus, val canPlay: Boolean, val next: Boolean, val prev: Boolean, val picture: Boolean)


internal enum class MediaKey(val native: Int) {
    Play(0), Pause(1), Next(6), Previous(7);

    companion object {
        fun of(native: Int): MediaKey? = entries.firstOrNull { it.native == native }
    }
}





internal fun systemCardOf(snap: PlayerSnapshot, locked: Boolean, leftover: Boolean = false): SystemCard? {
    if (snap.title.isEmpty() || snap.item?.id != snap.itemId) return null
    val dead = snap.phase == PlayPhase.Error || snap.phase == PlayPhase.External
    val status = when {
        dead -> CardStatus.Stopped
        leftover -> CardStatus.Playing
        snap.phase == PlayPhase.Ended && snap.switching == null -> CardStatus.Stopped
        snap.paused -> CardStatus.Paused
        else -> CardStatus.Playing
    }
    val text = mediaCardText(snap.title, mediaCardLine(snap.item, snap.subtitle), locked)
    return SystemCard(text.title, text.subtitle.orEmpty(), status, canPlay = !dead, next = snap.next != null, prev = snap.prev != null, picture = text.picture)
}


internal interface MediaCardHost {
    fun show(card: SystemCard, picture: ByteArray?)

    fun clear()
    fun close()
}


internal class CardSource(
    val snapshot: StateFlow<PlayerSnapshot>,

    val pictures: (PlayerSnapshot) -> List<String>,
    val onKey: (MediaKey) -> Unit,

    val server: () -> String? = { null },

    val secret: (PlayerSnapshot) -> Boolean = com.gugaart.ui.player.PrivatePlay::covers,

    val fill: (PlayerSnapshot) -> PlayerSnapshot = { it },
)




internal class MediaCardFeed(
    private val scope: CoroutineScope,
    private val host: MediaCardHost,
    private val locked: () -> Flow<Boolean>,

    private val load: suspend (String) -> ByteArray?,
) {
    private var source: CardSource? = null
    private var job: Job? = null

    private val leftover = MutableStateFlow(false)

    fun attach(s: CardSource) {
        detach()
        source = s
        job = scope.launch { follow(s) }
    }

    fun detach() {
        if (source == null) return
        source = null
        job?.cancel()
        job = null
        host.clear()
    }


    fun key(k: MediaKey) {
        if (k == MediaKey.Pause) leftover.value = false
        source?.onKey?.invoke(k)
    }

    private suspend fun follow(s: CardSource) = coroutineScope {
        var card: SystemCard? = null
        var art: ByteArray? = null
        var artUrl: String? = null
        val owner = CardArtOwner()
        var artJob: Job? = null
        var moving = false
        leftover.value = false
        fun put(bytes: ByteArray?, url: String?) {
            artUrl = url
            if (bytes === art) return
            art = bytes
            card?.let { if (it.picture) host.show(it, bytes) }
        }
        combine(s.snapshot, locked(), leftover) { snap, lock, _ -> snap to lock }.collect { (snap, lock) ->
            if (card == null && snap.framedItemId != snap.itemId) return@collect

            if (snap.switching == null || !snap.paused) leftover.value = false
            else if (!moving) leftover.value = card?.status.let { it != null && it != CardStatus.Paused }
            moving = snap.switching != null
            val secret = s.secret(snap)
            val now = systemCardOf(s.fill(snap), lock || secret, leftover.value) ?: return@collect
            if (now != card) {
                card = now
                host.show(now, art.takeIf { now.picture })
            }

            if (secret) return@collect

            if (!owner.due(s.server(), snap)) return@collect
            artJob?.cancel()
            val urls = runCatching { s.pictures(snap) }.getOrDefault(emptyList())
            if (art != null && urls.firstOrNull() == artUrl) return@collect
            artJob = launch {
                val old = launch {
                    delay(ART_KEEP_MS)
                    put(null, null)
                }
                for (url in urls) {
                    val bytes = try {
                        load(url)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        null
                    } ?: continue
                    old.cancel()
                    put(bytes, url)
                    return@launch
                }
                old.cancel()
                put(null, null)
            }
        }
    }

    companion object {

        const val ART_KEEP_MS = 2_000L
    }
}


internal class WindowsNowPlaying(private val graph: AppGraph, frame: () -> java.awt.Frame?) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val host = WindowsMediaCard(
        window = { frame()?.takeIf { it.isDisplayable }?.let { Pointer.nativeValue(Native.getComponentPointer(it)) } ?: 0L },
        onKey = { k -> scope.launch { feed.key(k) } },
        log = { line -> scope.launch { graph.log.warn(line) } },
    )
    private val feed: MediaCardFeed = MediaCardFeed(scope, host, ::locked) { url -> graph.images.load(url)?.let { withContext(Dispatchers.Default) { cardPicture(it) } } }
    private var play: PlaySession? = null

    private var left: WeakReference<PlaySession>? = null


    private fun locked(): Flow<Boolean> = combine(
        snapshotFlow { AppLock.shown },
        flow {
            while (true) {
                emit(AppLock.due)
                delay(LOCK_TICK_MS)
            }
        },
    ) { shown, due -> shown || due }.distinctUntilChanged()


    @Composable
    fun Provide(content: @Composable () -> Unit) {
        val outer = LocalPlaySessionSink.current
        CompositionLocalProvider(LocalPlaySessionSink provides { p -> attach(p); outer?.invoke(p) }, content = content)
    }


    private fun attach(p: PlaySession) {
        if (p === play || p === left?.get()) return
        leave()
        play = p
        val onKey = { k: MediaKey ->
            when (k) {
                MediaKey.Play -> p.play()
                MediaKey.Pause -> p.pause()
                MediaKey.Next -> p.next()
                MediaKey.Previous -> p.prev()
            }
        }
        feed.attach(CardSource(p.controller.snapshot, { snap -> mediaCardPictures(p, snap, graph.session.session.value?.client) }, onKey, { p.remote?.serverId }, fill = p::withQueue))
    }

    private fun leave() {
        play?.let { left = WeakReference(it) }
        play = null
    }

    fun detach() {
        leave()
        feed.detach()
    }

    fun close() {
        detach()
        scope.cancel()
        host.close()
    }
}


private const val LOCK_TICK_MS = 500L


private const val ART_PX = 512


internal fun cardPicture(image: ImageBitmap): ByteArray? {
    val src = org.jetbrains.skia.Image.makeFromBitmap(image.asSkiaBitmap())
    val k = minOf(1f, ART_PX / maxOf(src.width, src.height).toFloat())
    val w = (src.width * k).toInt().coerceAtLeast(1)
    val h = (src.height * k).toInt().coerceAtLeast(1)
    val surface = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h)
    try {
        surface.canvas.drawImageRect(src, org.jetbrains.skia.Rect.makeWH(src.width.toFloat(), src.height.toFloat()), org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()), org.jetbrains.skia.SamplingMode.MITCHELL, null, true)
        return surface.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.JPEG, 88)?.bytes
    } finally {
        surface.close()
        src.close()
    }
}
