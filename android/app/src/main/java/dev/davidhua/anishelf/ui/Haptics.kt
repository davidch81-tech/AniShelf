package dev.davidhua.anishelf.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** 统一的触感反馈：tick 轻、select 重一点。 */
@Stable
class Haptics(private val feedback: HapticFeedback) {
    fun tick() {
        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun select() {
        feedback.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun toggle(on: Boolean) {
        feedback.performHapticFeedback(
            if (on) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
        )
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    return remember(feedback) { Haptics(feedback) }
}
