package dev.davidhua.anishelf.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeCredits
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeNoteEntity

@Composable
fun EpisodeDetailScreen(
    vm: EpisodeDetailViewModel,
    onBack: () -> Unit,
) = ExpressivePage {
    val entry by vm.entry.collectAsStateWithLifecycle()
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val credits by vm.credits.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (episodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding()) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
                    }
                    Text(
                        text = "这一季还没有分集数据",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val initialPage = episodes.indexOfFirst { it.number == vm.number }.coerceAtLeast(0)
                val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { episodes.size })

                LaunchedEffect(pagerState.currentPage) {
                    episodes.getOrNull(pagerState.currentPage)?.let { vm.loadCredits(it.number) }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                ) { page ->
                    val episode = episodes[page]
                    val note = notes.firstOrNull {
                        it.seasonNumber == vm.season && it.episodeNumber == episode.number
                    }
                    EpisodePage(
                        entry = entry,
                        episode = episode,
                        season = vm.season,
                        note = note,
                        credits = credits[episode.number],
                        watched = vm.episodeWatched(entry, episode.number),
                        isFavorite = episode.number in favorites,
                        onToggleFavorite = { vm.toggleFavorite(episode.number) },
                        onBack = onBack,
                        onMarkWatched = {
                            haptics.select()
                            vm.markWatched(episode.number)
                        },
                        onMarkUnwatched = {
                            haptics.select()
                            vm.markUnwatched(episode.number)
                        },
                        onSaveNote = { text -> vm.saveNote(episode.number, text) },
                    )
                }

                val pageIndex = pagerState.currentPage.coerceIn(episodes.indices)
                val current = episodes[pageIndex]
                LinearProgressIndicator(
                    progress = { (pageIndex + 1f) / episodes.size },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                )
                Text(
                    text = "S%02dE%02d · %d / %d".format(vm.season, current.number, pageIndex + 1, episodes.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun EpisodePage(
    entry: EntryEntity?,
    episode: EpisodeInfo,
    season: Int,
    note: EpisodeNoteEntity?,
    credits: EpisodeCredits?,
    watched: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onMarkWatched: () -> Unit,
    onMarkUnwatched: () -> Unit,
    onSaveNote: (String) -> Unit,
) {
    val haptics = rememberHaptics()
    var draft by rememberSaveable(season, episode.number, note?.text) { mutableStateOf(note?.text.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState()),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(226.dp)
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)),
        ) {
            if (episode.stillPath != null) {
                AsyncImage(
                    model = "https://image.tmdb.org/t/p/w780${episode.stillPath}",
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to MaterialTheme.colorScheme.surface.copy(alpha = .85f),
                            0.3f to Color.Transparent,
                            1f to Color.Black.copy(alpha = .12f),
                        ),
                    ),
            )
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .padding(8.dp)
                    .statusBarsPadding()
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.52f), RoundedCornerShape(50)),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = Color.White)
            }
            IconButton(
                onClick = {
                    haptics.tick()
                    onToggleFavorite()
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .statusBarsPadding()
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.52f), RoundedCornerShape(50)),
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isFavorite) "取消收藏本集" else "收藏本集",
                    tint = if (isFavorite) Color(0xFFFFDF8D) else Color.White,
                )
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(
                text = "${entry?.title.orEmpty()}  ›  第 $season 季",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${episode.number}. ${episode.title}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            val meta = listOfNotNull(episode.airDate, episode.runtime?.let { "$it 分钟" }).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            episode.voteAverage?.takeIf { it > 0 }?.let { rating ->
                Spacer(modifier = Modifier.height(4.dp))
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        "TMDb 评分 %.1f".format(rating) + (episode.voteCount?.takeIf { it > 0 }?.let { "（$it 人）" } ?: ""),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!watched) {
                    Button(onClick = onMarkWatched, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("标记本集已看")
                    }
                } else {
                    FilledTonalButton(onClick = onMarkUnwatched, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("取消已看")
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            if (!episode.overview.isNullOrBlank()) {
                DetailPanel {
                    Text("简介", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        episode.overview.orEmpty().trim(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (credits != null && credits.guestStars.isNotEmpty()) {
                Spacer(modifier = Modifier.height(18.dp))
                Text("客串演员", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(credits.guestStars) { person ->
                        PersonCard(name = person.name, subtitle = person.role.ifBlank { "客串" }, profilePath = person.profilePath)
                    }
                }
            }

            if (credits != null && (credits.writers.isNotEmpty() || credits.directors.isNotEmpty())) {
                Spacer(modifier = Modifier.height(16.dp))
                Text("制作", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(6.dp))
                if (credits.directors.isNotEmpty()) {
                    CreditLine("导演", credits.directors.joinToString("、") { it.name })
                }
                if (credits.writers.isNotEmpty()) {
                    CreditLine("编剧", credits.writers.joinToString("、") { it.name })
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text("本集笔记", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                minLines = 3,
                placeholder = { Text("这一集的想法…") },
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                val dirty = draft.trim() != note?.text.orEmpty().trim()
                FilledTonalButton(
                    enabled = dirty,
                    onClick = {
                        haptics.select()
                        onSaveNote(draft)
                    },
                ) { Text("保存笔记") }
            }
            Spacer(modifier = Modifier.height(40.dp))
        }
    }
}

@Composable
private fun CreditLine(label: String, value: String) {
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(48.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
