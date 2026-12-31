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

    @After fun clearFixtures() = runBlocking {
        val fixtures = dao.getAllOnce().filter {
            it.tmdbId == hit.tmdbId || it.title == hit.title || it.parentTitle == hit.title
        }
        repository.deleteEntries(fixtures.map { it.id })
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
        repository.removeSearchSeason(hit.tmdbId, 1, catalog)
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
        repository.removeSearchSeason(hit.tmdbId, 1, catalog.take(2))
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
            repository.removeSearchSeason(hit.tmdbId, 1, catalog.take(2))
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
        val source = repository.addFromSearch(hit, catalog[0].copy(airDate = "2021-01-01"))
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
        val remote = fixture("""{"results":[{"id":98001,"name":"Edition","media_type":"tv","first_air_date":"2024-01-01"}]}""")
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
        repository.removeSearchSeason(hit.tmdbId, 1, catalog.take(2))
        val retained = dao.getById(second)!!
        assertEquals(time, retained.confirmedAlarmPremiere(LocalDate.now())?.atMillis)
        assertEquals(episode.copy(airDate = date), MetadataCodec.episodes(retained).single())
    }

    @Test fun partialSeasonDirectoryPreservesOfflineFactsDuringSplit() = runBlocking {
        val whole = repository.addFromSearch(hit)
        val saved = catalog[1].copy(airDate = "2025-02-03")
        dao.update(dao.getById(whole)!!.copy(seasonsJson = Json.encodeToString(listOf(saved))))
        val remote = fixture("""{"number_of_seasons":2,"seasons":[{"season_number":1,"episode_count":10}]}""")
        val refresh = LibraryRepository(db, remote)
        refresh.ensureSeasons(whole, force = true).getOrThrow()
        refresh.enrich(whole, force = true)
        assertEquals(saved, MetadataCodec.seasons(dao.getById(whole)!!).single { it.seasonNumber == 2 })
        val partial = repository.buildSeasonList(remote.tvDetails(hit.tmdbId))
        assertEquals(0, partial.last().episodeCount)
        repository.removeSearchSeason(hit.tmdbId, 1, partial)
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
}
