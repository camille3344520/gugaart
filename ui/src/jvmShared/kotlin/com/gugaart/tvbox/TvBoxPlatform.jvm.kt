package com.gugaart.tvbox

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

internal actual fun platformDecodeCharset(bytes: ByteArray, charset: String, strict: Boolean): String? = try {
    val action = if (strict) CodingErrorAction.REPORT else CodingErrorAction.REPLACE
    Charset.forName(charset).newDecoder()
        .onMalformedInput(action)
        .onUnmappableCharacter(action)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
} catch (_: CharacterCodingException) {
    null
} catch (_: Exception) {
    null
}

internal actual fun aesCbcDecrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
    return cipher.doFinal(data)
}

internal actual fun aesEcbDecrypt(data: ByteArray, key: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
    return cipher.doFinal(data)
}


actual fun tvboxLanIpv4(): String? {
    runCatching {
        java.net.DatagramSocket().use { s ->
            s.connect(java.net.InetAddress.getByName("223.5.5.5"), 53)
            (s.localAddress as? java.net.Inet4Address)?.takeIf { !it.isAnyLocalAddress && !it.isLoopbackAddress }?.hostAddress
        }
    }.getOrNull()?.let { return it }
    val skip = listOf("p2p", "ap", "swlan", "rndis", "tun", "dummy")
    return runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList()
            .filter { i -> i.isUp && !i.isLoopback && skip.none { i.name.startsWith(it) } }
            .sortedBy { i -> if (i.name.startsWith("wlan") || i.name.startsWith("eth")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is java.net.Inet4Address && it.isSiteLocalAddress }
            ?.hostAddress
    }.getOrNull()
}
