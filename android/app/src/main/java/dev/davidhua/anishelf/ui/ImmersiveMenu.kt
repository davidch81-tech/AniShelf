package dev.davidhua.anishelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.Icon

/** 沉浸模式（黑灰白）下的弹出菜单容器：圆角矩形 + 阴影，从锚点向下弹。 */
@Composable
fun ImmersiveMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    dark: Boolean,
    offset: IntOffset = IntOffset.Zero,
    alignment: Alignment = Alignment.TopStart,
    width: androidx.compose.ui.unit.Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (!expanded) {
            closing = true
            kotlinx.coroutines.delay(130)
            onDismiss()
            closing = false
        }
    }
    Popup(
        alignment = alignment,
        offset = offset,
        onDismissRequest = { closing = true },
        properties = PopupProperties(focusable = true),
    ) {
        MaterialTheme(
            colorScheme = if (dark) immersiveGrayScheme else MaterialTheme.colorScheme,
        ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = !closing,
            enter = androidx.compose.animation.fadeIn(
                androidx.compose.animation.core.tween(120),
            ) + androidx.compose.animation.expandVertically(
                animationSpec = androidx.compose.animation.core.tween(170),
                expandFrom = Alignment.Top,
            ),
            exit = androidx.compose.animation.fadeOut(
                androidx.compose.animation.core.tween(90),
            ) + androidx.compose.animation.shrinkVertically(
                animationSpec = androidx.compose.animation.core.tween(120),
                shrinkTowards = Alignment.Top,
            ),
        ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (dark) Color(0xFF1C1C1E) else MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 14.dp,
            tonalElevation = 0.dp,
            modifier = if (width != null) Modifier.width(width) else Modifier,
        ) {
            Column(
                modifier = Modifier
                    .background(Color.Transparent)
                    .padding(vertical = 4.dp),
                content = content,
            )
        }
        }
    }
    }
}

/** 菜单项：深色模式白字，普通模式跟随主题。 */
@Composable
fun ImmersiveMenuItem(
    label: String,
    dark: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (dark) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (dark) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 菜单分隔线（深色下用白色低透明度）。 */
@Composable
fun ImmersiveMenuDivider(dark: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .height(1.dp)
            .background(
                if (dark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant,
            ),
    )
}

/** 沉浸模式专用：黑灰白配色，忽略莫奈/主题取色。 */
val immersiveGrayScheme = androidx.compose.material3.darkColorScheme(
    primary = Color.White,
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF2E2E30),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFBFBFC2),
    onSecondary = Color(0xFF111111),
    secondaryContainer = Color(0xFF2A2A2D),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFBFBFC2),
    tertiaryContainer = Color(0xFF2A2A2D),
    onTertiaryContainer = Color.White,
    background = Color(0xFF1C1C1E),
    onBackground = Color.White,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF232326),
    onSurfaceVariant = Color(0xFFCCCCCC),
    surfaceContainerHighest = Color(0xFF2A2A2D),
    surfaceContainerHigh = Color(0xFF232326),
    surfaceContainer = Color(0xFF1E1E21),
    surfaceContainerLow = Color(0xFF1A1A1C),
    surfaceContainerLowest = Color(0xFF141416),
    outline = Color(0xFF8A8A8E),
    outlineVariant = Color(0xFF3A3A3D),
)
