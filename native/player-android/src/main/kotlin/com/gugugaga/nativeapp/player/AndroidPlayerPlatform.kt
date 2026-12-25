package com.gugugaga.nativeapp.player

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gugugaga.app.player.ExternalPlayerInfo
import com.gugugaga.app.player.ExternalPlayers
import com.gugugaga.app.player.NativeEngine
import com.gugugaga.app.player.PlatformFacts
import com.gugugaga.app.player.PlatformKind
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.app.player.SystemLevel
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlaybackCapsPatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread
import kotlin.math.roundToInt







class AndroidPlayerPlatform(
    private val activity: Activity,
    val host: AndroidEngineHost,
    private val tv: Boolean,
) : PlayerPlatform {
    private val probe = CodecProbe(activity)
    private val exoCaps: PlaybackCapsPatch? by lazy { DecoderCaps.exoPatch(probe.decoders(), probe.displayHdrTypes(), passthrough = false, ffmpegAudio = ffmpegAvailable()) }


    private fun ffmpegAvailable(): Boolean = runCatching { io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary.isAvailable() }.getOrDefault(false)


    @Volatile var playerShowing: Boolean = false
        private set

    init {

        thread(name = "gugu-codec-probe", isDaemon = true) { runCatching { exoCaps } }
    }

    override fun platformFacts(): PlatformFacts {
        val engines = listOfNotNull(
            EngineId.Exoplayer,
            EngineId.Vlc.takeIf { VlcCore.isSupported() },
            EngineId.Mpv.takeIf { MpvCore.isSupported() },
        )
        return PlatformFacts(
            kind = if (tv) PlatformKind.AndroidTv else PlatformKind.Android,
            listed = engines,
            present = engines,
            mpvMode = "overlay",
            externalBridge = true,
            externalCapability = true,
            web = false,
        )
    }

    override fun createEngine(id: EngineId): PlayerEngine? = when (id) {
        EngineId.Exoplayer -> NativeEngine(AndroidBackend(host, id))
        EngineId.Vlc -> if (VlcCore.isSupported()) NativeEngine(AndroidBackend(host, id)) else null
        EngineId.Mpv -> if (MpvCore.isSupported()) NativeEngine(AndroidBackend(host, id)) else null
        EngineId.Web -> null
    }


    override val preloader: com.gugugaga.app.player.MediaPreloader get() = host.exoPreloader


    override fun caps(id: EngineId): PlaybackCapsPatch? = when (id) {
        EngineId.Exoplayer -> exoCaps
        EngineId.Vlc -> exoCaps?.let { PlaybackCapsPatch(maxWidth = it.maxWidth, maxHeight = it.maxHeight) }
        EngineId.Mpv -> exoCaps?.let { PlaybackCapsPatch(maxWidth = it.maxWidth, maxHeight = it.maxHeight) }
        EngineId.Web -> null
    }

    private fun ui(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else activity.runOnUiThread(block)
    }

    override fun keepAwake(on: Boolean) = ui {
        if (on) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }


    override fun playerVisible(visible: Boolean) = ui {
        playerShowing = visible
        if (tv) return@ui
        landscape = true
        immersive(visible)
        activity.requestedOrientation = if (visible) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (!visible) {

            val lp = activity.window.attributes
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            activity.window.attributes = lp
        }
    }


    @Volatile private var landscape = true

    override val canRotate: Boolean get() = !tv


    override fun rotate() = ui {
        if (tv) return@ui
        landscape = !landscape
        activity.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
    }


    fun immersive(on: Boolean) {
        val c = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (on) {
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override val externalPlayers: ExternalPlayers = AndroidExternalPlayers(activity)


    override val screenshots: com.gugugaga.app.player.Screenshots = AndroidScreenshots(activity, host)


    private val pip = Pip()

    private inner class Pip : com.gugugaga.app.player.PictureInPicture {
        private val state = androidx.compose.runtime.mutableStateOf(false)
        override val active: Boolean get() = state.value

        override fun toggle() {
            if (state.value) {

                ui {
                    activity.moveTaskToBack(false)
                    activity.startActivity(activity.intent)
                }
            } else {
                enterPictureInPicture()
            }
        }

        fun changed(on: Boolean) {
            state.value = on
        }
    }


    override val pictureInPicture: com.gugugaga.app.player.PictureInPicture? =
        if (tv || !activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) null else pip


    fun enterPictureInPicture(): Boolean {
        val (n, d) = LayoutMath.pipRational(host.videoAspect)
        val ok = runCatching {
            activity.enterPictureInPictureMode(
                android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(n, d)).build(),
            )
        }.getOrDefault(false)
        if (ok) pip.changed(true)
        return ok
    }


    fun onPictureInPictureChanged(on: Boolean) = pip.changed(on)

    override val systemVolume: SystemLevel = object : SystemLevel {
        private val am = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        override fun get(): Double {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            return am.getStreamVolume(AudioManager.STREAM_MUSIC).toDouble() / max
        }

        override fun set(value01: Double) {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

            runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, (value01.coerceIn(0.0, 1.0) * max).roundToInt(), 0) }
        }
    }


    override val brightness: SystemLevel? = if (tv) null else object : SystemLevel {
        override fun get(): Double {
            val v = activity.window.attributes.screenBrightness
            if (v >= 0f) return v.toDouble()
            val sys = runCatching { Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrDefault(128)
            return (sys / 255.0).coerceIn(0.0, 1.0)
        }

        override fun set(value01: Double) = ui {
            val lp = activity.window.attributes
            lp.screenBrightness = value01.coerceIn(0.01, 1.0).toFloat()
            activity.window.attributes = lp
        }
    }
}


class AndroidExternalPlayers(private val activity: Activity) : ExternalPlayers {
    private fun installed(pkg: String): Boolean = try {
        activity.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    override suspend fun list(): List<ExternalPlayerInfo> =
        withContext(Dispatchers.IO) { ExternalPlayerCatalog.available(::installed).map { ExternalPlayerInfo(it.id, it.name) } }

    override suspend fun open(playerId: String, url: String, title: String?, startMs: Long?, headers: Map<String, String>?) = withContext(Dispatchers.Main.immediate) {
        val player = ExternalPlayerCatalog.byId(playerId) ?: throw IllegalArgumentException("未知的外部播放器：$playerId")
        val uri = Uri.parse(url)
        require(uri.scheme != null) { "播放地址无效" }
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/*")
        for ((k, v) in ExternalPlayerCatalog.extras(player.style, title, startMs, headers)) {
            when (v) {
                is Int -> intent.putExtra(k, v)
                is Long -> intent.putExtra(k, v)
                is Boolean -> intent.putExtra(k, v)
                is String -> intent.putExtra(k, v)
                is Array<*> -> intent.putExtra(k, v.map { it.toString() }.toTypedArray())
            }
        }
        val pkg = player.pkg
        if (pkg == null) {
            activity.startActivity(Intent.createChooser(intent, title ?: player.name))
            return@withContext
        }
        if (!installed(pkg)) throw ActivityNotFoundException("${player.name} 没有安装")
        if (player.activity != null) intent.setClassName(pkg, player.activity) else intent.setPackage(pkg)
        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {

            intent.component = null
            intent.setPackage(pkg)
            activity.startActivity(intent)
        }
    }
}
