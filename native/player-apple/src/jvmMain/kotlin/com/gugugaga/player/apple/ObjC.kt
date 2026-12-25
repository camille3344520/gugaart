package com.gugugaga.player.apple

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.util.concurrent.ConcurrentHashMap








internal object ObjC {
    private val objc = NativeLibrary.getInstance("objc")
    private val system = NativeLibrary.getInstance("System")
    private val msgSend: Function = objc.getFunction("objc_msgSend")
    private val getClass: Function = objc.getFunction("objc_getClass")
    private val registerName: Function = objc.getFunction("sel_registerName")
    private val className: Function = objc.getFunction("object_getClassName")
    private val dispatchSyncF: Function = system.getFunction("dispatch_sync_f")
    private val dispatchAsyncF: Function = system.getFunction("dispatch_async_f")
    private val mainQueue: Pointer = system.getGlobalVariableAddress("_dispatch_main_q")
    private val pthreadMain: Function = system.getFunction("pthread_main_np")
    private val selectors = ConcurrentHashMap<String, Pointer>()
    private val classes = ConcurrentHashMap<String, Pointer>()

    @Structure.FieldOrder("x", "y", "w", "h")
    class Rect() : Structure(), Structure.ByValue {
        @JvmField var x = 0.0
        @JvmField var y = 0.0
        @JvmField var w = 0.0
        @JvmField var h = 0.0

        constructor(x: Double, y: Double, w: Double, h: Double) : this() {
            this.x = x; this.y = y; this.w = w; this.h = h
        }

        override fun toString() = "($x,$y ${w}x$h)"
    }

    fun cls(name: String): Pointer = classes.getOrPut(name) { getClass.invokePointer(arrayOf<Any>(name)) ?: error("no Objective-C class $name") }
    fun sel(name: String): Pointer = selectors.getOrPut(name) { registerName.invokePointer(arrayOf<Any>(name)) }

    private fun pack(target: Pointer, selector: String, args: Array<out Any?>): Array<Any?> =
        arrayOfNulls<Any?>(args.size + 2).also { it[0] = target; it[1] = sel(selector); args.copyInto(it, 2) }

    fun msg(target: Pointer, selector: String, vararg args: Any?): Pointer? = msgSend.invokePointer(pack(target, selector, args))
    fun msgLong(target: Pointer, selector: String, vararg args: Any?): Long = msgSend.invokeLong(pack(target, selector, args))
    fun msgBool(target: Pointer, selector: String, vararg args: Any?): Boolean = (msgSend.invokeInt(pack(target, selector, args)) and 0xff) != 0
    fun msgDouble(target: Pointer, selector: String, vararg args: Any?): Double = msgSend.invokeDouble(pack(target, selector, args))
    fun msgRect(target: Pointer, selector: String, vararg args: Any?): Rect = msgSend.invoke(Rect::class.java, pack(target, selector, args)) as Rect
    fun send(target: Pointer, selector: String, vararg args: Any?) { msgSend.invokeVoid(pack(target, selector, args)) }

    fun classNameOf(obj: Pointer?): String = if (obj == null) "nil" else className.invokePointer(arrayOf<Any>(obj))?.getString(0) ?: "?"
    fun string(ns: Pointer?): String? = ns?.let { msg(it, "UTF8String")?.getString(0, "UTF-8") }
    fun nsString(s: String): Pointer = msg(cls("NSString"), "stringWithUTF8String:", s)!!

    fun isMainThread(): Boolean = pthreadMain.invokeInt(emptyArray()) != 0

    fun interface Work : Callback {
        fun invoke(ctx: Pointer?)
    }


    fun <T> onMain(block: () -> T): T {
        if (isMainThread()) return block()
        var result: Result<T>? = null
        val work = Work { result = runCatching(block) }
        dispatchSyncF.invokeVoid(arrayOf<Any?>(mainQueue, null, work))
        return result!!.getOrThrow()
    }

    private val pendingAsync = ConcurrentHashMap<Long, Work>()
    private val asyncSeq = java.util.concurrent.atomic.AtomicLong()


    fun onMainAsync(block: () -> Unit) {
        val id = asyncSeq.incrementAndGet()
        val work = Work {
            pendingAsync.remove(id)
            runCatching(block)
        }
        pendingAsync[id] = work
        dispatchAsyncF.invokeVoid(arrayOf<Any?>(mainQueue, null, work))
    }


    inline fun <T> transaction(block: () -> T): T {
        val tx = cls("CATransaction")
        send(tx, "begin")
        send(tx, "setDisableActions:", 1)
        try {
            return block()
        } finally {
            send(tx, "commit")
        }
    }

    @Structure.FieldOrder("x", "y")
    class Point() : Structure(), Structure.ByValue {
        @JvmField var x = 0.0
        @JvmField var y = 0.0

        constructor(x: Double, y: Double) : this() {
            this.x = x; this.y = y
        }
    }

    fun array(ns: Pointer?): List<Pointer> {
        if (ns == null) return emptyList()
        val n = msgLong(ns, "count")
        return (0 until n).mapNotNull { msg(ns, "objectAtIndex:", it) }
    }
}
