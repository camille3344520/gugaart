package com.gugaart.ui.player

import com.gugaart.ui.data.FontImportHost
import com.gugaart.ui.data.fontId
import com.gugaart.ui.res.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi











enum class ShaderPreset(val id: String, val label: String, val note: String?, val files: List<String>) {
    Off("off", "关", null, emptyList()),
    Anime4kA(
        "anime4k-a", "Anime4K 模式 A", "GPU 占用较高",
        listOf(
            "Anime4K/Anime4K_Clamp_Highlights.glsl",
            "Anime4K/Anime4K_Restore_CNN_VL.glsl",
            "Anime4K/Anime4K_Upscale_CNN_x2_VL.glsl",
            "Anime4K/Anime4K_AutoDownscalePre_x2.glsl",
            "Anime4K/Anime4K_AutoDownscalePre_x4.glsl",
            "Anime4K/Anime4K_Upscale_CNN_x2_M.glsl",
        ),
    ),
    Anime4kB(
        "anime4k-b", "Anime4K 模式 B", "GPU 占用较高",
        listOf(
            "Anime4K/Anime4K_Clamp_Highlights.glsl",
            "Anime4K/Anime4K_Restore_CNN_Soft_VL.glsl",
            "Anime4K/Anime4K_Upscale_CNN_x2_VL.glsl",
            "Anime4K/Anime4K_AutoDownscalePre_x2.glsl",
            "Anime4K/Anime4K_AutoDownscalePre_x4.glsl",
            "Anime4K/Anime4K_Upscale_CNN_x2_M.glsl",
        ),
    ),
    Anime4kC(
        "anime4k-c", "Anime4K 模式 C", "GPU 占用较高",
        listOf(
            "Anime4K/Anime4K_Clamp_Highlights.glsl",
            "Anime4K/Anime4K_Upscale_Denoise_CNN_x2_VL.glsl",
            "Anime4K/Anime4K_AutoDownscalePre_x2.glsl",
            "Anime4K/Anime4K_AutoDownscalePre_x4.glsl",
            "Anime4K/Anime4K_Upscale_CNN_x2_M.glsl",
        ),
    ),
    Fsr("fsr", "FSR", null, listOf("FSR/FSR.glsl"));

    companion object {
        fun of(id: String?): ShaderPreset = entries.firstOrNull { it.id == id } ?: Off
    }
}


const val SHADER_RES_DIR = "files/shaders"


fun shaderEntryVisible(engineHasShaders: Boolean, canWriteFiles: Boolean): Boolean = engineHasShaders && canWriteFiles


fun shaderFileName(bytes: ByteArray): String = "shader-" + fontId(bytes) + ".glsl"


private val shaderCache = mutableMapOf<String, String>()





@OptIn(ExperimentalResourceApi::class)
suspend fun extractShaders(preset: ShaderPreset, host: FontImportHost?): List<String> {
    if (preset == ShaderPreset.Off || host == null) return emptyList()
    val out = ArrayList<String>(preset.files.size)
    for (rel in preset.files) {
        val path = try {
            val bytes = Res.readBytes("$SHADER_RES_DIR/$rel")
            val name = shaderFileName(bytes)
            val cached = shaderCache[name]
            if (cached != null && host.exists(cached)) cached
            else host.write(name, bytes).also { shaderCache[name] = it }
        } catch (_: Exception) {
            return emptyList()
        }
        out += path
    }
    return out
}
