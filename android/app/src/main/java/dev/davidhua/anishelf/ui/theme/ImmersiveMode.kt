package dev.davidhua.anishelf.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 页面级的“强制深色”开关。
 *
 * 竖屏 CoverFlow 需要整屏沉浸，因此由 LibraryScreen 打开，
 * MainActivity 读取后把整个应用临时切成深色（仅影响这一个界面状态）。
 */
object ImmersiveMode {
    /** 横屏 CoverFlow：隐藏 Tab / 搜索 / 展示格式等所有 chrome。 */
    var hideChrome by mutableStateOf(false)
    var forceDark by mutableStateOf(false)
}
