package com.gugugaga.nativeapp.player









object HdrGuard {

    const val TRANSFER_PQ = 6


    const val TRANSFER_HLG = 7









    fun needsToneMappedEngine(colorTransfer: Int, hdrDisplay: Collection<Int>): Boolean = when (colorTransfer) {
        TRANSFER_PQ -> HdrTypes.HDR10 !in hdrDisplay
        TRANSFER_HLG -> HdrTypes.HLG !in hdrDisplay
        else -> false
    }






    fun shouldHandOver(colorTransfer: Int, hdrDisplay: Collection<Int>, alreadyReported: Boolean): Boolean =
        !alreadyReported && needsToneMappedEngine(colorTransfer, hdrDisplay)
}









object SubtitleStyleSpec {

    const val EDGE_OUTLINE = 1


    const val FOREGROUND = 0xFFFFFFFF.toInt()
    const val EDGE_COLOR = 0xFF000000.toInt()
    const val TRANSPARENT = 0x00000000

    data class Spec(val foreground: Int, val background: Int, val window: Int, val edgeType: Int, val edgeColor: Int)


    const val EDGE_NONE = 0
    const val EDGE_DROP_SHADOW = 2


    fun edgeType(outline: Double, shadow: Boolean): Int = when {
        outline.isFinite() && outline > 0.01 -> EDGE_OUTLINE
        shadow -> EDGE_DROP_SHADOW
        else -> EDGE_NONE
    }


    fun gray(brightness: Double): Int {
        val g = com.gugugaga.app.player.subtitleGray(brightness)
        return (0xFF shl 24) or (g shl 16) or (g shl 8) or g
    }


    fun scale(scale: Double): Float = (scale.takeIf { it.isFinite() } ?: 1.0).coerceIn(0.3, 3.0).toFloat()


    fun from(background: Int? = null, foreground: Int? = null): Spec = Spec(
        foreground = foreground ?: FOREGROUND,
        background = background ?: TRANSPARENT,
        window = TRANSPARENT,
        edgeType = EDGE_OUTLINE,
        edgeColor = EDGE_COLOR,
    )
}