package dev.davidhua.anishelf.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 只允许「CoverFlow（资料库）」使用横屏；其它页面一律竖屏。
 */
object OrientationPolicy {
    var coverFlowActive by mutableStateOf(false)
}
