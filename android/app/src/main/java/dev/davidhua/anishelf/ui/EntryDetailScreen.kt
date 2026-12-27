package dev.davidhua.anishelf.ui

import androidx.compose.ui.semantics.semantics
import dev.davidhua.anishelf.ui.theme.GroupedItemSpacing
import dev.davidhua.anishelf.ui.theme.ArtworkColorTheme
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.MetadataCodec
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    vm: DetailViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenEpisodes: (Int?) -> Unit,
    onOpenNotebook: () -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    onOpenNote: (Int, Int) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenCategory: (Long) -> Unit,
) {
    val record by vm.entryRecord.collectAsStateWithLifecycle()
    val entry = record?.value
    val notes by vm.notes.collectAsStateWithLifecycle()
    val credits by vm.credits.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val categoryIds by vm.categoryIds.collectAsStateWithLifecycle()
    val categoryRows by vm.categoryRows.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val posterAccent by vm.posterAccent.collectAsStateWithLifecycle()
    val showDetailLogo by vm.showDetailLogo.collectAsStateWithLifecycle()
    val allEntries by vm.allEntries.collectAsStateWithLifecycle()
    val snackbar = rememberDetailFeedback(vm)
    var showCategories by rememberSaveable { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var personSheet by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val reduceMotion by vm.reduceMotion.collectAsStateWithLifecycle()
    val detailScheme = entryDetailColors(posterAccent)

    val collapseDistance = with(LocalDensity.current) { 180.dp.toPx() }
    val scrollProgress by remember(listState, collapseDistance) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseDistance).coerceIn(0f, 1f)
        }
    }
    var actionPanel by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = actionPanel != null) { actionPanel = null }
    val context = LocalContext.current

    ArtworkColorTheme(colors = detailScheme) {
        DetailCompletionPrompt(vm)
        Scaffold(
            snackbarHost = { AppSnackbarHost(snackbar) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (entry == null) {
                    TopAppBar(
                        title = { Text("作品详情") },
                        navigationIcon = {
                            PageBackButton(onClick = onBack)
                        },
                    )
                }
            },
        ) { padding ->
            val item = entry
            if (item == null) {
                ContentState(
                    if (record == null) "正在加载作品详情" else "该作品已不在资料库中",
                    Modifier.fillMaxSize().padding(padding),
                    loading = record == null,
                    action = "返回",
                    onAction = if (record == null) null else onBack,
                )
            } else {
                Box(Modifier.fillMaxSize().padding(padding).navigationBarsPadding()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item("artwork") {
                            DetailHeroArtwork(
                                item = item,
                                reduceMotion = reduceMotion,
                                scrollOffset = { listState.firstVisibleItemScrollOffset },
                                scrollProgress = { scrollProgress },
                            )
                        }
                        item("identity") { DetailIdentity(item, showDetailLogo) }
                        item("actions") {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DetailQuickActions(
                                    isFavorite = item.favorite,
                                    activePanel = actionPanel,
                                    onSearchClick = { actionPanel = "search".takeUnless { it == actionPanel } },
                                    onShareClick = {
                                        actionPanel = null
                                        shareTitle(context, item)
                                    },
                                    onFavoriteToggle = vm::toggleFavorite,
                                    onMoreClick = { actionPanel = "more".takeUnless { it == actionPanel } },
                                )
                                actionPanel?.let { panel ->
                                    DetailActionPanel(
                                        panel = panel,
                                        item = item,
                                        refreshing = refreshing,
                                        onDismiss = { actionPanel = null },
                                        onOpenUrl = { url ->
                                            actionPanel = null
                                            onOpenUrl(url)
                                        },
                                        onRefresh = {
                                            actionPanel = null
                                            vm.refreshData()
                                        },
                                        onAddToCategory = {
                                            actionPanel = null
                                            showCategories = true
                                        },
                                        onRematch = {
                                            actionPanel = null
                                            vm.rematch()
                                        },
                                        onDelete = {
                                            actionPanel = null
                                            showDelete = true
                                        },
                                    )
                                }
                            }
                        }
                        item("record") {
                            DetailRecordMosaic(
                                item, vm, notes, credits, reduceMotion,
                                onNotebook = onOpenNotebook,
                                onOpenEpisode = onOpenEpisode,
                                onOpenNote = onOpenNote,
                                onEpisodes = onOpenEpisodes,
                                onPerson = { personSheet = it },
                            )
                        }
                        item("overview") { OverviewCard(item, reduceMotion) }
                        if (categoryRows.isNotEmpty()) {
                            item("categories") { CategorySection(rows = categoryRows, onOpenCategory = onOpenCategory) }
                        }
                        item("attribution") { AttributionFooter() }
                    }
                    DetailNavigationBar(item.title, scrollProgress, reduceMotion, onBack)
                }
            }
        }

        personSheet?.let { personName ->
            AppSheet(onDismiss = { personSheet = null }) {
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
            entry?.let { item ->
                DeleteEntryDialog(item.title, onDismiss = { showDelete = false }) {
                    vm.delete(onBack)
                }
            }
        }
    }
}

@Composable
internal fun WorkTitle(item: EntryEntity, showLogo: Boolean, modifier: Modifier) {
    val maxLogoHeight = maxOf(76.dp, with(LocalDensity.current) { 60.sp.toDp() })
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        val logo = item.logoPath
        if (!logo.isNullOrBlank() && showLogo) {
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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp, max = maxLogoHeight).padding(8.dp),
                    contentScale = ContentScale.Fit,
                    onSuccess = { state -> paleLogo = logoUsesLightInk(state.result.drawable) },
                    loading = { Text(item.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    error = { Text(item.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                )
            }
        } else Text(item.title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun DetailIdentity(item: EntryEntity, showLogo: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WorkTitle(item, showLogo, Modifier.weight(1f))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            val seasons = MetadataCodec.seasons(item).count { it.seasonNumber > 0 }
            val releaseDate = remember(item.releaseDate) {
                item.releaseDate?.trim()?.substringBefore('T')?.let { raw ->
                    runCatching { LocalDate.parse(raw) }.getOrNull()
                }
            }
            val date = releaseDate?.toString() ?: item.year?.toString()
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
        Column(verticalArrangement = Arrangement.spacedBy(GroupedItemSpacing)) {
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
private fun PersonWorksSheet(
    personName: String,
    entries: List<EntryEntity>,
    onOpenEntry: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 540.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
    ) {
        item("header") {
            SheetTitle(personName)
            Text(
                text = if (entries.isEmpty()) "资料库里没有其他参演作品" else "资料库里的其他作品（${entries.size}）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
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
            TextButton(enabled = state.selectedDateMillis != null, onClick = {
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
