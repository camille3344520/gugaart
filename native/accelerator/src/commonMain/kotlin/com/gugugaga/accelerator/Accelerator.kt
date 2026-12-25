package com.gugugaga.accelerator

import kotlinx.coroutines.flow.StateFlow












object Accelerator {





    fun start(settings: AcceleratorSettings = AcceleratorSettings(), log: AcceleratorLog? = null, proxy: () -> AccelProxy? = { null }): AcceleratorHandle =
        createAcceleratorHandle(settings, log, proxy)
}






class AccelProxy(

    val type: String,
    val host: String,
    val port: Int,

    val source: String,
    private val bypass: (String) -> Boolean = ::isLanHost,
) {
    fun bypasses(host: String): Boolean = bypass(host)

    override fun toString(): String = "AccelProxy($type, $source)"
}

const val PROXY_MODE_AUTO = "auto"
const val PROXY_MODE_DIRECT = "direct"
const val PROXY_MODE_PROXY = "proxy"


fun normalizeProxyMode(v: String?): String = when (v) {
    PROXY_MODE_DIRECT, PROXY_MODE_PROXY -> v
    else -> PROXY_MODE_AUTO
}


typealias AcceleratorLog = (level: String, message: String) -> Unit





data class AcceleratorSettings(

    val enabled: Boolean = true,

    val preferStrmTarget: Boolean = true,

    val threads: Int = 4,
    val chunkKiB: Int = 4096,
    val readAheadMiB: Int = 128,

    val cdnUserAgent: String = "",
    val cdnReferer: String = "",






    val strmProxyMode: String = PROXY_MODE_AUTO,





    val cdnPick: Boolean = true,
)


data class OpenHints(




    val firstUrl: String? = null,

    val bitrateBps: Long? = null,
)


data class AcceleratedSource(

    val url: String,

    val accelerated: Boolean,

    val sessionId: String,
    val totalBytes: Long? = null,
    val contentType: String? = null,




    val mode: String = "off",

    val redirects: List<String> = emptyList(),

    val resolveMs: Long = 0,

    val viaProxy: Boolean = false,

    val route: String = "直连",
)


data class AcceleratorSessionStats(
    val sessionId: String,
    val state: String,
    val mode: String,
    val activeConnections: Int,
    val speedBps: Long,
    val downloadedBytes: Long,
    val bufferedAheadBytes: Long,
    val retries: Int,
    val reresolves: Int,
    val chunkBytes: Int,
    val windowBlocks: Int,
    val heldBytes: Long,
    val peakConnections: Int,
    val cancelledRequests: Int,
    val readers: Int,
    val lastError: String?,

    val firstUpstreamByteMs: Long? = null,

    val firstPlayerByteMs: Long? = null,




    val requestLog: List<String> = emptyList(),

    val hostConnectionLimit: Int? = null,

    val throttled: Int = 0,




    val hotStalls: Int = 0,

    val viaProxy: Boolean = false,

    val multiConnection: Boolean = false,

    val connectionTarget: Int = 0,

    val singleBps: Long = 0,

    val pending: Boolean = false,

    val node: String? = null,




    val tailIndex: String? = null,
)


data class AcceleratorStats(
    val sessions: Int = 0,
    val activeConnections: Int = 0,

    val speedBps: Long = 0,

    val downloadedBytes: Long = 0,
    val retries: Int = 0,
    val reresolves: Int = 0,

    val peakConnections: Int = 0,

    val bufferedAheadBytes: Long = 0,
)

interface AcceleratorHandle {

    val settings: StateFlow<AcceleratorSettings>


    val stats: StateFlow<AcceleratorStats>


    val origin: String?





    fun update(settings: AcceleratorSettings)









    suspend fun open(
        url: String,
        headers: Map<String, String> = emptyMap(),
        cdnHeaders: Map<String, String> = emptyMap(),
        hints: OpenHints = OpenHints(),
    ): AcceleratedSource


    suspend fun wrap(url: String, headers: Map<String, String> = emptyMap(), cdnHeaders: Map<String, String> = emptyMap()): String =
        open(url, headers, cdnHeaders).url

    fun sessionStats(sessionId: String): AcceleratorSessionStats?


    fun release(sessionId: String)


    fun close()
}


internal expect fun createAcceleratorHandle(settings: AcceleratorSettings, log: AcceleratorLog?, proxy: () -> AccelProxy?): AcceleratorHandle
