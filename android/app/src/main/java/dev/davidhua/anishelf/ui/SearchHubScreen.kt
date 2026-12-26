package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import dev.davidhua.anishelf.data.SeasonSummary
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.CancellationException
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.ui.theme.GroupedItemSpacing
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.SearchHit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchHubScreen(
    vm: SearchHubViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onAdded: (Long) -> Unit,
    onOpenTmdbSettings: () -> Unit,
) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val local by vm.localResults.collectAsStateWithLifecycle()
    val remote by vm.tmdbSearch.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        vm.refreshSearchConfiguration()
    }
    val libraryIds by vm.libraryTmdbIds.collectAsStateWithLifecycle()
    val libraryTitles by vm.libraryTitles.collectAsStateWithLifecycle()
    val addStates by vm.addStates.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberHaptics()
    var pendingHit by remember { mutableStateOf<dev.davidhua.anishelf.data.SearchHit?>(null) }
    val adding by vm.adding.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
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
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding).consumeWindowInsets(padding),
        ) {
            LibrarySearchField(
                query = query,
                onQueryChange = vm::onQueryChange,
                hint = if (mode == SearchMode.TMDB) "搜 TMDb，添加新番" else "搜资料库里的动画和电影",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
            Box(Modifier.padding(horizontal = 16.dp)) {
                ChoiceButtons(
                    choices = SearchMode.entries.map { it to it.label },
                    selected = mode,
                    onSelect = vm::setMode,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            when (mode) {
                SearchMode.LIBRARY -> if (local == null && query.isNotBlank()) {
                    ContentState("正在加载资料库", Modifier.fillMaxSize(), loading = true)
                } else LibraryResults(
                    query = query,
                    results = local.orEmpty(),
                    onOpenEntry = { haptics.tick(); onOpenEntry(it) },
                )

                SearchMode.TMDB -> TmdbResults(
                    query = query,
                    result = remote,
                    onRetry = vm::retrySearch,
                    onOpenTmdbSettings = onOpenTmdbSettings,
                    adding = adding,
                    addStateFor = { hit ->
                        addStates[hit.tmdbId] ?: SearchHubViewModel.AddState()
                    },
                    onAdd = { hit ->
                        haptics.select()
                        if (hit.mediaType == "movie") {
                            vm.add(hit, null, onAdded)
                        } else {
                            focus.clearFocus()
                            pendingHit = hit
                        }
                    },
                )
            }

            pendingHit?.let { hit ->
                AddSeasonSheet(
                    hit = hit,
                    state = addStates[hit.tmdbId] ?: SearchHubViewModel.AddState(),
                    adding = adding,
                    load = { vm.seasons(hit) },
                    onDismiss = { pendingHit = null },
                    onAdd = { season, failed ->
                        vm.add(hit, season, onAdded = { id ->
                            pendingHit = null
                            onAdded(id)
                        }, onFailure = failed)
                    },
                )
            }
        }
    }
}

@Composable
private fun AddSeasonSheet(
    hit: SearchHit,
    state: SearchHubViewModel.AddState,
    adding: Boolean,
    load: suspend () -> List<SeasonSummary>,
    onDismiss: () -> Unit,
    onAdd: (SeasonSummary?, () -> Unit) -> Unit,
) {
    var attempt by remember(hit) { mutableStateOf(0) }
    var seasons by remember(hit) { mutableStateOf<List<SeasonSummary>?>(null) }
    var loadFailed by remember(hit) { mutableStateOf(false) }
    var addFailed by remember(hit) { mutableStateOf(false) }
    LaunchedEffect(hit, attempt) {
        loadFailed = false
        try {
            seasons = load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
        }
    }
    fun submit(season: SeasonSummary?) {
        addFailed = false
        onAdd(season) { addFailed = true }
    }
    AppSheet(onDismiss = onDismiss, dismissEnabled = !adding) {
        if (adding) TaskProgress("正在加入资料库")
        if (addFailed) {
            Row(Modifier.padding(horizontal = 20.dp)) {
                SheetError("添加失败，请重新选择整部或单季再试。")
            }
        }
        val options = seasons
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(GroupedItemSpacing),
        ) {
            item("title") {
                SheetTitle("添加「${hit.title}」")
                Text("可以添加整部系列，也可以只添加其中一季。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
            }
            item("series") {
                AddOptionRow(
                    title = "动画系列（整部）",
                    subtitle = "包含全部季度",
                    shape = RoundedCornerShape(20.dp),
                    enabled = !adding && !state.wholeAdded,
                    trailing = if (state.wholeAdded) "已添加" else null,
                ) { submit(null) }
                Spacer(Modifier.height(10.dp))
            }
            when {
                loadFailed -> item("retry") {
                    SheetError("分季信息加载失败。仍可添加整部系列。")
                    TextButton(onClick = { attempt++ }, enabled = !adding) { Text("重试加载分季") }
                }
                options == null -> item("loading") {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        ContentLoading("正在加载季度", Modifier.size(36.dp))
                    }
                }
                options.isEmpty() -> item("empty") {
                    Text("没查到分季信息，可以直接添加整部系列。", style = MaterialTheme.typography.bodySmall)
                }
                else -> itemsIndexed(options, key = { _, season -> season.seasonNumber }) { index, season ->
                    val already = season.seasonNumber in state.addedSeasons
                    AddOptionRow(
                        title = "第 ${season.seasonNumber} 季",
                        subtitle = if (season.episodeCount > 0) "${season.episodeCount} 集" else "单季",
                        shape = groupedItemShape(index, options.size),
                        enabled = !already && !adding,
                        trailing = if (already) "已添加" else null,
                    ) { submit(season) }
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
            verticalArrangement = Arrangement.spacedBy(GroupedItemSpacing),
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
    result: SearchHubViewModel.TmdbSearch,
    onRetry: () -> Unit,
    onOpenTmdbSettings: () -> Unit,
    adding: Boolean,
    addStateFor: (SearchHit) -> SearchHubViewModel.AddState,
    onAdd: (SearchHit) -> Unit,
) {
    val results = (result as? SearchHubViewModel.TmdbSearch.Results)?.hits.orEmpty()
    val series = results.filter { it.mediaType == "tv" }
    val movies = results.filter { it.mediaType == "movie" }
    when {
        query.trim().length < 2 -> CenterHint("输入至少 2 个字开始搜索 TMDb")
        result == SearchHubViewModel.TmdbSearch.MissingKey ->
            ContentState("请先填写 TMDb API Key", Modifier.fillMaxSize(), action = "打开设置", onAction = onOpenTmdbSettings)
        result is SearchHubViewModel.TmdbSearch.Failure ->
            ContentState(result.message, Modifier.fillMaxSize(), onAction = onRetry)
        result !is SearchHubViewModel.TmdbSearch.Results ->
            ContentState("正在搜索 TMDb", Modifier.fillMaxSize(), loading = true)
        series.isEmpty() && movies.isEmpty() -> CenterHint("没有结果，换个名字试试")
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(GroupedItemSpacing),
        ) {
            if (series.isNotEmpty()) {
                item { SectionHeader("TV 动画", series.size) }
                itemsIndexed(series) { index, hit ->
                    TmdbRow(
                        hit = hit,
                        state = addStateFor(hit),
                        adding = adding,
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
                        adding = adding,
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
    adding: Boolean,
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
                PosterImage(hit.title, hit.posterPath)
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
                Button(enabled = !adding, onClick = { onAdd(hit) }) { Text("加入") }
            }
        }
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
