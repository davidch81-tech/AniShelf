package dev.davidhua.anishelf.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

internal val FavoriteContainerColor = Color(0xFFB34B00)
internal val FavoriteContentColor = Color.White

@Composable
internal fun favoriteIconColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() < 0.35f) Color(0xFFFFAE73)
    else FavoriteContainerColor
