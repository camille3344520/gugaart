package com.gugaart.tvbox.pan








object PanLinks {
    private val LINK = Regex(
        """(?:https?://)?(?:www\.)?(pan\.quark\.cn|drive\.uc\.cn|fast\.uc\.cn|alipan\.com|aliyundrive\.com)/s/([A-Za-z0-9_\-]+)([^\s"'<>]*)""",
        RegexOption.IGNORE_CASE,
    )
    private val QUERY_PWD = Regex("""[?&#](?:pwd|passcode|password|share_pwd)=([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)

    private val TEXT_PWD = Regex(
        """(?:(?:提取码|提取碼|访问码|訪問碼|密码|密碼)\s*[:：=]?|(?<![A-Za-z])(?:pwd|passcode|password)\s*[:：=])\s*([A-Za-z0-9]{2,8})(?![A-Za-z0-9])""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(text: String): PanShareRef? {
        val m = LINK.find(text) ?: return null
        val host = m.groupValues[1].lowercase()
        val kind = when {
            host == "pan.quark.cn" -> PanKind.Quark
            host.endsWith("uc.cn") -> PanKind.UC
            else -> PanKind.Ali
        }
        val id = m.groupValues[2]
        val tail = m.groupValues[3]
        val passcode = QUERY_PWD.find(tail)?.groupValues?.get(1)
            ?: TEXT_PWD.find(text.removeRange(m.range))?.groupValues?.get(1)
        return PanShareRef(kind, id, passcode?.takeIf { it.isNotEmpty() })
    }
}
