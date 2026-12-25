package com.gugaart.ui.cast

import androidx.compose.runtime.Immutable









@Immutable
data class CastDevice(val id: String, val name: String, val model: String?, val avTransportUrl: String)

@Immutable
data class CastStatus(val state: String, val positionSec: Long?, val durationSec: Long?) {
    val playing: Boolean get() = state == "PLAYING"
    val paused: Boolean get() = state == "PAUSED_PLAYBACK"
    val stopped: Boolean get() = state == "STOPPED" || state == "NO_MEDIA_PRESENT"
}

const val AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"


fun ssdpSearch(target: String, mx: Int = 2): String =
    "M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: $mx\r\nST: $target\r\n\r\n"


fun ssdpLocation(response: String): String? =
    response.lineSequence().firstOrNull { it.trim().startsWith("location:", ignoreCase = true) }?.substringAfter(':')?.trim()?.takeIf { it.startsWith("http") }


fun xmlTag(xml: String, tag: String): String? =
    Regex("""<(?:[A-Za-z0-9_]+:)?$tag(?:\s[^>]*)?>([\s\S]*?)</(?:[A-Za-z0-9_]+:)?$tag>""").find(xml)?.groupValues?.get(1)?.trim()


fun resolveUrl(base: String, path: String): String {
    if (path.startsWith("http://") || path.startsWith("https://")) return path
    val origin = Regex("""^(https?://[^/]+)""").find(base)?.groupValues?.get(1) ?: return path
    if (path.startsWith("/")) return origin + path
    val dir = base.substringBeforeLast('/', origin).let { if (it.length < origin.length) origin else it }
    return "$dir/$path"
}


fun parseDeviceDescription(xml: String, location: String): CastDevice? {
    val base = xmlTag(xml, "URLBase")?.takeIf { it.startsWith("http") } ?: location
    val services = Regex("""<(?:[A-Za-z0-9_]+:)?service>([\s\S]*?)</(?:[A-Za-z0-9_]+:)?service>""").findAll(xml).map { it.groupValues[1] }
    val av = services.firstOrNull { (xmlTag(it, "serviceType") ?: "").startsWith("urn:schemas-upnp-org:service:AVTransport") } ?: return null
    val control = xmlTag(av, "controlURL") ?: return null
    val name = xmlDecode(xmlTag(xml, "friendlyName") ?: "电视")
    val model = listOfNotNull(xmlTag(xml, "manufacturer"), xmlTag(xml, "modelName")).map(::xmlDecode).filter { it.isNotBlank() }.distinct().joinToString(" ").ifBlank { null }
    val udn = xmlTag(xml, "UDN") ?: location
    return CastDevice(udn, name, model, resolveUrl(base, control))
}

fun xmlEscape(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")

fun xmlDecode(s: String): String = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")


fun soapBody(action: String, args: List<Pair<String, String>>): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"utf-8\"?>")
    append("<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body>")
    append("<u:$action xmlns:u=\"$AV_TRANSPORT\">")
    for ((k, v) in args) append("<$k>").append(xmlEscape(v)).append("</$k>")
    append("</u:$action></s:Body></s:Envelope>")
}


fun didl(title: String, url: String, mime: String): String =
    "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
        "<item id=\"0\" parentID=\"-1\" restricted=\"1\"><dc:title>${xmlEscape(title)}</dc:title><upnp:class>object.item.videoItem</upnp:class>" +
        "<res protocolInfo=\"http-get:*:$mime:*\">${xmlEscape(url)}</res></item></DIDL-Lite>"


fun mimeOf(container: String?): String = when ((container ?: "").split(',').first().trim().lowercase()) {
    "mkv", "matroska", "webm" -> "video/x-matroska"
    "mp4", "m4v", "mov" -> "video/mp4"
    "ts", "m2ts", "mts" -> "video/mp2t"
    "avi" -> "video/x-msvideo"
    "wmv" -> "video/x-ms-wmv"
    "flv" -> "video/x-flv"
    else -> "video/*"
}


fun hms(sec: Long): String {
    val s = sec.coerceAtLeast(0)
    fun two(n: Long) = n.toString().padStart(2, '0')
    return "${two(s / 3600)}:${two((s % 3600) / 60)}:${two(s % 60)}"
}


fun parseHms(s: String?): Long? {
    val m = Regex("""^(\d+):(\d{1,2}):(\d{1,2})""").find(s?.trim() ?: return null) ?: return null
    return m.groupValues[1].toLong() * 3600 + m.groupValues[2].toLong() * 60 + m.groupValues[3].toLong()
}


fun parseStatus(transportXml: String?, positionXml: String?): CastStatus? {
    val state = transportXml?.let { xmlTag(it, "CurrentTransportState") } ?: return null
    return CastStatus(state, parseHms(positionXml?.let { xmlTag(it, "RelTime") }), parseHms(positionXml?.let { xmlTag(it, "TrackDuration") })?.takeIf { it > 0 })
}


interface CastHost {
    suspend fun discover(timeoutMs: Long): List<CastDevice>
    suspend fun action(device: CastDevice, action: String, args: List<Pair<String, String>>): String?


    fun emptyHint(): String? = null
}
