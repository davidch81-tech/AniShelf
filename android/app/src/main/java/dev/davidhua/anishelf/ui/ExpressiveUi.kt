@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// Poster accents and the custom palettes can be translucent or very close to the surface.
@Composable
internal fun ExpressivePage(
    colors: ColorScheme = MaterialTheme.colorScheme,
    content: @Composable () -> Unit,
) {
    val surface = colors.surface
    val needsLight = surface.luminance() < 0.18f
    val foreground = if (needsLight) Color.White else Color.Black
    var accent = colors.primary.copy(alpha = 1f)
    for (step in 1..10) {
        val ratio = (accent.luminance() + .05f) / (surface.luminance() + .05f)
        if (ratio >= 4.5f || ratio <= 1f / 4.5f) break
        accent = lerp(accent, foreground, .12f)
    }
    MaterialExpressiveTheme(
        colorScheme = colors.copy(
            primary = accent,
            onPrimary = if (accent.luminance() > .179f) Color.Black else Color.White,
            primaryContainer = colors.primaryContainer.compositeOver(surface),
            secondaryContainer = colors.secondaryContainer.compositeOver(surface),
            tertiaryContainer = colors.tertiaryContainer.compositeOver(surface),
        ),
        content = content,
    )
}

@Composable
internal fun DetailPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), content = content)
    }
}

// Balance four options as two pairs instead of leaving the fourth option on a row by itself.
internal fun choiceColumnCount(count: Int, availablePx: Int, minimumPx: Int): Int {
    val capacity = (availablePx / minimumPx).coerceIn(1, count)
    return if (count == 4 && capacity == 3) 2 else capacity
}

/** Keep every choice visible even at large font scales and in a narrow multi-window layout. */
@Composable
internal fun <T> ChoiceButtons(
    choices: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val haptics = rememberHaptics()
    if (choices.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge
    val labelWidth = choices.maxOf { (_, label) -> measurer.measure(label, style).size.width }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = with(androidx.compose.ui.platform.LocalDensity.current) {
            choiceColumnCount(
                count = choices.size,
                availablePx = constraints.maxWidth,
                minimumPx = (labelWidth + 14.dp.roundToPx()).coerceAtLeast(48.dp.roundToPx()),
            )
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            choices.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    group.forEachIndexed { index, (value, label) ->
                        ToggleButton(
                            checked = value == selected,
                            onCheckedChange = {
                                if (value != selected) {
                                    haptics.tick()
                                    onSelect(value)
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shapes = when {
                                group.size == 1 -> ToggleButtonDefaults.shapes()
                                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                index == group.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            colors = ToggleButtonDefaults.toggleButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                checkedContainerColor = MaterialTheme.colorScheme.primary,
                                checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        ) {
                            Text(label, textAlign = TextAlign.Center, style = style)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .toggleable(checked, role = Role.Switch) { haptics.toggle(it); onChange(it) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp, top = 6.dp, bottom = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null, thumbContent = if (checked) {
            { Icon(Icons.Outlined.Check, null, Modifier.size(SwitchDefaults.IconSize)) }
        } else null)
    }
}
