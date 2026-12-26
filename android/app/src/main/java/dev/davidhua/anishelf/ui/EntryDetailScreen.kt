@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.davidhua.anishelf.ui

import androidx.compose.animation.animateContentSize
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Description
import androidx.compose.ui.graphics.vector.ImageVector
import coil.compose.SubcomposeAsyncImage
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.progressForSeason

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    vm: DetailViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    onOpenNotebook: (Int, Int) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenCategory: (Long) -> Unit,
    reopenEpisodes: Boolean = false,
    onReopenConsumed: () -> Unit = {},
) {
    val entry by vm.entry.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val credits by vm.credits.collectAsStateWithLifecycle()
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val loadingSeason by vm.loadingSeason.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val categoryIds by vm.categoryIds.collectAsStateWithLifecycle()
    val categoryRows by vm.categoryRows.collectAsStateWithLifecycle()
    val favoriteEpisodes by vm.favoriteEpisodes.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val posterAccent by vm.posterAccent.collectAsStateWithLifecycle()
    val showDetailLogo by vm.showDetailLogo.collectAsStateWithLifecycle()
    val allEntries by vm.allEntries.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showCategories by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showEpisodes by remember { mutableStateOf(false) }
    LaunchedEffect(reopenEpisodes) {
        if (reopenEpisodes) {
            showEpisodes = true
            onReopenConsumed()
        }
    }
    var personSheet by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    val listState = rememberLazyListState()
    val reduceMotion by vm.reduceMotion.collectAsStateWithLifecycle()
    val dark = androidx.compose.foundation.isSystemInDarkTheme() ||
        dev.davidhua.anishelf.ui.theme.ImmersiveMode.forceDark
    val detailScheme = if (posterAccent != null) {
        // 整套 Material You 配色都由剧照主色推导（背景、卡片、按钮一起变）
        dev.davidhua.anishelf.ui.theme.schemeForAccent(posterAccent!!, dark)
    } else {
        MaterialTheme.colorScheme
    }

    ExpressivePage(colors = detailScheme) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            val item = entry
            if (item != null) {
                DetailTopBar(
                    item = item, refreshing = refreshing, onBack = onBack,
                    onRematch = vm::rematch, onRefresh = vm::refreshData, onFavorite = vm::toggleFavorite,
                    onCategories = { showCategories = true }, onDelete = { showDelete = true },
                    onOpenUrl = onOpenUrl,
                )
            } else {
                androidx.compose.material3.TopAppBar(
                    title = { Text("作品详情") },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") } },
                )
            }
        },
    ) { padding ->
        val item = entry
        if (item == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("identity") { HeroHeader(item, showDetailLogo) }
                item("record") {
                    DetailRecordMosaic(
                        item, vm, notes.size, credits, reduceMotion,
                        onNotebook = { onOpenNotebook(1, 0) },
                        onEpisodes = { showEpisodes = true },
                        onPerson = { personSheet = it },
                    )
                }
                item("overview") { OverviewCard(item, reduceMotion) }
                if (categoryRows.isNotEmpty()) {
                    item("categories") { CategorySection(rows = categoryRows, onOpenCategory = onOpenCategory) }
                }
                item("attribution") { AttributionFooter() }
            }
        }
    }

    if (showEpisodes && entry != null) {
        ModalBottomSheet(
            onDismissRequest = { showEpisodes = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            EpisodesSheet(
                item = entry!!,
                episodes = episodes,
                notes = notes,
                favorites = favoriteEpisodes,
                loadingSeason = loadingSeason,
                onLoadSeason = vm::loadSeason,
                onOpenEpisode = { season, number ->
                    showEpisodes = false
                    onOpenEpisode(season, number)
                },
                onRefreshSeasons = vm::refreshSeasons,
            )
        }
    }

    personSheet?.let { personName ->
        ModalBottomSheet(
            onDismissRequest = { personSheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            PersonWorksSheet(
                personName = personName,
                entries = vm.entriesFeaturing(personName, allEntries),
                onOpenEntry = { id ->
                    personSheet = null
                    onOpenEntry(id)
                },
            )
        }
    }

    if (showCategories) {
        CategoryMembershipSheet(categories, categoryIds, { showCategories = false }, vm::updateCategories)
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("从资料库删除？") },
            text = { Text("只删除手机上的这一条记录，不会影响 iPhone 上的数据。") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    vm.delete(onBack)
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } },
        )
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailTopBar(
    item: EntryEntity,
    refreshing: Boolean,
    onBack: () -> Unit,
    onRematch: () -> Unit,
    onRefresh: () -> Unit,
    onFavorite: () -> Unit,
    onCategories: () -> Unit,
    onDelete: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    androidx.compose.material3.TopAppBar(
        title = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") } },
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(if (refreshing) "正在刷新…" else "刷新元数据") }, enabled = !refreshing,
                        onClick = { menuOpen = false; onRefresh() },
                    )
                    DropdownMenuItem(
                        text = { Text("添加到分类") },
                        onClick = { menuOpen = false; onCategories() },
                    )
                    DropdownMenuItem(text = { Text("重新匹配 TMDb") }, onClick = { menuOpen = false; onRematch() })
                    DropdownMenuItem(
                        text = { Text(if (item.favorite) "取消收藏" else "收藏") },
                        leadingIcon = { Icon(if (item.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, null) },
                        onClick = { menuOpen = false; onFavorite() },
                    )
                    val encoded = java.net.URLEncoder.encode(item.title, "UTF-8")
                    val links = listOfNotNull(
                        tmdbPageUrl(item)?.let { "TMDb 专页" to it },
                        "在 Bilibili 搜索" to "bilibili://search?keyword=$encoded",
                        "在 YouTube 搜索" to "https://www.youtube.com/results?search_query=$encoded",
                        "在 Vidhub 搜索" to "vidhub://search?keyword=$encoded",
                    )
                    HorizontalDivider()
                    links.forEach { (label, url) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { menuOpen = false; onOpenUrl(url) })
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("从资料库删除", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() },
                    )
                }
            }
        },
    )
}

@Composable
private fun HeroHeader(item: EntryEntity, showLogo: Boolean) {
    val still = backdropUrl(item.backdropPath) ?: posterUrl(item.posterPath, 500)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            val frame = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            if (still != null) {
                AsyncImage(model = still, contentDescription = "作品剧照", modifier = frame, contentScale = ContentScale.Crop)
            } else {
                Box(frame, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Movie, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val logo = item.logoPath
                if (logo != null && showLogo) {
                    var paleLogo by remember(logo) { mutableStateOf<Boolean?>(null) }
                    val plate = when (paleLogo) {
                        true -> Color(0xFF303035)
                        false -> Color(0xFFF1EDE8)
                        null -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    Surface(shape = RoundedCornerShape(18.dp), color = plate) {
                        SubcomposeAsyncImage(
                            model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                .data("https://image.tmdb.org/t/p/w500$logo").allowHardware(false).transformations(TrimTransparentTransformation()).build(),
                            contentDescription = item.title,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp, max = 76.dp).padding(8.dp),
                            contentScale = ContentScale.Fit,
                            onSuccess = { state -> paleLogo = logoUsesLightInk(state.result.drawable) },
                            loading = { Text(item.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) },
                            error = { Text(item.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface) },
                        )
                    }
                } else Text(item.title, style = MaterialTheme.typography.titleLarge)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val seasons = MetadataCodec.seasons(item).count { it.seasonNumber > 0 }
                val date = item.releaseDate?.takeIf(String::isNotBlank) ?: item.year?.toString()
                val production = MetadataCodec.productionCompanies(item).take(2).joinToString("、")
                val seasonLabel = when {
                    item.animeType == "movie" -> item.runtimeMinutes?.let { "$it 分钟" }
                    item.animeType == "season" -> item.seasonNumber?.let { "第 $it 季" }
                    seasons > 0 -> "共 $seasons 季"
                    else -> null
                }
                val tags = MetadataCodec.genres(item)
                    .filterNot { it.trim().lowercase() in setOf("动画", "動畫", "animation", "anime", "アニメーション") }
                val facts = listOfNotNull(
                    listOfNotNull(date, seriesStatusLabel(item.seriesStatus)).joinToString(" · ").ifBlank { null },
                    production.ifBlank { null },
                    listOfNotNull(seasonLabel, item.totalEpisodes?.takeIf { it > 0 && item.animeType != "movie" }?.let { "$it 集" })
                        .joinToString(" · ").ifBlank { null },
                    tags.joinToString(" · ").ifBlank { null },
                )
                if (facts.isEmpty()) Text("暂无资料", style = MaterialTheme.typography.bodySmall)
                facts.forEachIndexed { index, text ->
                    Text(text, style = MaterialTheme.typography.bodySmall,
                        color = if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun logoUsesLightInk(drawable: android.graphics.drawable.Drawable): Boolean {
    val bitmap = drawable.toBitmap(width = 32, height = 24, config = android.graphics.Bitmap.Config.ARGB_8888)
    var sum = 0
    var weight = 0
    for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
        val pixel = bitmap.getPixel(x, y)
        val alpha = android.graphics.Color.alpha(pixel)
        if (alpha < 96) continue
        val luminance = (54 * android.graphics.Color.red(pixel) + 183 * android.graphics.Color.green(pixel) +
            19 * android.graphics.Color.blue(pixel)) / 256
        sum += luminance * alpha
        weight += alpha
    }
    return weight == 0 || sum / weight > 144
}

@Composable
private fun OverviewCard(
    item: EntryEntity,
    reduceMotion: Boolean,
) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    var hasOverflow by remember(item.id, item.overview) { mutableStateOf(false) }
    DetailCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(Icons.Outlined.Description, "简介")
            Spacer(modifier = Modifier.weight(1f))
            if (hasOverflow || expanded) IconButton(
                onClick = { expanded = !expanded },
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "收起简介" else "展开简介",
                    tint = if (hasOverflow) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        val overview = item.overview?.trim()
        if (overview.isNullOrBlank()) {
            Text(
                text = "还没有简介。可以在右上角菜单里刷新资料。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = overview,
                modifier = if (reduceMotion) Modifier else Modifier.animateContentSize(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) hasOverflow = it.hasVisualOverflow },
            )
        }
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun DetailCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    DetailPanel(Modifier.padding(horizontal = 12.dp), content)
}

@Composable
private fun CategorySection(
    rows: List<DetailViewModel.CategoryRow>,
    onOpenCategory: (Long) -> Unit,
) {
    DetailCard {
        SectionTitle(Icons.AutoMirrored.Outlined.Label, "分类")
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            rows.forEachIndexed { index, row ->
                Surface(
                    onClick = { onOpenCategory(row.id) },
                    shape = groupedItemShape(index, rows.size),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${row.total} 部",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        CategoryPosterStrip(row.others.mapNotNull { it.posterPath })
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodesSheet(
    item: EntryEntity,
    episodes: List<EpisodeInfo>,
    notes: List<EpisodeNoteEntity>,
    favorites: Set<Pair<Int, Int>>,
    loadingSeason: Int?,
    onLoadSeason: (Int) -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    onRefreshSeasons: () -> Unit = {},
) {
    val haptics = rememberHaptics()
    val storedSeasons = MetadataCodec.seasons(item)
    // 兜底：即使还没拿到 TMDb 的季列表，也从已缓存的分集里推断出每一季
    val episodeSeasons = episodes
        .groupBy { it.seasonNumber }
        .map { (number, list) ->
            SeasonSummary(number, "第 $number 季", list.size)
        }
        .sortedBy { it.seasonNumber }
    val seasons = when {
        storedSeasons.isNotEmpty() -> storedSeasons
        episodeSeasons.isNotEmpty() -> episodeSeasons
        else -> listOf(
            SeasonSummary(
                seasonNumber = item.seasonNumber ?: 1,
                name = "第 ${item.seasonNumber ?: 1} 季",
                episodeCount = item.totalEpisodes ?: 0,
            ),
        )
    }
    var expanded by remember {
        mutableStateOf<Int?>(if (item.animeType == "season") item.seasonNumber ?: 1 else seasons.firstOrNull()?.seasonNumber)
    }

    val knownEpisodes = episodes.size
    val expectedEpisodes = item.totalEpisodes ?: 0
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text("剧集", style = MaterialTheme.typography.headlineSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "共 ${seasons.size} 季",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRefreshSeasons) { Text("刷新季列表") }
        }
        if (expectedEpisodes > knownEpisodes && knownEpisodes > 0) {
            Text(
                text = "已缓存 $knownEpisodes / $expectedEpisodes 集，展开季可加载其余剧集。" +
                    "季数有误时可重新匹配 TMDb。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            seasons.forEachIndexed { seasonIndex, season ->
                val open = expanded == season.seasonNumber
                item(key = "s${season.seasonNumber}") {
                    Surface(
                        shape = if (open) groupedItemShape(0, 2) else groupedItemShape(seasonIndex, seasons.size),
                        color = if (open) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tick()
                                expanded = if (open) null else season.seasonNumber
                                if (!open) onLoadSeason(season.seasonNumber)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(season.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${season.episodeCount} 集",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                        )
                    }
                    }
                }
                if (open) {
                    val seasonEpisodes = episodes.filter { it.seasonNumber == season.seasonNumber }.sortedBy { it.number }
                    when {
                        loadingSeason == season.seasonNumber && seasonEpisodes.isEmpty() -> item {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                LoadingIndicator(Modifier.size(36.dp))
                            }
                        }
                        seasonEpisodes.isEmpty() -> item {
                            Text(
                                text = "这一季还没有分集数据，右上角菜单里刷新试试。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                        else -> itemsIndexed(
                            seasonEpisodes,
                            key = { _, episode -> "e${episode.seasonNumber}-${episode.number}" },
                        ) { episodeIndex, episode ->
                            Surface(
                                shape = groupedItemShape(episodeIndex + 1, seasonEpisodes.size + 1),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                            ) {
                                EpisodeRow(
                                    episode = episode,
                                    watched = item.progressForSeason(episode.seasonNumber) >= episode.number,
                                    favorite = (episode.seasonNumber to episode.number) in favorites,
                                    onClick = { onOpenEpisode(episode.seasonNumber, episode.number) },
                                )
                            }
                        }
                    }
                }
            }
            if (notes.isNotEmpty()) {
                item(key = "notes") {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    Text(
                        "分集笔记（${notes.size}）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    notes.forEach { note -> EpisodeNoteRow(note) }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PersonWorksSheet(
    personName: String,
    entries: List<EntryEntity>,
    onOpenEntry: (Long) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(personName, style = MaterialTheme.typography.titleMedium)
        Text(
            text = if (entries.isEmpty()) "资料库里没有其他参演作品" else "资料库里的其他作品（${entries.size}）",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(modifier = Modifier.heightIn(max = 480.dp)) {
            items(entries, key = { it.id }) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenEntry(entry.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Card(shape = RoundedCornerShape(6.dp), modifier = Modifier.width(44.dp).aspectRatio(2f / 3f)) {
                        PosterImage(entry = entry)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(entry.year?.toString(), progressText(entry)).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
internal fun DateRow(label: String, value: String?, onPick: () -> Unit, onClear: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onPick) { Text(dateLabel(value)) }
        if (!value.isNullOrBlank()) {
            IconButton(onClick = onClear) {
                Icon(Icons.Outlined.Close, contentDescription = "清除日期", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatePickerModal(raw: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val initial = remember(raw) {
        parseDate(raw)?.atStartOfDay(java.time.ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
            ?: System.currentTimeMillis()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initial)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis
                if (millis != null) {
                    val date = java.time.Instant.ofEpochMilli(millis)
                        .atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                    onPick(date)
                }
                onDismiss()
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    ) { DatePicker(state = state) }
}

@Composable
private fun EpisodeRow(
    episode: EpisodeInfo,
    watched: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (episode.stillPath != null) {
            AsyncImage(
                model = "https://image.tmdb.org/t/p/w300${episode.stillPath}",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 88.dp, height = 50.dp).clip(RoundedCornerShape(8.dp)),
            )
        } else {
            Box(
                modifier = Modifier.size(width = 88.dp, height = 50.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${episode.number}. ${episode.title}",
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(episode.airDate, episode.runtime?.let { "$it 分钟" }).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (favorite) {
            Icon(
                Icons.Outlined.Bookmark,
                contentDescription = "已收藏",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (watched) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = "已看", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun EpisodeNoteRow(note: EpisodeNoteEntity) {
    val label = if (note.seasonNumber == 0) "SP E${note.episodeNumber}" else "S${note.seasonNumber} E${note.episodeNumber}"
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(note.text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AttributionFooter() {
    Text(
        text = "元数据来自 TMDb。这条记录只保存在本机。",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
    )
}

private fun seriesStatusLabel(status: String?): String? = when (status) {
    null -> null
    "Ended" -> "已完结"
    "Returning Series" -> "连载中"
    "Canceled" -> "已取消"
    "In Production" -> "制作中"
    "Post Production" -> "后期制作"
    "Planned" -> "计划中"
    "Rumored" -> "传闻中"
    "Released" -> "已上映"
    else -> status
}
