package dev.davidhua.anishelf.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.SuccessResult
import dev.davidhua.anishelf.data.EpisodeInfo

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
    onLongClick: () -> Unit,
    onWatch: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val compact = mode == EpisodeLayout.Numbers
    val quickMark = compact && !selecting
    val corner = if (watched) 40.dp else 12.dp
    val radius = if (reduced) corner else animateDpAsState(corner, label = "观看标记").value
    val tint = when {
        watched && compact -> colors.primary
        watched -> colors.primaryContainer
        else -> colors.surfaceContainerHighest
    }
    val background = if (reduced) tint else animateColorAsState(tint, label = "观看状态").value
    val state = if (watched) "已看" else "未看"
    val action = if (watched) "标记未看" else "标记已看"
    val title = "${episode.number}. ${episode.title}"
    val statusIcon = if (watched) Icons.Outlined.Check else Icons.Outlined.RadioButtonUnchecked
    val click = Modifier.combinedClickable(
        onClickLabel = if (selecting) "切换选择" else "查看分集详情",
        onClick = onClick,
        onLongClickLabel = if (quickMark) action else "批量选择",
        onLongClick = onLongClick,
    ).semantics {
        stateDescription = state
        if (selecting) selected = chosen
        if (compact) {
            contentDescription = if (favorite) "$title，已收藏" else title
            if (!selecting) customActions = listOf(CustomAccessibilityAction(action) { onWatch(); true })
        }
    }
    val mark: @Composable () -> Unit = {
        if (selecting) {
            Checkbox(checked = chosen, onCheckedChange = null, modifier = Modifier.size(48.dp))
        } else {
            IconButton(onClick = onWatch, modifier = Modifier.semantics { stateDescription = state }) {
                Surface(
                    shape = RoundedCornerShape(radius),
                    color = if (watched) colors.primary else colors.surface,
                ) {
                    Icon(statusIcon, "$action，第 ${episode.number} 集", Modifier.size(36.dp).padding(7.dp))
                }
            }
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
    Surface(
        shape = shape,
        color = background,
        border = if (chosen) BorderStroke(3.dp, colors.tertiary) else null,
    ) {
        val url = posterUrl(episode.stillPath, 300)
        when (mode) {
            EpisodeLayout.List -> Row(
                (if (selecting) click else Modifier).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row((if (selecting) Modifier else click).weight(1f).heightIn(min = 48.dp).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EpisodeStill(url, Modifier.fillMaxWidth(0.30f).aspectRatio(16f / 9).clip(MaterialTheme.shapes.small))
                    Column(Modifier.weight(1f)) { label() }
                }
                Box(Modifier.padding(end = 8.dp)) { mark() }
            }
            EpisodeLayout.Stills -> Column(click.fillMaxWidth()) {
                Box {
                    EpisodeStill(url, Modifier.fillMaxWidth().aspectRatio(16f / 9))
                    Box(Modifier.align(Alignment.TopEnd)) { mark() }
                }
                Column(Modifier.padding(10.dp)) { label() }
            }
            EpisodeLayout.Numbers -> Column(
                click.fillMaxWidth().heightIn(min = 64.dp).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(episode.number.toString(), style = MaterialTheme.typography.titleMedium)
                if (favorite || watched || selecting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (favorite) EpisodeBookmark(description = null)
                        if (watched && !selecting) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp))
                        if (selecting) Icon(if (chosen) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            null, Modifier.size(16.dp))
                    }
                }
            }
        }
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
