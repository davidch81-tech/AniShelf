package dev.davidhua.anishelf.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    onOpenNotebook: (Int) -> Unit,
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
                        isFavorite = episode.number in favorites,
                        onToggleFavorite = { vm.toggleFavorite(episode.number) },
                        onBack = onBack,
                        onOpenNotebook = { onOpenNotebook(episode.number) },
                    )
                }

                val pageIndex = pagerState.currentPage.coerceIn(episodes.indices)
                val current = episodes[pageIndex]
                EpisodeProgressFooter(
                    pageLabel = "${pageIndex + 1} / ${episodes.size}",
                    episodeNumber = current.number,
                    watched = vm.episodeWatched(entry, current.number),
                    onMarkWatched = {
                        haptics.select()
                        vm.markWatched(current.number)
                    },
                    onMarkUnwatched = {
                        haptics.select()
                        vm.markUnwatched(current.number)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodePage(
    entry: EntryEntity?,
    episode: EpisodeInfo,
    season: Int,
    note: EpisodeNoteEntity?,
    credits: EpisodeCredits?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onOpenNotebook: () -> Unit,
) {
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回") }
            Text("分集记录", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { haptics.tick(); onToggleFavorite() }) {
                Icon(
                    if (isFavorite) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    if (isFavorite) "取消收藏本集" else "收藏本集",
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
            val time = listOfNotNull(
                episode.airDate?.takeIf { it.isNotBlank() },
                episode.runtime?.takeIf { it > 0 }?.let { "$it 分钟" },
            ).joinToString(" · ")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (time.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(time, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                episode.voteAverage?.takeIf { it > 0 }?.let { rating ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.StarOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            "TMDb %.1f".format(rating) +
                                (episode.voteCount?.takeIf { it > 0 }?.let { "（$it 人）" } ?: ""),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            if (episode.stillPath != null) {
                Spacer(Modifier.height(18.dp))
                AsyncImage(
                    model = "https://image.tmdb.org/t/p/w780${episode.stillPath}",
                    contentDescription = "本集剧照",
                    modifier = Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(24.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            Spacer(Modifier.height(16.dp))
            Surface(
                onClick = onOpenNotebook,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("本集笔记本", style = MaterialTheme.typography.titleSmall)
                        val excerpt = note?.text?.let(::noteExcerpt)?.takeIf { it.isNotBlank() }
                        Text(
                            excerpt ?: "记录这一集的想法",
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Text("打开", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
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

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun EpisodeProgressFooter(
    pageLabel: String,
    episodeNumber: Int,
    watched: Boolean,
    onMarkWatched: () -> Unit,
    onMarkUnwatched: () -> Unit,
) {
    var confirmRewind by rememberSaveable(episodeNumber) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                pageLabel,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (watched) {
                FilledTonalButton(onClick = { confirmRewind = true }) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("已观看")
                }
            } else {
                Button(onClick = onMarkWatched) { Text("标记为已观看") }
            }
        }
    }
    if (confirmRewind) {
        AlertDialog(
            onDismissRequest = { confirmRewind = false },
            title = { Text("退回本季进度？") },
            text = { Text("本季将记录为已看 ${episodeNumber - 1} 集。这集及之后的集数将显示为未看。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRewind = false
                    onMarkUnwatched()
                }) { Text("退回进度") }
            },
            dismissButton = { TextButton(onClick = { confirmRewind = false }) { Text("取消") } },
        )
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
