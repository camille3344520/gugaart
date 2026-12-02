package com.gugaart.tvbox.spider

import android.content.Context
import com.gugaart.tvbox.SpiderJarSource
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSource
import com.gugaart.tvbox.TvBoxSpiderHost
import com.gugaart.tvbox.spiderClassName
import com.gugaart.tvbox.spiderJar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 安卓的爬虫宿主（壳启动时装进 [com.gugaart.tvbox.TvBoxSpiders.host]）。只在第一次真用到时才绑定 :spider——
 * 开关关着、没进过 jar 站点，就不会有 :spider 进程。
 */
class AndroidSpiderHost(context: Context) : TvBoxSpiderHost {
    private val app = context.applicationContext
    private val _dialogOpen = MutableStateFlow(false)
    override val dialogOpen: StateFlow<Boolean> = _dialogOpen.asStateFlow()

    @Volatile
    private var client: SpiderClient? = null

    private fun client(): SpiderClient = client ?: synchronized(this) {
        client ?: SpiderClient(app).also { c ->
            c.onDialogChanged = { open -> _dialogOpen.value = open }
            client = c
        }
    }

    override fun source(site: TvBoxSite, config: TvBoxConfig): TvBoxSource? {
        if (spiderClassName(site.api) == null) return null
        val jar = site.spiderJar(config) ?: return null
        return SpiderJarSource(site, config, jar, client())
    }

    override fun stop() {
        _dialogOpen.value = false
        client?.stop()
    }
}
