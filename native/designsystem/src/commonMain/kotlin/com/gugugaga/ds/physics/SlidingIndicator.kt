package com.gugugaga.ds.physics

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.GraphicsLayerScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max


















object IndicatorMath {





    fun proximity(distance: Float): Float {
        val t = 1f - ((abs(distance) - PressConfig.INDICATOR_PROXIMITY_NEAR) / PressConfig.INDICATOR_PROXIMITY_SPAN).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }





    fun magnification(lift: Float, proximity: Float): Float =
        1f + (PressConfig.TABBAR_CONTENT_SCALE - 1f) * lift.coerceIn(0f, 1f) * proximity.coerceIn(0f, 1f)


    fun solidAlpha(lift: Float): Float = (1f - lift / PressConfig.INDICATOR_PILL_FADE).coerceIn(0f, 1f)


    fun glassAlpha(lift: Float): Float = lift.coerceIn(0f, 1f)






    fun jellyScaleX(velocity: Float): Float {
        val v = abs(velocity).coerceAtMost(PressConfig.JELLY_MAX_V)
        return 1f - PressConfig.JELLY_SQUASH * v
    }


    fun jellyScaleY(velocity: Float): Float {
        val v = abs(velocity).coerceAtMost(PressConfig.JELLY_MAX_V)
        return 1f + PressConfig.JELLY_STRETCH * v
    }


    fun liftTarget(pressed: Boolean, position: Float, target: Float, tv: Boolean, reducedMotion: Boolean): Float {
        if (tv || reducedMotion) return 0f
        return if (pressed || abs(position - target) > PressConfig.INDICATOR_SETTLED_WITHIN) 1f else 0f
    }


    fun lensScaleX(width: Float, lift: Float, expandX: Float, velocity: Float): Float =
        (max(1f, width) + 2f * lift * expandX) / max(1f, width) * jellyScaleX(velocity)

    fun lensScaleY(height: Float, lift: Float, expandY: Float, velocity: Float): Float =
        (max(1f, height) + 2f * lift * expandY) / max(1f, height) * jellyScaleY(velocity)
}







@Stable
class SlidingIndicator internal constructor(
    private val scope: CoroutineScope,
    initial: Float,
    val range: ClosedFloatingPointRange<Float>,
    internal var prefs: MotionPrefs,
) {
    private val valueAnim = Animatable(initial, 0.001f)
    private val liftAnim = Animatable(0f, 0.001f)
    private val velocityAnim = Animatable(0f, 5f)
    private var job: Job? = null
    private var pressed = false

    private val positionSpec = PressConfig.zk(PressConfig.INDICATOR_POSITION, 0.001f)
    private val liftSpec = PressConfig.zk(PressConfig.INDICATOR_LIFT, 0.001f)

    val value: Float get() = valueAnim.value
    val targetValue: Float get() = valueAnim.targetValue


    val velocity: Float get() = velocityAnim.value


    val lift: Float get() = liftAnim.value
    val targetLift: Float get() = liftAnim.targetValue

    private val span: Float get() = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f


    fun press() {
        pressed = true
        liftTo(1f)
    }


    fun release() {
        pressed = false
        if (abs(valueAnim.value - valueAnim.targetValue) <= PressConfig.INDICATOR_SETTLED_WITHIN) liftTo(0f)
    }


    fun animateTo(target: Float) {
        val t = target.coerceIn(range)
        job?.cancel()
        if (prefs.reducedMotion) {
            job = scope.launch {
                valueAnim.snapTo(t)
                liftAnim.snapTo(0f)
                velocityAnim.snapTo(0f)
            }
            return
        }
        job = scope.launch {
            liftTo(1f)
            launch {
                valueAnim.animateTo(t, positionSpec) {

                    val v = velocity / span
                    scope.launch { velocityAnim.animateTo(v, PressConfig.zk(PressConfig.INDICATOR_VELOCITY, 5f)) }
                }
                velocityAnim.animateTo(0f, PressConfig.zk(PressConfig.INDICATOR_VELOCITY, 5f))
            }

            snapshotFlow { abs(valueAnim.value - t) <= PressConfig.INDICATOR_SETTLED_WITHIN }.first { it }
            if (!pressed) liftTo(0f)
        }
    }

    fun snapTo(target: Float) {
        job?.cancel()
        pressed = false
        scope.launch {
            valueAnim.snapTo(target.coerceIn(range))
            liftAnim.snapTo(0f)
            velocityAnim.snapTo(0f)
        }
    }

    private fun liftTo(target: Float) {
        if (prefs.tv || prefs.reducedMotion) {
            if (liftAnim.value != 0f) scope.launch { liftAnim.snapTo(0f) }
            return
        }
        scope.launch { liftAnim.animateTo(target, liftSpec) }
    }





    fun applyTo(scope: GraphicsLayerScope, expandX: Float = 0f, expandY: Float = 0f) = with(scope) {
        if (prefs.tv || prefs.reducedMotion) {
            scaleX = 1f
            scaleY = 1f
            return@with
        }
        val l = lift
        val v = velocity
        scaleX = IndicatorMath.lensScaleX(size.width, l, expandX, v)
        scaleY = IndicatorMath.lensScaleY(size.height, l, expandY, v)
    }
}

@Composable
fun rememberSlidingIndicator(initial: Float, count: Int): SlidingIndicator {
    val scope = rememberCoroutineScope()
    val prefs = LocalMotionPrefs.current
    return remember(scope, count) {
        SlidingIndicator(scope, initial, 0f..maxOf(0, count - 1).toFloat(), prefs)
    }.also { it.prefs = prefs }
}