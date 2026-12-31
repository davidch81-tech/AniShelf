package dev.davidhua.anishelf.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.SuccessResult
import dev.davidhua.anishelf.data.EpisodeInfo

private val WatchedSwipeColor = Color(0xFF176641)
private val RedSwipeColor = Color(0xFFA42639)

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
    onClick: () -> Unit,
    onStartSelection: () -> Unit,
    onWatch: () -> Unit,
    onFavorite: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val compact = mode == EpisodeLayout.Numbers
    val corner = if (watched) 40.dp else 12.dp
    val radius = if (reduced) corner else animateDpAsState(corner, label = "观看标记").value
    val tint = when {
        chosen -> colors.tertiaryContainer
        watched && compact -> colors.primary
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
    val click = Modifier.combinedClickable(
        onClickLabel = if (selecting) "切换选择" else "查看分集详情",
        onClick = onClick,
        onLongClickLabel = if (compact) action else "批量选择",
        onLongClick = when {
            selecting -> null
            compact -> onWatch
            else -> onStartSelection
        },
    ).semantics {
        stateDescription = state
        if (selecting) selected = chosen
        if (compact) {
            contentDescription = if (favorite) "$title，已收藏" else title
        }
        if (!selecting) customActions = listOf(
            CustomAccessibilityAction(action) { onWatch(); true },
            CustomAccessibilityAction(favoriteAction) { onFavorite(); true },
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
    val card: @Composable () -> Unit = {
        Surface(
            shape = shape,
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
                        EpisodeStill(url, Modifier.fillMaxWidth(0.30f).aspectRatio(16f / 9).clip(MaterialTheme.shapes.small))
                        val badgeSpace = if (showWatchedBadge) 36.dp else 0.dp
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
                    Column(Modifier.padding(10.dp)) { label() }
                }
                EpisodeLayout.Numbers -> Column(
                    click.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(episode.number.toString(), style = MaterialTheme.typography.titleMedium)
                    if (favorite || showWatchedBadge) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (favorite) EpisodeBookmark(description = null)
                            if (showWatchedBadge) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
    if (selecting) {
        card()
    } else {
        val density = LocalDensity.current
        val swipe = remember(density) {
            SwipeToDismissBoxState(
                initialValue = SwipeToDismissBoxValue.Settled,
                positionalThreshold = { distance ->
                    with(density) { 56.dp.toPx() }.coerceAtMost(distance * 0.45f)
                },
            )
        }
        val scope = rememberCoroutineScope()
        // Actions follow the physical gesture direction in both layout directions.
        val watchedDirection = if (LocalLayoutDirection.current == LayoutDirection.Ltr) {
            SwipeToDismissBoxValue.EndToStart
        } else {
            SwipeToDismissBoxValue.StartToEnd
        }
        SwipeToDismissBox(
            state = swipe,
            modifier = Modifier.clip(shape),
            onDismiss = { direction ->
                if (direction == watchedDirection) onWatch() else onFavorite()
                scope.launch { swipe.snapTo(SwipeToDismissBoxValue.Settled) }
            },
            backgroundContent = {
                val direction = swipe.dismissDirection
                val changesWatchStatus = direction == watchedDirection
                val label = if (changesWatchStatus) action else favoriteAction
                Box(
                    Modifier.fillMaxSize().background(
                        if (changesWatchStatus && !watched) WatchedSwipeColor else RedSwipeColor,
                    ).padding(horizontal = 12.dp).clearAndSetSemantics {},
                    contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) {
                        Alignment.CenterStart
                    } else {
                        Alignment.CenterEnd
                    },
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val icon = when {
                            changesWatchStatus && watched -> Icons.Outlined.RemoveDone
                            changesWatchStatus -> Icons.Outlined.Check
                            favorite -> Icons.Outlined.BookmarkRemove
                            else -> Icons.Outlined.BookmarkAdd
                        }
                        Icon(icon, null, tint = Color.White)
                        if (!compact) Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                }
            },
        ) { card() }
    }
}

@Composable
private fun EpisodeBookmark(description: String? = "已收藏") {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(6.dp), color = colors.tertiaryContainer, contentColor = colors.onTertiaryContainer) {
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
