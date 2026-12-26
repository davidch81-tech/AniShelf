@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.davidhua.anishelf.ui

import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.ui.theme.PagePadding
import dev.davidhua.anishelf.ui.theme.PanelShape

@Composable
internal fun DetailPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = PanelShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = PagePadding, vertical = 14.dp), content = content)
    }
}

// Balance four options as two pairs instead of leaving the fourth option on a row by itself.
internal fun choiceColumnCount(count: Int, availablePx: Int, minimumPx: Int, gapPx: Int = 0): Int {
    val capacity = ((availablePx.toLong() + gapPx) / (minimumPx + gapPx)).toInt().coerceIn(1, count)
    return if (count == 4 && capacity == 3) 2 else capacity
}

/** Keep every choice visible even at large font scales and in a narrow multi-window layout. */
@Composable
internal fun <T> ChoiceButtons(
    choices: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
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
                gapPx = ButtonGroupDefaults.ConnectedSpaceBetween.roundToPx(),
            )
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            choices.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    group.forEachIndexed { index, (value, label) ->
                        ToggleButton(
                            enabled = enabled,
                            checked = value == selected,
                            onCheckedChange = {
                                if (value != selected) {
                                    haptics.tick()
                                    onSelect(value)
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                role = Role.RadioButton
                                this.selected = value == selected
                            },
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

@Composable
internal fun ChoiceMenuItem(label: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.semantics {
            role = Role.RadioButton
            selected = checked
        },
        trailingIcon = if (checked) ({ Icon(Icons.Outlined.Check, null) }) else null,
        onClick = onClick,
    )
}
