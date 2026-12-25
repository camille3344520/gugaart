package com.gugugaga.app.player

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.gugugaga.core.BaseItemDto
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.flow.StateFlow










@Immutable
class DanmakuHost(
    val itemId: String,
    val item: BaseItemDto?,
    val clock: StateFlow<PlayerClock>,
    val holding: State<Boolean>,
    val enabled: Boolean,
    val durationMs: State<Double>,
    val uiMode: UiMode,
)





@Immutable
class HeatStripHost(
    val durationMs: Double,
    val positionMs: State<Double>,
    val expanded: Boolean,
    val enabled: Boolean,
    val onJump: (Double) -> Unit,
)


class HeatPeakHit(val timeMs: Double, val perMinute: Int)





interface HeatQuery {

    val hasPeaks: Boolean


    val reach: androidx.compose.ui.unit.Dp


    fun peakNear(ms: Double, toleranceMs: Double): HeatPeakHit?


    fun rateAt(ms: Double): Int?
}





@Immutable
class PlayerSlots(

    val danmaku: (@Composable (host: DanmakuHost, modifier: Modifier) -> Unit)? = null,

    val heatStrip: (@Composable (host: HeatStripHost, modifier: Modifier) -> Unit)? = null,





    val danmakuSettings: (@Composable ColumnScope.(close: () -> Unit, jumpToPeak: () -> Unit, openPicker: () -> Unit, openSettings: () -> Unit) -> Unit)? = null,

    val onOpenDanmakuSettings: (() -> Unit)? = null,

    val nextPeakAfter: ((positionMs: Double) -> Double?)? = null,

    val heatQuery: HeatQuery? = null,

    val danmakuPicker: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,

    val danmakuAsksChoice: (() -> Boolean)? = null,

    val danmakuStats: (() -> String?)? = null,




    val applyDanmakuHole: ((androidx.compose.ui.geometry.Rect?) -> Unit)? = null,

    val danmakuStatus: (() -> String?)? = null,




    val danmakuWarns: (() -> Boolean)? = null,
)

val LocalPlayerSlots = staticCompositionLocalOf { PlayerSlots() }
