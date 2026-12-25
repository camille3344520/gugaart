package com.gugugaga.accelerator


enum class AccelErrorCode(val wire: String) {
    InvalidUrl("invalid_url"),
    BadRedirect("bad_redirect"),
    TooManyRedirects("too_many_redirects"),
    RedirectLoop("redirect_loop"),
    BadStatus("bad_status"),
    Network("network"),
    Timeout("timeout"),
    LinkExpired("link_expired"),
    SourceChanged("source_changed"),
    RangeIgnored("range_ignored"),
    Aborted("aborted"),
    Closed("closed"),
    Stalled("stalled"),
    Internal("internal"),
}


class AccelException(
    val code: AccelErrorCode,
    message: String,
    val status: Int? = null,

    val retryable: Boolean = false,

    val retryAfterMs: Long? = null,
    cause: Throwable? = null,
) : Exception(message, cause)
