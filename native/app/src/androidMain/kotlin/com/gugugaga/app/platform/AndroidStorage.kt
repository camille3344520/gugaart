package com.gugugaga.app.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.gugugaga.core.KeyValueStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private const val TAG = "GuguStore"


class PrefsLocalStore(context: Context, name: String = "gugu_local") : LocalStore {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun set(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun remove(key: String) = prefs.edit().remove(key).apply()
}








class AndroidKeystoreStore(context: Context, name: String = "gugu_secure") : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val lock = Mutex()

    @Volatile private var key: SecretKey? = null

    @Volatile private var keystoreBroken = false


    val mode: String get() = if (keystoreBroken) "plain-fallback" else "Android Keystore"

    override suspend fun get(key: String): String? = lock.withLock {
        val raw = prefs.getString("k:$key", null) ?: return@withLock null
        when {
            SecretEnvelope.isPlain(raw) -> SecretEnvelope.openPlain(raw)
            raw.startsWith(SecretEnvelope.PREFIX_ENCRYPTED) -> {
                val k = secretKey()
                (if (k != null) SecretEnvelope.open(k, key, raw) else null).also {

                    if (it == null) prefs.edit().remove("k:$key").apply()
                }
            }
            else -> null
        }
    }

    override suspend fun set(key: String, value: String) {
        lock.withLock {
            val k = secretKey()
            val stored = if (k != null) {
                try {
                    SecretEnvelope.seal(k, key, value)
                } catch (t: Throwable) {
                    Log.w(TAG, "encrypt failed, falling back to plain storage: ${t.javaClass.simpleName}")
                    keystoreBroken = true
                    SecretEnvelope.plain(value)
                }
            } else SecretEnvelope.plain(value)
            prefs.edit().putString("k:$key", stored).apply()
        }
    }

    override suspend fun remove(key: String) {
        lock.withLock { prefs.edit().remove("k:$key").apply() }
    }

    private fun secretKey(): SecretKey? {
        key?.let { return it }
        if (keystoreBroken) return null
        return try {
            loadOrCreateKey().also { key = it }
        } catch (t: Throwable) {
            Log.w(TAG, "Android Keystore unavailable, falling back to plain storage: ${t.javaClass.simpleName}")
            keystoreBroken = true
            null
        }
    }

    private fun loadOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private companion object {
        const val KEY_ALIAS = "gugu_native_storage_key_v1"
    }
}
