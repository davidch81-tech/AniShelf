package dev.davidhua.anishelf.data

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LibraryStatsTest {
    private val work = EntryEntity(1, "a", "A", totalEpisodes = 20, watchStatus = "watched")

    @Test fun actualProgressCombinesBaselinesAndGapsAcrossSeasons() {
        val series = work.copy(
            currentEpisode = 7, seasonProgressJson = """{"1":3,"2":1}""", runtimeMinutes = 24,
            episodesJson = """[{"number":1,"title":"A","runtime":44},{"number":2,"title":"B","runtime":60}]""",
        )
        val stats = libraryStats(listOf(series, work.copy(id = 2, animeType = "movie", runtimeMinutes = 90)),
            listOf(EpisodeWatch(1, 1, 2, false, 1), EpisodeWatch(1, 2, 5, true, 2)), emptyList())
        assertEquals(20L, stats.catalogEpisodes)
        assertEquals(4L, stats.seenEpisodes)
        assertEquals(44L + 3 * 24 + 90, stats.minutes)
        assertEquals(2, stats.statuses["watched"])
        assertTrue(stats.completions.isEmpty())
    }

    @Test fun completionAloneDoesNotInventProgressAndStandaloneSeasonIsBounded() {
        val single = work.copy(id = 2, animeType = "season", seasonNumber = 2, currentEpisode = 3, totalEpisodes = 2)
        val stats = libraryStats(listOf(work, single), listOf(EpisodeWatch(2, 1, 6, true, 1)), emptyList())
        assertEquals(2L, stats.seenEpisodes)
        assertEquals(0L, stats.minutes)
        assertEquals(0, libraryStats(emptyList(), emptyList(), emptyList()).total)
    }

    @Test fun overlappingPreferencesAndNotesDoNotInflateStatusCounts() {
        val series = work.copy(favorite = true, score = 7.0, genresJson = """["Animation","奇幻","奇幻"]""")
        val notes = listOf(LibraryNote(1, "A", 0, 0, "work"), LibraryNote(1, "A", 1, 1, "episode"),
            LibraryNote(1, "A", 1, 2, "  "), LibraryNote(2, "B", 1, 1, "episode"))
        val s = libraryStats(listOf(series, work.copy(id = 2, watchStatus = "dropped")), emptyList(), notes)
        assertEquals(2, s.annotated)
        assertEquals(2, s.episodeNotes)
        assertEquals(1, s.favorites)
        assertEquals(2, s.statuses.values.sum())
        assertEquals(listOf(0, 0, 0, 1, 0), s.scores)
        assertEquals(listOf("奇幻" to 1), s.genres)
    }

    @Test fun trendsOnlyCountDatedCompletionsThroughToday() {
        val today = LocalDate.of(2024, 2, 29)
        val dates = listOf("2023-12-31", "2024-01-03", "2024-02-29", "2024-03-01", "unknown")
        val s = libraryStats(dates.mapIndexed { i, date -> work.copy(id = i.toLong(), dateFinished = date) },
            emptyList(), emptyList())
        assertEquals(1, completionTrend(s.completions, Period.Month, today).last().second)
        assertEquals(2, completionTrend(s.completions, Period.Year, today).sumOf { it.second })
        assertEquals(3, completionTrend(s.completions, Period.All, today).sumOf { it.second })
    }
}
