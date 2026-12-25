package com.gugugaga.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.gugugaga.ds.theme.GuguTheme
import kotlin.math.max







@Composable
fun CardGrid(
    modifier: Modifier = Modifier,
    minCell: Dp = GuguTheme.dimens.posterW,
    fixedColumns: Int? = null,
    gap: Dp = GuguTheme.dimens.wallGap,
    gapY: Dp = GuguTheme.dimens.wallGapY,
    verticalPadding: Dp = GuguTheme.dimens.r(0.5f),
    stretchRows: Boolean = false,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier.padding(vertical = verticalPadding)) { measurables, cons ->
        val w = cons.maxWidth
        val g = gap.roundToPx()
        val gy = gapY.roundToPx()
        val cols = fixedColumns ?: max(1, (w + g) / (minCell.roundToPx() + g))
        val cell = (w - g * (cols - 1)) / cols

        val rowHeights = if (stretchRows) measurables.chunked(cols).map { r -> r.maxOf { it.maxIntrinsicHeight(cell) } } else null
        val placeables = measurables.mapIndexed { i, m -> m.measure(Constraints(minWidth = cell, maxWidth = cell, minHeight = rowHeights?.get(i / cols) ?: 0)) }
        val rows = placeables.chunked(cols)
        val heights = rows.map { r -> r.maxOf { it.height } }
        val total = heights.sum() + gy * (rows.size - 1).coerceAtLeast(0)
        layout(w, total) {
            var y = 0
            rows.forEachIndexed { ri, r ->
                r.forEachIndexed { ci, p -> p.place(ci * (cell + g), y) }
                y += heights[ri] + gy
            }
        }
    }
}
