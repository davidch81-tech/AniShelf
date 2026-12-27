package dev.davidhua.anishelf.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
internal fun rememberDetailFeedback(vm: DetailViewModel): SnackbarHostState {
    val snackbar = remember { SnackbarHostState() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { vm.events.collect { snackbar.showSnackbar(it) } }
            launch {
                vm.undo.collectLatest { batch ->
                    if (batch != null) {
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar(
                            "已更新 ${batch.edits.size} 集",
                            actionLabel = "撤销",
                            withDismissAction = true,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) vm.undoWatch(batch)
                        else vm.dismissUndo(batch)
                    }
                }
            }
        }
    }
    return snackbar
}

@Composable
internal fun DetailCompletionPrompt(vm: DetailViewModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val completion by vm.completionPrompt.collectAsStateWithLifecycle()
    if (state == Lifecycle.State.RESUMED && completion) ViewingCompletionDialog(vm::finishCompletion)
}
