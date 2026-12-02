package com.gugaart.tvbox.pan

/**
 * 从一段文字里认出网盘分享链接（TVBox 的播放串、用户粘贴的「链接 + 提取码」）：
 *
 * - 夸克 `pan.quark.cn/s/<id>`；UC `drive.uc.cn/s/<id>`（`fast.uc.cn/s/` 同）；阿里 `alipan.com/s/<id>`、`aliyundrive.com/s/<id>`（带不带 www）。
 * - 提取码：链接上的 `?pwd=` / `&pwd=` / `passcode=` / `password=`，或文字里的 `提取码: xxxx`、`提取码：xxxx`、`密码 xxxx`、`访问码`、`pwd: xxxx`。
 * - 只认第一个链接；认不出返回 null。
 */
object PanLinks {
    private val LINK = Regex(
        """(?:https?://)?(?:www\.)?(pan\.quark\.cn|drive\.uc\.cn|fast\.uc\.cn|alipan\.com|aliyundrive\.com)/s/([A-Za-z0-9_\-]+)([^\s"'<>]*)""",
        RegexOption.IGNORE_CASE,
    )
    private val QUERY_PWD = Regex("""[?&#](?:pwd|passcode|password|share_pwd)=([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
    // 中文关键词后的冒号可有可无；英文关键词必须带冒号 / 等号（不然 "unicode abc" 这种会误认）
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
