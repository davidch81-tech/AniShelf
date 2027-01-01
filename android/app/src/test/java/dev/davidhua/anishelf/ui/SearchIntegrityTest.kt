package dev.davidhua.anishelf.ui

import android.app.AlarmManager
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.*
import dev.davidhua.anishelf.reminder.ReminderScheduler
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchIntegrityTest {
    private val app get() = RuntimeEnvironment.getApplication() as AniShelfApp
    private val db get() = app.container.db
    private val dao get() = db.entryDao()
    private val repository get() = app.container.repository
    private val hit = SearchHit(98001, "tv", "Edition", null, 2024, "/series", 0.0)
    private val catalog = (1..3).map { SeasonSummary(it, "Season $it", 12, "/s$it", 40 + it) }

    private fun remoteParent(seasons: List<SeasonSummary> = catalog) =
        hit.workIdentity().copy(releaseDate = "2024-01-01", seasons = seasons)

    private lateinit var initialIds: Set<Long>

    @Before fun rememberExistingEntries() = runBlocking {
        initialIds = dao.getAllOnce().map { it.id }.toSet()
    }

    @After fun clearFixtures() = runBlocking {
        repository.deleteEntries(dao.getAllOnce().map { it.id }.filterNot { it in initialIds })
    }

    @Test fun removingOneSeasonMovesOtherSeasonDataWithoutCollectingCachedNeighbors() = runBlocking {
        val first = repository.addFromSearch(hit, catalog[0])
        val second = repository.addFromSearch(hit, catalog[1])
        dao.update(dao.getById(first)!!.copy(
            notes = "Only S1", seasonProgressJson = """{"2":3}""",
            episodesJson = Json.encodeToString(listOf(EpisodeInfo(1, 3, "Preloaded"))),
        ))
        db.episodeWatchDao().put(listOf(EpisodeWatch(first, 2, 2, false, 20), EpisodeWatch(first, 2, 5, true, 20)))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(first, 2, 5))
        db.episodeNoteDao().upsertAll(listOf(
            EpisodeNoteEntity(first, 2, 5, "Second", 20), EpisodeNoteEntity(first, 2, 6, "Older", 10),
            EpisodeNoteEntity(first, 0, 1, "Special", 10), EpisodeNoteEntity(first, 0, 0, "Work note", 10),
        ))
        db.episodeNoteDao().upsertAll(listOf(EpisodeNoteEntity(second, 2, 6, "Newer", 20)))
        repository.removeSearchSeason(remoteParent(), 1, dao.seriesEntries(hit.tmdbId))
        val remaining = dao.seriesEntries(hit.tmdbId).associateBy { it.seasonNumber }
        assertEquals(setOf(0, 2), remaining.keys)
        assertEquals(second, remaining.getValue(2).id)
        assertEquals(3, remaining.getValue(2).progressForSeason(2))
        assertEquals(mapOf(2 to false, 5 to true), db.episodeWatchDao().records(second).associate { it.number to it.watched })
        assertTrue(db.episodeFavoriteDao().isFavorite(second, 2, 5))
        assertEquals(setOf("Second", "Newer"), db.episodeNoteDao().getFor(second).map { it.text }.toSet())
        assertEquals("Special", db.episodeNoteDao().getFor(remaining.getValue(0).id).single().text)
        assertTrue(remaining.values.all { it.notes.isEmpty() })
    }

    @Test fun retainedSeasonIsSelectableEvenWhenOriginalCacheIsStale() = runBlocking {
        val id = repository.addFromSearch(hit)
        val stale = Json.encodeToString(catalog.take(1))
        dao.update(dao.getById(id)!!.copy(seasonsJson = stale))
        repository.removeSearchSeason(remoteParent(catalog.take(2)), 1, dao.seriesEntries(hit.tmdbId))
        val second = dao.seriesEntries(hit.tmdbId).single()
        assertEquals(2, second.seasonNumber)
        assertTrue(MetadataCodec.seasons(second).any { it.seasonNumber == 2 })
        assertEquals(12, episodeSeasons(second.copy(seasonsJson = stale), emptyList()).single { it.seasonNumber == 2 }.episodeCount)
    }

    @Test fun splitReplacesTheAlarmWithTheRetainedSeasonIdAndLeadTime() = runBlocking {
        val time = System.currentTimeMillis() + 86_400_000L
        val date = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val id = repository.addFromSearch(hit)
        val airing = AiringEpisode(time, 2, 3, "Premiere", date)
        dao.update(dao.getById(id)!!.copy(
            airReminder = true, airReminderLeadMinutes = 7, nextAirAtMillis = time,
            nextAirSeason = 2, nextAirEpisode = 3, nextAirDate = date,
            upcomingAirJson = AiringCodec.encode(listOf(airing.copy(season = 1), airing)),
        ))
        val manager = shadowOf(app.getSystemService(AlarmManager::class.java)!!)
        fun alarms() = manager.scheduledAlarms.associate {
            shadowOf(it.operation).savedIntent.getLongExtra(ReminderScheduler.EXTRA_ENTRY_ID, -1) to it.triggerAtMs
        }
        val prefs = app.container.prefs
        val previous = prefs.remindersEnabled
        try {
            prefs.remindersEnabled = true
            ReminderScheduler.reschedule(app)
            assertEquals(time - 420_000L, alarms()[id])
            repository.removeSearchSeason(remoteParent(catalog.take(2)), 1, dao.seriesEntries(hit.tmdbId))
            val second = dao.seriesEntries(hit.tmdbId).single()
            assertEquals(listOf(airing), AiringCodec.decode(second.upcomingAirJson))
            assertEquals(time, second.confirmedAlarmPremiere(LocalDate.now())?.atMillis)
            assertFalse(id in alarms())
            assertEquals(time - 420_000L, alarms()[second.id])
        } finally {
            prefs.remindersEnabled = previous
        }
    }

    private fun fixture(body: String): TmdbClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build()
        return TmdbClient(apiKeyProvider = { "fixture" }, http = http)
    }

    @Test fun addingASeasonUsesTheTargetPoster() = runBlocking {
        val source = repository.addFromSearch(hit.copy(year = 2020), catalog[0].copy(airDate = "2021-01-01"))
        val seed = requireNotNull(dao.getById(source)?.collectionHit())
        assertNull(seed.posterPath)
        assertNull(seed.year)
        val detail = fixture("""{"poster_path":"/series","first_air_date":"2020-01-01","seasons":[
            {"season_number":2,"poster_path":"/s2","air_date":"2023-01-01","episode_count":12}
        ]}""").tvDetails(hit.tmdbId)
        val series = seed.withTvDetails(detail)
        val second = repository.addFromSearch(series, detail.seasonsList.single())
        val whole = repository.addFromSearch(series)
        assertEquals("/s2", dao.getById(second)?.posterPath)
        assertEquals(2023, dao.getById(second)?.year)
        assertEquals("/series", dao.getById(whole)?.posterPath)
        assertEquals(2020, dao.getById(whole)?.year)
    }

    @Test fun automaticMatchRejectsAnUnrelatedRemake() = runBlocking {
        val old = dao.insert(EntryEntity(dedupeKey = "old", title = hit.title, year = 1989))
        val remote = fixture("""{"seasons":[{"season_number":3,"id":43,"air_date":"2029-01-01"}],"results":[{"id":98001,"name":"Edition","media_type":"tv","first_air_date":"2024-01-01"}]}""")
        val matching = LibraryRepository(db, remote)
        matching.enrich(old)
        assertNull(dao.getById(old)?.tmdbId)
        repository.addFromSearch(hit)
        val undated = fixture("""{"results":[{"id":98001,"name":"Edition","media_type":"tv"}]}""")
        LibraryRepository(db, undated).enrich(old)
        assertNull(dao.getById(old)?.tmdbId)
        val season = dao.insert(EntryEntity(dedupeKey = "later", title = hit.title, animeType = "season",
            seasonNumber = 3, year = 2029))
        assertTrue(matching.rematchTmdb(season))
        assertEquals(hit.tmdbId, dao.getById(season)?.tmdbId)
    }

    @Test fun conflictingBackupIdentitiesKeepBothEditionsAcrossRepeatImports() = runBlocking {
        val original = ExportEntry(title = hit.title, tmdbId = hit.tmdbId, releaseYear = 1989,
            notes = "Original", androidCurrentEpisode = 11)
        val remake = original.copy(releaseYear = 2024, notes = "Remake", androidCurrentEpisode = 2)
        for (order in listOf(listOf(original, remake), listOf(remake, original))) {
            repository.importLibrary(AniShelfExport(entries = order))
            val restored = dao.getAllOnce().filter { it.title == hit.title }
            assertEquals(2, restored.size)
            assertEquals(mapOf(1989 to ("Original" to 11), 2024 to ("Remake" to 2)),
                restored.associate { it.year to (it.notes to it.currentEpisode) })
            assertTrue(restored.count { it.tmdbId != null } <= 1)
        }
    }

    @Test fun removingAnUnlinkedSeasonPreservesOtherEditsWithoutGuessingTheEdition() = runBlocking {
        val unrelated = repository.addFromSearch(hit, catalog[1])
        val first = dao.insert(EntryEntity(dedupeKey = "local", title = hit.title, animeType = "season",
            seasonNumber = 1, seasonProgressJson = """{"2":4}""", seasonsJson = Json.encodeToString(catalog)))
        db.episodeWatchDao().put(listOf(EpisodeWatch(first, 2, 5, true, 10)))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(first, 2, 5))
        db.episodeNoteDao().upsertAll(listOf(EpisodeNoteEntity(first, 2, 5, "Offline", 20)))
        repository.removeSearchEntries(listOf(dao.getById(first)!!))
        assertNull(dao.getById(first))
        val retained = dao.getAllOnce().single { it.tmdbId == null && it.parentTitle == hit.title }
        assertEquals(2, retained.seasonNumber)
        assertEquals(4, retained.progressForSeason(2))
        assertTrue(db.episodeWatchDao().records(retained.id).single().watched)
        assertTrue(db.episodeFavoriteDao().isFavorite(retained.id, 2, 5))
        assertEquals("Offline", db.episodeNoteDao().getFor(retained.id).single().text)
        assertTrue(db.episodeNoteDao().getFor(unrelated).isEmpty())
    }

    @Test fun separateSeasonBackupsWithConflictingYearsSurviveRepeatedRestore() = runBlocking {
        val old = ExportEntry(title = hit.title, animeType = "season", seasonNumber = 2, tmdbId = hit.tmdbId,
            releaseYear = 1989, notes = "Old", androidCurrentEpisode = 8)
        val newer = old.copy(releaseYear = 2024, notes = "New", androidCurrentEpisode = 1)
        for (item in listOf(old, newer, newer, old)) {
            repository.importLibrary(AniShelfExport(entries = listOf(item)))
        }
        val rows = dao.getAllOnce().filter { it.title == hit.title }
        assertEquals(2, rows.size)
        assertEquals(mapOf(1989 to ("Old" to 8), 2024 to ("New" to 1)),
            rows.associate { it.year to (it.notes to it.currentEpisode) })
        assertEquals(1989, rows.single { it.tmdbId == hit.tmdbId }.year)
    }

    @Test fun restoreChecksSeasonIdsEvenWhenOnlyTheCachedDirectoryKnowsTheId() = runBlocking {
        val second = repository.addFromSearch(hit, catalog[1].copy(tmdbSeasonId = null))
        val saved = dao.getById(second)!!
        dao.update(saved.copy(seasonsJson = Json.encodeToString(catalog), notes = "Existing"))
        val other = ExportEntry(title = saved.title, animeType = "season", seasonNumber = 2,
            tmdbId = hit.tmdbId, tmdbSeasonId = 9902, releaseYear = saved.year, notes = "Other")
        repeat(2) { repository.importLibrary(AniShelfExport(entries = listOf(other))) }
        val exported = repository.exportLibrary(includeImages = false).entries.filter { it.title == saved.title }
        assertEquals(2, exported.size)
        assertEquals("Existing", exported.single { it.tmdbSeasonId == 42 }.notes)
        assertNull(exported.single { it.tmdbSeasonId == 9902 }.tmdbId)
    }

    @Test fun splitFillsMissingEpisodeDateBeforeSchedulingAnExistingSeason() = runBlocking {
        val time = System.currentTimeMillis() + 86_400_000L
        val date = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val whole = repository.addFromSearch(hit)
        val second = repository.addFromSearch(hit, catalog[1])
        val episode = EpisodeInfo(3, 2, "Local")
        dao.update(dao.getById(second)!!.copy(episodesJson = Json.encodeToString(listOf(episode))))
        dao.update(dao.getById(whole)!!.copy(
            airReminder = true, nextAirAtMillis = time,
            episodesJson = Json.encodeToString(listOf(episode.copy(title = "Remote", airDate = date))),
            upcomingAirJson = AiringCodec.encode(listOf(AiringEpisode(time, 2, 3, "Premiere", date))),
        ))
        repository.removeSearchSeason(remoteParent(catalog.take(2)), 1, dao.seriesEntries(hit.tmdbId))
        val retained = dao.getById(second)!!
        assertEquals(time, retained.confirmedAlarmPremiere(LocalDate.now())?.atMillis)
        assertEquals(episode.copy(airDate = date), MetadataCodec.episodes(retained).single())
    }

    @Test fun partialSeasonDirectoryPreservesOfflineFactsDuringSplit() = runBlocking {
        val whole = repository.addFromSearch(hit)
        val saved = catalog[1].copy(airDate = "2025-02-03")
        dao.update(dao.getById(whole)!!.copy(seasonsJson = Json.encodeToString(listOf(saved))))
        val remote = fixture("""{"first_air_date":"2024-01-01","number_of_seasons":2,"seasons":[{"season_number":1,"id":41,"episode_count":10}]}""")
        val refresh = LibraryRepository(db, remote)
        refresh.ensureSeasons(whole, force = true).getOrThrow()
        refresh.enrich(whole, force = true)
        assertEquals(saved, MetadataCodec.seasons(dao.getById(whole)!!).single { it.seasonNumber == 2 })
        val partial = repository.buildSeasonList(remote.tvDetails(hit.tmdbId))
        assertEquals(0, partial.last().episodeCount)
        val sheet = repository.tvCollectionDetails(hit, remote.tvDetails(hit.tmdbId))
        val before = dao.seriesEntries(hit.tmdbId)
        assertFalse(sheet.verifiedFor(before))
        assertFalse(sheet.verifiedFor(before, 1))
        assertTrue(runCatching { repository.removeSearchEntries(before, sheet.parent) }
            .exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(runCatching { repository.removeSearchSeason(sheet.parent, 1, before) }
            .exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(before, dao.seriesEntries(hit.tmdbId))
        repository.removeSearchSeason(remoteParent(catalog.take(2)), 1, before)
        val second = dao.seriesEntries(hit.tmdbId).single()
        assertEquals(12, second.totalEpisodes)
        assertEquals(saved, MetadataCodec.seasons(second).single { it.seasonNumber == 2 })
        assertEquals(saved.posterPath, second.posterPath)
        assertEquals(2025, second.year)
    }

    @Test fun refreshReplacesTheParentPosterButKeepsAnIndependentChoice() = runBlocking {
        val second = repository.addFromSearch(hit, catalog[1].copy(posterPath = null))
        val remote = fixture("""{"poster_path":"/series","number_of_episodes":50,"seasons":[
            {"season_number":2,"poster_path":"/s2","episode_count":12,"air_date":"2025-01-01"}
        ]}""")
        val repo = LibraryRepository(db, remote)
        repo.enrich(second, force = true)
        val refreshed = dao.getById(second)!!
        assertEquals("/s2", refreshed.posterPath)
        assertEquals(12, refreshed.totalEpisodes)
        dao.update(refreshed.copy(posterPath = "/independent"))
        repo.enrich(second, force = true)
        assertEquals("/independent", dao.getById(second)?.posterPath)
    }

    @Test fun restoringTwoUndatedLocalSeasonsUsesEachDestinationOnlyOnce() = runBlocking {
        val first = ExportEntry(title = hit.title, animeType = "season", seasonNumber = 2,
            notes = "First", androidCurrentEpisode = 6, dateSaved = "2026-01-01")
        val second = first.copy(notes = "Second", androidCurrentEpisode = 1)
        val pair = listOf(first, second)
        for (batch in listOf(pair, pair.reversed(), pair)) {
            repository.importLibrary(AniShelfExport(entries = batch))
            val restored = dao.getAllOnce().filter { it.title == hit.title }
            assertEquals(2, restored.size)
            assertEquals(mapOf("First" to 6, "Second" to 1), restored.associate { it.notes to it.currentEpisode })
        }
    }

    @Test fun refreshingBetweenRestoresDoesNotRewriteAnOlderEdition() = runBlocking {
        val old = ExportEntry(title = hit.title, animeType = "season", seasonNumber = 2,
            tmdbId = hit.tmdbId, releaseYear = 1989, notes = "Original", androidCurrentEpisode = 9)
        repository.importLibrary(AniShelfExport(entries = listOf(old)))
        val id = dao.seriesEntries(hit.tmdbId).single().id
        val remote = fixture("""{"first_air_date":"2024-01-01","seasons":[
            {"season_number":2,"id":42,"air_date":"2025-01-01","episode_count":10}
        ]}""")
        val refresh = LibraryRepository(db, remote)
        refresh.ensureSeasons(id, force = true)
        refresh.enrich(id, force = true)
        assertEquals(1989, dao.getById(id)?.year)
        assertTrue(MetadataCodec.seasons(dao.getById(id)!!).isEmpty())
        val newer = old.copy(releaseYear = 2025, tmdbSeasonId = 42, notes = "Remake", androidCurrentEpisode = 1)
        repeat(2) { repository.importLibrary(AniShelfExport(entries = listOf(newer))) }
        val restored = dao.getAllOnce().filter { it.title == hit.title }
        assertEquals(2, restored.size)
        assertEquals(mapOf(1989 to 9, 2025 to 1), restored.associate { it.year to it.currentEpisode })
    }

    @Test fun removingARemakeSeasonPreservesTheMistakenlyLinkedOriginal() = runBlocking {
        val old = ExportEntry(title = hit.title, animeType = "season", seasonNumber = 2,
            tmdbId = hit.tmdbId, releaseYear = 1989, notes = "Original", androidCurrentEpisode = 9)
        repository.importLibrary(AniShelfExport(entries = listOf(old)))
        val original = dao.seriesEntries(hit.tmdbId).single()
        assertTrue(runCatching { repository.addFromSearch(hit, catalog[0]) }.exceptionOrNull() is SeasonIdentityConflict)
        val sibling = dao.insert(EntryEntity(dedupeKey = "legacy-sibling", title = hit.title, tmdbId = hit.tmdbId,
            animeType = "season", seasonNumber = 1, tmdbSeasonId = 41))
        db.episodeWatchDao().put(listOf(EpisodeWatch(sibling, 2, 3, true, 10)))
        db.episodeNoteDao().upsertAll(listOf(EpisodeNoteEntity(original.id, 2, 3, "Keep", 10)))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(original.id, 2, 3))
        val remake = catalog[1].copy(airDate = "2025-01-01")
        for (target in listOf(remake, remake.copy(airDate = null))) {
            val failure = runCatching {
                repository.removeSearchSeason(remoteParent(listOf(catalog.first(), target)), 2, dao.seriesEntries(hit.tmdbId))
            }.exceptionOrNull()
            assertTrue(failure is SeasonIdentityConflict)
        }
        assertEquals(original, dao.getById(original.id))
        assertEquals("Keep", db.episodeNoteDao().getFor(original.id).single().text)
        assertTrue(db.episodeFavoriteDao().isFavorite(original.id, 2, 3))
        assertTrue(db.episodeWatchDao().records(sibling).single().watched)
    }

    @Test fun bothRemovalActionsPreserveAnOriginalSeriesLinkedToARemake() = runBlocking {
        val original = ExportEntry(title = hit.title, tmdbId = hit.tmdbId, releaseYear = 1989,
            notes = "Original", androidSeasonProgress = mapOf(2 to 9))
        repository.importLibrary(AniShelfExport(entries = listOf(original)))
        val whole = dao.seriesEntries(hit.tmdbId).single()
        val note = EpisodeNoteEntity(whole.id, 2, 3, "Keep", 10)
        db.episodeNoteDao().upsertAll(listOf(note))
        db.episodeWatchDao().put(listOf(EpisodeWatch(whole.id, 2, 4, true, 10)))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(whole.id, 2, 3))
        val remake = catalog[1].copy(airDate = "2025-01-01")
        val split = runCatching {
            repository.removeSearchSeason(remoteParent(listOf(catalog.first(), remake)), 2, dao.seriesEntries(hit.tmdbId))
        }
        val remove = runCatching {
            repository.removeSearchEntries(listOf(whole), remoteParent())
        }
        assertTrue(split.exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(remove.exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(listOf(whole), dao.seriesEntries(hit.tmdbId))
        assertEquals(9, dao.getById(whole.id)?.progressForSeason(2))
        assertEquals(listOf(note), db.episodeNoteDao().getFor(whole.id))
        assertTrue(db.episodeFavoriteDao().isFavorite(whole.id, 2, 3))
        assertTrue(db.episodeWatchDao().records(whole.id).single().watched)
    }

    @Test fun repeatedUnlinkedRestoresNeverOverwriteAnotherEditionOrSubsequentEdits() = runBlocking {
        val first = ExportEntry(title = hit.title, animeType = "season", seasonNumber = 1,
            notes = "Original", androidCurrentEpisode = 9, favorite = true)
        val second = first.copy(notes = "Remake", androidCurrentEpisode = 1, favorite = false)
        for (item in listOf(first, second, second, first)) {
            repository.importLibrary(AniShelfExport(entries = listOf(item)))
        }
        val rows = dao.getAllOnce().filter { it.title == hit.title }
        assertEquals(2, rows.size)
        val original = rows.single { it.notes == "Original" }
        assertTrue(original.favorite)
        assertEquals(9, original.currentEpisode)
        val edited = original.copy(notes = "Edited", currentEpisode = 11)
        dao.update(edited)
        repository.importLibrary(AniShelfExport(entries = listOf(first)))
        assertEquals(edited, dao.getById(original.id))
        assertEquals(2, dao.getAllOnce().count { it.title == hit.title })
    }

    @Test fun conflictingLinksOrDatesNeverOverwriteTheLinkedOwner() = runBlocking {
        val id = repository.addFromSearch(hit)
        val original = dao.getById(id)!!.copy(notes = "Keep", favorite = true, currentEpisode = 6)
        dao.update(original)
        val record = ExportEntry(title = hit.title, releaseYear = hit.year, tmdbId = hit.tmdbId, notes = "Other")
        val conflicts = listOf(record.copy(releaseDate = "1989-01-01"),
            record.copy(detailsURL = "https://www.themoviedb.org/tv/999"))
        repeat(2) { repository.importLibrary(AniShelfExport(entries = conflicts)) }
        assertEquals(original, dao.getById(id))
        assertEquals(2, dao.getAllOnce().count { it.title == hit.title && it.tmdbId == null })
    }

    @Test fun missingCatalogCannotAuthorizeRemovalOfAnOlderWholeFromASeason() = runBlocking {
        val whole = dao.insert(EntryEntity(dedupeKey = "old-whole", title = hit.title, tmdbId = hit.tmdbId,
            releaseDate = "1989-01-01", notes = "Original", favorite = true, currentEpisode = 8))
        val newer = dao.insert(EntryEntity(dedupeKey = "remake", title = hit.title, tmdbId = hit.tmdbId,
            animeType = "season", seasonNumber = 2, releaseDate = "2025-01-01"))
        val group = dao.seriesEntries(hit.tmdbId)
        val seed = requireNotNull(dao.getById(newer)!!.collectionHit())
        val missingYear = CollectionDetails(seed, seed.workIdentity().copy(seasons = catalog))
        assertTrue(missingYear.verifiedFor(emptyList()))
        assertFalse(missingYear.verifiedFor(group))
        assertFalse(CollectionDetails(hit, remoteParent()).verifiedFor(group))
        val result = runCatching { repository.removeSearchEntries(group) }
        assertTrue(result.exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(group, dao.seriesEntries(hit.tmdbId))
        assertTrue(dao.getById(whole)!!.favorite)
        assertNotNull(dao.getById(newer))
    }

    @Test fun splittingAndRestoringARemakePreservesTheOriginalAndBothSetsOfFavorites() = runBlocking {
        val original = hit.copy(tmdbId = 98002, year = 1989)
        val oldId = repository.addFromSearch(original)
        val newId = repository.addFromSearch(hit)
        val target = repository.addFromSearch(hit, catalog.first())
        val old = dao.getById(oldId)!!.copy(notes = "Original", currentEpisode = 8, favorite = true)
        dao.update(old)
        dao.update(dao.getById(newId)!!.copy(notes = "Remake", favorite = true, currentEpisode = 3))
        for (id in listOf(oldId, newId)) {
            db.episodeNoteDao().upsertAll(listOf(
                EpisodeNoteEntity(id, 1, 1, "Note $id", 20), EpisodeNoteEntity(id, 0, 0, "Work $id", 20),
            ))
            db.episodeFavoriteDao().add(EpisodeFavoriteEntity(id, 1, 1))
            db.episodeWatchDao().put(listOf(EpisodeWatch(id, 1, 1, true, 20)))
        }
        repository.removeSearchSeason(remoteParent(catalog.take(2)), 2, dao.seriesEntries(hit.tmdbId))
        assertEquals(old, dao.getById(oldId))
        assertTrue(dao.getById(target)!!.favorite)
        val backup = repository.exportLibrary(false).entries.filter { it.tmdbId in setOf(hit.tmdbId, original.tmdbId) }
        repository.deleteEntries(listOf(oldId, target))
        for (order in listOf(backup.reversed(), backup)) {
            repository.importLibrary(AniShelfExport(entries = order))
            for ((work, source) in listOf(original to oldId, hit to newId)) {
                val row = dao.seriesEntries(work.tmdbId).single()
                assertEquals(if (source == oldId) "Original" else "Remake", row.notes)
                assertEquals(if (source == oldId) 8 else 3, row.progressForSeason(1))
                assertTrue(row.favorite)
                assertEquals(setOf("Work $source", "Note $source"), db.episodeNoteDao().getFor(row.id).map { it.text }.toSet())
                assertTrue(db.episodeFavoriteDao().isFavorite(row.id, 1, 1))
                assertTrue(db.episodeWatchDao().records(row.id).single().watched)
            }
        }
    }

    @Test fun changesAfterConfirmationAbortBeforeAnySiblingIsModified() = runBlocking {
        val whole = repository.addFromSearch(hit)
        val confirmed = dao.seriesEntries(hit.tmdbId)
        val sibling = repository.addFromSearch(hit, catalog[0])
        db.episodeWatchDao().put(listOf(EpisodeWatch(sibling, 2, 3, true, 20)))
        val split = runCatching { repository.removeSearchSeason(remoteParent(), 2, confirmed) }
        assertTrue(split.exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(db.episodeWatchDao().records(sibling).single().watched)
        val reconfirmed = dao.seriesEntries(hit.tmdbId)
        // The updated date agrees with TMDb, but was not part of this confirmation.
        dao.update(confirmed.single().copy(releaseDate = "2024-01-01"))
        assertTrue(remoteParent().acceptsCollection(dao.seriesEntries(hit.tmdbId)))
        val remove = runCatching { repository.removeSearchEntries(reconfirmed, remoteParent()) }
        assertTrue(remove.exceptionOrNull() is SeasonIdentityConflict)
        assertNotNull(dao.getById(whole))
    }

    @Test fun olderBackupDoesNotEraseLocalProgressNotesOrFavorites() = runBlocking {
        val id = repository.addFromSearch(hit)
        dao.update(dao.getById(id)!!.copy(currentEpisode = 9, seasonProgressJson = """{"2":5}""",
            favorite = true, notes = "Kept", watchStatus = "watching"))
        val backup = ExportEntry(title = hit.title, tmdbId = hit.tmdbId, releaseYear = hit.year,
            androidCurrentEpisode = 2, androidSeasonProgress = mapOf(3 to 1))
        for (item in listOf(backup, backup.copy(androidEpisodeWatchBaselineV1 = mapOf(1 to 2, 2 to 1)))) {
            repository.importLibrary(AniShelfExport(entries = listOf(item)))
            val row = dao.getById(id)!!
            assertEquals(listOf(9, 5, 1), (1..3).map { row.progressForSeason(it) })
            assertEquals("watching", row.watchStatus)
            assertTrue(row.favorite)
            assertEquals("Kept", row.notes)
        }
    }

    @Test fun releaseDateAloneProtectsOriginalThroughRefreshThenRemoval() = runBlocking {
        val original = ExportEntry(title = hit.title, releaseDate = "1989-01-01", tmdbId = hit.tmdbId,
            notes = "Keep", favorite = true, androidCurrentEpisode = 7)
        repository.importLibrary(AniShelfExport(entries = listOf(original)))
        val before = dao.seriesEntries(hit.tmdbId)
        val repo = LibraryRepository(db, fixture("""{"first_air_date":"2024-01-01","seasons":[
            {"season_number":2,"id":42,"air_date":"2025-01-01"}]}"""))
        assertFalse(repo.refreshEntryMetadata(before.single().id))
        assertTrue(repo.ensureSeasons(before.single().id, true).isFailure)
        assertTrue(runCatching { repo.removeSearchEntries(before, remoteParent()) }.exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(runCatching { repo.removeSearchSeason(remoteParent(), 2, before) }
            .exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(before, dao.seriesEntries(hit.tmdbId))
    }

    @Test fun sameYearDifferentDayBlocksWholeRemovalAndSplit() = runBlocking {
        val id = repository.addFromSearch(hit)
        dao.update(dao.getById(id)!!.copy(year = null, releaseDate = "2024-01-01", currentEpisode = 9,
            notes = "Original", favorite = true))
        db.episodeNoteDao().upsertAll(listOf(EpisodeNoteEntity(id, 2, 1, "Keep", 30)))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(id, 2, 1))
        val before = dao.seriesEntries(hit.tmdbId)
        val detail = fixture("""{"first_air_date":"2024-10-01","number_of_seasons":2,"seasons":[
            {"season_number":1,"id":41},{"season_number":2,"id":42}]}""").tvDetails(hit.tmdbId)
        val sheet = repository.tvCollectionDetails(hit, detail)
        val split = runCatching { repository.removeSearchSeason(sheet.parent, 2, before) }
        val whole = runCatching { repository.removeSearchEntries(before, sheet.parent) }
        assertFalse(sheet.verifiedFor(before))
        assertTrue(split.exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(whole.exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(before, dao.seriesEntries(hit.tmdbId))
        assertEquals("Keep", db.episodeNoteDao().getFor(id).single().text)
        assertTrue(db.episodeFavoriteDao().isFavorite(id, 2, 1))
    }

    @Test fun movieSearchPreservesTheExactReleaseDateThroughRemoval() = runBlocking {
        val movie = fixture("""{"results":[{"id":98001,"title":"Edition","genre_ids":[16],
            "release_date":"2024-01-01"}]}""").searchTitles("Edition", SearchType.MOVIE, "en-US").single()
        val id = repository.addFromSearch(movie)
        val before = listOf(requireNotNull(dao.getById(id)))
        assertEquals("2024-01-01", before.single().releaseDate)
        for (date in listOf(null, "2024", "2024-10-01")) {
            val parent = movie.workIdentity().copy(releaseDate = date)
            assertTrue(runCatching { repository.removeSearchEntries(before, parent) }
                .exceptionOrNull() is SeasonIdentityConflict)
            assertEquals(before.single(), dao.getById(id))
        }
        repository.removeSearchEntries(before, movie.workIdentity())
        assertNull(dao.getById(id))
    }

    @Test fun synthesizedPickerSeasonsCannotAuthorizeRemoval() = runBlocking {
        repository.addFromSearch(hit, catalog[1].copy(airDate = "2025-01-01"))
        val before = dao.seriesEntries(hit.tmdbId)
        val detail = fixture("""{"first_air_date":"2024-01-01","number_of_seasons":2}""").tvDetails(hit.tmdbId)
        val sheet = repository.tvCollectionDetails(hit, detail)
        assertEquals(listOf(1, 2), sheet.choices.map { it.seasonNumber })
        val whole = runCatching { repository.removeSearchEntries(before, sheet.parent) }
        val split = runCatching { repository.removeSearchSeason(sheet.parent, 2, before) }
        assertFalse(sheet.verifiedFor(before))
        assertTrue(whole.exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(split.exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(before, dao.seriesEntries(hit.tmdbId))
    }

    @Test fun emptyCatalogCannotRemoveALegacyMovieTypedTvWhole() = runBlocking {
        val id = dao.insert(EntryEntity(
            dedupeKey = "legacy-movie-tv", title = hit.title, tmdbId = hit.tmdbId,
            mediaType = "tv", animeType = "movie", year = 2024, releaseDate = "2024-01-01",
            notes = "Keep", favorite = true, currentEpisode = 7,
        ))
        db.episodeNoteDao().upsertAll(listOf(EpisodeNoteEntity(id, 1, 1, "Keep note", 10)))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(id, 1, 1))
        db.episodeWatchDao().put(listOf(EpisodeWatch(id, 1, 1, true, 10)))
        val before = dao.tmdbEntries(hit.tmdbId, "tv")
        val state = SearchHubViewModel.AddState(before)
        assertFalse(state.movie)
        assertTrue(state.wholeAdded)
        assertFalse(state.canManageSeasons)
        val detail = fixture("""{"first_air_date":"2024-01-01","number_of_seasons":2}""").tvDetails(hit.tmdbId)
        val sheet = repository.tvCollectionDetails(hit, detail)
        assertEquals(2, detail.seasons)
        assertTrue(detail.seasonsList.isEmpty())
        assertEquals(listOf(1, 2), sheet.choices.map { it.seasonNumber })
        val remove = runCatching { repository.removeSearchEntries(before, sheet.parent) }
        val split = runCatching { repository.removeSearchSeason(sheet.parent, 1, before) }
        assertFalse(sheet.verifiedFor(before))
        assertFalse(sheet.verifiedFor(before, 1))
        assertTrue(remove.exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(split.exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(before, dao.tmdbEntries(hit.tmdbId, "tv"))
        assertEquals("Keep", dao.getById(id)?.notes)
        assertTrue(dao.getById(id)!!.favorite)
        assertEquals(7, dao.getById(id)?.currentEpisode)
        assertEquals("Keep note", db.episodeNoteDao().getFor(id).single().text)
        assertTrue(db.episodeFavoriteDao().isFavorite(id, 1, 1))
        assertTrue(db.episodeWatchDao().records(id).single().watched)
        val complete = fixture("""{"first_air_date":"2024-01-01","number_of_seasons":2,"seasons":[
            {"season_number":1,"id":41,"air_date":"2024-01-01"},
            {"season_number":2,"id":42,"air_date":"2025-01-01"}]}""").tvDetails(hit.tmdbId)
        val verified = repository.tvCollectionDetails(hit, complete)
        assertTrue(verified.verifiedFor(before))
        repository.removeSearchEntries(before, verified.parent)
        assertNull(dao.getById(id))
    }

    @Test fun emptyCatalogCannotRemoveAWholeSeries() = runBlocking {
        val id = repository.addFromSearch(hit)
        dao.update(dao.getById(id)!!.copy(notes = "Keep", favorite = true, currentEpisode = 7,
            releaseDate = "2024-01-01"))
        val before = dao.seriesEntries(hit.tmdbId)
        val detail = fixture("""{"first_air_date":"2024-01-01","number_of_seasons":2}""").tvDetails(hit.tmdbId)
        val sheet = repository.tvCollectionDetails(hit, detail)
        val remove = runCatching { repository.removeSearchEntries(before, sheet.parent) }
        val split = runCatching { repository.removeSearchSeason(sheet.parent, 2, before) }
        assertFalse(sheet.verifiedFor(before))
        assertTrue(remove.exceptionOrNull() is SeasonIdentityConflict)
        assertTrue(split.exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(before, dao.seriesEntries(hit.tmdbId))
        assertEquals("Keep", dao.getById(id)?.notes)
        assertTrue(dao.getById(id)!!.favorite)
        assertEquals(7, dao.getById(id)?.currentEpisode)
    }

    @Test fun addingASiblingInvalidatesWholeRemovalConfirmation() = runBlocking {
        val id = repository.addFromSearch(hit)
        val confirmed = dao.seriesEntries(hit.tmdbId)
        repository.addFromSearch(hit, catalog[1])
        val before = dao.seriesEntries(hit.tmdbId)
        db.episodeWatchDao().put(listOf(EpisodeWatch(id, 2, 7, true, 10)))
        val failure = runCatching { repository.removeSearchEntries(confirmed, remoteParent()) }
        assertTrue(failure.exceptionOrNull() is SeasonIdentityConflict)
        assertEquals(before, dao.seriesEntries(hit.tmdbId))
        assertTrue(db.episodeWatchDao().records(id).single().watched)
    }

    @Test fun splittingKeepsLargerPrefixesAndNewerEpisodeExceptions() = runBlocking {
        val whole = repository.addFromSearch(hit)
        val first = repository.addFromSearch(hit, catalog[0])
        val third = repository.addFromSearch(hit, catalog[2])
        dao.update(dao.getById(whole)!!.copy(currentEpisode = 9, seasonProgressJson = """{"3":4}"""))
        dao.update(dao.getById(first)!!.copy(currentEpisode = 2, seasonProgressJson = """{"1":2,"3":6}"""))
        dao.update(dao.getById(third)!!.copy(currentEpisode = 8))
        db.episodeWatchDao().put(listOf(
            EpisodeWatch(whole, 1, 5, true, 10), EpisodeWatch(first, 1, 5, false, 20),
            EpisodeWatch(whole, 1, 11, true, 30), EpisodeWatch(first, 1, 11, false, 20),
        ))
        repository.removeSearchSeason(remoteParent(), 2, dao.seriesEntries(hit.tmdbId))
        val retained = dao.getById(first)!!
        assertEquals(9, retained.currentEpisode)
        assertEquals(9, retained.progressForSeason(1))
        assertEquals(6, retained.progressForSeason(3))
        assertEquals(8, dao.getById(third)!!.progressForSeason(3))
        val watched = retained.watchFor(1, db.episodeWatchDao().records(first))
        assertFalse(watched.watched(5))
        assertTrue(watched.watched(9))
        assertTrue(watched.watched(11))
        assertNull(dao.getById(whole))
    }

    @Test fun removingAWholeSeriesAllowsTheMatchingPremiereYear() = runBlocking {
        val id = repository.addFromSearch(hit)
        repository.removeSearchEntries(listOf(dao.getById(id)!!), remoteParent())
        assertNull(dao.getById(id))
    }

    @Test fun removingASeasonAllowsItsSavedParentYearFallback() = runBlocking {
        val season = catalog[1].copy(airDate = "2028-01-01")
        val id = repository.addFromSearch(hit, season.copy(airDate = null))
        repository.removeSearchSeason(remoteParent(listOf(season)), 2, dao.seriesEntries(hit.tmdbId))
        assertNull(dao.getById(id))
    }

    @Test fun deletingTwoSeasonsInSequenceCannotResurrectCrossSeasonEdits() = runBlocking {
        val first = repository.addFromSearch(hit, catalog[0])
        repository.addFromSearch(hit, catalog[1])
        dao.update(dao.getById(first)!!.copy(seasonProgressJson = """{"1":3,"2":5}"""))
        db.episodeWatchDao().put(listOf(EpisodeWatch(first, 2, 6, true, 10)))
        db.episodeNoteDao().upsertAll(listOf(
            EpisodeNoteEntity(first, 2, 6, "Remove", 10), EpisodeNoteEntity(first, 3, 1, "Keep", 10),
        ))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(first, 2, 6))
        repository.removeSearchSeason(remoteParent(), 2, dao.seriesEntries(hit.tmdbId))
        assertEquals(mapOf(1 to 3), MetadataCodec.seasonProgress(dao.getById(first)!!))
        assertTrue(db.episodeWatchDao().records(first).isEmpty())
        assertTrue(db.episodeFavoriteDao().getFor(first).isEmpty())
        assertEquals("Keep", db.episodeNoteDao().getFor(first).single().text)
        repository.removeSearchSeason(remoteParent(), 1, dao.seriesEntries(hit.tmdbId))
        val third = dao.seriesEntries(hit.tmdbId).single()
        assertEquals(3, third.seasonNumber)
        assertEquals("Keep", db.episodeNoteDao().getFor(third.id).single().text)
    }

    @Test fun conflictingSeasonIdsRollBackTheEntireSplit() = runBlocking {
        val whole = repository.addFromSearch(hit)
        dao.update(dao.getById(whole)!!.copy(seasonsJson = Json.encodeToString(catalog)))
        val conflicting = catalog[1].copy(tmdbSeasonId = 9902)
        assertTrue(runCatching { repository.addFromSearch(hit, conflicting) }.exceptionOrNull() is SeasonIdentityConflict)
        val second = dao.insert(EntryEntity(dedupeKey = "legacy-second", title = hit.title, tmdbId = hit.tmdbId,
            animeType = "season", seasonNumber = 2, tmdbSeasonId = conflicting.tmdbSeasonId))
        db.episodeNoteDao().upsertAll(listOf(EpisodeNoteEntity(whole, 2, 1, "Original", 10)))
        val before = dao.seriesEntries(hit.tmdbId)
        val failure = runCatching { repository.removeSearchSeason(remoteParent(), 1, before) }
        assertTrue(failure.isFailure)
        assertEquals(before, dao.seriesEntries(hit.tmdbId))
        assertEquals("Original", db.episodeNoteDao().getFor(whole).single().text)
        assertTrue(db.episodeNoteDao().getFor(second).isEmpty())
    }

    @Test fun splitBackfillsAnExistingPlaceholderIncludingItsExportedMetadata() = runBlocking {
        val whole = repository.addFromSearch(hit)
        val facts = catalog[1].copy(airDate = "2026-01-02")
        dao.update(dao.getById(whole)!!.copy(seasonsJson = Json.encodeToString(listOf(facts))))
        val placeholder = SeasonSummary(2, "S2", 0)
        val second = repository.addFromSearch(hit, placeholder)
        repository.removeSearchSeason(remoteParent(listOf(catalog.first(), placeholder.copy(tmdbSeasonId = facts.tmdbSeasonId))), 1, dao.seriesEntries(hit.tmdbId))
        val row = dao.getById(second)!!
        assertEquals(12, row.totalEpisodes)
        assertEquals(2026, row.year)
        assertEquals(facts.tmdbSeasonId, row.tmdbSeasonId)
        val exported = repository.exportLibrary(false).entries.single { it.tmdbId == hit.tmdbId }
        assertEquals(facts.airDate, exported.releaseDate)
        assertEquals(facts.posterPath, exported.posterPath)
    }

    @Test fun splitKeepsTheFutureTimeWhenAnEpisodeIsRescheduledOnTheSameDay() = runBlocking {
        val now = System.currentTimeMillis()
        val date = LocalDate.now().toString()
        val old = AiringEpisode(now - 3600000, 2, 1, "Earlier", date)
        val later = old.copy(startsAtMillis = now + 3600000)
        val whole = repository.addFromSearch(hit)
        val second = repository.addFromSearch(hit, catalog[1])
        dao.update(dao.getById(whole)!!.copy(upcomingAirJson = AiringCodec.encode(listOf(old))))
        dao.update(dao.getById(second)!!.copy(airReminder = true, airReminderLeadMinutes = 5,
            nextAirAtMillis = later.startsAtMillis, upcomingAirJson = AiringCodec.encode(listOf(later)),
            episodesJson = Json.encodeToString(listOf(EpisodeInfo(1, 2, "New time", date)))))
        val prefs = app.container.prefs
        val enabled = prefs.remindersEnabled
        try {
            prefs.remindersEnabled = true
            repository.removeSearchSeason(remoteParent(catalog.take(2)), 1, dao.seriesEntries(hit.tmdbId))
            assertEquals(later.startsAtMillis, dao.getById(second)!!.confirmedAlarmPremiere(LocalDate.now())?.atMillis)
            val alarms = shadowOf(app.getSystemService(AlarmManager::class.java)!!).scheduledAlarms
            assertTrue(alarms.any {
                shadowOf(it.operation).savedIntent.getLongExtra(ReminderScheduler.EXTRA_ENTRY_ID, -1) == second &&
                    it.triggerAtMs == later.startsAtMillis - 300000
            })
        } finally {
            prefs.remindersEnabled = enabled
            ReminderScheduler.cancelEntry(app, second)
        }
    }

    @Test fun removingEntry1201KeepsTheDailyFallback() {
        val manager = shadowOf(app.getSystemService(AlarmManager::class.java)!!)
        ReminderScheduler.scheduleDailyFallback(app)
        ReminderScheduler.replaceEntries(app, listOf(1201L), emptyList())
        assertTrue(manager.scheduledAlarms.any {
            it.interval == AlarmManager.INTERVAL_DAY &&
                !shadowOf(it.operation).savedIntent.hasExtra(ReminderScheduler.EXTRA_ENTRY_ID)
        })
    }

    @Test fun refreshRecognizesThePreviousSiblingPosterAfterArtworkChanges() = runBlocking {
        val second = repository.addFromSearch(hit, catalog[1])
        dao.update(dao.getById(second)!!.copy(posterPath = "/s1", seasonsJson = Json.encodeToString(catalog)))
        val remote = fixture("""{"poster_path":"/series","seasons":[
            {"season_number":1,"poster_path":"/new"}, {"season_number":2,"poster_path":"/s2"}
        ]}""")
        LibraryRepository(db, remote).enrich(second, force = true)
        assertEquals("/s2", dao.getById(second)?.posterPath)
    }

    @Test fun reversingAnUndatedBackupKeepsSeparateEpisodeNotesAndFavorites() = runBlocking {
        val local = ExportEntry(title = hit.title, animeType = "season", seasonNumber = 2)
        val pair = (1..2).map { number ->
            val anchor = ExportAnchor(2, number)
            local.copy(episodeNotes = listOf(ExportEpisodeNote(anchor, "Note $number")),
                bookmarkedEpisodes = listOf(anchor))
        }
        repository.importLibrary(AniShelfExport(entries = pair))
        val backup = repository.exportLibrary(false).entries.filter { it.title == hit.title }
        assertEquals(2, backup.size)
        repository.importLibrary(AniShelfExport(entries = backup.reversed()))
        val rows = dao.getAllOnce().filter { it.title == hit.title }
        assertEquals(2, rows.size)
        for (row in rows) {
            val episode = db.episodeFavoriteDao().getFor(row.id).single().episodeNumber
            assertEquals("Note $episode", db.episodeNoteDao().getFor(row.id).single().text)
        }
    }

    @Test fun removingSpecialsKeepsWorkNotesAndOtherSeasonEdits() = runBlocking {
        val specials = SeasonSummary(0, "Specials", 2, tmdbSeasonId = 40)
        repository.addFromSearch(hit, specials)
        val first = repository.addFromSearch(hit, catalog.first())
        db.episodeNoteDao().upsertAll(listOf(
            EpisodeNoteEntity(first, 0, 0, "Work", 10),
            EpisodeNoteEntity(first, 0, 1, "Special", 10),
            EpisodeNoteEntity(first, 1, 1, "Main", 10),
        ))
        repository.removeSearchSeason(remoteParent(catalog + specials), 0, dao.seriesEntries(hit.tmdbId))
        assertEquals(setOf("Main", "Work"), db.episodeNoteDao().getFor(first).map { it.text }.toSet())
    }

    @Test fun aKnownParentYearCanAdvanceToTheSeasonPremiere() = runBlocking {
        val second = repository.addFromSearch(hit, SeasonSummary(2, "S2", 0))
        val remote = fixture("""{"first_air_date":"2024-01-01","poster_path":"/series","seasons":[
            {"season_number":2,"id":42,"air_date":"2028-01-01","episode_count":10}
        ]}""")
        LibraryRepository(db, remote).enrich(second, force = true)
        assertEquals(2028, dao.getById(second)?.year)
    }
}
