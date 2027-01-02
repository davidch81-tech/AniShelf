package dev.davidhua.anishelf.widget

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.ui.ViewingCompletionDialog
import dev.davidhua.anishelf.ui.theme.AniShelfTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WidgetGapActivity : ComponentActivity() {
    private enum class Step { GAP, MARK, COMPLETION, FINISH_WORK }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as AniShelfApp
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        val entry = intent.getLongExtra("entry", -1)
        val season = intent.getIntExtra("season", -1)
        val episode = intent.getIntExtra("episode", -1)
        fun close(message: String? = null) {
            if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            app.refreshWidgets()
            finish()
        }

        val gap = intent.getBooleanExtra("gap", true)
        val stale = "观看进度已变化，请重新查看"
        setContent {
            var step by rememberSaveable { mutableStateOf(if (gap) Step.GAP else Step.MARK) }
            var title by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(step) {
                try {
                    if (withContext(Dispatchers.IO) { app.widgetKind(widget) } != Kind.Watch) {
                        close(stale)
                        return@LaunchedEffect
                    }
                    when (step) {
                        Step.GAP -> {
                            title = withContext(Dispatchers.IO) {
                                app.container.widgetStep(entry, season, episode, confirmedGap = true)?.entry?.displayTitle
                            }
                            if (title == null) close(stale)
                        }
                        Step.MARK -> {
                            val result = withContext(Dispatchers.IO) {
                                app.container.markFromWidget(entry, season, episode, confirmedGap = gap, fromActivity = true)
                            }
                            when (result) {
                                WidgetMark.STALE -> close(stale)
                                WidgetMark.MARKED -> close()
                                WidgetMark.CONFIRM_COMPLETION -> {
                                    app.refreshWidgets()
                                    step = Step.COMPLETION
                                }
                            }
                        }
                        Step.COMPLETION -> Unit
                        Step.FINISH_WORK -> {
                            val confirmed = withContext(Dispatchers.IO) {
                                app.container.repository.confirmWatchCompletion(entry)
                            }
                            close(if (confirmed) null else stale)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    close("未能更新观看进度，请重试")
                }
            }
            AniShelfTheme {
                when (step) {
                    Step.GAP -> title?.let { work ->
                        AlertDialog(
                            onDismissRequest = { finish() },
                            title = { Text("将第${episode}集标为已看？") },
                            text = { Text("《$work》第${season}季已有后续集数标为已看。这次只会标记第${episode}集。") },
                            dismissButton = { TextButton(onClick = { finish() }) { Text("取消") } },
                            confirmButton = {
                                Button(onClick = { step = Step.MARK }) { Text("标记第${episode}集") }
                            }
                        )
                    }
                    Step.COMPLETION -> ViewingCompletionDialog { accepted ->
                        if (accepted) step = Step.FINISH_WORK else finish()
                    }
                    else -> Unit
                }
            }
        }
    }
}
