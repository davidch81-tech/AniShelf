package dev.davidhua.anishelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.SearchHit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchHubScreen(
    vm: SearchHubViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onAdded: (Long) -> Unit,
) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val local by vm.localResults.collectAsStateWithLifecycle()
    val tmdb by vm.tmdbResults.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val libraryIds by vm.libraryTmdbIds.collectAsStateWithLifecycle()
    val libraryTitles by vm.libraryTitles.collectAsStateWithLifecycle()
    val addStates by vm.addStates.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberHaptics()
    var pendingHit by remember { mutableStateOf<dev.davidhua.anishelf.data.SearchHit?>(null) }
    var seasonOptions by remember { mutableStateOf<List<dev.davidhua.anishelf.data.SeasonSummary>>(emptyList()) }
    var loadingSeasons by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("搜索") },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            TextField(
                value = query,
                onValueChange = vm::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(28.dp),
                placeholder = {
                    Text(if (mode == SearchMode.TMDB) "搜 TMDb，添加新番" else "搜资料库里的动画和电影")
                },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { vm.onQueryChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )

            ModeSegmented(
                current = mode,
                onSelect = {
                    haptics.tick()
                    vm.setMode(it)
                },
            )
            Spacer(modifier = Modifier.height(12.dp))

            when (mode) {
                SearchMode.LIBRARY -> LibraryResults(
                    query = query,
                    results = local,
                    onOpenEntry = { haptics.tick(); onOpenEntry(it) },
                )

                SearchMode.TMDB -> TmdbResults(
                    query = query,
                    results = tmdb,
                    busy = busy,
                    addStateFor = { hit ->
                        addStates[hit.tmdbId] ?: SearchHubViewModel.AddState()
                    },
                    onAdd = { hit ->
                        haptics.select()
                        if (hit.mediaType == "movie") {
                            vm.add(hit, null, onAdded)
                        } else {
                            pendingHit = hit
                            seasonOptions = emptyList()
                            loadingSeasons = true
                            scope.launch {
                                seasonOptions = vm.seasons(hit)
                                loadingSeasons = false
                            }
                        }
                    },
                )
            }

            pendingHit?.let { hit ->
                val hitState = addStates[hit.tmdbId] ?: SearchHubViewModel.AddState()
                ModalBottomSheet(
                    onDismissRequest = { pendingHit = null },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 28.dp),
                    ) {
                        Text("添加「${hit.title}」", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "可以添加整部系列，也可以只添加其中一季。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        AddOptionRow(
                            title = "动画系列（整部）",
                            subtitle = "包含全部季度",
                            shape = RoundedCornerShape(20.dp),
                            enabled = !hitState.wholeAdded,
                            trailing = if (hitState.wholeAdded) "已添加" else null,
                        ) {
                            vm.add(hit, null) { id ->
                                pendingHit = null
                                onAdded(id)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (loadingSeasons) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                seasonOptions.forEachIndexed { index, season ->
                                    val already = season.seasonNumber in hitState.addedSeasons
                                    AddOptionRow(
                                        title = "第 ${season.seasonNumber} 季",
                                        subtitle = if (season.episodeCount > 0) "${season.episodeCount} 集" else "单季",
                                        shape = groupedItemShape(index, seasonOptions.size),
                                        enabled = !already,
                                        trailing = if (already) "已添加" else null,
                                    ) {
                                        vm.add(hit, season) { id ->
                                            pendingHit = null
                                            onAdded(id)
                                        }
                                    }
                                }
                            }
                            if (seasonOptions.isEmpty()) {
                                Text(
                                    text = "没查到分季信息，可以直接添加整部系列。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddOptionRow(
    title: String,
    subtitle: String,
    shape: androidx.compose.ui.graphics.Shape,
    enabled: Boolean = true,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .then(
                    if (enabled) Modifier
                    else Modifier.alpha(0.55f),
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ModeSegmented(current: SearchMode, onSelect: (SearchMode) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        SearchMode.entries.forEach { mode ->
            val selected = current == mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(mode) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LibraryResults(
    query: String,
    results: List<EntryEntity>,
    onOpenEntry: (Long) -> Unit,
) {
    val series = results.filter { it.animeType != "movie" }
    val movies = results.filter { it.animeType == "movie" }
    when {
        query.trim().isEmpty() -> CenterHint("输入关键词，搜资料库里的动画和电影")
        results.isEmpty() -> CenterHint("没有匹配的条目")
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (series.isNotEmpty()) {
                item { SectionHeader("TV 动画", series.size) }
                itemsIndexed(series, key = { _, e -> "s${e.id}" }) { index, entry ->
                    LibraryRow(
                        entry = entry,
                        shape = groupedItemShape(index, series.size),
                    ) { onOpenEntry(entry.id) }
                }
            }
            if (movies.isNotEmpty()) {
                item { SectionHeader("电影", movies.size, topGap = true) }
                itemsIndexed(movies, key = { _, e -> "m${e.id}" }) { index, entry ->
                    LibraryRow(
                        entry = entry,
                        shape = groupedItemShape(index, movies.size),
                    ) { onOpenEntry(entry.id) }
                }
            }
        }
    }
}

@Composable
private fun TmdbResults(
    query: String,
    results: List<SearchHit>,
    busy: Boolean,
    addStateFor: (SearchHit) -> SearchHubViewModel.AddState,
    onAdd: (SearchHit) -> Unit,
) {
    val series = results.filter { it.mediaType == "tv" }
    val movies = results.filter { it.mediaType == "movie" }
    when {
        query.trim().length < 2 -> CenterHint("输入至少 2 个字开始搜索 TMDb")
        results.isEmpty() && !busy -> CenterHint("没有结果，换个名字试试")
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (series.isNotEmpty()) {
                item { SectionHeader("TV 动画", series.size) }
                itemsIndexed(series) { index, hit ->
                    TmdbRow(
                        hit = hit,
                        state = addStateFor(hit),
                        shape = groupedItemShape(index, series.size),
                        onAdd = onAdd,
                    )
                }
            }
            if (movies.isNotEmpty()) {
                item { SectionHeader("电影", movies.size, topGap = true) }
                itemsIndexed(movies) { index, hit ->
                    TmdbRow(
                        hit = hit,
                        state = addStateFor(hit),
                        shape = groupedItemShape(index, movies.size),
                        onAdd = onAdd,
                    )
                }
            }
        }
    }
}

@Composable
private fun TmdbRow(
    hit: SearchHit,
    state: SearchHubViewModel.AddState,
    shape: androidx.compose.ui.graphics.Shape,
    onAdd: (SearchHit) -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                TmdbPoster(hit)
                if (state.wholeAdded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White)
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = hit.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        hit.year?.toString(),
                        if (hit.mediaType == "movie") "剧场版" else "TV 动画",
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.wholeAdded) {
                Text(
                    text = "已添加",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            } else {
                Button(onClick = { onAdd(hit) }) { Text("加入") }
            }
        }
    }
}

@Composable
private fun TmdbPoster(hit: SearchHit) {
    val url = posterUrl(hit.posterPath)
    if (url != null) {
        AsyncImage(
            model = url,
            contentDescription = hit.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        PlaceholderPoster(hit.title, Modifier.fillMaxSize())
    }
}

@Composable
private fun LibraryRow(
    entry: EntryEntity,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Card(shape = RoundedCornerShape(8.dp), modifier = Modifier.width(52.dp).height(78.dp)) {
            PosterImage(entry = entry)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    entry.year?.toString(),
                    if (entry.animeType == "movie") "剧场版" else progressText(entry),
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            entry.overview?.takeIf { it.isNotBlank() }?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, topGap: Boolean = false) {
    Text(
        text = "$title（$count）",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(
            start = 16.dp,
            end = 16.dp,
            top = if (topGap) 18.dp else 8.dp,
            bottom = 8.dp,
        ),
    )
}

@Composable
private fun CenterHint(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
