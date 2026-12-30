package com.gugaart.ui.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.data.Sha256
import com.gugugaga.core.KeyValueStore
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource








class BiometricHost(val label: String, val available: () -> Boolean, val authenticate: suspend (reason: String) -> Boolean)

val LocalBiometric = staticCompositionLocalOf<BiometricHost?> { null }


enum class LockTask {

    Unlock,


    Set,


    Disable,


    Change,


    Private,
}

sealed interface PinResult {
    data object Ok : PinResult
    data class Wrong(val left: Int) : PinResult
    data class Cooling(val seconds: Int) : PinResult
}

object AppLock {
    const val KEY = "gugaart.lock.v1"
    const val LENGTH = 4
    const val MAX_TRIES = 5
    const val COOL_SECONDS = 30

    const val COOL_MAX_SECONDS = 300

    const val TRIES_KEY = "gugaart.lock.tries.v1"
    private const val ROUNDS = 2_000


    val AFTER_STEPS = listOf(0, 1, 5, 15, 60)

    fun afterLabel(min: Int): String = when (min) {
        0 -> "立即"
        60 -> "1 小时"
        else -> "$min 分钟"
    }


    var task: LockTask? by mutableStateOf(null)
        private set


    var shown by mutableStateOf(false)


    val locked: Boolean get() = task == LockTask.Unlock

    var failures by mutableIntStateOf(0)
        private set

    private var coolUntil = 0L

    private var lockouts = 0
    private var triesLoaded = false
    internal var now: () -> Long = { wallNow() }
    var started = false
        private set
    private var hiddenAt: TimeMark? = null


    var enabled = false
    var afterMin = 5


    fun start(on: Boolean, after: Int) {
        enabled = on
        afterMin = after
        if (started) return
        started = true
        if (on) task = LockTask.Unlock
    }


    fun onHidden() {
        if (hiddenAt == null) hiddenAt = TimeSource.Monotonic.markNow()
        PrivateGate.hidden()
    }


    fun onShown() {
        PrivateGate.shown()
        val h = hiddenAt ?: return
        hiddenAt = null
        if (enabled && (task == null || task == LockTask.Private) && h.elapsedNow() >= afterMin.minutes) {
            task = LockTask.Unlock

            PrivateGate.replaced()
        }
    }


    val due: Boolean get() = locked || (enabled && (hiddenAt?.let { it.elapsedNow() >= afterMin.minutes } ?: false))


    fun begin(t: LockTask) {
        if (task == LockTask.Unlock) return
        task = t
    }


    fun cancel() {
        if (task == LockTask.Unlock) return
        task = null
        PrivateGate.dismissed()
    }

    fun done() {
        task = null
        failures = 0
        coolUntil = 0L
        lockouts = 0
    }


    fun unlockedByBiometric() {
        if (task == LockTask.Unlock) done()
    }

    fun coolingSeconds(): Int {
        if (coolUntil == 0L) return 0
        val t = now()
        val cap = waitSeconds(lockouts)

        if (coolUntil - t > cap * 1_000L) coolUntil = t + cap * 1_000L
        val left = ((coolUntil - t + 999) / 1_000).toInt()
        if (left <= 0) {
            coolUntil = 0L
            failures = 0
            return 0
        }
        return left
    }


    fun waitSeconds(n: Int): Int = (COOL_SECONDS shl (n - 1).coerceIn(0, 4)).coerceAtMost(COOL_MAX_SECONDS)


    suspend fun loadTries(secure: KeyValueStore) {
        if (triesLoaded) return
        triesLoaded = true
        val raw = try {
            secure.get(TRIES_KEY)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val p = raw?.split(':')?.mapNotNull { it.toLongOrNull() } ?: return
        if (p.size != 3) return
        failures = p[0].toInt().coerceIn(0, MAX_TRIES)
        coolUntil = p[1].coerceAtLeast(0L)
        lockouts = p[2].toInt().coerceIn(0, 100)
    }


    suspend fun saveTries(secure: KeyValueStore) {

        try {
            if (failures == 0 && coolUntil == 0L && lockouts == 0) secure.remove(TRIES_KEY) else secure.set(TRIES_KEY, "$failures:$coolUntil:$lockouts")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }


    suspend fun pinSaved(secure: KeyValueStore): Boolean = parse(secure.get(KEY)) != null

    fun dropLostPin() {
        enabled = false
        if (task == LockTask.Unlock) task = null
    }


    fun hash(salt: String, pin: String): String {
        var h = Sha256.hex("$salt:$pin".encodeToByteArray())
        repeat(ROUNDS) { h = Sha256.hex("$salt$h".encodeToByteArray()) }
        return h
    }

    fun encode(salt: String, hash: String): String = "$salt:$hash"
    fun parse(raw: String?): Pair<String, String>? = raw?.split(':')?.takeIf { it.size == 2 && it.all { s -> s.isNotEmpty() } }?.let { it[0] to it[1] }

    fun valid(pin: String): Boolean = pin.length == LENGTH && pin.all { it in '0'..'9' }


    suspend fun check(secure: KeyValueStore, pin: String): PinResult {
        loadTries(secure)
        coolingSeconds().takeIf { it > 0 }?.let { return PinResult.Cooling(it) }
        val stored = parse(secure.get(KEY)) ?: return PinResult.Ok

        failures++
        saveTries(secure)
        if (hash(stored.first, pin) == stored.second) {
            failures = 0
            coolUntil = 0L
            lockouts = 0
            saveTries(secure)
            return PinResult.Ok
        }
        if (failures >= MAX_TRIES) {
            lockouts++
            val wait = waitSeconds(lockouts)
            coolUntil = now() + wait * 1_000L
            saveTries(secure)
            return PinResult.Cooling(wait)
        }
        return PinResult.Wrong(MAX_TRIES - failures)
    }


    suspend fun matches(secure: KeyValueStore, pin: String): Boolean = parse(secure.get(KEY))?.let { hash(it.first, pin) == it.second } ?: false

    suspend fun save(secure: KeyValueStore, pin: String) {
        val salt = Random.nextBytes(12).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        secure.set(KEY, encode(salt, hash(salt, pin)))
    }

    suspend fun clear(secure: KeyValueStore) = secure.remove(KEY)

    @OptIn(ExperimentalTime::class)
    private fun wallNow(): Long = Clock.System.now().toEpochMilliseconds()


    internal fun resetForTest() {
        task = null
        failures = 0
        coolUntil = 0L
        lockouts = 0
        triesLoaded = false
        now = { wallNow() }
        started = false
        hiddenAt = null
        enabled = false
        afterMin = 5
        PrivateGate.resetForTest()
    }
}
