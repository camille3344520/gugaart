package com.gugaart.tvbox.spider

import com.gugaart.tvbox.SpiderMethod
import java.util.concurrent.ConcurrentHashMap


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


    fun forget(key: String) {
        val slot = instances[key] ?: return
        val idle = synchronized(locks.getValue(key)) { instances.remove(key, slot) && slot.users == 0 }
        if (idle) runCatching { destroy(slot.value) }
    }

    fun clear() {
        for (key in instances.keys) forget(key)
    }
}
