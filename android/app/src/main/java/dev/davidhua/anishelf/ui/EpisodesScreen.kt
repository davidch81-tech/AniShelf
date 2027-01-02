package dev.davidhua.anishelf.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.ui.theme.ArtworkColorTheme
import kotlinx.coroutines.launch
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.watchFor
import dev.davidhua.anishelf.data.watchedTotalLabel

// Only the notices item precedes the episodes in either viewport.
private const val FirstEpisodeIndex = 1
private enum class EpisodeBatch(val label: String) {
    Watched("标记已看"), Unwatched("标记未看"), Favorite("收藏"), Unfavorite("取消收藏")
}

@Composable
internal fun EpisodesScreen(
    vm: DetailViewModel,
    initialSeason: Int?,
    onBack: () -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    onOpenNote: (Int, Int) -> Unit,
) {
    val record by vm.entryRecord.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val accent by vm.posterAccent.collectAsStateWithLifecycle()
    val snackbar = rememberDetailFeedback(vm)

    ArtworkColorTheme(colors = entryDetailColors(accent)) {
        DetailCompletionPrompt(vm)
        val item = record?.value
        if (item != null) {
            EpisodesContent(item, vm, initialSeason, notes, snackbar, onBack, onOpenEpisode, onOpenNote)
        } else {
            Scaffold { padding ->
                if (record == null) {
                    ContentState("正在加载作品", Modifier.fillMaxSize().padding(padding), loading = true)
                } else {
                    ContentState("该作品已不在资料库中", Modifier.fillMaxSize().padding(padding),
                        action = "返回", onAction = onBack)
                }
            }
        }
    }
}

@Composable
private fun EpisodesContent(
    item: EntryEntity,
    vm: DetailViewModel,
    initialSeason: Int?,
    notes: List<EpisodeNoteEntity>,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    onOpenNote: (Int, Int) -> Unit,
) {
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val records by vm.watchRows.collectAsStateWithLifecycle()
    val favorites by vm.favoriteEpisodes.collectAsStateWithLifecycle()
    val loading by vm.loadingSeasons.collectAsStateWithLifecycle()
    val errors by vm.seasonErrors.collectAsStateWithLifecycle()
    val refreshing by vm.refreshingSeasons.collectAsStateWithLifecycle()
    val refreshFailed by vm.seasonRefreshFailed.collectAsStateWithLifecycle()
    val reduced by vm.reduceMotion.collectAsStateWithLifecycle()
    val seasons = remember(item, episodes, initialSeason) { episodeSeasons(item, episodes, initialSeason) }
    var requested by rememberSaveable { mutableIntStateOf(initialSeason ?: item.seasonNumber ?: 1) }
    val season = seasons.find { it.seasonNumber == requested } ?: seasons.first()
    val key = season.seasonNumber
    val hasTmdb = item.tmdbId != null
    val seasonNumbers = remember(seasons) { seasons.map { it.seasonNumber } }
    val seasonIndex = seasonNumbers.indexOf(key)
    val seasonPager = androidx.compose.runtime.key(seasonNumbers) {
        rememberPagerState(initialPage = seasonIndex) { seasonNumbers.size }
    }
    // Season metadata can arrive after the current season has already loaded.
    val neighbors = adjacentSeasons(seasonNumbers, seasonIndex)
    LaunchedEffect(neighbors, item.tmdbId) {
        if (hasTmdb) neighbors.forEach { vm.loadSeason(it) }
    }

    val watch = remember(item, key, records) { item.watchFor(key, records.orEmpty()) }
    val all = remember(episodes, key) {
        episodes.filter { it.seasonNumber == key && it.number > 0 }.distinctBy { it.number }.sortedBy { it.number }
    }
    val progress = episodeProgress(key, loading, refreshing, recordsReady = records != null, hasEpisodes = all.isNotEmpty())
    val saved = remember(favorites, key) { favorites.filter { it.first == key }.map { it.second }.toSet() }
    val noted = remember(notes, key) {
        notes.filter { it.seasonNumber == key && it.text.isNotBlank() }.map { it.episodeNumber }.toSet()
    }
    var mode by rememberSaveable { mutableStateOf(vm.episodeLayout) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf(WatchFilter.All) }
    var savedOnly by rememberSaveable { mutableStateOf(false) }
    var notedOnly by rememberSaveable { mutableStateOf(false) }
    val filter = EpisodeFilter(query, status, savedOnly, notedOnly)
    val results = remember(all, filter, watch, saved, noted) { filter.apply(all, watch, saved, noted) }
    val ranges = remember(results, season) { episodeRanges(results, season.episodeCount) }
    var selected by remember(key, filter) { mutableStateOf(emptySet<Int>()) }
    var selecting by remember(key, filter) { mutableStateOf(false) }
    var batch by remember(key, filter) { mutableStateOf<EpisodeBatch?>(null) }
    var batchMenu by remember(key, filter) { mutableStateOf(false) }
    var revealed by remember(key, filter, mode) { mutableStateOf<Int?>(null) }
    var pendingProgress by rememberSaveable { mutableStateOf(true) }
    var manualWatch by rememberSaveable(key) { mutableStateOf(false) }
    var layoutPicker by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var jumping by remember { mutableStateOf(false) }
    var jumpQuery by remember { mutableStateOf("") }

    val recordsReady = records != null
    var loadedProgressEpisodes by remember(key, season.episodeCount, item.tmdbId) { mutableStateOf<Set<Int>?>(null) }
    LaunchedEffect(key, season.episodeCount, item.tmdbId, recordsReady) {
        if (!hasTmdb || pendingProgress && !recordsReady) return@LaunchedEffect
        if (pendingProgress) {
            val targets = viewingProgressLoadTargets(watch, season.episodeCount)
            loadedProgressEpisodes = vm.loadSeasonForProgress(key, targets)
        } else {
            vm.loadSeason(key)
        }
    }

    val haptics = rememberHaptics()
    // Apply the new season and its initial scroll position in the same layout pass.
    val list = androidx.compose.runtime.key(key) { rememberLazyListState() }
    val grid = androidx.compose.runtime.key(key) { rememberLazyGridState() }
    val isList = mode == EpisodeLayout.List
    val topButtonThreshold = with(LocalDensity.current) { 96.dp.roundToPx() }
    val showBackToTop by remember(isList, list, grid, topButtonThreshold) {
        derivedStateOf {
            val index = if (isList) list.firstVisibleItemIndex else grid.firstVisibleItemIndex
            val offset = if (isList) list.firstVisibleItemScrollOffset else grid.firstVisibleItemScrollOffset
            index > FirstEpisodeIndex || offset >= topButtonThreshold
        }
    }
    val activeNumber by remember(isList, results) {
        derivedStateOf {
            val index = if (isList) list.firstVisibleItemIndex else grid.firstVisibleItemIndex
            results.getOrNull(index - FirstEpisodeIndex)?.number ?: results.firstOrNull()?.number
        }
    }
    var anchor by rememberSaveable { mutableStateOf<Int?>(null) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    fun scroll(index: Int, pixels: Int = 0) {
        pendingProgress = false
        revealed = null
        if (isList) list.requestScrollToItem(index, pixels) else grid.requestScrollToItem(index, pixels)
    }
    fun rememberPosition(keepOffset: Boolean) {
        pendingProgress = false
        val index = if (isList) list.firstVisibleItemIndex else grid.firstVisibleItemIndex
        anchor = results.getOrNull(index - FirstEpisodeIndex)?.number ?: 0
        offset = when {
            !keepOffset -> 0
            isList -> list.firstVisibleItemScrollOffset
            else -> grid.firstVisibleItemScrollOffset
        }
    }
    LaunchedEffect(mode, anchor, results, records) {
        val number = anchor ?: return@LaunchedEffect
        if (records == null) return@LaunchedEffect
        if (number > 0 && results.isEmpty()) return@LaunchedEffect
        val index = if (number == 0) 0 else episodeAnchor(results, number) + FirstEpisodeIndex
        scroll(index, offset)
        anchor = null
    }
    val loadedNumbersVisible = remember(all) { all.mapTo(mutableSetOf()) { it.number } }
    val waitForProgress = hasTmdb && viewingProgressLoadPending(loadedNumbersVisible, loadedProgressEpisodes)
    LaunchedEffect(key, records, results, pendingProgress, season.episodeCount, waitForProgress) {
        if (!pendingProgress || records == null) return@LaunchedEffect
        val index = viewingProgressIndex(results, watch, season.episodeCount, waitForProgress = waitForProgress)
            ?: return@LaunchedEffect
        if (index > 0) scroll(index + FirstEpisodeIndex) else pendingProgress = false
    }
    val browsingScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) pendingProgress = false
                return Offset.Zero
            }
        }
    }
    fun switchMode(next: EpisodeLayout) {
        layoutPicker = false
        if (next == mode) return
        rememberPosition(false)
        mode = next
        vm.episodeLayout = next
    }
    fun jump(range: EpisodeRange) {
        jumping = false
        scroll(range.index + FirstEpisodeIndex)
    }
    fun finishSelection() {
        selected = emptySet()
        selecting = false
        batchMenu = false
        batch = null
    }
    fun submit(numbers: Set<Int>, watched: Boolean) {
        vm.markEpisodes(key, numbers, watched, batch = true)
        finishSelection()
    }

    fun applySeason(number: Int) {
        if (number == key) return
        requested = number
        pendingProgress = false
        anchor = null
        finishSelection()
    }

    val scope = rememberCoroutineScope()
    fun selectSeason(number: Int, animate: Boolean) {
        val index = seasonNumbers.indexOf(number)
        if (index < 0) return
        if (animate && !reduced) {
            scope.launch { seasonPager.animateScrollToPage(index) }
        } else {
            // The compact toolbar can select a season before the pager is laid out.
            seasonPager.requestScrollToPage(index)
            applySeason(number)
        }
    }
    LaunchedEffect(seasonPager, seasonPager.settledPage) {
        val number = seasonNumbers[seasonPager.settledPage.coerceIn(seasonNumbers.indices)]
        applySeason(number)
    }

    BackHandler(enabled = selecting || revealed != null) {
        if (selecting) finishSelection() else revealed = null
    }
    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            // Reserve space for rows in landscape or when the IME is visible.
            val room = maxHeight - if (searching) 72.dp else 0.dp
            val compact = room < 336.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        IconButton(onClick = ::finishSelection) { Icon(Icons.Outlined.Close, "结束多选") }
                        Text("已选 ${selected.size}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(enabled = selected.isNotEmpty(), onClick = { batch = EpisodeBatch.Unwatched }) {
                            Icon(Icons.Outlined.RemoveCircleOutline, EpisodeBatch.Unwatched.label)
                        }
                        IconButton(enabled = selected.isNotEmpty(), onClick = { batch = EpisodeBatch.Watched }) {
                            Icon(Icons.Outlined.DoneAll, EpisodeBatch.Watched.label)
                        }
                        Box {
                            IconButton(onClick = { batchMenu = true }) {
                                Icon(Icons.Outlined.MoreVert, "更多批量操作")
                            }
                            AppMenu(batchMenu, { batchMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("全选当前结果") },
                                    leadingIcon = { Icon(Icons.Outlined.SelectAll, null) },
                                    onClick = {
                                        batchMenu = false
                                        selected = results.map { it.number }.toSet()
                                    },
                                )
                                for (action in listOf(EpisodeBatch.Favorite, EpisodeBatch.Unfavorite)) {
                                    DropdownMenuItem(
                                        text = { Text(action.label) },
                                        leadingIcon = {
                                            Icon(if (action == EpisodeBatch.Favorite) Icons.Outlined.BookmarkAdd
                                            else Icons.Outlined.BookmarkRemove, null)
                                        },
                                        enabled = selected.isNotEmpty(),
                                        onClick = { batchMenu = false; batch = action },
                                    )
                                }
                            }
                        }
                    } else {
                        PageBackButton(onClick = onBack)
                        if (compact && seasons.size > 1) {
                            Box(Modifier.weight(1f)) {
                                SeasonSelector(seasons, season) { selectSeason(it, animate = false) }
                            }
                        } else {
                            Text("分集列表", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleLarge)
                        }
                        Box {
                            IconButton(onClick = { layoutPicker = true }) {
                                val icon = when (mode) {
                                    EpisodeLayout.List -> Icons.AutoMirrored.Outlined.ViewList
                                    EpisodeLayout.Stills -> Icons.Outlined.PhotoLibrary
                                    EpisodeLayout.Numbers -> Icons.Outlined.GridView
                                }
                                Icon(icon, "显示方式，当前为${mode.label}")
                            }
                            AppMenu(layoutPicker, { layoutPicker = false }) {
                                EpisodeLayout.entries.forEach { layout ->
                                    ChoiceMenuItem(layout.label, checked = layout == mode) { switchMode(layout) }
                                }
                            }
                        }
                        IconButton(onClick = {
                            searching = !searching
                            if (!searching) query = ""
                            scroll(0)
                        }) { Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                            if (searching) "退出搜索" else "搜索集数或标题") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
                            AppMenu(menu, { menu = false }) {
                                if (ranges.isNotEmpty()) {
                                    DropdownMenuItem(text = { Text("定位集数区间") }, onClick = {
                                        menu = false
                                        jumpQuery = ""
                                        jumping = true
                                    })
                                }
                                DropdownMenuItem(
                                    text = { Text("批量选择") },
                                    enabled = records != null && results.isNotEmpty(),
                                    onClick = {
                                        menu = false
                                        revealed = null
                                        pendingProgress = false
                                        selecting = true
                                    },
                                )
                                DropdownMenuItem(text = { Text("手动记录观看进度…") }, enabled = records != null,
                                    onClick = { menu = false; manualWatch = true })
                                DropdownMenuItem(text = { Text("刷新季度") }, enabled = hasTmdb && !refreshing,
                                    onClick = { menu = false; vm.refreshSeasons(key) })
                                DropdownMenuItem(text = { Text("刷新本季分集") },
                                    enabled = hasTmdb && !refreshing && key !in loading,
                                    onClick = { menu = false; vm.loadSeason(key, force = true) })
                            }
                        }
                    }
                }
                // Keep the search field and season card in place while a selection drag is active.
                if (searching) {
                    LibrarySearchField(query, {
                        query = it
                        anchor = null
                        scroll(0)
                    }, "搜索本季集数或标题")
                }
                if (!compact) SeasonCard(
                    seasons, seasonPager, reduced, enabled = !selecting,
                    watchedCount = { summary ->
                        item.watchFor(summary.seasonNumber, records.orEmpty()).countInSeason(summary.episodeCount)
                    },
                    onSelect = { selectSeason(it, animate = true) },
                )
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WatchFilter.entries) { option ->
                            FilterChip(status == option, { status = option; scroll(0) }, { Text(option.label) })
                        }
                        item {
                            FilterChip(
                                selected = savedOnly,
                                onClick = { savedOnly = !savedOnly; scroll(0) },
                                label = { Text("收藏") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = FavoriteContainerColor,
                                    selectedLabelColor = FavoriteContentColor,
                                ),
                            )
                        }
                        item { FilterChip(notedOnly, { notedOnly = !notedOnly; scroll(0) }, { Text("有笔记") }) }
                    }
                }
                val notices: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ranges.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ranges) { range ->
                                    FilledTonalButton(onClick = { jump(range) }) { Text("${range.first}–${range.last}") }
                                }
                            }
                        }
                        if (refreshFailed) {
                            SheetError("季度刷新失败，请在更多操作中重试。")
                        }
                        val failure = errors[key]
                        when {
                            progress == EpisodeProgress.Inline ->
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                            failure != null && progress == EpisodeProgress.None && hasTmdb ->
                                RetryNotice(failure) { vm.loadSeason(key, force = true) }
                            all.isEmpty() && hasTmdb -> RetryNotice("暂时没有可显示的分集。") {
                                vm.loadSeason(key, force = true)
                            }
                            all.isEmpty() -> Text("暂时没有可显示的分集。")
                            all.size < season.episodeCount -> Text("已缓存 ${all.size} / ${season.episodeCount} 集",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (all.isEmpty() && records != null) {
                            FilledTonalButton(onClick = { manualWatch = true }) { Text("手动记录观看进度") }
                        }
                        if (results.isEmpty() && all.isNotEmpty()) {
                            TextButton(onClick = {
                                query = ""
                                status = WatchFilter.All
                                savedOnly = false
                                notedOnly = false
                            }) { Text("无匹配分集，清除搜索和筛选") }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }
                val visible = if (records != null) results else emptyList()
                val cell: @Composable (Int, dev.davidhua.anishelf.data.EpisodeInfo) -> Unit = { index, episode ->
                    val number = episode.number
                    val watched = watch.watched(number)
                    EpisodeCell(episode, mode, index, results.size, watched, number in saved, number in noted,
                        selecting, number in selected, reduced,
                        revealed = revealed == number,
                        onReveal = { open ->
                            if (open) revealed = number else if (revealed == number) revealed = null
                        },
                        onClick = {
                            if (selecting) {
                                selected = if (number in selected) selected - number else selected + number
                            } else {
                                revealed = null
                                rememberPosition(true)
                                onOpenEpisode(key, number)
                            }
                        },
                        onStartSelection = {
                            revealed = null
                            pendingProgress = false
                            selecting = true
                            selected = EpisodeDragAction.forStart(number in selected).applyTo(selected, listOf(number))
                        },
                        onNote = {
                            revealed = null
                            rememberPosition(true)
                            onOpenNote(key, number)
                        },
                        onFavorite = {
                            revealed = null
                            haptics.tick()
                            vm.toggleEpisodeFavorite(key, number)
                        },
                        onWatch = {
                            revealed = null
                            haptics.tick()
                            vm.markEpisodes(key, setOf(number), !watched, batch = false)
                        },
                    )
                }
                val selectDrag = Modifier.episodeDragSelection(
                    scrollState = if (isList) list else grid,
                    gestureKey = key to filter,
                    visibleItems = {
                        if (isList) list.layoutInfo.visibleItemsInfo.mapNotNull { row ->
                            if (row.index < FirstEpisodeIndex) null else EpisodeHit(
                                row.index - FirstEpisodeIndex,
                                Rect(0f, row.offset.toFloat(), list.layoutInfo.viewportSize.width.toFloat(),
                                    (row.offset + row.size).toFloat()),
                            )
                        } else grid.layoutInfo.visibleItemsInfo.mapNotNull { tile ->
                            if (tile.index < FirstEpisodeIndex) null else EpisodeHit(
                                tile.index - FirstEpisodeIndex,
                                Rect(tile.offset.x.toFloat(), tile.offset.y.toFloat(),
                                    (tile.offset.x + tile.size.width).toFloat(), (tile.offset.y + tile.size.height).toFloat()),
                            )
                        }
                    },
                    isSelected = { visible.getOrNull(it)?.number in selected },
                    onSelect = { indices, action ->
                        if (!selecting) haptics.tick()
                        revealed = null
                        pendingProgress = false
                        selecting = true
                        selected = action.applyTo(selected, indices.mapNotNull { visible.getOrNull(it)?.number })
                    },
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val content = Modifier.fillMaxSize().nestedScroll(browsingScroll)
                        .then(if (mode == EpisodeLayout.Numbers) Modifier else selectDrag)
                    // Keep the viewport stable as the floating button appears or disappears.
                    val padding = PaddingValues(bottom = 72.dp)
                    if (isList) {
                        LazyColumn(content, state = list, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            item("notices") { notices() }
                            itemsIndexed(visible, key = { _, episode -> "$key-${episode.number}" }) { index, episode ->
                                cell(index, episode)
                            }
                        }
                    } else {
                        val width = (60 * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
                        val columns = if (mode == EpisodeLayout.Stills) GridCells.Fixed(2) else GridCells.Adaptive(width)
                        LazyVerticalGrid(columns, content, state = grid, contentPadding = padding,
                            verticalArrangement = Arrangement.spacedBy(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item("notices", span = { GridItemSpan(maxLineSpan) }) { notices() }
                            gridItemsIndexed(visible, key = { _, episode -> "$key-${episode.number}" }) { index, episode ->
                                cell(index, episode)
                            }
                        }
                    }
                    if (progress == EpisodeProgress.Overlay) {
                        LinearProgressIndicator(Modifier.align(Alignment.TopCenter).fillMaxWidth())
                    }
                    EpisodeBackToTop(
                        visible = showBackToTop && !selecting,
                        reduced = reduced,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp),
                        onClick = { scroll(0) },
                    )
                }
            }
        }

        if (jumping) {
            val number = jumpQuery.trim().toIntOrNull()
            val match = results.indexOfFirst { it.number == number }
            AlertDialog(
                onDismissRequest = { jumping = false },
                title = { Text("定位分集") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(season.name, style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = jumpQuery,
                            onValueChange = { jumpQuery = it },
                            label = { Text("集号") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = jumpQuery.isNotBlank() && match < 0,
                            supportingText = if (jumpQuery.isNotBlank() && match < 0) {
                                { Text("当前筛选结果中没有这一集") }
                            } else null,
                        )
                        Text("按区间跳转", Modifier.semantics { heading() },
                            style = MaterialTheme.typography.labelLarge)
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(108.dp),
                            modifier = Modifier.heightIn(max = 216.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            gridItems(ranges, key = { it.first }) { range ->
                                FilterChip(
                                    selected = activeNumber?.let { it in range.first..range.last } == true,
                                    onClick = { jump(range) },
                                    label = { Text("${range.first}–${range.last}") },
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = match >= 0, onClick = {
                        jumping = false
                        scroll(match + FirstEpisodeIndex)
                    }) { Text("跳转") }
                },
                dismissButton = { TextButton(onClick = { jumping = false }) { Text("关闭") } },
            )
        }
        batch?.let { action ->
            ConfirmAction(action.label, "${season.name}，已选 ${selected.size} 集。确认更改这些分集？",
                action.label, onDismiss = { batch = null }) {
                when (action) {
                    EpisodeBatch.Watched -> submit(selected, true)
                    EpisodeBatch.Unwatched -> submit(selected, false)
                    EpisodeBatch.Favorite, EpisodeBatch.Unfavorite -> {
                        vm.setEpisodeFavorites(key, selected, action == EpisodeBatch.Favorite)
                        finishSelection()
                    }
                }
            }
        }
        if (manualWatch) ManualWatchDialog(season, { manualWatch = false }, ::submit)
    }
}

@Composable
private fun EpisodeBackToTop(
    visible: Boolean,
    reduced: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reduced) EnterTransition.None else fadeIn(),
        exit = if (reduced) ExitTransition.None else fadeOut(),
    ) {
        val colors = MaterialTheme.colorScheme
        Surface(
            onClick = onClick,
            modifier = Modifier.size(56.dp).semantics { role = Role.Button },
            shape = MaterialTheme.shapes.large,
            color = colors.primaryContainer,
            contentColor = colors.onPrimaryContainer,
            border = BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.VerticalAlignTop, "回到顶部")
            }
        }
    }
}

@Composable
private fun SeasonCard(
    seasons: List<SeasonSummary>,
    pager: PagerState,
    reduced: Boolean,
    enabled: Boolean,
    watchedCount: (SeasonSummary) -> Int,
    onSelect: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val page = pager.currentPage
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.secondaryContainer) {
        Box {
            HorizontalPager(
                state = pager,
                key = { seasons[it].seasonNumber },
                userScrollEnabled = enabled && seasons.size > 1,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) { index ->
                val season = seasons[index]
                val total = season.episodeCount.takeIf { it > 0 }
                val count = watchedCount(season)
                val progress = if (total != null) (count.toFloat() / total).coerceIn(0f, 1f) else 0f
                val label = watchedTotalLabel(count, total)
                val summary = if (total != null) "$label · ${"%.1f".format(progress * 100)}%"
                    else "$label · 总数未知"
                Column(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = if (seasons.size > 1) 48.dp else 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (seasons.size > 1) {
                        SeasonSelector(
                            seasons, season,
                            compact = true,
                            textStyle = MaterialTheme.typography.titleMedium,
                            enabled = enabled,
                            onSelect = onSelect,
                        )
                    } else {
                        Text(
                            season.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(summary, style = MaterialTheme.typography.titleLarge)
                    if (total != null) {
                        val value = if (reduced) progress else animateFloatAsState(progress, label = "季度进度").value
                        LinearProgressIndicator(
                            progress = { value },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                    }
                }
            }
            if (seasons.size > 1) {
                IconButton(
                    onClick = { seasons.getOrNull(page - 1)?.let { onSelect(it.seasonNumber) } },
                    enabled = enabled && page > 0,
                    modifier = Modifier.align(Alignment.CenterStart),
                ) { Icon(Icons.Outlined.ChevronLeft, "上一季") }
                IconButton(
                    onClick = { seasons.getOrNull(page + 1)?.let { onSelect(it.seasonNumber) } },
                    enabled = enabled && page < seasons.lastIndex,
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) { Icon(Icons.Outlined.ChevronRight, "下一季") }
            }
        }
    }
}

@Composable
private fun ManualWatchDialog(
    season: SeasonSummary,
    dismiss: () -> Unit,
    confirm: (Set<Int>, Boolean) -> Unit,
) {
    var first by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    var watched by rememberSaveable { mutableStateOf(true) }
    val range = manualWatchRange(first, last)
    InputDialog("手动记录观看进度", "确认标记", range != null, dismiss, {
        range?.let { confirm(it.toSet(), watched) }
    }) {
        Text(season.name)
        ChoiceButtons(listOf(true to "标记已看", false to "标记未看"), watched, { watched = it })
        val keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
        OutlinedTextField(first, { first = it }, label = { Text("集号或起始集") }, singleLine = true, keyboardOptions = keyboard)
        OutlinedTextField(last, { last = it }, label = { Text("结束集（选填）") }, singleLine = true, keyboardOptions = keyboard)
        if (range == null && first.isNotBlank()) Text("请输入有效集号，每次最多标记 $MaxManualWatchEpisodes 集。")
    }
}

@Composable
internal fun ViewingCompletionDialog(onDecision: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onDecision(false) },
        title = { Text("标记为看过？") },
        text = { Text("这一条目记录的常规分集已全部看完。") },
        confirmButton = { TextButton(onClick = { onDecision(true) }) { Text("标记看过") } },
        dismissButton = { TextButton(onClick = { onDecision(false) }) { Text("暂不") } },
    )
}
