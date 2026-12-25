package com.gugugaga.app.ui

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gugugaga.app.media.CardImageKind
import com.gugugaga.app.media.ImagePurpose
import com.gugugaga.app.media.ImageSizes
import com.gugugaga.app.media.landscapeUrls
import com.gugugaga.app.media.portraitUrls
import com.gugugaga.app.media.rememberRemoteImage
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.describeEmbyError
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Dialog
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.components.rowFocusFill
import com.gugugaga.ds.components.GlassSurface
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneOverlay
import com.gugugaga.ds.glass.SceneScrim
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusInset
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

@Stable
class ItemContextMenuController {
    var currentItem by mutableStateOf<BaseItemDto?>(null)
        private set
    var isOpen by mutableStateOf(false)
        private set





    var anchor by mutableStateOf<Offset?>(null)
        private set


    internal var rightClickAt: Offset? = null
    internal var secondaryDown = false


    internal fun rightClickAtForTest(at: Offset?) { rightClickAt = at }

    fun open(item: BaseItemDto) {
        currentItem = item
        anchor = rightClickAt
        isOpen = true
    }

    fun dismiss() {
        isOpen = false
    }
}

val LocalItemContextMenu = compositionLocalOf<ItemContextMenuController?> { null }






fun Modifier.trackRightClicks(controller: ItemContextMenuController): Modifier = pointerInput(controller) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val ch = e.changes.firstOrNull()
            if (ch != null && ch.type == PointerType.Mouse) {
                if (ch.changedToDown() && e.buttons.isSecondaryPressed) controller.secondaryDown = true
                if (ch.changedToUpIgnoreConsumed() && controller.secondaryDown) {
                    controller.secondaryDown = false
                    controller.rightClickAt = ch.position
                }
            }
            awaitPointerEvent(PointerEventPass.Final)
            controller.rightClickAt = null
        }
    }
}


private fun Modifier.placeAtPointer(at: Offset?, margin: Int): Modifier = if (at == null) this else layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val x = at.x.roundToInt().coerceIn(margin, maxOf(margin, constraints.maxWidth - p.width - margin))
        val y = at.y.roundToInt().coerceIn(margin, maxOf(margin, constraints.maxHeight - p.height - margin))
        p.place(x, y)
    }
}

@Composable
fun rememberItemContextMenuState(): ItemContextMenuController = remember { ItemContextMenuController() }




@Composable
fun ItemContextMenuHost(state: ItemContextMenuController) {
    var identifyTarget by remember { mutableStateOf<BaseItemDto?>(null) }
    var deleteTarget by remember { mutableStateOf<BaseItemDto?>(null) }

    val currentItem = state.currentItem
    ItemContextMenuSheet(
        item = currentItem,
        anchor = state.anchor,
        open = state.isOpen && currentItem != null,
        onDismiss = { state.dismiss() },
        onOpenIdentify = { item ->
            state.dismiss()
            identifyTarget = item
        },
        onOpenDelete = { item ->
            state.dismiss()
            deleteTarget = item
        },
    )

    IdentifyDialog(
        item = identifyTarget,
        onDismiss = { identifyTarget = null },
    )

    DeleteConfirmDialog(
        item = deleteTarget,
        onDismiss = { deleteTarget = null },
    )
}

@Composable
private fun ItemContextMenuSheet(
    item: BaseItemDto?,
    anchor: Offset?,
    open: Boolean,
    onDismiss: () -> Unit,
    onOpenIdentify: (BaseItemDto) -> Unit,
    onOpenDelete: (BaseItemDto) -> Unit,
) {
    val back = LocalBackDispatcher.current
    DisposableEffect(open) {
        if (!open) return@DisposableEffect onDispose {}
        val pop = back.push { onDismiss(); true }
        onDispose { pop() }
    }

    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = open

    if (transitionState.currentState || transitionState.targetState) {
        SceneOverlay {
            val tr = rememberTransition(transitionState, label = "item-context-menu")
            val mask by tr.animateFloat({ tween(220) }, label = "mask") { if (it) 1f else 0f }
            val progress by tr.animateFloat(
                transitionSpec = {
                    if (targetState) spring(0.82f, 320f, 0.0005f) else tween(180, easing = PressConfig.EaseApple)
                },
                label = "progress",
            ) { if (it) 1f else 0f }

            val c = GuguTheme.colors
            val d = GuguTheme.dimens
            val density = LocalDensity.current.density
            val g = LocalGraph.current
            val session by g.session.session.collectAsState()
            val client = session?.client
            val uriHandler = LocalUriHandler.current
            val scope = rememberCoroutineScope()

            SceneScrim(c.mask.copy(alpha = c.mask.alpha * mask))

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(onDismiss) {
                        awaitEachGesture {
                            awaitFirstDown()
                            onDismiss()
                        }
                    },
            )


            val anchored = anchor != null && !d.isPhone
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (anchored) Modifier else Modifier.padding(if (d.isPhone) d.r(0.5f) else d.space4)),
                contentAlignment = if (anchored) Alignment.TopStart else if (d.isPhone) Alignment.BottomCenter else Alignment.Center,
            ) {
                if (item != null) {
                    val ctx = session?.client?.urlContext
                    val chain = remember(item.id, item.imageTags, ctx?.apiBase) {
                        if (ctx == null) emptyList()
                        else {
                            val o = ImageSizes.options(ImagePurpose.CardPoster)
                            portraitUrls(ctx, item, o).ifEmpty {
                                landscapeUrls(ctx, item, o)
                            }
                        }
                    }
                    val image = rememberRemoteImage(chain)

                    GlassSurface(
                        modifier = Modifier
                            .placeAtPointer(if (anchored) anchor else null, with(LocalDensity.current) { 12.dp.roundToPx() })
                            .testTag("item-context-menu")
                            .widthIn(max = d.r(if (d.isPhone) 34f else 26f))
                            .fillMaxWidth()
                            .onKeyEvent { e ->
                                if (e.type == KeyEventType.KeyUp && e.key == Key.Escape) {
                                    onDismiss()
                                    true
                                } else false
                            }
                            .graphicsLayer {
                                alpha = progress
                                if (d.isPhone) {
                                    translationY = 48f * density * (1f - progress)
                                } else {
                                    val s = 0.94f + 0.06f * progress
                                    scaleX = s
                                    scaleY = s
                                    translationY = 12f * density * (1f - progress)
                                }
                            },
                        material = MaterialName.Pop,
                        radius = d.radiusXl,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = d.r(0.5f), vertical = d.r(0.6f)),
                        ) {
                            if (d.isPhone) {
                                Box(
                                    Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .padding(bottom = d.r(0.5f))
                                        .size(width = 36.dp, height = 4.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.32f)),
                                )
                            }


                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = d.r(0.75f), vertical = d.r(0.5f)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(d.r(0.85f)),
                            ) {
                                ArtImage(
                                    image = image,
                                    title = item.name ?: "",
                                    modifier = Modifier
                                        .size(width = 44.dp, height = 62.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.name ?: "",
                                        style = GuguTheme.type.title,
                                        weight = FontWeight.Bold,
                                        size = remSp(1.05f),
                                        maxLines = 1,
                                    )
                                    val meta = listOfNotNull(
                                        item.productionYear?.toString(),
                                        mediaTypeDisplayName(item.type),
                                        item.officialRating,
                                    ).joinToString(" · ")
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            text = meta,
                                            style = GuguTheme.type.caption,
                                            color = c.onGlassDim,
                                            maxLines = 1,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                                if (!d.isPhone) {
                                    IconButton(
                                        icon = GuguIcon.X,
                                        label = "关闭",
                                        onClick = onDismiss,
                                        size = ButtonSize.Sm,
                                    )
                                }
                            }

                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = d.r(0.35f))
                                    .height(1.dp)
                                    .background(c.hairline),
                            )


                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = if (d.isPhone) 380.dp else 460.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {

                                ContextMenuRow(
                                    icon = GuguIcon.Download,
                                    label = "下载",
                                    testTag = "context-item-download",
                                    onClick = {
                                        onDismiss()
                                        if (client != null) {
                                            val url = client.getDownloadUrl(item.id)
                                            g.deps.copyText?.invoke(url)
                                            runCatching { uriHandler.openUri(url) }
                                            g.toasts.show("已发起下载并复制下载链接", tone = ToastTone.Success)
                                        }
                                    },
                                )


                                val isFav = item.userData?.isFavorite == true
                                ContextMenuRow(
                                    icon = GuguIcon.Heart,
                                    label = if (isFav) "取消收藏" else "收藏 喜欢",
                                    testTag = "context-item-favorite",
                                    onClick = {
                                        onDismiss()
                                        if (client != null) {
                                            scope.launch {
                                                try {
                                                    client.setFavorite(item.id, !isFav)
                                                    g.toasts.show(if (isFav) "已取消收藏" else "已收藏", tone = ToastTone.Success)
                                                } catch (e: Exception) {
                                                    g.toasts.show("操作失败", describeEmbyError(e), ToastTone.Danger)
                                                }
                                            }
                                        }
                                    },
                                )


                                val isPlayed = item.userData?.played == true
                                ContextMenuRow(
                                    icon = GuguIcon.CircleCheck,
                                    label = if (isPlayed) "标记为 未播放" else "标记为 已播放",
                                    testTag = "context-item-played",
                                    onClick = {
                                        onDismiss()
                                        if (client != null) {
                                            scope.launch {
                                                try {
                                                    client.setPlayed(item.id, !isPlayed)
                                                    g.toasts.show(if (isPlayed) "已标记为未播放" else "已标记为已播放", tone = ToastTone.Success)
                                                } catch (e: Exception) {
                                                    g.toasts.show("操作失败", describeEmbyError(e), ToastTone.Danger)
                                                }
                                            }
                                        }
                                    },
                                )


                                ContextMenuRow(
                                    icon = GuguIcon.Pencil,
                                    label = "编辑元数据",
                                    testTag = "context-item-edit-metadata",
                                    onClick = {
                                        onDismiss()
                                        g.toasts.show("编辑元数据", "请在 Emby 网页控制台编辑元数据", tone = ToastTone.Info)
                                    },
                                )


                                ContextMenuRow(
                                    icon = GuguIcon.Image,
                                    label = "编辑图片",
                                    testTag = "context-item-edit-images",
                                    onClick = {
                                        onDismiss()
                                        g.toasts.show("编辑图片", "请在 Emby 网页控制台管理封面图片", tone = ToastTone.Info)
                                    },
                                )


                                ContextMenuRow(
                                    icon = GuguIcon.Search,
                                    label = "识别",
                                    testTag = "context-item-identify",
                                    onClick = {
                                        onOpenIdentify(item)
                                    },
                                )


                                ContextMenuRow(
                                    icon = GuguIcon.RefreshCw,
                                    label = "刷新元数据",
                                    testTag = "context-item-refresh-metadata",
                                    onClick = {
                                        onDismiss()
                                        if (client != null) {
                                            scope.launch {
                                                try {
                                                    client.refreshItem(item.id)
                                                    g.toasts.show("已请求刷新元数据", tone = ToastTone.Success)
                                                } catch (e: Exception) {
                                                    g.toasts.show("刷新失败", describeEmbyError(e), ToastTone.Danger)
                                                }
                                            }
                                        }
                                    },
                                )


                                ContextMenuRow(
                                    icon = GuguIcon.Radio,
                                    label = "扫描",
                                    testTag = "context-item-scan",
                                    onClick = {
                                        onDismiss()
                                        if (client != null) {
                                            scope.launch {
                                                try {
                                                    client.scanItem(item.id)
                                                    g.toasts.show("已请求扫描媒体库文件", tone = ToastTone.Success)
                                                } catch (e: Exception) {
                                                    g.toasts.show("扫描失败", describeEmbyError(e), ToastTone.Danger)
                                                }
                                            }
                                        }
                                    },
                                )

                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = d.r(0.2f))
                                        .height(1.dp)
                                        .background(c.hairline),
                                )


                                ContextMenuRow(
                                    icon = GuguIcon.Trash,
                                    label = "删除",
                                    danger = true,
                                    testTag = "context-item-delete",
                                    onClick = {
                                        onOpenDelete(item)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: GuguIcon,
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    testTag: String? = null,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(d.radiusSm)
    val color = if (danger) c.onGlassDanger else c.text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .heightIn(min = if (d.isPhone) d.ctlH else d.ctlHSm)
            .pressGraphics(press)
            .clip(shape)
            .focusInset(press, shape, rowFocusFill(c))
            .pressHighlight(press, shape)
            .pressable(press, role = Role.Button, label = label, onClick = onClick)
            .padding(horizontal = d.r(0.85f), vertical = d.r(0.55f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.85f)),
    ) {
        Icon(icon, tint = color, size = d.r(1.15f), strokeWidth = 2f)
        Text(
            text = label,
            color = color,
            weight = FontWeight.Medium,
            size = remSp(0.9375f),
            maxLines = 1,
        )
    }
}

@Composable
private fun IdentifyDialog(
    item: BaseItemDto?,
    onDismiss: () -> Unit,
) {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val client = session?.client
    val scope = rememberCoroutineScope()
    val c = GuguTheme.colors
    val d = GuguTheme.dimens

    var title by remember(item?.id) { mutableStateOf(item?.name ?: "") }
    var year by remember(item?.id) { mutableStateOf(item?.productionYear?.toString() ?: "") }
    var searching by remember(item?.id) { mutableStateOf(false) }
    var results by remember(item?.id) { mutableStateOf<List<JsonObject>>(emptyList()) }
    var searchedOnce by remember(item?.id) { mutableStateOf(false) }

    Dialog(
        open = item != null,
        onDismiss = onDismiss,
        title = "识别媒体",
        description = item?.name?.let { "为《$it》搜索并匹配元数据" },
        footer = {
            GlassButton(
                text = "取消",
                onClick = onDismiss,
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Sm,
            )
            GlassButton(
                text = "重新识别",
                onClick = {
                    val target = item
                    onDismiss()
                    if (target != null && client != null) {
                        scope.launch {
                            try {
                                client.refreshItem(
                                    target.id,
                                    metadataRefreshMode = "FullRefresh",
                                    imageRefreshMode = "FullRefresh",
                                    replaceAllMetadata = true,
                                    replaceAllImages = true,
                                )
                                g.toasts.show("已请求重新识别元数据", tone = ToastTone.Success)
                            } catch (e: Exception) {
                                g.toasts.show("识别失败", describeEmbyError(e), ToastTone.Danger)
                            }
                        }
                    }
                },
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Sm,
            )
            GlassButton(
                text = "搜索",
                loading = searching,
                enabled = !searching && title.isNotBlank(),
                onClick = {
                    val target = item ?: return@GlassButton
                    val cClient = client ?: return@GlassButton
                    searching = true
                    scope.launch {
                        try {
                            val searchInfo = buildJsonObject {
                                put("Name", JsonPrimitive(title.trim()))
                                year.trim().toIntOrNull()?.let { y ->
                                    put("Year", JsonPrimitive(y))
                                    put("ProductionYear", JsonPrimitive(y))
                                }
                            }
                            val remoteType = when (target.type) {
                                "Series" -> "Series"
                                "BoxSet" -> "BoxSet"
                                "MusicAlbum" -> "MusicAlbum"
                                "MusicArtist" -> "MusicArtist"
                                "Person" -> "Person"
                                else -> "Movie"
                            }
                            val arr = cClient.searchRemote(target.id, searchInfo, itemType = remoteType)
                            results = arr.mapNotNull { it as? JsonObject }
                            searchedOnce = true
                            if (results.isEmpty()) {
                                g.toasts.show("已请求重新匹配元数据", tone = ToastTone.Success)
                            }
                        } catch (e: Exception) {
                            g.toasts.show("搜索失败", describeEmbyError(e), ToastTone.Danger)
                        } finally {
                            searching = false
                        }
                    }
                },
                variant = ButtonVariant.Prominent,
                size = ButtonSize.Sm,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(d.r(0.75f))) {

            AppField(
                value = title,
                onValueChange = { title = it },
                label = "标题",
            )
            AppField(
                value = year,
                onValueChange = { year = it },
                label = "年份（可选）",
                keyboardType = KeyboardType.Number,
            )
            if (results.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(d.r(0.4f)),
                ) {
                    for (res in results) {
                        val rName = (res["Name"] as? JsonPrimitive)?.content ?: "未知"
                        val rYear = (res["ProductionYear"] as? JsonPrimitive)?.content
                        val rProvider = (res["SearchProviderName"] as? JsonPrimitive)?.content
                        val sub = listOfNotNull(rYear, rProvider).joinToString(" · ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.fill1, RoundedCornerShape(d.radiusSm))
                                .padding(horizontal = d.r(0.75f), vertical = d.r(0.5f)),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(d.r(0.6f)),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(rName, weight = FontWeight.SemiBold, maxLines = 1)
                                if (sub.isNotEmpty()) {
                                    Text(sub, style = GuguTheme.type.caption, color = c.onGlassDim, maxLines = 1)
                                }
                            }
                            GlassButton(
                                text = "应用",
                                size = ButtonSize.Sm,
                                variant = ButtonVariant.Prominent,
                                onClick = {
                                    val target = item
                                    onDismiss()
                                    if (target != null && client != null) {
                                        scope.launch {
                                            try {
                                                client.applyRemoteSearch(target.id, res)
                                                g.toasts.show("已应用识别结果", tone = ToastTone.Success)
                                            } catch (e: Exception) {
                                                g.toasts.show("应用失败", describeEmbyError(e), ToastTone.Danger)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            } else if (searchedOnce) {
                Text(
                    "未找到其他外部匹配条目，已按默认来源重新识别",
                    style = GuguTheme.type.caption,
                    color = c.onGlassDim,
                )
            }
        }
    }
}

@Composable
private fun DeleteConfirmDialog(
    item: BaseItemDto?,
    onDismiss: () -> Unit,
) {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val client = session?.client
    val scope = rememberCoroutineScope()

    Dialog(
        open = item != null,
        onDismiss = onDismiss,
        title = "确认删除？",
        description = item?.let { "确定要从 Emby 服务器删除《${it.name}》吗？媒体文件可能从磁盘彻底删除，此操作不可撤销。" },
        narrow = true,
        footer = {
            GlassButton(
                text = "取消",
                onClick = onDismiss,
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Sm,
            )
            GlassButton(
                text = "删除",
                onClick = {
                    val target = item
                    onDismiss()
                    if (target != null && client != null) {
                        scope.launch {
                            try {
                                client.deleteItem(target.id)
                                g.toasts.show("已删除", tone = ToastTone.Success)
                            } catch (e: Exception) {
                                g.toasts.show("删除失败", describeEmbyError(e), ToastTone.Danger)
                            }
                        }
                    }
                },
                variant = ButtonVariant.Danger,
                size = ButtonSize.Sm,
            )
        },
    )
}

private fun mediaTypeDisplayName(type: String?): String? = when (type) {
    "Movie" -> "电影"
    "Series" -> "剧集"
    "Season" -> "季"
    "Episode" -> "单集"
    "BoxSet" -> "合集"
    "Playlist" -> "播放列表"
    "Audio", "MusicAlbum" -> "音乐"
    "MusicVideo" -> "MV"
    "Video" -> "视频"
    else -> type
}
