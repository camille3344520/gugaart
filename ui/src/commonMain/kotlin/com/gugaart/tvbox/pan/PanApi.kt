package com.gugaart.tvbox.pan










enum class PanKind { Quark, UC, Ali }





data class PanQr(
    val kind: PanKind,
    val content: String,
    val expiresAtMs: Long,
    internal val state: Map<String, String> = emptyMap(),
) {
    override fun toString(): String = "PanQr($kind, content=${PanRedact.url(content)}, expiresAtMs=$expiresAtMs, state=${state.keys})"
}

sealed interface PanQrState {

    data object Waiting : PanQrState


    data object Scanned : PanQrState


    data object Expired : PanQrState


    data class Confirmed(val account: PanAccount) : PanQrState


    data class Failed(val message: String) : PanQrState
}


data class PanAccount(val kind: PanKind, val nickname: String, val credentials: String, val named: Boolean = true) {
    override fun toString(): String = "PanAccount($kind, nickname=$nickname, credentials=<${credentials.length} chars>)"
}


data class PanFile(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val size: Long?,
    val isVideo: Boolean,
    val thumbnail: String?,
)


data class PanPage(val files: List<PanFile>, val nextCursor: String?)






data class PanStream(val label: String, val url: String, val headers: Map<String, String>) {
    override fun toString(): String = "PanStream($label, url=${PanRedact.url(url)}, headers=${headers.keys})"
}


data class PanShareRef(val kind: PanKind, val shareId: String, val passcode: String?) {
    override fun toString(): String = "PanShareRef($kind, $shareId, passcode=${if (passcode.isNullOrEmpty()) "none" else "****"})"
}


fun interface PanCredentialListener {
    fun onChanged(kind: PanKind, old: String, new: String)
}

class PanException(val reason: Reason, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Reason {

        Auth,


        Passcode,


        ShareGone,


        NeedsSave,


        RateLimited,


        Network,


        Api,
    }

    override fun toString(): String = "PanException($reason: $message)"
}


const val PAN_TEMP_DIR: String = "gugaart-temp"

interface PanDrive {
    val kind: PanKind





    val shareStreamsWithoutSave: Boolean


    suspend fun qrStart(): PanQr


    suspend fun qrPoll(qr: PanQr): PanQrState






    suspend fun account(credentials: String): PanAccount?


    suspend fun list(credentials: String, folderId: String? = null, cursor: String? = null): PanPage


    suspend fun streams(credentials: String, file: PanFile): List<PanStream>


    suspend fun shareList(credentials: String, share: PanShareRef, folderId: String? = null, cursor: String? = null): PanPage


    suspend fun shareStreams(credentials: String, share: PanShareRef, file: PanFile): List<PanStream>





    suspend fun saveAndPlay(credentials: String, share: PanShareRef, file: PanFile): List<PanStream>


    suspend fun cleanupTemp(credentials: String)
}

object PanDrives {




    fun of(kind: PanKind, http: PanHttp = defaultPanHttp(), listener: PanCredentialListener? = null): PanDrive = when (kind) {
        PanKind.Quark -> QuarkUcDrive(QuarkUcConfig.Quark, http, listener)
        PanKind.UC -> QuarkUcDrive(QuarkUcConfig.Uc, http, listener)
        PanKind.Ali -> AliDrive(http, listener)
    }
}
