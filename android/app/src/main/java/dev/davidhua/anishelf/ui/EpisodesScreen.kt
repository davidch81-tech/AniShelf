package dev.davidhua.anishelf.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.ui.theme.ArtworkColorTheme
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.watchFor

// Only the notices item precedes the episodes in either viewport.
private const val FirstEpisodeIndex = 1

@Composable
internal fun EpisodesScreen(
    vm: DetailViewModel,
    initialSeason: Int?,
    onBack: () -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
) {
    val record by vm.entryRecord.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val accent by vm.posterAccent.collectAsStateWithLifecycle()
    val snackbar = rememberDetailFeedback(vm)

    ArtworkColorTheme(colors = entryDetailColors(accent)) {
        DetailCompletionPrompt(vm)
        val item = record?.value
        if (item != null) {
            EpisodesContent(item, vm, initialSeason, notes, snackbar, onBack, onOpenEpisode)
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
) {
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val records by vm.watchRows.collectAsStateWithLifecycle()
    val favorites by vm.favoriteEpisodes.collectAsStateWithLifecycle()
    val loading by vm.loadingSeasons.collectAsStateWithLifecycle()
    val errors by vm.seasonErrors.collectAsStateWithLifecycle()
    val refreshing by vm.refreshingSeasons.collectAsStateWithLifecycle()
    val refreshFailed by vm.seasonRefreshFailed.collectAsStateWithLifecycle()
    val reduced by vm.reduceMotion.collectAsStateWithLifecycle()
    val seasons = remember(item, episodes) { episodeSeasons(item, episodes) }
    var requested by rememberSaveable { mutableIntStateOf(initialSeason ?: item.seasonNumber ?: 1) }
    val season = seasons.find { it.seasonNumber == requested } ?: seasons.first()
    val key = season.seasonNumber
    val hasTmdb = item.tmdbId != null
    LaunchedEffect(key, season.episodeCount, item.tmdbId) {
        if (hasTmdb) vm.loadSeason(key)
    }

    val watch = remember(item, key, records) { item.watchFor(key, records.orEmpty()) }
    val all = remember(episodes, key) {
        episodes.filter { it.seasonNumber == key && it.number > 0 }.distinctBy { it.number }.sortedBy { it.number }
    }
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
    var batch by remember(key, filter) { mutableStateOf<Boolean?>(null) }
    var interval by remember(key) { mutableStateOf(false) }
    var manualWatch by rememberSaveable(key) { mutableStateOf(false) }
    var layoutPicker by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var jumping by remember { mutableStateOf(false) }
    var jumpQuery by remember { mutableStateOf("") }
    var showNotes by remember { mutableStateOf(false) }

    val haptics = rememberHaptics()
    val list = rememberLazyListState()
    val grid = rememberLazyGridState()
    val isList = mode == EpisodeLayout.List
    val activeNumber by remember(isList, results) {
        derivedStateOf {
            val index = if (isList) list.firstVisibleItemIndex else grid.firstVisibleItemIndex
            results.getOrNull(index - FirstEpisodeIndex)?.number ?: results.firstOrNull()?.number
        }
    }
    var anchor by rememberSaveable { mutableStateOf<Int?>(null) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    fun scroll(index: Int, pixels: Int = 0) {
        if (isList) list.requestScrollToItem(index, pixels) else grid.requestScrollToItem(index, pixels)
    }
    fun rememberPosition(keepOffset: Boolean) {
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
    fun switchMode(next: EpisodeLayout) {
        layoutPicker = false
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
    }
    fun submit(numbers: Set<Int>, watched: Boolean) {
        vm.markEpisodes(key, numbers, watched, batch = true)
        finishSelection()
    }

    BackHandler(enabled = selecting, onBack = ::finishSelection)
    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            // Reserve space for rows in landscape or when the IME is visible.
            val room = maxHeight - if (searching && !selecting) 72.dp else 0.dp
            val compact = room < 336.dp
            val selectSeason: (Int) -> Unit = {
                requested = it
                anchor = null
                finishSelection()
                scroll(0)
            }
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (selecting) {
                        IconButton(onClick = ::finishSelection) { Icon(Icons.Outlined.Close, "结束多选") }
                        Text("已选 ${selected.size}", Modifier.weight(1f))
                        IconButton(onClick = { selected = results.map { it.number }.toSet() }) {
                            Icon(Icons.Outlined.SelectAll, "全选当前结果")
                        }
                        IconButton(enabled = selected.isNotEmpty(), onClick = { batch = false }) {
                            Icon(Icons.Outlined.RemoveCircleOutline, "标记未看")
                        }
                        IconButton(enabled = selected.isNotEmpty(), onClick = { batch = true }) {
                            Icon(Icons.Outlined.DoneAll, "标记已看")
                        }
                    } else {
                        PageBackButton(onClick = onBack)
                        if (compact && seasons.size > 1) {
                            Box(Modifier.weight(1f)) { SeasonSelector(seasons, season, selectSeason) }
                        } else {
                            Text("分集列表", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleLarge)
                        }
                        IconButton(enabled = records != null && results.isNotEmpty(), onClick = {
                            selecting = true
                        }) { Icon(Icons.Outlined.Checklist, "批量选择") }
                        IconButton(onClick = {
                            searching = !searching
                            if (!searching) query = ""
                            scroll(0)
                        }) { Icon(if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                            if (searching) "退出搜索" else "搜索集数或标题") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
                            AppMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("显示方式 · ${mode.label}") }, onClick = {
                                    menu = false
                                    layoutPicker = true
                                })
                                if (ranges.isNotEmpty()) {
                                    DropdownMenuItem(text = { Text("定位集数区间") }, onClick = {
                                        menu = false
                                        jumpQuery = ""
                                        jumping = true
                                    })
                                }
                                DropdownMenuItem(text = { Text("连续标记已看…") }, enabled = all.isNotEmpty(), onClick = {
                                    menu = false
                                    interval = true
                                })
                                DropdownMenuItem(text = { Text("手动记录观看进度…") }, enabled = records != null,
                                    onClick = { menu = false; manualWatch = true })
                                DropdownMenuItem(text = { Text("分集记录（${notes.size}）") }, enabled = notes.isNotEmpty(),
                                    onClick = { menu = false; showNotes = true })
                                DropdownMenuItem(text = { Text("刷新季度") }, enabled = hasTmdb && !refreshing,
                                    onClick = { menu = false; vm.refreshSeasons(key) })
                                DropdownMenuItem(text = { Text("刷新本季分集") },
                                    enabled = hasTmdb && !refreshing && key !in loading,
                                    onClick = { menu = false; vm.loadSeason(key, force = true) })
                                DropdownMenuItem(text = { Text("回到顶部") }, onClick = { menu = false; scroll(0) })
                            }
                        }
                    }
                }
                if (searching && !selecting) {
                    LibrarySearchField(query, {
                        query = it
                        anchor = null
                        scroll(0)
                    }, "搜索本季集数或标题")
                }
                if (!compact) SeasonCard(seasons, season, watch.count, reduced, selectSeason)
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    // Layout selection also remains available in the overflow menu.
                    if (room >= 220.dp) {
                        ChoiceButtons(EpisodeLayout.entries.map { it to it.label }, mode, ::switchMode)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WatchFilter.entries) { option ->
                            FilterChip(status == option, { status = option; scroll(0) }, { Text(option.label) })
                        }
                        item { FilterChip(savedOnly, { savedOnly = !savedOnly; scroll(0) }, { Text("收藏") }) }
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
                            key in loading || records == null || refreshing -> LinearProgressIndicator(Modifier.fillMaxWidth())
                            failure != null && hasTmdb -> RetryNotice(failure) { vm.loadSeason(key, force = true) }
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
                        onClick = {
                            if (selecting) {
                                selected = if (number in selected) selected - number else selected + number
                            } else {
                                rememberPosition(true)
                                onOpenEpisode(key, number)
                            }
                        },
                        onLongClick = {
                            if (mode == EpisodeLayout.Numbers && !selecting) {
                                vm.markEpisodes(key, setOf(number), !watched, batch = false)
                            } else {
                                selecting = true
                                selected = selected + number
                            }
                        },
                        onWatch = {
                            haptics.tick()
                            vm.markEpisodes(key, setOf(number), !watched, batch = false)
                        },
                    )
                }
                val content = Modifier.weight(1f).fillMaxWidth()
                val padding = PaddingValues(bottom = 16.dp)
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
            }
        }

        if (layoutPicker) AlertDialog(
            onDismissRequest = { layoutPicker = false },
            title = { Text("显示方式") },
            text = { ChoiceButtons(EpisodeLayout.entries.map { it to it.label }, mode, ::switchMode) },
            confirmButton = { TextButton(onClick = { layoutPicker = false }) { Text("关闭") } },
        )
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
        if (showNotes) AlertDialog(
            onDismissRequest = { showNotes = false },
            title = { Text("分集记录") },
            text = {
                LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(notes) { note ->
                        Column {
                            Text("S${note.seasonNumber} E${note.episodeNumber}", color = MaterialTheme.colorScheme.primary)
                            Text(note.text)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotes = false }) { Text("关闭") } },
        )
        batch?.let { target ->
            val action = if (target) "标记已看" else "标记未看"
            ConfirmAction(action, "${season.name}，已选 ${selected.size} 集。确认更改这些分集？",
                action, onDismiss = { batch = null }) { submit(selected, target) }
        }
        if (manualWatch) ManualWatchDialog(season, { manualWatch = false }, ::submit)
        if (interval && all.isNotEmpty()) RangeDialog(season, all.map { it.number }, { interval = false }) { submit(it, true) }
    }
}

@Composable
private fun SeasonCard(
    seasons: List<SeasonSummary>,
    season: SeasonSummary,
    count: Int,
    reduced: Boolean,
    onSelect: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val total = season.episodeCount
    Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (seasons.size > 1) SeasonSelector(seasons, season, onSelect)
            else Text(season.name, style = MaterialTheme.typography.titleMedium)
            val progress = if (total > 0) count.toFloat() / total else 0f
            val ratio = if (total > 0) " / $total 集  ·  ${"%.1f".format(progress * 100)}%" else " 集 · 总数未知"
            Text("已看 $count$ratio", style = MaterialTheme.typography.titleLarge)
            if (total > 0) {
                Spacer(Modifier.height(8.dp))
                val level = progress.coerceIn(0f, 1f)
                val value = if (reduced) level else animateFloatAsState(level, label = "季度进度").value
                LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RangeDialog(season: SeasonSummary, numbers: List<Int>, dismiss: () -> Unit, confirm: (Set<Int>) -> Unit) {
    var first by rememberSaveable { mutableStateOf(numbers.first().toString()) }
    var last by rememberSaveable { mutableStateOf(numbers.last().toString()) }
    val start = first.toIntOrNull()
    val end = last.toIntOrNull()
    val valid = isContinuousRange(numbers, start, end)
    InputDialog("连续标记已看", "确认标记", valid, dismiss, {
        confirm((first.toInt()..last.toInt()).toSet())
    }) {
        Text(season.name)
        val keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)
        OutlinedTextField(first, { first = it }, label = { Text("从第几集") }, singleLine = true, keyboardOptions = keyboard)
        OutlinedTextField(last, { last = it }, label = { Text("到第几集") }, singleLine = true, keyboardOptions = keyboard)
        Text(if (valid) "将标记本季第 $first–$last 集为已看，包含筛选外的分集。" else "请输入本季已加载的连续集数。")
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
