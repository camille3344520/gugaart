package com.gugugaga.app.update

import com.gugugaga.app.platform.AppLog
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.Transport
import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put


sealed interface InstallOutcome {

    data object Started : InstallOutcome


    data object NeedsPermission : InstallOutcome


    data class Failed(val message: String) : InstallOutcome
}





interface UpdateHost {

    val assetKey: String


    val rangeSource: RangeSource


    suspend fun createTarget(asset: ReleaseAsset): DownloadTarget?


    fun canInstall(): Boolean


    fun requestInstallPermission(): Boolean


    suspend fun install(asset: ReleaseAsset, target: DownloadTarget): InstallOutcome






    suspend fun discardDownloaded() {}






    fun setInstallListener(listener: ((InstallOutcome) -> Unit)?) {}
}


sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState





    data class Available(val release: ReleaseInfo, val forced: Boolean, val asset: ReleaseAsset, val mobileData: Boolean = false) : UpdateState

    data class Downloading(val release: ReleaseInfo, val forced: Boolean, val done: Long, val total: Long) : UpdateState





    data class Downloaded(val release: ReleaseInfo, val forced: Boolean, val asset: ReleaseAsset) : UpdateState

    data class Installing(val release: ReleaseInfo, val forced: Boolean) : UpdateState

    data object UpToDate : UpdateState

    data class NeedsPermission(val release: ReleaseInfo, val forced: Boolean) : UpdateState






    data class Failed(val message: String, val release: ReleaseInfo? = null, val forced: Boolean = false) : UpdateState
}


data class UpdateStatus(val lastCheckAt: Long? = null, val lastResult: String = "")









class UpdateController(
    private val config: UpdateConfig,
    private val transport: Transport,
    private val host: UpdateHost?,
    private val local: LocalStore,
    private val log: AppLog,
    private val scope: CoroutineScope,




    private val autoDownloadEnabled: () -> Boolean = { true },




    private val meteredNetwork: () -> Boolean = { false },
    private val now: () -> Long = { currentTimeMillis() },
    private val verifier: (payload: String, signatureB64: String, publicKeyB64: String) -> Boolean = ::verifyManifest,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()





    private val _dismissed = MutableStateFlow(0)
    val dismissedVersion: StateFlow<Int> = _dismissed.asStateFlow()





    private val _installProblem = MutableStateFlow<String?>(null)
    val installProblem: StateFlow<String?> = _installProblem.asStateFlow()

    private val checker = UpdateChecker(config, transport, verifier)
    private val downloader: PackageDownloader? = host?.let { PackageDownloader(it.rangeSource) }
    private var autoStarted = false
    private var pending: PendingInstall? = null


    private class PendingResume(val release: ReleaseInfo, val asset: ReleaseAsset, val forced: Boolean)
    private var pendingIncomplete: PendingResume? = null


    val enabled: Boolean get() = config.enabled


    val channelLabel: String get() = channelLabelOf(config)

    private class PendingInstall(val release: ReleaseInfo, val asset: ReleaseAsset, val target: DownloadTarget)

    init {

        host?.setInstallListener { outcome -> scope.launch { onInstallReported(outcome) } }


        restorePendingOffer()
    }









    fun startAutoCheck() {
        if (autoStarted || !config.enabled) return
        autoStarted = true
        scope.launch {
            delay(UPDATE_START_DELAY_MS)
            val due = shouldCheckNow(_status.value.lastCheckAt, now(), manual = false)
            if (due) {
                runCheck(manual = false)
            } else {
                val resume = pendingIncomplete
                val metered = meteredNetwork()
                val auto = autoDownloadEnabled() && !metered
                val h = host
                if (resume != null && auto && h != null && _state.value !is UpdateState.Downloaded && _state.value !is UpdateState.Downloading && _state.value !is UpdateState.Installing) {
                    pendingIncomplete = null
                    autoDownload(resume.release, resume.asset, resume.forced, h)
                }
            }
        }
    }


    fun checkNow() {
        if (!config.enabled) return
        pendingIncomplete = null
        scope.launch { runCheck(manual = true) }
    }

    private suspend fun runCheck(manual: Boolean) {
        if (!config.enabled) return

        when (_state.value) {
            is UpdateState.Checking, is UpdateState.Downloading, is UpdateState.Installing -> return
            else -> Unit
        }
        if (!shouldCheckNow(_status.value.lastCheckAt, now(), manual)) return
        val startedAt = now()

        if (manual) _dismissed.value = 0

        val downloadedBefore = (_state.value as? UpdateState.Downloaded)

        writeStatus(UpdateStatus(startedAt, CHECKING))
        _state.value = UpdateState.Checking
        val installId = installId()
        val result = try {
            checker.check(installId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            UpdateCheck.Failed("检查更新失败")
        }
        val stamp = now()
        when (result) {
            is UpdateCheck.Disabled -> {
                _state.value = UpdateState.Idle
                writeStatus(UpdateStatus(stamp, "未配置更新地址"))
            }
            is UpdateCheck.UpToDate, is UpdateCheck.NotInRollout -> {
                _state.value = UpdateState.UpToDate

                local.remove(PENDING)

                scope.launch { discardDownloadedQuietly() }
                writeStatus(UpdateStatus(stamp, "已是最新（${config.versionName}）"))
                log.warn("检查更新：GET ${config.manifestUrl()} → 已是最新（${config.versionName}）")
            }
            is UpdateCheck.Available -> {
                val asset = result.release.asset(host?.assetKey ?: config.assetKey)

                rememberOffer(result.envelope)
                if (asset == null) {

                    noAssetForThisDevice(result.release, stamp, manual)
                } else if (!manual && _dismissed.value == result.release.versionCode) {

                    _state.value = UpdateState.UpToDate
                    writeStatus(UpdateStatus(stamp, "发现新版本 ${result.release.version}（已选稍后）"))
                } else {
                    pendingIncomplete = null
                    val metered = meteredNetwork()

                    val autoHost = host?.takeIf { autoDownloadEnabled() && !metered }

                    val already = downloadedBefore?.takeIf { it.release.versionCode == result.release.versionCode }
                    if (already != null) {

                        val next = already.copy(forced = result.forced)
                        _state.value = next
                        writeStatus(UpdateStatus(stamp, "新版本 ${result.release.version} 已下载，等待安装"))
                    } else {
                        _state.value = UpdateState.Available(
                            result.release, result.forced, asset,
                            mobileData = metered && autoDownloadEnabled(),
                        )
                        writeStatus(UpdateStatus(stamp, "发现新版本 ${result.release.version}"))
                        log.warn("检查更新：GET ${config.manifestUrl()} → 发现新版本 ${result.release.version}（当前 ${config.versionName}${if (result.forced) "，强制更新" else ""}）")
                        if (autoHost != null) autoDownload(result.release, asset, result.forced, autoHost)
                    }
                }
            }
            is UpdateCheck.NoAssetForThisDevice -> noAssetForThisDevice(result.release, stamp, manual)
            is UpdateCheck.Failed -> {
                _state.value = UpdateState.Failed(result.message)
                writeStatus(UpdateStatus(stamp, result.message))
                log.warn("检查更新：GET ${config.manifestUrl()} → ${result.message}")
            }
        }
    }






    private fun noAssetForThisDevice(release: ReleaseInfo, stamp: Long, manual: Boolean) {
        val key = host?.assetKey ?: config.assetKey
        _state.value = UpdateState.UpToDate
        local.remove(PENDING)
        writeStatus(UpdateStatus(stamp, "已是最新（清单里没有本设备的安装包）"))
        log.warn("检查更新：清单 ${release.version} 没有本设备的安装包（$key），当作没有更新")
    }


    fun downloadAndInstall() {

        val (release, forced) = when (val st = _state.value) {
            is UpdateState.Available -> st.release to st.forced
            is UpdateState.Failed -> (st.release ?: return) to st.forced

            is UpdateState.Downloaded -> {
                installDownloaded()
                return
            }
            else -> return
        }
        val host = host ?: run {
            _state.value = UpdateState.Failed("这个平台不能自动安装更新", release, forced)
            return
        }
        val asset = release.asset(host.assetKey) ?: run {

            noAssetForThisDevice(release, now(), manual = true)
            return
        }
        if (!host.canInstall()) {

            _state.value = UpdateState.NeedsPermission(release, forced)
            pending = null
            return
        }
        scope.launch { downloadAndInstall(release, asset, forced, host) }
    }






    fun installDownloaded() {
        val st = _state.value as? UpdateState.Downloaded ?: return
        val host = host ?: return
        val p = pending?.takeIf { it.release.versionCode == st.release.versionCode }
        if (p == null) {
            _state.value = UpdateState.Available(st.release, st.forced, st.asset)
            log.warn("更新：已下载的安装包不见了，回到更新提示")
            return
        }

        _state.value = UpdateState.Installing(st.release, st.forced)
        scope.launch {

            if (!verifyTargetBeforeInstall(st.release, st.asset, p.target, st.forced)) return@launch
            if (!host.canInstall()) {

                _state.value = UpdateState.NeedsPermission(st.release, st.forced)
                return@launch
            }
            handOver(host, p.release, p.asset, p.target, st.forced)
        }
    }






    private suspend fun verifyTargetBeforeInstall(
        release: ReleaseInfo,
        asset: ReleaseAsset,
        target: DownloadTarget,
        forced: Boolean,
    ): Boolean {
        val len = try { target.length() } catch (_: Exception) { -1L }
        val ok = len == asset.size && hashDownloadTarget(target).equals(asset.sha256, ignoreCase = true)
        if (!ok) {
            try { target.truncate(0) } catch (_: Exception) {}
            pending = null
            log.warn("更新：安装前校验失败（文件已损坏或被修改），已删除，回到更新提示")
            writeStatus(_status.value.copy(lastResult = "安装包校验失败，已删除"))
            val metered = meteredNetwork()
            val autoHost = host?.takeIf { autoDownloadEnabled() && !metered }
            _state.value = UpdateState.Available(
                release, forced, asset,
                mobileData = metered && autoDownloadEnabled(),
            )
            if (autoHost != null) autoDownload(release, asset, forced, autoHost)
            return false
        }
        return true
    }

    private suspend fun downloadAndInstall(release: ReleaseInfo, asset: ReleaseAsset, forced: Boolean, host: UpdateHost) {
        val target = try {
            host.createTarget(asset)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (target == null) {
            _state.value = UpdateState.Failed("没有可写入的临时目录", release, forced)
            return
        }
        pending = PendingInstall(release, asset, target)
        _state.value = UpdateState.Downloading(release, forced, target.length().coerceAtLeast(0), asset.size)
        val outcome = downloader!!.download(config.assetUrl(asset), asset, target) { done, total ->
            _state.value = UpdateState.Downloading(release, forced, done, total)
        }
        when (outcome) {
            is DownloadOutcome.Ok -> {
                _state.value = UpdateState.Installing(release, forced)
                handOver(host, release, asset, target, forced)
            }
            is DownloadOutcome.Failed -> {

                _state.value = UpdateState.Failed(outcome.message, release, forced)
                writeStatus(UpdateStatus(now(), outcome.message))
                log.warn("更新：${outcome.message}" + (outcome.detail?.let { "（$it）" } ?: ""))
                pending = null
            }
        }
    }






    private suspend fun autoDownload(release: ReleaseInfo, asset: ReleaseAsset, forced: Boolean, host: UpdateHost) {
        val target = try {
            host.createTarget(asset)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (target == null) {
            log.warn("更新：没有可写入的临时目录，新版本 ${release.version} 等用户点更新")
            return
        }
        pending = PendingInstall(release, asset, target)
        val from = target.length().coerceAtLeast(0)
        _state.value = UpdateState.Downloading(release, forced, from, asset.size)
        log.warn("更新：自动下载新版本 ${release.version}（网络不计流量${if (from > 0) "，从 $from 字节续传" else ""}）")
        val outcome = try {
            downloader!!.download(config.assetUrl(asset), asset, target) { done, total ->
                _state.value = UpdateState.Downloading(release, forced, done, total)
            }
        } catch (e: CancellationException) {
            throw e
        }
        when (outcome) {

            is DownloadOutcome.Ok -> {
                _state.value = UpdateState.Downloaded(release, forced, asset)
                writeStatus(UpdateStatus(now(), "新版本 ${release.version} 已下载，等待安装"))
                log.warn("更新：新版本 ${release.version} 已自动下载并校验通过（${asset.size / 1024} KiB）")
            }
            is DownloadOutcome.Failed -> {
                pending = null
                _state.value = UpdateState.Available(release, forced, asset)
                writeStatus(UpdateStatus(now(), "自动下载失败：${outcome.message}"))
                log.warn("更新：自动下载 ${release.version} 失败：${outcome.message}" + (outcome.detail?.let { "（$it）" } ?: ""))
            }
        }
    }

    private suspend fun handOver(host: UpdateHost, release: ReleaseInfo, asset: ReleaseAsset, target: DownloadTarget, forced: Boolean = false) {
        if (!host.canInstall()) {
            _state.value = UpdateState.NeedsPermission(release, forced)
            return
        }
        when (val r = host.install(asset, target)) {
            is InstallOutcome.Started -> {

                pending = null
                writeStatus(UpdateStatus(now(), "开始安装 ${release.version}"))
                log.warn("更新：开始安装 ${release.version}")
            }
            is InstallOutcome.NeedsPermission -> _state.value = UpdateState.NeedsPermission(release, forced)
            is InstallOutcome.Failed -> {
                _state.value = UpdateState.Failed(r.message, release, forced)
                writeStatus(UpdateStatus(now(), r.message))
                log.error("更新：安装失败：${r.message}")
                pending = null
            }
        }
    }


    private suspend fun onInstallReported(outcome: InstallOutcome) {
        val st = _state.value
        if (st !is UpdateState.Installing) return
        when (outcome) {
            is InstallOutcome.Started -> Unit
            is InstallOutcome.NeedsPermission -> _state.value = UpdateState.NeedsPermission(st.release, st.forced)
            is InstallOutcome.Failed -> {
                _state.value = UpdateState.Failed(outcome.message, st.release, st.forced)
                writeStatus(UpdateStatus(now(), outcome.message))
                log.error("更新：安装失败：${outcome.message}")
            }
        }
    }


    fun requestInstallPermission(): Boolean = host?.requestInstallPermission() ?: false





    fun reportInstallProblem(text: String) {
        _installProblem.value = text
        log.warn("更新：$text")
    }


    fun onAppResumed() {
        val st = _state.value
        if (st !is UpdateState.NeedsPermission) return
        val host = host ?: return
        if (!host.canInstall()) return
        val p = pending
        if (p != null && p.release.versionCode == st.release.versionCode) {

            _state.value = UpdateState.Installing(st.release, st.forced)
            scope.launch {

                if (!verifyTargetBeforeInstall(st.release, p.asset, p.target, st.forced)) return@launch
                handOver(host, p.release, p.asset, p.target, st.forced)
            }
        } else {

            val asset = st.release.asset(host.assetKey) ?: return
            _state.value = UpdateState.Available(st.release, st.forced, asset)
            scope.launch { downloadAndInstall(st.release, asset, st.forced, host) }
        }
    }







    fun dismiss() {
        val st = _state.value
        when (st) {
            is UpdateState.Available -> {
                if (st.forced) return
                _dismissed.value = st.release.versionCode
                _state.value = UpdateState.Idle
            }
            is UpdateState.Downloading -> {
                if (st.forced) return
                _dismissed.value = st.release.versionCode
                log.warn("更新：已收起下载提示，${st.release.version} 继续在后台下载")
            }
            is UpdateState.Downloaded -> {
                if (st.forced) return
                _dismissed.value = st.release.versionCode
            }
            is UpdateState.Failed -> if (st.release == null || !st.forced) {
                st.release?.let { _dismissed.value = it.versionCode }
                _state.value = UpdateState.Idle
            }
            is UpdateState.UpToDate -> _state.value = UpdateState.Idle
            else -> Unit
        }
    }


    val offersUpdate: Boolean
        get() = _state.value.let {
            it is UpdateState.Available || it is UpdateState.Downloading || it is UpdateState.Downloaded ||
                it is UpdateState.Installing || it is UpdateState.NeedsPermission ||
                (it is UpdateState.Failed && it.release != null)
        }







    private fun rememberOffer(envelope: SignedManifest) {
        local.set(PENDING, buildJsonObject { put("payload", envelope.payload); put("signature", envelope.signatureB64) }.toString())
    }










    private fun restorePendingOffer() {
        if (!config.enabled) return
        val raw = local.get(PENDING) ?: return
        val signed = parseSignedManifest(raw)
        if (signed == null || !verifier(signed.payload, signed.signatureB64, config.publicKeyB64)) {
            local.remove(PENDING)
            log.warn("更新：保存的更新清单校验失败，已丢弃")
            return
        }
        val release = parseReleaseInfo(signed.payload) ?: run {
            local.remove(PENDING)
            return
        }
        if (release.versionCode <= config.versionCode) {

            local.remove(PENDING)
            scope.launch { discardDownloadedQuietly() }
            return
        }
        if (decideUpdate(config, release, installId()) is UpdateDecision.NotForThisChannel) {
            local.remove(PENDING)
            return
        }
        val asset = release.asset(host?.assetKey ?: config.assetKey) ?: return
        val h = host ?: return
        val forced = release.minVersionCode > config.versionCode
        if (forced) {
            _state.value = UpdateState.Available(release, true, asset)
            writeStatus(_status.value.copy(lastResult = "发现新版本 ${release.version}（强制更新）"))
            log.warn("更新：恢复未完成的强制更新 ${release.version}")
        }

        pendingIncomplete = PendingResume(release, asset, forced)
        scope.launch { restoreDownloadedPackage(release, asset, h) }
    }






    private suspend fun restoreDownloadedPackage(release: ReleaseInfo, asset: ReleaseAsset, host: UpdateHost) {
        val target = try {

            host.createTarget(asset)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return
        val have = target.length()
        if (have > asset.size) {
            target.truncate(0)
            return
        }
        if (have == asset.size) {
            if (hashDownloadTarget(target).equals(asset.sha256, ignoreCase = true)) {
                val cur = _state.value
                val ours = cur is UpdateState.Idle || (cur is UpdateState.Available && cur.release.versionCode == release.versionCode)
                if (!ours) return
                pendingIncomplete = null
                pending = PendingInstall(release, asset, target)
                _state.value = UpdateState.Downloaded(release, release.minVersionCode > config.versionCode, asset)
                writeStatus(_status.value.copy(lastResult = "新版本 ${release.version} 已下载，等待安装"))
                log.warn("更新：上次下载的 ${release.version} 还在，可以直接安装")
                return
            } else {

                target.truncate(0)
                log.warn("更新：上次下载的 ${release.version} 校验失败，已删除，稍后重新下载")
                return
            }
        }

    }


    private suspend fun discardDownloadedQuietly() {
        try {
            host?.discardDownloaded()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }

    private fun readStatus(): UpdateStatus {
        val raw = local.get(KEY) ?: return UpdateStatus()
        val o = try {
            Json.parseToJsonElement(raw) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return UpdateStatus()
        val at = (o["lastCheckAt"] as? JsonPrimitive)?.content?.toLongOrNull()
        val text = (o["lastResult"] as? JsonPrimitive)?.content.orEmpty()


        return UpdateStatus(at, if (text == CHECKING) UNFINISHED_CHECK else text)
    }

    private fun writeStatus(s: UpdateStatus) {
        _status.value = s
        local.set(KEY, buildJsonObject { put("lastCheckAt", s.lastCheckAt ?: 0L); put("lastResult", s.lastResult) }.toString())
    }


    private fun installId(): String {
        val existing = local.get(INSTALL_ID)?.takeIf { it.length >= 16 }
        if (existing != null) return existing
        val fresh = (0 until 4).joinToString("") { kotlin.random.Random.nextInt().toUInt().toString(16).padStart(8, '0') }
        local.set(INSTALL_ID, fresh)
        return fresh
    }

    companion object {
        const val KEY = "gugu.update.v1"
        internal const val CHECKING = "检查中…"
        internal const val UNFINISHED_CHECK = "上次检查没有完成"
        const val INSTALL_ID = "gugu.installId.v1"

        const val PENDING = "gugu.update.pending.v1"
    }
}








fun channelLabelOf(config: UpdateConfig): String = when {
    config.testChannel -> "测试版（不检查更新）"
    config.enabled -> "正式版（${config.channel}）"
    else -> "正式版（未配置更新地址）"
}