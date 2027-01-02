package dev.davidhua.anishelf.data

import androidx.room.Room
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.ui.SearchInput
import dev.davidhua.anishelf.ui.SearchLanguage
import dev.davidhua.anishelf.ui.SearchMode
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SeasonRepairTest {
    private val app get() = RuntimeEnvironment.getApplication() as AniShelfApp
    private val db by lazy { Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build() }
    private val dao get() = db.entryDao()
    private val repo by lazy { LibraryRepository(db, app.container.tmdb) }
    private val source = ExportEntry(
        title = "第 1 季", parentSeriesTitle = "Owner", animeType = "season", seasonNumber = 1,
        releaseYear = 2024, releaseDate = "2024-01-01", originalUtcDay = "2023-12-31",
        tmdbId = 101, tmdbSeasonId = 901, totalEpisodes = 12, dateSaved = "2025-01-01T01:02:03.120Z",
    )
    private val other = source.copy(
        parentSeriesTitle = "Other", tmdbId = 102, tmdbSeasonId = 902,
        androidCurrentEpisode = 13, totalEpisodes = 25, categoryNames = listOf("Old"),
        notes = "Original", favorite = true, bookmarkedEpisodes = listOf(ExportAnchor(1, 3)),
        episodeNotes = listOf(ExportEpisodeNote(ExportAnchor(1, 3), "Old note")),
    )
    private val payload = AniShelfExport(entries = listOf(other, source), appleWatchProjection = true)
    private val owner = EntryEntity(
        title = source.title, parentTitle = source.parentSeriesTitle, animeType = "season", seasonNumber = 1,
        dedupeKey = "season:1:第1季", year = 2023, releaseDate = "2023-12-31",
        tmdbId = 101, tmdbSeasonId = 901, totalEpisodes = 12, currentEpisode = 13,
        dateSaved = source.dateSaved, seasonProgressJson = """{"1":13,"2":6}""",
        notes = "New ![pic](anishelf-image:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa)", notesEditedAt = 100,
        score = 9.5, favorite = true, watchStatus = "watching", airReminder = true,
    )

    @After fun close() = db.close()

    @Test fun displayUsesSeriesWithoutChangingIdentity() {
        assertEquals("Owner 第1季", owner.displayTitle)
        assertEquals("Owner 第1季", owner.copy(title = "第一季").displayTitle)
        assertEquals("Owner 第1季", owner.copy(title = "Season 1").displayTitle)
        assertEquals("Owner · 篇章", owner.copy(title = "篇章").displayTitle)
        assertEquals("Owner 第1季", owner.copy(title = "Owner 第1季").displayTitle)
        assertTrue(SearchInput(SearchMode.LIBRARY, SearchLanguage.CHINESE, "Owner 第1季").matches(owner))
        assertEquals(owner.title, owner.copy(parentTitle = null).displayTitle)
        assertEquals("第 1 季", owner.title)
        assertEquals("2024-01-01", applePremiereDay(Instant.parse("2023-12-31T16:00:00Z")))
        assertEquals("2023-12-31", applePremiereDay(Instant.parse("2023-12-31T00:00:00Z")))
    }

    @Test fun preservesLocalEditsRecoversOnlyMissingAndRevertsAtomically() = runBlocking {
        val id = dao.insert(owner)
        val unrelated = dao.insert(EntryEntity(title = "New", dedupeKey = "new", notes = "Keep"))
        val category = db.categoryDao().insert(CategoryEntity(name = "New"))
        db.categoryDao().addRef(EntryCategoryCrossRef(id, category))
        val marks = setOf(EpisodeWatch(id, 1, 4, false, 11), EpisodeWatch(id, 1, 7, true, 12))
        db.episodeWatchDao().put(marks.toList())
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(id, 1, 8))
        db.episodeNoteDao().writeNote(id, 1, 8, "new note", 123L)
        val original = dao.getAllOnce()
        val plan = repo.previewSeasonRepair(payload)
        assertEquals(original, dao.getAllOnce())
        assertEquals(3, plan.choices.size)
        repo.applySeasonRepair(plan, plan.choices.indices.toSet())
        val updated = dao.getById(id)!!
        assertEquals(owner.copy(id = id, releaseDate = "2024-01-01", year = 2024,
            currentEpisode = 0, seasonProgressJson = """{"1":0,"2":6}"""), updated)
        assertEquals(marks, db.episodeWatchDao().records(id).toSet())
        assertEquals(1, updated.watchFor(1, marks.toList()).count)
        assertEquals(listOf(category), db.categoryDao().idsForEntry(id))
        assertEquals("new note", db.episodeNoteDao().getFor(id).single().text)
        assertTrue(db.episodeFavoriteDao().isFavorite(id, 1, 8))
        val restored = dao.findSeason(102, 1)!!
        assertEquals("Original", restored.notes)
        assertTrue(restored.favorite)
        assertEquals(13, restored.currentEpisode)
        assertEquals("Old note", db.episodeNoteDao().getFor(restored.id).single().text)
        assertTrue(db.episodeFavoriteDao().isFavorite(restored.id, 1, 3))
        assertEquals("Keep", dao.getById(unrelated)?.notes)
        assertTrue(repo.previewSeasonRepair(payload).choices.isEmpty())
        assertTrue(runCatching { repo.applySeasonRepair(plan, setOf(0)) }.isFailure)
        repo.undoSeasonRepair()
        assertEquals(original, dao.getAllOnce())
        assertEquals(listOf("New"), db.categoryDao().getAll().map { it.name })
    }

    @Test fun progressIsOptionalAndUndoCannotDiscardLaterNotes() = runBlocking {
        val id = dao.insert(owner)
        val plan = repo.previewSeasonRepair(payload)
        repo.applySeasonRepair(plan, setOf(plan.choices.indexOfFirst { it.insertion }))
        assertEquals(owner.copy(id = id), dao.getById(id))
        val restored = dao.findSeason(102, 1)!!
        repo.saveEpisodeNote(restored.id, 1, 5, "Later")
        assertTrue(runCatching { repo.undoSeasonRepair() }.isFailure)
        assertTrue(db.episodeNoteDao().hasNote(restored.id, 1, 5))
        assertEquals(2, repo.count())
    }

    @Test fun stalePreviewAndConflictingBackupCannotOverwriteAnything() = runBlocking {
        val id = dao.insert(owner)
        val plan = repo.previewSeasonRepair(payload)
        repo.saveNotes(id, "Latest")
        assertTrue(runCatching { repo.applySeasonRepair(plan, plan.choices.indices.toSet()) }.isFailure)
        assertEquals(1, repo.count())
        assertEquals("Latest", dao.getById(id)?.notes)
        val bad = payload.copy(entries = listOf(source, other.copy(tmdbSeasonId = 901)))
        assertFalse(repo.previewSeasonRepair(bad).choices.any { it.insertion })
        assertFalse(repo.previewSeasonRepair(payload.copy(entries = listOf(source))).choices.any { it.progress != null })
    }

    @Test fun searchDayCorrectionRequiresMatchingSeasonAndRechecksCurrentGroup() = runBlocking {
        val id = dao.insert(owner)
        val original = listOf(dao.getById(id)!!)
        val season = SeasonSummary(1, "S1", 12, tmdbSeasonId = 901, airDate = "2024-01-01")
        val parent = WorkIdentity(101, "tv", "series", releaseDate = season.airDate, seasons = listOf(season))
        assertFalse(parent.acceptsCollection(original))
        assertNull(parent.copy(seasons = listOf(season.copy(tmdbSeasonId = 902))).correctedSeasonGroup(original))
        assertNull(parent.copy(seasons = listOf(season.copy(airDate = "2024-01-02"))).correctedSeasonGroup(original))
        repo.saveNotes(id, "Changed while open")
        repo.correctSeasonDates(parent, original)
        val updated = dao.getById(id)!!
        assertEquals("Changed while open", updated.notes)
        assertTrue(parent.acceptsCollection(listOf(updated), 1))
        assertTrue(runCatching { repo.correctSeasonDates(parent, original) }.isFailure)
        assertEquals(13, updated.currentEpisode)
    }

    @Test fun allowCoexistingWholeOnlyIfBothWereInOriginalArchive() = runBlocking {
        dao.insert(owner)
        val whole = EntryEntity(title = "Other", dedupeKey = "series:0:other", tmdbId = 102,
            dateSaved = other.dateSaved, year = 2023, releaseDate = "2023-12-31", notes = "Keep")
        val id = dao.insert(whole)
        assertFalse(repo.previewSeasonRepair(payload).choices.any { it.insertion })
        val parent = other.copy(title = "Other", parentSeriesTitle = null, animeType = "series",
            seasonNumber = null, tmdbSeasonId = null)
        val plan = repo.previewSeasonRepair(payload.copy(entries = payload.entries + parent))
        repo.applySeasonRepair(plan, plan.choices.indices.toSet())
        assertEquals(whole.copy(id = id, releaseDate = "2024-01-01", year = 2024), dao.getById(id))
        assertEquals(13, dao.findSeason(102, 1)?.currentEpisode)
        repo.undoSeasonRepair()
        assertEquals(whole.copy(id = id), dao.getById(id))
    }

    @Test fun jsonCanRestoreAnUnlinkedSeasonWithoutAssigningAnUnverifiedId() = runBlocking {
        val existing = owner.copy(tmdbId = null, tmdbSeasonId = null)
        val id = dao.insert(existing)
        val json = AniShelfExport(entries = payload.entries.map {
            it.copy(tmdbId = null, tmdbSeasonId = null, originalUtcDay = null, releaseYear = 2023,
                releaseDate = "2023-12-31", androidCurrentEpisode = null)
        })
        val plan = repo.previewSeasonRepair(json)
        assertTrue(plan.choices.single().insertion)
        repo.applySeasonRepair(plan, setOf(0))
        assertEquals(existing.copy(id = id), dao.getById(id))
        val restored = dao.getAllOnce().single { it.id != id }
        assertNull(restored.tmdbId)
        assertEquals("Other 第1季", restored.displayTitle)
        assertTrue(repo.previewSeasonRepair(json).choices.isEmpty())
    }

    @Test fun failedInsertRollsBackIncludingNewCategories() = runBlocking {
        dao.insert(owner)
        val before = dao.getAllOnce()
        val repair = SeasonRepair(db)
        val plan = repair.preview(payload)
        val result = runCatching {
            repair.apply(plan, plan.choices.indices.toSet()) {
                db.categoryDao().insert(CategoryEntity(name = "Temporary"))
                dao.insert(EntryEntity(title = "Temporary", dedupeKey = "temp"))
                error("Insertion interrupted")
            }
        }
        assertEquals("Insertion interrupted", result.exceptionOrNull()?.message)
        assertEquals(before, dao.getAllOnce())
        assertTrue(db.categoryDao().getAll().isEmpty())
        assertFalse(repair.canUndo.value)
    }

    @Test fun appleProgressExtendsMatchingSeriesAndKeepsOverridesAndLongerLocalProgress() = runBlocking {
        val existing = EntryEntity(title = "Show", dedupeKey = "existing", tmdbId = 99,
            currentEpisode = 2, seasonProgressJson = """{"1":2,"2":8}""", notes = "Local",
            watchStatus = "watching", favorite = true, releaseDate = "2023-01-01")
        val id = dao.insert(existing)
        val marks = listOf(EpisodeWatch(id, 1, 3, false, 15), EpisodeWatch(id, 1, 14, true, 16))
        db.episodeWatchDao().put(marks)
        val entry = ExportEntry(title = "Show", tmdbId = 99, releaseDate = "2023-01-01",
            watchStatus = "watched", androidSeasonProgress = mapOf(1 to 12, 2 to 5, 3 to 4))
        val data = AniShelfExport(appleWatchProjection = true, entries = listOf(entry))
        val plan = repo.previewAppleProgress(data)
        assertEquals(1, plan.choices.size)
        assertEquals(existing.copy(id = id), dao.getById(id))
        repo.applySeasonRepair(plan, setOf(0))
        val result = dao.getById(id)!!
        assertEquals(mapOf(1 to 12, 2 to 8, 3 to 4), MetadataCodec.seasonProgress(result))
        assertEquals(12, result.currentEpisode)
        assertEquals(existing.copy(id = id), result.copy(currentEpisode = 2, seasonProgressJson = existing.seasonProgressJson))
        val watched = result.watchFor(1, db.episodeWatchDao().records(id))
        assertFalse(watched.watched(3))
        assertTrue(watched.watched(12))
        assertTrue(watched.watched(14))
        assertTrue(repo.previewAppleProgress(data).choices.isEmpty())
        repo.undoSeasonRepair()
        assertEquals(existing.copy(id = id), dao.getById(id))
        assertEquals(marks.toSet(), db.episodeWatchDao().records(id).toSet())
    }

    @Test fun oldJsonUsesSaveTimeAndDateAndRejectsAmbiguousOrDifferentRewatch() = runBlocking {
        val local = owner.copy(tmdbId = null, tmdbSeasonId = null, currentEpisode = null, seasonProgressJson = null)
        val id = dao.insert(local)
        val apple = source.copy(androidSeasonProgress = mapOf(1 to 7))
        fun data(item: ExportEntry) = AniShelfExport(appleWatchProjection = true, entries = listOf(item))
        assertTrue(repo.previewAppleProgress(data(apple.copy(dateSaved = null))).choices.isEmpty())
        assertTrue(repo.previewAppleProgress(data(apple.copy(rewatchCount = 2))).choices.isEmpty())
        assertTrue(repo.previewAppleProgress(data(apple.copy(releaseDate = "2024-03-01", originalUtcDay = null))).choices.isEmpty())
        val plan = repo.previewAppleProgress(data(apple))
        assertEquals(1, plan.choices.size)
        dao.insert(local.copy(dedupeKey = "duplicate"))
        assertTrue(repo.previewAppleProgress(data(apple)).choices.isEmpty())
        assertTrue(runCatching { repo.applySeasonRepair(plan, setOf(0)) }.isFailure)
        assertNull(dao.getById(id)?.currentEpisode)
    }

    @Test fun newAppleJsonImportsSeasonPrefixesAndStatusAloneDoesNotCreateMarks() = runBlocking {
        val text = """{"entries":[{"title":"Second","animeType":"season","seasonNumber":2,
            "parentSeriesTitle":"Example","watchStatus":"watching","episodeProgress":{"2":12}},
            {"title":"Status only","animeType":"series","watchStatus":"watched"}]}"""
        repo.importExport(text)
        val second = dao.getAllOnce().single { it.title == "Second" }
        assertEquals(12, second.progressForSeason(2))
        assertEquals(0, second.progressForSeason(1))
        assertEquals(0, dao.getAllOnce().single { it.title == "Status only" }.progressForSeason(1))
        repo.importExport(text)
        assertEquals(2, repo.count())
    }

    @Test fun changedTranslationRequiresMatchingIndependentTimestampsAndConfirmation() = runBlocking {
        val row = EntryEntity(title = "New title", dedupeKey = "unlinked", dateSaved = "2026-01-01T00:10:00Z",
            releaseDate = "2025-12-01", dateStarted = "2026-02-07T00:00:00Z")
        dao.insert(row)
        val saved = ExportEntry(title = "Old title", dateSaved = row.dateSaved, releaseDate = row.releaseDate,
            tmdbId = 200, androidSeasonProgress = mapOf(1 to 4))
        val data = AniShelfExport(appleWatchProjection = true, entries = listOf(saved))
        assertTrue(repo.previewAppleProgress(data).choices.isEmpty())
        val localized = saved.copy(dateStarted = row.dateStarted)
        val matched = repo.previewAppleProgress(data.copy(entries = listOf(localized))).choices.single()
        assertTrue(matched.confirmTitle)
        assertEquals(row.title, matched.corrected?.title)
        assertEquals(4, matched.corrected?.currentEpisode)
    }

    @Test fun archiveReplayAfterProgressRepairPreservesOriginalRowAndImportsNewWorks() = runBlocking {
        val legacy = ExportEntry(title = "Series", dateSaved = "2025-11-20T09:00:00Z",
            releaseDate = "2025-10-01", watchStatus = "watching")
        repo.importLibrary(AniShelfExport(entries = listOf(legacy)))
        val id = dao.getAllOnce().single().id
        dao.update(dao.getById(id)!!.copy(favorite = true, notes = "Local review", notesEditedAt = 123))
        val category = db.categoryDao().insert(CategoryEntity(name = "Current list"))
        db.categoryDao().addRef(EntryCategoryCrossRef(id, category))
        val marks = setOf(EpisodeWatch(id, 1, 2, false, 25), EpisodeWatch(id, 1, 17, true, 30))
        db.episodeWatchDao().put(marks.toList())
        db.episodeNoteDao().writeNote(id, 1, 2, "Local episode note", 123)
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(id, 1, 2))
        val apple = legacy.copy(tmdbId = 100, dateSaved = "2025-11-20T09:00:00.120Z",
            watchStatus = "watched", notes = "Old review", categoryNames = listOf("Old list"),
            androidSeasonProgress = mapOf(1 to 12))
        val archive = AniShelfExport(appleWatchProjection = true, entries = listOf(apple))
        val plan = repo.previewAppleProgress(archive)
        repo.applySeasonRepair(plan, setOf(0))
        val before = dao.getById(id)!!
        assertEquals(12, before.progressForSeason(1))
        assertTrue(repo.previewSeasonRepair(archive).choices.isEmpty())
        assertTrue(repo.previewAppleProgress(archive).choices.isEmpty())

        val mixed = archive.copy(entries = listOf(apple, legacy.copy(title = "Second work", tmdbId = 101)))
        repeat(2) {
            val summary = repo.importLibrary(mixed)
            assertEquals(1, summary.preservedAppleEntries)
            assertEquals(1, summary.imported)
        }
        assertEquals(2, repo.count())
        assertEquals(before, dao.getById(id))
        assertEquals(marks, db.episodeWatchDao().records(id).toSet())
        assertEquals("Local episode note", db.episodeNoteDao().getFor(id).single().text)
        assertTrue(db.episodeFavoriteDao().isFavorite(id, 1, 2))
        assertEquals(listOf(category), db.categoryDao().idsForEntry(id))
        assertEquals(listOf("Current list"), db.categoryDao().getAll().map { it.name })
    }

    @Test fun archiveReplaySkipsAmbiguousLegacyOwnersAndDoesNotMatchByTitleAlone() = runBlocking {
        val legacy = EntryEntity(title = "Series", releaseDate = "2025-10-01",
            dateSaved = "2025-11-20T09:00:00Z", dedupeKey = "old-1", notes = "First")
        val first = dao.insert(legacy)
        val second = dao.insert(legacy.copy(dedupeKey = "old-2", notes = "Second"))
        val input = ExportEntry(title = legacy.title, releaseDate = legacy.releaseDate,
            dateSaved = legacy.dateSaved, tmdbId = 100)
        val archive = AniShelfExport(appleWatchProjection = true, entries = listOf(input))
        val summary = repo.importLibrary(archive)
        assertEquals(1, summary.ambiguousAppleEntries)
        assertEquals(0, summary.imported)
        assertEquals(2, repo.count())
        assertEquals(legacy.copy(id = first), dao.getById(first))
        assertEquals(legacy.copy(id = second, dedupeKey = "old-2", notes = "Second"), dao.getById(second))

        repo.importLibrary(archive.copy(entries = listOf(input.copy(dateSaved = "2025-11-21T09:00:00Z"))))
        assertEquals(3, repo.count())
    }

    @Test fun archiveReplayFlagsPossibleDuplicateWithoutAPremiereDate() = runBlocking {
        val legacy = EntryEntity(title = "Undated", dateSaved = "2025-11-20T09:00:00Z", dedupeKey = "undated")
        val id = dao.insert(legacy)
        val source = ExportEntry(title = legacy.title, dateSaved = legacy.dateSaved, tmdbId = 100)
        val archive = AniShelfExport(appleWatchProjection = true, entries = listOf(source))
        val summary = repo.importLibrary(archive)
        assertEquals(0, summary.imported)
        assertEquals(1, summary.ambiguousAppleEntries)
        assertEquals(listOf(legacy.copy(id = id)), dao.getAllOnce())
    }

    @Test fun archiveReplayFlagsConflictingSnapshotsWithTheSameUniqueSaveTime() = runBlocking {
        val local = EntryEntity(title = "New match", dateSaved = "2025-11-20T09:00:00Z",
            releaseDate = "2025-10-01", dedupeKey = "new-match")
        val id = dao.insert(local)
        val archived = ExportEntry(title = "Previous match", dateSaved = local.dateSaved,
            releaseDate = "2020-10-01", tmdbId = 100)
        val summary = repo.importLibrary(AniShelfExport(appleWatchProjection = true, entries = listOf(archived)))
        assertEquals(1, summary.ambiguousAppleEntries)
        assertEquals(listOf(local.copy(id = id)), dao.getAllOnce())
    }
}
