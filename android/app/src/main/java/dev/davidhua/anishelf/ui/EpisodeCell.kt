package dev.davidhua.anishelf.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.SuccessResult
import dev.davidhua.anishelf.data.EpisodeInfo
import kotlin.math.roundToInt

private val MarkWatchedColor = Color(0xFF176641)
private val MarkUnwatchedColor = Color(0xFFA42639)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EpisodeCell(
    episode: EpisodeInfo,
    mode: EpisodeLayout,
    index: Int,
    count: Int,
    watched: Boolean,
    favorite: Boolean,
    noted: Boolean,
    selecting: Boolean,
    chosen: Boolean,
    reduced: Boolean,
    revealed: Boolean,
    onReveal: (Boolean) -> Unit,
    onClick: () -> Unit,
    onStartSelection: () -> Unit,
    onWatch: () -> Unit,
    onFavorite: () -> Unit,
    onNote: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val compact = mode == EpisodeLayout.Numbers
    val corner = if (watched) 40.dp else 12.dp
    val radius = if (reduced) corner else animateDpAsState(corner, label = "观看标记").value
    val tint = when {
        chosen -> colors.tertiaryContainer
        watched && compact -> colors.primary
        mode == EpisodeLayout.List -> if (watched) colors.surfaceContainerHigh else colors.surfaceContainer
        watched -> colors.primaryContainer
        else -> colors.surfaceContainerHighest
    }
    val background = if (reduced) tint else animateColorAsState(tint, label = "分集按钮颜色").value
    val foreground = when {
        chosen -> colors.onTertiaryContainer
        watched && compact -> colors.onPrimary
        else -> colors.onSurface
    }
    val state = if (watched) "已看" else "未看"
    val action = if (watched) "标记未看" else "标记已看"
    val title = "${episode.number}. ${episode.title}"
    val favoriteAction = if (favorite) "取消收藏" else "收藏本集"
    val click = if (compact) Modifier.combinedClickable(
        onClickLabel = if (selecting) "切换选择" else "查看分集详情",
        onClick = onClick,
        onLongClickLabel = action.takeUnless { selecting },
        onLongClick = onWatch.takeUnless { selecting },
    ).semantics {
        stateDescription = state
        contentDescription = if (favorite) "$title，已收藏" else title
        if (selecting) selected = chosen
    } else Modifier.clickable(
        onClickLabel = if (selecting) "切换选择" else "查看分集详情",
        onClick = onClick,
    ).semantics {
        val selectionLabel = when {
            !selecting -> "批量选择"
            chosen -> "取消选择"
            else -> "加入选择"
        }
        onLongClick(label = selectionLabel) { onStartSelection(); true }
        stateDescription = state
        if (selecting) selected = chosen
        if (!selecting) customActions = listOf(
            CustomAccessibilityAction(action) { onWatch(); true },
            CustomAccessibilityAction(favoriteAction) { onFavorite(); true },
            CustomAccessibilityAction(if (noted) "查看笔记" else "新增笔记") { onNote(); true },
        )
    }
    val showWatchedBadge = watched && !selecting
    val mark: @Composable () -> Unit = {
        Surface(
            shape = CircleShape,
            color = colors.primary,
            contentColor = colors.onPrimary,
        ) {
            Icon(Icons.Outlined.Check, "已看", Modifier.size(28.dp).padding(5.dp))
        }
    }
    val label: @Composable () -> Unit = {
        Text(title, style = MaterialTheme.typography.titleSmall, overflow = TextOverflow.Ellipsis,
            maxLines = if (mode == EpisodeLayout.Stills) 2 else Int.MAX_VALUE)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (favorite) EpisodeBookmark()
            if (noted) Icon(Icons.Outlined.EditNote, "有笔记", Modifier.size(16.dp))
            val info = listOfNotNull(episode.airDate, episode.runtime?.let { "$it 分钟" }).joinToString(" · ")
            if (info.isNotBlank()) Text(info, style = MaterialTheme.typography.labelSmall)
        }
    }
    val shape = when (mode) {
        EpisodeLayout.List -> groupedItemShape(index, count)
        EpisodeLayout.Stills -> MaterialTheme.shapes.large
        EpisodeLayout.Numbers -> RoundedCornerShape(radius)
    }
    val reveal: @Composable (Shape, @Composable () -> Unit) -> Unit = { revealShape, content ->
        EpisodeReveal(
            shape = revealShape,
            revealed = revealed,
            reduced = reduced,
            onReveal = onReveal,
            actions = { enabled ->
                RevealButton(
                    if (noted) Icons.Outlined.MenuBook else Icons.Outlined.EditNote,
                    if (noted) "查看笔记" else "新增笔记", enabled, colors.tertiary, onClick = onNote,
                )
                RevealButton(
                    if (favorite) Icons.Outlined.BookmarkRemove else Icons.Outlined.BookmarkAdd,
                    favoriteAction, enabled, FavoriteContainerColor, onClick = onFavorite,
                )
                RevealButton(
                    if (watched) Icons.Outlined.RemoveDone else Icons.Outlined.Check,
                    action, enabled, if (watched) MarkUnwatchedColor else MarkWatchedColor,
                    onClick = onWatch,
                )
            },
            content = content,
        )
    }
    val card: @Composable (Shape) -> Unit = { cardShape ->
        Surface(
            shape = cardShape,
            color = background,
            contentColor = foreground,
            border = if (chosen) BorderStroke(3.dp, colors.tertiary) else null,
        ) {
            val url = posterUrl(episode.stillPath, 300)
            when (mode) {
                EpisodeLayout.List -> Box(click.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EpisodeStill(url, Modifier.widthIn(max = 94.dp).fillMaxWidth().aspectRatio(16f / 9).clip(MaterialTheme.shapes.small))
                        // Reserve the same title width when selection hides the watched badge.
                        val badgeSpace = if (watched) 36.dp else 0.dp
                        Column(Modifier.weight(1f).padding(end = badgeSpace)) { label() }
                    }
                    if (showWatchedBadge) {
                        Box(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp)) {
                            mark()
                        }
                    }
                }
                EpisodeLayout.Stills -> Column(click.fillMaxWidth()) {
                    Box {
                        EpisodeStill(url, Modifier.fillMaxWidth().aspectRatio(16f / 9))
                        if (showWatchedBadge) {
                            Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) { mark() }
                        }
                    }
                    val caption: @Composable () -> Unit = {
                        Column(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).background(background).padding(10.dp),
                            verticalArrangement = Arrangement.Center,
                        ) { label() }
                    }
                    if (selecting) caption() else reveal(RectangleShape, caption)
                }
                EpisodeLayout.Numbers -> Column(
                    click.fillMaxWidth().aspectRatio(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(episode.number.toString(), style = MaterialTheme.typography.titleMedium)
                    if (favorite || watched) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (favorite) EpisodeBookmark(description = null)
                            if (showWatchedBadge) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp))
                            else if (watched) Spacer(Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
    if (mode == EpisodeLayout.List && !selecting) {
        reveal(shape) { card(RectangleShape) }
    } else {
        card(shape)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EpisodeReveal(
    shape: Shape,
    revealed: Boolean,
    reduced: Boolean,
    onReveal: (Boolean) -> Unit,
    actions: @Composable RowScope.(Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().clip(shape)) {
        val width = 216.dp.coerceAtMost((maxWidth - 18.dp).coerceAtLeast(0.dp))
        val distance = with(LocalDensity.current) { width.toPx() }
        val motion = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
        var offset by remember { mutableFloatStateOf(if (revealed) -distance else 0f) }
        var dragging by remember { mutableStateOf(false) }
        val drag = rememberDraggableState { delta ->
            offset = (offset + delta).coerceIn(-distance, 0f)
        }
        LaunchedEffect(revealed, dragging, reduced, distance, motion) {
            if (!dragging) {
                val target = if (revealed) -distance else 0f
                if (reduced) offset = target
                else animate(offset, target, animationSpec = motion) { value, _ ->
                    offset = value.coerceIn(-distance, 0f)
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().draggable(
                state = drag,
                orientation = Orientation.Horizontal,
                enabled = distance > 0f,
                onDragStarted = { dragging = true },
                onDragStopped = {
                    onReveal(offset <= -distance * 0.5f)
                    dragging = false
                },
            ),
        ) {
            if (offset < 0f) {
                Box(Modifier.matchParentSize(), contentAlignment = AbsoluteAlignment.CenterRight) {
                    Row(
                        Modifier.width(width).fillMaxHeight().background(MaterialTheme.colorScheme.surface),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        actions(revealed && !dragging && offset <= -distance + 1f)
                    }
                }
            }
            Box(Modifier.absoluteOffset { IntOffset(offset.roundToInt(), 0) }) { content() }
        }
    }
}

@Composable
private fun RowScope.RevealButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    color: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.weight(1f).fillMaxHeight()
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick)
            else Modifier.clearAndSetSemantics {}),
        color = color,
        contentColor = Color.White,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, null, Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EpisodeBookmark(description: String? = "已收藏") {
    Surface(shape = RoundedCornerShape(6.dp), color = FavoriteContainerColor, contentColor = FavoriteContentColor) {
        Icon(Icons.Filled.Bookmark, description, Modifier.size(20.dp).padding(2.dp))
    }
}

// Run even memory-cache hits after lazy item composition. Changing the URL drops
// the previous frame and cancels its request when the item leaves composition.
@Composable
private fun EpisodeStill(url: String?, modifier: Modifier) {
    if (url == null) {
        Artwork(null, modifier)
        return
    }
    val context = LocalContext.current
    key(context, url) {
        val result by produceState<ImageResult?>(null) {
            val request = ImageRequest.Builder(context).data(url).size(300, 169).build()
            value = context.imageLoader.execute(request)
        }
        Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            when (val image = result) {
                null -> Unit
                is SuccessResult -> Image(
                    image.drawable.toBitmap().asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                else -> Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.BrokenImage, null, Modifier.size(32.dp))
                }
            }
        }
    }
}
