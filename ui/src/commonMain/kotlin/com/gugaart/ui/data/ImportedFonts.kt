package com.gugaart.ui.data

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import com.gugugaga.app.platform.LocalStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put










data class ImportedFont(

    val id: String,

    val name: String,

    val path: String,
)



class PickedFont(val fileName: String, val bytes: ByteArray, val tooLarge: Boolean = false)





class FontImportHost(

    val pick: suspend () -> PickedFont?,

    val write: (fileName: String, bytes: ByteArray) -> String,

    val delete: (path: String) -> Unit,

    val exists: (path: String) -> Boolean,

    val canPick: Boolean = true,

    val pickSubtitle: (suspend () -> PickedFont?)? = null,
)

val LocalFontImport = staticCompositionLocalOf<FontImportHost?> { null }


enum class FontImportError(val text: String) {
    NotAFont("仅支持 ttf / otf 字体"),
    TooLarge("字体超过 40 MB"),
    Duplicate("字体已导入"),
    WriteFailed("保存失败"),
}

class ImportedFontState(val fonts: List<ImportedFont> = emptyList(), val selected: String? = null) {
    val current: ImportedFont? get() = fonts.firstOrNull { it.id == selected }
}

class ImportedFontStore(private val local: LocalStore, private val host: FontImportHost?) {
    private val _state = MutableStateFlow(load())
    val state: StateFlow<ImportedFontState> = _state


    val canImport: Boolean get() = host?.canPick == true

    private fun load(): ImportedFontState {
        val parsed = decode(local.get(KEY))

        val alive = if (host == null) parsed.fonts else parsed.fonts.filter { host.exists(it.path) }
        return ImportedFontState(alive, parsed.selected?.takeIf { id -> alive.any { it.id == id } })
    }

    private fun save(next: ImportedFontState) {
        local.set(KEY, encode(next))
        _state.value = next
    }


    fun import(picked: PickedFont): FontImportError? {
        val h = host ?: return FontImportError.WriteFailed
        if (picked.tooLarge) return FontImportError.TooLarge
        fontFileProblem(picked.bytes)?.let { return it }
        val id = fontId(picked.bytes)
        if (_state.value.fonts.any { it.id == id }) return FontImportError.Duplicate
        val ext = if (isOpenTypeCff(picked.bytes)) "otf" else "ttf"
        val path = try {
            h.write("$id.$ext", picked.bytes)
        } catch (_: Exception) {
            return FontImportError.WriteFailed
        }
        val font = ImportedFont(id, fontDisplayName(picked.fileName), path)
        save(ImportedFontState(_state.value.fonts + font, id))
        return null
    }


    fun select(id: String?) = save(ImportedFontState(_state.value.fonts, id?.takeIf { want -> _state.value.fonts.any { it.id == want } }))

    fun remove(id: String) {
        val font = _state.value.fonts.firstOrNull { it.id == id } ?: return
        runCatching { host?.delete(font.path) }
        save(ImportedFontState(_state.value.fonts - font, _state.value.selected.takeIf { it != id }))
    }

    companion object {
        private var shared: Triple<LocalStore, FontImportHost?, ImportedFontStore>? = null


        fun of(local: LocalStore, host: FontImportHost?): ImportedFontStore {
            shared?.let { (l, h, s) -> if (l === local && h === host) return s }
            return ImportedFontStore(local, host).also { shared = Triple(local, host, it) }
        }

        const val KEY = "gugaart.danmakuFonts.v1"
        const val MAX_BYTES = 40L * 1024 * 1024





        const val rendererReady = true

        fun encode(s: ImportedFontState): String = buildJsonObject {
            put("fonts", buildJsonArray {
                for (f in s.fonts) add(buildJsonObject { put("id", f.id); put("name", f.name); put("path", f.path) })
            })
            s.selected?.let { put("selected", it) }
        }.toString()

        fun decode(raw: String?): ImportedFontState {
            val o = GugaPrefs.parseObject(raw) ?: return ImportedFontState()
            val fonts = (o["fonts"] as? JsonArray).orEmpty().mapNotNull { e ->
                val f = e as? JsonObject ?: return@mapNotNull null
                fun str(k: String) = (f[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }
                ImportedFont(str("id") ?: return@mapNotNull null, str("name") ?: return@mapNotNull null, str("path") ?: return@mapNotNull null)
            }
            val selected = (o["selected"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            return ImportedFontState(fonts, selected?.takeIf { id -> fonts.any { it.id == id } })
        }
    }
}


fun fontFileProblem(bytes: ByteArray): FontImportError? {
    if (bytes.size.toLong() > ImportedFontStore.MAX_BYTES) return FontImportError.TooLarge
    if (bytes.size < 12) return FontImportError.NotAFont
    val tag = CharArray(4) { (bytes[it].toInt() and 0xFF).toChar() }.concatToString()
    val trueType = bytes[0].toInt() == 0 && bytes[1].toInt() == 1 && bytes[2].toInt() == 0 && bytes[3].toInt() == 0
    return if (trueType || tag == "true" || tag == "OTTO") null else FontImportError.NotAFont
}

fun isOpenTypeCff(bytes: ByteArray): Boolean = bytes.size >= 4 && bytes[0].toInt().toChar() == 'O' && bytes[1].toInt().toChar() == 'T' && bytes[2].toInt().toChar() == 'T' && bytes[3].toInt().toChar() == 'O'


fun fontId(bytes: ByteArray): String {
    var h = -0x340d631b7bdddcdbL
    for (b in bytes) {
        h = h xor (b.toLong() and 0xFF)
        h *= 0x100000001b3L
    }
    return "f" + h.toULong().toString(16).padStart(16, '0')
}


fun fontDisplayName(fileName: String): String {
    val base = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim()
    return base.ifEmpty { "导入的字体" }.take(40)
}


expect fun fileFontFamily(path: String): FontFamily?


expect fun readFontFile(path: String): ByteArray?
