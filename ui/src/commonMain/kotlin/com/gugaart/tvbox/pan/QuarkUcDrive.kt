package com.gugaart.tvbox.pan

import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.encodeURIComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.random.Random

/**
 * 夸克和 UC 是同一套接口（UC 网盘是夸克的兄弟产品）：只有域名、`pr`、扫码的 client_id 和二维码落地页不同。
 *
 * - 扫码：CAS `getTokenForQrcodeLogin` 取令牌 → 二维码里是 App 能识别的落地页 + 令牌 → 轮询 `getServiceTicketByQrcodeToken`
 *   → 拿到 service ticket 换网页登录 Cookie（`account/info?st=…`，`Set-Cookie: __pus …`）。凭据 = 这串 Cookie。
 * - 网盘接口（`/1/clouddrive/…`）带 Cookie；应答会顺手续发短期的 `__puus`，合进内存里的 Cookie。
 * - 分享：`share/sharepage/token`（提取码换 stoken）→ `share/sharepage/detail` 列目录；**只能转存后播**：
 *   `share/sharepage/save` 存进 [PAN_TEMP_DIR] → `task` 等转存完成 → 用自己网盘的 `file/download` / `file/v2/play/project` 取流。
 */
internal class QuarkUcConfig(
    val kind: PanKind,
    /** 网盘接口根，带结尾的 `/`。 */
    val api: String,
    val pr: String,
    val referer: String,
    val origin: String,
    val userAgent: String,
    val casBase: String,
    val casClientId: String,
    /** UC 取扫码令牌用 POST 表单，夸克用 GET。 */
    val casTokenByPost: Boolean,
    /** UC 的 CAS 请求带 `__dt` / `__t`。 */
    val casTimestamps: Boolean,
    private val qrPrefix: String,
    private val qrSuffix: String,
    val accountInfo: String,
    val defaultNickname: String,
) {
    fun qrContent(token: String): String = qrPrefix + encodeURIComponent(token) + qrSuffix

    companion object {
        private const val PC_UA_TAIL = "Chrome/100.0.4896.160 Electron/18.3.5.4-b478491100 Safari/537.36 Channel/pckk_other_ch"

        val Quark = QuarkUcConfig(
            kind = PanKind.Quark,
            api = "https://drive-pc.quark.cn/1/clouddrive/",
            pr = "ucpro",
            referer = "https://pan.quark.cn/",
            origin = "https://pan.quark.cn",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) quark-cloud-drive/2.5.20 $PC_UA_TAIL",
            casBase = "https://uop.quark.cn/cas/ajax/",
            casClientId = "532",
            casTokenByPost = false,
            casTimestamps = false,
            qrPrefix = "https://su.quark.cn/4_eMHBJ?token=",
            qrSuffix = "&client_id=532&ssb=weblogin&uc_param_str=&uc_biz_str=S%3Acustom%7COPT%3ASAREA%400%7COPT%3AIMMERSIVE%401%7COPT%3ABACK_BTN_STYLE%400",
            accountInfo = "https://pan.quark.cn/account/info",
            defaultNickname = "夸克用户",
        )

        val Uc = QuarkUcConfig(
            kind = PanKind.UC,
            api = "https://pc-api.uc.cn/1/clouddrive/",
            pr = "UCBrowser",
            referer = "https://drive.uc.cn/",
            origin = "https://drive.uc.cn",
            userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) uc-cloud-drive/2.5.20 $PC_UA_TAIL",
            casBase = "https://api.open.uc.cn/cas/ajax/",
            casClientId = "381",
            casTokenByPost = true,
            casTimestamps = true,
            qrPrefix = "https://su.uc.cn/1_n0ZCv?uc_param_str=dsdnfrpfbivesscpgimibtbmnijblauputogpintnwktprchmt&token=",
            qrSuffix = "&client_id=381&uc_biz_str=S%3Acustom%7CC%3Atitlebar_fix",
            accountInfo = "https://drive.uc.cn/account/info",
            defaultNickname = "UC 用户",
        )
    }
}

internal class QuarkUcDrive(
    private val cfg: QuarkUcConfig,
    private val http: PanHttp,
    private val listener: PanCredentialListener?,
    private val now: () -> Long = { currentTimeMillis() },
    private val random: Random = Random.Default,
) : PanDrive {
    override val kind: PanKind get() = cfg.kind
    override val shareStreamsWithoutSave: Boolean get() = false

    /** 一个登录态：内存里的 Cookie（会被应答续发的 `__puus` 更新）和界面手上那份凭据。 */
    private class Session(var persisted: String, val jar: LinkedHashMap<String, String>)

    private val lock = Mutex()
    private val sessions = HashMap<String, Session>()
    private val stokens = HashMap<String, String>()

    /* ---------------------------- 扫码 ---------------------------- */

    override suspend fun qrStart(): PanQr {
        val requestId = randomUuid(random)
        val base = cfg.casBase + "getTokenForQrcodeLogin"
        val resp = if (cfg.casTokenByPost) {
            http.postForm(withQuery(base, *casStamp()), casParams(requestId), browserHeaders())
        } else {
            http.get(withQuery(base, *casParams(requestId).toTypedArray()), browserHeaders())
        }
        val o = parseJsonObject(resp.text) ?: throw PanException(PanException.Reason.Api, "取二维码失败（HTTP ${resp.status}）")
        val token = o.obj("data").obj("members").str("token")
        if (o.long("status") != CAS_OK || token.isNullOrEmpty()) {
            throw PanException(PanException.Reason.Api, "取二维码失败：${o.str("message") ?: o.long("status")}")
        }
        val jar = LinkedHashMap<String, String>()
        PanCookies.merge(jar, resp.setCookies)
        return PanQr(kind, cfg.qrContent(token), now() + QR_TTL_MS, mapOf("token" to token, "cookie" to PanCookies.format(jar)))
    }

    override suspend fun qrPoll(qr: PanQr): PanQrState {
        if (qr.kind != kind) return PanQrState.Failed("二维码不属于这个网盘")
        val token = qr.state["token"] ?: return PanQrState.Failed("二维码无效")
        val cookie = qr.state["cookie"].orEmpty()
        val url = withQuery(cfg.casBase + "getServiceTicketByQrcodeToken", *casStamp(), *casParams(randomUuid(random)).toTypedArray(), "token" to token)
        val resp = http.get(url, browserHeaders(cookie))
        val o = parseJsonObject(resp.text) ?: throw PanException(PanException.Reason.Api, "查扫码状态失败（HTTP ${resp.status}）")
        return when (o.long("status")) {
            CAS_OK -> {
                val st = o.obj("data").obj("members").str("service_ticket")
                if (st.isNullOrEmpty()) PanQrState.Failed("登录未完成，重新扫码") else exchangeTicket(st, cookie)
            }
            CAS_WAITING -> if (now() > qr.expiresAtMs) PanQrState.Expired else PanQrState.Waiting
            CAS_TOKEN_GONE -> PanQrState.Expired
            else -> PanQrState.Failed(o.str("message")?.takeIf { it.isNotBlank() } ?: "扫码登录失败（${o.long("status")}）")
        }
    }

    /** service ticket → 网页登录 Cookie（`__pus` 等）+ 昵称。 */
    private suspend fun exchangeTicket(st: String, qrCookie: String): PanQrState {
        val jar = PanCookies.parse(qrCookie)
        val resp = http.get(withQuery(cfg.accountInfo, "st" to st, "lw" to "scan"), browserHeaders(PanCookies.format(jar)))
        PanCookies.merge(jar, resp.setCookies)
        val o = parseJsonObject(resp.text)
        if (o?.bool("success") != true || jar[LOGIN_COOKIE].isNullOrEmpty()) return PanQrState.Failed("登录未完成，重新扫码")
        val nickname = o.obj("data").str("nickname")?.takeIf { it.isNotBlank() } ?: cfg.defaultNickname
        val credentials = PanCredentials.encodeCookie(kind, PanCookies.format(jar))
        lock.withLock { sessions[credentials] = Session(credentials, jar) }
        return PanQrState.Confirmed(PanAccount(kind, nickname, credentials))
    }

    private fun casParams(requestId: String): List<Pair<String, String>> =
        listOf("client_id" to cfg.casClientId, "v" to "1.2", "request_id" to requestId)

    private fun casStamp(): Array<Pair<String, String>> =
        if (cfg.casTimestamps) arrayOf("__dt" to (1000 + random.nextInt(99_000)).toString(), "__t" to now().toString()) else emptyArray()

    /* ---------------------------- 账号 ---------------------------- */

    override suspend fun account(credentials: String): PanAccount? {
        val s = session(credentials) ?: return null
        // 先用网盘接口验登录（没登录是 401 / require login），再取昵称（取不到用默认名）
        try {
            call(s, PanRequest("GET", api("member", "fetch_subscribe" to "false", "_ch" to "home", "fetch_identity" to "false"), apiHeaders(s)))
        } catch (e: PanException) {
            if (e.reason == PanException.Reason.Auth) return null
            throw e
        }
        val info = http.get(withQuery(cfg.accountInfo, "fr" to "pc", "platform" to "pc"), browserHeaders(cookieOf(s)))
        absorb(s, info)
        val nickname = parseJsonObject(info.text)?.obj("data")?.str("nickname")?.takeIf { it.isNotBlank() } ?: cfg.defaultNickname
        val latest = lock.withLock { PanCredentials.encodeCookie(kind, PanCookies.format(s.jar)).also { sessions[it] = s } }
        return PanAccount(kind, nickname, latest)
    }

    /* ---------------------------- 我的网盘 ---------------------------- */

    override suspend fun list(credentials: String, folderId: String?, cursor: String?): PanPage {
        val s = requireSession(credentials)
        val page = cursor?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val o = call(s, PanRequest("GET", sortUrl(folderId?.substringBefore('|') ?: "0", page, PAGE_SIZE), apiHeaders(s)))
        val items = o.obj("data").arr("list")?.objects.orEmpty()
        return PanPage(items.map { toFile(it, shared = false) }, nextPage(page, PAGE_SIZE, items.size, o.obj("metadata").long("_total")))
    }

    override suspend fun streams(credentials: String, file: PanFile): List<PanStream> {
        val s = requireSession(credentials)
        return streamsOf(s, file.id.substringBefore('|'), file.isVideo || isVideoName(file.name))
    }

    private suspend fun streamsOf(s: Session, fid: String, video: Boolean): List<PanStream> {
        var failure: PanException? = null
        val original = try {
            download(s, fid)
        } catch (e: PanException) {
            if (e.reason == PanException.Reason.Auth) throw e
            failure = e
            null
        }
        val transcoded = if (!video) emptyList() else try {
            transcode(s, fid)
        } catch (e: PanException) {
            if (e.reason == PanException.Reason.Auth) throw e
            if (failure == null) failure = e
            emptyList()
        }
        // 两个请求都可能续发 Cookie：头在最后拼
        val headers = streamHeaders(s)
        val out = orderStreams(
            original?.let { PanStream(ORIGINAL, it, headers) },
            transcoded.map { (rank, label, url) -> rank to PanStream(label, url, headers) },
        )
        if (out.isEmpty()) throw failure ?: PanException(PanException.Reason.Api, "没有可播放的地址")
        return out
    }

    private suspend fun download(s: Session, fid: String): String? {
        val body = buildJsonObject { putJsonArray("fids") { add(fid) } }.toString()
        val o = call(s, jsonPost(s, api("file/download"), body))
        return o.arr("data")?.objects?.firstOrNull()?.str("download_url")?.takeIf { it.startsWith("http") }
    }

    /** 转码的几档：(排序用的高度, 标签, 地址)。新接口 `play/project` 不行再试老的 `play`。 */
    private suspend fun transcode(s: Session, fid: String): List<Triple<Long, String, String>> {
        val project = buildJsonObject {
            put("fid", fid)
            put("resolutions", "low,normal,high,super,2k,4k")
            put("supports", "fmp4_av,m3u8,dolby_vision")
        }.toString()
        val o = try {
            call(s, jsonPost(s, api("file/v2/play/project"), project))
        } catch (e: PanException) {
            if (e.reason != PanException.Reason.Api) throw e
            val legacy = buildJsonObject {
                put("fid", fid)
                put("resolutions", "normal,low,high,super,2k,4k")
                put("supports", "fmp4,m3u8")
            }.toString()
            call(s, jsonPost(s, api("file/v2/play"), legacy))
        }
        return o.obj("data").arr("video_list")?.objects.orEmpty().mapNotNull { v ->
            val info = v.obj("video_info")
            val url = info.str("url")?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
            val resolution = v.str("resolution") ?: info.str("resolution") ?: ""
            val height = info.long("height")
            val rank = height ?: RESOLUTION_RANK[resolution] ?: 0L
            Triple(rank, resolutionLabel(height, RESOLUTION_NAME[resolution] ?: resolution.ifEmpty { "转码" }), url)
        }
    }

    /* ---------------------------- 分享 ---------------------------- */

    override suspend fun shareList(credentials: String, share: PanShareRef, folderId: String?, cursor: String?): PanPage {
        checkShare(share)
        val s = if (credentials.isBlank()) null else session(credentials)
        val page = cursor?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val pdir = folderId?.substringBefore('|') ?: "0"
        val o = withStoken(s, share) { stoken ->
            val url = api(
                "share/sharepage/detail",
                "pwd_id" to share.shareId, "stoken" to stoken, "pdir_fid" to pdir, "force" to "0",
                "_page" to page.toString(), "_size" to PAGE_SIZE.toString(),
                "_fetch_banner" to "0", "_fetch_share" to "0", "_fetch_total" to "1", "_sort" to "file_type:asc,file_name:asc",
            )
            call(s, PanRequest("GET", url, apiHeaders(s)))
        }
        val items = o.obj("data").arr("list")?.objects.orEmpty()
        return PanPage(items.map { toFile(it, shared = true) }, nextPage(page, PAGE_SIZE, items.size, o.obj("metadata").long("_total")))
    }

    override suspend fun shareStreams(credentials: String, share: PanShareRef, file: PanFile): List<PanStream> {
        checkShare(share)
        throw PanException(PanException.Reason.NeedsSave, "${driveName}的分享要先转存")
    }

    override suspend fun saveAndPlay(credentials: String, share: PanShareRef, file: PanFile): List<PanStream> {
        checkShare(share)
        val s = requireSession(credentials)
        val fid = file.id.substringBefore('|')
        val fidToken = file.id.substringAfter('|', "")
        if (fid.isEmpty() || fidToken.isEmpty()) throw PanException(PanException.Reason.Api, "分享文件信息不全，请重新打开分享")
        val dir = tempDir(s, create = true)!!
        clearDir(s, dir)
        val taskId = withStoken(s, share) { stoken ->
            val body = buildJsonObject {
                putJsonArray("fid_list") { add(fid) }
                putJsonArray("fid_token_list") { add(fidToken) }
                put("to_pdir_fid", dir)
                put("pwd_id", share.shareId)
                put("stoken", stoken)
                put("pdir_fid", "0")
                put("scene", "link")
            }.toString()
            val o = call(s, jsonPost(s, api("share/sharepage/save", "__dt" to (1000 + random.nextInt(99_000)).toString(), "__t" to now().toString()), body))
            o.obj("data").str("task_id") ?: throw PanException(PanException.Reason.Api, "转存失败：${o.str("message") ?: "没有任务号"}")
        }
        val saved = awaitSave(s, taskId)
        return streamsOf(s, saved, true)
    }

    override suspend fun cleanupTemp(credentials: String) {
        val s = requireSession(credentials)
        val dir = tempDir(s, create = false) ?: return
        clearDir(s, dir)
    }

    /** 等转存任务完成，返回存进来的文件 id。 */
    private suspend fun awaitSave(s: Session, taskId: String): String {
        for (i in 0 until SAVE_POLLS) {
            val o = call(s, PanRequest("GET", api("task", "task_id" to taskId, "retry_index" to i.toString()), apiHeaders(s)))
            val data = o.obj("data")
            val fids = data.obj("save_as").arr("save_as_top_fids")
            val first = (fids?.firstOrNull() as? JsonPrimitive)?.content
            if (!first.isNullOrEmpty()) return first
            if (data.long("status") == TASK_FAILED) throw PanException(PanException.Reason.Api, "转存失败：${data.str("message") ?: o.str("message") ?: "任务失败"}")
            delay(SAVE_POLL_MS)
        }
        throw PanException(PanException.Reason.Api, "转存超时")
    }

    /** 根目录下的 [PAN_TEMP_DIR]；[create] = 没有就建。 */
    private suspend fun tempDir(s: Session, create: Boolean): String? {
        var page = 1
        while (page <= MAX_SCAN_PAGES) {
            val o = call(s, PanRequest("GET", sortUrl("0", page, SCAN_PAGE_SIZE), apiHeaders(s)))
            val items = o.obj("data").arr("list")?.objects.orEmpty()
            items.firstOrNull { isFolder(it) && htmlUnescape(it.str("file_name").orEmpty()) == PAN_TEMP_DIR }
                ?.str("fid")?.takeIf { it.isNotEmpty() }?.let { return it }
            if (nextPage(page, SCAN_PAGE_SIZE, items.size, o.obj("metadata").long("_total")) == null) break
            page++
        }
        if (!create) return null
        val body = buildJsonObject {
            put("pdir_fid", "0")
            put("file_name", PAN_TEMP_DIR)
            put("dir_path", "")
            put("dir_init_lock", false)
        }.toString()
        val o = call(s, jsonPost(s, api("file"), body))
        return o.obj("data").str("fid")?.takeIf { it.isNotEmpty() } ?: throw PanException(PanException.Reason.Api, "建临时目录失败")
    }

    /** 删掉临时目录里的全部文件（只删这个目录的子项，绝不碰根目录）。 */
    private suspend fun clearDir(s: Session, dir: String) {
        check(dir.isNotEmpty() && dir != "0") { "refusing to clear the drive root" }
        val fids = ArrayList<String>()
        var page = 1
        while (page <= MAX_SCAN_PAGES) {
            val o = call(s, PanRequest("GET", sortUrl(dir, page, SCAN_PAGE_SIZE), apiHeaders(s)))
            val items = o.obj("data").arr("list")?.objects.orEmpty()
            items.mapNotNullTo(fids) { it.str("fid")?.takeIf { f -> f.isNotEmpty() } }
            if (nextPage(page, SCAN_PAGE_SIZE, items.size, o.obj("metadata").long("_total")) == null) break
            page++
        }
        if (fids.isEmpty()) return
        val body = buildJsonObject {
            put("action_type", 2)
            putJsonArray("filelist") { fids.forEach { add(it) } }
            putJsonArray("exclude_fids") {}
        }.toString()
        call(s, jsonPost(s, api("file/delete"), body))
    }

    private suspend fun <T> withStoken(s: Session?, share: PanShareRef, block: suspend (String) -> T): T {
        val first = stoken(s, share, refresh = false)
        return try {
            block(first)
        } catch (e: PanException) {
            // stoken 过期（2 小时左右）：换一个再试一次；登录、提取码、分享失效这几种换了也没用
            if (e.reason != PanException.Reason.Api) throw e
            block(stoken(s, share, refresh = true))
        }
    }

    private suspend fun stoken(s: Session?, share: PanShareRef, refresh: Boolean): String {
        val key = "${share.shareId}|${share.passcode.orEmpty()}"
        if (!refresh) lock.withLock { stokens[key] }?.let { return it }
        val body = buildJsonObject {
            put("pwd_id", share.shareId)
            put("passcode", share.passcode.orEmpty())
        }.toString()
        val o = call(s, jsonPost(s, api("share/sharepage/token"), body), share = true)
        val stoken = o.obj("data").str("stoken")?.takeIf { it.isNotEmpty() }
            ?: throw PanException(PanException.Reason.Api, "打不开分享：${o.str("message") ?: "没有 stoken"}")
        lock.withLock { stokens[key] = stoken }
        return stoken
    }

    private val driveName: String get() = if (kind == PanKind.Quark) "夸克网盘" else "UC 网盘"

    private fun checkShare(share: PanShareRef) {
        require(share.kind == kind) { "share ${share.kind} given to the $kind drive" }
    }

    /* ---------------------------- 请求 ---------------------------- */

    private fun api(path: String, vararg extra: Pair<String, String>): String =
        withQuery(cfg.api + path, "pr" to cfg.pr, "fr" to "pc", "uc_param_str" to "", *extra)

    private fun sortUrl(pdir: String, page: Int, size: Int): String = api(
        "file/sort",
        "pdir_fid" to pdir, "_page" to page.toString(), "_size" to size.toString(),
        "_fetch_total" to "1", "_fetch_sub_dirs" to "0", "_sort" to "file_type:asc,file_name:asc",
    )

    private fun browserHeaders(cookie: String = ""): Map<String, String> = buildMap {
        put("User-Agent", cfg.userAgent)
        put("Referer", cfg.referer)
        put("Accept", "application/json, text/plain, */*")
        if (cookie.isNotEmpty()) put("Cookie", cookie)
    }

    private fun apiHeaders(s: Session?): Map<String, String> = buildMap {
        putAll(browserHeaders(s?.let { cookieOf(it) }.orEmpty()))
        put("Origin", cfg.origin)
    }

    private fun streamHeaders(s: Session): Map<String, String> =
        mapOf("User-Agent" to cfg.userAgent, "Referer" to cfg.referer, "Cookie" to cookieOf(s))

    private fun jsonPost(s: Session?, url: String, body: String): PanRequest =
        PanRequest("POST", url, apiHeaders(s) + ("Content-Type" to "application/json;charset=UTF-8"), body.encodeToByteArray())

    private fun cookieOf(s: Session): String = PanCookies.format(s.jar)

    /** 发请求、吸收续发的 Cookie、按 `{status, code, message}` 判错。 */
    private suspend fun call(s: Session?, req: PanRequest, share: Boolean = false): JsonObject {
        val resp = http.execute(req)
        if (s != null) absorb(s, resp)
        val o = parseJsonObject(resp.text)
        if (o == null) {
            if (resp.status == 401 || resp.status == 403) throw PanException(PanException.Reason.Auth, "登录已失效，重新扫码")
            throw PanException(PanException.Reason.Api, "接口返回异常（HTTP ${resp.status}）")
        }
        val status = o.long("status")
        val code = o.long("code")
        if (resp.status >= 400 || (status != null && status >= 400) || (code != null && code != 0L)) {
            throw quarkError(resp.status, status, code, o.str("message").orEmpty(), share)
        }
        return o
    }

    private fun quarkError(http: Int, status: Long?, code: Long?, message: String, share: Boolean): PanException {
        val m = message.lowercase()
        val reason = when {
            http == 401 || status == 401L || code in AUTH_CODES || "login" in m || "登录" in m -> PanException.Reason.Auth
            "提取码" in m || "passcode" in m || "pwd" in m || code in PASSCODE_CODES -> PanException.Reason.Passcode
            share && ("失效" in m || "取消" in m || "过期" in m || "不存在" in m || "删除" in m || "违规" in m || "expire" in m || "not exist" in m || "not found" in m) ->
                PanException.Reason.ShareGone
            http == 429 || status == 429L || "频繁" in m || "too many" in m -> PanException.Reason.RateLimited
            else -> PanException.Reason.Api
        }
        val text = when (reason) {
            PanException.Reason.Auth -> "登录已失效，重新扫码"
            else -> message.ifBlank { "接口错误（${code ?: status ?: http}）" }
        }
        return PanException(reason, text)
    }

    /** 合并应答里的 Cookie；登录 Cookie（`__pus`）换了就告诉界面存新的凭据。 */
    private suspend fun absorb(s: Session, resp: PanResponse) {
        val cookies = resp.setCookies
        if (cookies.isEmpty()) return
        var notify: Pair<String, String>? = null
        lock.withLock {
            val before = s.jar[LOGIN_COOKIE]
            if (!PanCookies.merge(s.jar, cookies)) return@withLock
            val after = s.jar[LOGIN_COOKIE]
            if (after != null && after != before) {
                val fresh = PanCredentials.encodeCookie(kind, PanCookies.format(s.jar))
                notify = s.persisted to fresh
                s.persisted = fresh
                sessions[fresh] = s
            }
        }
        notify?.let { (old, new) -> listener?.onChanged(kind, old, new) }
    }

    private suspend fun session(credentials: String): Session? {
        lock.withLock { sessions[credentials] }?.let { return it }
        val cookie = PanCredentials.cookie(kind, credentials) ?: return null
        return lock.withLock { sessions.getOrPut(credentials) { Session(credentials, PanCookies.parse(cookie)) } }
    }

    private suspend fun requireSession(credentials: String): Session =
        session(credentials) ?: throw PanException(PanException.Reason.Auth, "还没登录$driveName")

    /* ---------------------------- 解析 ---------------------------- */

    private fun isFolder(o: JsonObject): Boolean =
        o.bool("dir") == true || o.bool("file") == false || (o.bool("dir") == null && o.bool("file") == null && o.long("file_type") == 0L)

    private fun toFile(o: JsonObject, shared: Boolean): PanFile {
        val fid = o.str("fid").orEmpty()
        val name = htmlUnescape(o.str("file_name").orEmpty())
        val folder = isFolder(o)
        val video = !folder && (
            o.str("obj_category") == "video" || o.long("category") == 1L ||
                o.str("format_type")?.startsWith("video/") == true || isVideoName(name)
            )
        val thumb = (o.str("thumbnail") ?: o.str("big_thumbnail"))?.takeIf { it.startsWith("http") }
        val id = if (shared) "$fid|${o.str("share_fid_token").orEmpty()}" else fid
        return PanFile(id, name, folder, if (folder) null else o.long("size"), video, thumb)
    }

    private fun nextPage(page: Int, size: Int, got: Int, total: Long?): String? = when {
        total != null -> if (page.toLong() * size < total && got > 0) (page + 1).toString() else null
        got >= size -> (page + 1).toString()
        else -> null
    }

    companion object {
        const val ORIGINAL = "原画"
        private const val LOGIN_COOKIE = "__pus"
        private const val CAS_OK = 2_000_000L
        private const val CAS_WAITING = 50_004_001L
        private const val CAS_TOKEN_GONE = 50_004_002L

        /** 扫码令牌的有效期没有文档；CAS 发的会话 Cookie 是 600 秒，按 5 分钟算（真过期以服务端为准）。 */
        const val QR_TTL_MS = 5 * 60_000L
        const val PAGE_SIZE = 50
        private const val SCAN_PAGE_SIZE = 100
        private const val MAX_SCAN_PAGES = 20
        private const val SAVE_POLLS = 15
        private const val SAVE_POLL_MS = 700L
        private const val TASK_FAILED = 3L
        private val AUTH_CODES = setOf(31001L, 31002L, 31003L)
        private val PASSCODE_CODES = setOf(41007L, 41008L)
        private val RESOLUTION_RANK = mapOf("low" to 360L, "normal" to 540L, "high" to 720L, "super" to 1080L, "2k" to 1440L, "4k" to 2160L)
        private val RESOLUTION_NAME = mapOf("low" to "流畅", "normal" to "标清", "high" to "高清", "super" to "超清", "2k" to "2K", "4k" to "4K")
    }
}
