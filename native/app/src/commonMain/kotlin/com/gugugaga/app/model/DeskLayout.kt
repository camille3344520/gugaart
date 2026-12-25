package com.gugugaga.app.model

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt


















enum class DeskRow { Poster, Wide, Library }


const val DESK_PAGE_PAD: Double = 40.0


const val DESK_GAP: Double = 18.0


fun deskPagePad(windowWidth: Double): Double = (windowWidth * 0.028).roundToInt().coerceIn(32, 72).toDouble()


fun deskGap(windowWidth: Double): Double = (windowWidth * 0.0125).roundToInt().coerceIn(16, 32).toDouble()


fun deskMinCard(row: DeskRow, windowWidth: Double): Double = when (row) {
    DeskRow.Poster -> (windowWidth * 0.14).coerceIn(240.0, 400.0)
    DeskRow.Wide, DeskRow.Library -> (windowWidth * 0.21).coerceIn(340.0, 600.0)
}






fun deskCardsPerRow(row: DeskRow, windowWidth: Double): Double {
    val pad = deskPagePad(windowWidth)
    val gap = deskGap(windowWidth)
    val minCard = deskMinCard(row, windowWidth)
    val cols = floor((windowWidth - 2 * pad + gap) / (minCard + gap)).toInt().coerceIn(3, 10)
    if (row == DeskRow.Poster) return cols.toDouble()

    val content = windowWidth - 2 * pad
    val leftover = content - (cols * minCard + (cols - 1) * gap)
    return if (leftover >= gap + minCard / 2) cols + 0.5 else cols.toDouble()
}





fun deskCardWidth(row: DeskRow, windowWidth: Double): Double {
    val content = (windowWidth - 2 * deskPagePad(windowWidth)).coerceAtLeast(320.0)
    val perRow = deskCardsPerRow(row, windowWidth)
    val gaps = ceil(perRow) - 1.0
    return ((content - gaps * deskGap(windowWidth)) / perRow).coerceAtLeast(96.0)
}


fun deskWallColumns(row: DeskRow, windowWidth: Double): Int = deskCardsPerRow(row, windowWidth).toInt().coerceAtLeast(1)







fun deskUiScale(widthDp: Double): Double = sqrt(widthDp / 1440.0).coerceIn(1.0, 1.5)












fun deskPlayerScale(layoutWidthDp: Double): Double = sqrt(layoutWidthDp / 1440.0).coerceIn(0.8, 1.0)


fun deskHeroHeight(windowHeight: Double): Double = (windowHeight * 0.62).coerceAtLeast(320.0)


const val DESK_LOGO_MAX: Double = 520.0


const val DESK_PLAY_PILL_H: Double = 44.0


const val DESK_CLUSTER_GAP: Double = 20.0