package dev.davidhua.anishelf.ui

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

internal enum class EpisodeDragAction {
    Select, Deselect;

    fun applyTo(selected: Set<Int>, crossed: Iterable<Int>): Set<Int> =
        if (this == Select) selected + crossed else selected - crossed

    companion object {
        fun forStart(selected: Boolean) = if (selected) Deselect else Select
    }
}

internal data class EpisodeHit(val index: Int, val bounds: Rect)

@Composable
internal fun Modifier.episodeDragSelection(
    scrollState: ScrollableState,
    gestureKey: Any,
    visibleItems: () -> List<EpisodeHit>,
    isSelected: (Int) -> Boolean,
    onSelect: (IntRange, EpisodeDragAction) -> Unit,
): Modifier {
    val items by rememberUpdatedState(visibleItems)
    val select by rememberUpdatedState(onSelect)
    val selected by rememberUpdatedState(isSelected)
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val speed = with(LocalDensity.current) { 960.dp.toPx() }
    var pointer by remember(scrollState, gestureKey) { mutableStateOf<Offset?>(null) }
    var viewportHeight by remember(scrollState, gestureKey) { mutableIntStateOf(0) }
    var previous by remember(scrollState, gestureKey) { mutableStateOf<Int?>(null) }

    var action by remember(scrollState, gestureKey) { mutableStateOf(EpisodeDragAction.Select) }

    fun selectAt(position: Offset, allowEdge: Boolean): Boolean {
        val visible = items()
        val hit = visible.firstOrNull { it.bounds.contains(position) }
            ?: if (allowEdge) {
                val column = visible.filter {
                    position.x >= it.bounds.left && position.x < it.bounds.right &&
                        it.bounds.bottom > 0f && it.bounds.top < viewportHeight
                }
                when {
                    position.y < edge -> column.firstOrNull()
                    position.y > viewportHeight - edge -> column.lastOrNull()
                    else -> null
                }
            } else null
        val index = hit?.index ?: return false
        val start = previous
        if (start != index) {
            if (start == null) action = EpisodeDragAction.forStart(selected(index))
            val crossed = if (start == null) index..index else minOf(start, index)..maxOf(start, index)
            select(crossed, action)
            previous = index
        }
        return true
    }

    val dragging = pointer != null
    LaunchedEffect(scrollState, gestureKey, dragging, edge, speed) {
        if (!dragging) return@LaunchedEffect
        scrollState.scroll(MutatePriority.UserInput) {
            var lastFrame = withFrameNanos { it }
            while (true) {
                val frame = withFrameNanos { it }
                val position = pointer ?: break
                val zone = edge.coerceAtMost(viewportHeight / 3f)
                if (zone > 0f) {
                    val up = ((zone - position.y) / zone).coerceIn(0f, 1f)
                    val down = ((position.y - viewportHeight + zone) / zone).coerceIn(0f, 1f)
                    val seconds = ((frame - lastFrame) / 1_000_000_000f).coerceAtMost(0.05f)
                    if (up > 0f || down > 0f) {
                        scrollBy(speed * (down * down - up * up) * seconds)
                        selectAt(position, allowEdge = true)
                    }
                }
                lastFrame = frame
            }
        }
    }

    return pointerInput(scrollState, gestureKey, edge) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (items().none { it.bounds.contains(down.position) }) return@awaitEachGesture
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            viewportHeight = size.height
            if (!selectAt(held.position, allowEdge = false)) return@awaitEachGesture
            held.consume()
            pointer = held.position
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == held.id } ?: break
                    change.consume()
                    if (change.pressed) {
                        pointer = change.position
                        selectAt(change.position, allowEdge = true)
                    }
                } while (change.pressed)
            } finally {
                pointer = null
                previous = null
            }
        }
    }
}
