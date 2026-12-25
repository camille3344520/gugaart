package com.gugaart.ui.subtitle






internal enum class SubScript(val label: String) {

    Chinese("中文"),
    English("英文"),


    Foreign("外文"),


    Unknown("未知"),
}

private fun Char.isHan() = this in '\u4e00'..'\u9fff' || this in '\u3400'..'\u4dbf'
private fun Char.isKana() = this in '\u3040'..'\u30ff' && this != '\u30fb' && this != '\u30fc'


internal fun isChineseLine(line: String): Boolean = line.any { it.isHan() } && line.none { it.isKana() || it in '\uac00'..'\ud7af' }


private val ENGLISH = Regex("(?i)(?<![\\p{L}'])(the|you|and|that|what|this|with|have|your|it's|don't|i'm)(?![\\p{L}'])")


internal fun subtitleScriptOf(cues: List<Cue>): SubScript {
    val lines = cues.flatMap { it.text.lines() }.filter { l -> l.any(Char::isLetter) }
    if (lines.size < 10) return if (lines.count(::isChineseLine) * 2 > lines.size) SubScript.Chinese else SubScript.Unknown
    if (lines.count(::isChineseLine) * 4 >= lines.size) return SubScript.Chinese
    val latin = lines.count { l -> l.none { it.isLetter() && it.code > 0x24f } }
    return if (latin * 10 >= lines.size * 6 && lines.count(ENGLISH::containsMatchIn) * 10 >= lines.size) SubScript.English else SubScript.Foreign
}
