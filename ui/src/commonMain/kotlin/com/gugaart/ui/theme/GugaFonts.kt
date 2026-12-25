package com.gugaart.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.gugaart.ui.res.Res
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi





internal expect fun platformFont(identity: String, bytes: ByteArray, weight: FontWeight, style: FontStyle, variable: Boolean): Font?











object GugaFonts {
    const val DIR = "files/fonts"
    const val VARIABLE = "NotoSerifSC-VF.ttf"
    const val NUMERAL = "Numeral-Italic.ttf"


    val WEIGHTS = listOf(FontWeight.Normal, FontWeight.SemiBold, FontWeight.Black)


    val STATIC = mapOf(FontWeight.Normal to "NotoSerifSC-Regular", FontWeight.SemiBold to "NotoSerifSC-SemiBold", FontWeight.Black to "NotoSerifSC-Black")


    var song: FontFamily by mutableStateOf(FontFamily.Serif)
        private set


    var numeral: FontFamily by mutableStateOf(FontFamily.Serif)
        private set


    val screen: FontFamily = FontFamily.SansSerif


    var bundled: Boolean by mutableStateOf(false)
        private set

    private val lock = Mutex()
    private var tried = false





    fun songWeight(asked: FontWeight): FontWeight = if (bundled) snap(asked) else asked

    fun snap(asked: FontWeight): FontWeight = when {
        asked.weight <= 450 -> FontWeight.Normal
        asked.weight <= 750 -> FontWeight.SemiBold
        else -> FontWeight.Black
    }


    fun candidates(w: FontWeight): List<String> {
        val base = STATIC.getValue(w)
        return listOf("NotoSerifSC-${w.weight}-subset.ttf", "$base.ttf", "$base.otf")
    }


    fun plan(has: (String) -> Boolean): List<Triple<String, FontWeight, Boolean>> {
        val out = ArrayList<Triple<String, FontWeight, Boolean>>()
        for (w in WEIGHTS) {
            val file = candidates(w).firstOrNull(has) ?: continue
            out += Triple(file, w, false)
        }
        if (out.isEmpty() && has(VARIABLE)) return WEIGHTS.map { Triple(VARIABLE, it, true) }

        if (out.isNotEmpty() && out.none { it.second == FontWeight.Normal }) {
            out.firstOrNull { it.second == FontWeight.SemiBold }?.let { out.add(0, Triple(it.first, FontWeight.Normal, false)) }
        }
        return out
    }


    suspend fun ensureLoaded() = lock.withLock {
        if (tried) return@withLock
        tried = true
        val (songFamily, numeralFamily) = resolve(::bundledBytes)
        if (songFamily != null) {
            song = songFamily
            bundled = true
        }
        numeralFamily?.let { numeral = it }
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun bundledBytes(name: String): ByteArray? = Res.readBytes("$DIR/$name")






    internal suspend fun resolve(read: suspend (String) -> ByteArray?): Pair<FontFamily?, FontFamily?> = withContext(Dispatchers.Default) {
        val cache = HashMap<String, ByteArray?>()
        suspend fun bytes(name: String): ByteArray? = cache.getOrPut(name) {
            try {
                read(name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
        val present = HashSet<String>()

        for (w in WEIGHTS) candidates(w).firstOrNull { bytes(it) != null }?.let { present += it }
        if (present.isEmpty() && bytes(VARIABLE) != null) present += VARIABLE
        val fonts = plan { it in present }.mapNotNull { (file, weight, variable) ->
            bytes(file)?.let { platformFont("guga-song-$file-${weight.weight}", it, weight, FontStyle.Normal, variable) }
        }
        val num = bytes(NUMERAL)?.let { platformFont("guga-numeral", it, FontWeight.Normal, FontStyle.Italic, false) }?.let { FontFamily(it) }
        (if (fonts.isNotEmpty()) FontFamily(fonts) else null) to num
    }
}
