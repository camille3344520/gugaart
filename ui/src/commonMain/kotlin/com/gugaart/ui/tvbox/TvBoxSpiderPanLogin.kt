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







@Stable
class SpiderPanLoginState(val pan: SpiderPan) {

    var qr: String? by mutableStateOf(null)
        internal set

    var line: String by mutableStateOf("正在加载二维码")
        internal set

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
        st.line = "${pan.label}登录成功"
        TvBoxActionState.showToast("${pan.label}登录成功")
        TvBoxHub.bumpContent()
        done.value()
    }
    suspend fun usePage(why: String) {
        val lan = withContext(Dispatchers.Default) { runCatching { tvboxLanIpv4() }.getOrNull() }
        val url = TvBoxPanCenter.pageUrl(lan)
        st.viaPage = true
        st.qr = url
        st.line = if (url == null) "$why，无法获取本设备的局域网地址" else "$why。使用手机扫码打开配置中心，登录${pan.label}后选择「完成」"
    }
    LaunchedEffect(pan, st.round) {
        st.qr = null
        st.viaPage = false
        st.line = "正在加载二维码"
        val http = TvBoxHub.http
        if (!pan.scans) {
            usePage("${pan.label}需使用账号或短信登录")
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
            usePage("${pan.label}二维码加载失败")
            return@LaunchedEffect
        }
        st.qr = task.qr
        st.line = "使用「${pan.app}」扫码"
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
                    st.line = p.message?.takeIf { it.isNotBlank() } ?: "登录失败，请刷新二维码"
                    st.canRetry = true
                    return@LaunchedEffect
                }

                p.message?.takeIf { it.isNotBlank() && it.length <= 24 && !it.startsWith("等待扫码") && "waiting" !in it.lowercase() }?.let { st.line = it }
            }
        } finally {
            if (!finished) withContext(NonCancellable) { runCatching { TvBoxPanCenter.loginCancel(http, pan, task.taskId) } }
        }
    }
    val recheck: () -> Unit = {
        scope.launch {
            val ok = TvBoxPanCenter.signedIn(TvBoxHub.http, pan)
            if (ok == true) success() else st.line = "未登录${pan.label}"
        }
    }
    return remember(st) { SpiderPanLoginHandle(st, recheck) }
}


internal fun tvboxSettingsSite(name: String): Boolean = "配置中心" in name || "设置中心" in name

internal object TvBoxSettingsPage {

    var lan: () -> String? = ::tvboxLanIpv4
}





@Composable
internal fun rememberTvBoxSettingsPage(ask: Boolean): String? {
    var url by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ask) {
        if (!ask || url != null || TvBoxPanCenter.status(TvBoxHub.http) == null) return@LaunchedEffect
        url = TvBoxPanCenter.pageUrl(withContext(Dispatchers.Default) { runCatching { TvBoxSettingsPage.lan() }.getOrNull() })
    }
    return url
}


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
