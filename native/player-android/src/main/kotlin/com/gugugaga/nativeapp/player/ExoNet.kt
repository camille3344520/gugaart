package com.gugugaga.nativeapp.player

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit










object ExoNet {

    @Volatile
    var redirectMemo: Boolean = true


    @Volatile
    var scrubbingMode: Boolean = true


    @Volatile
    var mpvLogPath: String? = null

    const val TAG = "GuguExoNet"

    private val spareThread: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "gugu-cdn-spare").apply { isDaemon = true } }
    }






    val spare: CdnSpare by lazy {
        CdnSpare(
            schedule = { delay, task ->
                val f = spareThread.schedule({ runCatching(task) }, delay, TimeUnit.MILLISECONDS)
                val cancel: () -> Unit = { f.cancel(false) }
                cancel
            },
            warm = ::warmSpare,
            log = { line -> Log.i(TAG, line) },
        )
    }






    private fun warmSpare(t: SpareTarget): SpareResult {
        val t0 = SystemClock.elapsedRealtime()
        val c = try {
            URL(t.url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            return SpareResult.Failed(e.javaClass.simpleName)
        }
        return try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 8_000
            c.readTimeout = 8_000
            t.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.setRequestProperty("Range", "bytes=0-0")
            val code = c.responseCode
            val length = c.contentLengthLong
            if (code != 206 || length !in 0..16) {
                c.disconnect()
                SpareResult.Refused(code)
            } else {
                c.inputStream.use { it.readBytes() }
                SpareResult.Warm(SystemClock.elapsedRealtime() - t0)
            }
        } catch (e: Exception) {
            runCatching { c.disconnect() }
            SpareResult.Failed(e.javaClass.simpleName)
        }
    }


    fun hostClass(uri: Uri?): String {
        val h = uri?.host ?: return "?"
        if (Regex("""^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|127\.)""").containsMatchIn(h) || h.endsWith(".local") || h == "localhost") return "lan"
        return h.split('.').takeLast(2).joinToString(".")
    }
}







@UnstableApi
class RedirectMemoFactory(private val http: HttpDataSource.Factory) : DataSource.Factory {
    private val memo = ConcurrentHashMap<String, Uri>()

    override fun createDataSource(): DataSource = RedirectMemoDataSource(http.createDataSource(), memo)
}

@UnstableApi
private class RedirectMemoDataSource(
    private val upstream: HttpDataSource,
    private val memo: ConcurrentHashMap<String, Uri>,
) : DataSource by upstream {
    override fun open(dataSpec: DataSpec): Long {
        val key = dataSpec.uri.toString()
        val known = if (ExoNet.redirectMemo) memo[key] else null
        if (known != null) {
            try {
                return upstream.open(dataSpec.withUri(known))
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode !in EXPIRED) throw e
                Log.i(ExoNet.TAG, "memo dropped: HTTP ${e.responseCode} from ${ExoNet.hostClass(known)}, opening the link again")
                memo.remove(key)
                runCatching { upstream.close() }
            }
        }
        val length = upstream.open(dataSpec)
        val final = upstream.uri
        if (ExoNet.redirectMemo && final != null && final.toString() != key && final.scheme?.startsWith("http") == true) memo[key] = final
        return length
    }

    private companion object {
        val EXPIRED = setOf(401, 403, 404, 410)
    }
}





@UnstableApi
class NetTimeline(

    private val spareHeaders: Map<String, String> = emptyMap(),
) : TransferListener {
    private class Open(val at: Long, var startedAt: Long = 0, var bytes: Long = 0)

    private val opens = ConcurrentHashMap<Int, Open>()

    private fun key(source: DataSource, spec: DataSpec) = System.identityHashCode(source) * 31 + System.identityHashCode(spec)

    override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        if (isNetwork) opens[key(source, dataSpec)] = Open(SystemClock.elapsedRealtime())
    }

    override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        if (!isNetwork) return
        val o = opens[key(source, dataSpec)] ?: return
        o.startedAt = SystemClock.elapsedRealtime()

        source.uri?.toString()?.takeIf { it.startsWith("http", ignoreCase = true) }?.let { ExoNet.spare.opened(SpareTarget(it, spareHeaders)) }
        Log.i(
            ExoNet.TAG,
            "open pos=${dataSpec.position} ms=${o.startedAt - o.at} ${ExoNet.hostClass(dataSpec.uri)}->${ExoNet.hostClass(source.uri)} memo=${ExoNet.redirectMemo}",
        )
    }

    override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {
        if (isNetwork) opens[key(source, dataSpec)]?.let { it.bytes += bytesTransferred }
    }

    override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {
        if (!isNetwork) return
        val o = opens.remove(key(source, dataSpec)) ?: return
        val ms = SystemClock.elapsedRealtime() - (if (o.startedAt > 0) o.startedAt else o.at)
        Log.i(ExoNet.TAG, "close pos=${dataSpec.position} read=${o.bytes / 1024} KiB in ${ms} ms")
    }
}
