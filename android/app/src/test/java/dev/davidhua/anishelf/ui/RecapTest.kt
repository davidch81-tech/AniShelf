package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.*
import org.junit.Assert.*
import org.junit.Test

class RecapTest {
    private val rows = listOf(7, 5, 1, 2, 8, 10).map { EpisodeWatch(1, 1, it, true, 100) } +
        EpisodeWatch(1, 1, 3, false, 200) + EpisodeWatch(1, 2, 4, true, 300) +
        EpisodeWatch(2, 1, 6, true, 400)
    private val episodes = (1..10).map { EpisodeInfo(it, 1, "Title $it", overview = "Story $it") } +
        EpisodeInfo(2, 2, "Other season")
    private val notes = (1..10).map { EpisodeNoteEntity(1, 1, it, "Note $it") } +
        EpisodeNoteEntity(1, 2, 5, "Other season") + EpisodeNoteEntity(2, 1, 2, "Other show")

    private val entry = EntryEntity(id = 1, dedupeKey = "a", title = "A")

    private fun recap(season: Int, target: Int?, limit: Int, records: List<EpisodeWatch> = rows): List<RecapItem> =
        recapItems(1, season, entry.watchFor(season, records.filter { it.entryId == entry.id }),
            recapThrough(target, null), episodes, notes, limit)

    @Test
    fun filtersBeforeLimitingAndJoiningContent() {
        val all = recap(1, 8, Int.MAX_VALUE)
        assertEquals(listOf(1, 2, 5, 7), all.map { it.number })
        assertEquals(listOf("Note 1", "Note 2", "Note 5", "Note 7"), all.map { it.note })
        assertEquals("Title 2", all[1].episode?.title)
        assertEquals(all.takeLast(1), recap(1, 8, 1))
        assertEquals(all.takeLast(3), recap(1, 8, 3))
        assertTrue(recap(1, 1, 3).isEmpty())
        assertTrue(recap(-1, 8, 3).isEmpty())
    }

    @Test
    fun importedProgressCountsAndCurrentEpisodeStaysOut() {
        val progress = entry.copy(currentEpisode = 12)
        val watch = progress.watchFor(1, listOf(EpisodeWatch(1, 1, 12, true, 100)))
        val previous = recapItems(1, 1, watch, recapThrough(12, null), episodes, notes, 3)
        val whole = recapItems(1, 1, watch, recapThrough(null, 12), episodes, notes, 5)
        assertEquals(listOf(9, 10, 11), previous.map { it.number })
        assertEquals(listOf(8, 9, 10, 11, 12), whole.map { it.number })
    }

    @Test
    fun cancelledMarksLeaveGapsAndMissingMetadataDoesNotHideNotes() {
        val progress = entry.copy(currentEpisode = 7)
        val watch = progress.watchFor(1, listOf(EpisodeWatch(1, 1, 7, false, 100)))
        val offline = recapItems(1, 1, watch, recapThrough(8, null), emptyList(), notes, 3)
        assertEquals(listOf(4, 5, 6), offline.map { it.number })
        assertNull(offline.last().episode)
        assertEquals("Note 6", offline.last().note)
    }

    @Test
    fun specialsIncludeEarlierWatchedEpisodesOnly() {
        val records = listOf(1, 2, 3, 4).map { EpisodeWatch(1, 0, it, true, 100) } +
            EpisodeWatch(1, 1, 5, true, 100)
        assertEquals(listOf(1, 2), recap(0, 3, 5, records).map { it.number })
        assertEquals(listOf(1, 2, 3, 4), recap(0, null, 5, records).map { it.number })
    }

    @Test
    fun resumeSkipsWatchedEpisodesAndStopsAtSeasonEnd() {
        val watch = SeasonWatch(2, mapOf(5 to true, 7 to true, 9 to true))
        assertEquals(8, resumeNumber(watch, 7, 10))
        assertEquals(6, resumeNumber(watch, 5, 10))
        assertEquals(10, resumeNumber(watch, 8, null))
        assertNull(resumeNumber(watch, 7, 7))
        assertNull(resumeNumber(watch, Int.MAX_VALUE, null))
    }

    @Test
    fun journalSearchAndOrderingUseRealNoteContentAndDates() {
        val old = JournalNote(LibraryNote(1, "A", 0, 0, "Earlier"), null)
        val recent = JournalNote(LibraryNote(2, "B", 1, 2, "**Garden**", editedAt = 100), episodes[1])
        assertEquals(listOf(recent, old), listOf(old, recent).sortedWith(journalOrder(true)))
        assertEquals(listOf(old, recent), listOf(recent, old).sortedWith(journalOrder(false)))
        assertTrue(recent.matches("title 2"))
        assertTrue(recent.matches("garden"))
        assertEquals("Garden", recent.excerpt)
        assertNull(old.date)
    }
}
