package com.gugugaga.app.platform

import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec










object SecretEnvelope {
    const val PREFIX_ENCRYPTED = "v1:"
    const val PREFIX_PLAIN = "p0:"
    private const val TAG_BITS = 128
    private val b64 = Base64.getEncoder()

    fun seal(key: SecretKey, name: String, value: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")


        c.init(Cipher.ENCRYPT_MODE, key)
        c.updateAAD(name.toByteArray(Charsets.UTF_8))
        val ct = c.doFinal(value.toByteArray(Charsets.UTF_8))
        return PREFIX_ENCRYPTED + b64.encodeToString(c.iv) + ":" + b64.encodeToString(ct)
    }


    fun open(key: SecretKey, name: String, sealed: String): String? = try {
        require(sealed.startsWith(PREFIX_ENCRYPTED))
        val (ivB64, ctB64) = sealed.removePrefix(PREFIX_ENCRYPTED).split(':', limit = 2)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, Base64.getDecoder().decode(ivB64)))
        c.updateAAD(name.toByteArray(Charsets.UTF_8))
        String(c.doFinal(Base64.getDecoder().decode(ctB64)), Charsets.UTF_8)
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    }

    fun plain(value: String): String = PREFIX_PLAIN + b64.encodeToString(value.toByteArray(Charsets.UTF_8))

    fun openPlain(stored: String): String? = try {
        String(Base64.getDecoder().decode(stored.removePrefix(PREFIX_PLAIN)), Charsets.UTF_8)
    } catch (_: IllegalArgumentException) {
        null
    }

    fun isPlain(stored: String) = stored.startsWith(PREFIX_PLAIN)
}
