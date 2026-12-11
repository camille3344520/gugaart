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

/*
 * 应用锁（2.2）：4 位数字密码；手机 / iPhone / Mac 可以用指纹 / 面容 / 触控 ID 解。开着的话，启动时锁、离开（切到后台 /
 * 窗口失去焦点）超过设定的时间回来也锁。开没开、多久上锁放在画报设置里（启动时同步读到，开着就先盖住，不闪出内容）；
 * 密码只存加盐的哈希，放在安全存储里。错 5 次要等 30 秒。忘了密码：只能清应用数据（写在设置里）。
 */

/** 平台的指纹 / 面容（壳给；没有 = null）。[label]：「指纹」「面容」「触控 ID」。 */
class BiometricHost(val label: String, val available: () -> Boolean, val authenticate: suspend (reason: String) -> Boolean)

val LocalBiometric = staticCompositionLocalOf<BiometricHost?> { null }

/** 锁屏上正在做什么。 */
enum class LockTask {
    /** 锁着：输对了才进。 */
    Unlock,

    /** 设密码：输一遍 → 再输一遍。 */
    Set,

    /** 关掉应用锁：先输现在的密码。 */
    Disable,

    /** 改密码：先输现在的 → 新的两遍。 */
    Change,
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
    /** 连着被冷却几次后最长等多久（秒）：30 → 60 → 120 → 240 → 300。 */
    const val COOL_MAX_SECONDS = 300
    /** 错的次数和冷却到几点（墙钟毫秒）也存着：杀掉重开不清零（2.2 审查）。 */
    const val TRIES_KEY = "gugaart.lock.tries.v1"
    private const val ROUNDS = 2_000

    /** 离开多久后上锁（分钟）；0 = 一离开就锁。 */
    val AFTER_STEPS = listOf(0, 1, 5, 15, 60)

    fun afterLabel(min: Int): String = when (min) {
        0 -> "立即"
        60 -> "1 小时"
        else -> "$min 分钟"
    }

    /** 现在盖着的锁屏；null = 没盖。 */
    var task: LockTask? by mutableStateOf(null)
        private set

    /** 锁屏正画在最上面（含启动第一帧的盖布）：电视的菜单键这时不开面板。 */
    var shown by mutableStateOf(false)

    /** 锁着（[LockTask.Unlock]）。 */
    val locked: Boolean get() = task == LockTask.Unlock

    var failures by mutableIntStateOf(0)
        private set
    /** 冷却到几点（墙钟毫秒）；0 = 没在冷却。 */
    private var coolUntil = 0L
    /** 上次输对以后被冷却过几次（等得越来越久）。 */
    private var lockouts = 0
    private var triesLoaded = false
    internal var now: () -> Long = { wallNow() }
    var started = false
        private set
    private var hiddenAt: TimeMark? = null

    /** 画报设置里的开关（根随设置更新）。 */
    var enabled = false
    var afterMin = 5

    /** 启动：开着就锁（只第一次）。 */
    fun start(on: Boolean, after: Int) {
        enabled = on
        afterMin = after
        if (started) return
        started = true
        if (on) task = LockTask.Unlock
    }

    /** 壳：应用到后台 / 窗口失去焦点。 */
    fun onHidden() {
        if (hiddenAt == null) hiddenAt = TimeSource.Monotonic.markNow()
    }

    /** 壳：回到前台。离开够久了就锁。 */
    fun onShown() {
        val h = hiddenAt ?: return
        hiddenAt = null
        if (enabled && task == null && h.elapsedNow() >= afterMin.minutes) task = LockTask.Unlock
    }

    /** 设置里：开始设 / 关 / 改。 */
    fun begin(t: LockTask) {
        if (task == LockTask.Unlock) return
        task = t
    }

    /** 设置里的那几种可以取消；锁屏不行。 */
    fun cancel() {
        if (task != LockTask.Unlock) task = null
    }

    fun done() {
        task = null
        failures = 0
        coolUntil = 0L
        lockouts = 0
    }

    /** 指纹 / 面容过了。 */
    fun unlockedByBiometric() {
        if (task == LockTask.Unlock) done()
    }

    fun coolingSeconds(): Int {
        if (coolUntil == 0L) return 0
        val t = now()
        val cap = waitSeconds(lockouts)
        // 墙钟往回拨了（电视盒子开机时钟还没对上）：截止时间本身拉回来，不多等，倒计时也不卡住
        if (coolUntil - t > cap * 1_000L) coolUntil = t + cap * 1_000L
        val left = ((coolUntil - t + 999) / 1_000).toInt()
        if (left <= 0) {
            coolUntil = 0L
            failures = 0
            return 0
        }
        return left
    }

    /** 第 n 次冷却等多久。纯函数，有单测。 */
    fun waitSeconds(n: Int): Int = (COOL_SECONDS shl (n - 1).coerceIn(0, 4)).coerceAtMost(COOL_MAX_SECONDS)

    /** 读回存着的错次数 / 冷却（启动后第一次用到时）。 */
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

    /** 把现在的错次数 / 冷却存下（指纹解开后也调一次，清零）。 */
    suspend fun saveTries(secure: KeyValueStore) {
        // 尽力而为：存不进去（磁盘满、只读）不能挡住核对密码，更不能把应用带崩
        try {
            if (failures == 0 && coolUntil == 0L && lockouts == 0) secure.remove(TRIES_KEY) else secure.set(TRIES_KEY, "$failures:$coolUntil:$lockouts")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** 设置里开着锁、密码却不在了（安卓密钥库被重置、存储一时读不到）：这一次不上锁，设置不动（下次启动再看）。 */
    suspend fun pinSaved(secure: KeyValueStore): Boolean = parse(secure.get(KEY)) != null

    fun dropLostPin() {
        enabled = false
        if (task == LockTask.Unlock) task = null
    }

    /** 加盐、多轮的哈希（防止拿到存储的人直接查表）。纯函数，有单测。 */
    fun hash(salt: String, pin: String): String {
        var h = Sha256.hex("$salt:$pin".encodeToByteArray())
        repeat(ROUNDS) { h = Sha256.hex("$salt$h".encodeToByteArray()) }
        return h
    }

    fun encode(salt: String, hash: String): String = "$salt:$hash"
    fun parse(raw: String?): Pair<String, String>? = raw?.split(':')?.takeIf { it.size == 2 && it.all { s -> s.isNotEmpty() } }?.let { it[0] to it[1] }

    fun valid(pin: String): Boolean = pin.length == LENGTH && pin.all { it in '0'..'9' }

    /** 核对密码。没存过密码（被清掉了）= 放行。 */
    suspend fun check(secure: KeyValueStore, pin: String): PinResult {
        loadTries(secure)
        coolingSeconds().takeIf { it > 0 }?.let { return PinResult.Cooling(it) }
        val stored = parse(secure.get(KEY)) ?: return PinResult.Ok
        // 先记下这一次再核对：核对中途被杀掉也算一次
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

    suspend fun save(secure: KeyValueStore, pin: String) {
        val salt = Random.nextBytes(12).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        secure.set(KEY, encode(salt, hash(salt, pin)))
    }

    suspend fun clear(secure: KeyValueStore) = secure.remove(KEY)

    @OptIn(ExperimentalTime::class)
    private fun wallNow(): Long = Clock.System.now().toEpochMilliseconds()

    /** 测试用：回到刚启动。 */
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
    }
}
