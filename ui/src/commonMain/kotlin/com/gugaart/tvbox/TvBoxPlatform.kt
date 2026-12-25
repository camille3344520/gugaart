package com.gugaart.tvbox

internal expect fun platformDecodeCharset(bytes: ByteArray, charset: String, strict: Boolean = true): String?

internal expect fun aesCbcDecrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray

internal expect fun aesEcbDecrypt(data: ByteArray, key: ByteArray): ByteArray


expect fun tvboxLanIpv4(): String?
