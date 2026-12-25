package com.gugaart.ui.screens.login

import com.gugugaga.core.MSG_HOST_REQUIRED
import com.gugugaga.core.Protocol
import com.gugugaga.core.assembleUrl
import com.gugugaga.core.looksLikeDomain
import com.gugugaga.core.parseAddressInput
import com.gugugaga.core.validateAddress















data class AddressPlan(

    val urls: List<String>,

    val username: String? = null,

    val strippedCredentials: Boolean = false,

    val error: String? = null,

    val clean: String = "",
)


const val MSG_SCHEME_UNSUPPORTED = "只支持 http:// 和 https:// 开头的地址"

private val SCHEME = Regex("^\\s*([a-z][a-z0-9+.-]*)://", RegexOption.IGNORE_CASE)


fun addressPlan(raw: String): AddressPlan? {
    if (raw.isBlank()) return null
    val p = parseAddressInput(raw)
    if (p == null) {
        val scheme = SCHEME.find(raw)?.groupValues?.get(1)?.lowercase()
        return AddressPlan(emptyList(), error = if (scheme != null && scheme != "http" && scheme != "https") MSG_SCHEME_UNSUPPORTED else MSG_HOST_REQUIRED)
    }
    val parts = p.parts
    val clean = (if (p.hadScheme) "${parts.protocol.scheme}://" else "") + parts.host + (if (parts.port.isNotEmpty()) ":${parts.port}" else "") + parts.path
    val errors = validateAddress(parts)
    val error = errors.host ?: errors.port ?: errors.path
    if (error != null) return AddressPlan(emptyList(), p.username, p.strippedCredentials, error, clean)
    val urls = if (p.hadScheme) {
        listOf(assembleUrl(parts))
    } else {

        val httpsFirst = parts.protocol == Protocol.Https || (parts.port.isEmpty() && looksLikeDomain(parts.host))
        val order = if (httpsFirst) listOf(Protocol.Https, Protocol.Http) else listOf(Protocol.Http, Protocol.Https)
        order.map { assembleUrl(parts.copy(protocol = it)) }.distinct()
    }
    return AddressPlan(urls, p.username, p.strippedCredentials, null, clean)
}




fun addressPreview(plan: AddressPlan?): String {
    if (plan == null) return ""
    plan.error?.let { return it }
    val first = plan.urls.firstOrNull() ?: return ""
    val retry = plan.urls.getOrNull(1)?.let { "　连不上再试 ${it.substringBefore("://")}" }.orEmpty()
    val creds = if (plan.strippedCredentials) "　· 已去掉地址里的账号密码" else ""
    return "将连接 $first$retry$creds"
}
