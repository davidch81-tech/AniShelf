package dev.davidhua.anishelf.data

import java.io.ByteArrayOutputStream
import kotlinx.serialization.Serializable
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

    @Test fun watchedCountUsesTheKnownSeasonBoundWithoutChangingStoredMarks() {
        val watch = SeasonWatch(14, mapOf(3 to false, 18 to true, 30 to true))
        assertEquals(14, watch.countInSeason(23))
        assertEquals("累计已看14/23集", watchedTotalLabel(watch.countInSeason(23), 23))
        assertEquals(15, watch.countInSeason(null))
        assertEquals(15, watch.countInSeason(0))
        assertTrue(watch.watched(30))
    }

    @Test fun displayTotalUsesSeasonMetadataBeforeAnyLegacyTotal() {
        val standalone = entry.copy(animeType = "season", seasonNumber = 2, totalEpisodes = 23,
            seasonsJson = """[{"seasonNumber":2,"name":"S2","episodeCount":0}]""")
        assertEquals(23, standalone.displaySeasonEpisodeCount(2))
        assertNull(standalone.displaySeasonEpisodeCount(1))
        assertEquals(25, standalone.copy(
            seasonsJson = """[{"seasonNumber":2,"name":"S2","episodeCount":25}]""",
        ).displaySeasonEpisodeCount(2))

        val series = entry.copy(totalEpisodes = 40)
        assertEquals(40, series.displaySeasonEpisodeCount(1))
        assertNull(series.copy(
            seasonsJson = """[{"seasonNumber":1,"name":"S1","episodeCount":0},
                {"seasonNumber":2,"name":"S2","episodeCount":17}]""",
        ).displaySeasonEpisodeCount(1))
        assertNull(series.copy(seasonProgressJson = """{"2":3}""").displaySeasonEpisodeCount(1))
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
        assertEquals(listOf(9), valid.filter { it.after.number <= 35 }.map { it.after.number })
        assertTrue(valid.none { it.previouslyWatched })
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

    @Test fun legacyBackupRestoresMainAndOtherSeasonPrefixesWithoutWatchRows() {
        val backup = Json.decodeFromString<ExportEntry>(
            """{"title":"Series","androidCurrentEpisode":5,"androidSeasonProgress":{"0":1,"2":3}}""",
        )
        val restored = backup.applyWatchBaseline(entry)
        assertEquals(5, restored.watchFor(1, emptyList()).count)
        assertEquals(3, restored.watchFor(2, emptyList()).count)
        assertEquals(1, restored.watchFor(0, emptyList()).count)
    }

    @Test fun jsonUsesCompatiblePrefixesWhileCurrentRestoreKeepsGapsAndSparseMarks() {
        val previous = entry.copy(currentEpisode = 5, seasonProgressJson = """{"0":1,"2":4}""")
        val records = listOf(
            EpisodeWatch(entry.id, 1, 2, false, 20),
            EpisodeWatch(entry.id, 1, 8, true, 21),
            EpisodeWatch(entry.id, 2, 1, false, 22),
        )
        val payload = ExportEntry(title = entry.title).withEpisodeWatch(previous, records)
        val output = ByteArrayOutputStream()
        LibraryFileExport.write(LibraryExportFormat.JsonFile, AniShelfExport(entries = listOf(payload)), output)
        val json = Json { ignoreUnknownKeys = true }
        val text = output.toString("UTF-8")

        val legacy = json.decodeFromString<LegacyExport>(text).entries.single()
        assertEquals(1, legacy.androidCurrentEpisode)
        assertEquals(mapOf(0 to 1, 1 to 1, 2 to 0), legacy.androidSeasonProgress)
        val full = json.decodeFromString<AniShelfExport>(text).entries.single()
        assertEquals(legacy.androidSeasonProgress, full.seasonWatches().mapValues { it.value.continuous() })

        val imported = full.applyWatchBaseline(entry)
        val importedMarks = full.watchChanges(entry.id, emptyList())
        assertEquals(listOf(1, 3, 4, 5, 8), (1..9).filter(imported.watchFor(1, importedMarks)::watched))
        assertEquals(listOf(2, 3, 4), (1..5).filter(imported.watchFor(2, importedMarks)::watched))
    }

    @Test fun mergingSparseBackupPreservesLocalLegacyProgressInUnspecifiedSeasons() {
        val local = entry.copy(currentEpisode = 5, seasonProgressJson = """{"2":4}""")
        val sourceMarks = listOf(EpisodeWatch(entry.id, 1, 8, true, 10))
        val backup = ExportEntry(title = entry.title).withEpisodeWatch(entry, sourceMarks)
        assertEquals(0, backup.androidCurrentEpisode)
        val restored = backup.applyWatchBaseline(local)
        val rows = backup.watchChanges(local.id, emptyList())
        assertEquals(listOf(1, 2, 3, 4, 5, 8), (1..9).filter(restored.watchFor(1, rows)::watched))
        assertEquals(4, restored.watchFor(2, rows).count)
    }

    @Test fun appleRoundTripDoesNotReplaceLocalProgressWithItsContinuousProjection() {
        val source = entry.copy(currentEpisode = 5, seasonProgressJson = """{"2":3}""")
        val rows = listOf(
            EpisodeWatch(source.id, 1, 2, false, 20),
            EpisodeWatch(source.id, 1, 8, true, 21),
        )
        val android = ExportEntry(title = source.title).withEpisodeWatch(source, rows)
        // These are the values written to the Apple store and read back without AndroidLibrary.json.
        val applePrefixes = android.seasonWatches().mapValues { it.value.continuous() }
        val apple = ExportEntry(title = source.title, androidCurrentEpisode = 1, androidSeasonProgress = applePrefixes)
        assertEquals(mapOf(1 to 1, 2 to 3), applePrefixes)

        val restored = apple.mergeWatchTracking(source, rows, appleWatchProjection = true)
        assertTrue(apple.watchChanges(source.id, rows).isEmpty())
        assertEquals(listOf(1, 3, 4, 5, 8), (1..9).filter(restored.watchFor(1, rows)::watched))
        assertEquals(3, restored.watchFor(2, rows).count)

        val emptyRestore = apple.mergeWatchTracking(entry, emptyList(), appleWatchProjection = true)
        assertEquals(1, emptyRestore.watchFor(1, emptyList()).count)
        val appleWithMoreProgress = apple.copy(androidSeasonProgress = applePrefixes + (2 to 4))
        assertEquals(4, appleWithMoreProgress.mergeWatchTracking(source, rows, appleWatchProjection = true)
            .watchFor(2, rows).count)
    }

    @Test fun replayBeforeUndoPreservesLocalWatchStatusDatesAndRewatchState() {
        val watching = entry.copy(watchStatus = WatchStatus.WATCHING.raw, dateStarted = "2026-12-01",
            isRewatching = true, rewatchCount = 1)
        val edit = watchEdits(watching, 1, setOf(8), true, emptyList(), 20).single()
        val before = ExportEntry(title = entry.title, watchStatus = watching.watchStatus,
            dateStarted = watching.dateStarted, isRewatching = true, rewatchCount = 1)
            .withEpisodeWatch(watching, listOf(edit.after))
        val after = ExportEntry(title = entry.title, watchStatus = WatchStatus.PLANNED.raw, rewatchCount = 2)
            .withEpisodeWatch(entry, listOf(edit.restoredAt(21)))

        val initiallyImported = before.mergeWatchTracking(entry, emptyList(), appleWatchProjection = false)
        val firstRecords = before.watchChanges(entry.id, emptyList())
        assertEquals(WatchStatus.WATCHING.raw, initiallyImported.watchStatus)
        val afterUndo = after.mergeWatchTracking(initiallyImported, firstRecords, appleWatchProjection = false)
        val undoneRecords = after.watchChanges(entry.id, firstRecords)
        assertEquals(WatchStatus.PLANNED.raw, afterUndo.watchStatus)
        assertFalse(afterUndo.watchFor(1, undoneRecords).watched(8))

        val replay = before.mergeWatchTracking(afterUndo, undoneRecords, appleWatchProjection = false)
        assertEquals(afterUndo, replay)
        assertTrue(before.watchChanges(entry.id, undoneRecords).isEmpty())
    }

    @Test fun laterBackupAppliesUndoAcrossDevicesAndRejectsTheStaleBackup() {
        val source = entry.copy(currentEpisode = 5)
        val previous = EpisodeWatch(entry.id, 1, 3, false, 5)
        val edits = watchEdits(source, 1, setOf(3, 8), true, listOf(previous), 20) +
            watchEdits(source, 1, setOf(2), false, listOf(previous), 20)
        val beforeUndo = ExportEntry(title = entry.title).withEpisodeWatch(source, edits.map { it.after })
        val destinationId = 56L
        val imported = beforeUndo.watchChanges(destinationId, emptyList())
        val undone = edits.stillCurrent(edits.map { it.after }).map { it.restoredAt(20) }
        val afterUndo = ExportEntry(title = entry.title).withEpisodeWatch(source, undone)
        val merged = afterUndo.watchChanges(destinationId, imported)
        assertEquals(3, merged.size)
        assertTrue(merged.all { it.entryId == destinationId && it.updatedAt > 20 })
        val restored = afterUndo.applyWatchBaseline(entry.copy(id = destinationId)).watchFor(1, merged)
        assertTrue(restored.watched(2))
        assertFalse(restored.watched(3))
        assertFalse(restored.watched(8))
        assertTrue(beforeUndo.watchChanges(destinationId, merged).isEmpty())
        assertTrue(afterUndo.watchChanges(destinationId, merged).isEmpty())
    }

    @Test fun completionBecomesInvalidIfAnEpisodeIsUnmarkedOrStatusChanges() {
        val season = entry.copy(animeType = "season", seasonNumber = 1, totalEpisodes = 3,
            currentEpisode = 2, watchStatus = WatchStatus.WATCHING.raw)
        val last = watchEdits(season, 1, setOf(3), true, emptyList(), 30).single().after
        assertTrue(season.canConfirmWatchCompletion(listOf(last)))
        val gap = watchEdits(season, 1, setOf(1), false, listOf(last), 31).single().after
        assertFalse(season.canConfirmWatchCompletion(listOf(last, gap)))
        assertFalse(season.copy(watchStatus = WatchStatus.DROPPED.raw).canConfirmWatchCompletion(listOf(last)))
    }

    @Test fun refreshBypassesFullCacheAndNewSeasonTotalsInvalidateOldCache() {
        val cached = (1..11).map { EpisodeInfo(it, title = "Episode $it") }
        assertTrue(canUseSeasonCache(cached, 11, emptySet(), force = false))
        assertFalse(canUseSeasonCache(cached, 11, emptySet(), force = true))
        assertFalse(canUseSeasonCache(cached, 12, emptySet(), force = false))
        assertFalse(canUseSeasonCache(cached, null, setOf(12), force = false))
        val legacy = entry.copy(animeType = "season", seasonNumber = 1, totalEpisodes = 11, seasonsJson = null)
        val refreshed = legacy.copy(seasonsJson = """[{"seasonNumber":1,"name":"Season 1","episodeCount":12}]""")
        assertTrue(canUseSeasonCache(cached, legacy.expectedEpisodeCount(1), emptySet(), force = false))
        assertFalse(canUseSeasonCache(cached, refreshed.expectedEpisodeCount(1), emptySet(), force = false))
        val placeholder = refreshed.copy(seasonsJson = """[{"seasonNumber":1,"name":"Season 1","episodeCount":0}]""")
        assertEquals(11, placeholder.expectedEpisodeCount(1))
    }

    @Serializable
    private data class LegacyExport(val entries: List<LegacyEntry>)

    @Serializable
    private data class LegacyEntry(val androidCurrentEpisode: Int?, val androidSeasonProgress: Map<Int, Int>?)
}
