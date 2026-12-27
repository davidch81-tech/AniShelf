package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.SeasonWatch

internal enum class EpisodeLayout(val label: String) { List("列表"), Stills("剧照"), Numbers("集数") }
internal enum class WatchFilter(val label: String) { All("全部"), Unseen("未看"), Seen("已看") }

internal data class EpisodeFilter(
    val query: String,
    val status: WatchFilter,
    val favoritesOnly: Boolean,
    val notesOnly: Boolean,
) {
    fun apply(
        episodes: List<EpisodeInfo>,
        watch: SeasonWatch,
        favorites: Set<Int>,
        notes: Set<Int>,
    ): List<EpisodeInfo> {
        val term = query.trim()
        val number = term.removePrefix("第").removeSuffix("集").trim().toIntOrNull()
        return episodes.filter {
            val matches = if (number != null) it.number == number else it.title.contains(term, ignoreCase = true)
            matches &&
                (status == WatchFilter.All || watch.watched(it.number) == (status == WatchFilter.Seen)) &&
                (!favoritesOnly || it.number in favorites) && (!notesOnly || it.number in notes)
        }
    }
}

internal fun episodeSeasons(item: EntryEntity, episodes: List<EpisodeInfo>): List<SeasonSummary> {
    val stored = MetadataCodec.seasons(item)
    val cached = episodes.map { it.seasonNumber }.distinct()
    val base = item.seasonNumber ?: 1
    val numbers = (stored.map { it.seasonNumber } + cached).distinct().ifEmpty { listOf(base) }
    return numbers.sorted().map { season ->
        val summary = stored.find { it.seasonNumber == season }
        val fallback = if (season == 0) "特别篇" else "第 ${season} 季"
        val total = summary?.episodeCount?.takeIf { it > 0 }
            ?: item.totalEpisodes?.takeIf { season == base && (item.animeType == "season" || numbers.size == 1) }
        SeasonSummary(season, summary?.name?.takeIf { it.isNotBlank() } ?: fallback, total ?: 0)
    }
}

internal data class EpisodeRange(val first: Int, val last: Int, val index: Int)

internal fun episodeRanges(episodes: List<EpisodeInfo>, total: Int): List<EpisodeRange> {
    val end = maxOf(total, episodes.lastOrNull()?.number ?: 0)
    if (end <= 50) return emptyList()
    return buildList {
        episodes.forEachIndexed { index, episode ->
            val first = (episode.number - 1) / 50 * 50 + 1
            if (lastOrNull()?.first != first) {
                add(EpisodeRange(first, minOf(end.toLong(), first + 49L).toInt(), index))
            }
        }
    }
}

internal fun isContinuousRange(numbers: List<Int>, first: Int?, last: Int?): Boolean {
    if (first == null || last == null || first < 1 || first > last) return false
    val start = numbers.binarySearch(first)
    val end = numbers.binarySearch(last)
    return start >= 0 && end >= start && end - start == last - first
}

internal const val MaxManualWatchEpisodes = 1000

internal fun manualWatchRange(first: String, last: String): IntRange? {
    val start = first.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
    val end = if (last.isBlank()) start else last.trim().toIntOrNull() ?: return null
    if (end < start || end - start >= MaxManualWatchEpisodes) return null
    return start..end
}

internal fun episodeAnchor(episodes: List<EpisodeInfo>, number: Int): Int {
    val index = episodes.binarySearchBy(number) { it.number }
    if (index >= 0) return index
    return (-index - 1).coerceAtMost(episodes.lastIndex)
}
