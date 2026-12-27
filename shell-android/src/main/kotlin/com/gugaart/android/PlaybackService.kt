package com.gugaart.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.gugaart.ui.player.PlaySession
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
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


        @Volatile
        var play: PlaySession? = null
        private val controller: PlayController? get() = play?.controller

        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, PlaybackService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, PlaybackService::class.java)) }
        }
    }

    private data class Card(val itemId: String, val title: String, val subtitle: String?, val durationMs: Long, val paused: Boolean, val rate: Float, val next: Boolean, val prev: Boolean)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var idleJob: Job? = null
    private var session: MediaSession? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null
    private var job: Job? = null
    private var shown: Card? = null
    private var shownPos = 0.0
    private var shownAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> play?.togglePlay()
            ACTION_NEXT -> controller?.playNext()
            ACTION_PREV -> controller?.playPrev()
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
                override fun onPlay() { PlaybackService.play?.play() }
                override fun onPause() { PlaybackService.controller?.pause() }
                override fun onStop() { PlaybackService.controller?.pause() }
                override fun onSkipToNext() { PlaybackService.controller?.playNext() }
                override fun onSkipToPrevious() { PlaybackService.controller?.playPrev() }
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
        val c = controller ?: run { stopSelf(); return }
        job = scope.launch {
            combine(c.snapshot, c.clock) { snap, clock -> snap to clock }.conflate().collect { (snap, clock) ->

                val pendingNext = snap.phase == PlayPhase.Ended && snap.switching != null
                playingNow(!pendingNext && (snap.switching != null || (!clock.paused && snap.phase != PlayPhase.Ended && snap.phase != PlayPhase.Error)))
                if (snap.itemId.isEmpty() || snap.title.isEmpty() || snap.phase == PlayPhase.Error) return@collect
                val card = Card(snap.itemId, snap.title, snap.subtitle, clock.durationMs.toLong(), com.gugaart.ui.player.showsPaused(snap, clock), clock.rate.toFloat(), snap.next != null, snap.prev != null)
                val now = System.currentTimeMillis()
                val expected = shownPos + if (shown?.paused == false) (now - shownAt) * (shown?.rate ?: 1f) else 0f
                if (card == shown && abs(clock.positionMs - expected) < DRIFT_MS) return@collect
                publish(s, card, clock.positionMs)
                shownPos = clock.positionMs
                shownAt = now
            }
        }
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
                    .putString(MediaMetadata.METADATA_KEY_TITLE, card.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, card.subtitle.orEmpty())
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, card.durationMs)
                    .build(),
            )
        }
        if (card.title != shown?.title || card.subtitle != shown?.subtitle || card.paused != shown?.paused || card.next != shown?.next || card.prev != shown?.prev) {
            getSystemService(NotificationManager::class.java)?.notify(ID, build(card))
        }
        shown = card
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
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(card?.title ?: "仅音频")
            .setContentText(card?.subtitle ?: "仅音频")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
        val compact = mutableListOf<Int>()
        var n = 0
        if (card?.prev == true) { b.addAction(action(android.R.drawable.ic_media_previous, "上一集", ACTION_PREV)); n++ }
        val paused = card?.paused == true
        b.addAction(action(if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause, if (paused) "播放" else "暂停", ACTION_TOGGLE))
        compact += n
        n++
        if (card?.next == true) { b.addAction(action(android.R.drawable.ic_media_next, "下一集", ACTION_NEXT)); compact += n }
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
