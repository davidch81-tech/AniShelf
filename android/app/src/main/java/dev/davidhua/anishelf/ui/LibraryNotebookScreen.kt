package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.LocalDisplayClock
import android.app.Application
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.toArgb
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.outlined.Check
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Switch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import coil.compose.AsyncImage
import coil.request.ImageRequest
import android.widget.Toast
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.LibraryNote
import dev.davidhua.anishelf.data.NotebookLogo
import dev.davidhua.anishelf.data.NotebookImageOptions
import dev.davidhua.anishelf.data.NotebookImageTone
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.notebookImagePattern
import dev.davidhua.anishelf.ui.theme.ArtworkColorTheme
import dev.davidhua.anishelf.ui.theme.LocalAppDarkColors
import dev.davidhua.anishelf.ui.theme.LocalAppLightColors
import dev.davidhua.anishelf.ui.theme.LocalThemeDarkFraction
import dev.davidhua.anishelf.ui.theme.schemeForAccent
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn

internal data class JournalNote(val note: LibraryNote, val episode: EpisodeInfo?, val watchDate: String? = null) {
    val excerpt = noteExcerpt(note.text)
    val page = NotePage(note.seasonNumber, note.episodeNumber)
    val date = note.editedAt?.takeIf { it > 0 }?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }

    fun matches(query: String): Boolean = query.isBlank() ||
        listOfNotNull(note.displayTitle, episode?.title, page.label, excerpt).any { it.contains(query, ignoreCase = true) }
}

internal fun journalOrder(recentFirst: Boolean): Comparator<JournalNote> {
    val titleOrder = compareBy<JournalNote>({ it.note.displayTitle }, { it.note.entryId },
        { it.page.season }, { it.page.episode })
    return if (recentFirst) compareByDescending<JournalNote> { it.note.editedAt ?: 0L }.then(titleOrder)
        else titleOrder
}

class LibraryNotebookViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as AniShelfApp).container.repository
    internal suspend fun deleteNote(note: LibraryNote) {
        if (note.episodeNumber == 0) repo.saveNotes(note.entryId, "")
        else repo.saveEpisodeNote(note.entryId, note.seasonNumber, note.episodeNumber, "")
    }

    internal val notes = combine(repo.observeLibraryNotes(), repo.observeNotebookMetadata()) { notes, metadata ->
        val episodes = metadata.associate { work ->
            work.id to MetadataCodec.decodeEpisodes(work.episodesJson).associateBy { NotePage(it.seasonNumber, it.number) }
        }
        notes.filter { it.text.isNotBlank() }.map { note ->
            JournalNote(note, episodes[note.entryId]?.get(NotePage(note.seasonNumber, note.episodeNumber)))
        }.sortedWith(journalOrder(true))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

internal data class EntryNotebookState(val entry: EntryEntity?, val notes: List<JournalNote>)

class LibraryNotebookEntryViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val entryId = state.get<Long>("entryId") ?: 0L
    private val container = (app as AniShelfApp).container
    private val repo = container.repository
    internal val showLogo = container.showDetailLogo
    internal val reduceMotion = container.reduceAnimations

    internal suspend fun loadNoteSeasons(seasons: Map<Int, List<Int>>) {
        for ((season, numbers) in seasons) {
            repo.loadSeasonEpisodes(entryId, season, numbers.toSet())
        }
    }

    internal val uiState = combine(repo.observeEntry(entryId), repo.observeNotes(entryId), repo.observeWatch(entryId), container.clock) { entry, episodeNotes, watchRows, clock ->
        if (entry == null) return@combine EntryNotebookState(null, emptyList())
        val episodes = MetadataCodec.episodes(entry).associateBy { NotePage(it.seasonNumber, it.number) }
        val watched = watchRows.filter { it.watched && it.updatedAt > 0 }
            .associateBy { NotePage(it.season, it.number) }
        val workWatch = listOfNotNull(entry.dateStarted, entry.dateFinished).filter(String::isNotBlank)
            .distinct().joinToString(" 至 ").ifBlank { null }
        val notes = buildList {
            if (entry.notes.isNotBlank()) {
                add(JournalNote(LibraryNote(entry.id, entry.displayTitle, 0, 0, entry.notes, entry.posterPath,
                    entry.notesEditedAt, entry.backdropPath), null, workWatch))
            }
            episodeNotes.filter { it.episodeNumber > 0 && it.text.isNotBlank() }.forEach { note ->
                val page = NotePage(note.seasonNumber, note.episodeNumber)
                add(JournalNote(LibraryNote(entryId, entry.displayTitle, page.season, page.episode, note.text,
                    entry.posterPath, note.updatedAt, entry.backdropPath), episodes[page],
                    watched[page]?.let { "标记已看 ${notebookExportDate(it.updatedAt, clock.full)}" }))
            }
        }
        EntryNotebookState(entry, notes)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryNotebookScreen(
    vm: LibraryNotebookViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenNote: (Long, Int, Int) -> Unit,
) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val currentNotes = notes
    var grouped by rememberSaveable { mutableStateOf(true) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sorting by remember { mutableStateOf(false) }
    var recentFirst by rememberSaveable { mutableStateOf(true) }
    val matches = remember(currentNotes, query) { currentNotes.orEmpty().filter { it.matches(query.trim()) } }
    val groups = remember(matches, recentFirst) {
        matches.groupBy { it.note.entryId }.values.map { it.first() to it.size }
            .sortedWith(compareBy(journalOrder(recentFirst)) { it.first })
    }
    val flat = remember(matches, recentFirst) { if (recentFirst) matches else matches.sortedWith(journalOrder(false)) }
    val groupedScroll = rememberLazyListState()
    val flatScroll = rememberLazyListState()
    var previousQuery by rememberSaveable { mutableStateOf(query) }
    var previousOrder by rememberSaveable { mutableStateOf(recentFirst) }
    LaunchedEffect(query, recentFirst) {
        if (query != previousQuery || recentFirst != previousOrder) {
            groupedScroll.requestScrollToItem(0)
            flatScroll.requestScrollToItem(0)
            previousQuery = query
            previousOrder = recentFirst
        }
    }
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("笔记本", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    PageBackButton(onClick = onBack)
                },
                actions = {
                    IconButton(onClick = { searching = !searching; query = "" }) {
                        if (searching) Icon(Icons.Outlined.Close, "退出搜索") else Icon(Icons.Outlined.Search, "搜索笔记")
                    }
                    Box {
                        IconButton(onClick = { sorting = true }) { Icon(Icons.Outlined.SortByAlpha, "排序") }
                        AppMenu(expanded = sorting, onDismissRequest = { sorting = false }) {
                            ChoiceMenuItem("最近编辑", recentFirst) { recentFirst = true; sorting = false }
                            ChoiceMenuItem("作品名称", !recentFirst) { recentFirst = false; sorting = false }
                        }
                    }
                },
                scrollBehavior = behavior,
            )
        },
    ) { padding ->
        if (currentNotes.isNullOrEmpty()) {
            NotebookEmptyState(
                loading = currentNotes == null,
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        } else {
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (searching) {
                    LibrarySearchField(query, { query = it }, "搜索作品、分集标题或笔记", Modifier.padding(16.dp))
                }
                LazyColumn(
                    state = if (grouped) groupedScroll else flatScroll,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (!searching) {
                        item("stats") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val stats = listOf(currentNotes.size to "条笔记", groups.size to "部作品",
                                    currentNotes.count { it.page.episode > 0 } to "条分集记录")
                                stats.forEach { (count, label) ->
                                    Surface(Modifier.weight(1f), shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text(count.toString(), style = MaterialTheme.typography.headlineMedium,
                                                color = MaterialTheme.colorScheme.primary)
                                            Text(label, style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item("mode") {
                        ChoiceButtons(listOf(true to "按剧分类", false to "逐条查看"), grouped, { grouped = it })
                    }
                    if (matches.isEmpty()) {
                        item { Text("没有找到相关笔记", style = MaterialTheme.typography.bodyMedium) }
                    } else if (grouped) {
                        val latest = matches.first()
                        if (!searching && latest.date != null) {
                            item("recent") {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("最近编辑", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                    TextButton(onClick = {
                                        flatScroll.requestScrollToItem(0)
                                        grouped = false
                                        recentFirst = true
                                    }) { Text("查看全部") }
                                }
                                EpisodeNoteCard(
                                    item = latest,
                                    compact = true,
                                    onClick = { onOpenNote(latest.note.entryId, latest.page.season, latest.page.episode) },
                                )
                            }
                        }
                        item("works") { Text("作品笔记", style = MaterialTheme.typography.titleMedium) }
                        items(groups, key = { "entry/${it.first.note.entryId}" }) { (first, count) ->
                            NotebookEntrySummaryRow(first.note.displayTitle, first.note.posterPath, count,
                                first.note.text, onClick = { onOpenEntry(first.note.entryId) })
                        }
                    } else {
                        items(flat, key = { it.note.listKey() }) { note ->
                            FlatLibraryNoteRow(note, onOpenNote) { vm.deleteNote(note.note) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun JournalPage(
    source: kotlinx.coroutines.flow.StateFlow<LocalRecord<EntryEntity>?>,
    accent: kotlinx.coroutines.flow.StateFlow<Color?>?,
    content: @Composable (LocalRecord<EntryEntity>?) -> Unit,
) {
    val record by source.collectAsStateWithLifecycle()
    JournalTheme(record?.value, accent) { content(record) }
}

private val LocalJournalWorkId = staticCompositionLocalOf<Long?> { null }
private val LocalJournalAccent = staticCompositionLocalOf<Color?> { null }

@Composable
private fun JournalTheme(
    entry: EntryEntity?,
    source: kotlinx.coroutines.flow.StateFlow<Color?>?,
    content: @Composable () -> Unit,
) {
    val accent = if (source != null) {
        val shared by source.collectAsStateWithLifecycle()
        shared
    } else {
        val app = LocalContext.current.applicationContext as AniShelfApp
        val url = if (entry != null && app.container.prefs.detailColorMode == "poster") {
            backdropUrl(entry.backdropPath) ?: posterUrl(entry.posterPath, 500)
        } else null
        androidx.compose.runtime.key(url) {
            val derived by produceState<Color?>(null) {
                value = url?.let { loadArtworkAccent(app, it) }
            }
            derived
        }
    }
    ArtworkColorTheme(colors = entryDetailColors(accent)) {
        CompositionLocalProvider(LocalJournalWorkId provides entry?.id, LocalJournalAccent provides accent, content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryNotebookEntryScreen(
    vm: LibraryNotebookEntryViewModel,
    onBack: () -> Unit,
    onOpenNote: (Int, Int) -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    onWriteNote: (Int, Int) -> Unit,
    posterAccent: kotlinx.coroutines.flow.StateFlow<Color?>? = null,
    initialEntry: EntryEntity? = null,
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val current = state
    val artworkEntry = if (current == null) initialEntry else current.entry
    val seasonNotes = remember(current?.notes) {
        current?.notes.orEmpty().filter { it.page.episode > 0 }
            .groupBy({ it.page.season }, { it.page.episode })
    }
    LaunchedEffect(current?.entry?.tmdbId, seasonNotes) {
        if (current?.entry?.tmdbId != null) vm.loadNoteSeasons(seasonNotes)
    }
    val showLogo by vm.showLogo.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val reduced by vm.reduceMotion.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val collapseDistance = with(LocalDensity.current) { 180.dp.toPx() }
    val progress by remember(listState, collapseDistance) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapseDistance).coerceIn(0f, 1f)
        }
    }

    JournalTheme(artworkEntry, posterAccent) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                if (artworkEntry == null) TopAppBar(
                    title = { Text("作品笔记本") },
                    navigationIcon = { PageBackButton(onClick = onBack) },
                )
            },
        ) { padding ->
            when {
                current == null && artworkEntry == null -> {
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        ContentLoading("正在加载笔记")
                    }
                }
                artworkEntry == null -> {
                    ContentState("该作品已不在资料库中", Modifier.fillMaxSize().padding(padding), action = "返回", onAction = onBack)
                }
                else -> {
                    val entry = artworkEntry
                    val entryNotes = current?.notes.orEmpty()
                    val visible = entryNotes.filter {
                        when (filter) {
                            1 -> it.page.episode == 0
                            2 -> it.page.episode > 0
                            else -> true
                        }
                    }
                    fun writeNote() {
                        val firstEpisode = if (filter == 2 && entry.animeType != "movie") {
                            val season = entry.seasonNumber?.takeIf { it > 0 } ?: 1
                            val noted = entryNotes.filter { it.page.season == season }.map { it.page.episode }.toSet()
                            val cached = MetadataCodec.episodes(entry).filter { it.seasonNumber == season }.map { it.number }
                            val number = cached.sorted().firstOrNull { it > 0 && it !in noted } ?: 1
                            NotePage(season, number)
                        } else NotePage()
                        val season = if (firstEpisode.episode == 0) 0 else firstEpisode.season
                        onWriteNote(season, firstEpisode.episode)
                    }
                    Box(Modifier.fillMaxSize().padding(padding).navigationBarsPadding()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            item("artwork") {
                                DetailHeroArtwork(entry, reduced,
                                    scrollProgress = { progress },
                                    scrollOffset = { listState.firstVisibleItemScrollOffset },
                                )
                            }
                            if (current == null) item("loading") { ContentLoading("正在加载笔记") }
                            else {
                                item("header") { NotebookEntryHeaderCard(entry, entryNotes.size, showLogo) }
                                if (entry.animeType != "movie") {
                                    item("filter") {
                                        Box(Modifier.padding(horizontal = 16.dp)) { ChoiceButtons(listOf(0 to "全部笔记", 1 to "总评", 2 to "分集记录"),
                                            filter, onSelect = { filter = it }) }
                                    }
                                }
                                if (visible.isEmpty()) {
                                    item("empty") {
                                        NotebookEmptyState(false, subtitle = "写下想记住的台词、细节或感想",
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
                                    }
                                }
                                visible.groupBy { if (it.page.episode == 0) null else it.page.season }.forEach { (season, group) ->
                                    item("season/$season") {
                                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                            val name = when (season) {
                                                null -> "总评"
                                                0 -> "特别篇"
                                                else -> "第 $season 季"
                                            }
                                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                            if (season != null) {
                                                Text("${group.size} 条笔记", style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    items(group, key = { it.note.listKey() }) { item ->
                                        Box(Modifier.padding(horizontal = 16.dp)) { EpisodeNoteCard(item,
                                            onClick = { onOpenNote(item.page.season, item.page.episode) },
                                            onDetail = { onOpenEpisode(item.page.season, item.page.episode) }) }
                                    }
                                }
                            }
                        }
                        DetailNavigationBar("作品笔记本", progress, reduced, onBack)
                        if (current != null) {
                            ExtendedFloatingActionButton(
                                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                                onClick = ::writeNote,
                                icon = { Icon(Icons.Outlined.Edit, null) },
                                text = { Text("写笔记") },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LibraryNote.listKey() = "note/$entryId/$seasonNumber/$episodeNumber"

@Composable
private fun NotebookEmptyState(
    loading: Boolean,
    modifier: Modifier = Modifier,
    title: String = "还没有笔记",
    subtitle: String = "在动画详情的笔记本里写下第一条",
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (loading) {
            ContentLoading("正在加载笔记")
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 32.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Icon(Icons.Outlined.AutoStories, null, Modifier.padding(20.dp))
                }
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)

            }
        }
    }
}

@Composable
private fun NotebookEntrySummaryRow(
    title: String,
    posterPath: String?,
    count: Int,
    noteText: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.surfaceContainerHigh,
                modifier = Modifier
                    .width(54.dp)
                    .aspectRatio(2f / 3f),
            ) {
                PosterImage(title = title, posterPath = posterPath)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "共 $count 条笔记",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                )
                NotebookCardExcerpt(noteText, MaterialTheme.typography.bodyMedium, maxLines = 2)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "查看笔记",
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NotebookEntryHeaderCard(entry: EntryEntity, count: Int, showLogo: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        WorkTitle(entry, showLogo, Modifier.weight(1f))
        Text("共 $count 条笔记", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun NotebookCardExcerpt(text: String, style: androidx.compose.ui.text.TextStyle, maxLines: Int) {
    val colors = MaterialTheme.colorScheme
    val formatted = remember(text, colors.primary, colors.secondaryContainer) {
        val source = notebookImagePattern.replace(text, "［插图］").trim()
        formatNotebookText(source, colors.primary, colors.secondaryContainer).text
    }
    if (formatted.isNotBlank()) {
        Text(formatted, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun EpisodeNoteCard(
    item: JournalNote,
    onClick: () -> Unit,
    onDetail: (() -> Unit)? = null,
    compact: Boolean = false,
    onEdit: (() -> Unit)? = null,
    fullContent: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val still = item.episode?.stillPath
    val path = backdropUrl(still ?: item.note.backdropPath)
    val label = when {
        compact -> item.page.label
        item.page.episode == 0 -> "总评"
        else -> "第 ${item.page.episode} 集"
    }
    val episodeTitle = notebookEpisodeTitle(item)
    val title = if (compact) notebookEpisodeSubtitle(item) else episodeTitle

    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth()) {
            if (!compact && still != null && path != null) {
                Artwork(path, Modifier.fillMaxWidth().aspectRatio(16f / 9f), description = "本集剧照")
            }
            Row(
                Modifier.fillMaxWidth().padding(if (compact) 12.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (compact && path != null) {
                    Surface(
                        modifier = Modifier.width(92.dp).aspectRatio(16f / 9f),
                        shape = RoundedCornerShape(10.dp),
                    ) { Artwork(path, Modifier.fillMaxSize()) }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (compact) item.note.displayTitle else label, Modifier.weight(1f), color = colors.primary,
                            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        item.date?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                        if (!compact) NotebookShareAction(item)
                    }
                    title?.let {
                        Text(it, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (fullContent != null) fullContent()
                    else NotebookCardExcerpt(item.note.text,
                        if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                        maxLines = if (compact) 2 else 5)
                    if (!compact) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (item.page.episode > 0 && onDetail != null) {
                                TextButton(onClick = onDetail) { Text("查看分集详情") }
                            }
                            if (onEdit != null) TextButton(onClick = onEdit) { Text("编辑笔记") }
                            else TextButton(onClick = onClick) { Text("查看完整笔记") }
                        }
                    }
                }
            }
        }
    }
}

private fun notebookExportDate(millis: Long, notebookDateFormat: DateTimeFormatter): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(notebookDateFormat)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotebookShareAction(
    item: JournalNote,
    showIcon: Boolean = true,
    menuRequested: Boolean = false,
    onMenuClosed: () -> Unit = {},
    onDelete: (suspend () -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var optionsExpanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    fun closeMenu() { expanded = false; onMenuClosed() }
    var previewOpen by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(NotebookImageOptions()) }
    val prefs = (context.applicationContext as AniShelfApp).container.prefs
    fun updateOptions(value: NotebookImageOptions) {
        options = value
        prefs.notebookImageOptions = value
    }
    var result by remember { mutableStateOf<Triple<NotebookImageOptions, NotebookImagePalette, NotebookShareImage>?>(null) }
    var renderError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    fun save(image: NotebookShareImage) {
        saving = true
        scope.launch {
            try {
                saveShareImageToGallery(context, image.file)
                Toast.makeText(context, "已保存到相册", Toast.LENGTH_SHORT).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(context, "无法保存到相册", Toast.LENGTH_SHORT).show()
            } finally {
                saving = false
            }
        }
    }
    val title = item.note.displayTitle
    val subtitle = notebookEpisodeSubtitle(item)
    val episodeTitle = notebookEpisodeTitle(item)
    val note = item.note.text

    val repository = (context.applicationContext as AniShelfApp).container.repository
    val work by produceState<EntryEntity?>(null, previewOpen, item.note.entryId) {
        if (previewOpen) value = repository.entry(item.note.entryId)
    }
    val clock = LocalDisplayClock.current
    val watchDate by produceState(item.watchDate, clock, previewOpen, item.note.entryId, item.page, item.watchDate) {
        value = item.watchDate
        if (previewOpen && value == null) {
            if (item.page.episode == 0) {
                val entry = repository.entry(item.note.entryId)
                value = listOfNotNull(entry?.dateStarted, entry?.dateFinished)
                    .filter(String::isNotBlank).distinct().joinToString(" 至 ").ifBlank { null }
            } else {
                value = repository.observeWatch(item.note.entryId).first().firstOrNull {
                    it.season == item.page.season && it.number == item.page.episode && it.watched && it.updatedAt > 0
                }?.let { "标记已看 ${notebookExportDate(it.updatedAt, clock.full)}" }
            }
        }
    }
    val app = context.applicationContext as AniShelfApp
    val locale = LocalConfiguration.current.locales[0].toLanguageTag()
    val logoWork = work?.takeIf { previewOpen && options.showsLogo && it.tmdbId != null }
    val logoLookup = androidx.compose.runtime.key(logoWork?.id, logoWork?.tmdbId, locale) {
        val lookup by produceState<LocalRecord<NotebookLogo>?>(null) {
            val id = logoWork?.tmdbId ?: return@produceState
            value = LocalRecord(try {
                app.container.tmdb.notebookLogo(
                    if (logoWork.animeType == "movie") "movie" else logoWork.mediaType, id, locale,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            })
        }
        lookup
    }
    val logoPending = logoWork != null && logoLookup == null
    val logo = logoLookup?.value
    val exportPoster = if (options.showsPoster) posterUrl(item.note.posterPath ?: work?.posterPath) else null
    val exportLogo = if (options.showsLogo) posterUrl(logo?.path ?: work?.logoPath, 500) else null
    val exportTitle = if (options.showsLogo) logo?.translatedTitle ?: title else title
    val hideTitleWithLogo = options.showsLogo && logo?.matchesUserLanguage == true
    val edited = item.note.editedAt?.takeIf { it > 0 }?.let { notebookExportDate(it, clock.full) }
    // Work and full-note pages already inherit the detail palette. The library list needs to resolve it.
    val accentUrl = if (previewOpen && options.expressive && LocalJournalWorkId.current != item.note.entryId &&
        app.container.prefs.detailColorMode == "poster") {
        backdropUrl(item.note.backdropPath ?: work?.backdropPath) ?: posterUrl(item.note.posterPath ?: work?.posterPath, 500)
    } else null
    val exportAccent by produceState<Color?>(null, accentUrl) {
        value = accentUrl?.let { loadArtworkAccent(app, it) }
    }
    val colors = MaterialTheme.colorScheme
    val dark = when (options.tone) {
        NotebookImageTone.App -> LocalThemeDarkFraction.current >= 0.5f
        NotebookImageTone.Light -> false
        NotebookImageTone.Dark -> true
    }
    val previewColors = if (options.tone == NotebookImageTone.App) {
        entryDetailColors(exportAccent.takeIf { accentUrl != null }) ?: colors
    } else {
        val artworkColor = if (app.container.prefs.detailColorMode == "poster") {
            if (LocalJournalWorkId.current == item.note.entryId) LocalJournalAccent.current
            else exportAccent.takeIf { accentUrl != null }
        } else null
        val appColors = if (dark) LocalAppDarkColors.current else LocalAppLightColors.current
        remember(artworkColor, dark, appColors) { artworkColor?.let { schemeForAccent(it, dark) } ?: appColors }
    }
    val palette = if (options.expressive) {
        NotebookImagePalette(previewColors.surface.toArgb(), previewColors.primaryContainer.toArgb(),
            previewColors.onPrimaryContainer.toArgb(), previewColors.onSurface.toArgb(), previewColors.onSurfaceVariant.toArgb())
    } else simpleNotebookPalette(dark)
    val preview = result?.takeIf { !logoPending && it.first == options && it.second == palette }?.third
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) preview?.let(::save)
        else Toast.makeText(context, "未授予相册写入权限", Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(previewOpen, options, palette, exportTitle, item.page.label, episodeTitle, note, edited, watchDate, exportPoster, exportLogo, hideTitleWithLogo, logoPending) {
        result = null
        if (!previewOpen) return@LaunchedEffect
        renderError = null
        if (logoPending) return@LaunchedEffect
        val requested = options
        delay(120)
        try {
            withSharePreview(context.cacheDir) { file ->
                val image = renderNotebookShareImage(
                    context, file, exportTitle, item.page.label, episodeTitle, note, requested, palette,
                    edited, watchDate, exportPoster, exportLogo, hideTitleWithLogo,
                )
                result = Triple(requested, palette, image)
                awaitCancellation()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: NotebookShareTooLong) {
            renderError = "笔记太长，无法生成单张图片。可以复制文字。"
        } catch (_: Exception) {
            renderError = "无法生成预览图片"
        }
    }

    Box {
        if (showIcon) IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.Share, "分享笔记")
        }
        AppMenu(expanded = expanded || menuRequested, onDismissRequest = ::closeMenu) {
            DropdownMenuItem(
                text = { Text("复制文字") },
                leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                onClick = {
                    closeMenu()
                    copyNotebookText(context, title, subtitle, note)
                    if (Build.VERSION.SDK_INT < 33) {
                        Toast.makeText(context, "已复制笔记", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            DropdownMenuItem(
                text = { Text("分享文字") },
                leadingIcon = { Icon(Icons.Outlined.Notes, null) },
                onClick = {
                    closeMenu()
                    try {
                        shareNotebookText(context, title, subtitle, note)
                    } catch (_: Exception) {
                        Toast.makeText(context, "无法打开分享面板", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            DropdownMenuItem(
                text = { Text("分享图片") },
                leadingIcon = { Icon(Icons.Outlined.Image, null) },
                onClick = {
                    closeMenu()
                    optionsExpanded = false
                    options = prefs.notebookImageOptions
                    previewOpen = true
                },
            )
            if (onDelete != null) {
                DropdownMenuItem(text = { Text("删除笔记") }, onClick = {
                    closeMenu()
                    confirmDelete = true
                })
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这条笔记？") },
            text = { Text("「${item.note.displayTitle}」的${item.page.label}将被删除。") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        try {
                            onDelete()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            Toast.makeText(context, "删除笔记失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("删除", color = colors.error) }
            },
        )
    }
    if (previewOpen) {
        val previewScroll = rememberScrollState()
        AppSheet(onDismiss = { previewOpen = false }, dismissEnabled = !saving, gesturesEnabled = false) {
            Column(Modifier.fillMaxHeight(0.86f).padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("笔记长图", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    IconButton(enabled = !saving, onClick = { previewOpen = false }) {
                        Icon(Icons.Outlined.Close, "关闭预览")
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val image = preview
                    if (image != null) {
                        val request = remember(context, image) {
                            ImageRequest.Builder(context).data(image.file).size(720, 4096).build()
                        }
                        Box(Modifier.fillMaxSize().verticalScroll(previewScroll, overscrollEffect = null)) {
                            AsyncImage(model = request, contentDescription = "笔记长图预览",
                                modifier = Modifier.fillMaxWidth().aspectRatio(image.aspectRatio))
                        }
                    } else {
                        val error = renderError
                        Box(Modifier.align(Alignment.Center)) {
                            if (error == null) ContentLoading("正在生成长图") else Text(error)
                        }
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                    TextButton(
                        modifier = Modifier.fillMaxWidth(), enabled = !saving,
                        onClick = { optionsExpanded = !optionsExpanded },
                    ) {
                        Text("更多选项")
                        Icon(if (optionsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                    }
                    if (optionsExpanded) {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 272.dp)
                                .verticalScroll(rememberScrollState(), overscrollEffect = null),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExportOptionGroup("样式") {
                                ChoiceButtons(
                                    listOf(false to "简洁", true to "MD3E"), options.expressive,
                                    onSelect = { updateOptions(options.copy(expressive = it)) }, enabled = !saving,
                                )
                                ChoiceButtons(
                                    NotebookImageTone.entries.map { it to it.label }, options.tone,
                                    onSelect = { updateOptions(options.copy(tone = it)) }, enabled = !saving,
                                )
                            }
                            ExportOptionGroup("元素") {
                                ExportTextOnlySwitch(options.textOnly, !saving) {
                                    updateOptions(options.copy(textOnly = it))
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val artworkEnabled = !saving && !options.textOnly
                                    ExportCheckChip("海报", options.includePoster, artworkEnabled) {
                                        updateOptions(options.copy(includePoster = it))
                                    }
                                    ExportCheckChip("作品标志", options.includeLogo,
                                        artworkEnabled && (work?.tmdbId != null || !work?.logoPath.isNullOrBlank())) {
                                        updateOptions(options.copy(includeLogo = it))
                                    }
                                }
                            }
                            ExportOptionGroup("其他") {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (edited != null) ExportCheckChip("编辑时间", options.includeEdited, !saving) {
                                        updateOptions(options.copy(includeEdited = it))
                                    }
                                    if (watchDate != null) ExportCheckChip("观看时间", options.includeWatched, !saving) {
                                        updateOptions(options.copy(includeWatched = it))
                                    }
                                    ExportCheckChip("AniShelf 水印", options.watermark, !saving) {
                                        updateOptions(options.copy(watermark = it))
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = !saving && preview != null, onClick = {
                        val image = preview ?: return@TextButton
                        saving = true
                        scope.launch {
                            try {
                                shareNotebookImage(context, title, image.file)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                Toast.makeText(context, "无法打开分享面板", Toast.LENGTH_SHORT).show()
                            } finally {
                                saving = false
                            }
                        }
                    }) { Text("系统分享") }
                    Button(enabled = !saving && preview != null, onClick = {
                        if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(
                                context, Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            ) != PackageManager.PERMISSION_GRANTED) {
                            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else preview?.let(::save)
                    }) { Text(if (saving) "正在保存" else "保存到相册") }
                }
            }
        }
    }
}

@Composable
internal fun ExportOptionGroup(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun ExportTextOnlySwitch(checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (checked) colors.secondaryContainer else colors.surfaceContainerHighest,
        contentColor = if (checked) colors.onSecondaryContainer else colors.onSurface,
    ) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("纯文字", style = MaterialTheme.typography.labelLarge)
            Switch(
                checked, onCheckedChange = null, enabled = enabled,
                thumbContent = if (checked) {{ Icon(Icons.Outlined.Check, null, Modifier.size(14.dp)) }} else null,
            )
        }
    }
}

@Composable
private fun ExportCheckChip(label: String, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    FilterChip(
        selected = checked,
        onClick = { onCheckedChange(!checked) },
        label = { Text(label) },
        enabled = enabled,
        shape = CircleShape,
        leadingIcon = if (checked) {{ Icon(Icons.Outlined.Check, null, Modifier.size(16.dp)) }} else null,
    )
}

private fun notebookEpisodeTitle(item: JournalNote): String? =
    item.episode?.title?.takeIf { item.page.episode > 0 && it.isNotBlank() && it != "第 ${item.page.episode} 集" }

private fun notebookEpisodeSubtitle(item: JournalNote): String =
    listOfNotNull(item.page.label, notebookEpisodeTitle(item)).joinToString(" · ")

@Composable
private fun FlatLibraryNoteRow(
    item: JournalNote,
    onOpenNote: (Long, Int, Int) -> Unit,
    onDelete: suspend () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val note = item.note
    var menu by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = { onOpenNote(note.entryId, note.seasonNumber, note.episodeNumber) },
                    onLongClick = { menu = true },
                    onLongClickLabel = "笔记操作",
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.surfaceContainerHigh,
                modifier = Modifier
                    .width(44.dp)
                    .aspectRatio(2f / 3f),
            ) {
                PosterImage(title = note.displayTitle, posterPath = note.posterPath)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(note.displayTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                        color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    item.date?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
                }
                Text(notebookEpisodeSubtitle(item), style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                NotebookCardExcerpt(note.text, MaterialTheme.typography.bodySmall, maxLines = 2)
            }
            Box {
                NotebookShareAction(item, showIcon = false, menuRequested = menu, onMenuClosed = { menu = false }, onDelete = onDelete)
                Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "打开笔记",
                tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
