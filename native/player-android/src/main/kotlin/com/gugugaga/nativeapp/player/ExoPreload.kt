package com.gugugaga.nativeapp.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.PreloadException
import androidx.media3.exoplayer.source.preload.PreloadManagerListener
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.DefaultExtractorsFactory
import com.gugugaga.app.player.MediaPreloader
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlayerLoadOptions
import java.util.concurrent.atomic.AtomicLong


internal const val PRELOAD_BUFFER_MS = 3_000L


internal const val PRELOAD_TTL_MS = 3 * 60_000L






@UnstableApi
internal object ExoSources {
    fun dataSourceFactory(context: Context, opts: PlayerLoadOptions, defaultUserAgent: String): DataSource.Factory {
        val headers = opts.headers.orEmpty()
        val plain = headers.filterKeys { !it.equals("user-agent", ignoreCase = true) }
        val ua = headers.entries.firstOrNull { it.key.equals("user-agent", ignoreCase = true) }?.value ?: defaultUserAgent
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20_000)
            .setReadTimeoutMs(20_000)
            .setDefaultRequestProperties(plain)
            .setUserAgent(ua)
            .setTransferListener(NetTimeline(plain + ("User-Agent" to ua)))


        return DefaultDataSource.Factory(context, RedirectMemoFactory(http))
    }


    fun main(context: Context, opts: PlayerLoadOptions, defaultUserAgent: String, mediaId: String? = null): MediaSource {
        val item = MediaItem.Builder().setUri(Uri.parse(opts.url)).setMediaMetadata(MediaMetadata.Builder().setTitle(opts.title).build())
        if (mediaId != null) item.setMediaId(mediaId)
        if (opts.isHls == true || looksLikeHls(opts.url)) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        val extractors = DefaultExtractorsFactory().setTextTrackTranscodingEnabled(true)
        return DefaultMediaSourceFactory(dataSourceFactory(context, opts, defaultUserAgent), extractors).createMediaSource(item.build())
    }
}






object ExoBuffer {
    @Volatile
    var targetMiB: Int? = null


    @Volatile
    var prebufferSec: Int? = null
}


internal fun exoMaxBufferMs(mib: Int?, prebufferSec: Int?): Int =
    prebufferSec?.takeIf { it > 0 }?.let { maxOf(30, it) * 1000 } ?: if (mib == null) 120_000 else 600_000


@UnstableApi
internal fun guguLoadControl(): DefaultLoadControl {
    val mib = ExoBuffer.targetMiB?.takeIf { it > 0 }
    return DefaultLoadControl.Builder()




        .setBufferDurationsMs(30_000, exoMaxBufferMs(mib, ExoBuffer.prebufferSec), 1_000, 5_000)
        .setTargetBufferBytes((mib ?: 128) * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(mib == null)
        .build()
}


@UnstableApi
internal fun guguTrackSelector(context: Context): DefaultTrackSelector = DefaultTrackSelector(context).apply {
    parameters = buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
}






@UnstableApi
internal class SwitchRenderersFactory(private val fallback: () -> RenderersFactory) : RenderersFactory {
    @Volatile
    var next: RenderersFactory? = null
    private val default: RenderersFactory by lazy(fallback)

    private fun current(): RenderersFactory = next ?: default

    override fun createRenderers(
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Array<Renderer> = current().createRenderers(eventHandler, videoRendererEventListener, audioRendererEventListener, textRendererOutput, metadataRendererOutput)

    override fun createSecondaryRenderer(
        renderer: Renderer,
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Renderer? = current().createSecondaryRenderer(renderer, eventHandler, videoRendererEventListener, audioRendererEventListener, textRendererOutput, metadataRendererOutput)
}





@UnstableApi
internal class ExoKit(context: Context, passthrough: () -> Boolean, listener: PreloadManagerListener) {

    val bandwidth: DefaultBandwidthMeter = DefaultBandwidthMeter.Builder(context).build()
    private val renderers = SwitchRenderersFactory { GuguRenderersFactory(context, passthrough(), AtomicLong(0)) }
    private val status = HashMap<Int, DefaultPreloadManager.PreloadStatus>()
    private val builder = DefaultPreloadManager.Builder(context, TargetPreloadStatusControl<Int, DefaultPreloadManager.PreloadStatus> { rank -> status[rank] ?: DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED })
        .setRenderersFactory(renderers)
        .setLoadControl(guguLoadControl())
        .setBandwidthMeter(bandwidth)
        .setTrackSelectorFactory { c -> guguTrackSelector(c) }
    val manager: DefaultPreloadManager = builder.build().also { it.addListener(listener) }


    fun setTarget(rank: Int, startMs: Long) {
        status[rank] = if (startMs > 0) {
            DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(startMs, PRELOAD_BUFFER_MS)
        } else {
            DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(PRELOAD_BUFFER_MS)
        }
    }

    fun clearTarget(rank: Int) {
        status.remove(rank)
    }


    fun buildPlayer(builder: ExoPlayer.Builder, renderersFactory: RenderersFactory): ExoPlayer {
        renderers.next = renderersFactory
        try {
            return this.builder.buildExoPlayer(builder)
        } finally {
            renderers.next = null
        }
    }

    fun release() = manager.release()
}









@UnstableApi
class ExoPreloader(private val context: Context, private val passthrough: () -> Boolean, private val defaultUserAgent: String) : MediaPreloader {
    override val engine: EngineId = EngineId.Exoplayer

    private val main = Handler(Looper.getMainLooper())
    private val book = PreloadBook<MediaSource>(PRELOAD_TTL_MS)
    private val ranks = HashMap<MediaSource, Int>()
    private var rank = 0
    private var kitOrNull: ExoKit? = null
    private var released = false

    private val listener = object : PreloadManagerListener {
        override fun onCompleted(mediaItem: MediaItem) {
            val p = book.pending ?: return
            if (p.value.mediaItem.mediaId != mediaItem.mediaId) return
            book.markReady(p.value, SystemClock.elapsedRealtime())
            Log.i(TAG, "ready in ${SystemClock.elapsedRealtime() - p.at} ms (${p.key})")
        }

        override fun onError(error: PreloadException) {
            val p = book.pending ?: return
            if (p.value.mediaItem.mediaId != error.mediaItem.mediaId) return
            book.markFailed(p.value)
            Log.w(TAG, "failed after ${SystemClock.elapsedRealtime() - p.at} ms: ${error.cause?.javaClass?.simpleName ?: "?"}")
        }
    }


    internal val kit: ExoKit
        get() = kitOrNull ?: ExoKit(context, passthrough, listener).also { kitOrNull = it }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    override fun preload(opts: PlayerLoadOptions) = onMain {
        if (released) return@onMain
        val key = PreloadKey.of(opts)
        val cur = book.pending
        if (cur != null && cur.key == key && !cur.failed && SystemClock.elapsedRealtime() - cur.at <= PRELOAD_TTL_MS) return@onMain
        val k = kit
        val r = ++rank
        val source = ExoSources.main(context, opts, defaultUserAgent, mediaId = "gugu-preload-$r")
        k.setTarget(r, key.startMs)
        k.manager.add(source, r)
        val wrapped = k.manager.getMediaSource(source.mediaItem)
        if (wrapped == null) {
            k.clearTarget(r)
            return@onMain
        }
        ranks[wrapped] = r
        book.put(key, wrapped, SystemClock.elapsedRealtime())?.let(::drop)
        k.manager.invalidate()
        Log.i(TAG, "preload $key ${ExoNet.hostClass(Uri.parse(opts.url))}")
    }

    override fun cancel() = onMain {
        book.cancel()?.let { s ->
            drop(s)
            Log.i(TAG, "cancelled")
        }
    }


    internal fun take(opts: PlayerLoadOptions): MediaSource? {
        if (released) return null
        val t = book.take(PreloadKey.of(opts), SystemClock.elapsedRealtime())
        t.release.forEach(::drop)
        if (t.why != "none") Log.i(TAG, "load: ${t.why}${if (t.value != null) " (${t.ageMs} ms old, ${if (t.ready) "buffered" else "still buffering"})" else ""}")
        return t.value
    }


    internal fun retire(keep: MediaSource?) {
        book.retire(keep).forEach(::drop)
    }

    private fun drop(source: MediaSource) {
        val k = kitOrNull ?: return
        ranks.remove(source)?.let(k::clearTarget)
        k.manager.remove(source)
    }


    fun release() = onMain {
        if (released) return@onMain
        released = true
        book.cancel()
        book.retire(null)
        kitOrNull?.release()
        kitOrNull = null
    }

    companion object {
        const val TAG = "GuguExoPreload"
    }
}
