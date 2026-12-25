package com.gugugaga.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.random.Random














open class EmbyException(
    val kind: Kind,
    message: String,
    val status: Int? = null,
    url: String? = null,
    body: String? = null,
    val code: String? = null,
    retryable: Boolean? = null,
) : Exception(Redact.text(message)) {
    enum class Kind {

        Network,


        Timeout,


        Aborted,


        Unauthorized,


        Forbidden,


        NotFound,


        Client,


        Server,


        Parse,


        Config,


        Playback,
    }


    val url: String? = url?.let(Redact::url)


    val body: String? = body?.let(Redact::text)


    val retryable: Boolean = retryable ?: defaultRetryable(kind, status)

    companion object {
        private fun defaultRetryable(kind: Kind, status: Int?): Boolean = when (kind) {
            Kind.Network, Kind.Timeout -> true

            Kind.Server -> status == 502 || status == 503 || status == 504
            Kind.Client -> status == 429 || status == 408
            else -> false
        }


        fun kindForStatus(status: Int): Kind? = when {
            status in 200 until 400 -> null
            status == 401 -> Kind.Unauthorized
            status == 403 -> Kind.Forbidden
            status == 404 -> Kind.NotFound
            status >= 500 -> Kind.Server
            else -> Kind.Client
        }

        fun fromStatus(status: Int, url: String): EmbyException = EmbyException(
            kindForStatus(status) ?: Kind.Client,
            "HTTP $status for ${Redact.url(url)}",
            status = status,
            url = url,
        )


        fun redact(url: String): String = Redact.url(url)
    }
}

fun isAbortError(e: Throwable): Boolean = e is CancellationException || (e is EmbyException && e.kind == EmbyException.Kind.Aborted)


fun isAuthError(e: Throwable): Boolean = e is EmbyException && e.kind == EmbyException.Kind.Unauthorized


fun describeEmbyError(e: Throwable): String {
    if (e !is EmbyException) return Redact.text(e.message ?: e.toString())
    return when (e.kind) {
        EmbyException.Kind.Network -> "无法连接服务器，请检查地址、网络或证书"
        EmbyException.Kind.Timeout -> "连接服务器超时"
        EmbyException.Kind.Aborted -> "请求已取消"
        EmbyException.Kind.Unauthorized -> "登录已失效或用户名/密码错误"
        EmbyException.Kind.Forbidden -> "没有权限访问该内容"
        EmbyException.Kind.NotFound -> "未找到请求的内容"
        EmbyException.Kind.Server -> "服务器内部错误${e.status?.let { " ($it)" } ?: ""}"
        EmbyException.Kind.Client -> "请求被服务器拒绝${e.status?.let { " ($it)" } ?: ""}"
        EmbyException.Kind.Parse -> "服务器返回了无法识别的数据（地址可能不是 Emby 服务器）"
        EmbyException.Kind.Config -> e.message ?: "配置错误"
        EmbyException.Kind.Playback -> playbackErrorText(e.code) ?: (e.message ?: "播放失败")
    }
}

private fun playbackErrorText(code: String?): String? = when (code) {
    "NotAllowed" -> "当前账号不允许播放该内容"
    "NoCompatibleStream" -> "没有可播放的版本（编码不兼容且服务器无法转码）"
    "RateLimitExceeded" -> "服务器限制了并发播放数量"
    else -> null
}





data class RetryPolicy(

    val retries: Int,
    val baseDelayMs: Long,
    val maxDelayMs: Long,

    val jitter: Double,

    val shouldRetry: ((EmbyException, Int) -> Boolean)? = null,
)

val DEFAULT_RETRY = RetryPolicy(retries = 2, baseDelayMs = 400, maxDelayMs = 4000, jitter = 0.25)
val NO_RETRY = RetryPolicy(retries = 0, baseDelayMs = 0, maxDelayMs = 0, jitter = 0.0)


fun retryDelayMs(policy: RetryPolicy, attempt: Int, random: () -> Double = { Random.nextDouble() }): Long {
    val exp = min(policy.maxDelayMs.toDouble(), policy.baseDelayMs.toDouble() * 2.0.pow(attempt))
    val j = exp * policy.jitter * (random() * 2 - 1)
    return max(0L, (exp + j).roundToLong())
}


typealias Sleep = suspend (ms: Long) -> Unit

val defaultSleep: Sleep = { ms -> delay(ms) }




suspend fun <T> withRetry(
    policy: RetryPolicy,
    sleep: Sleep = defaultSleep,
    random: () -> Double = { Random.nextDouble() },
    fn: suspend (attempt: Int) -> T,
): T {
    var attempt = 0
    while (true) {
        try {
            return fn(attempt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmbyException) {
            if (e.kind == EmbyException.Kind.Aborted) throw e
            val allowed = policy.shouldRetry?.invoke(e, attempt) ?: e.retryable
            if (!allowed || attempt >= policy.retries) throw e
            sleep(retryDelayMs(policy, attempt, random))
            attempt++
        }
    }
}
