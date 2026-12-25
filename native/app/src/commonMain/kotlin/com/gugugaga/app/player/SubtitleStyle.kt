package com.gugugaga.app.player

import kotlin.math.roundToInt









data class SubtitleStyle(

    val scale: Double = 1.0,
    val bold: Boolean = false,

    val fontFamily: String? = null,

    val fontFile: String? = null,

    val fontsDir: String? = null,

    val outline: Double = 1.0,

    val shadow: Boolean = false,

    val marginY: Double? = null,

    val overrideAss: Boolean = false,





    val brightness: Double = 1.0,
) {
    val isDefault: Boolean get() = this == SubtitleStyle()
}


fun subtitleGray(brightness: Double): Int = ((brightness.takeIf { it.isFinite() } ?: 1.0).coerceIn(0.3, 1.0) * 255).roundToInt()


fun subtitleColorHex(brightness: Double): String {
    val g = subtitleGray(brightness).toString(16).uppercase().padStart(2, '0')
    return "#$g$g$g"
}






fun interface SubtitleStyleControl {
    fun set(style: SubtitleStyle)
}






data class MpvSubBase(
    val font: String,

    val fontsDir: String?,
    val outline: Double = 1.65,
    val marginY: Int = 34,
)


val MPV_SUB_DEFAULT_QUERIES: List<String> = listOf(
    "option-info/sub-outline-size/default-value",
    "option-info/sub-border-size/default-value",
    "option-info/sub-margin-y/default-value",
)


fun mpvSubBase(font: String, fontsDir: String?, answers: Map<String, String?>): MpvSubBase {
    val outline = (answers[MPV_SUB_DEFAULT_QUERIES[0]] ?: answers[MPV_SUB_DEFAULT_QUERIES[1]])?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
    val margin = answers[MPV_SUB_DEFAULT_QUERIES[2]]?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }?.roundToInt()
    val d = MpvSubBase(font, fontsDir)
    return d.copy(outline = outline ?: d.outline, marginY = margin ?: d.marginY)
}












fun mpvSubtitleProperties(style: SubtitleStyle, base: MpvSubBase, previous: SubtitleStyle? = null): List<Pair<String, String>> {
    val scale = style.scale.takeIf { it.isFinite() }?.coerceIn(0.3, 3.0) ?: 1.0
    val outline = style.outline.takeIf { it.isFinite() }?.coerceIn(0.0, 3.0) ?: 1.0
    val margin = style.marginY?.takeIf { it.isFinite() }?.let { (it.coerceIn(0.0, 0.5) * 720).roundToInt().coerceIn(0, 600) } ?: base.marginY
    val dir = (style.fontsDir ?: base.fontsDir ?: "").replace('\\', '/')
    val rescan = dir.isNotEmpty() && (previous == null || previous.fontFile != style.fontFile || previous.fontFamily != style.fontFamily)
    return listOfNotNull(
        ("sub-fonts-dir" to "").takeIf { rescan },
        "sub-fonts-dir" to dir,
        "sub-font" to (style.fontFamily ?: base.font),
        "sub-bold" to if (style.bold) "yes" else "no",
        "sub-scale" to num(scale),
        "sub-border-size" to num(base.outline * outline),
        "sub-shadow-offset" to if (style.shadow) num((base.outline * 1.2).coerceAtLeast(1.0)) else "0",
        "sub-margin-y" to margin.toString(),
        "sub-ass-override" to if (style.overrideAss) "force" else "scale",
        "sub-color" to subtitleColorHex(style.brightness),
    )
}







fun vlcSubtitleOptions(style: SubtitleStyle): List<String> {
    if (style.isDefault) return emptyList()
    val scale = style.scale.takeIf { it.isFinite() }?.coerceIn(0.3, 3.0) ?: 1.0
    val outline = style.outline.takeIf { it.isFinite() }?.coerceIn(0.0, 3.0) ?: 1.0
    return listOfNotNull(
        "--sub-text-scale=${(scale * 100).roundToInt().coerceIn(10, 500)}",
        if (style.bold) "--freetype-bold" else null,

        "--freetype-outline-thickness=${when {
            outline <= 0.01 -> 0
            outline < 0.75 -> 2
            outline <= 1.25 -> 4
            else -> 6
        }}",
        "--freetype-shadow-opacity=${if (style.shadow) 128 else 0}",
        subtitleGray(style.brightness).takeIf { it < 255 }?.let { g -> "--freetype-color=${(g shl 16) or (g shl 8) or g}" },
    )
}

private fun num(v: Double): String {
    val r = (v * 1000).roundToInt() / 1000.0
    return if (r == r.toLong().toDouble()) r.toLong().toString() else r.toString()
}
