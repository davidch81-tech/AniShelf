package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.SeasonIdentityConflict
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import dev.davidhua.anishelf.data.SearchType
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
import dev.davidhua.anishelf.data.correctedSeasonGroup
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.SearchHit

private const val SearchPosterWidth = 185

private data class RemovalChoice(
    val label: String,
    val message: String,
    val confirm: () -> Unit,
)

private data class SearchCollection(
    val title: String,
    val entries: List<EntryEntity>,
    val hit: SearchHit? = null,
)

@Composable
fun SearchHubScreen(
    vm: SearchHubViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onAdded: (Long) -> Unit,
    onOpenTmdbSettings: () -> Unit,
) {
    val input by vm.input.collectAsStateWithLifecycle()
    val response by vm.response.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val weeklyEnabled by vm.weeklyEnabled.collectAsStateWithLifecycle()
    val weekly by vm.weeklyAnimation.collectAsStateWithLifecycle()
    val request = input.normalized()
    val result = response?.takeIf { it.first == request }?.second ?: SearchResult.Loading
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        vm.refreshSearchConfiguration()
    }
    val addStates by vm.addStates.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberHaptics()
    var preview by remember { mutableStateOf<SearchHit?>(null) }
    var collection by remember { mutableStateOf<SearchCollection?>(null) }
    var removal by remember { mutableStateOf<RemovalChoice?>(null) }
    val adding by vm.adding.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var expanded by rememberSaveable { mutableStateOf(false) }

    fun expand(value: Boolean) {
        expanded = value
        if (!value) focus.clearFocus()
    }

    fun submit(query: String) {
        if (query.isBlank()) return
        vm.submit(query)
        expand(false)
    }

    fun openEntry(id: Long) {
        haptics.tick()
        if (expanded) vm.submit(input.query)
        expand(false)
        onOpenEntry(id)
    }

    fun addState(hit: SearchHit) =
        addStates[hit.mediaType to hit.tmdbId] ?: SearchHubViewModel.AddState()

    fun addHit(hit: SearchHit) {
        haptics.select()
        if (hit.mediaType == "movie") vm.add(hit, null, onAdded)
        else collection = SearchCollection(hit.title, emptyList(), hit)
    }

    fun manageHit(hit: SearchHit) {
        collection = SearchCollection(hit.title, addState(hit).entries, hit)
    }

    val discovery: (@Composable () -> Unit)? =
        if (!expanded && weeklyEnabled && input.mode == SearchMode.TMDB && input.query.isBlank()) {
            {
                val key = WeeklyAnimationKey(input.type, input.language)
                WeeklyAnimationShelves(
                    shelves = weekly?.takeIf { it.first == key }?.second,
                    onRetry = vm::refreshWeeklyAnimation,
                    onSettings = { expand(false); onOpenTmdbSettings() },
                    addStateFor = ::addState,
                    onSelect = { hit -> preview = hit },
                )
            }
        } else null

    val filters: @Composable () -> Unit = {
        SearchFilters(input, vm::setType, vm::setLanguage)
    }
    val status: @Composable () -> Unit = {
        SearchStatus(
            input = input,
            result = result,
            onRetry = vm::retrySearch,
            onSearchLibrary = { vm.setMode(SearchMode.LIBRARY) },
            onResetType = { vm.setType(SearchType.ALL) },
            onOpenTmdbSettings = { expand(false); onOpenTmdbSettings() },
        )
    }

    val suggestions: @Composable () -> Unit = {
        SearchSuggestions(
            input = input,
            result = result,
            history = history,
            onClearHistory = vm::clearHistory,
            onSubmit = ::submit,
            onOpenEntry = { openEntry(it.id) },
            filters = filters,
            status = status,
            onOpenHit = { hit -> expand(false); preview = hit },
            discovery = discovery,
        )
    }

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SearchSources(input.mode, vm::setMode)
            SearchHubBar(input, expanded, ::expand, vm::onQueryChange, ::submit, onBack) {
                suggestions()
            }
            if (!expanded && input.query.isBlank()) {
                suggestions()
            } else if (!expanded) {
                filters()
                when {
                    result is SearchResult.Local && result.entries.isNotEmpty() ->
                        LibraryResults(result.entries, { openEntry(it.id) }) { entry ->
                            val mediaType = entry.searchMediaType
                            val related = addStates[mediaType to entry.tmdbId]?.entries.orEmpty()
                            val title = entry.seriesTitle
                            collection = SearchCollection(title, related.ifEmpty { listOf(entry) }, entry.collectionHit())
                        }
                    result is SearchResult.Remote && result.hits.isNotEmpty() -> TmdbResults(
                        results = result.hits,
                        adding = adding,
                        addStateFor = ::addState,
                        onManage = ::manageHit,
                        onPreview = { preview = it },
                        onAdd = ::addHit,
                    )
                    else -> status()
                }
            }

            preview?.let { hit ->
                val state = addState(hit)
                val entry = state.wholeEntry
                SearchWorkPreview(
                    hit = hit,
                    local = entry,
                    load = hit.takeIf { it.tmdbId > 0 }?.let { remote -> suspend { vm.preview(remote, input.language) } },
                    onDismiss = { preview = null },
                    onOpenEntry = entry?.let { item -> { preview = null; openEntry(item.id) } },
                    action = if (state.entries.isNotEmpty()) "管理" else "加入",
                    onAction = {
                        preview = null
                        if (state.entries.isNotEmpty()) manageHit(hit) else addHit(hit)
                    },
                    adding = adding,
                )
            }

            collection?.let { saved ->
                val hit = saved.hit
                val state = if (hit != null) addState(hit) else SearchHubViewModel.AddState(saved.entries)
                CollectionSheet(
                    title = saved.title,
                    state = state,
                    adding = adding,
                    load = hit?.let { remote -> suspend { vm.collectionDetails(remote) } },
                    onDismiss = { collection = null },
                    onCorrectDates = vm::correctDates,
                    onRemoveWhole = { details ->
                        val entries = state.entries
                        val label = if (state.movie) "取消加入电影" else "取消加入整部"
                        removal = RemovalChoice(
                            label,
                            "将删除 ${entries.size} 条资料库记录及其观看进度、评分、笔记和分集收藏。",
                        ) {
                            vm.remove(entries, details?.parent)
                            collection = null
                        }
                    },
                    onRemoveSeason = { number, details ->
                        val label = number?.let { "取消加入第 $it 季" } ?: "取消加入季度条目"
                        val selected = state.entries.filter { it.animeType == "season" && it.seasonNumber == number }
                        removal = RemovalChoice(
                            label,
                            "将移除这一季及其观看记录和笔记。其余季度将在资料库中分开显示，整部条目将不再保留。",
                        ) {
                            if (hit == null) {
                                vm.remove(selected)
                                collection = null
                            } else if (number != null && details != null) {
                                vm.remove(state.entries, details.parent, number)
                            }
                        }
                    },
                    onAdd = { series, season, failed ->
                        (series ?: hit)?.let { vm.add(it, season, onAdded = {}, onFailure = failed) }
                    },
                )
            }
            removal?.let { choice ->
                ConfirmAction(
                    title = "确认${choice.label}？",
                    message = choice.message,
                    action = "确认删除",
                    enabled = !adding,
                    onDismiss = { removal = null },
                    onConfirm = {
                        removal = null
                        choice.confirm()
                    },
                )
            }
        }
    }
}

@Composable
private fun CollectionSheet(
    title: String,
    state: SearchHubViewModel.AddState,
    adding: Boolean,
    load: (suspend () -> CollectionDetails)?,
    onDismiss: () -> Unit,
    onCorrectDates: (CollectionDetails, List<EntryEntity>) -> Unit,
    onRemoveWhole: (CollectionDetails?) -> Unit,
    onRemoveSeason: (Int?, CollectionDetails?) -> Unit,
    onAdd: (SearchHit?, SeasonSummary?, () -> Unit) -> Unit,
) {
    var attempt by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var details by remember { mutableStateOf<CollectionDetails?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var conflicting by remember { mutableStateOf(false) }
    var addFailed by remember { mutableStateOf(false) }
    LaunchedEffect(attempt) {
        if (load == null) return@LaunchedEffect
        loadFailed = false
        try {
            details = load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SeasonIdentityConflict) {
            conflicting = true
        } catch (_: Exception) {
            loadFailed = true
        }
    }
    fun submit(season: SeasonSummary?) {
        addFailed = false
        onAdd(details?.hit, season) { addFailed = true }
    }

    val verified = remember(details, state.entries, load == null) {
        if (load == null) state.entries.size == 1 else details?.verifiedFor(state.entries) == true
    }
    val correction = remember(details, state.entries) {
        details?.parent?.correctedSeasonGroup(state.entries)
    }
    var confirmDates by remember(details, state.entries) { mutableStateOf(false) }
    if (confirmDates && correction != null) {
        val changes = correction.filterNot { it in state.entries }.joinToString("\n") { updated ->
            val old = state.entries.first { it.id == updated.id }
            "第 ${updated.seasonNumber} 季 · ${old.releaseDate} → ${updated.releaseDate}（含缓存）"
        }
        ConfirmAction(
            title = "按 TMDb 校正首播日？",
            message = "$changes\n只修正日期和年份，不改变观看记录。",
            action = "校正日期", enabled = !adding, onDismiss = { confirmDates = false },
            onConfirm = { details?.let { onCorrectDates(it, state.entries) } },
        )
    }
    val choices = details?.choices.orEmpty().takeIf { state.canManageSeasons }.orEmpty()
    val saved = state.entries.filter { state.canManageSeasons && it.animeType == "season" }
        .groupBy { it.seasonNumber }
    val allSeasons = (choices.map { it.seasonNumber } + saved.keys).distinct().sortedBy { it }
    val movie = state.movie
    AppSheet(onDismiss = onDismiss, dismissEnabled = !adding) {
        if (adding) TaskProgress("正在更新资料库")
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(GroupedItemSpacing),
        ) {
            item("title") {
                SheetTitle("管理「$title」")
                if (load != null && state.canManageSeasons) Text("点击季度可加入或取消加入。", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
            }
            if (addFailed) item("failure") { SheetError("添加失败，请重试。") }
            if (conflicting || !verified && (details != null || load == null)) item("identity") {
                if (correction != null) {
                    Text("作品和季 ID 一致，旧首播日与 TMDb 相差一天。")
                    TextButton(enabled = !adding, onClick = { confirmDates = true }) { Text("核对并校正首播日") }
                } else SheetError("无法核对首播日期或季度资料，已暂停管理。请检查 TMDb 匹配。")
            }
            if (state.entries.isNotEmpty() || load != null) {
                item("series") {
                    AddOptionRow(
                        title = if (movie) "动画电影" else "动画系列（整部）",
                        subtitle = when {
                            movie -> "点击取消加入"
                            state.wholeAdded -> "包含全部季度 · 点击取消加入"
                            else -> "包含全部季度"
                        },
                        shape = RoundedCornerShape(20.dp),
                        enabled = !adding && verified && (state.wholeAdded || load != null),
                        trailing = if (state.wholeAdded) "已加入" else null,
                    ) {
                        if (state.wholeAdded) onRemoveWhole(details) else submit(null)
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (loadFailed) item("retry") {
                SheetError("作品资料加载失败，暂时无法核对版本。")
                TextButton(onClick = { attempt++ }, enabled = !adding) { Text("重新加载") }
            } else if (!conflicting && load != null && details == null) item("loading") {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    ContentLoading("正在核对作品资料", Modifier.size(36.dp))
                }
            }
            itemsIndexed(allSeasons, key = { _, number -> "season:$number" }) { index, number ->
                val season = choices.firstOrNull { it.seasonNumber == number }
                val joined = state.wholeAdded || number in saved
                val canRemove = remember(details, state.entries, number, joined) {
                    !joined || load == null || number != null && details?.verifiedFor(state.entries, number) == true
                }
                AddOptionRow(
                    title = number?.let { if (it == 0) "特别篇" else "第 $it 季" } ?: "季度条目",
                    subtitle = when {
                        verified && !canRemove -> "季度资料不完整，暂时无法移除"
                        season != null && season.episodeCount > 0 -> "${season.episodeCount} 集"
                        else -> saved[number]?.firstOrNull()?.title ?: "单季"
                    },
                    shape = groupedItemShape(index, allSeasons.size),
                    enabled = !adding && verified && canRemove && (season != null || joined && !state.wholeAdded),
                    trailing = if (joined) "已加入" else null,
                ) {
                    if (joined) onRemoveSeason(number, details)
                    else if (season != null) submit(season)
                }
            }
            if (!state.wholeAdded && saved.size > 1) {
                item("remove-all") {
                    TextButton(enabled = !adding && verified, onClick = { onRemoveWhole(details) }) { Text("取消加入全部季度") }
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
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth().clip(shape).clickable(enabled = enabled, onClick = onClick),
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
private fun SearchStatus(
    input: SearchInput,
    result: SearchResult,
    onRetry: () -> Unit,
    onSearchLibrary: () -> Unit,
    onResetType: () -> Unit,
    onOpenTmdbSettings: () -> Unit,
) {
    val remote = input.mode == SearchMode.TMDB
    when (result) {
        SearchResult.Idle -> Unit
        SearchResult.MissingKey -> ContentState(
            "请先填写 TMDb API Key", Modifier.fillMaxSize(), action = "打开设置", onAction = onOpenTmdbSettings,
        )
        is SearchResult.Failure -> ContentState(
            result.message,
            Modifier.fillMaxSize(),
            onAction = onRetry,
            secondaryAction = { TextButton(onClick = onSearchLibrary) { Text("搜索资料库") } },
        )
        SearchResult.Loading -> ContentState(
            if (remote) "正在搜索 TMDb" else "正在搜索资料库", Modifier.fillMaxSize(), loading = true,
        )
        else -> ContentState(
            if (remote) "没有找到动画，试试其他关键词或搜索语言" else "资料库中没有匹配项，换个关键词试试",
            Modifier.fillMaxSize(),
            action = "搜索全部动画",
            onAction = if (input.type != SearchType.ALL) onResetType else null,
        )
    }
}

@Composable
private fun LibraryResults(
    results: List<EntryEntity>,
    onOpenEntry: (EntryEntity) -> Unit,
    onManage: (EntryEntity) -> Unit,
) {
    val (movies, series) = results.partition { it.searchMediaType == "movie" }
    LazyColumn(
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
                    onManage = { onManage(entry) },
                ) { onOpenEntry(entry) }
            }
        }
        if (movies.isNotEmpty()) {
            item { SectionHeader("动画电影", movies.size, topGap = true) }
            itemsIndexed(movies, key = { _, e -> "m${e.id}" }) { index, entry ->
                LibraryRow(
                    entry = entry,
                    shape = groupedItemShape(index, movies.size),
                    onManage = { onManage(entry) },
                ) { onOpenEntry(entry) }
            }
        }
    }
}

@Composable
private fun TmdbResults(
    results: List<SearchHit>,
    adding: Boolean,
    addStateFor: (SearchHit) -> SearchHubViewModel.AddState,
    onManage: (SearchHit) -> Unit,
    onPreview: (SearchHit) -> Unit,
    onAdd: (SearchHit) -> Unit,
) {
    val series = results.filter { it.mediaType == "tv" }.distinctBy { it.tmdbId }
    val movies = results.filter { it.mediaType == "movie" }.distinctBy { it.tmdbId }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(GroupedItemSpacing),
    ) {
        if (series.isNotEmpty()) {
            item { SectionHeader("TV 动画", series.size) }
            itemsIndexed(series, key = { _, hit -> "tv:${hit.tmdbId}" }) { index, hit ->
                TmdbRow(
                    hit = hit,
                    state = addStateFor(hit),
                    adding = adding,
                    shape = groupedItemShape(index, series.size),
                    onManage = onManage,
                    onPreview = onPreview,
                    onAdd = onAdd,
                )
            }
        }
        if (movies.isNotEmpty()) {
            item { SectionHeader("动画电影", movies.size, topGap = true) }
            itemsIndexed(movies, key = { _, hit -> "movie:${hit.tmdbId}" }) { index, hit ->
                TmdbRow(
                    hit = hit,
                    state = addStateFor(hit),
                    adding = adding,
                    shape = groupedItemShape(index, movies.size),
                    onManage = onManage,
                    onPreview = onPreview,
                    onAdd = onAdd,
                )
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
    onManage: (SearchHit) -> Unit,
    onPreview: (SearchHit) -> Unit,
    onAdd: (SearchHit) -> Unit,
) {
    Surface(
        onClick = { onPreview(hit) },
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
                PosterImage(hit.title, hit.posterPath, width = SearchPosterWidth)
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
                        if (hit.mediaType == "movie") "动画电影" else "TV 动画",
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                hit.overview?.let { overview ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.entries.isEmpty()) {
                Button(enabled = !adding, onClick = { onAdd(hit) }) { Text("加入") }
            } else {
                TextButton(enabled = !adding, onClick = { onManage(hit) }) { Text("管理") }
            }
        }
    }
}

@Composable
private fun LibraryRow(
    entry: EntryEntity,
    shape: androidx.compose.ui.graphics.Shape,
    onManage: () -> Unit,
    onClick: () -> Unit,
) {
    val overview = entry.overview?.takeIf { it.isNotBlank() }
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
                PosterImage(entry = entry, width = SearchPosterWidth)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f)
                    .align(if (overview == null) Alignment.CenterVertically else Alignment.Top),
            ) {
                Text(
                    text = entry.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        entry.year?.toString(),
                        if (entry.searchMediaType == "movie") "动画电影" else progressText(entry),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                overview?.let {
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
            TextButton(onClick = onManage) { Text("管理") }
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
