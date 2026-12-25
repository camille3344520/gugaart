package com.gugugaga.app.settings

import com.gugugaga.app.platform.DefaultSecrets
import com.gugugaga.core.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow


data class Secrets(

    val tmdbToken: String = "",

    val danmakuApiUrl: String = "",
) {

    override fun toString(): String = "Secrets(tmdbToken=${if (tmdbToken.isEmpty()) "" else "***"}, danmakuApiUrl=${if (danmakuApiUrl.isEmpty()) "" else "***"})"
}


object SecretKeys {
    const val TMDB_TOKEN = "gugu.tmdbToken"
    const val DANMAKU_API_URL = "gugu.danmakuApiUrl"
}






class SecretsStore(private val secure: KeyValueStore, private val defaults: DefaultSecrets? = null) {
    private val _state = MutableStateFlow<Secrets?>(null)


    val state: StateFlow<Secrets?> = _state.asStateFlow()

    suspend fun load(): Secrets {
        val tmdb = secure.get(SecretKeys.TMDB_TOKEN)
        val dm = secure.get(SecretKeys.DANMAKU_API_URL)
        val s = Secrets(tmdbToken = tmdb ?: defaults?.tmdbToken ?: "", danmakuApiUrl = dm ?: defaults?.danmakuApiUrl ?: "")
        _state.value = s
        return s
    }


    suspend fun save(tmdbToken: String? = null, danmakuApiUrl: String? = null) {
        if (tmdbToken != null) write(SecretKeys.TMDB_TOKEN, tmdbToken.trim())
        if (danmakuApiUrl != null) write(SecretKeys.DANMAKU_API_URL, danmakuApiUrl.trim())
        load()
    }

    private suspend fun write(key: String, value: String) = secure.set(key, value)
}
