@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package dev.davidhua.anishelf.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.SearchType

internal val EntryEntity.suggestionKind: String
    get() = if (searchMediaType == "movie") SearchType.MOVIE.label else SearchType.SERIES.label

@Composable
internal fun SearchHubBar(
    input: SearchInput,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    onQuery: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val inset by animateDpAsState(if (expanded) 0.dp else 16.dp, label = "searchInset")
    SearchBar(
        modifier = Modifier.fillMaxWidth().padding(horizontal = inset),
        expanded = expanded,
        onExpandedChange = onExpand,
        windowInsets = WindowInsets(0, 0, 0, 0),
        inputField = {
            SearchBarDefaults.InputField(
                modifier = Modifier.focusRequester(requester),
                query = input.query,
                onQueryChange = onQuery,
                onSearch = onSubmit,
                expanded = expanded,
                onExpandedChange = onExpand,
                placeholder = {
                    Text(
                        if (input.mode == SearchMode.TMDB) "搜索 TV 动画或动画电影" else "搜索资料库",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    IconButton(onClick = { if (expanded) onExpand(false) else onBack() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, if (expanded) "收起搜索建议" else "返回")
                    }
                },
                trailingIcon = {
                    Row {
                        if (input.query.isNotEmpty()) {
                            IconButton(onClick = { onQuery("") }) {
                                Icon(Icons.Outlined.Close, "清空搜索")
                            }
                        }
                        IconButton(onClick = {
                            if (input.query.isBlank()) {
                                requester.requestFocus()
                                keyboard?.show()
                            } else {
                                onSubmit(input.query)
                            }
                        }) {
                            Icon(Icons.Outlined.Search, "搜索")
                        }
                    }
                },
            )
        },
        content = content,
    )
}

@Composable
internal fun SearchSources(selectedMode: SearchMode, onMode: (SearchMode) -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        SearchMode.entries.forEach { mode ->
            val active = selectedMode == mode
            ToggleButton(
                checked = active,
                onCheckedChange = {
                    if (!active) {
                        haptics.tick()
                        onMode(mode)
                    }
                },
                shapes = if (mode == SearchMode.TMDB) ButtonGroupDefaults.connectedLeadingButtonShapes()
                    else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                modifier = Modifier.semantics {
                    role = Role.RadioButton
                    selected = active
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(mode.label, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun SearchFilters(
    input: SearchInput,
    onType: (SearchType) -> Unit,
    onLanguage: (SearchLanguage) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FilterMenu(
            value = input.type,
            options = SearchType.entries,
            label = { it.label },
            onSelect = onType,
        )
        if (input.mode == SearchMode.TMDB) {
            FilterMenu(
                value = input.language,
                options = SearchLanguage.entries,
                label = { it.label },
                onSelect = onLanguage,
            )
        }
    }
}

@Composable
private fun <T> FilterMenu(value: T, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { open = true },
            contentPadding = PaddingValues(horizontal = 6.dp),
        ) {
            Text(label(value))
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    trailingIcon = if (option == value) {
                        { Icon(Icons.Outlined.Check, "已选中") }
                    } else null,
                    onClick = {
                        open = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

@Composable
internal fun SearchSuggestions(
    input: SearchInput,
    result: SearchResult,
    history: List<String>,
    onClearHistory: () -> Unit,
    onSubmit: (String) -> Unit,
    onOpenHit: (dev.davidhua.anishelf.data.SearchHit) -> Unit,
    onOpenEntry: (dev.davidhua.anishelf.data.EntryEntity) -> Unit,
    filters: @Composable () -> Unit,
    status: @Composable () -> Unit,
    discovery: (@Composable () -> Unit)? = null,
) {
    val keyword = input.query.trim()
    val matches = history.filter { it.contains(keyword, ignoreCase = true) }.take(3)
    val hasResults = when (result) {
        is SearchResult.Remote -> result.hits.isNotEmpty()
        is SearchResult.Local -> result.entries.isNotEmpty()
        else -> false
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 12.dp)) {
        item { filters() }
        if (matches.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("最近搜索", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onClearHistory) { Text("清空") }
                }
            }
            items(matches) { term ->
                SuggestionRow(term, Icons.Outlined.History) { onSubmit(term) }
            }
        }
        if (keyword.isEmpty()) {
            discovery?.let {
                if (matches.isNotEmpty()) {
                    item(key = "discovery-divider") {
                        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    }
                }
                item(key = "weekly") { it() }
            }
            return@LazyColumn
        }
        if (hasResults) {
            when (result) {
                is SearchResult.Remote -> {
                    items(result.hits.take(6)) { hit ->
                        val kind = if (hit.mediaType == "movie") "动画电影" else "TV 动画"
                        SuggestionRow(hit.title, Icons.Outlined.Search, kind, hit.year) { onOpenHit(hit) }
                    }
                }
                is SearchResult.Local -> {
                    items(result.entries.take(6)) { entry ->
                        SuggestionRow(entry.displayTitle, Icons.Outlined.VideoLibrary, entry.suggestionKind, entry.year) { onOpenEntry(entry) }
                    }
                }
                else -> Unit
            }
            item {
                TextButton(onClick = { onSubmit(keyword) }, modifier = Modifier.fillMaxWidth()) {
                    Text("查看全部结果")
                }
            }
        } else {
            item { status() }
        }
    }
}

@Composable
private fun SuggestionRow(
    title: String,
    icon: ImageVector,
    type: String? = null,
    year: Int? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            if (type != null) {
                Text(
                    listOfNotNull(type, year).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(Icons.Outlined.NorthWest, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
}
