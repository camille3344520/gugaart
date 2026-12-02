package com.gugaart.tvbox.pan

/**
 * 网盘（夸克 / UC / 阿里云盘）的后端接口：扫码登录、浏览「我的网盘」、播放、分享链接。
 * 纯逻辑，不带界面；界面层只调这里的 [PanDrive]。
 *
 * - 凭据（[PanAccount.credentials]）是不透明的字符串，界面存进安全存储；任何类的 `toString()` 都不打印凭据、Cookie、令牌。
 * - 文件 id、目录 id、游标都是不透明的：原样从 [PanPage] 拿、原样传回来。
 * - 会写用户网盘的只有 [PanDrive.saveAndPlay] 和 [PanDrive.cleanupTemp]（只动专用临时目录 [PAN_TEMP_DIR]）。
 * - 出错抛 [PanException]（[PanException.Reason] 给界面分情况提示）。
 */
enum class PanKind { Quark, UC, Ali }

/**
 * 一张登录二维码。[content] 是要编码成二维码的文本（网盘手机 App 扫）；[expiresAtMs] 是估计的过期时刻（墙钟毫秒），
 * 真正的过期以服务端为准（[PanDrive.qrPoll] 返回 [PanQrState.Expired]）。[state] 是轮询要用的内部数据。
 */
data class PanQr(
    val kind: PanKind,
    val content: String,
    val expiresAtMs: Long,
    internal val state: Map<String, String> = emptyMap(),
) {
    override fun toString(): String = "PanQr($kind, content=${PanRedact.url(content)}, expiresAtMs=$expiresAtMs, state=${state.keys})"
}

sealed interface PanQrState {
    /** 还没扫。 */
    data object Waiting : PanQrState

    /** 已扫，等手机上确认（夸克 / UC 的扫码接口不区分这一步，只有阿里会给）。 */
    data object Scanned : PanQrState

    /** 过期了：重新 [PanDrive.qrStart]。 */
    data object Expired : PanQrState

    /** 登录成功。 */
    data class Confirmed(val account: PanAccount) : PanQrState

    /** 失败（手机上取消、风控等）；[message] 可以直接给用户看。 */
    data class Failed(val message: String) : PanQrState
}

/** 一个已登录的网盘账号。[credentials] 是秘密：只进安全存储，不打印、不写日志。 */
data class PanAccount(val kind: PanKind, val nickname: String, val credentials: String) {
    override fun toString(): String = "PanAccount($kind, nickname=$nickname, credentials=<${credentials.length} chars>)"
}

/** 网盘里的一个文件或目录。[id] 不透明（可能把多段信息编在一起），只原样传回。[size] 目录为 null。 */
data class PanFile(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val size: Long?,
    val isVideo: Boolean,
    val thumbnail: String?,
)

/** 一页目录内容；[nextCursor] 为 null = 没有下一页。 */
data class PanPage(val files: List<PanFile>, val nextCursor: String?)

/**
 * 一路可播的流。[label]：`原画` / `4K` / `2K` / `1080P` / `720P` / `540P` …；
 * [headers] 是 CDN 要的请求头（Referer / Cookie / User-Agent），播放器取流时必须带上。
 * 列表里原画（若有）排第一，转码的按清晰度从高到低。
 */
data class PanStream(val label: String, val url: String, val headers: Map<String, String>) {
    override fun toString(): String = "PanStream($label, url=${PanRedact.url(url)}, headers=${headers.keys})"
}

/** 一个分享：哪个网盘、分享 id、提取码（没有为 null）。 */
data class PanShareRef(val kind: PanKind, val shareId: String, val passcode: String?) {
    override fun toString(): String = "PanShareRef($kind, $shareId, passcode=${if (passcode.isNullOrEmpty()) "none" else "****"})"
}

/** 凭据被网盘刷新了（阿里的 refresh token 每次刷新都会换新；夸克 / UC 的登录 Cookie 换了）：界面把存着的 [old] 换成 [new]。 */
fun interface PanCredentialListener {
    fun onChanged(kind: PanKind, old: String, new: String)
}

class PanException(val reason: Reason, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Reason {
        /** 没登录 / 登录失效：重新扫码。 */
        Auth,

        /** 提取码错或缺。 */
        Passcode,

        /** 分享已取消 / 过期 / 不存在。 */
        ShareGone,

        /** 这个网盘的分享文件只能先转存再播（夸克 / UC）：问过用户后调 [PanDrive.saveAndPlay]。 */
        NeedsSave,

        /** 请求太频繁。 */
        RateLimited,

        /** 网络不通 / 超时。 */
        Network,

        /** 其它接口错误；message 是服务端给的原因。 */
        Api,
    }

    override fun toString(): String = "PanException($reason: $message)"
}

/** 夸克 / UC / 阿里共用的专用临时目录名（在用户网盘根目录下）：[PanDrive.saveAndPlay] 转存到这里，[PanDrive.cleanupTemp] 只清这里。 */
const val PAN_TEMP_DIR: String = "gugaart-temp"

interface PanDrive {
    val kind: PanKind

    /**
     * 分享里的文件能不能不转存直接播：false（夸克 / UC）= [shareStreams] 一定抛 [PanException.Reason.NeedsSave]，
     * 界面要先问用户再调 [saveAndPlay]；true（阿里）= [shareStreams] 直接给流。
     */
    val shareStreamsWithoutSave: Boolean

    /** 取一张登录二维码（匿名请求，不需要账号）。 */
    suspend fun qrStart(): PanQr

    /** 查一次二维码状态。界面每 2 秒左右调一次，直到 [PanQrState.Confirmed] / [PanQrState.Expired] / [PanQrState.Failed]。 */
    suspend fun qrPoll(qr: PanQr): PanQrState

    /**
     * 校验 / 刷新凭据并取昵称。null = 凭据失效（要重新扫码）；网络错误抛 [PanException]。
     * 返回的 [PanAccount.credentials] 可能是刷新过的新凭据：界面要存新的。
     * 也接受手填的原始凭据：夸克 / UC 的整段 Cookie、阿里的 refresh token（TVBox 配置里常见的写法）。
     */
    suspend fun account(credentials: String): PanAccount?

    /** 列「我的网盘」的一个目录（[folderId] 为 null = 根目录），分页。 */
    suspend fun list(credentials: String, folderId: String? = null, cursor: String? = null): PanPage

    /** 「我的网盘」里一个文件的可播流（原画优先）。 */
    suspend fun streams(credentials: String, file: PanFile): List<PanStream>

    /** 列分享里的一个目录（[folderId] 为 null = 分享根目录）。夸克 / UC / 阿里都可以不登录（[credentials] 传空串）。 */
    suspend fun shareList(credentials: String, share: PanShareRef, folderId: String? = null, cursor: String? = null): PanPage

    /** 分享文件的可播流，**不写**用户的网盘。夸克 / UC 不支持（抛 [PanException.Reason.NeedsSave]）。 */
    suspend fun shareStreams(credentials: String, share: PanShareRef, file: PanFile): List<PanStream>

    /**
     * **会写用户的网盘**：把分享文件转存到根目录下的 [PAN_TEMP_DIR]，再取流。转存前先清空这个目录里上一次留下的文件
     * （只清这个目录），这一次的文件留到下一次调用或 [cleanupTemp]（播放中途删掉，取到的直链可能会失效）。
     */
    suspend fun saveAndPlay(credentials: String, share: PanShareRef, file: PanFile): List<PanStream>

    /** **会写用户的网盘**：清空 [PAN_TEMP_DIR]（目录不存在就什么都不做）。界面在播放结束 / 退出播放器时调。 */
    suspend fun cleanupTemp(credentials: String)
}

object PanDrives {
    /**
     * 造一个网盘的实现。会话缓存（阿里的 access token、设备签名，夸克 / UC 的刷新 Cookie、分享令牌）在实例里：
     * 一个应用每种网盘留一个实例反复用。[listener] 收凭据轮换（阿里每次刷新令牌都会换 refresh token，不存新的下次就登录失效）。
     */
    fun of(kind: PanKind, http: PanHttp = defaultPanHttp(), listener: PanCredentialListener? = null): PanDrive = when (kind) {
        PanKind.Quark -> QuarkUcDrive(QuarkUcConfig.Quark, http, listener)
        PanKind.UC -> QuarkUcDrive(QuarkUcConfig.Uc, http, listener)
        PanKind.Ali -> AliDrive(http, listener)
    }
}
