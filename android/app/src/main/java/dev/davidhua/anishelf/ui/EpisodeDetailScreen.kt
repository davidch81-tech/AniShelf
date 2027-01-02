package dev.davidhua.anishelf.ui

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeCredits
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeNoteEntity

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun EpisodeDetailScreen(
    vm: EpisodeDetailViewModel,
    onBack: () -> Unit,
    onOpenNotebook: (Int) -> Unit,
    onOpenSeasonEpisode: (Int, Int) -> Unit,
    posterAccent: kotlinx.coroutines.flow.StateFlow<androidx.compose.ui.graphics.Color?>? = null,
) = JournalPage(vm.entryRecord, posterAccent) { record ->
    val completion by vm.completionPrompt.collectAsStateWithLifecycle()
    if (completion) ViewingCompletionDialog(vm::finishCompletion)
    val watch by vm.watch.collectAsStateWithLifecycle()
    val entry = record?.value
    val loading by vm.loadingEpisodes.collectAsStateWithLifecycle()
    val failure by vm.episodeError.collectAsStateWithLifecycle()
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val credits by vm.credits.collectAsStateWithLifecycle()
    val spoilerProtection by vm.spoilerProtection.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var showEpisodePicker by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.events.collect { snackbar.showSnackbar(it) }
    }

    val initialPage = episodes.indexOfFirst { it.number == vm.number }.coerceAtLeast(0)
    val pagerState = if (episodes.isEmpty() || entry == null) null
        else rememberPagerState(initialPage = initialPage, pageCount = { episodes.size })
    val currentEpisode = pagerState?.let { episodes.getOrNull(it.currentPage) }

    Scaffold(
        topBar = {
            androidx.compose.material3.TopAppBar(
                title = { Text("分集记录") },
                navigationIcon = { PageBackButton(onClick = onBack) },
                actions = {
                    currentEpisode?.let { episode ->
                        val isFavorite = episode.number in favorites
                        IconButton(onClick = { haptics.tick(); vm.toggleFavorite(episode.number) }) {
                            Icon(
                                if (isFavorite) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                if (isFavorite) "取消收藏本集" else "收藏本集",
                                tint = if (isFavorite) favoriteIconColor() else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { AppSnackbarHost(snackbar) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (pagerState == null) {
                val panel = Modifier.fillMaxSize().navigationBarsPadding()
                when {
                    record == null -> ContentState("正在加载作品", panel, loading = true)
                    entry == null -> ContentState("该作品已不在资料库中", panel, action = "返回", onAction = onBack)
                    loading -> ContentState("正在加载分集", panel, loading = true)
                    failure != null -> ContentState(failure.orEmpty(), panel, onAction = vm::loadEpisodes)
                    else -> ContentState("本季还没有分集资料", panel)
                }
            } else {
                failure?.let { message ->
                    Column(Modifier.padding(horizontal = 16.dp)) { RetryNotice(message, vm::loadEpisodes) }
                }

                LaunchedEffect(pagerState.currentPage) {
                    episodes.getOrNull(pagerState.currentPage)?.let { vm.loadCredits(it.number) }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                    key = { episodes[it].number },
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
                        hideOverviewByDefault = spoilerProtection && watch?.watched(episode.number) != true,
                        onOpenNotebook = { onOpenNotebook(episode.number) },
                        recap = {
                            val seasonWatch = watch
                            if (entry != null && vm.season >= 0 && page == pagerState.currentPage && seasonWatch != null) {
                                RecapPanel(entry.id, vm.season, episode.number, seasonWatch, episodes,
                                    notes, onOpenNotebook, inEpisode = true)
                                Spacer(Modifier.height(12.dp))
                            }
                        },
                    )
                }

                val pageIndex = pagerState.currentPage.coerceIn(episodes.indices)
                val current = episodes[pageIndex]
                if (showEpisodePicker && entry != null) {
                    val watchRows by vm.watchRows.collectAsStateWithLifecycle()
                    EpisodePickerDialog(
                        entry = entry,
                        currentEpisodes = episodes,
                        currentSeason = vm.season,
                        currentNumber = current.number,
                        currentLoading = loading,
                        currentFailure = failure,
                        onRetryCurrentSeason = vm::loadEpisodes,
                        onLoadCatalog = vm::ensurePickerSeasons,
                        watchRows = watchRows,
                        onLoadSeason = vm::loadPickerSeason,
                        onDismiss = { showEpisodePicker = false },
                        onSelect = { season, number ->
                            showEpisodePicker = false
                            if (season != vm.season) {
                                haptics.select()
                                onOpenSeasonEpisode(season, number)
                            } else {
                                val target = episodes.indexOfFirst { it.number == number }
                                if (target >= 0 && target != pageIndex) {
                                    haptics.select()
                                    pagerState.requestScrollToPage(target)
                                }
                            }
                        },
                    )
                }
                EpisodeProgressFooter(
                    pageLabel = "${pageIndex + 1} / ${episodes.size}",
                    onPickEpisode = {
                        haptics.tick()
                        showEpisodePicker = true
                    },
                    onPrevious = if (pageIndex > 0) ({ scope.launch { pagerState.animateScrollToPage(pageIndex - 1) }; Unit }) else null,
                    onNext = if (pageIndex < episodes.lastIndex) ({ scope.launch { pagerState.animateScrollToPage(pageIndex + 1) }; Unit }) else null,
                    episodeNumber = current.number,
                    watched = watch?.watched(current.number),
                    onMarkWatched = {
                        haptics.select()
                        vm.markEpisode(current.number, true)
                    },
                    onMarkUnwatched = {
                        haptics.select()
                        vm.markEpisode(current.number, false)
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
    hideOverviewByDefault: Boolean,
    onOpenNotebook: () -> Unit,
    recap: @Composable () -> Unit,
) {
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(
                text = "${entry?.seriesTitle.orEmpty()}  ›  第 $season 季",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (episode.title.isBlank()) "第 ${episode.number} 集" else "${episode.number}. ${episode.title}",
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
                Artwork(
                    url = backdropUrl(episode.stillPath),
                    description = "本集剧照",
                    modifier = Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(24.dp)),
                )
            }
            Spacer(Modifier.height(16.dp))
            recap()
            val excerpt = note?.text?.let(::noteExcerpt)?.takeIf { it.isNotBlank() }
            Surface(
                onClick = onOpenNotebook,
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.MenuBook, null, tint = MaterialTheme.colorScheme.primary)
                        Text("本集笔记", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(if (excerpt == null) "写分集记录" else "查看分集记录", color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    Text(excerpt ?: "记录这一集的想法", maxLines = 4, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!episode.overview.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                var overviewOverride by rememberSaveable(entry?.id, season, episode.number, hideOverviewByDefault) {
                    mutableStateOf<Boolean?>(null)
                }
                val showOverview = overviewOverride ?: !hideOverviewByDefault
                Surface(onClick = { overviewOverride = !showOverview }, shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(when {
                            showOverview -> "本集简介 · 收起"
                            hideOverviewByDefault -> "本集简介 · 展开（含剧透）"
                            else -> "本集简介 · 展开"
                        },
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        if (showOverview) Text(episode.overview.trim(), style = MaterialTheme.typography.bodyMedium)
                    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeProgressFooter(
    pageLabel: String,
    onPickEpisode: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    episodeNumber: Int,
    watched: Boolean?,
    onMarkWatched: () -> Unit,
    onMarkUnwatched: () -> Unit,
) {
    var confirmRemoval by rememberSaveable(episodeNumber) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "上一集")
                }
                TextButton(onClick = onPickEpisode) {
                    Text(pageLabel, style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "下一集")
                }
            }
            if (watched == true) {
                FilledTonalButton(onClick = { confirmRemoval = true }) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("已观看")
                }
            } else {
                Button(enabled = watched != null, onClick = onMarkWatched) { Text("标记为已观看") }
            }
        }
    }
    if (confirmRemoval) {
        ConfirmAction(
            title = "取消第 ${episodeNumber} 集的观看标记？",
            message = "仅将本集标记为未看。",
            action = "标记未看",
            onDismiss = { confirmRemoval = false },
            onConfirm = onMarkUnwatched,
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
