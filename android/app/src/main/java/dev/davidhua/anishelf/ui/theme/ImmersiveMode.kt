package dev.davidhua.anishelf.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Full-screen Cover Flow hides the navigation chrome. */
object ImmersiveMode {
    var hideChrome by mutableStateOf(false)
}
