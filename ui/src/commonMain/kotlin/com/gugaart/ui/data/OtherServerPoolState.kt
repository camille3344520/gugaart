package com.gugaart.ui.data

import com.gugugaga.core.EmbyClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile








internal class OtherPoolState(private val clock: () -> Long, private val idleMs: Long) {
    private class Entry(val client: EmbyClient, @Volatile var lastUsed: Long)

    @Volatile
    private var entries: Map<String, Entry> = emptyMap()

    @Volatile
    private var latency: Map<String, Int> = emptyMap()

    private val _health = MutableStateFlow<Map<String, OtherServerHealth>>(emptyMap())
    val health: StateFlow<Map<String, OtherServerHealth>> = _health.asStateFlow()


    @Volatile
    var built: Int = 0
        private set

    fun needsLogin(serverId: String): Boolean = _health.value[serverId] == OtherServerHealth.NeedsLogin


    fun cached(serverId: String): EmbyClient? {
        sweep()
        val e = entries[serverId] ?: return null
        e.lastUsed = clock()
        return e.client
    }


    fun getOrBuild(serverId: String, build: () -> EmbyClient?): EmbyClient? {
        if (needsLogin(serverId)) return null
        cached(serverId)?.let { return it }
        val c = build() ?: return null
        entries = entries + (serverId to Entry(c, clock()))
        built++
        return c
    }


    fun drop(serverId: String) {
        entries = entries - serverId
    }


    fun unauthorized(serverId: String) {
        entries = entries - serverId
        _health.update { it + (serverId to OtherServerHealth.NeedsLogin) }
    }


    fun clearNeedsLogin(serverId: String) {
        if (!needsLogin(serverId)) return
        _health.update { it - serverId }
    }

    fun latencyMs(serverId: String): Int? = latency[serverId]

    fun report(serverId: String, ms: Int?) {
        if (needsLogin(serverId)) return
        if (ms != null) latency = latency + (serverId to ms)
        _health.update { it + (serverId to if (ms != null) OtherServerHealth.Online else OtherServerHealth.Offline) }
    }


    fun sweep(): Int {
        val now = clock()
        val dead = entries.filterValues { now - it.lastUsed >= idleMs }.keys
        if (dead.isEmpty()) return 0
        entries = entries - dead
        return dead.size
    }


    val size: Int get() = entries.size
}
