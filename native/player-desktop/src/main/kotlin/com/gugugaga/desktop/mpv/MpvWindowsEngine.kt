package com.gugugaga.desktop.mpv

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.ContinuationInterceptor


sealed interface Viewport {
    data object Fullscreen : Viewport
    data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) : Viewport
}


interface VideoHostLike {

    val hwnd: Long
    fun setViewport(v: Viewport)
}


interface SnapshotIo {
    fun tmpFile(): String
    fun read(file: String): ByteArray
    fun remove(file: String)
}

object DefaultSnapshotIo : SnapshotIo {
    override fun tmpFile(): String =
        File(System.getProperty("java.io.tmpdir"), "gugu-snap-${ProcessHandle.current().pid()}-${randomHex(4)}.jpg").path
    override fun read(file: String): ByteArray = File(file).readBytes()
    override fun remove(file: String) {
        File(file).delete()
    }
}

class MpvEngineConfig(

    val host: () -> VideoHostLike?,
    val locate: () -> MpvLocation? = { locateMpv(null, DefaultMpvLocateEnv) },

    val background: () -> String = { "#0a0a12" },
    val emit: (MpvEvent) -> Unit,
    val cache: MpvCache = MpvCache.forMemory(totalMemoryBytes()),
    val extraArgs: List<String> = emptyList(),

    val allowSyntheticSources: Boolean = false,
    val defaultUserAgent: String? = null,
    val logFile: String? = null,

    val settleMs: Long = 3_000,

    val idleQuitMs: Long = 120_000,
    val sessionDeps: MpvSessionDeps = DefaultMpvSessionDeps,
    val snapshotIo: SnapshotIo = DefaultSnapshotIo,
    val firstFrameDelayMs: Long = 40,
    val clockIntervalMs: Long = 250,
    val loadTimeoutMs: Long = 45_000,
    val wallClock: () -> Long = System::currentTimeMillis,
)

@OptIn(ExperimentalCoroutinesApi::class)
fun defaultEngineScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))

internal fun totalMemoryBytes(): Long = runCatching {
    (java.lang.management.ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean).totalMemorySize
}.getOrDefault(8L shl 30)










class MpvWindowsEngine(private val cfg: MpvEngineConfig, private val scope: CoroutineScope = defaultEngineScope()) {
    private val dispatcher = scope.coroutineContext[ContinuationInterceptor]!!
    private var session: MpvSession? = null
    private var starting: Deferred<MpvSession>? = null
    private var viewport: Viewport = Viewport.Fullscreen
    private var settleJob: Job? = null
    private var idleJob: Job? = null
    private var shuttingDown = false

    private var active = false

    val pid: Long? get() = session?.pid
    val hasSession: Boolean get() = session?.isAlive == true


    private fun unavailable(): MpvException? =
        if (cfg.host() == null) MpvException(MpvErrorCode.NoWindow, "the video host window is not available") else null

    private fun clearTimers() {
        settleJob?.cancel()
        idleJob?.cancel()
        settleJob = null
        idleJob = null
    }

    private suspend fun ensureSession(): MpvSession {
        clearTimers()
        session?.takeIf { it.isAlive }?.let { return it }
        val s = starting ?: scope.async { startSession() }.also { starting = it }
        return try {
            s.await()
        } finally {
            if (starting === s) starting = null
        }
    }

    private suspend fun startSession(): MpvSession {
        unavailable()?.let { throw it }
        val loc = cfg.locate() ?: throw MpvException(MpvErrorCode.MpvNotFound, "mpv.exe not found: bundled resources/mpv, settings path, PATH or common install dirs")
        val host = cfg.host() ?: throw MpvException(MpvErrorCode.NoWindow, "the video host window is not available")
        host.setViewport(viewport)
        lateinit var created: MpvSession
        val s = MpvSession.start(
            MpvSessionOptions(
                mpvPath = loc.path,
                wid = host.hwnd,
                extraArgs = cfg.extraArgs,
                allowedSchemes = if (cfg.allowSyntheticSources) listOf("http:", "https:", "av:") else listOf("http:", "https:"),
                background = cfg.background(),
                cache = cfg.cache,
                defaultUserAgent = cfg.defaultUserAgent,
                logFile = cfg.logFile,
                emit = cfg.emit,
                onExit = {
                    scope.launch {
                        if (session === created) {
                            session = null
                            active = false
                        }
                    }
                },
                deps = cfg.sessionDeps,
                firstFrameDelayMs = cfg.firstFrameDelayMs,
                clockIntervalMs = cfg.clockIntervalMs,
                loadTimeoutMs = cfg.loadTimeoutMs,
                wallClock = cfg.wallClock,
            ),
            scope,
        )
        created = s
        if (shuttingDown) {
            scope.launch { s.destroy() }
            throw MpvException(MpvErrorCode.Aborted, "shutting down")
        }
        session = s
        return s
    }






    fun prewarm() {
        scope.launch {
            if (shuttingDown || session?.isAlive == true || starting != null || unavailable() != null) return@launch
            val d = scope.async { startSession() }.also { starting = it }
            val s = try {
                d.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                if (starting === d) starting = null
            }
            if (s != null && idleJob == null && !active) {
                idleJob = scope.launch {
                    delay(cfg.idleQuitMs)
                    if (session === s && !active) {
                        session = null
                        s.destroy()
                    }
                }
            }
        }
    }

    suspend fun load(opts: MpvLoadOptions): MpvLoadResult = withContext(dispatcher) {
        val s = ensureSession()
        try {
            val r = s.load(opts)
            active = true
            r
        } catch (e: MpvException) {

            if (e.code != MpvErrorCode.Aborted) active = false
            throw e
        }
    }

    suspend fun command(c: MpvTransportCommand) = withContext(dispatcher) {
        val s = session
        if (!active || s == null || !s.isAlive) throw MpvException(MpvErrorCode.NoSession, "no active mpv session")
        try {
            s.command(c)
        } catch (e: MpvCommandException) {
            throw MpvException(MpvErrorCode.InvalidCommand, e.message ?: e.code)
        } catch (e: IOException) {
            throw MpvException(MpvErrorCode.NoSession, e.message ?: "mpv ipc failed")
        }
    }

    suspend fun setViewport(v: Viewport): Boolean = withContext(dispatcher) {
        viewport = v
        val h = cfg.host()
        h?.setViewport(v)
        h != null
    }






    suspend fun release(keepPicture: Boolean = true) = withContext(dispatcher) {
        clearTimers()
        active = false
        val s = session
        if (s == null || !s.isAlive) return@withContext
        s.release()
        if (keepPicture) {
            settleJob = scope.launch {
                delay(cfg.settleMs)
                s.clearPicture()
            }
        } else {
            s.clearPicture()
        }
        idleJob = scope.launch {
            delay(cfg.idleQuitMs)
            if (session === s) {
                session = null
                s.destroy()
            }
        }
    }


    suspend fun destroy() = release(keepPicture = true)


    suspend fun snapshot(): MpvSnapshot = withContext(dispatcher) {
        val s = session
        if (s == null || !s.isAlive || !s.hasPicture) throw MpvException(MpvErrorCode.NoSession, "no picture on screen")
        val file = cfg.snapshotIo.tmpFile()
        try {
            s.screenshotToFile(file)
            val buf = cfg.snapshotIo.read(file)
            val (w, h) = jpegSize(buf) ?: throw MpvException(MpvErrorCode.PlaybackError, "mpv did not produce a JPEG snapshot")
            MpvSnapshot(buf, w, h)
        } finally {
            runCatching { cfg.snapshotIo.remove(file) }
        }
    }

    suspend fun setBackground(color: String) = withContext(dispatcher) {
        runCatching { session?.setBackground(color) }
        Unit
    }

    suspend fun getProperty(name: String) = withContext(dispatcher) { session?.getProperty(name) }





    suspend fun cacheSpeed(): Double? = withContext(dispatcher) {
        val s = session ?: return@withContext null
        if (!s.isAlive) return@withContext null
        val el = try {
            s.getProperty("cache-speed")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Throwable) {
            return@withContext null
        }
        val v = (el as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: return@withContext null
        if (v.isFinite() && v > 0.0) v else null
    }






    suspend fun saveScreenshot(file: String): Long = withContext(dispatcher) {
        val s = session
        if (s == null || !s.isAlive || !s.hasPicture) throw MpvException(MpvErrorCode.NoSession, "no picture on screen")
        s.screenshotToFile(file)
        val f = java.io.File(file)
        if (!f.isFile || f.length() <= 0L) throw MpvException(MpvErrorCode.PlaybackError, "mpv did not write the screenshot")
        f.length()
    }


    suspend fun shutdown() = withContext(dispatcher) {
        shuttingDown = true
        active = false
        clearTimers()
        val s = session
        session = null
        runCatching { s?.destroy() }
        Unit
    }
}
