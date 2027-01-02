package dev.davidhua.anishelf.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.Credits
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.wantsAiringReminder
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.data.watchFor
import dev.davidhua.anishelf.data.displaySeasonEpisodeCount
import dev.davidhua.anishelf.data.activeWatchSeason
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.davidhua.anishelf.data.nextEpisodeLabel
import dev.davidhua.anishelf.data.watchedTotalLabel

private enum class RecordPanel { Score, Progress, Credits }

@Composable
internal fun DetailRecordMosaic(
    item: EntryEntity,
    vm: DetailViewModel,
    notes: List<EpisodeNoteEntity>,
    credits: Credits,
    reducedMotion: Boolean,
    onNotebook: () -> Unit,
    onOpenEpisode: (Int, Int) -> Unit,
    onOpenNote: (Int, Int) -> Unit,
    onEpisodes: (Int) -> Unit,
    onPerson: (String) -> Unit,
) {
    var panel by rememberSaveable(item.id) { mutableStateOf<RecordPanel?>(null) }
    var pickStart by remember { mutableStateOf(false) }
    var confirmRemoveReminder by remember(item.id) { mutableStateOf(false) }
    var pickFinish by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val movie = item.animeType == "movie"
    val status = WatchStatus.from(item.watchStatus)
    val baseSeason = item.seasonNumber ?: 1
    val records by vm.watchRows.collectAsStateWithLifecycle()
    val seasons = remember(item, records) {
        val cached = MetadataCodec.seasons(item).filter { it.seasonNumber >= 0 }.map {
            if (it.seasonNumber == 0) it.copy(name = "特别篇") else it
        }
        if (item.animeType == "series") {
            val known = (cached.map { it.seasonNumber } + MetadataCodec.seasonProgress(item).keys +
                records.orEmpty().map { it.season }).filter { it >= 0 }.distinct()
            (if (known.none { it > 0 } && baseSeason > 0) known + baseSeason else known).sorted().map { number ->
                cached.firstOrNull { it.seasonNumber == number }
                    ?: SeasonSummary(
                        number, if (number == 0) "特别篇" else "第 $number 季",
                        if (number == baseSeason) item.totalEpisodes ?: 0 else 0,
                    )
            }
        } else cached.filter { it.seasonNumber == baseSeason }
    }.ifEmpty { listOf(SeasonSummary(baseSeason, if (baseSeason == 0) "特别篇" else "第 $baseSeason 季", item.totalEpisodes ?: 0)) }
    val active = remember(item, seasons, records) {
        item.activeWatchSeason(seasons.map { it.seasonNumber }, records.orEmpty())
    }
    var selectedSeason by rememberSaveable(item.id, active) { mutableStateOf<Int?>(null) }
    val season = seasons.firstOrNull { it.seasonNumber == (selectedSeason ?: active) } ?: seasons.first()
    val watch = remember(item, season, records) { item.watchFor(season.seasonNumber, records.orEmpty()) }
    val total = remember(item, season.seasonNumber) { item.displaySeasonEpisodeCount(season.seasonNumber) }
    val current = watch.countInSeason(total)
    val counts = watchedTotalLabel(current, total)
    val next = if (records == null) null else watch.nextUnwatched(total)?.let { nextEpisodeLabel(it, fillsGap = current >= it) }
    val fraction = total?.let { (current.toFloat() / it).coerceIn(0f, 1f) }
    val reminderEnabled = item.wantsAiringReminder()
    val canRemind = !movie && (reminderEnabled || item.seriesStatus in listOf("Returning Series", "In Production"))
    val castCount = credits.characters.size + credits.staff.size
    val colors = MaterialTheme.colorScheme

    fun toggle(section: RecordPanel) {
        haptics.tick()
        panel = if (panel == section) null else section
    }

    val outer = 26.dp
    val inner = 5.dp
    val topStart = RoundedCornerShape(outer, inner, inner, inner)
    val topEnd = RoundedCornerShape(inner, outer, inner, inner)
    val bottomStart = RoundedCornerShape(inner, inner, inner, outer)
    val bottomEnd = RoundedCornerShape(inner, inner, outer, inner)
    val middle = RoundedCornerShape(inner)

    val tmdb: @Composable (Modifier, Shape) -> Unit = { modifier, shape ->
        MosaicTile(modifier, shape, colors.surfaceContainer, colors.onSurface) {
            Text("TMDb 评分", style = MaterialTheme.typography.labelMedium)
            Text(item.voteAverage?.takeIf { it > 0 }?.let { "%.1f".format(it) } ?: "—",
                style = MaterialTheme.typography.titleLarge)
        }
    }
    val myScore: @Composable (Modifier, Shape) -> Unit = { modifier, shape ->
        MosaicTile(modifier, shape, colors.secondaryContainer, colors.onSecondaryContainer,
            selected = panel == RecordPanel.Score, onClick = { toggle(RecordPanel.Score) }) {
            Text("我的评分", style = MaterialTheme.typography.labelMedium)
            Text(item.score?.let { "★ ${"%.1f".format(it / 2)}" } ?: "未评分",
                style = MaterialTheme.typography.titleMedium)
        }
    }
    val progress: @Composable (Modifier, Shape) -> Unit = { modifier, shape ->
        MosaicTile(modifier, shape, colors.primaryContainer, colors.onPrimaryContainer,
            selected = panel == RecordPanel.Progress, onClick = { toggle(RecordPanel.Progress) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("观看状态", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Icon(Icons.Outlined.ExpandMore, null, Modifier.size(18.dp))
            }
            Text(status.label, style = MaterialTheme.typography.headlineSmall)
            if (!movie && status == WatchStatus.WATCHING) {
                if (seasons.size > 1) Text(season.name, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(counts, style = MaterialTheme.typography.bodyMedium)
                if (fraction != null) {
                    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                        color = colors.primary, trackColor = colors.onPrimaryContainer.copy(alpha = 0.15f))
                }
                next?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            } else {
                val date = item.dateFinished ?: item.dateStarted
                Text(date?.let(::dateLabel) ?: "编辑观看日期", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    val notebook: @Composable (Modifier, Shape) -> Unit = { modifier, shape ->
        MosaicTile(modifier, shape, colors.tertiaryContainer, colors.onTertiaryContainer, onClick = onNotebook) {
            Icon(Icons.Outlined.EditNote, null, Modifier.size(26.dp))
            Text("笔记本", style = MaterialTheme.typography.titleMedium)
            val count = notes.size + if (item.notes.isNotBlank()) 1 else 0
            Text(if (count > 0) "$count 篇" else "写笔记", style = MaterialTheme.typography.labelSmall)
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(
            if (reducedMotion) Modifier else Modifier.animateContentSize(),
        ),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        val fontScale = LocalDensity.current.fontScale
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 310.dp && fontScale <= 1.25f) {
                Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        tmdb(Modifier.weight(1f).fillMaxWidth(), topStart)
                        myScore(Modifier.weight(1f).fillMaxWidth(), middle)
                    }
                    progress(Modifier.weight(1.85f).fillMaxHeight(), middle)
                    notebook(Modifier.weight(1f).fillMaxHeight(), topEnd)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    progress(Modifier.fillMaxWidth(), RoundedCornerShape(outer, outer, inner, inner))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        tmdb(Modifier.weight(1f), middle)
                        myScore(Modifier.weight(1f), middle)
                    }
                    notebook(Modifier.fillMaxWidth(), middle)
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            MosaicTile(Modifier.weight(1f).fillMaxHeight(), bottomStart, colors.surfaceContainer, colors.onSurface,
                selected = panel == RecordPanel.Credits, onClick = { toggle(RecordPanel.Credits) }) {
                UtilityLabel(Icons.Outlined.Groups, "演职员", if (castCount > 0) "$castCount 人" else "暂无资料")
            }
            MosaicTile(Modifier.weight(1f).fillMaxHeight(), middle,
                if (reminderEnabled) colors.secondaryContainer else colors.surfaceContainer,
                if (reminderEnabled) colors.onSecondaryContainer else colors.onSurface,
                enabled = canRemind, onClick = {
                    haptics.tick()
                    if (reminderEnabled) confirmRemoveReminder = true else vm.setAirReminder(true)
                }) {
                UtilityLabel(
                    if (reminderEnabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsNone,
                    "提醒", when {
                        reminderEnabled -> "已开启"
                        canRemind -> "未开启"
                        else -> "无排期"
                    },
                )
            }
            MosaicTile(Modifier.weight(1f).fillMaxHeight(), bottomEnd, colors.surfaceContainer, colors.onSurface,
                enabled = !movie, onClick = { onEpisodes(season.seasonNumber) }) {
                val seasonLabel = when (item.animeType) {
                    "season" -> if (baseSeason == 0) "特别篇" else "第 $baseSeason 季"
                    "series" -> MetadataCodec.seasons(item).count { it.seasonNumber > 0 }
                        .takeIf { it > 0 }?.let { "共 $it 季" }
                    else -> null
                }
                val episodeLabel = (if (item.animeType == "season") total else item.totalEpisodes)
                    ?.takeIf { it > 0 }?.let { "共 $it 集" }
                UtilityLabel(
                    Icons.AutoMirrored.Outlined.FormatListBulleted,
                    "分集列表",
                    if (movie) "剧场版" else listOfNotNull(seasonLabel, episodeLabel)
                        .joinToString(" · ").ifBlank { null },
                )
            }
        }
        if (panel != null) {
            Spacer(Modifier.height(4.dp))
            DetailPanel {
                when (panel) {
                    RecordPanel.Score -> {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("我的评分", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (item.score != null) TextButton(onClick = { vm.setScore(null) }) { Text("清除") }
                        }
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            StarRating(item.score, vm::setScore)
                        }
                    }
                    RecordPanel.Progress -> {
                        ChoiceButtons(WatchStatus.entries.map { it to it.label }, status, vm::setStatus)
                        if (!movie) {
                            if (seasons.size > 1) SeasonSelector(seasons, season) { selectedSeason = it }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(counts, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { onEpisodes(season.seasonNumber) }) { Text("标记分集") }
                            }
                            if (fraction != null) LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            next?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            if (current > 0 && records != null) {
                                LaunchedEffect(item.id, season.seasonNumber) { vm.loadSeason(season.seasonNumber) }
                                ResumeSection(item, season.seasonNumber, total, records.orEmpty(), notes,
                                    onOpenEpisode, onOpenNote)
                            }
                            item.nextAirDate?.let { Text("下集 $it", style = MaterialTheme.typography.bodySmall) }
                        }
                        DateRow("开始观看", item.dateStarted, { pickStart = true }, { vm.setStartedDate(null) })
                        DateRow("完成观看", item.dateFinished, { pickFinish = true }, { vm.setFinishedDate(null) })
                    }
                    RecordPanel.Credits -> CreditRows(credits, onPerson)
                    null -> Unit
                }
            }
        }
    }
    if (confirmRemoveReminder) {
        RemoveReminderDialog(item.displayTitle, onDismiss = { confirmRemoveReminder = false }) {
            vm.setAirReminder(false)
        }
    }
    if (pickStart) DatePickerModal(item.dateStarted, { pickStart = false }, vm::setStartedDate)
    if (pickFinish) DatePickerModal(item.dateFinished, { pickFinish = false }, vm::setFinishedDate)
}

@Composable
private fun MosaicTile(
    modifier: Modifier,
    shape: Shape,
    color: Color,
    foreground: Color,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val contentBody: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            content = content,
        )
    }
    if (onClick == null) {
        Surface(modifier = modifier, shape = shape, color = color, contentColor = foreground, content = contentBody)
    } else {
        Surface(
            onClick = onClick, enabled = enabled,
            modifier = if (selected == null) modifier else modifier.semantics { this.selected = selected },
            shape = shape, color = color, contentColor = if (enabled) foreground else foreground.copy(alpha = 0.48f),
            border = if (selected == true) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
            content = contentBody,
        )
    }
}

@Composable
private fun UtilityLabel(icon: ImageVector, label: String, summary: String?) {
    Icon(icon, null, Modifier.size(20.dp))
    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (summary != null) {
        Text(summary, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SeasonSelector(
    seasons: List<SeasonSummary>,
    current: SeasonSummary,
    compact: Boolean = false,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelLarge,
    enabled: Boolean = true,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val label: @Composable RowScope.() -> Unit = {
        Text(
            current.name,
            modifier = Modifier.weight(1f, fill = false),
            style = textStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            Icons.Outlined.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(if (compact) 18.dp else 24.dp),
        )
    }
    Box {
        if (compact) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                Row(
                    Modifier.clickable(enabled = enabled, role = Role.Button, onClickLabel = "切换季") { open = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    content = label,
                )
            }
        } else {
            TextButton(onClick = { open = true }, enabled = enabled, content = label)
        }
        AppMenu(expanded = open, onDismissRequest = { open = false }) {
            seasons.forEach { season ->
                ChoiceMenuItem(season.name, season.seasonNumber == current.seasonNumber) {
                    open = false
                    onSelect(season.seasonNumber)
                }
            }
        }
    }
}

@Composable
private fun CreditRows(credits: Credits, onPerson: (String) -> Unit) {
    if (credits.characters.isEmpty() && credits.staff.isEmpty()) {
        Text("暂无演职员资料", style = MaterialTheme.typography.bodyMedium)
    }
    if (credits.characters.isNotEmpty()) {
        Text("角色与配音", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(credits.characters) { person ->
                PersonCard(person.name, person.character.ifBlank { "配音" }, person.profilePath, onClick = { onPerson(person.name) })
            }
        }
    }
    if (credits.staff.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("制作人员", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(credits.staff) { person ->
                PersonCard(person.name, person.job, person.profilePath, onClick = { onPerson(person.name) })
            }
        }
    }
}
