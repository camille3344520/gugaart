package com.gugugaga.app.update

import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout


const val UPDATE_START_DELAY_MS = 10_000L


const val UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L


const val UPDATE_REQUEST_TIMEOUT_MS = 8_000L





fun shouldCheckNow(lastCheckAt: Long?, now: Long, manual: Boolean): Boolean {
    if (manual) return true
    if (lastCheckAt == null || lastCheckAt <= 0L) return true
    val since = now - lastCheckAt
    return since < 0L || since >= UPDATE_CHECK_INTERVAL_MS
}


sealed interface UpdateCheck {

    data object Disabled : UpdateCheck
    data object UpToDate : UpdateCheck
    data object NotInRollout : UpdateCheck





    data class NoAssetForThisDevice(val release: ReleaseInfo) : UpdateCheck


    data class Available(val release: ReleaseInfo, val forced: Boolean, val envelope: SignedManifest) : UpdateCheck
    data class Failed(val message: String) : UpdateCheck
}






class UpdateChecker(
    private val config: UpdateConfig,
    private val transport: Transport,

    private val verify: (payload: String, signatureB64: String, publicKeyB64: String) -> Boolean = ::verifyManifest,
    private val timeoutMs: Long = UPDATE_REQUEST_TIMEOUT_MS,
) {
    suspend fun check(installId: String): UpdateCheck {
        if (!config.enabled) return UpdateCheck.Disabled
        val url = config.manifestUrl()
        val res = try {
            withTimeout(timeoutMs) { transport.execute(TransportRequest(url, "GET", mapOf("Accept" to "application/json"), null, timeoutMs)) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

            return UpdateCheck.Failed("连不上更新服务器")
        }
        if (res.status != 200) return UpdateCheck.Failed("更新服务器返回 HTTP ${res.status}")
        val signed = parseSignedManifest(res.text) ?: return UpdateCheck.Failed("更新清单格式不对")

        if (!verify(signed.payload, signed.signatureB64, config.publicKeyB64)) return UpdateCheck.Failed("更新清单签名校验失败，已忽略")
        val release = parseReleaseInfo(signed.payload) ?: return UpdateCheck.Failed("更新清单内容不完整")
        return when (val d = decideUpdate(config, release, installId)) {
            is UpdateDecision.UpToDate -> UpdateCheck.UpToDate
            is UpdateDecision.NotInRollout -> UpdateCheck.NotInRollout
            is UpdateDecision.NotForThisChannel -> UpdateCheck.Failed("更新清单属于别的渠道，已忽略")
            is UpdateDecision.Offer -> if (d.asset == null) {

                UpdateCheck.NoAssetForThisDevice(d.release)
            } else {
                UpdateCheck.Available(d.release, d.forced, signed)
            }
        }
    }
}