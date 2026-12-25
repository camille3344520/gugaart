package com.gugaart.ui.danmaku

import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.KeyValueStore
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.platformHttpClient
import java.security.SecureRandom


private const val RELAY_PORT_KEY = "gugaart.danmaku.relayPort"
private const val RELAY_TOKEN_KEY = "gugaart.danmaku.relayToken"





fun withDanmakuRelay(real: KeyValueStore, local: LocalStore, debugDefault: String?): KeyValueStore {
    DanmakuServers.install(real, debugDefault)
    val token = local.get(RELAY_TOKEN_KEY)?.takeIf { it.length >= 16 } ?: randomToken().also { local.set(RELAY_TOKEN_KEY, it) }
    val port = local.get(RELAY_PORT_KEY)?.toIntOrNull()?.takeIf { it in 1024..65535 }
    DanmakuRelay.install(
        LoopbackRelayHost(port, token) { p -> if (p != port) local.set(RELAY_PORT_KEY, p.toString()) },
        KtorTransport(platformHttpClient()),
    )
    return RelaySecureStore(real)
}

private fun randomToken(): String {
    val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
    return bytes.joinToString("") { "%02x".format(it) }
}
