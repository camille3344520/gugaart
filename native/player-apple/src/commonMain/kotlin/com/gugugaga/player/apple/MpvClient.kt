package com.gugugaga.player.apple

import com.gugugaga.app.player.VideoRect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow


enum class MpvFormat { String, Flag, Int64, Double }


sealed interface MpvEvent {

    data class Property(val name: String, val value: Any?) : MpvEvent
    data object StartFile : MpvEvent
    data object FileLoaded : MpvEvent


    data class EndFile(val reason: EndReason, val error: Int = 0) : MpvEvent


    data object PlaybackRestart : MpvEvent
    data object VideoReconfig : MpvEvent


    data object AudioReconfig : MpvEvent


    data object Shutdown : MpvEvent
}

enum class EndReason { Eof, Stop, Quit, Error, Redirect, Other }


class MpvClientException(val error: Int, message: String) : Exception(message)


class MpvStill(val width: Int, val height: Int, val bgrx: ByteArray)





interface MpvClient {

    fun setOption(name: String, value: String)


    fun initialize()


    suspend fun command(vararg args: String)


    suspend fun getProperty(name: String): String?


    fun setProperty(name: String, value: String): Boolean


    fun observe(name: String, format: MpvFormat)


    val events: Flow<MpvEvent>





    suspend fun still(maxWidth: Int): MpvStill?


    fun destroy()
}





interface VideoLayerHost {

    fun prepare(client: MpvClient)





    suspend fun attach(client: MpvClient)


    fun setViewport(rect: VideoRect?)


    val displayHdr: StateFlow<Boolean>


    fun release()


    fun dispose()
}
