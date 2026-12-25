package com.gugugaga.app.update










internal expect fun ed25519Verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean


fun verifyManifest(payload: String, signatureB64: String, publicKeyB64: String): Boolean {
    val key = base64Decode(publicKeyB64) ?: return false
    val sig = base64Decode(signatureB64) ?: return false
    if (key.size != 32 || sig.size != 64) return false
    return try {
        ed25519Verify(key, payload.encodeToByteArray(), sig)
    } catch (_: Exception) {
        false
    }
}





internal fun base64Decode(text: String): ByteArray? {
    val out = ArrayList<Byte>(text.length * 3 / 4 + 3)
    var buffer = 0
    var bits = 0
    var padding = 0
    for (ch in text) {
        if (ch == ' ' || ch == '\n' || ch == '\r' || ch == '\t') continue
        if (ch == '=') {
            padding++
            continue
        }
        if (padding > 0) return null
        val v = when (ch) {
            in 'A'..'Z' -> ch - 'A'
            in 'a'..'z' -> ch - 'a' + 26
            in '0'..'9' -> ch - '0' + 52
            '+' -> 62
            '/' -> 63
            else -> return null
        }
        buffer = (buffer shl 6) or v
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out.add(((buffer ushr bits) and 0xff).toByte())
            buffer = buffer and ((1 shl bits) - 1)
        }
    }
    if (bits > 0 && (buffer and ((1 shl bits) - 1)) != 0) return null
    return out.toByteArray()
}