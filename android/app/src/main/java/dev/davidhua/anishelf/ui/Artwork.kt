package dev.davidhua.anishelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.davidhua.anishelf.data.EntryEntity

@Composable
internal fun PosterImage(
    entry: EntryEntity,
    modifier: Modifier = Modifier,
    width: Int = 342,
    description: String? = null,
) = PosterImage(entry.displayTitle, entry.posterPath, modifier, width, description)

@Composable
internal fun PosterImage(
    title: String,
    posterPath: String?,
    modifier: Modifier = Modifier,
    width: Int = 342,
    description: String? = null,
) {
    Artwork(posterUrl(posterPath, width), modifier.fillMaxSize(), title, description)
}

internal fun artworkInitial(title: String): String {
    val trimmed = title.trimStart()
    if (trimmed.isEmpty()) return ""
    return trimmed.substring(0, trimmed.offsetByCodePoints(0, 1))
}

/** The caller owns the frame and clipping. Adjacent titles already label decorative images. */
@Composable
internal fun Artwork(
    url: String?,
    modifier: Modifier,
    title: String = "",
    description: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    var failed by remember(url) { mutableStateOf(false) }
    val placeholder = url == null || failed
    val initial = if (placeholder) artworkInitial(title) else ""
    Box(
        modifier = modifier
            .background(if (initial.isEmpty()) colors.surfaceContainerHigh else colors.secondaryContainer)
            .clearAndSetSemantics {
                if (description != null) {
                    contentDescription = if (placeholder) "$description，图片不可用" else description
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                onLoading = { failed = false },
                onError = { failed = true },
                onSuccess = { failed = false },
            )
        }
        if (initial.isNotEmpty()) {
            Text(
                initial, style = MaterialTheme.typography.titleLarge,
                color = colors.onSecondaryContainer, maxLines = 1,
            )
        } else if (placeholder) {
            Icon(
                if (failed) Icons.Outlined.BrokenImage else Icons.Outlined.Movie,
                contentDescription = null, modifier = Modifier.size(32.dp), tint = colors.onSurfaceVariant,
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun PosterCard(entry: EntryEntity, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val action = if (onLongClick == null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "更多操作")
    }
    Column(action) {
        Card(shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            PosterImage(entry)
        }
        Spacer(Modifier.height(6.dp))
        Text(entry.displayTitle, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            progressText(entry),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
