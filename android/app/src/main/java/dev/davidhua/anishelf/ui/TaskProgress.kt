@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp

private fun Modifier.waitingFor(label: String) = clearAndSetSemantics {
    contentDescription = label
    liveRegion = LiveRegionMode.Polite
    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
}

@Composable
internal fun ContentLoading(label: String, modifier: Modifier = Modifier) {
    LoadingIndicator(modifier.waitingFor(label))
}

@Composable
internal fun TaskProgress(label: String, modifier: Modifier = Modifier) {
    LinearProgressIndicator(modifier.fillMaxWidth().waitingFor(label))
}

// The surrounding button supplies the description when its text already names the task.
@Composable
internal fun InlineProgress(label: String? = null) {
    val modifier = Modifier.size(18.dp)
    CircularProgressIndicator(
        modifier = if (label == null) modifier.clearAndSetSemantics { } else modifier.waitingFor(label),
        strokeWidth = 2.dp,
    )
}
