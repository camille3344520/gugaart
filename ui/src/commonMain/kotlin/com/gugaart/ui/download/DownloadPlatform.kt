package com.gugaart.ui.download

import kotlinx.coroutines.flow.StateFlow









interface DownloadStorage {

    fun length(name: String): Long


    fun open(name: String, append: Boolean): DownloadSink


    fun rename(from: String, to: String): Boolean

    fun delete(name: String)

    fun readText(name: String): String?


    fun writeText(name: String, text: String)


    fun fileUrl(name: String): String


    fun freeBytes(): Long?
}


interface DownloadSink {
    fun write(bytes: ByteArray, offset: Int, length: Int)
    fun close()
}


data class NetState(val online: Boolean, val unmetered: Boolean) {
    companion object {
        val UNKNOWN_ONLINE = NetState(online = true, unmetered = true)
    }
}


interface DownloadHost {
    val storage: DownloadStorage


    val network: StateFlow<NetState>





    fun keepAlive(on: Boolean)


    fun onUserStart() {}
}
