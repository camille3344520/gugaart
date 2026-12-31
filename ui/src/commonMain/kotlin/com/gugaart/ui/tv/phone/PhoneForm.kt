package com.gugaart.ui.tv.phone

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.lock.AppLock
import kotlin.concurrent.Volatile











data class PhoneForm(val address: String, val username: String, val password: String, val paste: String = "")


data class PhonePage(val serverName: String?)


data class PhoneField(
    val id: String,
    val label: String,
    val placeholder: String = "",
    val mode: String = TEXT,
    val required: Boolean = true,
    val secret: Boolean = false,
) {
    companion object {
        const val TEXT = "text"
        const val URL = "url"
    }
}





data class PhoneAsk(val title: String, val fields: List<PhoneField>, val button: String, val lead: String, val again: Boolean = false, val sent: String? = null) {

    fun read(sent: Map<String, String>): Map<String, String> = fields.associate { f -> f.id to sent[f.id].orEmpty().filterNot { it.isISOControl() }.trim() }


    fun missing(values: Map<String, String>): String? = fields.firstOrNull { it.required && values[it.id].isNullOrBlank() }?.let { "请填写${it.label}" }
}


interface PhoneSite {

    fun form(note: String? = null, last: Map<String, String> = emptyMap()): String


    fun done(): String


    val busy: String


    suspend fun submit(fields: Map<String, String>): String?
}


interface PhoneFormHost {
    val url: String


    val live: Boolean get() = true
    fun stop()
}


expect fun startPhoneSite(site: PhoneSite): PhoneFormHost?





object PhoneSites {

    internal var start: (PhoneSite) -> PhoneFormHost? = ::startPhoneSite

    private var away by mutableStateOf(false)
    internal var turn by mutableIntStateOf(0)
        private set
    private val running = LinkedHashSet<PhoneFormHost>()

    internal val allowed: Boolean get() = !away && !AppLock.locked


    fun onHidden() {
        away = true
        turn++
        running.toList().forEach { it.stop() }
    }


    fun onShown() {
        away = false
    }


    private class Gate {
        @Volatile
        var open = true
    }

    internal fun open(site: PhoneSite): PhoneFormHost? {
        if (!allowed) return null
        val gate = Gate()
        fun taking() = gate.open && allowed
        val host = start(object : PhoneSite by site {
            override suspend fun submit(fields: Map<String, String>) = if (taking()) site.submit(fields) else CLOSED
        }) ?: return null
        return object : PhoneFormHost {
            override val url = host.url
            override val live: Boolean get() = taking()
            override fun stop() {
                gate.open = false
                if (running.remove(this)) host.stop()
            }
        }.also { running += it }
    }


    internal const val CLOSED = "电视已关闭输入，请重新扫码"
}


fun startPhoneForm(page: () -> PhonePage, submit: suspend (PhoneForm) -> String?): PhoneFormHost? = PhoneSites.open(object : PhoneSite {
    override fun form(note: String?, last: Map<String, String>) = PhoneFormPage.html(page(), note, last = PhoneFormPage.form(last))
    override fun done() = PhoneFormPage.html(page(), ok = true)
    override val busy = "电视正在登录，请稍后重试"
    override suspend fun submit(fields: Map<String, String>) = submit(PhoneFormPage.form(fields))
})


fun startPhoneAsk(ask: PhoneAsk, submit: suspend (Map<String, String>) -> String?): PhoneFormHost? = PhoneSites.open(object : PhoneSite {
    override fun form(note: String?, last: Map<String, String>) = PhoneFormPage.ask(ask, note, last = last)
    override fun done() = PhoneFormPage.ask(ask, sent = true)
    override val busy = "电视正在处理，请稍后重试"
    override suspend fun submit(fields: Map<String, String>): String? {
        val values = ask.read(fields)
        return ask.missing(values) ?: submit(values)
    }
})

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

    fun form(fields: Map<String, String>): PhoneForm = PhoneForm(fields["addr"].orEmpty().trim(), fields["user"].orEmpty().trim(), fields["pass"].orEmpty(), fields["paste"].orEmpty())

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

    private const val TIP = "<p class=tip>手机与电视需连接同一网络。</p>"


    fun html(page: PhonePage, note: String? = null, ok: Boolean = false, last: PhoneForm? = null): String {
        val body = if (ok) {
            "<p class=ok>电视已登录，可关闭此页面。</p>"
        } else buildString {
            if (page.serverName != null) append("<p class=srv>服务器：${esc(page.serverName)}</p>")
            note?.let { append("<p class=err>${esc(it)}</p>") }
            append("<form method=post autocomplete=off>")
            if (page.serverName == null) {
                append("<label>粘贴一段文字（地址、账号、密码会自动识别）<textarea name=paste rows=3 autocapitalize=off spellcheck=false></textarea></label>")
                append("<label>服务器地址<input name=addr inputmode=url autocapitalize=off spellcheck=false placeholder=\"例如 192.168.1.5:8096\" value=\"${esc(last?.address.orEmpty())}\"></label>")
            }
            append("<label>用户名<input name=user autocapitalize=off spellcheck=false value=\"${esc(last?.username.orEmpty())}\"${if (page.serverName != null) " required" else ""}></label>")
            append("<label>密码<input name=pass type=password></label>")
            append("<button>登录电视</button></form>")
            append(TIP)
        }
        return document(if (ok) "电视已登录" else "登录电视", body)
    }


    fun ask(ask: PhoneAsk, note: String? = null, sent: Boolean = false, last: Map<String, String> = emptyMap()): String {
        val body = buildString {
            if (sent) append("<p class=ok>${esc(ask.sent ?: if (ask.again) "已发送到电视" else "已发送到电视，可关闭此页面")}</p>")
            if (sent && !ask.again) return@buildString
            note?.let { append("<p class=err>${esc(it)}</p>") }
            append("<form method=post autocomplete=off>")
            for (f in ask.fields) {

                val same = f.label == ask.title
                append("<label>${if (same) "" else esc(f.label)}<input name=\"${esc(f.id)}\"")
                append(if (f.secret) " type=password" else " inputmode=\"${esc(f.mode)}\"")
                append(" autocapitalize=off spellcheck=false")
                if (same) append(" aria-label=\"${esc(f.label)}\"")
                if (f.placeholder.isNotEmpty()) append(" placeholder=\"${esc(f.placeholder)}\"")
                val v = if (f.secret) "" else last[f.id].orEmpty()
                if (v.isNotEmpty()) append(" value=\"${esc(v)}\"")
                append(if (f.required) " required></label>" else "></label>")
            }
            append("<button>${esc(ask.button)}</button></form>")
            append(TIP)
        }
        return document(ask.title, body)
    }


    private fun document(title: String, body: String): String = """<!doctype html><html lang=zh-CN><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1"><title>${esc(title)}</title>
<style>body{margin:0;background:#100e0b;color:#efe6d4;font:17px/1.5 -apple-system,system-ui,sans-serif;padding:28px 22px}h1{font-size:24px;margin:0 0 18px;letter-spacing:.08em}
label{display:block;margin:14px 0;font-size:14px;color:#efe6d4a3}input,textarea{display:block;box-sizing:border-box;width:100%;margin-top:6px;padding:12px;font-size:18px;background:#1c1914;color:#efe6d4;border:1px solid #efe6d44d;border-radius:0}
button{margin-top:18px;width:100%;padding:14px;font-size:18px;font-weight:700;background:#efe6d4;color:#141109;border:0}.err{color:#d8432a;font-weight:700}.ok{font-size:20px}.srv,.tip{color:#efe6d4a3;font-size:14px}</style>
</head><body><h1>${esc(title)}</h1>$body</body></html>"""
}
