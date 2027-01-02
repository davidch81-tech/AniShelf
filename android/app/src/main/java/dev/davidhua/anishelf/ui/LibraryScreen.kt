package dev.davidhua.anishelf.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Tune
import dev.davidhua.anishelf.ui.theme.ImmersiveMode
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.EntryEntity

@Composable
internal fun rememberLibraryMenu(): androidx.compose.runtime.MutableState<Long?> {
    val menu = remember { mutableStateOf<Long?>(null) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) {
        menu.value = null
    }
    return menu
}

internal fun Modifier.blockLibraryTouches(): Modifier = pointerInput(Unit) {
    // Join hit testing as the top sibling without consuming child-button gestures.
    awaitPointerEventScope {
        while (true) awaitPointerEvent()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    vm: LibraryViewModel,
    onOpenEntry: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOverview: () -> Unit,
    onScroll: (Boolean) -> Unit = {},
    onOpenPortraitEntry: (Long) -> Unit = onOpenEntry,
    onOpenNotebook: () -> Unit,
    onOpenUrl: (String) -> Unit,
    backdrop: LibraryBackdrop?,
) {
    val snapshot by vm.visibleEntries.collectAsStateWithLifecycle()
    val entries = snapshot.orEmpty()
    // A predictive back preview can compose the Library before the detail route is popped.
    var actionEntryId by rememberLibraryMenu()
    val query by vm.query.collectAsStateWithLifecycle()
    val statusFilters by vm.statusFilters.collectAsStateWithLifecycle()
    val typeFilters by vm.typeFilters.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val viewMode by vm.viewMode.collectAsStateWithLifecycle()
    val coverFlowReflection by vm.coverFlowReflection.collectAsStateWithLifecycle()
    val reflectionFraction by vm.reflectionFraction.collectAsStateWithLifecycle()
    val focusOverviewLines by vm.focusOverviewLines.collectAsStateWithLifecycle()
    val focusShowRating by vm.focusShowRating.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val selectedCategory by vm.selectedCategory.collectAsStateWithLifecycle()
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val fullScreenCover = viewMode == "cover" && isLandscape
    val snackbar = remember { SnackbarHostState() }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    val navigationScroll = rememberNavigationScroll(onScroll)
    val footer = floatingContentPadding() + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    // 横屏 CoverFlow 全屏：隐藏 Tab / 搜索等 chrome；同时放开横屏（其它页面锁定竖屏）
    LaunchedEffect(viewMode, isLandscape) {
        ImmersiveMode.hideChrome = viewMode == "cover" && isLandscape
        dev.davidhua.anishelf.ui.theme.OrientationPolicy.coverFlowActive = viewMode == "cover"
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { dev.davidhua.anishelf.ui.theme.OrientationPolicy.coverFlowActive = false }
    }
    // 切换展示格式时把底栏恢复，避免滚动隐藏后切到 CoverFlow 不回来
    LaunchedEffect(viewMode) {
        onScroll(true)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            ImmersiveMode.hideChrome = false
        }
    }

    val libraryBackground = MaterialTheme.colorScheme.background
    val density = LocalDensity.current
    val initialHeaderHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 58.dp
    var headerHeightPx by remember { mutableStateOf(0) }
    val headerHeight = when {
        fullScreenCover -> 0.dp
        headerHeightPx > 0 -> with(density) { headerHeightPx.toDp() }
        else -> initialHeaderHeight
    }
    androidx.compose.runtime.DisposableEffect(backdrop) {
        onDispose { backdrop?.origin = null }
    }
    Box(modifier = Modifier.fillMaxSize().background(libraryBackground)) {
        val content = Modifier.fillMaxSize().background(libraryBackground)
        Column(modifier = backdrop?.source(content) ?: content) {

            if (snapshot == null) {
                Spacer(Modifier.height(headerHeight))
                ContentState("正在加载资料库", Modifier.fillMaxSize(), loading = true)
            } else if (entries.isEmpty()) {
                Spacer(Modifier.height(headerHeight))
                EmptyLibrary(
                    hasQuery = query.isNotBlank(),
                    hasFilter = statusFilters.isNotEmpty() || typeFilters.isNotEmpty(),
                    onOpenSettings = onOpenSettings,
                )
            } else if (viewMode == "list") {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().nestedScroll(navigationScroll),
                    contentPadding = PaddingValues(top = headerHeight, bottom = footer),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        ListRow(
                            entry = entry,
                            onClick = { onOpenEntry(entry.id) },
                            onLongClick = { actionEntryId = entry.id },
                        )
                    }
                }
            } else if (viewMode == "cover") {
                dev.davidhua.anishelf.ui.coverflow.CoverFlow(
                    entries = entries,
                    modifier = Modifier.padding(top = headerHeight),
                    onOpenEntry = onOpenEntry,
                    onOpenPortrait = onOpenPortraitEntry,
                    reflectionEnabled = coverFlowReflection,
                    reflectionFraction = reflectionFraction,
                    focusOverviewLines = focusOverviewLines,
                    focusShowRating = focusShowRating,
                    onLongPressEntry = { actionEntryId = it },
                    initialPosition = vm.coverFlowPosition,
                    onPositionChange = { vm.coverFlowPosition = it },
                )
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    modifier = Modifier.fillMaxSize().nestedScroll(navigationScroll),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = headerHeight + 8.dp, bottom = footer),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        PosterCard(
                            entry = entry,
                            onClick = { onOpenEntry(entry.id) },
                            onLongClick = { actionEntryId = entry.id },
                        )
                    }
                }
            }
        }

        if (!fullScreenCover) {
            Column(Modifier.onSizeChanged { headerHeightPx = it.height }
                .blockLibraryTouches()) {
                GlassHeader(
                    count = entries.size,
                    backdrop = backdrop,
                    statusFilters = statusFilters,
                    typeFilters = typeFilters,
                    sort = sort,
                    onStatus = vm::toggleStatusFilter,
                    onType = vm::toggleTypeFilter,
                    onClear = vm::clearFilters,
                    onSort = vm::onSortChange,
                    onOpenSettings = onOpenSettings,
                    onOpenOverview = onOpenOverview,
                    onOpenNotebook = onOpenNotebook,
                )
                busy?.let { TaskProgress(it) }
            }
            if (!ImmersiveMode.hideChrome) ViewModeButton(
                current = viewMode,
                onSelect = vm::setViewMode,
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = floatingSideOffset()),
            )
        }

        AppSnackbarHost(
            state = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter),
            aboveNavigation = !ImmersiveMode.hideChrome,
        )
        LibraryEntryActions(
            entry = entries.firstOrNull { it.id == actionEntryId },
            onDismiss = { actionEntryId = null },
            vm = vm,
            snackbar = snackbar,
            onOpenUrl = onOpenUrl,
        )
    }
}

/** The toolbar draws a cropped backdrop below its sharp foreground. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GlassHeader(
    count: Int,
    backdrop: LibraryBackdrop?,
    statusFilters: Set<LibraryFilter>,
    typeFilters: Set<String>,
    sort: LibrarySort,
    onStatus: (LibraryFilter) -> Unit,
    onType: (String) -> Unit,
    onClear: () -> Unit,
    onSort: (LibrarySort) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOverview: () -> Unit,
    onOpenNotebook: () -> Unit,
) {
    val haptics = rememberHaptics()
    var filterOpen by remember { mutableStateOf(false) }
    val activeStatuses = statusFilters.filter { it != LibraryFilter.ALL }
    val active = activeStatuses.size + typeFilters.size
    val filterSummary = (activeStatuses.map { it.label } + typeFilters.sorted().map {
        if (it == "movie") "电影" else "TV 动画"
    }).distinct().joinToString(" · ")
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            .libraryGlass(backdrop, colors.surface, opacity = 0.72f)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                Column(Modifier.heightIn(min = 48.dp)
                    .clickable(role = Role.Button, onClickLabel = "查看观影概况") {
                        haptics.tick()
                        onOpenOverview()
                    }.padding(vertical = 6.dp)) {
                    Text(
                        text = "资料库",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "$count 部动画",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            IconButton(
                onClick = {
                    haptics.tick()
                    filterOpen = true
                },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "筛选与排序",
                    tint = when {
                        active > 0 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            IconButton(onClick = onOpenNotebook) {
                Icon(Icons.Outlined.AutoStories, contentDescription = "笔记本", tint = colors.onSurfaceVariant)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "设置", tint = colors.onSurfaceVariant)
            }
        }
        if (active > 0) {
            Surface(
                color = colors.secondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(Modifier.padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("已筛选 · $filterSummary", Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = onClear) { Text("清除") }
                }
            }
        }
    }

    MenuSheet(visible = filterOpen, onDismiss = { filterOpen = false }, title = "筛选与排序") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("观看状态", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = 3,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LibraryFilter.entries.forEach { item ->
                        FilterSheetOption(
                            modifier = Modifier.weight(1f),
                            title = item.label,
                            icon = when (item) {
                                LibraryFilter.ALL -> Icons.Outlined.Apps
                                LibraryFilter.WATCHING -> Icons.Outlined.PlayCircleOutline
                                LibraryFilter.WATCHED -> Icons.Outlined.CheckCircleOutline
                                LibraryFilter.PLANNED -> Icons.Outlined.BookmarkBorder
                                LibraryFilter.DROPPED -> Icons.Outlined.PauseCircleOutline
                                LibraryFilter.FAVORITE -> Icons.Outlined.FavoriteBorder
                            },
                            selected = if (item == LibraryFilter.ALL) statusFilters.isEmpty() else item in statusFilters,
                            favorite = item == LibraryFilter.FAVORITE,
                            onClick = { haptics.tick(); onStatus(item) },
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("类型", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = 2,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("series" to "TV 动画", "movie" to "电影").forEach { (key, label) ->
                        FilterSheetOption(
                            modifier = Modifier.weight(1f),
                            title = label,
                            icon = if (key == "series") Icons.Outlined.Tv else Icons.Outlined.Movie,
                            selected = key in typeFilters,
                            onClick = { haptics.tick(); onType(key) },
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("排序方式", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    maxItemsInEachRow = 2,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LibrarySort.entries.forEach { option ->
                        FilterSheetOption(
                            modifier = Modifier.weight(1f),
                            title = option.label,
                            selected = option == sort,
                            singleChoice = true,
                            onClick = {
                                if (option != sort) {
                                    haptics.tick()
                                    onSort(option)
                                }
                            },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onClear, enabled = active > 0, shape = FilterOptionShape) { Text("清除筛选") }
                androidx.compose.material3.Button(onClick = { filterOpen = false }, shape = FilterOptionShape) { Text("完成") }
            }
        }
    }
}

private val FilterOptionShape = RoundedCornerShape(14.dp)

@Composable
private fun FilterSheetOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    singleChoice: Boolean = false,
    favorite: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val favoriteSelected = favorite && selected
    val interaction = if (singleChoice) {
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.toggleable(selected, role = Role.Checkbox) { onClick() }
    }
    Surface(
        modifier = modifier.heightIn(min = 48.dp).clip(FilterOptionShape).then(interaction),
        shape = FilterOptionShape,
        color = when {
            favoriteSelected -> FavoriteContainerColor
            selected -> colors.primaryContainer
            else -> colors.surfaceContainer
        },
        contentColor = when {
            favoriteSelected -> FavoriteContentColor
            selected -> colors.onPrimaryContainer
            else -> colors.onSurface
        },
        border = BorderStroke(1.dp, when {
            favoriteSelected -> FavoriteContainerColor
            selected -> colors.primary
            else -> colors.outlineVariant
        }),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ViewModeButton(
    current: String,
    onSelect: (String) -> Unit,
    backdrop: LibraryBackdrop?,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    Box(modifier = modifier) {
        FloatingPageAction(
            icon = when (current) {
                "list" -> Icons.AutoMirrored.Outlined.ViewList
                "cover" -> Icons.Outlined.ViewCarousel
                else -> Icons.Outlined.GridView
            },
            label = "展示格式",
            backdrop = backdrop,
            onClick = { haptics.tick(); open = true },
        )
    }
    MenuSheet(visible = open, onDismiss = { open = false }, title = "展示格式") {
        Column(Modifier.selectableGroup()) {
            listOf(
                Triple("cover", "CoverFlow", Icons.Outlined.ViewCarousel),
                Triple("list", "列表", Icons.AutoMirrored.Outlined.ViewList),
                Triple("grid", "平铺", Icons.Outlined.GridView),
            ).forEach { (mode, label, icon) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(mode == current, role = Role.RadioButton) {
                            haptics.select()
                            onSelect(mode)
                            open = false
                        }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(14.dp))
                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (mode == current) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListRow(entry: EntryEntity, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        modifier = Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = "更多操作",
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Card(
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .width(64.dp)
                    .aspectRatio(2f / 3f),
            ) {
                PosterImage(entry = entry)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        entry.year?.toString(),
                        progressText(entry),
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
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Icon(
                    imageVector = if (entry.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = if (entry.favorite) {
                        favoriteIconColor()
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = scoreText5(entry.score),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun EmptyLibrary(
    hasQuery: Boolean,
    hasFilter: Boolean = false,
    onOpenSettings: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = when {
                    hasQuery -> "没有匹配的条目"
                    hasFilter -> "没有符合筛选的条目"
                    else -> "资料库还是空的"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (!hasQuery && !hasFilter) {
                Text(
                    text = "先在 iPhone 上的 AniShelf 里导出 JSON，\n再回到这里导入。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = onOpenSettings) { Text("去设置里导入") }
            }
        }
    }
}
