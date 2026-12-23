package dev.davidhua.anishelf.ui

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.animate
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.material3.Surface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import dev.davidhua.anishelf.ui.theme.ImmersiveMode
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.EntryEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    vm: LibraryViewModel,
    onOpenEntry: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onScroll: (Boolean) -> Unit = {},
    onOpenPortraitEntry: (Long) -> Unit = onOpenEntry,
    onOpenStats: () -> Unit = {},
) {
    val entries by vm.visibleEntries.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val statusFilters by vm.statusFilters.collectAsStateWithLifecycle()
    val typeFilters by vm.typeFilters.collectAsStateWithLifecycle()
    val filtersExpanded by vm.filtersExpanded.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val viewMode by vm.viewMode.collectAsStateWithLifecycle()
    val coverFlowReflection by vm.coverFlowReflection.collectAsStateWithLifecycle()
    val reflectionFraction by vm.reflectionFraction.collectAsStateWithLifecycle()
    val focusOverviewLines by vm.focusOverviewLines.collectAsStateWithLifecycle()
    val focusShowRating by vm.focusShowRating.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val selectedCategory by vm.selectedCategory.collectAsStateWithLifecycle()
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val fullScreenCover = viewMode == "cover" && isLandscape
    val snackbar = remember { SnackbarHostState() }
    val haptics = rememberHaptics()
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    LaunchedEffect(gridState) {
        var last = 0
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { index ->
            if (index > last + 1) onScroll(false) else if (index < last) onScroll(true)
            last = index
        }
    }
    LaunchedEffect(listState) {
        var last = 0
        snapshotFlow { listState.firstVisibleItemIndex }.collect { index ->
            if (index > last + 1) onScroll(false) else if (index < last) onScroll(true)
            last = index
        }
    }

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    // 竖屏 CoverFlow：整屏强制深色，退出该模式后恢复系统主题
    val immersiveDark = viewMode == "cover"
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
    LaunchedEffect(immersiveDark) {
        dev.davidhua.anishelf.ui.theme.ImmersiveMode.forceDark = immersiveDark
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            dev.davidhua.anishelf.ui.theme.ImmersiveMode.forceDark = false
            ImmersiveMode.hideChrome = false
        }
    }

    // CoverFlow 沉浸模式：整屏（含状态栏区域）统一成与 CoverFlow 相同的近黑色
    val immersiveBackground = if (immersiveDark) Color(0xFF070707) else MaterialTheme.colorScheme.background
    Box(modifier = Modifier.fillMaxSize().background(immersiveBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (busy != null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (!fullScreenCover) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsTopHeight(WindowInsets.statusBars),
                )
                Spacer(modifier = Modifier.height(58.dp))
            }

            if (entries.isEmpty()) {
                EmptyLibrary(
                    hasQuery = query.isNotBlank(),
                    hasFilter = statusFilters.isNotEmpty() || typeFilters.isNotEmpty(),
                    onOpenSettings = onOpenSettings,
                    onOpenStats = onOpenStats,
                )
            } else if (viewMode == "list") {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 120.dp),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        ListRow(entry = entry, onClick = { onOpenEntry(entry.id) })
                    }
                }
            } else if (viewMode == "cover") {
                dev.davidhua.anishelf.ui.coverflow.CoverFlow(
                    entries = entries,
                    onOpenEntry = onOpenEntry,
                    initialPosition = vm.coverFlowPosition,
                    onPositionChange = { vm.coverFlowPosition = it },
                )
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        PosterCard(entry = entry, onClick = { onOpenEntry(entry.id) })
                    }
                }
            }
        }

        if (!fullScreenCover) {
            GlassHeader(
                total = stats.total,
                count = entries.size,
                transparent = immersiveDark,
                statusFilters = statusFilters,
                typeFilters = typeFilters,
                sort = sort,
                onStatus = vm::toggleStatusFilter,
                onType = vm::toggleTypeFilter,
                onClear = vm::clearFilters,
                onSort = vm::onSortChange,
                onOpenSettings = onOpenSettings,
                onOpenStats = onOpenStats,
            )
            if (!ImmersiveMode.hideChrome) ViewModeButton(
                current = viewMode,
                onSelect = vm::setViewMode,
                dark = immersiveDark,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = 10.dp),
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
    }
}

/** iOS 顶部那种“渐进式模糊”顶栏：内容从下面滚过，背景渐变为透明。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GlassHeader(
    total: Int,
    count: Int,
    transparent: Boolean = false,
    statusFilters: Set<LibraryFilter>,
    typeFilters: Set<String>,
    sort: LibrarySort,
    onStatus: (LibraryFilter) -> Unit,
    onType: (String) -> Unit,
    onClear: () -> Unit,
    onSort: (LibrarySort) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStats: () -> Unit = {},
) {
    val haptics = rememberHaptics()
    var filterOpen by remember { mutableStateOf(false) }
    var filterAnchor by remember { mutableStateOf<Rect?>(null) }
    val headerDensity = androidx.compose.ui.platform.LocalDensity.current
    val headerScreenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val headerStatusBarPx = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(headerDensity)
    val headerBottomPx = headerStatusBarPx + with(headerDensity) { 58.dp.toPx() }
    val active = statusFilters.size + typeFilters.size
    val background = MaterialTheme.colorScheme.background
    val titleColor = if (transparent) Color.White else MaterialTheme.colorScheme.onSurface
    val iconColor = if (transparent) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (transparent) {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                } else {
                    Brush.verticalGradient(
                        0f to background,
                        0.55f to background.copy(alpha = 0.92f),
                        0.85f to background.copy(alpha = 0.55f),
                        1f to Color.Transparent,
                    )
                },
            )
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "资料库",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                )
                Text(
                    text = "$count 部动画",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (transparent) Color.White.copy(alpha = 0.66f)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = {
                    haptics.tick()
                    filterOpen = true
                },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "筛选",
                    tint = when {
                        transparent -> Color.White
                        active > 0 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            SortMenu(sort = sort, onSort = onSort, tint = iconColor, dark = transparent)
            IconButton(onClick = onOpenStats) {
                Icon(Icons.Outlined.Insights, contentDescription = "概况", tint = iconColor)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "设置", tint = iconColor)
            }
        }
    }

    MenuSheet(visible = filterOpen, onDismiss = { filterOpen = false }, title = "筛选") {
        Text("观看状态", style = MaterialTheme.typography.bodyMedium)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryFilter.entries.forEach { item ->
                FilterChip(
                    selected = statusFilters.contains(item),
                    onClick = {
                        haptics.tick()
                        onStatus(item)
                    },
                    label = { Text(item.label) },
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text("类型", style = MaterialTheme.typography.bodyMedium)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("series" to "TV 动画", "movie" to "电影").forEach { (key, label) ->
                FilterChip(
                    selected = typeFilters.contains(key),
                    onClick = {
                        haptics.tick()
                        onType(key)
                    },
                    label = { Text(label) },
                )
            }
        }
        if (active > 0) {
            TextButton(onClick = onClear) { Text("清除筛选") }
        }
    }
}

@Composable
private fun ViewModeButton(
    current: String,
    onSelect: (String) -> Unit,
    dark: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    Box(modifier = modifier) {
        Surface(
            shape = CircleShape,
            color = if (dark) Color(0xFF1D1B19) else MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .size(56.dp)
                .clickable {
                    haptics.tick()
                    open = true
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when (current) {
                        "list" -> Icons.AutoMirrored.Outlined.ViewList
                        "cover" -> Icons.Outlined.ViewCarousel
                        else -> Icons.Outlined.GridView
                    },
                    contentDescription = "展示格式",
                    tint = if (dark) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    MenuSheet(visible = open, onDismiss = { open = false }, title = "展示格式") {
        listOf(
            Triple("cover", "CoverFlow", Icons.Outlined.ViewCarousel),
            Triple("list", "列表", Icons.AutoMirrored.Outlined.ViewList),
            Triple("grid", "平铺", Icons.Outlined.GridView),
        ).forEach { (mode, label, icon) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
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

@Composable
private fun SortMenu(
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    tint: Color = Color.Unspecified,
    dark: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    Box {
        IconButton(onClick = {
            haptics.tick()
            expanded = true
        }) {
            Icon(
                Icons.AutoMirrored.Outlined.Sort,
                contentDescription = "排序",
                tint = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint,
            )
        }
    }
    MenuSheet(visible = expanded, onDismiss = { expanded = false }, title = "排序") {
        LibrarySort.entries.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.select()
                        onSort(option)
                        expanded = false
                    }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                if (option == sort) {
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

@Composable
private fun PosterCard(entry: EntryEntity, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Card(
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            PosterImage(entry = entry)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = entry.title,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = progressText(entry),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun ListRow(entry: EntryEntity, onClick: () -> Unit) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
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
                    text = entry.title,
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
                        MaterialTheme.colorScheme.error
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
    onOpenStats: () -> Unit = {},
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
