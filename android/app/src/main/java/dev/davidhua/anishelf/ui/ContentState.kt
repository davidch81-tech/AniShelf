package dev.davidhua.anishelf.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// A null wrapper means Room has not emitted. A null value means it confirmed absence.
internal data class LocalRecord<T>(val value: T?)

internal fun Context.networkFailure(message: String): String {
    val connectivity = getSystemService(ConnectivityManager::class.java)
    val offline = runCatching { connectivity != null && connectivity.activeNetwork == null }.getOrDefault(false)
    return if (offline) "当前没有网络连接，恢复连接后可重试。" else message
}

@Composable
internal fun ContentState(
    message: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    action: String = "重试",
    onAction: (() -> Unit)? = null,
    secondaryAction: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Lazy list items have unbounded height. Their parent already owns scrolling.
        val scrolling = if (constraints.hasBoundedHeight) {
            Modifier.verticalScroll(rememberScrollState())
        } else {
            Modifier
        }
        Column(
            scrolling.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) ContentLoading(message)
            Text(
                message,
                modifier = if (loading) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (onAction != null) Button(onClick = onAction) { Text(action) }
            secondaryAction?.invoke()
        }
    }
}

@Composable
internal fun RetryNotice(message: String, onRetry: () -> Unit) {
    SheetError(message)
    TextButton(onClick = onRetry) { Text("重试") }
}
