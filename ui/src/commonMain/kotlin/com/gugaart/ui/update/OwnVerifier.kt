package com.gugaart.ui.update

import com.gugugaga.app.AppGraph
import com.gugugaga.app.settings.updateAutoDownload
import com.gugugaga.app.update.UPDATE_START_DELAY_MS
import com.gugugaga.app.update.UpdateController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch





val AppGraph.updater: UpdateController get() = OwnVerifier.controllerFor(this) ?: update








object OwnVerifier {
    private var graph: AppGraph? = null
    private var controller: UpdateController? = null


    fun controllerFor(g: AppGraph): UpdateController? = controller?.takeIf { graph === g }


    fun install(g: AppGraph, verifier: (payload: String, signatureB64: String, publicKeyB64: String) -> Boolean = Ed25519::verifyManifest): UpdateController {
        controllerFor(g)?.let { return it }
        val deps = g.deps
        val c = UpdateController(
            config = deps.updateConfig,
            transport = deps.updateTransport ?: deps.transport ?: com.gugugaga.core.KtorTransport(com.gugugaga.core.platformHttpClient()),
            host = deps.updateHost,
            local = deps.local,
            log = g.log,
            scope = g.scope,
            autoDownloadEnabled = { g.settings.value.updateAutoDownload },
            meteredNetwork = { deps.meteredNetwork?.invoke() == true },
            verifier = verifier,
        )
        graph = g
        controller = c


        if (deps.updateConfig.enabled && staleFailure(c.status.value.lastResult)) {
            g.scope.launch {
                delay(UPDATE_START_DELAY_MS)

                if (staleFailure(c.status.value.lastResult)) c.checkNow()
            }
        }
        return c
    }


    const val SIGNATURE_FAILED = "更新清单签名校验失败，已忽略"


    fun staleFailure(lastResult: String): Boolean = lastResult == SIGNATURE_FAILED
}
