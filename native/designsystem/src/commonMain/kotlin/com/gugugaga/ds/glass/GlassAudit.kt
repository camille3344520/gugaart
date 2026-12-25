package com.gugugaga.ds.glass

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow









enum class GlassSource { PageContent, SceneBackdrop, VideoSample, None }






data class GlassAuditRecord(
    val rect: Rect,
    val visible: Rect,
    val material: String,
    val backend: GlassBackend,
    val source: GlassSource,
    val inPage: Boolean,
    val pageSources: Int,
    val insideSource: Boolean,
) {
    override fun toString(): String =
        "glass $material @ (${rect.left.toInt()},${rect.top.toInt()} ${rect.width.toInt()}x${rect.height.toInt()}) backend=$backend source=$source" +
            (if (inPage) " page sources=$pageSources" else " chrome") + (if (insideSource) " INSIDE A CONTENT SOURCE" else "")
}






object GlassAudit {
    @kotlin.concurrent.Volatile
    var enabled: Boolean = false

    internal val slots = LinkedHashSet<AuditSlot>()


    fun records(): List<GlassAuditRecord> = slots.toList().mapNotNull { it.record() }


    fun visibleRecords(): List<GlassAuditRecord> = records().filter { it.visible.width >= 1f && it.visible.height >= 1f }

    fun clear() = slots.clear()
}

internal class AuditSlot {
    var coords: LayoutCoordinates? = null
    var material: String = "?"
    var backend: GlassBackend = GlassBackend.Plates
    var source: () -> GlassSource = { GlassSource.None }
    var sources: GlassSources? = null
    var self: GlassSelf? = null

    fun record(): GlassAuditRecord? {
        val c = coords ?: return null
        if (!c.isAttached) return null
        val p = c.positionInWindow()
        val rect = Rect(p, Size(c.size.width.toFloat(), c.size.height.toFloat()))
        val vis = c.boundsInWindow()
        val src = sources
        val n = if (src != null) countPageSources(src, c, self) else 0
        return GlassAuditRecord(
            rect = rect,
            visible = if (vis.width > 0f && vis.height > 0f) vis else Rect(Offset.Zero, Size.Zero),
            material = material,
            backend = backend,
            source = source(),
            inPage = src != null,
            pageSources = n,
            insideSource = self?.inside?.isNotEmpty() == true,
        )
    }
}
