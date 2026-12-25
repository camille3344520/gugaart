package com.gugugaga.ds.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot






class ContrastProbe {
    data class Sample(val text: String, val bounds: Rect, val color: Color, val onGlass: Boolean)

    private class Tracked(val text: String, var color: Color, var onGlass: Boolean, var coords: LayoutCoordinates)

    private val tracked = LinkedHashMap<Any, Tracked>()


    fun record(key: Any, text: String, coords: LayoutCoordinates, color: Color, onGlass: Boolean) {
        val t = tracked[key]
        if (t == null) tracked[key] = Tracked(text, color, onGlass, coords) else { t.coords = coords; t.color = color; t.onGlass = onGlass }
    }


    var samples: List<Sample> = emptyList()
        private set

    fun resolve(): List<Sample> {
        samples = tracked.values.filter { it.coords.isAttached }.map { Sample(it.text, it.coords.boundsInRoot(), it.color, it.onGlass) }
        return samples
    }
}

val LocalContrastProbe = staticCompositionLocalOf<ContrastProbe?> { null }
val LocalHideContent = staticCompositionLocalOf { false }


val LocalOnGlass = compositionLocalOf { false }

internal val TransparentColor = Color.Transparent
