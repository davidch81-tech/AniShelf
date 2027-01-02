package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.CategoryEntity
import dev.davidhua.anishelf.data.EntryEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun CategoryMembershipSheet(
    categories: List<CategoryEntity>,
    assignedIds: List<Long>?,
    onDismiss: () -> Unit,
    onSave: suspend (added: Set<Long>, removed: Set<Long>) -> Unit,
) {
    CategorySelectionSheet(
        title = "添加到分类",
        options = assignedIds?.let { categories.map { category -> SelectionOption(category.id, category.name) } },
        initialIds = assignedIds.orEmpty(),
        emptyMessage = "还没有分类。可以在分类页新建。",
        onDismiss = onDismiss,
        onSave = onSave,
    )
}

@Composable
internal fun AddCategoryEntriesSheet(
    available: List<EntryEntity>?,
    onDismiss: () -> Unit,
    onSave: suspend (Set<Long>) -> Unit,
) {
    CategorySelectionSheet(
        title = "从资料库添加",
        options = available?.map { SelectionOption(it.id, it.displayTitle, it) },
        emptyMessage = "没有可添加的作品。",
        searchable = true,
        onDismiss = onDismiss,
        onSave = { added, _ -> onSave(added) },
    )
}

private data class SelectionOption(val id: Long, val label: String, val entry: EntryEntity? = null)

@Composable
private fun CategorySelectionSheet(
    title: String,
    options: List<SelectionOption>?,
    emptyMessage: String,
    onDismiss: () -> Unit,
    onSave: suspend (Set<Long>, Set<Long>) -> Unit,
    initialIds: List<Long> = emptyList(),
    searchable: Boolean = false,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AppSheet(onDismiss = onDismiss, dismissEnabled = !saving) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .then(if (searchable) Modifier.fillMaxHeight(0.88f) else Modifier.heightIn(max = 420.dp))
                .padding(horizontal = 20.dp),
        ) {
            SheetTitle(title)
            if (options == null) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    ContentLoading(if (searchable) "正在加载作品" else "正在加载分类")
                }
            } else {
                val originalIds by rememberSaveable { mutableStateOf(initialIds.toLongArray()) }
                var checkedIds by rememberSaveable { mutableStateOf(originalIds) }
                val original = originalIds.toSet()
                val checked = checkedIds.toSet()
                val visible = remember(options, query) {
                    val search = query.trim()
                    options.filter { option ->
                        option.label.contains(search, ignoreCase = true) ||
                            option.entry?.parentTitle?.contains(search, ignoreCase = true) == true
                    }
                }

                if (searchable && options.isNotEmpty()) {
                    LibrarySearchField(
                        query = query,
                        onQueryChange = { query = it },
                        hint = "搜索资料库",
                        enabled = !saving,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }

                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            if (options.isEmpty()) emptyMessage else "没有匹配的作品",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = searchable),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        items(visible, key = { it.id }) { option ->
                            val isChecked = option.id in checked
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .toggleable(
                                        value = isChecked,
                                        enabled = !saving,
                                        role = Role.Checkbox,
                                        onValueChange = {
                                            checkedIds = if (it) checkedIds + option.id
                                                else checkedIds.filterNot { id -> id == option.id }.toLongArray()
                                        },
                                    ).padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                option.entry?.let { entry ->
                                    Box(Modifier.size(width = 28.dp, height = 42.dp)
                                        .clip(RoundedCornerShape(6.dp)).clearAndSetSemantics {}) {
                                        PosterImage(entry, width = 92)
                                    }
                                }
                                Text(
                                    option.label,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Checkbox(checked = isChecked, onCheckedChange = null, enabled = !saving)
                            }
                        }
                    }
                }

                if (saveFailed) {
                    SheetError("保存失败，已保留选择，请重试。")
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f))
                    TextButton(onClick = onDismiss, enabled = !saving) { Text("取消") }
                    Button(
                        enabled = !saving && options.isNotEmpty() && (!searchable || checked.isNotEmpty()),
                        onClick = {
                            if (saving) return@Button
                            saving = true
                            saveFailed = false
                            scope.launch {
                                try {
                                    if (checked != original) onSave(checked - original, original - checked)
                                    onDismiss()
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (_: Exception) {
                                    saveFailed = true
                                } finally {
                                    saving = false
                                }
                            }
                        },
                    ) {
                        if (saving) {
                            InlineProgress()
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(when {
                            saving -> "保存中…"
                            searchable && checked.isNotEmpty() -> "添加 ${checked.size} 部"
                            searchable -> "添加"
                            else -> "确定"
                        })
                    }
                }
            }
        }
    }
}
