package com.gugugaga.core









object Redact {
    const val MASK = "***"

    private val urlParams = Regex("([?&](?:api_key|X-Emby-Token|ApiKey|Token|AccessToken|access_token)=)[^&#\\s]*", RegexOption.IGNORE_CASE)
    private val bareParams = Regex("((?:^|[^A-Za-z0-9_])(?:api_key|apikey|x-emby-token|access_token)=)[^&\\s#\"']+", RegexOption.IGNORE_CASE)

    private val urlUserInfo = Regex("(://)[^/?#]*:[^/?#]*@")
    private val authHeaderToken = Regex("(Token=\")[^\"]*(\")", RegexOption.IGNORE_CASE)
    private val tokenHeaderDump = Regex("(x-emby-token[\"']?\\s*[:=]\\s*[\"']?)[^\\s,;&\"']+", RegexOption.IGNORE_CASE)
    private val jsonMembers = Regex(
        "(\"(?:AccessToken|Pw|Password|PasswordMd5|PasswordSha1|ApiKey|api_key|Token)\"\\s*:\\s*\")[^\"]*(\")",
        RegexOption.IGNORE_CASE,
    )


    fun url(url: String): String = url.replace(urlParams, "$1$MASK")


    fun text(text: String, secrets: Collection<String> = emptyList()): String {
        var out = url(text).replace(bareParams, "$1$MASK").replace(urlUserInfo, "$1$MASK@")
        out = out.replace(authHeaderToken, "$1$MASK$2")
        out = out.replace(tokenHeaderDump, "$1$MASK")
        out = out.replace(jsonMembers, "$1$MASK$2")
        for (s in secrets) if (s.length >= MIN_SECRET_LENGTH) out = out.replace(s, MASK)
        return out
    }


    const val MIN_SECRET_LENGTH = 4


    fun headers(headers: Map<String, String>): Map<String, String> = headers.mapValues { (k, v) ->
        when {
            k.equals("X-Emby-Token", true) || k.equals("Authorization", true) || k.equals("Cookie", true) -> MASK
            k.equals("X-Emby-Authorization", true) -> text(v)
            else -> v
        }
    }
}
