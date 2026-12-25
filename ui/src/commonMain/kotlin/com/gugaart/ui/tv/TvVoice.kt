package com.gugaart.ui.tv






object TvVoice {
    var host: (suspend () -> String?)? = null
}





fun tvVoiceQuery(text: String?): String? {
    val kept = text.orEmpty().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("")
    val q = kept.trim().replace(Regex(" +"), " ").uppercase().take(TvSearchSpec.MAX_QUERY).trimEnd()
    return q.takeIf { it.isNotEmpty() }
}
