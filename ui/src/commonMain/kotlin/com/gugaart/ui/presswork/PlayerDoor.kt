package com.gugaart.ui.presswork

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clipToBounds
import com.gugugaga.ds.focus.LocalBackDispatcher
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.LocalPhoneInsets
import com.gugaart.ui.theme.PhoneInsets
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.app.nav.Route
import com.gugugaga.ds.theme.LocalWindowDp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull










@Stable
class PlayerDoor {

    internal val page = Animatable(1f)
    internal val curtain = Animatable(0f)


    internal var placed: Boolean by mutableStateOf(true)


    var lingering: Boolean by mutableStateOf(false)
        private set


    var route: Route.Play? = null
        private set


    internal var art: DoorArt? by mutableStateOf(null)
        private set

    internal var home: Frozen? = null


    internal var touched = false
    private var was: Boolean? = null


    internal fun sync(play: Route.Play?, screen: Size, page: () -> HeroPrint?) {
        val before = was
        val now = play != null
        if (play != null) route = play
        if (before == now) return
        was = now
        if (before == null) {
            placed = !now
            return
        }
        if (now) art = page()?.let { h -> h.coords()?.takeIf { it.isAttached }?.let { DoorArt(h.plate, h.box, it.positionInRoot(), screen) } }

        lingering = !now && !touched
        touched = false
    }


    fun drop() {
        lingering = false
    }

    internal suspend fun enter() {
        coroutineScope {
            launch { curtain.animateTo(0f, tween(PressSpec.DOOR_MS, easing = FastOutSlowInEasing)) }
            page.animateTo(0f, tween(PressSpec.DOOR_MS, easing = FastOutSlowInEasing))
        }
        placed = false
    }

    internal suspend fun leave(turned: () -> Boolean) {
        if (!placed) page.snapTo(0f)
        if (!turned()) {
            placed = true
            page.animateTo(1f, tween(PressSpec.DOOR_MS, easing = FastOutSlowInEasing))
            drop()
            curtain.snapTo(0f)
            return
        }
        curtain.animateTo(1f, tween(PressSpec.CURTAIN_IN_MS, easing = FastOutSlowInEasing))
        drop()
        withTimeoutOrNull(PressSpec.TURN_BACK_MS) { snapshotFlow(turned).first { !it } }
        page.snapTo(1f)
        placed = true
        curtain.animateTo(0f, tween(PressSpec.DOOR_MS, easing = FastOutSlowInEasing))
    }
}


internal class Frozen(val window: DpSize, val insets: PhoneInsets)


internal val LocalDoorArt = staticCompositionLocalOf<DoorArt?> { null }

private fun DpSize.wide(): Boolean = width > height


@Composable
fun DoorPage(door: PlayerDoor, inPlayer: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    val window = LocalWindowDp.current
    val insets = LocalPhoneInsets.current
    val away = inPlayer || !door.placed
    if (!away || door.home == null) door.home = Frozen(window, insets)
    val held = door.home!!
    val turned = rememberUpdatedState(away && window.wide() != held.window.wide())
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(inPlayer) {
        val fresh = first[0]
        first[0] = false
        when {

            inPlayer && fresh -> door.page.snapTo(0f)
            inPlayer -> door.enter()
            !fresh || door.lingering -> door.leave { turned.value }
        }
    }
    val back = LocalBackDispatcher.current
    val again = rememberUpdatedState(onBack)
    DisposableEffect(back, door.lingering) {
        val off = if (door.lingering) back.push {
            door.drop()
            again.value()
            true
        } else null
        onDispose { off?.invoke() }
    }
    val kept = remember { arrayOfNulls<Constraints>(1) }
    CompositionLocalProvider(LocalWindowDp provides held.window, LocalPhoneInsets provides held.insets) {
        Box(
            Modifier.fillMaxSize().layout { measurable, constraints ->
                val c = if (away) kept[0] ?: constraints else constraints
                kept[0] = c
                val placeable = measurable.measure(c)

                val fits = (c.maxWidth > c.maxHeight) == (constraints.maxWidth > constraints.maxHeight)
                layout(constraints.maxWidth, constraints.maxHeight) { if (door.placed && fits) placeable.placeWithLayer(0, 0) { alpha = door.page.value } }
            }.then(if (inPlayer) Swallow else Modifier),
        ) { content() }
    }
    DoorCurtain(door)
}


@Composable
fun DoorPlayer(door: PlayerDoor?, content: @Composable () -> Unit) {
    if (door == null) return content()

    Box(
        Modifier.fillMaxSize().pointerInput(door) {
            awaitPointerEventScope { while (true) door.touched = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed } }
        },
    ) { CompositionLocalProvider(LocalDoorArt provides door.art, content = content) }
}


private val Swallow = Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }


@Composable
private fun DoorCurtain(door: PlayerDoor) {
    val art = rememberDoorPlate(door.art, windowPx())
    val paper = Guga.colors.paper
    Box(Modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = door.curtain.value }.drawBehind { if (door.curtain.value > 0f) drawDoorArt(art, paper) }.testTag("door-curtain"))
}


@Composable
internal fun windowPx(): Size {
    val window = LocalWindowDp.current
    return with(LocalDensity.current) { Size(window.width.toPx(), window.height.toPx()) }
}
