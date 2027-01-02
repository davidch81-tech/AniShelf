package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.EpisodeWatch
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.SeasonWatch
import dev.davidhua.anishelf.data.watchFor
import dev.davidhua.anishelf.data.isTmdbMovie
import dev.davidhua.anishelf.data.expectedEpisodeCount

private const val EpisodeColumns = 5
internal const val EpisodePickerPageSize = 30

@Composable
internal fun EpisodePickerDialog(
    entry: EntryEntity,
    currentEpisodes: List<EpisodeInfo>,
    currentSeason: Int,
    currentNumber: Int,
    currentLoading: Boolean,
    currentFailure: String?,
    onRetryCurrentSeason: () -> Unit,
    onLoadCatalog: suspend (Int) -> String?,
    watchRows: List<EpisodeWatch>?,
    onLoadSeason: suspend (Int) -> String?,
    onDismiss: () -> Unit,
    onSelect: (Int, Int) -> Unit,
) {
    val cached = remember(entry) { MetadataCodec.episodes(entry) }
    val seasons = remember(entry, cached, currentEpisodes) {
        // The season from the detail route remains selectable even before metadata arrives.
        episodeSeasons(entry, cached + currentEpisodes)
    }
    var requestedSeason by rememberSaveable { mutableIntStateOf(currentSeason) }
    val season = seasons.firstOrNull { it.seasonNumber == requestedSeason } ?: seasons.first()
    val number = season.seasonNumber
    val isCurrentSeason = number == currentSeason
    val episodes = if (isCurrentSeason) currentEpisodes else remember(cached, number) {
        cached.filter { it.seasonNumber == number && it.number > 0 }
            .distinctBy { it.number }
            .sortedBy { it.number }
    }
    val watch = remember(entry, number, watchRows) { watchRows?.let { entry.watchFor(number, it) } }

    val catalogId = entry.tmdbId?.takeIf { !entry.isTmdbMovie && entry.animeType == "series" }
    val hasRemoteCatalog = MetadataCodec.seasons(entry).any {
        it.seasonNumber > 0 && it.tmdbSeasonId != null
    } && entry.metadataFetchedAt != null
    var catalogAttempts by remember(catalogId) { mutableIntStateOf(0) }
    var catalogFailure by remember(catalogId) { mutableStateOf<String?>(null) }
    if (catalogId != null && !hasRemoteCatalog) {
        LaunchedEffect(catalogId, catalogAttempts) {
            catalogFailure = null
            catalogFailure = onLoadCatalog(catalogId)
        }
    }

    var attempts by remember(number) { mutableIntStateOf(0) }
    var loading by remember(number) { mutableStateOf(!isCurrentSeason) }
    var failure by remember(number) { mutableStateOf<String?>(null) }
    if (!isCurrentSeason) {
        val expected = remember(entry, number) { entry.expectedEpisodeCount(number) }
        LaunchedEffect(entry.tmdbId, number, expected, attempts) {
            loading = true
            failure = null
            failure = onLoadSeason(number)
            loading = false
        }
    }
    SeasonEpisodePicker(
        seasonNumber = number,
        episodes = episodes,
        seasonTotal = season.episodeCount,
        currentNumber = currentNumber.takeIf { isCurrentSeason },
        watch = watch,
        loading = if (isCurrentSeason) currentLoading else loading,
        failure = if (isCurrentSeason) currentFailure else failure,
        onRetry = {
            if (isCurrentSeason) onRetryCurrentSeason() else attempts++
        },
        catalogNotice = {
            if (!hasRemoteCatalog && catalogFailure != null) {
                RetryNotice("暂时无法更新分季，可继续选择已加载的分集。") { catalogAttempts++ }
            }
        },
        seasonSelector = {
            if (seasons.size > 1) {
                EpisodeSeasonSelector(seasons, season) { requestedSeason = it }
            }
        },
        onDismiss = onDismiss,
        onSelect = { onSelect(number, it) },
    )
}

@Composable
private fun SeasonEpisodePicker(
    seasonNumber: Int,
    episodes: List<EpisodeInfo>,
    seasonTotal: Int,
    currentNumber: Int?,
    watch: SeasonWatch?,
    loading: Boolean,
    failure: String?,
    onRetry: () -> Unit,
    catalogNotice: @Composable () -> Unit,
    seasonSelector: @Composable () -> Unit,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val ranges = remember(episodes, seasonTotal) {
        episodeRanges(episodes, seasonTotal, pageSize = EpisodePickerPageSize)
    }
    var chosenRange by rememberSaveable(seasonNumber) { mutableStateOf<Int?>(null) }
    var chosenNumber by rememberSaveable(seasonNumber) { mutableStateOf<Int?>(null) }
    var editing by rememberSaveable(seasonNumber) { mutableStateOf(false) }
    var input by rememberSaveable(seasonNumber, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    val availableNumbers = remember(episodes) { episodes.mapTo(mutableSetOf()) { it.number } }
    val selectedNumber = chosenNumber?.takeIf { it in availableNumbers }
        ?: currentNumber?.takeIf { it in availableNumbers }
        ?: episodes.firstOrNull()?.number
    val selectedPage = episodes.indexOfFirst { it.number == selectedNumber }
    val target = if (editing) input.text.toIntOrNull() else selectedNumber
    val validTarget = target?.takeIf { it in availableNumbers }
    val rangeIndex = ranges.indexOfFirst { it.first == chosenRange }.takeIf { it >= 0 }
        ?: ranges.indexOfLast { it.index <= selectedPage }
    val range = ranges.getOrNull(rangeIndex)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("选择分集", style = MaterialTheme.typography.labelLarge)
                    seasonSelector()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        when {
                            editing -> "输入集号"
                            selectedNumber != null -> "第 $selectedNumber 集"
                            else -> "分集"
                        },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    IconButton(enabled = episodes.isNotEmpty(), onClick = {
                        if (editing) {
                            validTarget?.let { number ->
                                chosenNumber = number
                                val page = episodes.indexOfFirst { it.number == number }
                                chosenRange = ranges.lastOrNull { it.index <= page }?.first
                            }
                        } else {
                            val text = selectedNumber?.toString().orEmpty()
                            input = TextFieldValue(text, selection = TextRange(0, text.length))
                        }
                        editing = !editing
                    }) {
                        if (editing) Icon(Icons.Outlined.GridView, "显示分集网格")
                        else Icon(Icons.Outlined.Edit, "输入集号")
                    }
                }
                if (failure != null && episodes.isNotEmpty()) {
                    RetryNotice(failure, onRetry)
                }
                catalogNotice()
            }
        },
        text = {
            if (editing) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.text.all(Char::isDigit)) input = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text("集号") },
                    singleLine = true,
                    isError = input.text.isNotEmpty() && validTarget == null,
                    supportingText = {
                        if (input.text.isNotEmpty() && validTarget == null) {
                            Text("请输入本季可用的集号")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { validTarget?.let(onSelect) }),
                )
            } else if (episodes.isEmpty()) {
                ContentState(
                    message = when {
                        loading -> "正在加载本季分集"
                        failure != null -> failure
                        else -> "本季还没有分集资料"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    loading = loading,
                    onAction = onRetry.takeIf { failure != null },
                )
            } else {
                Column {
                    if (range != null) {
                        EpisodeRangeSelector(ranges, rangeIndex) { chosenRange = ranges[it].first }
                    }

                    val start = range?.index ?: 0
                    val end = ranges.getOrNull(rangeIndex + 1)?.index ?: episodes.size
                    val visibleEpisodes = episodes.subList(start, end)
                    key(seasonNumber, range?.first) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(EpisodeColumns),
                            state = rememberLazyGridState(),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 308.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(visibleEpisodes, key = { it.number }) { episode ->
                                val number = episode.number
                                EpisodePickerCell(
                                    number = number,
                                    selected = number == selectedNumber,
                                    watched = watch?.watched(number) == true,
                                    onClick = { chosenNumber = number },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = validTarget != null, onClick = { validTarget?.let(onSelect) }) { Text("跳转") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun EpisodeSeasonSelector(
    seasons: List<SeasonSummary>,
    selected: SeasonSummary,
    onSelect: (Int) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    fun seasonLabel(number: Int) = if (number == 0) "特别篇" else "第 $number 季"
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(seasonLabel(selected.seasonNumber))
            Icon(Icons.Outlined.ArrowDropDown, "切换季")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            seasons.forEach { season ->
                val label = seasonLabel(season.seasonNumber)
                DropdownMenuItem(
                    text = { Text(label) },
                    trailingIcon = {
                        if (season == selected) Icon(Icons.Outlined.Check, "当前季")
                    },
                    onClick = {
                        expanded = false
                        onSelect(season.seasonNumber)
                    },
                )
            }
        }
    }
}

@Composable
private fun EpisodeRangeSelector(ranges: List<EpisodeRange>, index: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val range = ranges[index]
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            TextButton(onClick = { expanded = true }, enabled = ranges.size > 1) {
                Text("${range.first}–${range.last}")
                Icon(Icons.Outlined.ArrowDropDown, "切换集号区间")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                ranges.forEachIndexed { position, item ->
                    DropdownMenuItem(
                        text = { Text("${item.first}–${item.last}") },
                        trailingIcon = {
                            if (position == index) Icon(Icons.Outlined.Check, "当前区间")
                        },
                        onClick = {
                            expanded = false
                            onSelect(position)
                        },
                    )
                }
            }
        }
        Row {
            IconButton(enabled = index > 0, onClick = { onSelect(index - 1) }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "上一组分集")
            }
            IconButton(enabled = index < ranges.lastIndex, onClick = { onSelect(index + 1) }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "下一组分集")
            }
        }
    }
}

@Composable
private fun EpisodePickerCell(number: Int, selected: Boolean, watched: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.height(48.dp).semantics {
            contentDescription = if (watched) "第 ${number} 集，已观看" else "第 ${number} 集"
        },
        shape = CircleShape,
        color = when {
            selected -> colors.primary
            watched -> colors.primaryContainer
            else -> colors.surfaceContainerHigh
        },
        contentColor = when {
            selected -> colors.onPrimary
            watched -> colors.onPrimaryContainer
            else -> colors.onSurface
        },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(number.toString(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            if (watched) Icon(Icons.Outlined.Check, null, modifier = Modifier.size(12.dp))
        }
    }
}
