package com.gugaart.tvbox

internal expect fun platformDecodeCharset(bytes: ByteArray, charset: String, strict: Boolean = true): String?

internal expect fun aesCbcDecrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray

internal expect fun aesEcbDecrypt(data: ByteArray, key: ByteArray): ByteArray

/** 这台设备的局域网 IPv4（走默认路由的那块网卡）；拿不到 = null。要在后台线程调（会碰网络栈）。 */
expect fun tvboxLanIpv4(): String?
