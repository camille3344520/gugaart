package com.gugugaga.danmaku


data class DanmakuItem(
    val id: String,
    val timeMs: Long,
    val mode: DanmakuMode,

    val color: Int,
    val text: String,

    val size: Double? = null,
    val user: String? = null,
)


enum class DanmakuMode(val id: String) {
    Scroll("scroll"), Top("top"), Bottom("bottom");

    companion object {
        fun fromId(id: String): DanmakuMode? = entries.firstOrNull { it.id == id }
    }
}
