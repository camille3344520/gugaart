package com.gugaart.ui.data

import com.gugugaga.danmaku.settings.DanmakuFont


class FontChoice(val key: String, val label: String, val note: String?, val selected: Boolean, val pick: () -> Unit)





fun subtitleFontChoices(
    current: String,
    imported: ImportedFontState,
    states: Map<StyleFont, FontFileState>,
    set: (String) -> Unit,
    prefetch: (StyleFont) -> Unit,
): List<FontChoice> =
    StyleFont.entries.map { f ->
        FontChoice(f.id, f.label, fontNote(f, states[f]), current == f.id) {
            set(f.id)
            if (f.downloadBytes > 0) prefetch(f)
        }
    } + imported.fonts.map { f ->
        val key = IMPORTED_PREFIX + f.id
        FontChoice(key, f.name, "导入", current == key) { set(key) }
    }






fun danmakuFontChoices(
    upstream: DanmakuFont,
    extra: String?,
    imported: ImportedFontState,
    states: Map<StyleFont, FontFileState>,
    setUpstream: (DanmakuFont) -> Unit,
    setExtra: (String?) -> Unit,
    selectImported: (String?) -> Unit,
    prefetch: (StyleFont) -> Unit,
): List<FontChoice> {
    val extraFont = StyleFont.of(extra)?.takeIf { it.danmaku == null }
    return imported.fonts.map { f ->
        FontChoice(IMPORTED_PREFIX + f.id, f.name, "导入", imported.selected == f.id) {
            setExtra(null)
            selectImported(f.id)
        }
    } + StyleFont.entries.map { f ->
        val on = imported.selected == null && if (extraFont != null) f == extraFont else f.danmaku == upstream
        FontChoice(f.id, f.label, fontNote(f, states[f]), on) {
            selectImported(null)
            if (f.danmaku != null) {
                setExtra(null)
                setUpstream(f.danmaku)
            } else {
                setExtra(f.id)
                if (f.downloadBytes > 0) prefetch(f)
            }
        }
    }
}


fun List<FontChoice>.currentLabel(): String = (firstOrNull { it.selected } ?: firstOrNull())?.label.orEmpty()
