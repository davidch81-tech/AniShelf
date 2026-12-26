package dev.davidhua.anishelf.ui

import android.app.Application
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.LibraryNote
import dev.davidhua.anishelf.data.MetadataCodec
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class LibraryNotebookViewModel(app: Application) : AndroidViewModel(app) {
    internal val notes = (app as AniShelfApp).container.repository.observeLibraryNotes()
        .map { notes -> notes.filter { it.text.isNotBlank() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

internal data class EntryNotebookState(
    val entry: EntryEntity?,
    val notes: List<LibraryNote>,
    val episodeTitles: Map<NotePage, String>,
)

class LibraryNotebookEntryViewModel(app: Application, state: SavedStateHandle) : AndroidViewModel(app) {
    private val entryId = state.get<Long>("entryId") ?: 0L
    private val repo = (app as AniShelfApp).container.repository

    internal val uiState = combine(
        repo.observeEntry(entryId),
        repo.observeNotes(entryId),
    ) { entry, episodeNotes ->
        val collected = buildList {
            if (entry != null && entry.notes.isNotBlank()) {
                add(LibraryNote(entry.id, entry.title, 0, 0, entry.notes, entry.posterPath))
            }
            episodeNotes.forEach { note ->
                if (note.episodeNumber > 0 && note.text.isNotBlank()) {
                    add(
                        LibraryNote(
                            entryId = note.entryId,
                            entryTitle = entry?.title.orEmpty(),
                            seasonNumber = note.seasonNumber,
                            episodeNumber = note.episodeNumber,
                            text = note.text,
                            posterPath = entry?.posterPath,
                        ),
                    )
                }
            }
        }.sortedWith(
            compareBy(
                { if (it.episodeNumber == 0) 0 else 1 },
                { it.seasonNumber },
                { it.episodeNumber },
            ),
        )
        val titles = entry?.let(MetadataCodec::episodes)
            .orEmpty()
            .associate { NotePage(it.seasonNumber, it.number) to it.title }
        EntryNotebookState(entry = entry, notes = collected, episodeTitles = titles)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibraryNotebookScreen(
    vm: LibraryNotebookViewModel,
    onBack: () -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenNote: (Long, Int, Int) -> Unit,
) = ExpressivePage {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val currentNotes = notes
    val groupedEntries = remember(currentNotes) {
        currentNotes.orEmpty()
            .groupBy { it.entryId }
            .values
            .map { entryNotes -> entryNotes.first() to entryNotes.size }
    }
    var grouped by rememberSaveable { mutableStateOf(true) }
    val groupedScroll = rememberLazyListState()
    val flatScroll = rememberLazyListState()
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("总笔记本", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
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
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ChoiceButtons(
                        choices = listOf(true to "按剧分类", false to "逐条查看"),
                        selected = grouped,
                        onSelect = { grouped = it },
                    )
                }
                LazyColumn(
                    state = if (grouped) groupedScroll else flatScroll,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (grouped) {
                        items(groupedEntries, key = { (first, _) -> "entry/${first.entryId}" }) { (first, count) ->
                            NotebookEntrySummaryRow(
                                title = first.entryTitle,
                                posterPath = first.posterPath,
                                count = count,
                                onClick = { onOpenEntry(first.entryId) },
                            )
                        }
                    } else {
                        items(currentNotes, key = LibraryNote::listKey) { note ->
                            FlatLibraryNoteRow(note, onOpenNote = onOpenNote)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibraryNotebookEntryScreen(
    vm: LibraryNotebookEntryViewModel,
    onBack: () -> Unit,
    onOpenNote: (Int, Int) -> Unit,
    onWriteNote: () -> Unit,
) = ExpressivePage {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val current = state
    val behavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("剧集笔记", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
                    }
                },
                actions = {
                    if (current?.entry != null) {
                        IconButton(onClick = onWriteNote) {
                            Icon(Icons.Outlined.Edit, "写笔记")
                        }
                    }
                },
                scrollBehavior = behavior,
            )
        },
    ) { padding ->
        when {
            current == null -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
            current.notes.isEmpty() -> {
                NotebookEmptyState(
                    loading = false,
                    title = "还没有笔记",
                    subtitle = "点击下方按钮为这部作品记录第一条笔记",
                    actionLabel = if (current.entry != null) "写笔记" else null,
                    onAction = onWriteNote,
                    modifier = Modifier.fillMaxSize().padding(padding),
                )
            }
            else -> {
                val entry = current.entry
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "header") {
                        NotebookEntryHeaderCard(
                            title = entry?.title ?: current.notes.first().entryTitle,
                            posterPath = entry?.posterPath ?: current.notes.first().posterPath,
                            count = current.notes.size,
                        )
                    }
                    items(current.notes, key = LibraryNote::listKey) { note ->
                        val page = NotePage(note.seasonNumber, note.episodeNumber)
                        EpisodeNoteCard(
                            note = note,
                            episodeTitle = current.episodeTitles[page],
                            onClick = { onOpenNote(note.seasonNumber, note.episodeNumber) },
                        )
                    }
                }
            }
        }
    }
}

private fun LibraryNote.listKey() = "note/$entryId/$seasonNumber/$episodeNumber"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NotebookEmptyState(
    loading: Boolean,
    title: String = "还没有笔记",
    subtitle: String = "在动画详情的笔记本里写下第一条",
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (loading) {
            LoadingIndicator()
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
                if (actionLabel != null && onAction != null) {
                    Spacer(Modifier.size(4.dp))
                    FilledTonalButton(onClick = onAction) {
                        Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotePoster(
    title: String,
    posterPath: String?,
    modifier: Modifier = Modifier,
    width: Int = 342,
) {
    val url = posterUrl(posterPath, width)
    if (url == null) {
        PlaceholderPoster(title, modifier)
    } else {
        AsyncImage(
            model = url,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun NotebookEntrySummaryRow(
    title: String,
    posterPath: String?,
    count: Int,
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
                NotePoster(title = title, posterPath = posterPath)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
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
private fun NotebookEntryHeaderCard(
    title: String,
    posterPath: String?,
    count: Int,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.surfaceContainerLow,
            modifier = Modifier
                .width(64.dp)
                .aspectRatio(2f / 3f),
        ) {
            NotePoster(title = title, posterPath = posterPath)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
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
        }
    }
}

@Composable
private fun EpisodeNoteCard(
    note: LibraryNote,
    episodeTitle: String?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val label = NotePage(note.seasonNumber, note.episodeNumber).label
    val cleanEpisodeTitle = episodeTitle?.trim()?.takeIf {
        note.episodeNumber > 0 && it.isNotEmpty() && it != "第 ${note.episodeNumber} 集"
    }
    val excerpt = remember(note.text) {
        noteExcerpt(note.text).ifBlank { note.text.trim() }.take(400)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.primaryContainer.copy(alpha = 0.72f),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "打开笔记",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (cleanEpisodeTitle != null) {
                Text(
                    text = cleanEpisodeTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = excerpt,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FlatLibraryNoteRow(
    note: LibraryNote,
    onOpenNote: (Long, Int, Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val label = NotePage(note.seasonNumber, note.episodeNumber).label
    val excerpt = remember(note.text) {
        noteExcerpt(note.text).ifBlank { note.text.trim() }.take(300)
    }
    Surface(
        onClick = { onOpenNote(note.entryId, note.seasonNumber, note.episodeNumber) },
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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
                NotePoster(title = note.entryTitle, posterPath = note.posterPath)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = note.entryTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    maxLines = 1,
                )
                Text(
                    text = excerpt,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = "打开笔记",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
