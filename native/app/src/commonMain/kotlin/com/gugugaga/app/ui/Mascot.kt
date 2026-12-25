package com.gugugaga.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gugugaga.app.res.Res
import com.gugugaga.app.res.mascot_backl
import com.gugugaga.app.res.mascot_backr
import com.gugugaga.app.res.mascot_blink
import com.gugugaga.app.res.mascot_body
import com.gugugaga.app.res.mascot_head
import com.gugugaga.app.res.mascot_irisl
import com.gugugaga.app.res.mascot_irisr
import com.gugugaga.app.res.mascot_surprise
import com.gugugaga.app.res.mascot_wingl
import com.gugugaga.app.res.mascot_wingr
import com.gugugaga.app.ui.mascot.MascotPose
import com.gugugaga.app.ui.mascot.MascotRuntime
import com.gugugaga.app.ui.mascot.Vec2
import com.gugugaga.app.ui.mascot.rememberMascotRuntime
import com.gugugaga.app.ui.mascot.trackMascotBounds
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.StoredAccount
import com.gugugaga.core.StoredServer
import com.gugugaga.core.UrlContext
import com.gugugaga.core.apiBaseOf
import com.gugugaga.core.userImageUrl
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import org.jetbrains.compose.resources.imageResource












private const val SIZE = 768f

private class Sprite(val x: Float, val y: Float, val w: Float, val h: Float)

private val BODY = Sprite(175f, 491f, 438f, 277f)
private val HEAD = Sprite(0f, 0f, 768f, 768f)
private val WING_L = Sprite(18f, 410f, 237f, 219f)
private val WING_R = Sprite(541f, 318f, 210f, 308f)
private val BACK_L = Sprite(244f, 298f, 102f, 72f)
private val IRIS_L = Sprite(269f, 299f, 70f, 70f)
private val BACK_R = Sprite(424f, 294f, 103f, 73f)
private val IRIS_R = Sprite(433f, 295f, 70f, 70f)
private val BLINK = Sprite(213f, 242f, 346f, 229f)
private val SURPRISE = Sprite(214f, 260f, 345f, 192f)


private val WING_L_PIVOT = Offset(180.9f, 624.1f)
private val WING_R_PIVOT = Offset(608.6f, 621.8f)

private class Ellipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val color: Long, val ang: Float = 0f)

private val PUPIL_L = Ellipse(305.6f, 335.3f, 3.9f, 9.75f, 0xFF38141E)
private val PUPIL_R = Ellipse(466.6f, 331.4f, 3.74f, 9.94f, 0xFF2A101C)
private val HIGHLIGHTS_L = listOf(
    Ellipse(278.4f, 328.3f, 7.6f, 5.26f, 0xFFFFFFFF),
    Ellipse(319.3f, 315.2f, 1.79f, 1.79f, 0xFFF5F7FC),
    Ellipse(322f, 322f, 2.57f, 2.18f, 0xFFFFFFFE),
)
private val HIGHLIGHTS_R = listOf(Ellipse(443.1f, 324f, 8.38f, 5.46f, 0xFFFFFFFF))
private val PENGUIN = listOf(
    Ellipse(299.4f, 83.3f, 16.65f, 8.56f, 0xFF190A1F, -51.4f),
    Ellipse(462.8f, 77f, 15.96f, 9.05f, 0xFF190A1F, 47.8f),
)
private val BG_FROM = Color(0xFF2B316F)
private val BG_TO = Color(0xFF17728F)
private val DIAMOND = Color(0xFF55B558)



private val RING = Color.White.copy(alpha = 0.22f)





val AvatarKindKey = SemanticsPropertyKey<String>("AvatarKind")
var SemanticsPropertyReceiver.avatarKind: String by AvatarKindKey


private class MascotArt(
    val body: ImageBitmap, val head: ImageBitmap, val wingL: ImageBitmap, val wingR: ImageBitmap,
    val backL: ImageBitmap, val backR: ImageBitmap, val irisL: ImageBitmap, val irisR: ImageBitmap,
    val blink: ImageBitmap, val surprise: ImageBitmap,
)

@Composable
private fun rememberMascotArt(): MascotArt = MascotArt(
    body = imageResource(Res.drawable.mascot_body), head = imageResource(Res.drawable.mascot_head),
    wingL = imageResource(Res.drawable.mascot_wingl), wingR = imageResource(Res.drawable.mascot_wingr),
    backL = imageResource(Res.drawable.mascot_backl), backR = imageResource(Res.drawable.mascot_backr),
    irisL = imageResource(Res.drawable.mascot_irisl), irisR = imageResource(Res.drawable.mascot_irisr),
    blink = imageResource(Res.drawable.mascot_blink), surprise = imageResource(Res.drawable.mascot_surprise),
)






@Composable
fun MascotFigure(size: Dp, modifier: Modifier = Modifier, bounds: MascotRuntime? = null, pose: () -> MascotPose = { MascotPose.REST }) {
    val art = rememberMascotArt()
    Canvas(
        modifier
            .size(size)
            .clip(CircleShape)
            .then(if (bounds != null) Modifier.trackMascotBounds(bounds) else Modifier),
    ) {
        val p = pose()
        val k = this.size.minDimension / SIZE
        drawRect(Brush.horizontalGradient(listOf(BG_FROM, BG_TO)))
        scale(k, k, pivot = Offset.Zero) {
            drawPath(
                Path().apply {
                    moveTo(384f, -92.2f); lineTo(860.2f, 384f); lineTo(384f, 860.2f); lineTo(-92.2f, 384f); close()
                },
                DIAMOND,
            )
            sprite(art.body, BODY, k)
            rotate(p.wingL.toFloat(), pivot = WING_L_PIVOT) { sprite(art.wingL, WING_L, k) }
            rotate(p.wingR.toFloat(), pivot = WING_R_PIVOT) { sprite(art.wingR, WING_R, k) }

            sprite(art.backL, BACK_L, k)
            withOffset(p.irisL) { sprite(art.irisL, IRIS_L, k) }
            withOffset(p.pupilL) { ellipse(PUPIL_L) }
            withOffset(p.hlL) { HIGHLIGHTS_L.forEach(::ellipse) }

            sprite(art.backR, BACK_R, k)
            withOffset(p.irisR) { sprite(art.irisR, IRIS_R, k) }
            withOffset(p.pupilR) { ellipse(PUPIL_R) }
            withOffset(p.hlR) { HIGHLIGHTS_R.forEach(::ellipse) }

            sprite(art.head, HEAD, k)
            withOffset(p.pen) { PENGUIN.forEach(::ellipse) }
            if (p.blink > 0) sprite(art.blink, BLINK, k, alpha = p.blink.toFloat())
            if (p.surprise > 0) sprite(art.surprise, SURPRISE, k, alpha = p.surprise.toFloat())
        }
        drawRing()
    }
}





@Composable
fun MascotAvatar(
    size: Dp,
    modifier: Modifier = Modifier,
    label: String? = null,
    interactive: Boolean = true,
    runtime: MascotRuntime = rememberMascotRuntime(interactive = interactive, hands = GuguTheme.uiMode != UiMode.Tv),
) {

    MascotFigure(size, modifier.avatarSemantics(label, "mascot"), bounds = runtime, pose = { runtime.pose })
}

private fun Modifier.avatarSemantics(label: String?, kind: String): Modifier = this.semantics {
    avatarKind = kind
    if (label != null) contentDescription = label
}

private inline fun DrawScope.withOffset(v: Vec2, block: DrawScope.() -> Unit) {
    if (v.x == 0.0 && v.y == 0.0) block() else translate(v.x.toFloat(), v.y.toFloat(), block)
}



private fun DrawScope.sprite(img: ImageBitmap, s: Sprite, k: Float, alpha: Float = 1f) {

    drawImage(
        img, dstOffset = IntOffset(s.x.toInt(), s.y.toInt()), dstSize = IntSize(s.w.toInt().coerceAtLeast(1), s.h.toInt().coerceAtLeast(1)),
        alpha = alpha, filterQuality = if (k < 0.75f) FilterQuality.Medium else FilterQuality.High,
    )
}

private fun DrawScope.ellipse(e: Ellipse) {
    rotate(e.ang, pivot = Offset(e.cx, e.cy)) {
        drawOval(Color(e.color), topLeft = Offset(e.cx - e.rx, e.cy - e.ry), size = Size(e.rx * 2, e.ry * 2))
    }
}

private fun DrawScope.drawRing() {
    val w = 1.dp.toPx()
    drawCircle(RING, radius = size.minDimension / 2f - w / 2f, style = Stroke(width = w))
}





val LocalAvatarPictures = staticCompositionLocalOf<(suspend (String) -> ImageBitmap?)?> { null }

private sealed interface AvatarPicture {
    data object Loading : AvatarPicture
    class Ready(val bitmap: ImageBitmap) : AvatarPicture
    data object Failed : AvatarPicture
}






@Composable
fun UserAvatar(name: String, size: Dp, modifier: Modifier = Modifier, picture: String? = null, decorative: Boolean = false, interactive: Boolean = true) {
    val label = if (decorative) null else name
    if (picture.isNullOrEmpty()) {
        MascotAvatar(size, modifier, label = label, interactive = interactive)
        return
    }
    val custom = LocalAvatarPictures.current
    val loader = if (custom == null) LocalGraph.current.images else null
    var state by remember(picture) {
        mutableStateOf<AvatarPicture>(loader?.peek(picture)?.let { AvatarPicture.Ready(it) } ?: AvatarPicture.Loading)
    }
    LaunchedEffect(picture, custom) {
        if (state is AvatarPicture.Ready) return@LaunchedEffect
        val bmp = if (custom != null) custom(picture) else loader?.load(picture)
        state = if (bmp != null) AvatarPicture.Ready(bmp) else AvatarPicture.Failed
    }
    when (val s = state) {
        is AvatarPicture.Ready -> Image(
            s.bitmap, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium,
            modifier = modifier.size(size).clip(CircleShape).drawWithContent { drawContent(); drawRing() }.avatarSemantics(label, "picture"),
        )
        AvatarPicture.Failed -> MascotAvatar(size, modifier, label = label, interactive = interactive)
        AvatarPicture.Loading -> Box(modifier.size(size).clip(CircleShape).background(GuguTheme.colors.fill2).avatarSemantics(label, "loading"))
    }
}


fun storedAccountPicture(server: StoredServer, account: StoredAccount, maxWidth: Int = 160): String? =
    account.primaryImageTag?.takeIf { it.isNotEmpty() }
        ?.let { userImageUrl(UrlContext(apiBaseOf(server.address)), account.userId, it, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Avatar).copy(maxWidth = maxWidth)) }
