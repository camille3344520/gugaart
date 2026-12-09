package com.gugaart.ui.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs

/*
 * 弹幕的画报默认值（用户 2026-11-15：「默认设置显示区域10% 150%字体大小」）。
 *
 * 区域和字号存在上游的 `gugu.settings.v1`（`danmaku.render.area` / `fontScale`），键名和含义都不动，上游的默认是 0.6 / 1.0。
 * 画报不改上游的默认，只在第一次启动时看一眼：这两个值还是上游的默认（= 没存过，或者存的就是 0.6 / 1.0）就写成画报的默认，
 * 然后在自己的键里记一笔 `danmakuSeeded`，以后用户怎么改都不再动。
 *
 * 电视另外两项（主理人 2026-12-05，TCL 实测后定的）：不透明度 100 %、样式「描边」（`danmaku.render.opacity` / `style`，
 * 上游默认 0.85 / 「阴影」）。上游的「阴影」每条弹幕每帧画两遍带模糊的字，不透明度不满还要多一个离屏层；在 TCL（Mali-G52）上
 * 渲染线程从 32 % 降到约 22 %，每 5 秒没赶上时限的帧从 20 降到 11（docs/decisions.md「弹幕默认值」）。手机 / 电脑不变。
 */
object DanmakuDefaults {
    /** 画报的默认：显示区域 10 %（占弹幕那一格的高）、字号 150 %。 */
    const val AREA = 0.1
    const val FONT_SCALE = 1.5

    /** 电视的默认：不透明度 100 %、样式「描边」（上游 `DanmakuEffect.Outline` 的 id）。 */
    const val TV_OPACITY = 1.0
    const val TV_STYLE = "outline"

    /** 上游的默认（`DanmakuRenderPrefs`）。上游不存 `style` 时 = 「阴影」。 */
    const val UPSTREAM_AREA = 0.6
    const val UPSTREAM_FONT_SCALE = 1.0
    const val UPSTREAM_OPACITY = 0.85
    const val UPSTREAM_STYLE = "shadow"

    private fun untouched(v: JsonElement?, upstream: Double): Boolean {
        if (v == null) return true
        val d = (v as? JsonPrimitive)?.doubleOrNull ?: return false
        return abs(d - upstream) < 1e-9
    }

    private fun untouched(v: JsonElement?, upstream: String): Boolean {
        if (v == null) return true
        val p = v as? JsonPrimitive ?: return false
        return p.isString && p.content == upstream
    }

    /**
     * 第一次启动时要写回去的 `render` 那一块；什么都不用改 = null。[stored] = 现在存着的 `danmaku.render`（没有 = null）；
     * [tv] = 电视版（再加不透明度 / 样式两项）。只动还是上游默认的那一项；别的键（不认识的也算）原样留着。
     */
    fun seed(stored: JsonObject?, tv: Boolean = false): JsonObject? {
        val cur = stored ?: JsonObject(emptyMap())
        val next = cur.toMutableMap()
        if (untouched(cur["area"], UPSTREAM_AREA)) next["area"] = JsonPrimitive(AREA)
        if (untouched(cur["fontScale"], UPSTREAM_FONT_SCALE)) next["fontScale"] = JsonPrimitive(FONT_SCALE)
        if (tv) {
            if (untouched(cur["opacity"], UPSTREAM_OPACITY)) next["opacity"] = JsonPrimitive(TV_OPACITY)
            if (untouched(cur["style"], UPSTREAM_STYLE)) next["style"] = JsonPrimitive(TV_STYLE)
        }
        return if (next == cur) null else JsonObject(next)
    }
}
