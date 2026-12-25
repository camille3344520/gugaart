package com.gugaart.ui.tv.phone









data class PhoneForm(val address: String, val username: String, val password: String)


data class PhonePage(val serverName: String?)


interface PhoneFormHost {
    val url: String
    fun stop()
}





expect fun startPhoneForm(page: () -> PhonePage, submit: suspend (PhoneForm) -> String?): PhoneFormHost?

object PhoneFormPage {
    const val PORT_FROM = 18000
    const val PORT_TO = 19999
    const val MAX_BODY = 8 * 1024


    fun parse(body: String): Map<String, String> = body.split('&').filter { it.isNotEmpty() }.associate { kv ->
        val i = kv.indexOf('=')
        val k = if (i < 0) kv else kv.substring(0, i)
        val v = if (i < 0) "" else kv.substring(i + 1)
        decode(k) to decode(v)
    }

    fun form(fields: Map<String, String>): PhoneForm = PhoneForm(fields["addr"].orEmpty().trim(), fields["user"].orEmpty().trim(), fields["pass"].orEmpty())

    private fun decode(s: String): String {
        val out = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '+' -> { out += ' '.code.toByte(); i++ }
                c == '%' && i + 2 <= s.lastIndex && s.substring(i + 1, i + 3).toIntOrNull(16) != null -> {
                    out += s.substring(i + 1, i + 3).toInt(16).toByte()
                    i += 3
                }
                else -> { c.toString().encodeToByteArray().forEach { out += it }; i++ }
            }
        }
        return out.toByteArray().decodeToString()
    }

    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")


    fun html(page: PhonePage, note: String? = null, ok: Boolean = false, last: PhoneForm? = null): String {
        val title = if (ok) "电视已登录" else "登录电视"
        val body = if (ok) {
            "<p class=ok>电视已登录，可以关掉这一页。</p>"
        } else buildString {
            if (page.serverName != null) append("<p class=srv>服务器：${esc(page.serverName)}</p>")
            note?.let { append("<p class=err>${esc(it)}</p>") }
            append("<form method=post autocomplete=off>")
            if (page.serverName == null) {
                append("<label>服务器地址<input name=addr inputmode=url autocapitalize=off spellcheck=false placeholder=\"例如 192.168.1.5:8096\" value=\"${esc(last?.address.orEmpty())}\" required></label>")
            }
            append("<label>用户名<input name=user autocapitalize=off spellcheck=false value=\"${esc(last?.username.orEmpty())}\" required></label>")
            append("<label>密码<input name=pass type=password></label>")
            append("<button>登录电视</button></form>")
            append("<p class=tip>手机和电视要在同一个网络里。</p>")
        }
        return """<!doctype html><html lang=zh-CN><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>$title</title>
<style>body{margin:0;background:#100e0b;color:#efe6d4;font:17px/1.5 -apple-system,system-ui,sans-serif;padding:28px 22px}h1{font-size:24px;margin:0 0 18px;letter-spacing:.08em}
label{display:block;margin:14px 0;font-size:14px;color:#efe6d4a3}input{display:block;box-sizing:border-box;width:100%;margin-top:6px;padding:12px;font-size:18px;background:#1c1914;color:#efe6d4;border:1px solid #efe6d44d;border-radius:0}
button{margin-top:18px;width:100%;padding:14px;font-size:18px;font-weight:700;background:#efe6d4;color:#141109;border:0}.err{color:#d8432a;font-weight:700}.ok{font-size:20px}.srv,.tip{color:#efe6d4a3;font-size:14px}</style>
</head><body><h1>$title</h1>$body</body></html>"""
    }
}
