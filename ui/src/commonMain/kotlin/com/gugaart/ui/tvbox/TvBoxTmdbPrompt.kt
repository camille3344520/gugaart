package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.AppGraph
import kotlinx.coroutines.CancellationException







object TvBoxTmdbPrompt {
    private const val KEY_ASKED = "gugaart.tvbox.tmdbAsked"

    var open: Boolean by mutableStateOf(false)
        private set
    private var checkedThisRun = false


    internal var suppressed = false


    suspend fun maybeShow(g: AppGraph) {
        if (checkedThisRun || suppressed || !com.gugaart.tvbox.TvBoxFeature.enabled) return
        checkedThisRun = true
        if (g.deps.local.get(KEY_ASKED) == "1") return
        val has = try {
            g.secrets.load().tmdbToken.isNotBlank()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            true
        }
        if (!has) open = true
    }


    fun ignore(g: AppGraph) {
        g.deps.local.set(KEY_ASKED, "1")
        open = false
    }


    fun later() {
        open = false
    }


    suspend fun save(g: AppGraph, key: String): Boolean {
        val k = key.trim()
        if (k.isEmpty()) return false
        val ok = try {
            tvboxTmdbClient(k).searchTv("春天")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!ok) return false
        g.secrets.save(tmdbToken = k)
        g.deps.local.set(KEY_ASKED, "1")
        TvBoxIdentities.reset()
        open = false
        TvBoxActionState.showToast("TMDB 好了，搜索和选集会更准")
        return true
    }

    internal fun resetForTest() {
        open = false
        checkedThisRun = false
        suppressed = false
    }
}
