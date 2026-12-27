package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.davidhua.anishelf.data.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal data class RecapItem(val number: Int, val episode: EpisodeInfo?, val note: String?)

internal fun recapItems(
    entryId: Long,
    season: Int,
    watch: SeasonWatch,
    through: Int,
    episodes: List<EpisodeInfo>,
    notes: List<EpisodeNoteEntity>,
    limit: Int,
): List<RecapItem> {
    if (season < 0) return emptyList()
    val numbers = watch.recentWatchedThrough(through, limit)
    val metadata = episodes.filter { it.seasonNumber == season }.associateBy { it.number }
    val personal = notes.filter { it.entryId == entryId && it.seasonNumber == season && it.text.isNotBlank() }
        .associateBy { it.episodeNumber }
    return numbers.map { RecapItem(it, metadata[it], personal[it]?.text) }
}

internal fun recapThrough(target: Int?, total: Int?): Int {
    val previous = target?.let { (it.coerceAtLeast(1) - 1) } ?: Int.MAX_VALUE
    return minOf(previous, total?.takeIf { it > 0 } ?: Int.MAX_VALUE)
}

internal fun resumeNumber(watch: SeasonWatch, latest: Int, total: Int?): Int? {
    if (latest <= 0 || latest == Int.MAX_VALUE) return null
    var next = maxOf(latest, watch.continuous())
    while (next < Int.MAX_VALUE && (total == null || next < total)) {
        next++
        if (!watch.watched(next)) return next
    }
    return null
}

@Composable
internal fun ResumeSection(
    entry: EntryEntity,
    season: Int,
    total: Int?,
    rows: List<EpisodeWatch>,
    notes: List<EpisodeNoteEntity>,
    onOpenEpisode: (Int, Int) -> Unit,
    onOpenNote: (Int, Int) -> Unit,
) {
    if (season < 0) return
    val last = remember(rows, season, entry.id) {
        rows.filter { it.entryId == entry.id && it.season == season && it.watched && it.number > 0 }
            .maxWithOrNull(compareBy<EpisodeWatch> { it.updatedAt }.thenBy { it.number })
    }
    val episodes = remember(entry.episodesJson) { MetadataCodec.episodes(entry) }
    val episode = episodes.find { it.seasonNumber == season && it.number == last?.number }
    val watch = remember(entry, season, rows) { entry.watchFor(season, rows.filter { it.entryId == entry.id }) }
    val next = remember(watch, last, total) {
        resumeNumber(watch, last?.number ?: watch.continuous(), total)?.takeIf { number ->
            total != null || episodes.any { it.seasonNumber == season && it.number == number }
        }
    }
    HorizontalDivider()
    if (last != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        episode?.stillPath?.let {
            Artwork(backdropUrl(it), Modifier.width(96.dp).aspectRatio(16f / 9).clip(RoundedCornerShape(12.dp)))
        }
        Column(Modifier.weight(1f)) {
            val days = if (last.updatedAt > 0) {
                val date = Instant.ofEpochMilli(last.updatedAt).atZone(ZoneId.systemDefault()).toLocalDate()
                ChronoUnit.DAYS.between(date, LocalDate.now())
            } else null
            val age = when {
                days == null || days < 0 -> ""
                days == 0L -> " · 今天"
                else -> " · ${days} 天前"
            }
            Text("上次标记已看 · 第 ${last.number} 集$age", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            episode?.title?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        }
    }
    RecapPanel(entry.id, season, next, watch, episodes, notes, total = total,
        onOpenNote = { onOpenNote(season, it) },
        onContinue = next?.let { number -> { onOpenEpisode(season, number) } })
}

@Composable
internal fun RecapPanel(
    entryId: Long,
    season: Int,
    target: Int?,
    watch: SeasonWatch,
    episodes: List<EpisodeInfo>,
    notes: List<EpisodeNoteEntity>,
    onOpenNote: (Int) -> Unit,
    total: Int? = null,
    onContinue: (() -> Unit)? = null,
    inEpisode: Boolean = false,
) {
    var expanded by remember(entryId, season, target) { mutableStateOf(false) }
    var limit by remember(entryId, season, target) { mutableIntStateOf(1) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.History, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (inEpisode) "前情提要" else "前情回顾")
                Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    if (expanded) "收起" else "展开", Modifier.size(18.dp))
            }
            if (onContinue != null) {
                Button(onClick = onContinue, modifier = Modifier.weight(1f)) { Text("继续第 $target 集") }
            }
        }
        if (expanded) {
            ChoiceButtons(listOf(1 to "最近 1 集", 3 to "最近 3 集"),
                limit, onSelect = { limit = it })
            val through = recapThrough(target, total)
            val shown = remember(entryId, season, watch, through, episodes, notes, limit) {
                recapItems(entryId, season, watch, through, episodes, notes, limit)
            }
            if (shown.isEmpty()) {
                Text(if (inEpisode) "本集之前没有已看记录。" else "本季没有可回顾的已看记录。",
                    style = MaterialTheme.typography.bodyMedium)
            } else {
                val seasonName = if (season == 0) "特别篇" else "第 $season 季"
                Text("剧情回顾 · $seasonName", style = MaterialTheme.typography.titleMedium)
                Text("根据观看进度整理 ${shown.size} 集 · 简介来自 TMDb",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                shown.lastOrNull { it.episode?.stillPath != null }?.episode?.stillPath?.let {
                    Artwork(backdropUrl(it), Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp)))
                }
                shown.forEach { item ->
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("第 ${item.number} 集  ${item.episode?.title.orEmpty()}",
                                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                            Text(item.episode?.overview?.trim()?.takeIf { it.isNotBlank() } ?: "暂无分集简介",
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (shown.any { it.note != null }) {
                    Text("你此前的笔记", style = MaterialTheme.typography.titleMedium)
                    shown.forEach { item ->
                        if (item.note != null) {
                            Surface(onClick = { onOpenNote(item.number) }, shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("第 ${item.number} 集 · 查看原文", style = MaterialTheme.typography.labelLarge)
                                    Text(noteExcerpt(item.note), maxLines = 4, style = MaterialTheme.typography.bodyMedium,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
