package com.gugaart.ui.servers

import kotlinx.coroutines.flow.StateFlow













data class ServerEntry(
    val serverId: String,
    val userId: String,

    val name: String,

    val note: String?,

    val address: String,

    val userName: String,

    val isCurrent: Boolean,

    val lastUsedAt: Long?,
    val ping: PingState,
)


sealed interface PingState {

    data object Unknown : PingState


    data object Checking : PingState


    data class Online(val ms: Int) : PingState


    data object Offline : PingState
}


sealed interface SwitchResult {

    data object Ok : SwitchResult


    data object Offline : SwitchResult


    data object NeedsLogin : SwitchResult


    data class Failed(val reason: String) : SwitchResult
}




interface ServerSwitcher {

    val entries: StateFlow<List<ServerEntry>>


    fun refreshPings()


    fun search(query: String): List<ServerEntry>


    suspend fun switchTo(serverId: String, userId: String): SwitchResult


    suspend fun rename(serverId: String, note: String?)


    suspend fun remove(serverId: String)
}





fun sortServerEntries(entries: List<ServerEntry>): List<ServerEntry> =
    entries.sortedWith(
        compareByDescending<ServerEntry> { it.isCurrent }
            .thenByDescending { it.lastUsedAt ?: Long.MIN_VALUE }
            .thenBy { it.name }
            .thenBy { it.serverId }
            .thenBy { it.userId },
    )
