package com.gugugaga.app.glasslab






data class CcRect(val x: Float, val y: Float, val w: Float, val h: Float, val r: Float)

private fun circle(cx: Float, cy: Float, d: Float) = CcRect(cx - d / 2f, cy - d / 2f, d, d, d / 2f)

object CcLayout {
    const val STAGE_W = 337f
    const val STAGE_H = 672f
    val dark = CcRect(16f, 31f, 164f, 167f, 24f)
    val wifi = CcRect(30.5f, 35f, 141f, 64f, 32f)
    val bt = CcRect(30.5f, 111f, 141f, 64f, 32f)
    val media = CcRect(182.5f, 35f, 141f, 140f, 29.5f)
    val airdrop = CcRect(30.5f, 187f, 141f, 63.5f, 31.75f)
    val stage1 = circle(214.75f, 218.75f, 65f)
    val windows = circle(290.75f, 218.75f, 64.5f)
    val contrast = circle(62.75f, 295.25f, 64.5f)
    val off = circle(138.75f, 294.75f, 64.5f)
    val focus = CcRect(182.5f, 263f, 141f, 64f, 32f)
    val stage2 = circle(62.75f, 370.75f, 64.5f)
    val liquid = circle(138.75f, 370.75f, 64f)
    val display = CcRect(30.5f, 415f, 293f, 64f, 22f)
    val sound = CcRect(30.5f, 491f, 293.5f, 64f, 22f)
    val edit = CcRect(142.5f, 571f, 69f, 24f, 12f)
}
