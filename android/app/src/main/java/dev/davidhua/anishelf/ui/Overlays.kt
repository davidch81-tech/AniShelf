package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(
    onDismiss: () -> Unit,
    dismissEnabled: Boolean = true,
    gesturesEnabled: Boolean = true,
    showDragHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    // The remembered SheetState must observe changes while a save is in flight.
    val canDismiss by rememberUpdatedState(dismissEnabled)
    AppSheet(
        onDismiss = { if (canDismiss) onDismiss() },
        state = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { canDismiss },
        ),
        gesturesEnabled = gesturesEnabled,
        showDragHandle = showDragHandle,
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSheet(
    onDismiss: () -> Unit,
    state: SheetState,
    dismissOnBack: Boolean = true,
    gesturesEnabled: Boolean = true,
    showDragHandle: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        sheetGesturesEnabled = gesturesEnabled,
        dragHandle = if (gesturesEnabled && showDragHandle) {{ androidx.compose.material3.BottomSheetDefaults.DragHandle() }} else null,
        properties = androidx.compose.material3.ModalBottomSheetProperties(
            shouldDismissOnBackPress = dismissOnBack,
            shouldDismissOnClickOutside = dismissOnBack,
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        content = content,
    )
}

@Composable
internal fun SheetTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun SheetError(message: String) {
    Text(
        message,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(vertical = 4.dp),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
internal fun AppMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = Modifier.widthIn(min = 160.dp, max = 300.dp).heightIn(max = 360.dp),
        content = content,
    )
}

@Composable
internal fun AppSnackbarHost(
    state: SnackbarHostState,
    modifier: Modifier = Modifier,
    aboveNavigation: Boolean = false,
) {
    // The floating controls are 56dp tall and sit 10dp above the system navigation bar.
    SnackbarHost(
        hostState = state,
        modifier = modifier.navigationBarsPadding().imePadding()
            .padding(bottom = if (aboveNavigation) floatingContentPadding() else 0.dp),
    )
}

// A second tap can arrive before the dialog leaves composition.
internal class DialogDecision {
    private var finished = false

    fun finish(onDismiss: () -> Unit, onConfirm: (() -> Unit)? = null) {
        if (finished) return
        finished = true
        onDismiss()
        onConfirm?.invoke()
    }
}

@Composable
internal fun InputDialog(
    title: String,
    action: String,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    ActionDialog(title, action, enabled, false, onDismiss, onConfirm, content)
}

@Composable
internal fun ConfirmAction(
    title: String,
    message: String,
    action: String,
    onDismiss: () -> Unit,
    enabled: Boolean = true,
    onConfirm: () -> Unit,
) {
    ActionDialog(title, action, enabled, true, onDismiss, onConfirm) { Text(message) }
}

@Composable
private fun ActionDialog(
    title: String,
    action: String,
    enabled: Boolean,
    destructive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    val decision = remember { DialogDecision() }
    val cancel = { decision.finish(onDismiss) }
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { content() } },
        confirmButton = {
            TextButton(
                enabled = enabled,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                ),
                onClick = { decision.finish(onDismiss, onConfirm) },
            ) { Text(action) }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("取消") } },
    )
}

@Composable
internal fun RemoveReminderDialog(title: String, onDismiss: () -> Unit, onRemove: () -> Unit) {
    ConfirmAction(
        title = "移除播出提醒？",
        message = "将停止「$title」的播出提醒。作品和观看进度会保留，可在详情页重新订阅。",
        action = "移除提醒",
        onDismiss = onDismiss,
        onConfirm = onRemove,
    )
}

@Composable
internal fun DeleteEntryDialog(title: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    ConfirmAction(
        title = "从资料库删除？",
        message = "将从本机删除「$title」及其评分、观看进度、笔记、分集收藏和提醒设置。该作品将不再显示在分类中，分类和其他作品会保留。此操作无法撤销。",
        action = "删除作品",
        onDismiss = onDismiss,
        onConfirm = onDelete,
    )
}


// Activity result launchers can fail on devices without a document or photo picker.
internal fun launchPicker(onFailure: () -> Unit, launch: () -> Unit) {
    try {
        launch()
    } catch (_: android.content.ActivityNotFoundException) {
        onFailure()
    } catch (_: SecurityException) {
        onFailure()
    }
}
