package com.gugugaga.app.player






enum class FailureStage(val id: String) { Prepare("prepare"), Engine("engine"), Runtime("runtime") }

data class PlayerFailure(

    val stage: FailureStage,

    val code: String? = null,
    val message: String,

    val tried: List<String> = emptyList(),
)

enum class ErrorActionId(val id: String, val label: String) {
    Retry("retry", "重试"),
    SwitchVersion("switchVersion", "换个版本"),
    UseWeb("useWeb", "切换到网页内核"),
    UseEmbedded("useEmbedded", "改用内置播放"),
    External("external", "用外部播放器打开"),
    Exit("exit", "返回"),


    SwitchCore("switchCore", "换个播放内核"),
    ;

    companion object {
        fun of(id: String): ErrorActionId? = entries.firstOrNull { it.id == id }
    }
}

data class ErrorContext(

    val engineId: String?,

    val versions: Int,

    val canUseWeb: Boolean,

    val canExternal: Boolean,

    val attempts: Int,

    val webHint: String? = null,
)

enum class ErrorTone { Danger, Warning }

data class ErrorView(
    val tone: ErrorTone,
    val title: String,
    val body: String,
    val hint: String? = null,

    val actions: List<ErrorActionId>,
)

data class CodeText(val title: String, val hint: String? = null)


const val QUIET_ERROR_TITLE = "无法播放此视频"









fun quietErrorView(): ErrorView = ErrorView(
    tone = ErrorTone.Danger,
    title = QUIET_ERROR_TITLE,
    body = "",
    hint = null,
    actions = listOf(ErrorActionId.Retry, ErrorActionId.Exit),
)

object ErrorState {

    fun describeCode(code: String?): CodeText {
        if (EngineSelect.isEngineUnavailable(code)) return CodeText("内置播放核心无法启动", "找不到 / 无法启动随包的 mpv 内核。可以先切换到网页内核继续看。")
        return when (code) {
            "unsupported_codec" -> CodeText("当前播放核心无法解码此片源", "换一个版本，或让服务器转码后用网页内核播放。")
            "decode_error", "mpv_playback_error" -> CodeText("解码出错", "片源可能损坏，或显卡解码失败。可以换版本重试。")
            "network" -> CodeText("网络连接失败", "检查服务器地址、网络或 strm 直连源是否可用。")
            "load_timeout" -> CodeText("加载超时", "服务器或网盘直链响应太慢，稍后重试或换一个版本。")
            "mpv_exited" -> CodeText("播放核心意外退出", "已自动重试过一次。可以切换到网页内核。")
            "invalid_url" -> CodeText("播放地址无效")
            else -> CodeText("无法播放")
        }
    }


    private val NATIVE_HINTS = mapOf(
        "找不到 / 无法启动随包的 mpv 内核。可以先切换到网页内核继续看。" to "找不到 / 无法启动随包的播放内核。请重新安装应用。",
        "换一个版本，或让服务器转码后用网页内核播放。" to "换一个版本，或换个播放内核（服务器转码）。",
        "已自动重试过一次。可以切换到网页内核。" to "已自动重试过一次。可以换个播放内核（服务器转码）。",
    )


    fun nativeHint(hint: String): String = hint.split(NL).joinToString(NL) { NATIVE_HINTS[it] ?: it }

    private const val NL = "\n"

    private val SECRET_PARAM = Regex("([?&](?:api_key|apikey|token|x-emby-token|sig|sign|signature)=)[^&\\s]*", RegexOption.IGNORE_CASE)
    private val URL_QUERY = Regex("(https?://[^\\s?#]+)\\?\\S*")


    fun redactMessage(text: String): String = text.replace(SECRET_PARAM) { it.groupValues[1] + "***" }.replace(URL_QUERY) { it.groupValues[1] + "?…" }

    fun buildErrorView(f: PlayerFailure, ctx: ErrorContext): ErrorView {
        val base = if (f.stage == FailureStage.Prepare) CodeText("无法获取播放信息") else describeCode(f.code)
        val actions = ArrayList<ErrorActionId>()

        val stubborn = ctx.attempts >= 2
        val alternatives = ArrayList<ErrorActionId>()

        if (ctx.canUseWeb && ctx.engineId != "web" && f.stage != FailureStage.Prepare) alternatives += ErrorActionId.UseWeb
        if (ctx.versions > 1) alternatives += ErrorActionId.SwitchVersion
        if (stubborn) {
            actions += alternatives
            actions += ErrorActionId.Retry
        } else {
            actions += ErrorActionId.Retry
            actions += alternatives
        }
        if (ctx.canExternal) actions += ErrorActionId.External
        actions += ErrorActionId.Exit
        val tried = if (f.tried.isNotEmpty()) "已尝试：${f.tried.joinToString(" → ")}" else null
        val web = if (ErrorActionId.UseWeb in actions) ctx.webHint else null
        val hint = listOf(base.hint, web, tried).filter { !it.isNullOrEmpty() }.joinToString("\n")
        return ErrorView(
            tone = if (f.stage == FailureStage.Runtime) ErrorTone.Warning else ErrorTone.Danger,
            title = base.title,
            body = redactMessage(f.message),
            hint = hint.ifEmpty { null },
            actions = actions.distinct(),
        )
    }
}



data class FailureState(
    val failure: PlayerFailure? = null,

    val attempts: Int = 0,

    val external: Boolean = false,
) {
    companion object {
        val NONE = FailureState()
    }
}

sealed interface FailureEvent {
    data class Fail(val failure: PlayerFailure) : FailureEvent
    data object ManualAttempt : FailureEvent
    data object Recovered : FailureEvent
    data object ExternalOpened : FailureEvent
    data object Reset : FailureEvent
}

fun failureReducer(s: FailureState, e: FailureEvent): FailureState = when (e) {

    is FailureEvent.Fail -> s.copy(failure = e.failure)
    FailureEvent.ManualAttempt -> if (s.failure != null) s.copy(attempts = s.attempts + 1) else s
    FailureEvent.ExternalOpened -> FailureState(null, 0, true)
    FailureEvent.Recovered, FailureEvent.Reset -> FailureState.NONE
}
