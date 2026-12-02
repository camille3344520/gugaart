package com.gugaart.ui.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.AppGraph
import kotlinx.coroutines.CancellationException

/*
 * 第一次进 TVBox 时提示填 TMDB key（主理人 2026-12-02：「有帮助的话，初次进入的时候提示用户使用 tmdb key 能提供搜索准确度，点击添加，或者忽略」）。
 * TMDB 确认身份之后：选集只排到 TMDB 这一季的集数、弹幕 / 字幕按 TMDB 的剧名找（TvBoxIdentity.kt）。没配 key 照旧能用，只是没这么准。
 * 「添加」：当场填，先拿 key 问一次 TMDB，问得通才存（设置里同一个「TMDB 令牌」）；「忽略」：以后不再提示；返回键 = 这次先不管，下次进来再问。
 * 电视的框在 TvBoxTv.kt（TvBoxTmdbPromptHost），手机的在 TvBoxPhone.kt（PhoneTmdbPromptHost）。
 */
object TvBoxTmdbPrompt {
    private const val KEY_ASKED = "gugaart.tvbox.tmdbAsked"

    var open: Boolean by mutableStateOf(false)
        private set
    private var checkedThisRun = false

    /** 离屏测试里不弹（装假订阅时 TvBoxHub.installForTest 打开）；测这个框的测试自己关掉。 */
    internal var suppressed = false

    /** 进 TVBox 首页时问一次：没配 TMDB、没按过「忽略」/「添加」→ 弹框。一次运行只看一次。 */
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

    /** 「忽略」：以后不再提示。 */
    fun ignore(g: AppGraph) {
        g.deps.local.set(KEY_ASKED, "1")
        open = false
    }

    /** 返回键：这次先不管。 */
    fun later() {
        open = false
    }

    /** 「保存」：先问 TMDB 一次（搜「谷雨」），通了才存；不通 = false。 */
    suspend fun save(g: AppGraph, key: String): Boolean {
        val k = key.trim()
        if (k.isEmpty()) return false
        val ok = try {
            tvboxTmdbClient(k).searchTv("谷雨")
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
