package com.gugaart.ui.tv.phone

/*
 * 手机扫码登录电视（2.2）：电视登录页开着的时候，电视在局域网里起一个极小的网页（端口 18000–19999 里随机挑，地址里有
 * 一段随机口令），登录页右边出二维码。手机扫了打开这页，填 服务器地址 / 用户名 / 密码 交上来，电视把它们填进自己的表单，
 * 用**电视自己的**设备号登录，结果回给手机那一页。离开登录页就关掉。只在局域网里，走的是 http（和局域网里的 Emby 一样）。
 * 这个文件是两端共用的纯逻辑（页面、表单解析），有单测；服务本身在 jvmShared（电视只有安卓）。
 */

/** 手机交上来的一份。 */
data class PhoneForm(val address: String, val username: String, val password: String)

/** 那一页要显示什么：[serverName] 不为 null = 电视已经选好了服务器（只填账号密码），否则要填地址。 */
data class PhonePage(val serverName: String?)

/** 电视上起好的那个小网页；[stop] 关掉。 */
interface PhoneFormHost {
    val url: String
    fun stop()
}

/**
 * 起一个：[page] 每次打开时问一下现在的状态；[submit] 把手机交的那份交给电视登录，返回 null = 登好了，否则一句为什么。
 * 起不来（没有局域网地址、端口都被占、这个平台不做）= null。
 */
expect fun startPhoneForm(page: () -> PhonePage, submit: suspend (PhoneForm) -> String?): PhoneFormHost?

object PhoneFormPage {
    const val PORT_FROM = 18000
    const val PORT_TO = 19999
    const val MAX_BODY = 8 * 1024

    /** application/x-www-form-urlencoded → 字段（UTF-8；坏的 %xx 原样留着）。纯函数，有单测。 */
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

    /** 手机上那一页（一个文件，不引外部资源）。[note]：上次交的结果；[ok] = 登好了（不再出表单）。 */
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
