package com.gugaart.ui.tvbox

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxPanCenter
import com.gugaart.tvbox.tvboxLanIpv4
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/*
 * 爬虫那边的网盘扫码（TvBoxPanCenter 的接口）：播放器里「这条线路要 xx 网盘登录」那一页用（电视 TvPlayerScreen、手机 GugaPlayerScreen 画）。
 * 扫码的几家（夸克 / UC / 百度 / 115）：取码 → 每 1.5 秒问一次 → 登好了说一句、刷新当前页面、叫 onSignedIn（播放器重试）。
 * 不是扫码的几家（天翼 / 移动 / 123 / 迅雷 / 光鸭）、或者二维码没取到：给配置中心网页的二维码，手机扫开去登，回来按「好了」。
 */

@Stable
class SpiderPanLoginState(val pan: SpiderPan) {
    /** 要画的二维码：文字（画成码）或 `data:image/…;base64,…`。null = 还在取。 */
    var qr: String? by mutableStateOf(null)
        internal set
    /** 状态那一句。 */
    var line: String by mutableStateOf("正在取二维码")
        internal set
    /** 二维码是配置中心的网页（要手机打开去登），不是网盘本身的码。 */
    var viaPage: Boolean by mutableStateOf(false)
        internal set
    var signedIn: Boolean by mutableStateOf(false)
        internal set
    var canRetry: Boolean by mutableStateOf(false)
        internal set
    internal var round by mutableIntStateOf(0)

    fun retry() {
        canRetry = false
        round++
    }
}

class SpiderPanLoginHandle(val state: SpiderPanLoginState, val recheck: () -> Unit)

@Composable
fun rememberSpiderPanLogin(pan: SpiderPan, onSignedIn: () -> Unit): SpiderPanLoginHandle {
    val st = remember(pan) { SpiderPanLoginState(pan) }
    val done = rememberUpdatedState(onSignedIn)
    val scope = rememberCoroutineScope()
    fun success() {
        st.signedIn = true
        st.line = "${pan.label}登好了"
        TvBoxActionState.showToast("${pan.label}登好了")
        TvBoxHub.bumpContent()
        done.value()
    }
    suspend fun usePage(why: String) {
        val lan = withContext(Dispatchers.Default) { runCatching { tvboxLanIpv4() }.getOrNull() }
        val url = TvBoxPanCenter.pageUrl(lan)
        st.viaPage = true
        st.qr = url
        st.line = if (url == null) "$why，连不上这台电视的局域网地址" else "$why。用手机扫码打开配置中心，登好${pan.label}后按「好了」"
    }
    LaunchedEffect(pan, st.round) {
        st.qr = null
        st.viaPage = false
        st.line = "正在取二维码"
        val http = TvBoxHub.http
        if (!pan.scans) {
            usePage("${pan.label}要用账号或短信登录")
            return@LaunchedEffect
        }
        val task = try {
            TvBoxPanCenter.loginStart(http, pan)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (task == null) {
            usePage("${pan.label}的二维码没取到")
            return@LaunchedEffect
        }
        st.qr = task.qr
        st.line = "用「${pan.app}」扫一扫"
        var finished = false
        try {
            while (true) {
                delay(1_500)
                val p = try {
                    TvBoxPanCenter.loginPoll(http, pan, task.taskId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                } ?: continue
                if (p.success) {
                    finished = true
                    success()
                    return@LaunchedEffect
                }
                if (p.terminal) {
                    finished = true
                    st.line = p.message?.takeIf { it.isNotBlank() } ?: "没登上，换一张再扫"
                    st.canRetry = true
                    return@LaunchedEffect
                }
                // 「等待扫码确认」这类等着的话不换掉「用 xx App 扫一扫」；扫到了 / 要在手机上确认才说
                p.message?.takeIf { it.isNotBlank() && it.length <= 24 && !it.startsWith("等待扫码") && "waiting" !in it.lowercase() }?.let { st.line = it }
            }
        } finally {
            if (!finished) withContext(NonCancellable) { runCatching { TvBoxPanCenter.loginCancel(http, pan, task.taskId) } }
        }
    }
    val recheck: () -> Unit = {
        scope.launch {
            val ok = TvBoxPanCenter.signedIn(TvBoxHub.http, pan)
            if (ok == true) success() else st.line = "还没登录${pan.label}"
        }
    }
    return remember(st) { SpiderPanLoginHandle(st, recheck) }
}

/** 画二维码：文字就编成码；`data:image` 就直接解出来画。 */
@Composable
fun SpiderPanQr(content: String, modifier: Modifier) {
    if (content.startsWith("data:image", ignoreCase = true)) {
        val bmp = remember(content) { decodeDataImage(content) }
        if (bmp != null) {
            Image(bmp, contentDescription = "二维码", modifier = modifier)
            return
        }
    }
    com.gugaart.ui.qr.QrImage(content, modifier)
}

@OptIn(ExperimentalEncodingApi::class, org.jetbrains.compose.resources.ExperimentalResourceApi::class)
private fun decodeDataImage(uri: String): ImageBitmap? = runCatching {
    val b64 = uri.substringAfter("base64,", "")
    if (b64.isEmpty()) return null
    Base64.Mime.decode(b64).decodeToImageBitmap()
}.getOrNull()
