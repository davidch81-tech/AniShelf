package dev.davidhua.anishelf.widget

import dev.davidhua.anishelf.LocalDisplayClock
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.ui.theme.AniShelfTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The poster tile follows the size-specific styles, so its index changes on rotation.
internal data class StyleDraft(val compact: Int, val wide: Int, val posters: Boolean) {
    fun selected(bounds: Bounds, baseCount: Int) = when {
        posters -> baseCount
        bounds.compact -> compact
        else -> wide
    }

    fun select(kind: Kind, bounds: Bounds, index: Int): StyleDraft {
        val styles = if (bounds.compact) kind.compact else kind.wide
        return when {
            index == styles.size -> copy(posters = true)
            kind == Kind.Notes -> StyleDraft(index, index, false)
            bounds.compact -> copy(compact = index, posters = false)
            else -> copy(wide = index, posters = false)
        }
    }

    companion object {
        val saver = listSaver<StyleDraft, Any>(
            save = { listOf(it.compact, it.wide, it.posters) },
            restore = { StyleDraft(it[0] as Int, it[1] as Int, it[2] as Boolean) }
        )
    }
}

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
                var selection by rememberSaveable(stateSaver = StyleDraft.saver) {
                    mutableStateOf(StyleDraft(initial.compactStyle, initial.wideStyle, initial.usesPosters(kind)))
                }
                val style = selection.selected(bounds, baseStyles.size)
                var cover by rememberSaveable { mutableStateOf(initial.cover) }
                var images by rememberSaveable { mutableStateOf(initial.images) }
                var shelfScope by rememberSaveable { mutableStateOf(initial.shelfScope) }
                var categoryId by rememberSaveable { mutableStateOf(initial.categoryId) }
                val repository = app.container.repository
                val folders = if (kind.rotatesLibrary) remember { repository.observeCategories() }
                    .collectAsState(initial = emptyList()).value else emptyList()
                val memberships = if (kind.rotatesLibrary && categoryId != null)
                    remember { repository.observeCategoryRefs() }.collectAsState(initial = emptyList()).value else emptyList()
                val posters = selection.posters
                var posterShape by rememberSaveable { mutableStateOf(initial.posterShape) }
                var rotation by rememberSaveable { mutableStateOf(initial.rotation) }
                var busy by remember { mutableStateOf(false) }
                var failed by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                val draft = initial.copy(
                    compactStyle = selection.compact,
                    wideStyle = selection.wide,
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
                WidgetEditor(
                    title = kind.label, busy = busy, failed = failed,
                    bounds = bounds, preview = preview, onClose = { finish() },
                    onSave = {
                        busy = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) { app.configure(id, kind, draft) }
                                setResult(RESULT_OK, Intent().putExtra(widgetKey, id))
                                finish()
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                failed = true
                                busy = false
                            }
                        }
                    }
                ) {
                    StylePicker(kind, bounds, styles, style, !busy) {
                        selection = selection.select(kind, bounds, it)
                    }
                    if (posters) {
                        StylePicker(kind, bounds, PosterShape.entries.map { it.label }, posterShape.ordinal,
                            !busy, shapes = true) { posterShape = PosterShape.entries[it] }
                    }
                    if (kind == Kind.Notes) {
                        Row(Modifier.padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.widget_notes_scroll_hint),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        AppearanceOptions(cover, draft.showImages(kind, bounds), posters, !busy,
                            onColor = { cover = it }, onImages = { images = it })
                    }
                    if (kind.rotatesLibrary) {
                        val choices = ShelfScope.entries.map { ShelfChoice(it.label, it) } +
                            folders.map { ShelfChoice("分类 · ${it.name}", ShelfScope.ALL, it.id) }
                        val selected = choices.firstOrNull {
                            if (categoryId != null) it.id == categoryId else it.id == null && it.scope == shelfScope
                        } ?: ShelfChoice("分类不可用，请重选", ShelfScope.ALL, categoryId)
                        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Column {
                                WidgetMenu(Icons.Rounded.Folder, "展示范围", selected, choices, !busy, { it.label }) {
                                    categoryId = it.id
                                    shelfScope = it.scope
                                }
                                HorizontalDivider(Modifier.padding(start = 52.dp, end = 16.dp))
                                WidgetMenu(Icons.Rounded.Schedule, if (kind == Kind.Stack) "自动换一组" else "自动换一部",
                                    rotation, Rotation.entries, !busy, { it.label }) { rotation = it }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceOptions(
    cover: Boolean, images: Boolean, posters: Boolean, enabled: Boolean,
    onColor: (Boolean) -> Unit, onImages: (Boolean) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerHigh) {
        Column(Modifier.padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().toggleable(images, enabled = enabled, role = Role.Switch, onValueChange = onImages)
                .heightIn(min = 60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Image, null, Modifier.size(22.dp), tint = colors.primary)
                Text(if (posters) "加载海报" else "加载封面或剧照", Modifier.weight(1f).padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyLarge)
                Switch(checked = images, onCheckedChange = null, enabled = enabled)
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            Text("配色", Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("系统动态色", "封面取色").forEachIndexed { index, label ->
                    val artwork = index == 1
                    val selected = artwork == cover
                    Surface(selected = selected, onClick = { onColor(artwork) }, enabled = enabled,
                        modifier = Modifier.weight(1f),
                        shape = if (selected) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.medium,
                        color = if (selected) colors.primaryContainer else colors.surfaceContainerHighest,
                        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant) {
                        Row(Modifier.heightIn(min = 48.dp).padding(6.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                            Icon(if (selected) Icons.Rounded.Check else if (artwork) Icons.Rounded.Palette
                                else Icons.Rounded.Wallpaper, null, Modifier.size(18.dp))
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

private data class ShelfChoice(val label: String, val scope: ShelfScope, val id: Long? = null)

@Composable
private fun <T> WidgetMenu(icon: ImageVector, title: String, value: T, choices: List<T>, enabled: Boolean,
                           label: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { expanded = true }
            .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(label(value), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                textAlign = androidx.compose.ui.text.style.TextAlign.End, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { option ->
                DropdownMenuItem(text = { Text(label(option)) }, onClick = {
                    onSelect(option)
                    expanded = false
                }, trailingIcon = { if (option == value) Icon(Icons.Rounded.Check, null) })
            }
        }
    }
}
