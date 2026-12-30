package com.gugaart.ui.components

import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.ImageBitmap
import com.gugaart.ui.presswork.DotBloom
import com.gugaart.ui.presswork.inked
import com.gugaart.ui.presswork.LocalInkRoll
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.presswork.rememberIssueTaken
import com.gugaart.ui.presswork.issueSlot
import com.gugaart.ui.presswork.IssueCover
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gugaart.ui.data.Framing
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvFlipProbe
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign


object CoverFlowSpec {

    const val SIDE_DEG = 54f


    const val STIFFNESS = 170f
    const val DAMPING = 0.82f


    const val SIDE_DIM = 0.5f


    const val FIRST_STEP = 0.66f
    const val NEXT_STEP = 0.30f


    const val FLING_TILT = 5f
    const val FLING_TILT_MAX = 14f


    const val PARALLAX_DEG = 7f
    const val PARALLAX_LOGO_DP = 7f


    const val FLING_SECONDS = 0.22f
}


data class CoverPose(val translate: Float, val rotationY: Float, val dim: Float, val z: Float, val scale: Float)

fun coverPose(d: Float, velocity: Float = 0f): CoverPose {
    val a = abs(d)
    val near = a.coerceAtMost(1f)
    val far = (a - 1f).coerceAtLeast(0f)
    val t = sign(d) * (near * CoverFlowSpec.FIRST_STEP + far * CoverFlowSpec.NEXT_STEP)

    val base = -sign(d) * near * CoverFlowSpec.SIDE_DEG
    val fling = (velocity * CoverFlowSpec.FLING_TILT).coerceIn(-CoverFlowSpec.FLING_TILT_MAX, CoverFlowSpec.FLING_TILT_MAX) * (1f - near)
    return CoverPose(
        translate = t,
        rotationY = (base + fling).let { if (it == 0f) 0f else -it },
        dim = near * CoverFlowSpec.SIDE_DIM + (far * 0.18f).coerceAtMost(0.3f),
        z = -a,
        scale = 1f - near * 0.12f,
    )
}


fun coverSnapTarget(position: Float, velocityPagesPerSec: Float, count: Int, maxJump: Int = 3): Int {
    if (count <= 0) return 0
    val from = position.roundToInt()
    val projected = (position + velocityPagesPerSec * CoverFlowSpec.FLING_SECONDS).roundToInt()
    return projected.coerceIn(from - maxJump, from + maxJump).coerceIn(0, count - 1)
}





@Stable
class CoverFlowState internal constructor(private val scope: CoroutineScope, initial: Int) {
    internal val anim = Animatable(initial.toFloat())
    var count by mutableStateOf(0)
        internal set


    val position: Float get() = anim.value





    val settled: Int by derivedStateOf { position.roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0)) }


    var velocity by mutableStateOf(0f)
        internal set
    var dragging by mutableStateOf(false)
        internal set


    var pointer by mutableStateOf(Offset.Zero)
        internal set

    internal var reduced = false

    fun animateTo(page: Int) {
        scope.launch { settle(page.coerceIn(0, (count - 1).coerceAtLeast(0)).toFloat(), 0f) }
    }

    internal suspend fun settle(target: Float, initialVelocity: Float) {
        if (reduced) anim.snapTo(target) else anim.animateTo(target, spring(CoverFlowSpec.DAMPING, CoverFlowSpec.STIFFNESS), initialVelocity) { this@CoverFlowState.velocity = this.velocity }
        velocity = 0f
    }
}

@Composable
fun rememberCoverFlowState(count: Int, initial: Int = 0): CoverFlowState {
    val scope = rememberCoroutineScope()
    val state = remember { CoverFlowState(scope, initial.coerceIn(0, (count - 1).coerceAtLeast(0))) }
    state.count = count
    state.reduced = LocalMotionPrefs.current.reducedMotion
    return state
}










@Composable
fun CoverFlow(
    state: CoverFlowState,
    posters: List<String?>,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 220.dp,
    draggable: Boolean = true,
    names: List<String> = emptyList(),
    onClick: (Int) -> Unit = {},




    touchInsetTop: Dp = 0.dp,

    issues: List<IssueCover>? = null,

    dots: Boolean = false,

    onPoster: ((Int, ImageBitmap) -> Unit)? = null,
) {
    val taken = rememberIssueTaken()
    val colors = Guga.colors
    val density = LocalDensity.current
    val cardH = cardWidth * 1.5f
    val widthPx = with(density) { cardWidth.toPx() }
    val stepPx = widthPx * CoverFlowSpec.FIRST_STEP
    val scope = rememberCoroutineScope()
    val n = posters.size


    val gesture: suspend androidx.compose.ui.input.pointer.PointerInputScope.(Float) -> Unit = { top ->
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)

            val cx = size.width / 2f
            val fullH = size.height + top
            fun aim(p: Offset) {
                val dx = ((p.x - cx) / (widthPx / 2f)).coerceIn(-1f, 1f)
                val dy = ((p.y + top - fullH / 2f) / (fullH / 2f)).coerceIn(-1f, 1f)
                state.pointer = if (abs(p.x - cx) <= widthPx / 2f) Offset(dx, dy) else Offset.Zero
            }
            aim(down.position)
            var moved = false
            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                moved = true
                state.dragging = true
                scope.launch { state.anim.snapTo((state.anim.value - over / stepPx).coerceIn(-0.35f, n - 1 + 0.35f)) }
            }
            if (slop != null) {
                state.pointer = Offset.Zero
                horizontalDrag(slop.id) { change ->
                    val dx = change.positionChange().x
                    tracker.addPosition(change.uptimeMillis, change.position)
                    change.consume()
                    scope.launch { state.anim.snapTo((state.anim.value - dx / stepPx).coerceIn(-0.35f, n - 1 + 0.35f)) }
                    state.velocity = -tracker.calculateVelocity().x / stepPx
                }
            }
            state.pointer = Offset.Zero
            state.dragging = false
            if (moved) {
                val v = -tracker.calculateVelocity().x / stepPx
                val target = coverSnapTarget(state.position, v, n)
                scope.launch { state.settle(target.toFloat(), v) }
            } else if (isTap(down.id, down.position)) {


                val tapAt = down.position.x - cx
                val idx = when {
                    abs(tapAt) <= widthPx / 2f -> state.settled
                    tapAt < 0 -> state.settled - 1
                    else -> state.settled + 1
                }
                if (idx == state.settled) onClick(idx) else if (idx in 0 until n) state.animateTo(idx)
            }
        }
    }
    val insetPx = with(density) { touchInsetTop.toPx() }
    val swipe = draggable && n > 1
    Box(
        modifier
            .fillMaxWidth()
            .height(cardH)
            .semantics {
                contentDescription = "封面 ${state.settled + 1} / $n" + (names.getOrNull(state.settled)?.let { " · $it" } ?: "")
                customActions = listOf(
                    CustomAccessibilityAction("下一部") { state.animateTo(state.settled + 1); true },
                    CustomAccessibilityAction("上一部") { state.animateTo(state.settled - 1); true },
                )
            }
            .testTag("cover-flow")
            .then(if (!swipe || insetPx > 0f) Modifier else Modifier.pointerInput(n) { gesture(0f) }),
        contentAlignment = Alignment.Center,
    ) {

        if (dots) DotBloom(Modifier.zIndex(BLOOM_Z).size(cardWidth * 1.9f, cardH * 1.16f))
        else if (TvFlipProbe.glow) Box(
            Modifier.size(cardWidth * 1.7f, cardH * 1.15f).drawBehind {
                drawRect(Brush.radialGradient(listOf(colors.spot.copy(alpha = 0.20f), Color.Transparent), center, size.minDimension * 0.62f))
            },
        )
        val boxSize = rememberCoverBox(cardWidth)
        val centerSlot by remember(state) { derivedStateOf { state.position.roundToInt() } }
        val lo = (centerSlot - 2).coerceAtLeast(0)
        val hi = (centerSlot + 2).coerceAtMost(n - 1)
        CompositionLocalProvider(LocalPictureTurn provides FirstPicture) { for (i in lo..hi) {

            key(i, posters.getOrNull(i)) {
                val center = i == state.settled
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val pose = coverPose(i - state.position, if (state.reduced) 0f else state.velocity)
                            layout(placeable.width, placeable.height) {

                                val apart = if (i == state.settled) 0f else taken() * PressSpec.NEIGHBOURS_APART * (if (i < state.settled) -1f else 1f)
                                placeable.place(((pose.translate + apart) * widthPx).roundToInt(), 0, zIndex = pose.z)
                            }
                        }
                        .graphicsLayer {
                            val pose = coverPose(i - state.position, if (state.reduced) 0f else state.velocity)
                            cameraDistance = 14f * density.density
                            rotationY = if (!TvFlipProbe.flip3d) 0f else pose.rotationY + if (i == state.settled && !state.reduced) state.pointer.x * CoverFlowSpec.PARALLAX_DEG else 0f
                            rotationX = if (i == state.settled && !state.reduced) -state.pointer.y * CoverFlowSpec.PARALLAX_DEG * 0.6f else 0f
                            scaleX = pose.scale
                            scaleY = pose.scale
                            if (TvFlipProbe.cardLayer) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                        }
                        .size(cardWidth, cardH)
                        .issueSlot(issues?.getOrNull(i))
                        .then(if (TvFlipProbe.border) Modifier.border(1.dp, colors.ink.copy(alpha = 0.34f)) else Modifier)
                        .drawWithContent {
                            drawContent()
                            val pose = coverPose(i - state.position, if (state.reduced) 0f else state.velocity)
                            if (pose.dim > 0f && TvFlipProbe.dim) drawRect(colors.paper.copy(alpha = pose.dim))

                            if (i == state.settled && state.pointer != Offset.Zero) {
                                val x = size.width * (0.5f + state.pointer.x * 0.5f)
                                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent), x - size.width * 0.45f, x + size.width * 0.45f))
                            }
                        }
                        .testTag(if (center) "cover-center" else "cover-side"),
                ) {
                    if (!TvFlipProbe.posters) HatchPlate(names.getOrNull(i)?.take(4).orEmpty(), Modifier.matchParentSize())
                    else CoverImage(posters[i], Modifier.matchParentSize(), Framing(0.5f, 0.5f), knownSize = boxSize, clip = TvFlipProbe.clip, onImage = onPoster?.let { f -> { b: ImageBitmap -> f(i, b) } }) {
                        HatchPlate(names.getOrNull(i)?.take(4).orEmpty(), Modifier.matchParentSize())
                    }
                }
            }
        } }

        if (TvFlipProbe.prefetch) {
            val loader = com.gugugaga.app.ui.LocalGraph.current.images
            for (i in intArrayOf(lo - 1, hi + 1)) {
                val u = posters.getOrNull(i) ?: continue
                key("pre", i) {
                    androidx.compose.runtime.LaunchedEffect(u, boxSize) {
                        loader.load(com.gugaart.ui.data.ImageSizing.sized(u, boxSize.width, boxSize.height), com.gugugaga.app.data.ImagePriority.Prefetch)?.prepareToDraw()
                    }
                }
            }
        }

        if (swipe && insetPx > 0f) Box(Modifier.matchParentSize().padding(top = touchInsetTop).pointerInput(n) { gesture(insetPx) })
    }
}


@Composable
fun rememberCoverPoster(url: String?, cardWidth: Dp): ImageBitmap? {
    val box = rememberCoverBox(cardWidth)
    val want = remember(url, box) { url?.let { com.gugaart.ui.data.ImageSizing.sized(it, box.width, box.height) } }
    return com.gugugaga.app.data.rememberImage(want, keepPrevious = true, priority = com.gugugaga.app.data.ImagePriority.FirstScreen)
}


@Composable
fun rememberCoverBox(cardWidth: Dp): IntSize {
    val density = LocalDensity.current
    return remember(cardWidth, density) { with(density) { IntSize(cardWidth.toPx().roundToInt(), (cardWidth * 1.5f).roundToPx()) } }
}


@Composable
fun PageDots(current: Int, total: Int, modifier: Modifier = Modifier) {
    if (total <= 1) return

    if (LocalInkRoll.current != null) {
        val spot = Guga.colors
        Box(modifier.testTag("page-dots")) {
            DotRow(total, Modifier) { i -> if (i == current) Color.Transparent else spot.faint }
            DotRow(total, Modifier.inked()) { i -> if (i == current) spot.spot else Color.Transparent }
        }
        return
    }
    val colors = Guga.colors
    DotRow(total, modifier.testTag("page-dots")) { i -> if (i == current) colors.spot else colors.faint }
}

@Composable
private fun DotRow(total: Int, modifier: Modifier, color: (Int) -> Color) {
    Canvas(modifier.size((total * 24).dp, 3.dp)) {
        val seg = 18.dp.toPx()
        val gap = 6.dp.toPx()
        val w = total * seg + (total - 1) * gap
        var x = (size.width - w) / 2
        for (i in 0 until total) {
            drawRect(color(i), Offset(x, 0f), androidx.compose.ui.geometry.Size(seg, size.height))
            x += seg + gap
        }
    }
}





private fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.isTap(id: androidx.compose.ui.input.pointer.PointerId, down: Offset): Boolean {
    val c = currentEvent.changes.firstOrNull { it.id == id } ?: return false
    if (c.isConsumed) return false
    return (c.position - down).getDistance() <= viewConfiguration.touchSlop
}


private const val BLOOM_Z = -10f
