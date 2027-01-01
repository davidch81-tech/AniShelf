package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.AniShelfExport
import dev.davidhua.anishelf.data.ExportEntry
import dev.davidhua.anishelf.data.SearchType
import dev.davidhua.anishelf.data.TmdbClient
import dev.davidhua.anishelf.data.SearchHit
import dev.davidhua.anishelf.data.SeasonSummary
import dev.davidhua.anishelf.data.SeasonIdentityConflict
import dev.davidhua.anishelf.data.WorkIdentity
import dev.davidhua.anishelf.data.EpisodeFavoriteEntity
import dev.davidhua.anishelf.data.EpisodeNoteEntity
import dev.davidhua.anishelf.data.EpisodeWatch
import dev.davidhua.anishelf.data.WeeklyAnimation
import dev.davidhua.anishelf.data.WeeklyAnimationRepository
import dev.davidhua.anishelf.data.WeeklyAnimationSnapshot
import android.content.Context
import java.io.IOException
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SearchHubTest {
    private fun client(reply: (HttpUrl) -> String): TmdbClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(reply(request.url).toResponseBody()).build()
        }.build()
        return TmdbClient(apiKeyProvider = { "fixture" }, http = http)
    }

    @Test fun mixedSearchKeepsOnlyAnimatedTvAndMoviesAcrossLanguages() = runBlocking {
        val requests = mutableListOf<HttpUrl>()
        val tmdb = client { url ->
            requests.add(url)
            """{"results":[
                {"id":1,"media_type":"person","name":"Actor","genre_ids":[16]},
                {"id":2,"media_type":"tv","name":"Drama","genre_ids":[18]},
                {"id":3,"media_type":"movie","title":"Unknown"},
                {"id":4,"media_type":"movie","title":"Unknown","genre_ids":null},
                {"id":5,"media_type":"movie","title":"Action","genre_ids":[28]},
                {"id":6,"media_type":"tv","name":"K","genre_ids":[18,16],"original_language":"ja","overview":"  搜索结果中的简介  "},
                {"id":6,"media_type":"movie","title":"K","genre_ids":[16],"original_language":"en"}
            ]}"""
        }
        assertTrue(tmdb.searchTitles("  ", SearchType.ALL, "zh-CN").isEmpty())
        val hits = tmdb.searchTitles("K", SearchType.ALL, "zh-CN")
        assertEquals(listOf("tv", "movie"), hits.map { it.mediaType })
        assertEquals(listOf("搜索结果中的简介", null), hits.map { it.overview })
        assertEquals("/3/search/multi", requests.single().encodedPath)
        assertEquals("K", requests.single().queryParameter("query"))
        assertEquals("zh-CN", requests.single().queryParameter("language"))
    }

    @Test fun typedSearchRecoversShortTitlesAndInfersTheMissingMediaType() = runBlocking {
        val requests = mutableListOf<HttpUrl>()
        val tmdb = client { url ->
            requests.add(url)
            when {
                url.encodedPath.endsWith("/movie") ->
                    """{"results":[{"id":3,"title":"86","genre_ids":[16]}]}"""
                url.queryParameter("page") == "1" ->
                    """{"total_pages":2,"results":[{"id":1,"name":"86","genre_ids":[18]}]}"""
                else -> """{"results":[{"id":2,"name":"86","genre_ids":[16]}]}"""
            }
        }
        assertEquals("tv", tmdb.searchTitles("86", SearchType.SERIES, "ja-JP").single().mediaType)
        assertEquals("movie", tmdb.searchTitles("86", SearchType.MOVIE, "en-US").single().mediaType)
        assertEquals(listOf("/3/search/tv", "/3/search/tv", "/3/search/movie"), requests.map { it.encodedPath })
        assertEquals(listOf("ja-JP", "ja-JP", "en-US"), requests.map { it.queryParameter("language") })
        assertEquals(listOf("1", "2", "1"), requests.map { it.queryParameter("page") })
    }

    @Test fun englishFallbackAlsoExcludesLiveActionAndStopsAtThePageLimit() = runBlocking {
        val languages = mutableListOf<String?>()
        val tmdb = client { url ->
            languages.add(url.queryParameter("language"))
            """{"total_pages":55,"results":[{"id":1,"title":"Test","genre_ids":[18]}]}"""
        }
        assertTrue(tmdb.searchTitles("Test", SearchType.MOVIE, "zh-CN").isEmpty())
        assertEquals(List(3) { "zh-CN" } + List(3) { "en-US" }, languages)
    }

    @Test fun cancellingAnEditReleasesTheCallerBeforeTheOldResponseArrives() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val tmdb = client {
            started.complete(Unit)
            release.await(5, TimeUnit.SECONDS)
            """{"results":[]}"""
        }
        try {
            val old = launch { tmdb.searchTitles("K", SearchType.ALL, "zh-CN") }
            withTimeout(2_000) {
                started.await()
                old.cancelAndJoin()
            }
            assertTrue(old.isCancelled)
        } finally {
            release.countDown()
        }
    }

    @Test fun librarySearchRespectsSeasonsLocalizedGenresAndImportedWorks() {
        val input = SearchInput(SearchMode.LIBRARY, SearchLanguage.CHINESE, "86", SearchType.SERIES)
        val season = EntryEntity(dedupeKey = "season", title = "第一季", parentTitle = "86", animeType = "season")
        assertTrue(input.matches(season))
        assertFalse(input.matches(season.copy(genresJson = """["剧情"]""")))
        for (genre in listOf("动画", "アニメーション", "Animation")) {
            assertTrue(input.matches(season.copy(genresJson = """["$genre"]""")))
        }
        val movie = season.copy(animeType = "movie", parentTitle = null, overview = "86")
        assertFalse(input.matches(movie))
        assertTrue(input.copy(type = SearchType.MOVIE).matches(movie))
    }

    private fun parent(id: Int, count: Int) = WorkIdentity(
        id, "tv", "series", releaseDate = "2024-01-01", declaredSeasonCount = count,
        seasons = (1..count).map { SeasonSummary(it, "S$it", 10, tmdbSeasonId = 40 + it) },
    )

    @Test fun removingSavedSeasonsRequiresTheCompleteConfirmedGroup() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        val series = EntryEntity(dedupeKey = "series", title = "系列", tmdbId = 42)
        val whole = dao.insert(series)
        val first = dao.insert(series.copy(dedupeKey = "s1", animeType = "season", seasonNumber = 1))
        val second = dao.insert(series.copy(dedupeKey = "s2", animeType = "season", seasonNumber = 2))
        val movie = dao.insert(series.copy(dedupeKey = "film", animeType = "movie", mediaType = "movie"))

        val incomplete = listOf(requireNotNull(dao.getById(first)))
        assertTrue(runCatching { repository.removeSearchEntries(incomplete, parent(42, 2)) }
            .exceptionOrNull() is SeasonIdentityConflict)
        val confirmed = listOf(whole, first, second).map { requireNotNull(dao.getById(it)) }
        dao.update(confirmed.last().copy(mediaType = "movie"))
        val failure = runCatching { repository.removeSearchEntries(confirmed, parent(42, 2)) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals(setOf(whole, first, second, movie), dao.getAllOnce().map { it.id }.toSet())
        dao.update(confirmed.last())
        repository.removeSearchEntries(confirmed, parent(42, 2))
        assertEquals(listOf(movie), dao.getAllOnce().map { it.id })
        repository.deleteEntry(movie)
    }

    @Test fun weeklyTrendPreservesRankingAndUsesTheLocalizedTypedEndpoints() = runBlocking {
        val requests = mutableListOf<HttpUrl>()
        val tmdb = client { url ->
            requests.add(url)
            """{"results":[
                {"id":1,"name":"Live action","genre_ids":[18]},
                {"id":9,"name":"First","genre_ids":[16],"popularity":2},
                {"id":4,"title":"Second","genre_ids":[16],"popularity":99},
                {"id":9,"name":"Duplicate","genre_ids":[16]},
                {"id":5,"name":"Missing genre"}
            ]}"""
        }
        val tv = tmdb.weeklyAnimation(SearchType.SERIES, "ja-JP")
        val movies = tmdb.weeklyAnimation(SearchType.MOVIE, "zh-CN")
        assertEquals(listOf(9, 4), tv.hits.map { it.tmdbId })
        assertEquals(listOf("tv", "tv"), tv.hits.map { it.mediaType })
        assertEquals(listOf("movie", "movie"), movies.hits.map { it.mediaType })
        assertEquals(listOf("/3/trending/tv/week", "/3/trending/movie/week"), requests.map { it.encodedPath })
        assertEquals(listOf("ja-JP", "zh-CN"), requests.map { it.queryParameter("language") })
    }

    @Test fun weeklyTrendFillsTheShelfAcrossPagesAndKeepsTheFirstRank() = runBlocking {
        val requested = mutableListOf<Int>()
        val tmdb = client { url ->
            val page = requireNotNull(url.queryParameter("page")).toInt()
            requested.add(page)
            val ids = if (page == 1) listOf(8, 4) else (1..20).toList()
            val hits = ids.joinToString(",") { """{"id":$it,"title":"Film $it","genre_ids":[16]}""" }
            """{"page":$page,"total_pages":5,"results":[{"id":100,"title":"Live","genre_ids":[18]},$hits]}"""
        }

        val batch = tmdb.weeklyAnimation(SearchType.MOVIE, "zh-CN")

        assertTrue(batch.complete)
        assertEquals(listOf(1, 2), requested)
        assertEquals(listOf(8, 4) + (1..12).filterNot { it == 8 || it == 4 }, batch.hits.map { it.tmdbId })
    }

    @Test fun weeklyTrendKeepsTheFirstPageWhenAnotherPageFails() = runBlocking {
        val tmdb = client { url ->
            if (url.queryParameter("page") == "2") throw IOException("offline")
            """{"page":1,"total_pages":3,"results":[{"id":8,"name":"Series","genre_ids":[16]}]}"""
        }
        val batch = tmdb.weeklyAnimation(SearchType.SERIES, "zh-CN")
        assertFalse(batch.complete)
        assertEquals(listOf(8), batch.hits.map { it.tmdbId })
        assertFalse(WeeklyAnimationSnapshot(System.currentTimeMillis(), batch.hits).isFresh(System.currentTimeMillis()))
    }

    @Test fun weeklyTrendTreatsARepeatedPageAsAnIncompleteRefresh() = runBlocking {
        val tmdb = client {
            """{"page":1,"total_pages":4,"results":[{"id":8,"name":"Series","genre_ids":[16]}]}"""
        }

        val batch = tmdb.weeklyAnimation(SearchType.SERIES, "zh-CN")

        assertFalse(batch.complete)
        assertEquals(listOf(8), batch.hits.map { it.tmdbId })
    }

    @Test fun weeklyCacheKeepsIndependentSnapshotsOnFailureAndSkipsFreshRequests() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val cache = context.getSharedPreferences("tmdb_weekly_animation_cache", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val hit = SearchHit(9, "tv", "Cached animation", null, null, null, 0.0)
        val stale = WeeklyAnimationSnapshot(now - TimeUnit.HOURS.toMillis(7), listOf(hit))
        val freshEmpty = WeeklyAnimationSnapshot(now, emptyList(), version = 2)
        cache.edit()
            .putString("week_tv_ja-JP", Json.encodeToString(stale))
            .putString("week_movie_ja-JP", Json.encodeToString(freshEmpty))
            .commit()
        val paths = mutableListOf<String>()
        val repository = WeeklyAnimationRepository(context, client {
            paths.add(it.encodedPath)
            throw IOException("offline")
        })

        val movies = repository.observe(SearchType.MOVIE, "ja-JP", hasKey = true).toList().single()
        assertEquals(freshEmpty, movies.snapshot)
        assertNull(movies.issue)
        assertTrue(paths.isEmpty())
        val tv = repository.observe(SearchType.SERIES, "ja-JP", hasKey = true).toList()
        assertTrue(tv.first().loading)
        assertEquals(stale, tv.last().snapshot)
        assertEquals(WeeklyAnimation.Issue.NETWORK, tv.last().issue)
        assertEquals(List(2) { "/3/trending/tv/week" }, paths)
        paths.clear()
        val noKey = repository.observe(SearchType.SERIES, "ja-JP", hasKey = false).toList().single()
        assertEquals(stale, noKey.snapshot)
        assertEquals(WeeklyAnimation.Issue.MISSING_KEY, noKey.issue)
        assertTrue(paths.isEmpty())
    }

    @Test fun sameTitleVersionsKeepDistinctEntriesThroughSearchAndBackupRestore() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        val earlier = SearchHit(9042, "tv", "Same title", null, 1989, null, 0.0)
        val later = earlier.copy(tmdbId = 9043, year = 2024)
        val firstId = repository.addFromSearch(earlier)
        val secondId = repository.addFromSearch(later)
        assertNotEquals(firstId, secondId)
        assertEquals(secondId, repository.addFromSearch(later.copy(title = "Localized title")))

        repository.importLibrary(AniShelfExport(entries = listOf(
            ExportEntry(title = earlier.title, tmdbId = earlier.tmdbId, releaseYear = 1989, notes = "Earlier review"),
            ExportEntry(title = later.title, tmdbId = later.tmdbId, releaseYear = 2024, notes = "Later review"),
        )))

        assertEquals("Earlier review", dao.getById(firstId)?.notes)
        assertEquals("Later review", dao.getById(secondId)?.notes)
        repository.deleteEntries(listOf(firstId, secondId))
    }

    @Test fun rematchedMoviesStaySeparateFromTvWithTheSameId() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        val tv = SearchHit(4242, "tv", "Series", null, null, null, 0.0)
        val film = repository.addFromSearch(tv)
        // Seed a historical cross-namespace match. New rematches cannot create one.
        dao.update(requireNotNull(dao.getById(film)).copy(mediaType = "movie"))
        val season = dao.insert(EntryEntity(
            dedupeKey = "rematched-season", title = "Film", animeType = "season", seasonNumber = 2,
            mediaType = "movie", tmdbId = tv.tmdbId, notes = "Keep me",
        ))
        val whole = repository.addFromSearch(tv)
        assertNotEquals(film, whole)
        val duplicate = runCatching { repository.addFromSearch(tv.copy(mediaType = "movie")) }
        assertTrue(duplicate.exceptionOrNull() is SeasonIdentityConflict)
        val states = searchAddStates(dao.getAllOnce())
        val movies = states.getValue("movie" to tv.tmdbId)
        assertTrue(movies.wholeAdded)
        assertFalse(movies.canManageSeasons)
        assertEquals(setOf(film, season), movies.entries.map { it.id }.toSet())
        assertEquals(whole, states.getValue("tv" to tv.tmdbId).entries.single().id)
        val moviesOnly = SearchInput(SearchMode.LIBRARY, SearchLanguage.CHINESE, tv.title, SearchType.MOVIE)
        assertTrue(moviesOnly.matches(requireNotNull(dao.getById(film))))
        assertFalse(moviesOnly.matches(requireNotNull(dao.getById(whole))))
        val before = listOf(dao.getById(film), dao.getById(season))
        repository.removeSearchSeason(parent(tv.tmdbId, 2), 1, dao.seriesEntries(tv.tmdbId))
        assertEquals(before, listOf(dao.getById(film), dao.getById(season)))
        assertNull(dao.getById(whole))
        val retained = dao.seriesEntries(tv.tmdbId).single()
        assertEquals(2, retained.seasonNumber)
        assertEquals("tv", retained.mediaType)
        assertNotEquals(season, retained.id)
        repository.removeSearchEntries(searchAddStates(dao.getAllOnce()).getValue("tv" to tv.tmdbId).entries, parent(tv.tmdbId, 2))
        assertEquals(before, listOf(dao.getById(film), dao.getById(season)))
        repository.deleteEntries(listOf(film, season))
    }

    @Test fun backupRestoreKeepsRematchedNamespaceEvenWhenLocalTypesAndTitlesMatch() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        val tv = SearchHit(4243, "tv", "Shared title", null, null, null, 0.0)
        val film = repository.addFromSearch(tv)
        dao.update(requireNotNull(dao.getById(film)).copy(mediaType = "movie", notes = "Film"))
        repository.importLibrary(AniShelfExport(entries = listOf(
            ExportEntry(title = tv.title, tmdbId = tv.tmdbId, notes = "TV"),
        )))
        val backup = repository.exportLibrary(includeImages = false).entries.filter { it.tmdbId == tv.tmdbId }
        assertEquals(2, backup.size)
        assertEquals("https://www.themoviedb.org/movie/4243", backup.single { it.notes == "Film" }.detailsURL)
        repository.deleteEntries(dao.getAllOnce().filter { it.tmdbId == tv.tmdbId }.map { it.id })
        repository.importLibrary(AniShelfExport(entries = backup))
        val restored = dao.getAllOnce().filter { it.tmdbId == tv.tmdbId }
        assertEquals(mapOf("movie" to "Film", "tv" to "TV"), restored.associate { it.mediaType to it.notes })
        repository.deleteEntries(restored.map { it.id })
    }

    @Test fun restoringLinkedAndUnlinkedEditionsKeepsTheirDataInEitherOrder() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        val title = "Shared editions"
        val older = ExportEntry(title = title, releaseYear = 1989, notes = "Original", watchStatus = "watched",
            androidCurrentEpisode = 8, score = 4.0)
        repository.importLibrary(AniShelfExport(entries = listOf(older)))
        val newer = repository.addFromSearch(SearchHit(8341, "tv", title, null, 2024, null, 0.0))
        dao.update(requireNotNull(dao.getById(newer)).copy(notes = "Remake", currentEpisode = 1))
        val backup = repository.exportLibrary(includeImages = false).entries.filter { it.title == title }
        assertEquals(2, backup.size)
        suspend fun clearEditions() = repository.deleteEntries(dao.getAllOnce().filter { it.title == title }.map { it.id })
        try {
            val sorted = backup.sortedBy { it.releaseYear }
            for (order in listOf(sorted, sorted.reversed())) {
                for (batches in listOf(listOf(order), order.chunked(1))) {
                    clearEditions()
                    repeat(2) {
                        for (batch in batches) repository.importLibrary(AniShelfExport(entries = batch))
                        val editions = dao.getAllOnce().filter { it.title == title }
                        assertEquals(2, editions.size)
                        val original = editions.single { it.tmdbId == null }
                        val remake = editions.single { it.tmdbId == 8341 }
                        assertEquals(1989, original.year)
                        assertEquals("Original", original.notes)
                        assertEquals(8, original.currentEpisode)
                        assertEquals(8.0, original.score)
                        assertEquals("watched", original.watchStatus)
                        assertEquals(2024, remake.year)
                        assertEquals("Remake", remake.notes)
                        assertEquals(1, remake.currentEpisode)
                        assertNull(remake.score)
                    }
                }
            }
        } finally {
            clearEditions()
        }
    }

    @Test fun restoringUndatedEntriesNeverUpgradesAnUnlinkedNamesake() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        val local = ExportEntry(title = "Undated work", notes = "Old")
        val linked = local.copy(tmdbId = 8343, notes = "New")
        suspend fun editions() = dao.getAllOnce().filter { it.title == local.title }
        try {
            for (order in listOf(listOf(linked, local), listOf(local, linked))) {
                repository.importLibrary(AniShelfExport(entries = order))
                assertEquals(2, editions().size)
                assertEquals("Old", editions().single { it.tmdbId == null }.notes)
                assertEquals("New", editions().single { it.tmdbId == 8343 }.notes)
            }
            repository.deleteEntries(editions().map { it.id })
            repository.importLibrary(AniShelfExport(entries = listOf(local)))
            val id = editions().single().id
            repository.importLibrary(AniShelfExport(entries = listOf(linked.copy(notes = null))))
            assertEquals(2, editions().size)
            val original = editions().single { it.id == id }
            assertNull(original.tmdbId)
            assertEquals("Old", original.notes)
            assertEquals(8343, editions().single { it.id != id }.tmdbId)
        } finally {
            repository.deleteEntries(editions().map { it.id })
        }
    }

    @Test fun splittingNewSeriesKeepsSpecialsKnownOnlyToTheRemoteCatalog() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        val hit = SearchHit(8342, "tv", "New series", null, 2024, null, 0.0)
        val whole = repository.addFromSearch(hit)
        val detail = client {
            """{"first_air_date":"2024-01-01","number_of_seasons":1,"seasons":[
                {"id":40,"season_number":0,"episode_count":3,"name":"Specials"},
                {"id":41,"season_number":1,"episode_count":12,"name":"First"}
            ]}"""
        }.tvDetails(hit.tmdbId)
        val seasons = repository.tvCollectionDetails(hit, detail)
        assertEquals(listOf(1), seasons.choices.map { it.seasonNumber })
        assertNull(dao.getById(whole)?.seasonsJson)
        repository.removeSearchSeason(seasons.parent, 1, dao.seriesEntries(hit.tmdbId))
        val retained = dao.seriesEntries(hit.tmdbId)
        assertEquals(listOf(0), retained.map { it.seasonNumber })
        assertEquals(40, retained.single().tmdbSeasonId)
        assertEquals(3, retained.single().totalEpisodes)
        repository.deleteEntry(retained.single().id)
    }

    @Test fun librarySuggestionUsesTheMatchedMediaType() {
        val entry = EntryEntity(dedupeKey = "old", title = "Title", animeType = "series", mediaType = "movie", tmdbId = 4)
        assertEquals("动画电影", entry.suggestionKind)
        assertEquals("TV 动画", entry.copy(animeType = "movie", mediaType = "tv").suggestionKind)
        assertEquals("TV 动画", entry.copy(tmdbId = null).suggestionKind)
    }

    @Test fun weeklyPosterUsesTheWholeMovieStatusAfterRematchingASeason() {
        val hit = SearchHit(4, "movie", "Title", null, 2024, null, 0.0)
        val entry = EntryEntity(dedupeKey = "old", title = hit.title, animeType = "season", seasonNumber = 1,
            mediaType = "movie", tmdbId = hit.tmdbId, watchStatus = "watched")
        val movie = SearchHubViewModel.AddState(listOf(entry))
        assertEquals("看过", weeklyPosterStatus(hit, movie))
        val tv = SearchHubViewModel.AddState(listOf(entry.copy(mediaType = "tv")))
        assertEquals("已加入部分", weeklyPosterStatus(hit.copy(mediaType = "tv"), tv))
        assertEquals("2024", weeklyPosterStatus(hit, SearchHubViewModel.AddState()))
    }

    @Test fun splittingKeepsSpecialsWithOnlyRestoredProgressOrCachedEpisodes() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val dao = app.container.db.entryDao()
        val repository = app.container.repository
        repository.importLibrary(AniShelfExport(entries = listOf(
            ExportEntry(title = "Restored", tmdbId = 801, androidEpisodeWatchBaselineV1 = mapOf(0 to 2)),
        )))
        val cache = """[{"seasonNumber":0,"number":1,"title":"Special"}]"""
        dao.insert(EntryEntity(dedupeKey = "cached", title = "Cached", tmdbId = 802, episodesJson = cache))
        for (id in listOf(801, 802)) {
            repository.removeSearchSeason(parent(id, 1), 1, dao.seriesEntries(id))
            assertEquals(listOf(0), dao.seriesEntries(id).map { it.seasonNumber })
        }
        assertEquals(2, dao.seriesEntries(801).single().currentEpisode)
        assertEquals(1, dao.seriesEntries(802).single().totalEpisodes)
        repository.deleteEntries((dao.seriesEntries(801) + dao.seriesEntries(802)).map { it.id })
    }

    @Test fun removingSeasonSplitsWholeAndKeepsOtherSeasonsAndTheirData() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val db = app.container.db
        val dao = db.entryDao()
        val repository = app.container.repository
        val series = EntryEntity(
            dedupeKey = "split-whole", title = "Series", tmdbId = 7242, notes = "Series review",
            currentEpisode = 2, seasonProgressJson = """{"3":4}""",
        )
        val original = dao.insert(series)
        val removedDuplicate = dao.insert(series.copy(dedupeKey = "split-s2", animeType = "season", seasonNumber = 2))
        val movie = dao.insert(series.copy(dedupeKey = "split-film", animeType = "movie", mediaType = "movie"))
        val unrelated = repository.addFromSearch(
            SearchHit(7243, "tv", series.title, null, null, null, 0.0),
            SeasonSummary(3, "Season 3", 10),
        )
        val first = repository.addFromSearch(
            SearchHit(7242, "tv", series.title, null, null, null, 0.0),
            SeasonSummary(1, "Season 1", 10),
        )
        dao.update(requireNotNull(dao.getById(first)).copy(currentEpisode = 0))
        db.episodeWatchDao().put(listOf(EpisodeWatch(original, 3, 5, true, 8)))
        db.episodeFavoriteDao().add(EpisodeFavoriteEntity(original, 3, 5))
        db.episodeNoteDao().upsertAll(listOf(
            EpisodeNoteEntity(original, 3, 5, "Third season", 9),
            EpisodeNoteEntity(original, 0, 0, "Work note", 10),
        ))
        repository.removeSearchSeason(parent(7242, 3), 2, dao.seriesEntries(7242))

        assertNull(dao.getById(original))
        assertNull(dao.getById(removedDuplicate))
        assertNotNull(dao.getById(movie))
        val seasons = dao.seriesEntries(7242).associateBy { it.seasonNumber }
        assertEquals(setOf(1, 3), seasons.keys)
        assertEquals("Series review", seasons.getValue(1).notes)
        assertEquals(first, seasons.getValue(1).id)
        assertEquals("Work note", db.episodeNoteDao().getFor(first).single().text)
        assertEquals(2, seasons.getValue(1).currentEpisode)
        assertEquals(7243, dao.getById(unrelated)?.tmdbId)
        val third = seasons.getValue(3)
        assertEquals(4, third.currentEpisode)
        assertTrue(db.episodeWatchDao().records(third.id).single().watched)
        assertTrue(db.episodeFavoriteDao().isFavorite(third.id, 3, 5))
        assertEquals("Third season", db.episodeNoteDao().getFor(third.id).single().text)
        repository.deleteEntries(seasons.values.map { it.id } + listOf(movie, unrelated))
    }

    @Test fun previewUsesTypedLocalizedDetailsAndReadsProductionAndCredits() = runBlocking {
        val tmdb = client { url ->
            assertEquals("/3/movie/42", url.encodedPath)
            assertEquals("zh-CN", url.queryParameter("language"))
            assertEquals("credits", url.queryParameter("append_to_response"))
            """{"poster_path":"/poster.jpg","backdrop_path":"/still.jpg","overview":"Overview",
                "production_countries":[{"iso_3166_1":"JP"}],
                "production_companies":[{"name":"Studio"}],
                "genres":[{"id":16,"name":"动画"},{"id":35,"name":"喜剧"},{"id":28,"name":"动作"}],
                "credits":{"cast":[{"name":"Actor","character":"Role"}],"crew":[{"name":"Crew","job":"Director"}]}}"""
        }
        val preview = tmdb.searchWorkDetails(SearchHit(42, "movie", "Film", null, null, null, 0.0), "zh-CN")
        assertEquals("/still.jpg", preview.backdropPath)
        assertEquals(listOf("JP"), preview.regions)
        assertEquals(listOf("Studio"), preview.companies)
        assertEquals(listOf("喜剧", "动作"), preview.genres)
        assertEquals("Role", preview.credits.characters.single().character)
        assertEquals("Director", preview.credits.staff.single().job)
    }

    @Test fun previewKeepsOriginalWritingAndDirectionWhenCrewIsCrowded() = runBlocking {
        val directors = (1..14).joinToString(",") { """{"name":"Director $it","job":"Series Director"}""" }
        val tmdb = client {
            """{"credits":{"crew":[$directors,
                  {"name":"Original author","job":"Original Story"},
                  {"name":"Script leads","job":"Series Composition"},
                  {"name":"Other","job":"Producer"}]}}"""
        }
        val preview = tmdb.searchWorkDetails(SearchHit(42, "tv", "Series", null, null, null, 0.0), "zh-CN")
        assertEquals(
            listOf("Original author", "Script leads", "Director 1", "Director 2", "Director 3"),
            preview.credits.staff.map { it.name },
        )
    }

    @Test fun previewHidesOnlyTrailingVoiceMarkers() {
        assertEquals("Tanjirō Kamado", previewCharacterName("Tanjirō Kamado (voice)"))
        assertEquals("主角", previewCharacterName("主角（VOICE） "))
        assertEquals("Actor (young) / Actor", previewCharacterName("Actor (young) / Actor (voice)"))
        assertEquals("Voice (voice) Actor", previewCharacterName("Voice (voice) Actor"))
    }

    @Test fun previewRequiresANewDownwardGestureStartingAtTheTop() = runBlocking {
        var scrolled = true
        val connection = PreviewContentScroll { scrolled }
        val zero = androidx.compose.ui.geometry.Offset.Zero
        val down = androidx.compose.ui.geometry.Offset(0f, 25f)
        val up = androidx.compose.ui.geometry.Offset(0f, -25f)
        val user = androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput
        val sideEffect = androidx.compose.ui.input.nestedscroll.NestedScrollSource.SideEffect
        val velocity = androidx.compose.ui.unit.Velocity(0f, 120f)
        val stopped = androidx.compose.ui.unit.Velocity.Zero

        connection.beginGesture()
        assertEquals(down, connection.onPostScroll(zero, down, user))
        scrolled = false
        assertEquals(down, connection.onPostScroll(down, down, user))
        assertEquals(down, connection.onPostScroll(zero, down, sideEffect))
        assertEquals(up, connection.onPostScroll(zero, up, user))
        assertEquals(velocity, connection.onPostFling(stopped, velocity))
        connection.beginGesture()
        assertEquals(zero, connection.onPostScroll(zero, down, user))
        assertEquals(stopped, connection.onPostFling(stopped, velocity))
        assertEquals(velocity, connection.onPostFling(stopped, velocity))
    }

    @Test fun historyIgnoresWhitespaceDeduplicatesAndKeepsTenQueries() {
        assertEquals(listOf("K", "86"), updatedHistory(listOf("86", "k"), " K "))
        assertEquals(emptyList<String>(), updatedHistory(emptyList(), "  "))
        assertEquals(10, updatedHistory((1..10).map { it.toString() }, "K").size)
    }
}
