package com.gugaart.desktop.mac

import com.gugaart.ui.lock.BiometricHost
import com.sun.jna.Callback
import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference

/*
 * 应用锁的触控 ID（2.2，Mac）：LocalAuthentication 的 LAContext，经 JNA 调 Objective-C。
 * `evaluatePolicy:localizedReason:reply:` 只收块：和「正在播放」的封面一样手写一个全局块（不捕获变量），
 * 结果交给正在等的那一个（同一时间只问一次）。没有触控 ID 的 Mac（或读不到框架）= 不可用，只用密码。
 */
internal object MacBiometric {
    private const val POLICY_BIOMETRICS = 1L

    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val system by lazy { NativeLibrary.getInstance("System") }
    private val la by lazy { NativeLibrary.getInstance("/System/Library/Frameworks/LocalAuthentication.framework/LocalAuthentication") }
    private val msgSend: Function by lazy { objc.getFunction("objc_msgSend") }

    private fun cls(name: String): Pointer = objc.getFunction("objc_getClass").invokePointer(arrayOf<Any>(name)) ?: error("no Objective-C class $name")
    private fun sel(name: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf<Any>(name))
    private fun pack(target: Pointer, selector: String, args: Array<out Any?>): Array<Any?> =
        arrayOfNulls<Any?>(args.size + 2).also { it[0] = target; it[1] = sel(selector); args.copyInto(it, 2) }
    private fun msg(target: Pointer, selector: String, vararg args: Any?): Pointer? = msgSend.invokePointer(pack(target, selector, args))
    private fun msgBool(target: Pointer, selector: String, vararg args: Any?): Boolean = (msgSend.invokeInt(pack(target, selector, args)) and 0xFF) != 0

    private fun newContext(): Pointer? = runCatching {
        la // 框架先装进来，类才查得到
        msg(msg(cls("LAContext"), "alloc")!!, "init")
    }.getOrNull()

    fun interface Reply : Callback {
        fun invoke(block: Pointer?, success: Byte, error: Pointer?)
    }

    private val waiting = AtomicReference<CompletableDeferred<Boolean>?>(null)
    private val reply = Reply { _, ok, _ -> waiting.getAndSet(null)?.complete(ok.toInt() != 0) }

    /** 手写的全局块：isa / flags / reserved / invoke / descriptor（32 字节），descriptor = reserved / size（16 字节）。 */
    private val block: Memory by lazy {
        val descriptor = Memory(16).apply { setLong(0, 0); setLong(8, 32) }
        Memory(32 + 16).apply {
            setPointer(0, system.getGlobalVariableAddress("_NSConcreteGlobalBlock"))
            setInt(8, 1 shl 28) // BLOCK_IS_GLOBAL
            setInt(12, 0)
            setPointer(16, CallbackReference.getFunctionPointer(reply))
            write(32, descriptor.getByteArray(0, 16), 0, 16)
            setPointer(24, share(32))
        }
    }

    fun available(): Boolean = runCatching {
        val ctx = newContext() ?: return false
        val ok = msgBool(ctx, "canEvaluatePolicy:error:", POLICY_BIOMETRICS, Pointer.NULL)
        msg(ctx, "release")
        ok
    }.getOrDefault(false)

    suspend fun authenticate(reason: String): Boolean = withContext(Dispatchers.IO) {
        val ctx = newContext() ?: return@withContext false
        val wait = CompletableDeferred<Boolean>()
        waiting.getAndSet(wait)?.complete(false)
        try {
            val text = msg(cls("NSString"), "stringWithUTF8String:", reason)
            msgSend.invokeVoid(pack(ctx, "evaluatePolicy:localizedReason:reply:", arrayOf(POLICY_BIOMETRICS, text, block)))
            wait.await()
        } catch (e: Exception) {
            waiting.compareAndSet(wait, null)
            false
        } finally {
            msg(ctx, "release")
        }
    }

    fun host(): BiometricHost = BiometricHost("触控 ID", ::available, ::authenticate)
}
