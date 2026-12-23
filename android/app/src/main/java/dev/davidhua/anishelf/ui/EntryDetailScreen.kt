@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.davidhua.anishelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Button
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Label
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.ui.graphics.vector.ImageVector
import coil.compose.SubcomposeAsyncImage
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.davidhua.anishelf.data.CreditCharacter
import dev.davidhua.anishelf.data.CreditStaff
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.WatchStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    vm: DetailViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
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
    var showDelete by remember { mutableStateOf(false) }
    var showEpisodes by remember { mutableStateOf(false) }
    LaunchedEffect(reopenEpisodes) {
        if (reopenEpisodes) {
            showEpisodes = true
            onReopenConsumed()
        }
    }
    var personSheet by remember { mutableStateOf<String?>(null) }
    var showNotes by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.events.collect { snackbar.showSnackbar(it) } }

    val listState = rememberLazyListState()
    val heroPx = with(LocalDensity.current) { 232.dp.toPx() }
    val collapsed by remember(listState, heroPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                (listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset > heroPx)
        }
    }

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
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        val item = entry
        if (item == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { LoadingIndicator() }
        } else {
            Box(modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item { HeroHeader(item, showDetailLogo) }
                    item {
                        OverviewCard(
                            item = item,
                            onOpenEpisodes = { showEpisodes = true },
                        )
                    }
                    item { RecordCard(item, vm, onOpenNotes = { showNotes = true }) }
                    if (credits.characters.isNotEmpty() || credits.staff.isNotEmpty()) {
                        item {
                            CastCard(
                                characters = credits.characters,
                                staff = credits.staff,
                                onPersonClick = { personSheet = it },
                            )
                        }
                    }
                    if (categoryRows.isNotEmpty()) {
                        item {
                            CategorySection(rows = categoryRows, onOpenCategory = onOpenCategory)
                        }
                    }
                    item { AttributionFooter() }
                }

                DetailTopBar(
                    item = item,
                    collapsed = collapsed,
                    refreshing = refreshing,
                    onBack = onBack,
                    onOpenTmdb = {
                        tmdbPageUrl(item)?.let(onOpenUrl)
                    },
                    onFavorite = vm::toggleFavorite,
                    onRematch = vm::rematch,
                    onRefresh = vm::refreshData,
                    onOpenUrl = onOpenUrl,
                    onDelete = { showDelete = true },
                )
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

    if (showNotes && entry != null) {
        ModalBottomSheet(
            onDismissRequest = { showNotes = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            NotesSheet(
                initial = entry!!.notes,
                season = entry!!.seasonNumber ?: 1,
                episode = (entry!!.currentEpisode ?: 0) + 1,
                episodeNote = vm,
                onSave = { text ->
                    vm.saveNotes(text)
                    showNotes = false
                },
            )
        }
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

@Composable
private fun DetailTopBar(
    item: EntryEntity,
    collapsed: Boolean,
    refreshing: Boolean,
    onBack: () -> Unit,
    onOpenTmdb: () -> Unit,
    onFavorite: () -> Unit,
    onRematch: () -> Unit,
    onRefresh: () -> Unit,
    onDelete: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val contentColor = if (collapsed) MaterialTheme.colorScheme.onSurface else Color.White
    Surface(
        color = if (collapsed) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = if (collapsed) Modifier else Modifier
                    .padding(start = 4.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f)),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = contentColor)
            }
            if (collapsed) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
            IconButton(onClick = onFavorite, modifier = iconBg(collapsed)) {
                Icon(
                    imageVector = if (item.favorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (item.favorite) "取消收藏" else "收藏",
                    tint = if (!item.favorite) contentColor else if (collapsed) MaterialTheme.colorScheme.error else Color(0xFFFFB4AB),
                )
            }
            var openOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { openOpen = true }, modifier = iconBg(collapsed)) {
                    Icon(Icons.Outlined.OpenInNew, contentDescription = "打开", tint = contentColor)
                }
                DropdownMenu(expanded = openOpen, onDismissRequest = { openOpen = false }) {
                    val encoded = java.net.URLEncoder.encode(item.title, "UTF-8")
                    tmdbPageUrl(item)?.let { tmdbUrl ->
                        DropdownMenuItem(
                            text = { Text("TMDb 专页") },
                            leadingIcon = { Icon(Icons.Outlined.Movie, contentDescription = null) },
                            onClick = {
                                openOpen = false
                                onOpenUrl(tmdbUrl)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Vidhub") },
                        leadingIcon = { Icon(Icons.Outlined.PlayCircleOutline, contentDescription = null) },
                        onClick = {
                            openOpen = false
                            onOpenUrl("vidhub://search?keyword=$encoded")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Bilibili") },
                        leadingIcon = { Icon(Icons.Outlined.LiveTv, contentDescription = null) },
                        onClick = {
                            openOpen = false
                            onOpenUrl("bilibili://search?keyword=$encoded")
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("YouTube") },
                        leadingIcon = { Icon(Icons.Outlined.SmartDisplay, contentDescription = null) },
                        onClick = {
                            openOpen = false
                            onOpenUrl("https://www.youtube.com/results?search_query=$encoded")
                        },
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = iconBg(collapsed),
                ) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "更多", tint = contentColor)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("重新匹配 TMDb") },
                        leadingIcon = { Icon(Icons.Outlined.Movie, null) },
                        onClick = {
                            menuOpen = false
                            onRematch()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (refreshing) "正在刷新…" else "刷新资料") },
                        leadingIcon = { Icon(Icons.Outlined.Refresh, null) },
                        enabled = !refreshing,
                        onClick = {
                            menuOpen = false
                            onRefresh()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

private fun iconBg(collapsed: Boolean): Modifier =
    if (collapsed) Modifier else Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.52f))

@Composable
private fun HeroHeader(item: EntryEntity, showLogo: Boolean = true) {
    val genres = MetadataCodec.genres(item).filterNot { it == "动画" || it.equals("Anime", true) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(364.dp)
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        val hero = backdropUrl(item.backdropPath) ?: posterUrl(item.posterPath, 780)
        if (hero != null) {
            AsyncImage(
                model = hero,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            PlaceholderPoster(item.title, Modifier.fillMaxSize())
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        0.18f to Color.Transparent,
                        0.38f to Color.Transparent,
                        0.66f to Color.Black.copy(alpha = 0.64f),
                        1f to Color.Black.copy(alpha = 0.94f),
                    ),
                ),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 18.dp),
        ) {
            val logo = item.logoPath
            if (logo != null && showLogo) {
                SubcomposeAsyncImage(
                    model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                        .data("https://image.tmdb.org/t/p/w500$logo")
                        .transformations(TrimTransparentTransformation())
                        .build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(0.62f).height(56.dp),
                    loading = { TitleFallback(item.title) },
                    error = { TitleFallback(item.title) },
                )
            } else {
                TitleFallback(item.title)
            }
            item.tagline?.takeIf { it.isNotBlank() }?.let { tagline ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tagline,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.82f),
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            val basic = listOfNotNull(
                item.year?.toString(),
                when (item.animeType) {
                    "movie" -> "剧场版"
                    "season" -> "第 ${item.seasonNumber ?: 1} 季"
                    else -> "TV 动画"
                },
                seriesStatusLabel(item.seriesStatus),
            )
            val facts = listOfNotNull(
                item.voteAverage?.let { "TMDb ${"%.1f".format(it)}" },
                item.totalEpisodes?.takeUnless { item.animeType == "movie" }?.let { "$it 集" },
                item.runtimeMinutes?.let { "$it 分钟" },
            )
            Text(basic.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium,
                color = Color.White, textAlign = TextAlign.Center)
            if (facts.isNotEmpty()) {
                Text(facts.joinToString("  ·  "), style = MaterialTheme.typography.titleSmall,
                    color = Color.White, textAlign = TextAlign.Center)
            }
            if (genres.isNotEmpty()) {
                Text(genres.joinToString(" / "), style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = .88f), textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun OverviewCard(
    item: EntryEntity,
    onOpenEpisodes: () -> Unit,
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
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) hasOverflow = it.hasVisualOverflow },
            )
        }
        if (item.animeType != "movie") {
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onOpenEpisodes,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Outlined.LiveTv, null, Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("查看详细剧集", Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null)
            }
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
private fun CollapsibleSection(
    icon: ImageVector,
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起$title" else "展开$title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Spacer(modifier = Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun DetailCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    DetailPanel(Modifier.padding(horizontal = 12.dp), content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordCard(
    item: EntryEntity,
    vm: DetailViewModel,
    onOpenNotes: () -> Unit,
) {
    var interacted by remember(item.id) { mutableStateOf(false) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showFinishPicker by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()

    val allSeasons = androidx.compose.runtime.remember(item.id, item.seasonsJson, item.totalEpisodes) {
        val declared = MetadataCodec.seasons(item).filter { it.seasonNumber > 0 }
        if (declared.isNotEmpty()) {
            declared
        } else {
            listOf(
                dev.davidhua.anishelf.data.SeasonSummary(
                    seasonNumber = item.seasonNumber ?: 1,
                    name = "第 ${item.seasonNumber ?: 1} 季",
                    episodeCount = item.totalEpisodes ?: 0,
                ),
            )
        }
    }
    val multiSeason = allSeasons.size > 1
    val progressMap = MetadataCodec.seasonProgress(item)
    var selectedSeason by remember(item.id) {
        mutableStateOf(item.seasonNumber ?: allSeasons.first().seasonNumber)
    }
    val seasonInfo = allSeasons.firstOrNull { it.seasonNumber == selectedSeason } ?: allSeasons.first()
    val seasonTotal = seasonInfo.episodeCount.takeIf { it > 0 } ?: item.totalEpisodes
    val fallbackCurrent = if (selectedSeason == (item.seasonNumber ?: 1)) item.currentEpisode ?: 0 else 0
    val seasonCurrent = progressMap[selectedSeason] ?: fallbackCurrent
    var seasonMenuOpen by remember { mutableStateOf(false) }
    var trackingExpanded by rememberSaveable(item.id) { mutableStateOf(true) }

    DetailCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(Icons.Outlined.StarBorder, "我的记录")
            Spacer(modifier = Modifier.weight(1f))
            if (item.score != null) {
                TextButton(onClick = { vm.setScore(null) }) { Text("清除") }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            StarRating(score = item.score, onScore = {
                interacted = true
                vm.setScore(it)
            })
        }
        Text(
            text = if (item.score == null) {
                "还没有打分"
            } else {
                "★ ${(item.score / 2.0).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }} / 5"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        if (interacted) {
            Text(
                text = "点星星左半边给半星，右半边给整星",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        CollapsibleSection(
            icon = Icons.Outlined.Tune,
            title = "追踪",
            expanded = trackingExpanded,
            onToggle = { haptics.tick(); trackingExpanded = !trackingExpanded },
        ) {
        RowBlock {
            StatusSegmented(current = item.watchStatus, onSelect = vm::setStatus)
            // 观看时间跟着状态走：想看/在看/搁置只显示开始时间，看过再显示完成时间
            val startVisible = when (item.watchStatus) {
                WatchStatus.PLANNED.raw, WatchStatus.WATCHING.raw,
                WatchStatus.WATCHED.raw, WatchStatus.DROPPED.raw -> true
                else -> item.dateStarted != null
            }
            val finishVisible = item.watchStatus == WatchStatus.WATCHED.raw || item.dateFinished != null
            if (startVisible) {
                DateRow(
                    label = "开始观看",
                    value = item.dateStarted,
                    onPick = { showStartPicker = true },
                    onClear = { vm.setStartedDate(null) },
                )
            }
            if (finishVisible) {
                DateRow(
                    label = "完成观看",
                    value = item.dateFinished,
                    onPick = { showFinishPicker = true },
                    onClear = { vm.setFinishedDate(null) },
                )
            }
        if (item.animeType == "movie") {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "电影按状态记录",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (item.watchStatus != WatchStatus.WATCHED.raw) {
                    FilledTonalButton(onClick = {
                        haptics.select()
                        vm.setStatus(WatchStatus.WATCHED)
                    }) { Text("标记为已看") }
                }
            }
        } else {
            val total = seasonTotal
            val current = seasonCurrent
            if (multiSeason) {
                Box {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.heightIn(min = 48.dp).clickable {
                            haptics.tick()
                            seasonMenuOpen = true
                        },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "第 $selectedSeason 季",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = "切换季度",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    DropdownMenu(expanded = seasonMenuOpen, onDismissRequest = { seasonMenuOpen = false }) {
                        allSeasons.forEach { season ->
                            val done = progressMap[season.seasonNumber] ?: 0
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "第 ${season.seasonNumber} 季",
                                        fontWeight = if (season.seasonNumber == selectedSeason) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                trailingIcon = {
                                    Text(
                                        "$done / ${season.episodeCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                onClick = {
                                    seasonMenuOpen = false
                                    selectedSeason = season.seasonNumber
                                },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = {
                        if (multiSeason) vm.changeSeasonProgress(selectedSeason, -1)
                        else vm.changeProgress(-1)
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Outlined.Remove, contentDescription = "减一集", modifier = Modifier.size(18.dp))
                }
                Text(
                    text = if (total != null) "第 $current / $total 集" else "第 $current 集",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleSmall,
                )
                FilledTonalIconButton(
                    onClick = {
                        if (multiSeason) vm.changeSeasonProgress(selectedSeason, 1)
                        else vm.changeProgress(1)
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "加一集", modifier = Modifier.size(18.dp))
                }
            }
            if (total != null && total > 0) {
                EpisodeProgressSlider(
                    current = current,
                    total = total,
                    onProgressChange = { value ->
                        if (multiSeason) vm.setSeasonProgress(selectedSeason, value)
                        else vm.setProgress(value)
                    },
                )
                if (current < total) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            if (multiSeason) vm.setSeasonProgress(selectedSeason, total)
                            else vm.setProgress(total)
                        }) { Text("标记全部看完") }
                    }
                }
            }
        }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = onOpenNotes) {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("感想笔记")
            }
        }
        }
        // 开播提醒只对「连载中」的 TV 动画有意义；已完结/剧场版不显示
        val stillAiring = item.seriesStatus == "Returning Series" ||
            item.seriesStatus == "In Production"
        if (item.animeType != "movie" && stillAiring) {
            Spacer(modifier = Modifier.height(8.dp))
            RowBlock {
                ReminderRow(item = item, onToggle = vm::setAirReminder)
            }
        }
    }

    if (showStartPicker) {
        DatePickerModal(raw = item.dateStarted, onDismiss = { showStartPicker = false }, onPick = { vm.setStartedDate(it) })
    }
    if (showFinishPicker) {
        DatePickerModal(raw = item.dateFinished, onDismiss = { showFinishPicker = false }, onPick = { vm.setFinishedDate(it) })
    }
}

@Composable
private fun CategorySection(
    rows: List<DetailViewModel.CategoryRow>,
    onOpenCategory: (Long) -> Unit,
) {
    DetailCard {
        SectionTitle(Icons.Outlined.Label, "分类")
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
                            Text(row.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "还有 ${row.others.size} 部 · 共 ${row.total} 部",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        val posters = row.others.mapNotNull { it.posterPath }.take(3)
                        if (posters.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .width(104.dp)
                                    .height(52.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                posters.forEach { path ->
                                    AsyncImage(
                                        model = posterUrl(path, 200),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                }
                            }
                        }
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CastCard(
    characters: List<CreditCharacter>,
    staff: List<CreditStaff>,
    onPersonClick: (String) -> Unit,
) {
    var charactersOpen by remember { mutableStateOf(false) }
    var staffOpen by remember { mutableStateOf(false) }
    if (characters.isEmpty() && staff.isEmpty()) return

    DetailCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (characters.isNotEmpty()) {
                CollapsibleSection(
                    icon = Icons.Outlined.Groups,
                    title = "角色",
                    expanded = charactersOpen,
                    onToggle = { charactersOpen = !charactersOpen },
                ) {
                    RowBlock {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(characters) { character ->
                                PersonCard(
                                    name = character.name,
                                    subtitle = character.character.ifBlank { "配音" },
                                    profilePath = character.profilePath,
                                    onClick = { onPersonClick(character.name) },
                                )
                            }
                        }
                    }
                }
            }
            if (staff.isNotEmpty()) {
                CollapsibleSection(
                    icon = Icons.Outlined.Handyman,
                    title = "制作人员",
                    expanded = staffOpen,
                    onToggle = { staffOpen = !staffOpen },
                ) {
                    RowBlock {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(staff) { person ->
                                PersonCard(
                                    name = person.name,
                                    subtitle = person.job,
                                    profilePath = person.profilePath,
                                    onClick = { onPersonClick(person.name) },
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
                                    watched = (item.currentEpisode ?: 0) >= episode.number,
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
private fun TitleFallback(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun RowBlock(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), content = content)
}

@Composable
private fun ReminderRow(item: EntryEntity, onToggle: (Boolean) -> Unit) {
    SettingSwitchRow(
        title = "开播提醒",
        subtitle = item.nextAirDate?.let { date ->
            val episode = item.nextAirEpisode?.let { " · 第 $it 集" }.orEmpty()
            "下一集 $date$episode"
        } ?: "确定日期后，在播出当天提醒",
        checked = item.airReminder,
        onChange = onToggle,
    )
}

@Composable
private fun NotesSheet(
    initial: String,
    season: Int,
    episode: Int,
    episodeNote: DetailViewModel,
    onSave: (String) -> Unit,
) {
    var text by remember(initial) { mutableStateOf(initial) }
    var scope by remember { mutableStateOf(0) } // 0 = 整部，1 = 本集
    val episodeEntity by episodeNote
        .episodeNote(season, episode)
        .collectAsStateWithLifecycle(initialValue = null)
    var episodeText by remember(episodeEntity) { mutableStateOf(episodeEntity?.text.orEmpty()) }
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Text("感想笔记", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        ChoiceButtons(listOf(0 to "整部作品", 1 to "第 $season 季 · 第 $episode 集"), scope) { scope = it }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = if (scope == 0) text else episodeText,
            onValueChange = {
                if (scope == 0) text = it else episodeText = it
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            minLines = 5,
            shape = RoundedCornerShape(18.dp),
            placeholder = { Text("写点什么…") },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(onClick = {
                if (scope == 0) {
                    onSave(text)
                } else {
                    episodeNote.saveEpisodeNote(season, episode, episodeText)
                    onSave(text)
                }
            }) { Text("保存") }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun StatusSegmented(current: String, onSelect: (WatchStatus) -> Unit) {
    ChoiceButtons(WatchStatus.entries.map { it to it.label }, WatchStatus.from(current), onSelect)
}

@Composable
private fun DateRow(label: String, value: String?, onPick: () -> Unit, onClear: () -> Unit) {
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
private fun DatePickerModal(raw: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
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
private fun NotesCard(item: EntryEntity, vm: DetailViewModel) {
    var text by remember(item.id) { mutableStateOf(item.notes) }
    DetailCard {
        Text("感想 / 笔记", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            placeholder = { Text("写点什么…") },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(enabled = text != item.notes, onClick = { vm.saveNotes(text) }) { Text("保存笔记") }
        }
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
