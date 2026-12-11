package com.gugaart.ios

import com.gugaart.ui.lock.BiometricHost
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.LocalAuthentication.LABiometryTypeFaceID
import platform.LocalAuthentication.LAContext
import platform.LocalAuthentication.LAPolicyDeviceOwnerAuthenticationWithBiometrics
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

/** 应用锁的面容 / 触控 ID（2.2）：LocalAuthentication。Info.plist 里有 NSFaceIDUsageDescription。 */
@OptIn(ExperimentalForeignApi::class)
internal fun iosBiometricHost(): BiometricHost {
    val label = runCatching {
        val ctx = LAContext()
        ctx.canEvaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics, null)
        if (ctx.biometryType == LABiometryTypeFaceID) "面容 ID" else "触控 ID"
    }.getOrDefault("面容 ID")
    return BiometricHost(
        label = label,
        available = { runCatching { LAContext().canEvaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics, null) }.getOrDefault(false) },
        authenticate = { reason ->
            suspendCancellableCoroutine { cont ->
                val ctx = LAContext()
                ctx.localizedFallbackTitle = "用密码"
                ctx.evaluatePolicy(LAPolicyDeviceOwnerAuthenticationWithBiometrics, reason) { ok, _ ->
                    dispatch_async(dispatch_get_main_queue()) { if (cont.isActive) cont.resume(ok) }
                }
                cont.invokeOnCancellation { runCatching { ctx.invalidate() } }
            }
        },
    )
}
