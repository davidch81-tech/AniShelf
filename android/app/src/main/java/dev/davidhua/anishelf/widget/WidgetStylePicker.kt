package dev.davidhua.anishelf.widget

import android.graphics.RectF
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun StylePicker(
    kind: Kind, bounds: Bounds, labels: List<String>, selected: Int, enabled: Boolean,
    shapes: Boolean = false, onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val section = when {
        shapes -> "海报形状"
        kind == Kind.Notes -> "显示条数"
        else -> "样式"
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(section, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleSmall, color = colors.primary)
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            // Keep all options visible, including with large accessibility fonts.
            val minWidth = (if (kind == Kind.Notes) 122.dp else 78.dp) * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val columns = when {
                maxWidth >= minWidth * labels.size -> labels.size
                maxWidth >= minWidth * 2 -> 2
                else -> 1
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                labels.indices.toList().chunked(columns).forEach { indices ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (index in indices) {
                            val active = index == selected
                            val paper = if (active) lerp(colors.surfaceContainerHigh, colors.primary, .13f)
                                else colors.surfaceContainerHigh
                            Surface(selected = active, enabled = enabled, onClick = { onSelect(index) },
                                modifier = Modifier.weight(1f).fillMaxHeight(), shape = MaterialTheme.shapes.large,
                                color = paper, contentColor = if (active) colors.primary else colors.onSurfaceVariant,
                                border = if (active) BorderStroke(2.dp, colors.primary) else null) {
                                Box(contentAlignment = Alignment.Center) {
                                    Column(Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        StyleGlyph(kind, bounds.compact, index, shapes, paper)
                                        Text(labels[index], textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.labelMedium)
                                    }
                                    if (active) Icon(Icons.Rounded.Check, null,
                                        Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp)
                                            .background(colors.primary, CircleShape).padding(2.dp),
                                        tint = colors.onPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleGlyph(kind: Kind, compact: Boolean, index: Int, shapes: Boolean, paper: Color) {
    val ink = LocalContentColor.current
    val soft = lerp(paper, ink, .4f)
    val base = if (compact) kind.compact else kind.wide
    Canvas(Modifier.size(54.dp, 38.dp)) {
        // Draw in the same coordinate system as the widget paths, scaled into a tiny swatch.
        withTransform({ scale(size.width / 240f, size.height / 168f, Offset.Zero) }) {
            fun bar(x: Float, y: Float, w: Float, h: Float, color: Color, radius: Float = h / 2f) {
                drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(radius))
            }
            when {
                shapes || index == base.size -> {
                    val shape = if (shapes) PosterShape.entries[index] else PosterShape.ARCH
                    repeat(3) { i ->
                        val layout = shape.layout(kind, i, 72, 168, 1f)
                        val x = 4f + i * 80f
                        val rect = RectF(x, layout.top.toFloat(), x + 72f, 168f - layout.bottom)
                        val corners = listOf(layout.topLeft, layout.topRight, layout.bottomRight, layout.bottomLeft)
                        val path = android.graphics.Path().apply {
                            addRoundRect(rect, FloatArray(8) { corners[it / 2] }, android.graphics.Path.Direction.CW)
                        }
                        drawPath(path.asComposePath(), if (i == 1) ink else soft)
                        if (shape == PosterShape.TICKET) {
                            drawCircle(paper, 10f, Offset(x, 110f))
                            drawCircle(paper, 10f, Offset(x + 72f, 110f))
                            bar(x + 17f, 131f, 38f, 8f, paper)
                        }
                    }
                }
                kind == Kind.Notes -> {
                    val count = if (index == 0) 2 else 1
                    repeat(count) { i ->
                        val top = 6f + i * 84f
                        bar(14f, top, 212f, 168f / count - 12f, soft, 18f)
                        repeat(if (count == 2) 2 else 4) { line ->
                            bar(38f, top + 18f + line * 26f, if (line % 2 == 0) 150f else 108f, 10f, ink)
                        }
                    }
                }
                kind == Kind.Shelf -> {
                    val rect = RectF(38f, 2f, 202f, 166f)
                    when (index) {
                        1 -> drawPath(ticket(rect).asComposePath(), soft)
                        2 -> drawPath(petals(rect).asComposePath(), soft)
                        else -> bar(38f, 2f, 164f, 164f, soft, 28f)
                    }
                    bar(74f, 74f, 92f, 12f, ink)
                    bar(74f, 98f, 60f, 10f, ink)
                }
                kind == Kind.Stack || !compact -> {
                    val irregular = if (kind == Kind.Watch) index == 1 else index == 0
                    repeat(3) { i ->
                        val top = 6f + 55f * i
                        val color = if (i == 0) ink else soft
                        if (irregular) {
                            val rect = RectF(if (i == 1) 35f else 8f, top, if (i == 2) 202f else 232f, top + 46f)
                            drawPath(asymmetric(rect, i).asComposePath(), color)
                        } else bar(8f, top, 224f, 46f, color, 14f)
                    }
                }
                kind == Kind.Next && index == 1 -> {
                    drawCircle(soft, 82f, Offset(120f, 84f))
                    bar(64f, 62f, 112f, 27f, ink)
                    bar(85f, 102f, 70f, 12f, ink)
                }
                kind == Kind.Watch && index == 0 -> {
                    bar(34f, 4f, 172f, 102f, soft)
                    bar(34f, 114f, 172f, 50f, ink)
                }
                (kind == Kind.Next && index == 0) || (kind == Kind.Watch && index == 2) -> {
                    drawPath(asymmetric(RectF(40f, 24f, 200f, 164f), 0).asComposePath(), soft)
                    bar(118f, 2f, 98f, 46f, ink)
                    bar(61f, 122f, 72f, 12f, ink)
                }
                else -> {
                    bar(40f, 4f, 160f, 160f, soft, 28f)
                    bar(60f, 96f, 104f, 14f, ink)
                    bar(60f, 124f, 70f, 10f, ink)
                }
            }
        }
    }
}
