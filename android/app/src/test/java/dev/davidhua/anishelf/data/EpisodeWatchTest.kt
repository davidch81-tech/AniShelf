package dev.davidhua.anishelf.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class EpisodeWatchTest {
    private val entry = EntryEntity(id = 8L, dedupeKey = "series", title = "Series", totalEpisodes = 167)

    @Test fun nonSequentialMarksAreIndependentAndIdempotent() {
        val numbers = setOf(3, 13, 80)
        val marks = watchEdits(entry, 1, numbers, true, emptyList(), 10).map { it.after }
        val season = entry.watchFor(1, marks)
        assertEquals(3, season.count)
        assertEquals(numbers, (1..167).filter(season::watched).toSet())
        assertEquals(0, season.continuous())
        assertTrue(watchEdits(entry, 1, numbers, true, marks, 11).isEmpty())
        assertEquals(0, entry.watchFor(0, marks).count)
    }

    @Test fun legacyGapsAndLaterSingleEditsSurviveBatchUndo() {
        val old = entry.copy(currentEpisode = 35, seasonProgressJson = """{"0":2,"2":8}""")
        val gap = watchEdits(old, 1, setOf(9), false, emptyList(), 20).single().after
        val before = listOf(gap)
        assertEquals(34, old.watchFor(1, before).count)
        assertEquals(8, old.watchFor(1, before).continuous())
        assertEquals(2, old.watchFor(0, before).count)
        assertEquals(8, old.watchFor(2, before).count)
        val batch = watchEdits(old, 1, (1..1001).toSet(), true, before, 21)
        val after = batch.map { it.after }
        assertEquals(1001, old.watchFor(1, after).count)
        val newer = watchEdits(old, 1, setOf(80), false, after, 21).single().after
        val valid = batch.stillCurrent(after.filter { it.number != 80 } + newer)
        assertEquals(batch.size - 1, valid.size)
        assertEquals(before, valid.mapNotNull { it.before })
        assertFalse(valid.any { it.after.number == 80 })
    }

    @Test fun jsonKeepsMarksBookmarksAndNotesWhileAppleProgressStopsAtFirstGap() {
        val old = Json.decodeFromString<ExportEntry>("""{"title":"Series","androidCurrentEpisode":3}""")
        assertEquals(3, old.seasonWatches().getValue(1).count)
        val payload = old.copy(
            bookmarkedEpisodes = listOf(ExportAnchor(1, 6)),
            episodeNotes = listOf(ExportEpisodeNote(ExportAnchor(1, 6), "note")),
            androidEpisodeWatch = listOf(ExportWatch(1, 2, false, 1), ExportWatch(1, 6, true, 2),
                ExportWatch(0, 1, true, 3)),
        )
        val result = Json.decodeFromString<ExportEntry>(Json.encodeToString(payload))
        assertEquals(payload, result)
        assertEquals(3, result.seasonWatches().getValue(1).count)
        assertEquals(1, result.seasonWatches().getValue(1).continuous())
        assertEquals(1, result.seasonWatches().getValue(0).continuous())
    }
    @Test fun latestActiveNumberedSeasonUsesWatchEditTime() {
        val legacy = entry.copy(seasonProgressJson = """{"1":12,"2":5}""")
        val seasons = listOf(0, 1, 2, 3)
        assertEquals(2, legacy.activeWatchSeason(seasons, emptyList()))
        val newer = listOf(
            EpisodeWatch(entry.id, 1, 1, false, 30),
            EpisodeWatch(entry.id, 2, 8, true, 20),
            EpisodeWatch(entry.id, 0, 1, true, 40),
        )
        assertEquals(1, legacy.activeWatchSeason(seasons, newer))
    }

    @Test fun completionRequiresEveryNumberedEpisodeAndIgnoresSpecials() {
        val series = entry.copy(
            seasonsJson = """[{"seasonNumber":0,"name":"SP","episodeCount":2},{"seasonNumber":1,"name":"S1","episodeCount":3},{"seasonNumber":2,"name":"S2","episodeCount":2}]""",
            seasonProgressJson = """{"1":3,"2":1}""",
        )
        val outOfRange = EpisodeWatch(entry.id, 2, 5, true, 10)
        assertFalse(series.watchCompleted(listOf(outOfRange)))
        val last = EpisodeWatch(entry.id, 2, 2, true, 11)
        assertTrue(series.watchCompleted(listOf(last)))
        val gap = EpisodeWatch(entry.id, 1, 2, false, 12)
        assertFalse(series.watchCompleted(listOf(last, gap)))
    }
}
