package com.gugaart.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.player.CardArtOwner
import com.gugaart.ui.player.MediaCardText
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.mediaCardPictures
import com.gugaart.ui.player.mediaCardLine
import com.gugaart.ui.player.mediaCardText
import com.gugugaga.app.AppGraph
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs







class PlaybackService : Service() {
    companion object {
        private const val CHANNEL = "playback"
        private const val ID = 7302
        private const val ACTION_TOGGLE = "com.gugaart.android.playback.TOGGLE"
        private const val ACTION_NEXT = "com.gugaart.android.playback.NEXT"
        private const val ACTION_PREV = "com.gugaart.android.playback.PREV"
        private const val DRIFT_MS = 2_000.0

        private const val IDLE_RELEASE_MS = 60_000L

        private const val ART_PX = 512

        private const val ART_KEEP_MS = 2_000L


        @Volatile
        var play: PlaySession? = null
        private val controller: PlayController? get() = play?.controller


        @Volatile
        var graph: AppGraph? = null

        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, PlaybackService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, PlaybackService::class.java)) }
        }
    }

    private data class Card(val itemId: String, val text: MediaCardText, val durationMs: Long, val paused: Boolean, val rate: Float, val next: Boolean, val prev: Boolean, val art: Bitmap?)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var idleJob: Job? = null
    private var session: MediaSession? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var job: Job? = null
    private var shown: Card? = null
    private var shownPos = 0.0
    private var shownAt = 0L


    private var art: Bitmap? = null
    private var artUrl: String? = null
    private val artOwner = CardArtOwner()
    private var artJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> play?.let { if (it.asking) it.carryOn() else it.togglePlay() }
            ACTION_NEXT -> play?.next()
            ACTION_PREV -> play?.prev()
        }
        if (session == null) setUp()
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun setUp() {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CHANNEL, "播放", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val s = MediaSession(this, "gugaart").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { PlaybackService.play?.carryOn() }
                override fun onPause() { PlaybackService.play?.pause() }
                override fun onStop() { PlaybackService.play?.pause() }
                override fun onSkipToNext() { PlaybackService.play?.next() }
                override fun onSkipToPrevious() { PlaybackService.play?.prev() }
                override fun onSeekTo(pos: Long) { PlaybackService.play?.seekTo(pos.toDouble()) }
            })
            isActive = true
        }
        session = s
        val first = build(null)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(ID, first)

        wake = runCatching {
            getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "gugaart:playback")?.apply {
                setReferenceCounted(false)
                acquire(6 * 3600_000L)
            }
        }.getOrNull()
        wifi = runCatching {
            (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "gugaart:playback")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()
        val p = play ?: run { stopSelf(); return }
        val c = p.controller
        job = scope.launch {
            combine(c.snapshot, c.clock, p.haltedNow) { snap, clock, halted -> Triple(snap, clock, halted) }.conflate().collect { (snap, clock, halted) ->

                val pendingNext = snap.phase == PlayPhase.Ended && snap.switching != null
                playingNow(!pendingNext && (snap.switching != null || (!clock.paused && snap.phase != PlayPhase.Ended && snap.phase != PlayPhase.Error)))
                if (snap.itemId.isEmpty() || snap.title.isEmpty() || snap.phase == PlayPhase.Error) return@collect
                val text = mediaCardText(snap.title, mediaCardLine(snap.item, snap.subtitle), locked = AppLock.enabled || com.gugaart.ui.player.PrivatePlay.covers(snap))
                if (text.picture) fetchArt(s, snap)
                val card = Card(snap.itemId, text, clock.durationMs.toLong(), halted || com.gugaart.ui.player.showsPaused(snap, clock), clock.rate.toFloat(), p.withQueue(snap).next != null, p.withQueue(snap).prev != null, art.takeIf { text.picture })
                val now = System.currentTimeMillis()
                val expected = shownPos + if (shown?.paused == false) (now - shownAt) * (shown?.rate ?: 1f) else 0f
                if (card == shown && abs(clock.positionMs - expected) < DRIFT_MS) return@collect
                publish(s, card, clock.positionMs)
            }
        }
    }





    private fun fetchArt(s: MediaSession, snap: PlayerSnapshot) {
        val p = play ?: return
        val g = graph ?: return
        if (!artOwner.due(p.remote?.serverId, snap)) return
        artJob?.cancel()
        val urls = mediaCardPictures(p, snap, g.session.session.value?.client)
        if (art != null && urls.firstOrNull() == artUrl) return
        artJob = scope.launch {
            val old = launch {
                delay(ART_KEEP_MS)
                setArt(s, null, null)
            }
            var url: String? = null
            var pic: Bitmap? = null
            for (u in urls) {
                pic = g.images.load(u)?.let { shrink(it) } ?: continue
                url = u
                break
            }
            old.cancel()
            setArt(s, pic, url)
        }
    }

    private suspend fun shrink(image: ImageBitmap): Bitmap = withContext(Dispatchers.Default) {
        val b = image.asAndroidBitmap()
        val long = maxOf(b.width, b.height)
        if (long <= ART_PX) b else Bitmap.createScaledBitmap(b, (b.width * ART_PX / long).coerceAtLeast(1), (b.height * ART_PX / long).coerceAtLeast(1), true)
    }

    private fun setArt(s: MediaSession, pic: Bitmap?, url: String?) {
        artUrl = url
        if (pic === art) return
        art = pic
        val card = shown ?: return
        publish(s, card.copy(art = pic.takeIf { card.text.picture }), controller?.clock?.value?.positionMs ?: shownPos)
    }


    private fun playingNow(on: Boolean) {
        if (on) {
            idleJob?.cancel()
            idleJob = null
            runCatching { wake?.takeIf { !it.isHeld }?.acquire(6 * 3600_000L) }
            runCatching { wifi?.takeIf { !it.isHeld }?.acquire() }
        } else if (idleJob == null) {
            idleJob = scope.launch {
                kotlinx.coroutines.delay(IDLE_RELEASE_MS)
                runCatching { wake?.takeIf { it.isHeld }?.release() }
                runCatching { wifi?.takeIf { it.isHeld }?.release() }
            }
        }
    }

    private fun publish(s: MediaSession, card: Card, positionMs: Double) {
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP
        if (card.next) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (card.prev) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(if (card.paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING, positionMs.toLong(), if (card.paused) 0f else card.rate)
                .build(),
        )
        if (card.copy(paused = false, rate = 1f) != shown?.copy(paused = false, rate = 1f)) {
            s.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, card.text.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, card.text.subtitle.orEmpty())
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, card.durationMs)
                    .apply { card.art?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
                    .build(),
            )
        }
        if (card.text != shown?.text || card.paused != shown?.paused || card.next != shown?.next || card.prev != shown?.prev || card.art !== shown?.art) {
            getSystemService(NotificationManager::class.java)?.notify(ID, build(card))
        }
        shown = card
        shownPos = positionMs
        shownAt = System.currentTimeMillis()
    }

    private fun action(icon: Int, label: String, what: String): Notification.Action {
        val pi = PendingIntent.getService(this, what.hashCode(), Intent(this, PlaybackService::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(Icon.createWithResource(this, icon), label, pi).build()
    }

    private fun build(card: Card?): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(card?.text?.title ?: "仅音频")
            .setContentText(card?.text?.subtitle ?: "仅音频")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(if (card?.text?.open != false) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open)
        card?.art?.let { b.setLargeIcon(it) }
        val compact = mutableListOf<Int>()
        var n = 0
        if (card?.prev == true) { b.addAction(action(R.drawable.ic_pip_prev, "上一集", ACTION_PREV)); n++ }
        val paused = card?.paused == true
        b.addAction(action(if (paused) R.drawable.ic_pip_play else R.drawable.ic_pip_pause, if (paused) "播放" else "暂停", ACTION_TOGGLE))
        compact += n
        n++
        if (card?.next == true) { b.addAction(action(R.drawable.ic_pip_next, "下一集", ACTION_NEXT)); compact += n }
        val style = Notification.MediaStyle().setShowActionsInCompactView(*compact.toIntArray())
        session?.let { style.setMediaSession(it.sessionToken) }
        return b.setStyle(style).build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        runCatching { session?.isActive = false }
        runCatching { session?.release() }
        session = null
        runCatching { wake?.takeIf { it.isHeld }?.release() }
        runCatching { wifi?.takeIf { it.isHeld }?.release() }
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }
}
