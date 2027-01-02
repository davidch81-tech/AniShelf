package dev.davidhua.anishelf.data

import java.time.LocalDate
import kotlin.math.ceil

internal data class LibraryStats(
    val total: Int,
    val statuses: Map<String, Int>,
    val types: Map<String, Int>,
    val favorites: Int,
    val annotated: Int,
    val episodeNotes: Int,
    val catalogEpisodes: Long,
    val seenEpisodes: Long,
    val minutes: Long,
    val completions: List<LocalDate>,
    val scores: List<Int>,
    val genres: List<Pair<String, Int>>,
)

internal fun libraryStats(
    entries: List<EntryEntity>,
    watches: List<EpisodeWatch>,
    notes: List<LibraryNote>,
): LibraryStats {
    val byWork = watches.groupBy { it.entryId }
    val written = notes.filter { it.text.isNotBlank() }
    var catalog = 0L
    var seen = 0L
    var minutes = 0L
    val finished = mutableListOf<LocalDate>()
    val ratings = MutableList(5) { 0 }
    val genres = mutableMapOf<String, Int>()
    for (entry in entries) {
        val complete = entry.watchStatus == WatchStatus.WATCHED.raw
        if (complete) entry.dateFinished?.take(10)?.let { date ->
            runCatching { LocalDate.parse(date) }.getOrNull()?.let(finished::add)
        }
        entry.score?.takeIf { it > 0 && it <= 10 }?.let { ratings[ceil(it / 2).toInt() - 1]++ }
        MetadataCodec.genres(entry).map { it.trim() }.distinct().forEach {
            if (it.isNotEmpty() && !isAnimationGenre(it)) genres[it] = (genres[it] ?: 0) + 1
        }
        val runtime = entry.runtimeMinutes?.takeIf { it > 0 } ?: 0
        if (entry.animeType == "movie") {
            if (complete) minutes += runtime
            continue
        }
        catalog += entry.totalEpisodes?.coerceAtLeast(0) ?: 0
        val rows = byWork[entry.id].orEmpty()
        val main = entry.seasonNumber ?: 1
        val seasons = if (entry.animeType == "season") setOf(main)
            else MetadataCodec.seasonProgress(entry).keys + main + rows.map { it.season }
        val cached = MetadataCodec.episodes(entry).groupBy { it.seasonNumber }
        for (season in seasons.filter { it >= 0 }) {
            val watch = entry.watchFor(season, rows)
            val bound = entry.displaySeasonEpisodeCount(season)
            val count = watch.countInSeason(bound)
            seen += count
            minutes += count.toLong() * runtime
            // Replace the series estimate where individual episode runtimes are known.
            for (episode in cached[season].orEmpty().distinctBy { it.number }) {
                val actual = episode.runtime?.takeIf { it > 0 } ?: continue
                if (episode.number in 1..(bound ?: Int.MAX_VALUE) && watch.watched(episode.number)) {
                    minutes += actual - runtime
                }
            }
        }
    }
    return LibraryStats(
        entries.size, entries.groupingBy { it.watchStatus }.eachCount(),
        entries.groupingBy { it.animeType }.eachCount(), entries.count { it.favorite },
        written.map { it.entryId }.toSet().size, written.count { it.episodeNumber > 0 },
        catalog, seen, minutes, finished, ratings,
        genres.toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first }).take(5),
    )
}

internal enum class Period(val title: String) { Month("本月"), Year("今年"), All("全部") }

internal fun completionTrend(dates: List<LocalDate>, period: Period, today: LocalDate): List<Pair<String, Int>> {
    val valid = dates.filter { it <= today }
    return when (period) {
        Period.Month -> (1..today.lengthOfMonth() step 7).map { first ->
            val last = minOf(first + 6, today.lengthOfMonth())
            "$first–$last" to valid.count {
                it.year == today.year && it.month == today.month && it.dayOfMonth in first..last
            }
        }
        Period.Year -> (1..12 step 2).map { month ->
            "$month–${month + 1}" to valid.count { it.year == today.year && it.monthValue in month..month + 1 }
        }
        Period.All -> {
            val first = valid.minOfOrNull { it.year } ?: today.year
            val step = (today.year - first) / 6 + 1
            (first..today.year step step).map { year ->
                val end = minOf(year + step - 1, today.year)
                (if (year == end) "$year" else "$year\n–$end") to valid.count { it.year in year..end }
            }
        }
    }
}
