package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.MetadataCodec
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.SeasonWatch
import dev.davidhua.anishelf.data.displaySeasonEpisodeCount

internal enum class EpisodeLayout(val label: String) { List("列表"), Stills("剧照"), Numbers("集数") }
internal enum class WatchFilter(val label: String) { All("全部"), Unseen("未看"), Seen("已看") }

internal enum class EpisodeProgress { None, Inline, Overlay }

internal fun episodeProgress(
    season: Int,
    loadingSeasons: Set<Int>,
    refreshingSeasons: Boolean,
    recordsReady: Boolean,
    hasEpisodes: Boolean,
): EpisodeProgress = when {
    !recordsReady -> EpisodeProgress.Inline
    !refreshingSeasons && season !in loadingSeasons -> EpisodeProgress.None
    hasEpisodes -> EpisodeProgress.Overlay
    else -> EpisodeProgress.Inline
}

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

internal fun episodeSeasons(
    item: EntryEntity,
    episodes: List<EpisodeInfo>,
    initialSeason: Int? = null,
): List<SeasonSummary> {
    val stored = MetadataCodec.seasons(item)
    val cached = episodes.map { it.seasonNumber }.distinct()
    val base = item.seasonNumber ?: 1
    val known = stored.map { it.seasonNumber } + cached + listOfNotNull(item.seasonNumber)
    // A standalone season owns its own progress and notes. TMDb's full directory is
    // also cached for matching, and does not imply that its siblings were joined.
    val numbers = if (item.animeType == "season") listOf(base)
        else (known.ifEmpty { listOf(base) } + listOfNotNull(initialSeason)).distinct()
    return numbers.sorted().map { season ->
        val summary = stored.find { it.seasonNumber == season }
        val fallback = if (season == 0) "特别篇" else "第 ${season} 季"
        val total = item.displaySeasonEpisodeCount(season)
        SeasonSummary(season, summary?.name?.takeIf { it.isNotBlank() } ?: fallback, total ?: 0)
    }
}

internal fun adjacentSeasons(seasonNumbers: List<Int>, index: Int): List<Int> =
    listOfNotNull(seasonNumbers.getOrNull(index - 1), seasonNumbers.getOrNull(index + 1))

internal data class EpisodeRange(val first: Int, val last: Int, val index: Int)

internal fun episodeRanges(
    episodes: List<EpisodeInfo>,
    total: Int,
    pageSize: Int = 50,
): List<EpisodeRange> {
    val end = maxOf(total, episodes.lastOrNull()?.number ?: 0)
    if (end <= pageSize) return emptyList()
    return buildList {
        episodes.forEachIndexed { index, episode ->
            val first = (episode.number - 1) / pageSize * pageSize + 1
            if (lastOrNull()?.first != first) {
                add(EpisodeRange(first, minOf(end.toLong(), first.toLong() + pageSize - 1).toInt(), index))
            }
        }
    }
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

internal fun viewingProgressLoadTargets(watch: SeasonWatch, episodeCount: Int): Set<Int> {
    val total = episodeCount.takeIf { it > 0 }
    val next = watch.nextUnwatched(total)
    if (next == null) return setOfNotNull(total)
    return if (next == 1) setOf(next) else setOf(next, (next - 2).coerceAtLeast(1))
}

internal fun viewingProgressLoadPending(visibleNumbers: Set<Int>, completedNumbers: Set<Int>?): Boolean =
    completedNumbers == null || !visibleNumbers.containsAll(completedNumbers)

internal fun viewingProgressIndex(
    episodes: List<EpisodeInfo>,
    watch: SeasonWatch,
    episodeCount: Int,
    waitForProgress: Boolean = false,
): Int? {
    if (episodes.isEmpty()) return null
    val total = episodeCount.takeIf { it > 0 }
    val next = watch.nextUnwatched(total)
    if (waitForProgress) {
        val target = next ?: total
        if (target != null && episodes.none { it.number == target }) return null
        if (next != null && next > 1 && episodes.none { it.number in (next - 3).coerceAtLeast(1) until next }) {
            return null
        }
    }
    if (next == null) {
        return if (total == null) episodes.lastIndex else episodes.indexOfLast { it.number <= total }.coerceAtLeast(0)
    }
    val context = episodeAnchor(episodes, (next - 2).coerceAtLeast(1))
    if (episodes[context].number < next) return context
    if (episodes.getOrNull(context - 1)?.number == next - 3) return context - 1
    val after = episodeAnchor(episodes, next)
    val before = episodes.getOrNull(after - 1)
    return if (before != null && next - before.number <= episodes[after].number - next) after - 1 else after
}
