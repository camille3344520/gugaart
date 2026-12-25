package com.gugaart.ui.data







data class Framing(

    val x: Float,

    val y: Float,

    val shiftDown: Float = 0f,

    val captionDown: Float = 0f,
) {
    companion object {
        val DEFAULT = Framing(0.5f, 1f / 3f)


        val OVERRIDES: Map<String, Framing> = mapOf(

            "49118" to Framing(0.5f, 0.2f, shiftDown = 0.06f),

            "56342" to Framing(0.5f, 0.3f, captionDown = 0.35f),
        )

        fun of(itemId: String?, overrides: Map<String, Framing> = OVERRIDES): Framing = itemId?.let { overrides[it] } ?: DEFAULT
    }





    fun cover(imageW: Float, imageH: Float, boxW: Float, boxH: Float): Triple<Float, Float, Float> {
        if (imageW <= 0f || imageH <= 0f || boxW <= 0f || boxH <= 0f) return Triple(1f, 0f, 0f)
        val scale = maxOf(boxW / imageW, boxH / imageH)
        val w = imageW * scale
        val h = imageH * scale
        val left = -(w - boxW) * x.coerceIn(0f, 1f)
        val top = (-(h - boxH) * y.coerceIn(0f, 1f) + boxH * shiftDown).coerceAtMost(boxH * shiftDown)
        return Triple(scale, left, top)
    }
}
