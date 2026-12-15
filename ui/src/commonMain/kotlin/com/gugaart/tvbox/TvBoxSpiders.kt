package com.gugaart.tvbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugugaga.app.platform.LocalStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/*
 * TVBox 的 jar 爬虫（type 3 + `api: "csp_Xxx"`，docs/tvbox-spider.md）：只有安卓跑得了（dex + ARM 本地库），
 * 而且是别人的远程代码——主理人定的：放在单独的进程里，**默认关**，用户在设置里打开才跑。
 *
 * 这里是三端共用的那道缝：
 *  - [TvBoxSpiderHost]：平台的爬虫宿主。安卓壳装一个（:spider 进程），桌面 / iOS 不装（= null）。
 *  - [TvBoxSpiders]：宿主 + 用户开关（存本机，键 [TvBoxSpiders.KEY_ENABLED]）。
 *  - [runsHere]：这个站点在这台上能不能跑（界面用它代替 [runsOnDesktop]）。
 *  - [TvBoxSources.of] 遇到 [TvBoxSiteKind.SpiderJar] 交给 [TvBoxSpiders.source]。
 */

/** 平台的爬虫宿主。 */
interface TvBoxSpiderHost {
    /** 站点 [site] 的数据源；这个宿主跑不了它（比如订阅里没有 spider 地址）= null。开关由 [TvBoxSpiders] 管，这里不看。 */
    fun source(site: TvBoxSite, config: TvBoxConfig): TvBoxSource?

    /** 开关被关掉：结束爬虫进程、放掉已经载入的 jar。 */
    fun stop() {}

    /** 爬虫现在是不是弹着对话框（网盘扫码等）；默认一直 false。 */
    val dialogOpen: StateFlow<Boolean> get() = NO_DIALOG
}

private val NO_DIALOG = MutableStateFlow(false)

object TvBoxSpiders {
    /** 本机存储的键：`"1"` = 打开；没有 / 别的 = 关（默认关）。 */
    const val KEY_ENABLED = "gugaart.tvbox.spiders.enabled"
    /** 同时在飞的 jar 搜索（12-01 从 4 提到 6：:spider 的线程池放到了 24，超时没收尾的搜索线程也留得下余量给详情 / 播放）。 */
    const val MAX_CONCURRENT_SEARCHES = 6

    /** 全站搜索时限制同时在飞的 jar 爬虫数，避免压垮 :spider。只在传输层（安卓 SpiderClient）用一次，别处不要再套（同一个信号量套两层会互相等死）。 */
    val searchGate = kotlinx.coroutines.sync.Semaphore(MAX_CONCURRENT_SEARCHES)

    private val hostFlow = MutableStateFlow<TvBoxSpiderHost?>(null)

    /** 平台宿主：安卓壳启动时装上；桌面 / iOS 一直是 null。 */
    var host: TvBoxSpiderHost?
        get() = hostFlow.value
        set(value) { hostFlow.value = value }
    /** 爬虫对话框是否在开着（用于播放器暂停报失败并在关框后重试）。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    val dialogOpen: Flow<Boolean> = hostFlow.flatMapLatest { it?.dialogOpen ?: flowOf(false) }

    /** 当前瞬间爬虫对话框是否在开着。 */
    val isDialogOpen: Boolean get() = host?.dialogOpen?.value == true

    private var local: LocalStore? = null

    private var on: Boolean by mutableStateOf(false)

    /** 用户开关（界面可以直接读，Compose 会跟着变）；改用 [setEnabled]。 */
    val enabled: Boolean get() = on

    /** 这台有没有爬虫宿主（没有 = 设置里不显示开关，站点上写「要在安卓上用」）。 */
    val supported: Boolean get() = TvBoxFeature.enabled && host != null

    /** 有宿主而且用户打开了。 */
    val active: Boolean get() = TvBoxFeature.enabled && host != null && enabled

    /** 接上本机存储，读回开关（壳 / 界面都可以调；多次调用只认第一次）。 */
    fun bind(store: LocalStore) {
        if (!TvBoxFeature.enabled) return
        if (local != null) return
        local = store
        on = store.get(KEY_ENABLED) == "1"
    }
    /** 设置里的开关。关掉 = 立刻结束爬虫进程。 */
    fun setEnabled(value: Boolean) {
        on = value
        local?.let { if (value) it.set(KEY_ENABLED, "1") else it.remove(KEY_ENABLED) }
        if (!value) host?.stop()
    }

    /** [TvBoxSources.of] 用：不是 jar 站点、没宿主、没打开 → null。 */
    fun source(site: TvBoxSite, config: TvBoxConfig): TvBoxSource? {
        if (!TvBoxFeature.enabled) return null
        if (site.kind != TvBoxSiteKind.SpiderJar && site.kind != TvBoxSiteKind.MyDrive) return null
        val h = host ?: return null
        if (!enabled) return null
        return h.source(site, config)
    }
}

/** 这个站点在这台上能跑：采集站 / T4 哪都能跑；jar 爬虫要有宿主而且开关打开。 */
fun TvBoxSite.runsHere(): Boolean =
    runsOnDesktop() || (kind == TvBoxSiteKind.SpiderJar && TvBoxSpiders.active)

/** jar 站点用哪个 spider 包：站点自己的 `jar` 优先，没有用订阅的 `spider`。都没有 = null（跑不了）。 */
fun TvBoxSite.spiderJar(config: TvBoxConfig): String? =
    jar?.trim()?.takeIf { it.isNotEmpty() } ?: config.spider?.trim()?.takeIf { it.isNotEmpty() }
