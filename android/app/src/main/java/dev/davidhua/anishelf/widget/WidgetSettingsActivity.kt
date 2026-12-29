package dev.davidhua.anishelf.widget

import dev.davidhua.anishelf.LocalDisplayClock
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.ui.theme.AniShelfTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WidgetSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val widgetKey = AppWidgetManager.EXTRA_APPWIDGET_ID
        val id = intent.getIntExtra(widgetKey, AppWidgetManager.INVALID_APPWIDGET_ID)
        val kind = widgetKind(id) ?: return finish()
        val bounds = widgetBounds(id, kind)
        val initial = options(id, kind).normalized(kind)
        val baseStyles = if (bounds.compact) kind.compact else kind.wide
        val styles = if (kind == Kind.Shelf || kind == Kind.Notes) baseStyles else baseStyles + "竖海报"
        val app = application as AniShelfApp
        setContent {
            AniShelfTheme {
                var style by rememberSaveable(bounds.compact) { mutableIntStateOf(if (initial.usesPosters(kind)) baseStyles.size else initial.style(bounds)) }
                var cover by rememberSaveable { mutableStateOf(initial.cover) }
                var images by rememberSaveable { mutableStateOf(initial.images) }
                var shelfScope by rememberSaveable { mutableStateOf(initial.shelfScope) }
                var categoryId by rememberSaveable { mutableStateOf(initial.categoryId) }
                val repository = app.container.repository
                val folders = if (kind.rotatesLibrary) remember { repository.observeCategories() }
                    .collectAsState(initial = emptyList()).value else emptyList()
                val memberships = if (kind.rotatesLibrary && categoryId != null)
                    remember { repository.observeCategoryRefs() }.collectAsState(initial = emptyList()).value else emptyList()
                val posters = style == baseStyles.size
                var posterShape by rememberSaveable { mutableStateOf(initial.posterShape) }
                var rotation by rememberSaveable { mutableStateOf(initial.rotation) }
                var busy by remember { mutableStateOf(false) }
                var failed by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                val draft = initial.copy(
                    compactStyle = if (kind == Kind.Notes || (bounds.compact && !posters)) style else initial.compactStyle,
                    wideStyle = if (kind == Kind.Notes || (!bounds.compact && !posters)) style else initial.wideStyle,
                    posters = posters, posterShape = posterShape, categoryId = categoryId,
                    cover = cover, images = if (kind == Kind.Stack) images ?: true else images,
                    shelfScope = shelfScope, rotation = rotation
                )
                var preview by remember { mutableStateOf<RemoteViews?>(null) }
                LaunchedEffect(draft, LocalDisplayClock.current, folders, memberships) {
                    failed = false
                    try {
                        val renderer = WidgetRenderer(app)
                        preview = withContext(Dispatchers.IO) { renderer.render(id, kind, draft, bounds, preview = true) }
                        if (kind != Kind.Notes) {
                            withContext(Dispatchers.IO) { renderer.media.downloadPending() }
                            preview = withContext(Dispatchers.IO) { renderer.render(id, kind, draft, bounds, preview = true) }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failed = true
                    }
                }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(kind.label, style = MaterialTheme.typography.headlineMedium)
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                val current = preview
                                if (current == null) {
                                    if (!failed) CircularProgressIndicator()
                                } else {
                                    key(current) {
                                        AndroidView(
                                            modifier = Modifier.width(bounds.width.dp).height(bounds.height.dp),
                                            factory = { context ->
                                                object : FrameLayout(context) {
                                                    override fun onInterceptTouchEvent(event: android.view.MotionEvent) = true
                                                }.apply {
                                                    importantForAccessibility = ViewGroup.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                                                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                                    addView(current.apply(context, this))
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Text(if (kind == Kind.Notes) "显示条数" else "样式", style = MaterialTheme.typography.titleMedium)
                        styles.forEachIndexed { index, label ->
                            Choice(label, index == style, !busy) { style = index }
                        }
                        if (posters) {
                            WidgetMenu("海报形状", posterShape, PosterShape.entries, !busy, { it.label }) {
                                posterShape = it
                            }
                        }
                        if (kind == Kind.Notes) {
                            Text(stringResource(R.string.widget_notes_scroll_hint), style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (posters) "加载海报" else "加载封面或剧照", Modifier.weight(1f))
                                Switch(checked = draft.showImages(kind, bounds),
                                    onCheckedChange = { images = it }, enabled = !busy)
                            }
                            Text("配色", style = MaterialTheme.typography.titleMedium)
                            Choice("系统动态色", !cover, !busy) { cover = false }
                            Choice("封面取色", cover, !busy) { cover = true }
                        }
                        if (kind.rotatesLibrary) {
                            val choices = ShelfScope.entries.map { ShelfChoice(it.label, it) } +
                                folders.map { ShelfChoice("分类 · ${it.name}", ShelfScope.ALL, it.id) }
                            val selected = choices.firstOrNull {
                                if (categoryId != null) it.id == categoryId else it.id == null && it.scope == shelfScope
                            } ?: ShelfChoice("分类不可用，请重选", ShelfScope.ALL, categoryId)
                            WidgetMenu("展示范围", selected, choices, !busy, { it.label }) {
                                categoryId = it.id
                                shelfScope = it.scope
                            }
                            WidgetMenu(if (kind == Kind.Stack) "自动换一组" else "自动换一部", rotation, Rotation.entries, !busy, { it.label }) { rotation = it }
                        }
                        if (failed) Text("无法更新小部件，请重试", color = MaterialTheme.colorScheme.error)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { finish() }, enabled = !busy) { Text("取消") }
                            Button(enabled = !busy, onClick = {
                                busy = true
                                scope.launch {
                                    try {
                                        withContext(Dispatchers.IO) { app.configure(id, kind, draft) }
                                        setResult(RESULT_OK, Intent().putExtra(widgetKey, id))
                                        finish()
                                    } catch (_: Exception) {
                                        failed = true
                                        busy = false
                                    }
                                }
                            }) { Text("保存") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean, select: () -> Unit) {
    Surface(selected = selected, onClick = select, enabled = enabled, shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            RadioButton(selected = selected, onClick = null)
        }
    }
}


private data class ShelfChoice(val label: String, val scope: ShelfScope, val id: Long? = null)

@Composable
private fun <T> WidgetMenu(title: String, value: T, choices: List<T>, enabled: Boolean,
                          label: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Box {
            FilledTonalButton(modifier = Modifier.widthIn(max = 204.dp), onClick = { expanded = true }, enabled = enabled) {
                Text(label(value), maxLines = 1, modifier = Modifier.weight(1f, fill = false),
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("  ▾")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                choices.forEach { option ->
                    DropdownMenuItem(text = { Text(label(option)) }, onClick = {
                        onSelect(option)
                        expanded = false
                    })
                }
            }
        }
    }
}
