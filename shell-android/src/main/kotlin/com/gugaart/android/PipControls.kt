package com.gugaart.android

import android.annotation.TargetApi
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.core.content.ContextCompat
import com.gugaart.ui.cast.Cast
import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.player.AudioOnly
import com.gugaart.ui.player.PipAction
import com.gugaart.ui.player.PipGlyph
import com.gugaart.ui.player.PipKey
import com.gugaart.ui.player.PipPlan
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.pipPlan
import com.gugaart.ui.player.pipPress
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.nativeapp.player.AndroidEngineHost
import com.gugugaga.nativeapp.player.LayoutMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import android.graphics.Rect as PxRect








@TargetApi(Build.VERSION_CODES.S)
internal class PipControls(private val activity: ComponentActivity, private val host: AndroidEngineHost, private val graph: AppGraph) {

    private data class Want(val plan: PipPlan, val ratio: Int, val source: PxRect?)

    private val play = MutableStateFlow<PlaySession?>(null)
    private val picture = MutableStateFlow<Rect?>(null)
    private var set: Want? = null
    private var setAt = 0L


    private var ratio = 0


    val autoEnter: Boolean get() = set?.plan?.autoEnter == true

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val key = intent?.getStringExtra(KEY) ?: return
            PipKey.entries.firstOrNull { it.name == key }?.let(::press)
        }
    }

    fun start(scope: CoroutineScope) {
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch(Dispatchers.Main) {
            wants().collectLatest { w ->

                val off = w == null || autoEnter && !w.plan.autoEnter
                if (!off && set != null) delay(GAP_MS - (SystemClock.uptimeMillis() - setAt))
                if (w != set) give(w)
            }
        }
    }

    fun stop() {
        runCatching { activity.unregisterReceiver(receiver) }
    }


    fun playing(session: PlaySession) {
        play.value = session
    }


    fun pictureAt(rect: Rect?) {
        if (!activity.isInPictureInPictureMode) picture.value = rect
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun wants(): Flow<Want?> =
        combine(play, snapshotFlow { graph.nav.route is Route.Play }) { p, open -> p.takeIf { open } }
            .distinctUntilChanged()
            .flatMapLatest { p ->
                if (p == null) {
                    flowOf(null)
                } else {
                    val outside = snapshotFlow { Outside(p.onward, p.halted, AudioOnly.on, Cast.active != null, AppLock.shown || AppLock.task != null) }

                    val step = graph.settings.state.map { it.playbackPrefs.seekStepSec.coerceAtLeast(1) }.distinctUntilChanged()

                    val auto = com.gugaart.ui.data.pipAutoOf(graph.deps.local)
                    combine(p.controller.snapshot, p.controller.clock, picture, step, outside) { snap, clock, rect, stepSec, o ->
                        val aspect = host.videoAspect
                        if (aspect > 0f || ratio == 0) ratio = LayoutMath.pipRational(aspect).first
                        val plan = pipPlan(p.withQueue(snap), clock, stepSec, o.onward, o.halted, o.audioOnly, o.casting, locked = AppLock.enabled || o.locked || com.gugaart.ui.player.PrivatePlay.covers(snap))
                        Want(

                            if (rect == null || !auto) plan.copy(autoEnter = false) else plan,
                            ratio,
                            rect?.let { sourceIn(it, ratio / 1000.0) },
                        )
                    }
                }
            }.distinctUntilChanged()

    private data class Outside(val onward: Boolean, val halted: Boolean, val audioOnly: Boolean, val casting: Boolean, val locked: Boolean)


    private fun sourceIn(box: Rect, aspect: Double): PxRect? {
        val w = Math.round(box.width)
        val h = Math.round(box.height)
        if (w <= 0 || h <= 0) return null
        val r = LayoutMath.fitRatio(w, h, aspect)
        val x = Math.round(box.left) + r.x
        val y = Math.round(box.top) + r.y
        return PxRect(x, y, x + r.w, y + r.h)
    }

    private fun give(w: Want?) {
        val b = PictureInPictureParams.Builder()
            .setAutoEnterEnabled(w?.plan?.autoEnter == true)
            .setActions(w?.plan?.actions.orEmpty().map(::remote))
        if (w != null) {
            b.setAspectRatio(Rational(w.ratio, 1000))
            w.source?.let(b::setSourceRectHint)
        }
        runCatching { activity.setPictureInPictureParams(b.build()) }.onFailure { Log.w(TAG, "[pip] params refused: ${it::class.simpleName}") }
        if (BuildConfig.DEBUG) Log.i(TAG, "[pip] auto=${w?.plan?.autoEnter == true} keys=${w?.plan?.actions.orEmpty().joinToString("|") { it.label + if (it.enabled) "" else "(off)" }} ratio=${w?.ratio} source=${w?.source}")
        set = w
        setAt = SystemClock.uptimeMillis()
    }

    private fun remote(a: PipAction): RemoteAction {
        val intent = Intent(ACTION).setPackage(activity.packageName).putExtra(KEY, a.key.name)
        val pi = PendingIntent.getBroadcast(activity, a.key.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return RemoteAction(Icon.createWithResource(activity, icon(a.glyph)), a.label, a.label, pi).apply { isEnabled = a.enabled }
    }

    private fun icon(g: PipGlyph): Int = when (g) {
        PipGlyph.Play -> R.drawable.ic_pip_play
        PipGlyph.Pause -> R.drawable.ic_pip_pause
        PipGlyph.Replay -> R.drawable.ic_pip_replay
        PipGlyph.Prev -> R.drawable.ic_pip_prev
        PipGlyph.Next -> R.drawable.ic_pip_next
        PipGlyph.Back -> R.drawable.ic_pip_back
        PipGlyph.Forward -> R.drawable.ic_pip_forward
    }

    private fun press(key: PipKey) {
        val p = play.value?.takeIf { graph.nav.route is Route.Play } ?: return
        if (BuildConfig.DEBUG) Log.i(TAG, "[pip] press $key")
        p.pipPress(key, graph.settings.state.value.playbackPrefs.seekStepSec.coerceAtLeast(1))
    }

    private companion object {
        const val TAG = "GugaArt"
        const val ACTION = "com.gugaart.android.pip.PRESS"
        const val KEY = "key"
        const val GAP_MS = 300L
    }
}
