package com.gugaart.tvbox

internal data class XmlNode(
    val name: String,
    val attrs: Map<String, String>,
    val children: List<XmlNode>,
    val text: String,
) {
    fun child(tagName: String): XmlNode? =
        children.firstOrNull { it.name.equals(tagName, ignoreCase = true) }

    fun children(tagName: String): List<XmlNode> =
        children.filter { it.name.equals(tagName, ignoreCase = true) }

    fun childText(tagName: String): String? =
        child(tagName)?.text?.trim()?.takeIf { it.isNotEmpty() }

    fun attr(attrName: String): String? =
        attrs.entries.firstOrNull { it.key.equals(attrName, ignoreCase = true) }?.value
}

internal object TvBoxXml {
    fun parse(xml: String): XmlNode? {
        val p = Parser(xml.removePrefix("\uFEFF"))
        val roots = p.parseNodes(stopTag = null)
        return roots.firstOrNull { it.name.equals("rss", ignoreCase = true) } ?: roots.firstOrNull()
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parseNodes(stopTag: String?): List<XmlNode> {
            val out = ArrayList<XmlNode>()
            while (pos < s.length) {
                val lt = s.indexOf('<', pos)
                if (lt < 0) {
                    pos = s.length
                    break
                }
                pos = lt
                if (s.startsWith("<!--", pos)) {
                    val end = s.indexOf("-->", pos + 4)
                    pos = if (end >= 0) end + 3 else s.length
                    continue
                }
                if (s.startsWith("<?", pos)) {
                    val end = s.indexOf("?>", pos + 2)
                    pos = if (end >= 0) end + 2 else s.length
                    continue
                }
                if (s.startsWith("<![CDATA[", pos)) {
                    val end = s.indexOf("]]>", pos + 9)
                    pos = if (end >= 0) end + 3 else s.length
                    continue
                }
                if (s.startsWith("<!", pos)) {
                    val end = s.indexOf('>', pos + 2)
                    pos = if (end >= 0) end + 1 else s.length
                    continue
                }
                if (s.startsWith("</", pos)) {
                    val end = s.indexOf('>', pos + 2)
                    val closeName = if (end >= 0) s.substring(pos + 2, end).trim() else ""
                    if (stopTag != null && closeName.equals(stopTag, ignoreCase = true)) {
                        pos = if (end >= 0) end + 1 else s.length
                        return out
                    }
                    // Mismatched close tag when nested; stop if inside a parent tag or skip
                    pos = if (end >= 0) end + 1 else s.length
                    if (stopTag != null && closeName.isEmpty()) return out
                    continue
                }
                parseElement()?.let { out.add(it) }
            }
            return out
        }

        private fun parseElement(): XmlNode? {
            if (pos >= s.length || s[pos] != '<') return null
            pos++ // skip '<'
            val nameStart = pos
            while (pos < s.length && !s[pos].isWhitespace() && s[pos] != '>' && s[pos] != '/') pos++
            val tagName = s.substring(nameStart, pos)
            if (tagName.isEmpty()) {
                val gt = s.indexOf('>', pos)
                pos = if (gt >= 0) gt + 1 else s.length
                return null
            }
            val attrs = LinkedHashMap<String, String>()
            var selfClosing = false
            while (pos < s.length) {
                while (pos < s.length && s[pos].isWhitespace()) pos++
                if (pos >= s.length) break
                if (s[pos] == '>') {
                    pos++
                    break
                }
                if (s.startsWith("/>", pos)) {
                    pos += 2
                    selfClosing = true
                    break
                }
                val attrStart = pos
                while (pos < s.length && s[pos] != '=' && !s[pos].isWhitespace() && s[pos] != '>' && s[pos] != '/') pos++
                val attrName = s.substring(attrStart, pos).trim()
                while (pos < s.length && s[pos].isWhitespace()) pos++
                var attrVal = ""
                if (pos < s.length && s[pos] == '=') {
                    pos++
                    while (pos < s.length && s[pos].isWhitespace()) pos++
                    if (pos < s.length && (s[pos] == '"' || s[pos] == '\'')) {
                        val quote = s[pos++]
                        val valStart = pos
                        val close = s.indexOf(quote, valStart)
                        if (close >= 0) {
                            attrVal = decodeEntities(s.substring(valStart, close))
                            pos = close + 1
                        } else {
                            attrVal = decodeEntities(s.substring(valStart))
                            pos = s.length
                        }
                    } else {
                        val valStart = pos
                        while (pos < s.length && !s[pos].isWhitespace() && s[pos] != '>' && s[pos] != '/') pos++
                        attrVal = decodeEntities(s.substring(valStart, pos))
                    }
                }
                if (attrName.isNotEmpty()) attrs[attrName] = attrVal
            }
            if (selfClosing) return XmlNode(tagName, attrs, emptyList(), "")

            val children = ArrayList<XmlNode>()
            val textBuf = StringBuilder()
            while (pos < s.length) {
                val lt = s.indexOf('<', pos)
                if (lt < 0) {
                    textBuf.append(decodeEntities(s.substring(pos)))
                    pos = s.length
                    break
                }
                if (lt > pos) {
                    textBuf.append(decodeEntities(s.substring(pos, lt)))
                    pos = lt
                }
                if (s.startsWith("<![CDATA[", pos)) {
                    val end = s.indexOf("]]>", pos + 9)
                    if (end >= 0) {
                        textBuf.append(s.substring(pos + 9, end))
                        pos = end + 3
                    } else {
                        textBuf.append(s.substring(pos + 9))
                        pos = s.length
                    }
                    continue
                }
                if (s.startsWith("<!--", pos)) {
                    val end = s.indexOf("-->", pos + 4)
                    pos = if (end >= 0) end + 3 else s.length
                    continue
                }
                if (s.startsWith("</", pos)) {
                    val end = s.indexOf('>', pos + 2)
                    val closeName = if (end >= 0) s.substring(pos + 2, end).trim() else ""
                    if (closeName.equals(tagName, ignoreCase = true) || end < 0) {
                        pos = if (end >= 0) end + 1 else s.length
                        break
                    }
                    // Unclosed child or stray closing tag: leave closing tag if it belongs to an ancestor
                    break
                }
                parseElement()?.let { children.add(it) }
            }
            return XmlNode(tagName, attrs, children, textBuf.toString())
        }
    }

    private fun decodeEntities(raw: String): String {
        if ('&' !in raw) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '&') {
                val semi = raw.indexOf(';', i + 1)
                if (semi in (i + 2)..(i + 12)) {
                    val entity = raw.substring(i + 1, semi)
                    val decoded = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity == "nbsp" -> " "
                        entity.startsWith("#x", ignoreCase = true) ->
                            entity.substring(2).toIntOrNull(16)?.toChar()?.toString()
                        entity.startsWith("#") ->
                            entity.substring(1).toIntOrNull()?.toChar()?.toString()
                        else -> null
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }
}
