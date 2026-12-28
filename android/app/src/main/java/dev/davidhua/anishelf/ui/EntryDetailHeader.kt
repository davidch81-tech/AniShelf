@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.davidhua.anishelf.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import dev.davidhua.anishelf.ui.theme.LocalThemeDarkFraction
import dev.davidhua.anishelf.ui.theme.LocalThemeReducedMotion
import dev.davidhua.anishelf.ui.theme.blendSchemes
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.ui.theme.schemeForAccent

@Composable
internal fun entryDetailColors(accent: Color?): ColorScheme? {
    val darkFraction = LocalThemeDarkFraction.current
    val reducedMotion = LocalThemeReducedMotion.current
    val weight by animateFloatAsState(
        targetValue = if (accent == null) 0f else 1f,
        animationSpec = tween(if (reducedMotion) 0 else 320),
        label = "artworkPaletteWeight",
    )
    if (accent == null || weight == 0f) return null
    val base = MaterialTheme.colorScheme
    val light = remember(accent) { schemeForAccent(accent, dark = false) }
    val dark = remember(accent) { schemeForAccent(accent, dark = true) }
    return remember(base, light, dark, darkFraction, weight) {
        blendSchemes(base, blendSchemes(light, dark, darkFraction), weight)
    }
}

@Composable
internal fun DetailHeroArtwork(
    item: EntryEntity,
    reduceMotion: Boolean,
    scrollProgress: () -> Float,
    scrollOffset: () -> Int,
) {
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .aspectRatio(16f / 10f)
            .clipToBounds()
            .background(surface),
    ) {
        val artworkModifier = Modifier.fillMaxSize().graphicsLayer {
            if (!reduceMotion) {
                translationY = scrollOffset() * 0.30f
                alpha = 1f - 0.75f * scrollProgress()
            }
        }
        val hero = backdropUrl(item.backdropPath) ?: posterUrl(item.posterPath, 780)
        Artwork(hero, artworkModifier, title = item.title, description = "作品剧照")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to surface.copy(alpha = 0.50f),
                        0.25f to Color.Transparent,
                        0.56f to Color.Transparent,
                        1.00f to surface,
                    ),
                ),
        )
    }
}

@Composable
internal fun DetailNavigationBar(
    title: String,
    scrollProgress: Float,
    reduceMotion: Boolean,
    onBack: () -> Unit,
    actions: @Composable ((Color) -> Unit)? = null,
) {
    val compact = if (scrollProgress >= 0.85f) 1f else 0f
    val barBgAlpha = if (reduceMotion) compact else ((scrollProgress - 0.35f) / 0.50f).coerceIn(0f, 1f)
    val titleAlpha = if (reduceMotion) compact else ((scrollProgress - 0.55f) / 0.30f).coerceIn(0f, 1f)
    val iconColor = if (barBgAlpha > 0.6f) MaterialTheme.colorScheme.onSurface else Color.White

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = barBgAlpha))
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp),
            ) {
                Box(
                    Modifier.size(40.dp).background(
                        Color.Black.copy(alpha = 0.50f * (1f - barBgAlpha)),
                        CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "返回",
                        tint = iconColor,
                    )
                }
            }
            if (titleAlpha > 0f) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).alpha(titleAlpha),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            actions?.invoke(iconColor)
        }
    }
}

@Composable
internal fun DetailQuickActions(
    isFavorite: Boolean,
    onOpenClick: () -> Unit,
    onShareClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val haptics = rememberHaptics()
    data class ActionDef(
        val favorite: Boolean,
        val icon: ImageVector,
        val label: String,
        val checked: Boolean,
        val onClick: () -> Unit,
    )

    val items = listOf(
        ActionDef(false, Icons.AutoMirrored.Outlined.OpenInNew, "打开", false, onOpenClick),
        ActionDef(false, Icons.Outlined.Share, "分享", false, onShareClick),
        ActionDef(
            true,
            if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            if (isFavorite) "已收藏" else "收藏",
            isFavorite,
        ) {
            haptics.toggle(!isFavorite)
            onFavoriteToggle()
        },
        ActionDef(false, Icons.Outlined.MoreHoriz, "更多", false, onMoreClick),
    )

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val buttonsPerRow = if (maxWidth >= 272.dp * fontScale) 4 else 2
        val spacing = ButtonGroupDefaults.ConnectedSpaceBetween
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            items.chunked(buttonsPerRow).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    row.forEachIndexed { index, action ->
                        val colors = MaterialTheme.colorScheme
                        val shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            row.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        }
                        val modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                        val padding = PaddingValues(4.dp)
                        val content: @Composable RowScope.() -> Unit = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(action.icon, null, Modifier.size(18.dp))
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = action.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (action.checked) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                        if (!action.favorite) {
                            Button(
                                onClick = action.onClick,
                                modifier = modifier,
                                shape = shapes.shape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.surfaceContainerHighest,
                                    contentColor = colors.onSurface,
                                ),
                                contentPadding = padding,
                                content = content,
                            )
                        } else {
                            ToggleButton(
                                checked = action.checked,
                                onCheckedChange = { action.onClick() },
                                modifier = modifier,
                                shapes = shapes,
                                colors = ToggleButtonDefaults.toggleButtonColors(
                                    containerColor = colors.surfaceContainerHighest,
                                    contentColor = colors.onSurface,
                                    checkedContainerColor = colors.primary,
                                    checkedContentColor = colors.onPrimary,
                                ),
                                contentPadding = padding,
                                content = content,
                            )
                        }
                    }
                }
            }
        }
    }
}
