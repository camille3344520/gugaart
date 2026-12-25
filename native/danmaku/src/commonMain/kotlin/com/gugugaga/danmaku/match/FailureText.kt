package com.gugugaga.danmaku.match














const val DM_DENIED_403 = "弹幕服务器拒绝了请求（403）"


const val DM_BAD_TOKEN_401 = "弹幕地址里的令牌不对（401）"


const val DM_RATE_LIMITED_429 = "弹幕服务器请求太频繁，稍后自动重试"


const val DM_UNREACHABLE = "连不上弹幕服务器"


const val DM_SLOW_COMMENT = DANMAKU_SLOW_COMMENT_MESSAGE






const val DANMAKU_UNRECOGNIZED = "弹幕服务器认不出这一集（服务器可能没有共享缓存）"


fun danmakuFailureText(e: Throwable?): String = when {
    e == null -> "弹幕加载失败"
    e is HttpError && e.status == 403 -> DM_DENIED_403
    e is HttpError && e.status == 401 -> DM_BAD_TOKEN_401
    e is HttpError && e.status == 429 -> DM_RATE_LIMITED_429
    e is HttpError && e.status >= 500 -> "弹幕服务器出错（${e.status}）"

    e is CommentTimeoutError -> DM_SLOW_COMMENT
    e is TimeoutError -> DM_UNREACHABLE
    e is NetworkError -> DM_UNREACHABLE
    else -> e.message?.takeIf { it.isNotBlank() } ?: (e::class.simpleName ?: "弹幕加载失败")
}