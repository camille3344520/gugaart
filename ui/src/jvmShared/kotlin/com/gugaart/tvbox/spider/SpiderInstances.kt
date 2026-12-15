package com.gugaart.tvbox.spider

import com.gugaart.tvbox.SpiderMethod
import java.util.concurrent.ConcurrentHashMap

/** 同站的初始化串行，网络调用并发。失效的实例等正在用它的调用都结束再销毁。 */
internal class SpiderInstances<T : Any>(private val destroy: (T) -> Unit) {
    private class Slot<T>(val value: T, var users: Int = 0)
    private val instances = ConcurrentHashMap<String, Slot<T>>()
    private val locks = ConcurrentHashMap<String, Any>()

    fun call(key: String, method: String, create: () -> T, dispatch: (T) -> String?): String? {
        val lock = locks.computeIfAbsent(key) { Any() }
        val slot = synchronized(lock) {
            val current = instances[key] ?: Slot(create()).also { instances[key] = it }
            current.users++
            current
        }
        var invalid = false
        try {
            val result = dispatch(slot.value)
            // 空字符串不是合法的空列表。保留正常返回 {"list":[]} 的实例。
            invalid = method == SpiderMethod.SEARCH && result.isNullOrBlank()
            return result
        } finally {
            val retired = synchronized(lock) {
                if (invalid) instances.remove(key, slot)
                --slot.users == 0 && instances[key] !== slot
            }
            if (retired) runCatching { destroy(slot.value) }
        }
    }

    fun clear() {
        for ((key, slot) in instances) {
            val idle = synchronized(locks.getValue(key)) { instances.remove(key, slot) && slot.users == 0 }
            if (idle) runCatching { destroy(slot.value) }
        }
    }
}
