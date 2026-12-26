package dev.davidhua.anishelf.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.roundToInt

// Touch always chooses a star. The zero endpoint of the adjustable control clears the score.
internal fun scoreAtPosition(fraction: Float, rtl: Boolean): Double {
    val position = if (rtl) 1f - fraction else fraction
    return (floor(position * 10).toInt() + 1).coerceIn(1, 10).toDouble()
}

internal fun ratingKeyDelta(key: Key, rtl: Boolean): Float? = when (key) {
    Key.DirectionRight -> if (rtl) -0.5f else 0.5f
    Key.DirectionLeft -> if (rtl) 0.5f else -0.5f
    else -> null
}

internal fun changeRating(score: Double?, stars: Float, commit: (Double?) -> Unit): Boolean {
    if (!stars.isFinite()) return false
    val next = (stars.coerceIn(0f, 5f) * 2).roundToInt().takeIf { it > 0 }?.toDouble()
    if (next == score) return false
    commit(next)
    return true
}

internal fun SemanticsPropertyReceiver.ratingSemantics(score: Double?, commit: (Double?) -> Unit) {
    val stars = ((score ?: 0.0) / 2).toFloat().coerceIn(0f, 5f)
    contentDescription = "我的评分"
    stateDescription = if (score == null) "未评分" else "${stars.toString().removeSuffix(".0")} 星，满分 5 星"
    progressBarRangeInfo = ProgressBarRangeInfo(stars, 0f..5f, steps = 9)
    setProgress { target -> changeRating(score, target, commit) }
}

@Composable
fun StarRating(score: Double?, onScore: (Double?) -> Unit, modifier: Modifier = Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = rememberHaptics()
    val commit by rememberUpdatedState<(Double?) -> Unit> { value ->
        haptics.select()
        onScore(value)
    }
    val currentScore by rememberUpdatedState(score)
    val stars = ((score ?: 0.0) / 2).toFloat()
    var focused by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier.width(240.dp).height(48.dp)
            .then(if (focused) Modifier.border(2.dp, colors.primary, MaterialTheme.shapes.small) else Modifier)
            .semantics { ratingSemantics(score, commit) }
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                val delta = ratingKeyDelta(event.key, rtl) ?: return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown) changeRating(score, stars + delta, commit)
                true
            }
            .focusable()
            .pointerInput(rtl) {
                detectTapGestures { tap ->
                    val picked = scoreAtPosition(tap.x / size.width, rtl)
                    if (picked != currentScore) commit(picked)
                }
            },
    ) {
        for (index in 1..5) {
            val icon = when {
                stars >= index -> Icons.Filled.Star
                stars >= index - 0.5f -> Icons.AutoMirrored.Filled.StarHalf
                else -> Icons.Filled.StarBorder
            }
            Icon(
                icon, contentDescription = null,
                tint = if (stars >= index - 0.5f) colors.primary else colors.outline,
                modifier = Modifier.weight(1f).height(48.dp).padding(5.dp),
            )
        }
    }
}
