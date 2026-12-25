package com.gugugaga.app.nav














val GO_LETTERS: Map<String, NavKey> = linkedMapOf("h" to NavKeys.HOME, "f" to NavKeys.FAVORITES, "r" to NavKeys.HISTORY, "s" to NavKeys.SETTINGS)


const val CHORD_MS = 1500L


data class KeyLike(
    val key: String,
    val ctrlKey: Boolean = false,
    val metaKey: Boolean = false,
    val altKey: Boolean = false,
    val shiftKey: Boolean = false,
    val repeat: Boolean = false,
    val defaultPrevented: Boolean = false,
    val isComposing: Boolean = false,
)


data class TargetLike(
    val tagName: String? = null,
    val isContentEditable: Boolean = false,
    val type: String? = null,
    val role: String? = null,
)

private val TEXT_INPUTS = setOf("text", "search", "email", "password", "url", "tel", "number", "")


fun isTypingTarget(t: TargetLike?): Boolean {
    if (t == null) return false
    if (t.isContentEditable) return true
    val tag = (t.tagName ?: "").uppercase()
    if (tag == "TEXTAREA" || tag == "SELECT") return true
    if (tag == "INPUT") return (t.type ?: "").lowercase() in TEXT_INPUTS
    return t.role == "textbox" || t.role == "searchbox" || t.role == "combobox"
}

sealed interface ShortcutAction {
    data object Search : ShortcutAction
    data class Goto(val key: NavKey) : ShortcutAction
}

data class ShortcutResult(
    val action: ShortcutAction? = null,

    val armed: Boolean = false,

    val consume: Boolean = false,
)

private val DIGIT = Regex("^[1-9]$")





fun resolveShortcut(e: KeyLike, target: TargetLike?, armed: Boolean, libraryKeys: List<NavKey> = emptyList()): ShortcutResult {
    val none = ShortcutResult()
    if (e.defaultPrevented || e.isComposing) return none
    val typing = isTypingTarget(target)
    val key = if (e.key.length == 1) e.key.lowercase() else e.key


    if ((e.ctrlKey || e.metaKey) && !e.altKey && !e.shiftKey && key == "k") return ShortcutResult(ShortcutAction.Search, armed = false, consume = true)

    if (e.ctrlKey || e.metaKey || e.altKey) return none
    if (typing) return none

    if (key == "/") return ShortcutResult(ShortcutAction.Search, armed = false, consume = true)

    if (armed) {
        if (e.repeat || e.key == "Shift") return none.copy(armed = true)
        GO_LETTERS[key]?.let { return ShortcutResult(ShortcutAction.Goto(it), armed = false, consume = true) }
        if (DIGIT.matches(key)) {
            val lib = libraryKeys.getOrNull(key.toInt() - 1)
            return if (lib != null) ShortcutResult(ShortcutAction.Goto(lib), armed = false, consume = true) else none
        }
        return none
    }
    if (key == "g" && !e.shiftKey && !e.repeat) return ShortcutResult(null, armed = true, consume = false)
    return none
}


fun shortcutHint(key: NavKey, libraryKeys: List<NavKey> = emptyList()): String? {
    if (key == NavKeys.SEARCH) return "/"
    for ((letter, nav) in GO_LETTERS) if (nav == key) return "G ${letter.uppercase()}"
    val i = libraryKeys.indexOf(key)
    return if (i in 0..8) "G ${i + 1}" else null
}
