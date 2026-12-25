package com.gugaart.ui.presswork

import kotlin.math.abs
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.components.EdgeBackState
import com.gugaart.ui.data.ItemManage
import com.gugaart.ui.data.LocalPageVisit
import com.gugaart.ui.idle.LocalPageShown
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaTheme
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin












@Composable
fun IssueHost(
    stage: IssueStage,
    pages: List<IssuePage>,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    slide: EdgeBackState? = null,
    veil: Boolean = true,
    heroOf: Density.(Size) -> Rect = { Rect(0f, 0f, it.width, minOf(it.width * 1.5f, it.height)) },
    content: @Composable (IssuePage) -> Unit,
) {
    stage.slide = slide
    stage.sync(pages, animate)
    val reduced = LocalMotionPrefs.current.reducedMotion
    val holder = rememberSaveableStateHolder()

    val rests = stage.rests
    val resting = !stage.moving
    LaunchedEffect(pages, resting, rests) { if (resting) stage.tidy() }

    val used = remember { HashMap<Long, Long>() }
    val alive = stage.alive()
    LaunchedEffect(alive) {
        for (k in used.filterValues { it !in alive }.keys) {
            holder.removeState(k)
            used -= k
        }
    }

    val deleted = ItemManage.deleted.size
    val seenDeleted = remember { intArrayOf(deleted) }
    LaunchedEffect(deleted) {
        if (deleted != seenDeleted[0]) stage.forgetCovered()
        seenDeleted[0] = deleted
    }
    CompositionLocalProvider(LocalIssueStage provides stage) {
        Box(
            modifier.fillMaxSize().onPlaced { stage.host = it }.pointerInput(stage) {
                kotlinx.coroutines.coroutineScope {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            e.changes.firstOrNull { it.changedToDown() }?.let { stage.downAt = it.position }
                            if (e.changes.none { it.pressed }) stage.downAt?.let { at ->
                                launch {
                                    delay(DOWN_REMEMBERED_MS)
                                    if (stage.downAt == at) stage.downAt = null
                                }
                            }
                        }
                    }
                }
            },
        ) {
            for (layer in stage.layers) key(layer.token) {
                used[layer.token] = layer.page.entry
                IssueLayerBox(stage, layer, stage.shown(layer), holder, reduced, slide, veil, heroOf, content)
            }
        }
    }
}


private const val DOWN_REMEMBERED_MS = 700L

@Composable
private fun IssueLayerBox(
    stage: IssueStage,
    layer: IssueLayer,

    shown: Boolean,
    holder: SaveableStateHolder,
    reduced: Boolean,
    slide: EdgeBackState?,
    veil: Boolean,
    heroOf: Density.(Size) -> Rect,
    content: @Composable (IssuePage) -> Unit,
) {
    val paper = Guga.colors.paper
    val ink = Guga.colors.ink
    layer.plate = rememberGraphicsLayer()
    layer.seed = rememberGraphicsLayer()
    layer.over = rememberGraphicsLayer()
    val way = layer.way
    val held = layer.held
    LaunchedEffect(layer, way, held) { if (way != Way.Rest && !held) stage.run(layer, reduced) }

    LaunchedEffect(layer, layer.setting, layer.landed) {
        if (layer.setting && layer.landed) {
            val from = withFrameNanos { it }
            while (withFrameNanos { it } - from < PressSpec.SET_TOTAL_MS * 1_000_000L) Unit
            layer.setting = false
        }
    }

    val hidden = remember { booleanArrayOf(false) }
    LaunchedEffect(shown) {
        if (!shown) hidden[0] = true
        else if (hidden[0]) {
            hidden[0] = false
            if (!layer.page.pinned) layer.visit++
        }
    }
    val screen = LocalDensity.current
    fun frame(size: Size): TurnFrame? {
        if (layer.covers || !layer.turns || size.minDimension <= 0f) return null
        stage.track(layer)
        if (layer.slotRect.isEmpty) return null
        return turnFrame(layer.p, layer.slotRect, layer.slotVisible, layer.heroRect(size, screen.heroOf(size)), size, layer.pull)
    }

    val leaving = way == Way.Close && !layer.turns
    Box(
        Modifier.fillMaxSize().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { if (stage.placed(layer)) placeable.place(if (leaving) placeable.width * 2 else 0, 0) }
        }.then(if (leaving) Modifier.drawWithContent { translate(left = -size.width * 2f) { this@drawWithContent.drawContent() } } else Modifier),
    ) {

        Box(
            Modifier.fillMaxSize()
                .then(if (way == Way.Open || held) Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } } else Modifier)
                .drawBehind {
                    val f = frame(size)
                    if (f != null) drawRect(paper, alpha = f.veil.coerceIn(0f, 1f))
                    else if (veil && !layer.covers && !layer.turns && !reduced) {
                        val peek = if (size.width > 0f) (abs(layer.pull.x) / (size.width * PressSpec.PULL_FOLLOW_X)).coerceIn(0f, 1f) * PressSpec.QUIET_PEEK else 0f
                        drawRect(paper, alpha = smooth(0f, PressSpec.QUIET_VEIL_TO, layer.p) * (1f - peek))
                    }
                    else if (slide != null && slide.active && layer === stage.top) drawRect(paper, alpha = EdgeBackState.UNDER_DIM * (1f - slide.fraction))
                },
        )
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val f = frame(size) ?: return@graphicsLayer
                if (f.hinge == 0f || size.width <= 0f) return@graphicsLayer

                transformOrigin = TransformOrigin(f.clip.left / size.width, f.clip.center.y / size.height)
                cameraDistance = PressSpec.HINGE_CAMERA * screen.density
                rotationY = -f.hinge
            },
        ) {
            Box(
                Modifier.fillMaxSize().onPlaced { layer.root = it }.graphicsLayer {
                    val f = frame(size)
                    when {
                        f != null -> {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = f.scale
                            scaleY = f.scale
                            translationX = f.x
                            translationY = f.y
                            clip = true
                            shape = Window(f.clip.translate(-f.x, -f.y), f.scale)
                        }
                        !layer.covers -> {

                            alpha = if (reduced || !veil) layer.p.coerceIn(0f, 1f) else smooth(PressSpec.QUIET_FROM, PressSpec.QUIET_FULL, layer.p)
                            if (!reduced) translationX = layer.dir * PressSpec.QUIET_SHIFT.toPx() * (1f - layer.p) + layer.pull.x
                        }
                        slide != null && slide.active -> translationX = if (layer === stage.top) slide.offset.value else EdgeBackState.underOffset(slide.offset.value, slide.width)
                    }
                }.background(paper),
            ) {
                CompositionLocalProvider(
                    LocalIssueLayer provides layer,
                    LocalChrome provides layer.chrome,
                    LocalPageVisit provides layer.visit,
                    LocalPageShown provides (shown && LocalPageShown.current),
                ) {

                    GugaTheme(spot = layer.chrome.spot.takeIf { LocalGugaPrefs.current.spotColorFollowsCover }, animateSpot = layer.chrome.inked) {
                        holder.SaveableStateProvider(layer.token) { content(layer.page) }
                    }
                }
            }

            Box(
                Modifier.fillMaxSize().drawBehind {
                    val f = frame(size) ?: return@drawBehind
                    layer.plate?.let { drawPlate(it, layer.plateSize, f, paper, layer.p) }
                    if (layer.overprint != null) layer.over?.let { drawOverprint(it, layer.overAt, layer.slotRect, f, layer.p) }
                    drawPageEdges(f, ink, layer.p)
                },
            )
        }
    }
}


private class Window(private val r: Rect, private val scale: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(r.left / scale, r.top / scale, r.right / scale, r.bottom / scale))
}


internal fun DrawScope.drawIssuePlate(plate: GraphicsLayer, plateSize: Size, to: Rect) {
    if (plateSize.width <= 0f || plateSize.height <= 0f) return
    val k = max(to.width / plateSize.width, to.height / plateSize.height)
    withTransform({
        translate(to.left + (to.width - plateSize.width * k) / 2f, to.top)
        scale(k, k, Offset.Zero)
    }) { drawLayer(plate) }
}

private fun DrawScope.drawPlate(plate: GraphicsLayer, plateSize: Size, f: TurnFrame, paper: Color, p: Float) {
    if (f.plateAlpha <= 0f) return
    clipRect(f.clip.left, f.clip.top, f.clip.right, f.clip.bottom) {

        drawRect(paper, f.plate.topLeft, f.plate.size, alpha = f.plateAlpha)
        plate.alpha = f.plateAlpha
        clipRect(f.plate.left, f.plate.top, f.plate.right, f.plate.bottom) { drawIssuePlate(plate, plateSize, f.plate) }

        val glow = PressSpec.SHEEN_ALPHA * sin(PI * p.coerceIn(0f, 1f)).toFloat() * f.plateAlpha
        if (glow > 0.004f) {
            val w = f.plate.width * 0.7f
            val at = f.plate.left - w / 2f + (f.plate.width + w) * p
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, SHEEN.copy(alpha = glow), Color.Transparent), at - w / 2f, at + w / 2f), f.plate.topLeft, f.plate.size)
        }
    }
}


private fun DrawScope.drawOverprint(over: GraphicsLayer, at: Rect, slot: Rect, f: TurnFrame, p: Float) {
    val alpha = 1f - smooth(0f, PressSpec.OVERPRINT_GONE, p)
    if (alpha <= 0f || slot.width <= 0f || at.isEmpty) return
    val k = f.plate.width / slot.width
    over.alpha = alpha
    withTransform({
        translate(f.plate.left + at.left * k, f.plate.top + at.top * k)
        scale(k, k, Offset.Zero)
    }) { drawLayer(over) }
}


private fun DrawScope.drawPageEdges(f: TurnFrame, ink: Color, p: Float) {
    val lift = sin(PI * p.coerceIn(0f, 1f)).toFloat()
    if (lift <= 0.02f || f.clip.isEmpty) return
    val step = PressSpec.EDGE_STEP.toPx() * lift
    for (i in 1..PressSpec.EDGE_SHEETS) {
        val x = f.clip.right + step * i
        drawLine(ink.copy(alpha = PressSpec.EDGE_ALPHA * lift * (1f - i / (PressSpec.EDGE_SHEETS + 1f))), Offset(x, f.clip.top + step * i), Offset(x, f.clip.bottom - step * i * 0.4f), density * 0.8f)
    }
}

private val SHEEN = com.gugaart.ui.theme.GugaColors().ink


@Composable
internal fun rememberIssueTaken(): () -> Float {
    val stage = LocalIssueStage.current
    val layer = LocalIssueLayer.current
    return remember(stage, layer) { if (stage == null || layer == null) ({ 0f }) else ({ stage.taken(layer) }) }
}


@Composable
internal fun rememberIssueSeed(): IssueSeed? {
    val layer = LocalIssueLayer.current ?: return null
    val seed = layer.seed
    return remember(layer, seed, layer.seeded) { if (layer.seeded && seed != null) IssueSeed(layer, seed) else null }
}

internal class IssueSeed(private val layer: IssueLayer, private val seed: GraphicsLayer) {
    fun draw(scope: DrawScope) = with(scope) { drawIssuePlate(seed, layer.plateSize, Rect(Offset.Zero, size)) }
}
