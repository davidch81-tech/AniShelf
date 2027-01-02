package dev.davidhua.anishelf.data

import dev.davidhua.anishelf.AniShelfApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkIdentityTest {
    private val app get() = RuntimeEnvironment.getApplication() as AniShelfApp
    private val db get() = app.container.db
    private val dao get() = db.entryDao()
    private val ids = mutableListOf<Long>()
    private val work = EntryEntity(
        title = "Edition", dedupeKey = "identity", tmdbId = 782101, year = 2024,
        currentEpisode = 6, notes = "Original", favorite = true, posterPath = "/old",
    )
    private val result = """{"media_type":"tv","id":782101,"name":"Edition","first_air_date":"2024-03-20"}"""

    private suspend fun save(entry: EntryEntity) =
        dao.insert(entry.copy(dedupeKey = "identity-${ids.size}")).also { ids.add(it) }

    private fun repository(results: String = result, details: String = "{}"): LibraryRepository {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = if (request.url.encodedPath.endsWith("/search/multi")) """{"results":[$results]}""" else details
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody()).build()
        }.build()
        return LibraryRepository(db, TmdbClient(apiKeyProvider = { "fixture" }, http = http))
    }

    @After fun cleanUp() = runBlocking {
        app.container.repository.deleteEntries(ids)
    }

    @Test fun rematchCannotChangeAnExistingIdOrNamespace() = runBlocking {
        val review = "![photo](anishelf-image:" + "a".repeat(32) + ")"
        val id = save(work.copy(notes = review, notesEditedAt = 100))
        val original = dao.getById(id)
        val remake = result.replace("782101", "782102")
        val movie = result.replace("tv", "movie")
        assertFalse(repository("$remake,$movie").rematchTmdb(id))
        assertEquals(original, dao.getById(id))
        assertTrue(repository("$remake,$result").rematchTmdb(id))
        val row = dao.getById(id)!!
        assertEquals(782101, row.tmdbId)
        assertEquals("tv", row.mediaType)
        assertEquals(6, row.currentEpisode)
        assertTrue(row.favorite)
        assertEquals(review, row.notes)
        assertEquals(100L, row.notesEditedAt)
        assertTrue(review in db.episodeNoteDao().textsWithImages())
    }

    @Test fun matchingRequiresUniqueEvidenceAndAnUnclaimedScope() = runBlocking {
        val undated = save(work.copy(tmdbId = null, year = null))
        val local = save(work.copy(tmdbId = null))
        repository().enrich(undated)
        assertNull(dao.getById(undated)?.tmdbId)
        repository("$result," + result.replace("782101", "782102")).enrich(local)
        assertNull(dao.getById(local)?.tmdbId)
        assertFalse(repository(result.replace("2024", "2025")).rematchTmdb(local))
        assertFalse(repository(result.replace("Edition", "Edition II")).rematchTmdb(local))
        val owner = save(work)
        val original = dao.getById(owner)
        assertFalse(repository().rematchTmdb(local))
        assertNull(dao.getById(local)?.tmdbId)
        assertEquals(original, dao.getById(owner))
    }

    @Test fun seasonMatchingUsesTheSeasonPremiereAndCachedSeasonId() = runBlocking {
        val summary = SeasonSummary(2, "Second", 8, tmdbSeasonId = 197)
        val id = save(work.copy(
            tmdbId = null, seasonNumber = 2, animeType = "season", year = 2030,
            seasonsJson = Json.encodeToString(listOf(summary)),
        ))
        val details = """{"first_air_date":"2024-03-20","seasons":[{"season_number":2,"id":197,"air_date":"2030-01-01"}]}"""
        assertFalse(repository(details = details.replace("197", "198")).rematchTmdb(id))
        assertFalse(repository(details = details.replace("2030", "2031")).rematchTmdb(id))
        assertFalse(repository().rematchTmdb(id))
        assertTrue(repository(details = details).rematchTmdb(id))
        val row = dao.getById(id)!!
        assertEquals(197, row.tmdbSeasonId)
        assertEquals(2030, row.year)
        assertEquals(6, row.currentEpisode)
        assertEquals("Original", row.notes)
        assertTrue(row.favorite)
    }

    @Test fun libraryAndDetailFollowTheSameSeasonIncludingLegacyProgressAndNewMarks() = runBlocking {
        val seasons = listOf(SeasonSummary(1, "First", 7), SeasonSummary(10, "Tenth", 23))
        val id = save(work.copy(
            totalEpisodes = 460, currentEpisode = 0, seasonProgressJson = """{"10":16}""",
            seasonsJson = Json.encodeToString(seasons),
        ))
        val repo = app.container.repository
        suspend fun library() = withTimeout(5_000) { repo.observeEntries().first().single { it.id == id } }
        val initial = library()
        assertEquals(10, initial.progressSeason)
        assertEquals(23, initial.progressTotal)
        assertEquals(16, initial.currentEpisode)
        assertEquals(460, initial.totalEpisodes)
        assertEquals("已看 16 / 23 集", dev.davidhua.anishelf.ui.progressText(initial))
        db.episodeWatchDao().put(listOf(EpisodeWatch(id, 10, 17, true, 900)))
        val updated = library()
        val stored = dao.getById(id)!!
        val rows = db.episodeWatchDao().records(id)
        assertEquals(stored.watchFor(10, rows).countInSeason(23), updated.currentEpisode)
        assertEquals(17, updated.currentEpisode)
        assertEquals(0, stored.currentEpisode)
        assertNull(stored.progressSeason)
    }

    @Test fun pickerAcceptsTheSameCatalogSavedByAConcurrentRefresh() = runBlocking {
        val id = save(work)
        val summary = SeasonSummary(1, "First", 8, tmdbSeasonId = 197)
        val entered = kotlinx.coroutines.CompletableDeferred<Unit>()
        val release = java.util.concurrent.CountDownLatch(1)
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            entered.complete(Unit)
            check(release.await(10, java.util.concurrent.TimeUnit.SECONDS))
            val detail = """
                {"first_air_date":"2024-03-20","number_of_seasons":1,
                 "seasons":[{"season_number":1,"id":197,"episode_count":8}]}
            """.trimIndent()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(detail.toResponseBody()).build()
        }.build()
        val repo = LibraryRepository(db, TmdbClient({ "fixture" }, http = http))
        val request = async { repo.ensureSeasons(id) }
        try {
            withTimeout(5_000) { entered.await() }
            val refresh = dao.getById(id)!!.copy(seasonsJson = Json.encodeToString(listOf(summary)))
            dao.update(refresh)
            release.countDown()
            assertEquals(1, request.await().getOrThrow())
            assertEquals(refresh, dao.getById(id))
        } finally {
            release.countDown()
        }
    }

    @Test fun conflictingSeriesMovieAndCatalogRefreshLeaveSavedRowsUntouched() = runBlocking {
        val series = save(work.copy(releaseDate = "2024-01-01"))
        val movie = save(work.copy(mediaType = "movie", animeType = "movie"))
        val summary = SeasonSummary(2, "Second", 8, tmdbSeasonId = 197)
        val cached = save(work.copy(tmdbId = 782102, seasonsJson = Json.encodeToString(listOf(summary))))
        val before = ids.map { dao.getById(it) }
        val remote = repository(details = """{
            "first_air_date":"2024-03-20","release_date":"2025-01-01","overview":"Remake",
            "seasons":[{"season_number":3,"id":197,"air_date":"2027-01-01"}]
        }""")
        assertTrue(remote.ensureSeasons(series, force = true).isFailure)
        assertTrue(remote.ensureSeasons(cached, force = true).isFailure)
        for (id in listOf(series, movie, cached)) assertFalse(remote.refreshEntryMetadata(id))
        assertEquals(before, ids.map { dao.getById(it) })
    }
}
