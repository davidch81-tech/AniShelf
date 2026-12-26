package dev.davidhua.anishelf.ui

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

// Three 48dp tabs plus their container and the two 56dp edge buttons.
internal fun stackFloatingActions(widthDp: Int): Boolean = widthDp < 304

internal fun expandFloatingTab(widthDp: Int, fontScale: Float): Boolean =
    widthDp >= 380 && fontScale <= 1.3f

@Composable
internal fun showFloatingTabLabel() =
    expandFloatingTab(LocalConfiguration.current.screenWidthDp, LocalDensity.current.fontScale)

@Composable
internal fun floatingSideOffset() = if (stackFloatingActions(LocalConfiguration.current.screenWidthDp)) 74.dp else 10.dp

@Composable
internal fun floatingContentPadding() = floatingSideOffset() + 68.dp

@Composable
internal fun FloatingPageAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: LibraryBackdrop? = null,
) {
    val colors = MaterialTheme.colorScheme
    val tint = colors.surfaceContainerHigh
    Surface(
        onClick = onClick,
        modifier = modifier.size(56.dp).semantics { role = Role.Button },
        shape = CircleShape,
        color = if (backdrop == null) tint else Color.Transparent,
        contentColor = colors.onSurfaceVariant,
        shadowElevation = 6.dp,
    ) {
        val glass = if (backdrop == null) Modifier else Modifier.clip(CircleShape).libraryGlass(backdrop, tint)
        Box(Modifier.fillMaxSize().then(glass), contentAlignment = Alignment.Center) {
            Icon(icon, label)
        }
    }
}

@Composable
internal fun rememberNavigationScroll(onVisibility: (Boolean) -> Unit): NestedScrollConnection {
    val callback = rememberUpdatedState(onVisibility)
    val threshold = with(LocalDensity.current) { 20.dp.toPx() }
    return remember(threshold) {
        object : NestedScrollConnection {
            private var distance = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // Include overscroll so the bar can be restored at either end of a short list.
                val delta = if (consumed.y != 0f) consumed.y else available.y.coerceAtLeast(0f)
                if (delta == 0f) return Offset.Zero
                distance = if (distance * delta < 0f) delta else distance + delta
                if (kotlin.math.abs(distance) >= threshold) {
                    callback.value(distance > 0f)
                    distance = 0f
                }
                return Offset.Zero
            }
        }
    }
}

@Composable
internal fun PageBackButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
    }
}

@Composable
internal fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var enabled by remember(manager) { mutableStateOf(manager?.isTouchExplorationEnabled == true) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled = it }
        manager?.addTouchExplorationStateChangeListener(listener)
        onDispose { manager?.removeTouchExplorationStateChangeListener(listener) }
    }
    return enabled
}
