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
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.ui.theme.AniShelfTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WidgetGapActivity : ComponentActivity() {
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

        setContent {
            var title by remember { mutableStateOf<String?>(null) }
            var saving by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            LaunchedEffect(Unit) {
                try {
                    title = withContext(Dispatchers.IO) {
                        if (app.widgetKind(widget) == Kind.Watch)
                            app.container.widgetStep(entry, season, episode, confirmedGap = true)?.entry?.title
                        else null
                    }
                    if (title == null) close("观看进度已变化，请重新查看")
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    close("未能读取观看进度，请重试")
                }
            }
            val work = title ?: return@setContent
            AniShelfTheme {
                AlertDialog(
                    onDismissRequest = { if (!saving) finish() },
                    title = { Text("将第${episode}集标为已看？") },
                    text = { Text("《$work》第${season}季已有后续集数标为已看。这次只会标记第${episode}集。") },
                    dismissButton = {
                        TextButton(enabled = !saving, onClick = { finish() }) { Text("取消") }
                    },
                    confirmButton = {
                        Button(enabled = !saving, onClick = {
                            if (saving) return@Button
                            saving = true
                            scope.launch {
                                try {
                                    val updated = withContext(Dispatchers.IO) {
                                        app.widgetKind(widget) == Kind.Watch &&
                                            app.container.markFromWidget(entry, season, episode, confirmedGap = true)
                                    }
                                    close(if (updated) null else "观看进度已变化，请重新查看")
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    close("未能更新观看进度，请重试")
                                }
                            }
                        }) { Text("标记第${episode}集") }
                    }
                )
            }
        }
    }
}
