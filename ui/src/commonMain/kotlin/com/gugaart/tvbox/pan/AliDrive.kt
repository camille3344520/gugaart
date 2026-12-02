package com.gugaart.tvbox.pan

import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random

/**
 * 阿里云盘（alipan.com，原 aliyundrive.com）。
 *
 * - 扫码：`passport.alipan.com/newlogin/qrcode/generate.do` 取二维码（`codeContent`）→ `query.do` 轮询
 *   （NEW / SCANED / CONFIRMED / EXPIRED / CANCELED）→ 确认后 `bizExt`（Base64 的 JSON）里的 `pds_login_result.refreshToken`
 *   → `auth.alipan.com/v2/account/token` 换 access token（**每次换都会给一个新的 refresh token**，旧的要换掉）。
 * - 「我的网盘」：`adrive/v3/file/list`；默认盘之外还有「资源库」（`resource_drive_id`）时，根目录先给两个虚拟目录。
 *   取流：原画 `v2/file/get_download_url`，转码 `v2/file/get_video_preview_play_info`；这两个带设备签名（[AliDeviceKey]）。
 * - 分享：`v2/share_link/get_share_token` 换分享令牌（提取码）→ `adrive/v3/file/list`（匿名就能列）；
 *   取流**不写网盘**：原画 `v2/file/get_share_link_download_url`，转码 `v2/file/get_share_link_video_preview_play_info`（都要登录）。
 *   [saveAndPlay] 是兜底：`adrive/v2/batch` 的 `/file/copy` 转存到 [PAN_TEMP_DIR] 再按自己的文件取流。
 *
 * 文件 id：「我的网盘」是 `<drive_id>|<file_id>`，分享里是 `file_id`。
 */
internal class AliDrive(
    private val http: PanHttp,
    private val listener: PanCredentialListener?,
    private val now: () -> Long = { currentTimeMillis() },
    private val random: Random = Random.Default,
    private val deviceKeyOf: (String) -> AliDeviceKey? = ::aliDeviceKey,
) : PanDrive {
    override val kind: PanKind get() = PanKind.Ali
    override val shareStreamsWithoutSave: Boolean get() = true

    private class Session(var persisted: String, var creds: AliCredentials) {
        var device: AliDeviceKey? = null
        var deviceUserId: String? = null
    }

    private class ShareToken(val token: String, val expiresAtMs: Long)

    private val lock = Mutex()
    private val refreshLock = Mutex()
    private val sessions = HashMap<String, Session>()
    private val shareTokens = HashMap<String, ShareToken>()

    /* ---------------------------- 扫码 ---------------------------- */

    override suspend fun qrStart(): PanQr {
        val url = withQuery(
            PASSPORT + "generate.do",
            "appName" to "aliyun_drive", "fromSite" to "52", "appEntrance" to "web", "isMobile" to "false",
            "lang" to "zh_CN", "returnUrl" to "", "bizParams" to "", "_bx-v" to "2.2.3",
        )
        val resp = http.get(url, webHeaders())
        val data = parseJsonObject(resp.text).obj("content").obj("data")
        val t = data.str("t")
        val ck = data.str("ck")
        val content = data.str("codeContent")
        if (t.isNullOrEmpty() || ck.isNullOrEmpty() || content.isNullOrEmpty()) {
            throw PanException(PanException.Reason.Api, "取二维码失败（HTTP ${resp.status}）")
        }
        return PanQr(kind, content, now() + QR_TTL_MS, mapOf("t" to t, "ck" to ck))
    }

    override suspend fun qrPoll(qr: PanQr): PanQrState {
        if (qr.kind != kind) return PanQrState.Failed("二维码不属于这个网盘")
        val t = qr.state["t"]
        val ck = qr.state["ck"]
        if (t.isNullOrEmpty() || ck.isNullOrEmpty()) return PanQrState.Failed("二维码无效")
        val form = listOf(
            "t" to t, "ck" to ck, "appName" to "aliyun_drive", "appEntrance" to "web", "isMobile" to "false",
            "lang" to "zh_CN", "returnUrl" to "", "fromSite" to "52", "bizParams" to "", "navlanguage" to "zh-CN", "navPlatform" to "Win32",
        )
        val resp = http.postForm(withQuery(PASSPORT + "query.do", "appName" to "aliyun_drive", "fromSite" to "52", "_bx-v" to "2.2.3"), form, webHeaders())
        val data = parseJsonObject(resp.text).obj("content").obj("data")
            ?: throw PanException(PanException.Reason.Api, "查扫码状态失败（HTTP ${resp.status}）")
        return when (data.str("qrCodeStatus")) {
            "NEW" -> if (now() > qr.expiresAtMs) PanQrState.Expired else PanQrState.Waiting
            "SCANED", "SCANNED" -> PanQrState.Scanned
            "CONFIRMED" -> {
                val rt = refreshTokenOf(data.str("bizExt")) ?: return PanQrState.Failed("登录未完成，重新扫码")
                try {
                    PanQrState.Confirmed(login(rt))
                } catch (e: PanException) {
                    if (e.reason == PanException.Reason.Auth) PanQrState.Failed("登录未完成，重新扫码") else throw e
                }
            }
            "EXPIRED" -> PanQrState.Expired
            "CANCELED", "CANCELLED" -> PanQrState.Failed("已在手机上取消登录")
            else -> PanQrState.Failed(data.str("titleMsg")?.takeIf { it.isNotBlank() } ?: "扫码登录失败")
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun refreshTokenOf(bizExt: String?): String? {
        if (bizExt.isNullOrEmpty()) return null
        val bytes = try {
            Base64.Default.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(bizExt.filterNot { it.isWhitespace() })
        } catch (_: IllegalArgumentException) {
            return null
        }
        // 昵称可能是 GBK，乱了无所谓：只要 ASCII 的 refreshToken，昵称另外从账号接口取
        return parseJsonObject(bytes.decodeToString()).obj("pds_login_result").str("refreshToken")?.takeIf { it.isNotEmpty() }
    }

    /** 新拿到的 refresh token → 换令牌 + 取账号信息，登记会话（不通知：界面还没存过任何东西）。 */
    private suspend fun login(refreshToken: String): PanAccount {
        val s = Session(refreshToken, AliCredentials(refreshToken))
        refreshLock.withLock { refresh(s, notify = false) }
        userGet(s, notify = false)
        lock.withLock {
            s.persisted = PanCredentials.encodeAli(s.creds)
            sessions[s.persisted] = s
        }
        return PanAccount(kind, nicknameOf(s), s.persisted)
    }

    /* ---------------------------- 账号 ---------------------------- */

    override suspend fun account(credentials: String): PanAccount? {
        val s = session(credentials) ?: return null
        try {
            ensureToken(s)
            userGet(s, notify = true)
        } catch (e: PanException) {
            if (e.reason == PanException.Reason.Auth) return null
            throw e
        }
        return PanAccount(kind, nicknameOf(s), lock.withLock { s.persisted })
    }

    private fun nicknameOf(s: Session): String = s.creds.nickname.ifBlank { "阿里云盘用户" }

    private suspend fun userGet(s: Session, notify: Boolean) {
        val o = aliCall(s, USER_URL, "{}", sign = false)
        s.creds = s.creds.copy(
            userId = o.str("user_id")?.takeIf { it.isNotEmpty() } ?: s.creds.userId,
            nickname = o.str("nick_name")?.takeIf { it.isNotBlank() } ?: o.str("user_name")?.takeIf { it.isNotBlank() } ?: s.creds.nickname,
            defaultDriveId = o.str("default_drive_id")?.takeIf { it.isNotEmpty() } ?: s.creds.defaultDriveId,
            resourceDriveId = o.str("resource_drive_id")?.takeIf { it.isNotEmpty() } ?: s.creds.resourceDriveId,
        )
        if (notify) persist(s)
    }

    /* ---------------------------- 我的网盘 ---------------------------- */

    override suspend fun list(credentials: String, folderId: String?, cursor: String?): PanPage {
        val s = requireSession(credentials)
        ensureDrives(s)
        val res = s.creds.resourceDriveId
        val def = s.creds.defaultDriveId
        if (folderId == null && res.isNotEmpty() && def.isNotEmpty() && res != def) {
            return PanPage(
                listOf(
                    PanFile("$res|root", "资源库", isFolder = true, size = null, isVideo = false, thumbnail = null),
                    PanFile("$def|root", "备份盘", isFolder = true, size = null, isVideo = false, thumbnail = null),
                ),
                null,
            )
        }
        val (drive, parent) = folderId?.let { splitId(s, it) } ?: ((def.ifEmpty { res }) to "root")
        val body = buildJsonObject {
            put("drive_id", drive)
            put("parent_file_id", parent)
            put("limit", PAGE_SIZE)
            put("marker", cursor.orEmpty())
            put("all", false)
            put("url_expire_sec", 14400)
            put("fields", "*")
            put("order_by", "name")
            put("order_direction", "ASC")
            put("image_thumbnail_process", "image/resize,w_400/format,jpeg")
            put("video_thumbnail_process", "video/snapshot,t_1000,f_jpg,ar_auto,w_300")
        }.toString()
        val o = aliCall(s, API + "adrive/v3/file/list", body, sign = true)
        val files = o.arr("items")?.objects.orEmpty().map { toFile(it, it.str("drive_id")?.takeIf { d -> d.isNotEmpty() } ?: drive) }
        return PanPage(files, o.str("next_marker")?.takeIf { it.isNotEmpty() })
    }

    override suspend fun streams(credentials: String, file: PanFile): List<PanStream> {
        val s = requireSession(credentials)
        ensureDrives(s)
        val (drive, fid) = splitId(s, file.id)
        return ownStreams(s, drive, fid, file.isVideo || isVideoName(file.name))
    }

    private suspend fun ownStreams(s: Session, drive: String, fid: String, video: Boolean): List<PanStream> {
        val original = suspend {
            val body = buildJsonObject {
                put("drive_id", drive)
                put("file_id", fid)
                put("expire_sec", 14400)
            }.toString()
            val o = aliCall(s, API + "v2/file/get_download_url", body, sign = true)
            (o.str("url") ?: o.str("cdn_url"))?.takeIf { it.startsWith("http") }
        }
        val preview = suspend {
            val body = buildJsonObject {
                put("drive_id", drive)
                put("file_id", fid)
                put("category", "live_transcoding")
                put("template_id", "")
                put("get_subtitle_info", true)
                put("url_expire_sec", 14400)
            }.toString()
            transcodeTasks(aliCall(s, API + "v2/file/get_video_preview_play_info", body, sign = true))
        }
        return collectStreams(original, if (video) preview else null)
    }

    /* ---------------------------- 分享 ---------------------------- */

    override suspend fun shareList(credentials: String, share: PanShareRef, folderId: String?, cursor: String?): PanPage {
        checkShare(share)
        val body = buildJsonObject {
            put("share_id", share.shareId)
            put("parent_file_id", folderId ?: "root")
            put("limit", PAGE_SIZE)
            put("marker", cursor.orEmpty())
            put("order_by", "name")
            put("order_direction", "ASC")
            put("image_thumbnail_process", "image/resize,w_400/format,jpeg")
            put("image_url_process", "image/resize,w_1920/format,jpeg")
            put("video_thumbnail_process", "video/snapshot,t_1000,f_jpg,ar_auto,w_300")
        }.toString()
        // 分享目录匿名就能列（只带分享令牌）
        val o = aliCall(null, API + "adrive/v3/file/list", body, sign = false, share = share)
        val files = o.arr("items")?.objects.orEmpty().map { toFile(it, driveId = null) }
        return PanPage(files, o.str("next_marker")?.takeIf { it.isNotEmpty() })
    }

    override suspend fun shareStreams(credentials: String, share: PanShareRef, file: PanFile): List<PanStream> {
        checkShare(share)
        val s = requireSession(credentials)
        val original = suspend {
            val body = buildJsonObject {
                put("share_id", share.shareId)
                put("file_id", file.id)
                put("expire_sec", 600)
            }.toString()
            val o = aliCall(s, API + "v2/file/get_share_link_download_url", body, sign = false, share = share)
            (o.str("download_url") ?: o.str("url"))?.takeIf { it.startsWith("http") }
        }
        val preview = suspend {
            val body = buildJsonObject {
                put("share_id", share.shareId)
                put("file_id", file.id)
                put("category", "live_transcoding")
                put("template_id", "")
                put("get_preview_url", true)
                put("get_subtitle_info", true)
            }.toString()
            transcodeTasks(aliCall(s, API + "v2/file/get_share_link_video_preview_play_info", body, sign = false, share = share))
        }
        return collectStreams(original, if (file.isVideo || isVideoName(file.name)) preview else null)
    }

    override suspend fun saveAndPlay(credentials: String, share: PanShareRef, file: PanFile): List<PanStream> {
        checkShare(share)
        val s = requireSession(credentials)
        ensureDrives(s)
        val drive = targetDrive(s)
        val dir = createTempDir(s, drive)
        clearDir(s, drive, dir)
        val body = buildJsonObject {
            putJsonArray("requests") {
                addJsonObject {
                    putJsonObject("body") {
                        put("file_id", file.id)
                        put("share_id", share.shareId)
                        put("auto_rename", true)
                        put("to_parent_file_id", dir)
                        put("to_drive_id", drive)
                    }
                    putJsonObject("headers") { put("Content-Type", "application/json") }
                    put("id", "0")
                    put("method", "POST")
                    put("url", "/file/copy")
                }
            }
            put("resource", "file")
        }.toString()
        val o = aliCall(s, API + "adrive/v2/batch", body, sign = true, share = share)
        val r = o.arr("responses")?.objects?.firstOrNull()
        val newId = r.obj("body").str("file_id")
        if ((r.long("status") ?: 0L) >= 400 || newId.isNullOrEmpty()) {
            val b = r.obj("body")
            throw aliError(r.long("status")?.toInt() ?: 0, b.str("code").orEmpty(), b.str("message") ?: "转存失败")
        }
        return ownStreams(s, drive, newId, true)
    }

    override suspend fun cleanupTemp(credentials: String) {
        val s = requireSession(credentials)
        ensureDrives(s)
        val drive = targetDrive(s)
        val dir = findTempDir(s, drive) ?: return
        clearDir(s, drive, dir)
    }

    /** 转存目标：有资源库放资源库，没有放默认盘。 */
    private fun targetDrive(s: Session): String =
        s.creds.resourceDriveId.ifEmpty { s.creds.defaultDriveId }.ifEmpty { throw PanException(PanException.Reason.Api, "取不到网盘 id") }

    private suspend fun createTempDir(s: Session, drive: String): String {
        val body = buildJsonObject {
            put("drive_id", drive)
            put("parent_file_id", "root")
            put("name", PAN_TEMP_DIR)
            put("check_name_mode", "refuse")
            put("type", "folder")
        }.toString()
        val o = aliCall(s, API + "adrive/v2/file/createWithFolders", body, sign = true)
        return o.str("file_id")?.takeIf { it.isNotEmpty() } ?: throw PanException(PanException.Reason.Api, "建临时目录失败")
    }

    private suspend fun findTempDir(s: Session, drive: String): String? =
        children(s, drive, "root").firstOrNull { it.str("type") == "folder" && it.str("name") == PAN_TEMP_DIR }?.str("file_id")

    /** 删掉临时目录里的全部文件（只删这个目录的子项，绝不碰根目录）。 */
    private suspend fun clearDir(s: Session, drive: String, dir: String) {
        check(dir.isNotEmpty() && dir != "root") { "refusing to clear the drive root" }
        val ids = children(s, drive, dir).mapNotNull { it.str("file_id")?.takeIf { f -> f.isNotEmpty() } }
        for (chunk in ids.chunked(100)) {
            val body = buildJsonObject {
                putJsonArray("requests") {
                    for (id in chunk) addJsonObject {
                        putJsonObject("body") {
                            put("drive_id", drive)
                            put("file_id", id)
                        }
                        putJsonObject("headers") { put("Content-Type", "application/json") }
                        put("id", id)
                        put("method", "POST")
                        put("url", "/file/delete")
                    }
                }
                put("resource", "file")
            }.toString()
            aliCall(s, API + "adrive/v2/batch", body, sign = true)
        }
    }

    private suspend fun children(s: Session, drive: String, parent: String): List<JsonObject> {
        val out = ArrayList<JsonObject>()
        var marker = ""
        repeat(MAX_SCAN_PAGES) {
            val body = buildJsonObject {
                put("drive_id", drive)
                put("parent_file_id", parent)
                put("limit", 100)
                put("marker", marker)
                put("fields", "*")
                put("order_by", "name")
                put("order_direction", "ASC")
            }.toString()
            val o = aliCall(s, API + "adrive/v3/file/list", body, sign = true)
            out.addAll(o.arr("items")?.objects.orEmpty())
            marker = o.str("next_marker").orEmpty()
            if (marker.isEmpty()) return out
        }
        return out
    }

    private fun checkShare(share: PanShareRef) {
        require(share.kind == PanKind.Ali) { "share ${share.kind} given to the Ali drive" }
    }

    private suspend fun shareToken(share: PanShareRef, refresh: Boolean): String {
        val key = "${share.shareId}|${share.passcode.orEmpty()}"
        if (!refresh) {
            lock.withLock { shareTokens[key] }?.takeIf { it.expiresAtMs > now() + 60_000 }?.let { return it.token }
        }
        val body = buildJsonObject {
            put("share_id", share.shareId)
            put("share_pwd", share.passcode.orEmpty())
        }.toString()
        val resp = http.postJson(API + "v2/share_link/get_share_token", body, webHeaders() + ("X-Canary" to CANARY_SHARE))
        val o = parseJsonObject(resp.text)
        val token = o.str("share_token")
        if (resp.status >= 400 || token.isNullOrEmpty()) {
            throw aliError(resp.status, o.str("code").orEmpty(), o.str("message") ?: "打不开分享", share = true)
        }
        val ttl = (o.long("expires_in") ?: 7200L) * 1000
        lock.withLock { shareTokens[key] = ShareToken(token, now() + ttl) }
        return token
    }

    /* ---------------------------- 取流 ---------------------------- */

    /** 原画 + 转码合成一个列表；一路失败不影响另一路，两路都没有才抛（登录失效直接抛）。 */
    private suspend fun collectStreams(
        original: suspend () -> String?,
        preview: (suspend () -> List<Triple<Long, String, String>>)?,
    ): List<PanStream> {
        var failure: PanException? = null
        val url = try {
            original()
        } catch (e: PanException) {
            if (e.reason == PanException.Reason.Auth) throw e
            failure = e
            null
        }
        val tasks = if (preview == null) emptyList() else try {
            preview()
        } catch (e: PanException) {
            if (e.reason == PanException.Reason.Auth) throw e
            if (failure == null) failure = e
            emptyList()
        }
        val headers = streamHeaders()
        val out = orderStreams(url?.let { PanStream(ORIGINAL, it, headers) }, tasks.map { (rank, label, u) -> rank to PanStream(label, u, headers) })
        if (out.isEmpty()) throw failure ?: PanException(PanException.Reason.Api, "没有可播放的地址")
        return out
    }

    private fun transcodeTasks(o: JsonObject): List<Triple<Long, String, String>> =
        o.obj("video_preview_play_info").arr("live_transcoding_task_list")?.objects.orEmpty().mapNotNull { t ->
            val status = t.str("status")
            if (status != null && status != "finished") return@mapNotNull null
            val url = (t.str("url") ?: t.str("preview_url"))?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val template = t.str("template_id").orEmpty()
            val height = t.long("template_height")
            Triple(height ?: TEMPLATE_RANK[template] ?: 0L, resolutionLabel(height ?: TEMPLATE_RANK[template], template.ifEmpty { "转码" }), url)
        }

    private fun streamHeaders(): Map<String, String> = mapOf("Referer" to REFERER, "User-Agent" to USER_AGENT)

    /* ---------------------------- 令牌 / 会话 ---------------------------- */

    private suspend fun session(credentials: String): Session? {
        lock.withLock { sessions[credentials] }?.let { return it }
        val creds = PanCredentials.ali(credentials) ?: return null
        return lock.withLock {
            sessions[credentials] ?: (sessions[creds.refreshToken] ?: Session(credentials, creds)).also {
                sessions[credentials] = it
                sessions[creds.refreshToken] = it
            }
        }
    }

    private suspend fun requireSession(credentials: String): Session =
        session(credentials) ?: throw PanException(PanException.Reason.Auth, "还没登录阿里云盘")

    private suspend fun ensureToken(s: Session) {
        if (s.creds.accessToken.isNotEmpty() && now() < s.creds.expiresAtMs - TOKEN_MARGIN_MS) return
        refreshLock.withLock {
            if (s.creds.accessToken.isNotEmpty() && now() < s.creds.expiresAtMs - TOKEN_MARGIN_MS) return
            refresh(s, notify = true)
        }
    }

    private suspend fun forceRefresh(s: Session, staleToken: String) {
        refreshLock.withLock {
            if (s.creds.accessToken != staleToken) return // 别的请求已经刷新过
            refresh(s, notify = true)
        }
    }

    /** refresh token → access token（调用方持有 [refreshLock]）。 */
    private suspend fun refresh(s: Session, notify: Boolean) {
        val body = buildJsonObject {
            put("refresh_token", s.creds.refreshToken)
            put("grant_type", "refresh_token")
        }.toString()
        val resp = http.postJson(AUTH_URL, body, webHeaders())
        val o = parseJsonObject(resp.text)
        val at = o.str("access_token")
        if (resp.status >= 400 || at.isNullOrEmpty()) {
            val code = o.str("code").orEmpty()
            if (resp.status == 400 || resp.status == 401 || "RefreshToken" in code || "Token" in code) {
                throw PanException(PanException.Reason.Auth, "阿里云盘登录已失效，重新扫码")
            }
            throw aliError(resp.status, code, o.str("message") ?: "刷新登录失败")
        }
        s.creds = s.creds.copy(
            refreshToken = o.str("refresh_token")?.takeIf { it.isNotEmpty() } ?: s.creds.refreshToken,
            accessToken = at,
            expiresAtMs = now() + (o.long("expires_in") ?: 7200L) * 1000,
            userId = o.str("user_id")?.takeIf { it.isNotEmpty() } ?: s.creds.userId,
            nickname = o.str("nick_name")?.takeIf { it.isNotBlank() } ?: s.creds.nickname,
            defaultDriveId = o.str("default_drive_id")?.takeIf { it.isNotEmpty() } ?: s.creds.defaultDriveId,
        )
        if (notify) persist(s)
    }

    /** 凭据变了（refresh token 轮换、令牌续期、盘 id 补全）→ 登记新串，通知界面换存。 */
    private suspend fun persist(s: Session) {
        var change: Pair<String, String>? = null
        lock.withLock {
            val fresh = PanCredentials.encodeAli(s.creds)
            if (fresh != s.persisted) {
                change = s.persisted to fresh
                s.persisted = fresh
                sessions[fresh] = s
                sessions[s.creds.refreshToken] = s
            }
        }
        change?.let { (old, new) -> listener?.onChanged(kind, old, new) }
    }

    private suspend fun ensureDrives(s: Session) {
        if (s.creds.defaultDriveId.isNotEmpty() && s.creds.userId.isNotEmpty()) return
        ensureToken(s)
        userGet(s, notify = true)
    }

    private fun device(s: Session): AliDeviceKey? {
        val uid = s.creds.userId
        if (uid.isEmpty()) return null
        if (s.deviceUserId != uid) {
            s.device = deviceKeyOf(uid)
            s.deviceUserId = uid
        }
        return s.device
    }

    private suspend fun createSession(s: Session) {
        val key = device(s) ?: throw PanException(PanException.Reason.Api, "这个平台暂不支持阿里云盘的设备签名")
        val body = buildJsonObject {
            put("deviceName", "samsung")
            put("modelName", "SM-G9810")
            put("nonce", 0)
            put("pubKey", key.publicKeyHex)
            put("refreshToken", s.creds.refreshToken)
        }.toString()
        val resp = http.postJson(API + "users/v1/users/device/create_session", body, authHeaders(s, sign = true, share = null, shareToken = null))
        val o = parseJsonObject(resp.text)
        if (resp.status >= 400 || o.bool("success") == false || o.bool("result") == false) {
            throw aliError(resp.status, o.str("code").orEmpty(), o.str("message") ?: "建设备会话失败")
        }
    }

    /**
     * 一次带登录的 POST：令牌快过期先刷新；`AccessTokenInvalid` 刷新后重试一次，`DeviceSessionSignatureInvalid` 建设备会话后重试一次，
     * `ShareLinkTokenInvalid` 换分享令牌后重试一次。[s] 为 null = 匿名（只用于分享目录）。
     */
    private suspend fun aliCall(s: Session?, url: String, body: String, sign: Boolean, share: PanShareRef? = null): JsonObject {
        var refreshed = false
        var sessionMade = false
        var shareRenewed = false
        while (true) {
            if (s != null) ensureToken(s)
            val shareTok = share?.let { shareToken(it, refresh = false) }
            val usedToken = s?.creds?.accessToken.orEmpty()
            val headers = if (s != null) {
                authHeaders(s, sign, share, shareTok)
            } else {
                buildMap {
                    putAll(webHeaders())
                    put("X-Canary", CANARY_SHARE)
                    shareTok?.let { put("x-share-token", it) }
                }
            }
            val resp = http.postJson(url, body, headers)
            val o = parseJsonObject(resp.text)
            val code = o.str("code").orEmpty()
            if (resp.status in 200..299 && o != null && code.isEmpty()) return o
            when {
                s != null && !refreshed && (code == "AccessTokenInvalid" || code == "AccessTokenExpired" || (resp.status == 401 && code.isEmpty())) -> {
                    refreshed = true
                    forceRefresh(s, usedToken)
                }
                s != null && sign && !sessionMade && (code == "DeviceSessionSignatureInvalid" || code == "UserDeviceOffline") -> {
                    sessionMade = true
                    createSession(s)
                }
                share != null && !shareRenewed && code == "ShareLinkTokenInvalid" -> {
                    shareRenewed = true
                    shareToken(share, refresh = true)
                }
                o == null && resp.status in 200..299 -> throw PanException(PanException.Reason.Api, "接口返回异常（HTTP ${resp.status}）")
                else -> throw aliError(resp.status, code, o.str("message").orEmpty(), share = share != null)
            }
        }
    }

    private fun authHeaders(s: Session, sign: Boolean, share: PanShareRef?, shareToken: String?): Map<String, String> = buildMap {
        putAll(webHeaders())
        put("Authorization", "Bearer ${s.creds.accessToken}")
        put("x-request-id", randomUuid(random))
        if (share != null) {
            put("X-Canary", CANARY_SHARE)
            shareToken?.let { put("x-share-token", it) }
        } else {
            put("X-Canary", CANARY_APP)
        }
        if (sign) device(s)?.let {
            put("X-Device-Id", it.deviceId)
            put("X-Signature", it.signatureHex)
        }
    }

    private fun webHeaders(): Map<String, String> = mapOf(
        "User-Agent" to USER_AGENT,
        "Referer" to REFERER,
        "Origin" to ORIGIN,
        "Accept" to "application/json, text/plain, */*",
    )

    private fun aliError(status: Int, code: String, message: String, share: Boolean = false): PanException {
        val reason = when {
            "SharePwd" in code || "share_pwd" in code -> PanException.Reason.Passcode
            share && "ShareLink" in code && code != "ShareLinkTokenInvalid" -> PanException.Reason.ShareGone
            code == "AccessTokenInvalid" || code == "AccessTokenExpired" || "RefreshToken" in code || status == 401 -> PanException.Reason.Auth
            code == "TooManyRequests" || status == 429 -> PanException.Reason.RateLimited
            else -> PanException.Reason.Api
        }
        val text = when (reason) {
            PanException.Reason.Auth -> "阿里云盘登录已失效，重新扫码"
            else -> message.ifBlank { code.ifBlank { "接口错误（HTTP $status）" } }
        }
        return PanException(reason, text)
    }

    /* ---------------------------- 解析 ---------------------------- */

    private fun splitId(s: Session, id: String): Pair<String, String> {
        val bar = id.indexOf('|')
        if (bar > 0) return id.substring(0, bar) to id.substring(bar + 1)
        return s.creds.defaultDriveId.ifEmpty { s.creds.resourceDriveId } to id
    }

    private fun toFile(o: JsonObject, driveId: String?): PanFile {
        val fid = o.str("file_id").orEmpty()
        val name = o.str("name").orEmpty()
        val folder = o.str("type") == "folder"
        val video = !folder && (o.str("category") == "video" || isVideoName(name))
        val thumb = o.str("thumbnail")?.takeIf { it.startsWith("http") }
        return PanFile(if (driveId != null) "$driveId|$fid" else fid, name, folder, if (folder) null else o.long("size"), video, thumb)
    }

    companion object {
        const val ORIGINAL = "原画"
        private const val PASSPORT = "https://passport.alipan.com/newlogin/qrcode/"
        private const val AUTH_URL = "https://auth.alipan.com/v2/account/token"
        private const val USER_URL = "https://user.alipan.com/v2/user/get"
        private const val API = "https://api.alipan.com/"
        const val REFERER = "https://www.alipan.com/"
        private const val ORIGIN = "https://www.alipan.com"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        private const val CANARY_APP = "client=Android,app=adrive,version=v4.1.0"
        private const val CANARY_SHARE = "client=web,app=share,version=v2.3.1"

        /** 二维码的有效期没有文档（实测几分钟）；按 3 分钟算，真过期以服务端 EXPIRED 为准。 */
        const val QR_TTL_MS = 3 * 60_000L
        const val PAGE_SIZE = 100
        private const val MAX_SCAN_PAGES = 20
        private const val TOKEN_MARGIN_MS = 5 * 60_000L
        private val TEMPLATE_RANK = mapOf("LD" to 360L, "SD" to 540L, "HD" to 720L, "FHD" to 1080L, "QHD" to 1440L, "UHD" to 2160L)
    }
}
