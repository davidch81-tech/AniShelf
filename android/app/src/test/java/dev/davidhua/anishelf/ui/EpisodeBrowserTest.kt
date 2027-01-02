package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.*
import org.junit.Assert.*
import org.junit.Test

class EpisodeBrowserTest {
    private val episodes = (1..1203).map { EpisodeInfo(it, title = "Episode $it") }

    @Test fun activeSeasonRefreshOverlaysCachedRowsAndIgnoresAdjacentPreloads() {
        val adjacent = setOf(1, 3)
        val current = adjacent + 2
        assertEquals(EpisodeProgress.None, episodeProgress(2, adjacent, false, recordsReady = true, hasEpisodes = true))
        assertEquals(EpisodeProgress.Overlay, episodeProgress(2, current, false, recordsReady = true, hasEpisodes = true))
        assertEquals(EpisodeProgress.Overlay, episodeProgress(2, adjacent, true, recordsReady = true, hasEpisodes = true))
        assertEquals(EpisodeProgress.Inline, episodeProgress(2, current, false, recordsReady = true, hasEpisodes = false))
        assertEquals(EpisodeProgress.Inline, episodeProgress(2, current, false, recordsReady = false, hasEpisodes = true))
    }

    @Test fun adjacentPreloadTargetsChangeWhenSeasonMetadataArrives() {
        val cached = listOf(EpisodeInfo(1, 2, "Cached"))
        val entry = EntryEntity(dedupeKey = "series", title = "Series", seasonNumber = 2)
        fun neighbors(item: EntryEntity): List<Int> {
            val numbers = episodeSeasons(item, cached).map { it.seasonNumber }
            return adjacentSeasons(numbers, numbers.indexOf(2))
        }
        assertTrue(neighbors(entry).isEmpty())
        val loaded = entry.copy(seasonsJson = """[{"seasonNumber":0,"name":"SP","episodeCount":1},
            {"seasonNumber":2,"name":"S2","episodeCount":1},{"seasonNumber":4,"name":"S4","episodeCount":1}]""")
        assertEquals(listOf(0, 4), neighbors(loaded))
    }

    @Test fun jumpsUseVisibleIndicesAndHandleShortAndLongTails() {
        assertTrue(episodeRanges(episodes.take(12), 12).isEmpty())
        assertEquals(EpisodeRange(151, 167, 150), episodeRanges(episodes.take(167), 167).last())
        assertEquals(EpisodeRange(1201, 1203, 1200), episodeRanges(episodes, 1203).last())
        val filtered = episodes.filter { it.number == 3 || it.number == 1051 }
        assertEquals(EpisodeRange(1051, 1100, 1), episodeRanges(filtered, 1203).last())
        assertEquals(1, episodeAnchor(filtered, 80))
        assertEquals(1, episodeAnchor(filtered, 1203))
    }

    @Test fun initialScrollLeavesWatchedContextBeforeTheFirstGap() {
        val season = episodes.take(23)
        assertEquals(12, viewingProgressIndex(season, SeasonWatch(14, emptyMap()), 23))
        assertEquals(0, viewingProgressIndex(season, SeasonWatch(14, mapOf(3 to false, 18 to true)), 23))
        assertEquals(22, viewingProgressIndex(season, SeasonWatch(23, emptyMap()), 23))
        assertEquals(0, viewingProgressIndex(season, SeasonWatch(0, emptyMap()), 23))
        assertEquals(0, viewingProgressIndex(season.filter { it.number in listOf(1, 5, 8) },
            SeasonWatch(2, emptyMap()), 23))
        assertEquals(1, viewingProgressIndex(season.filter { it.number in listOf(4, 12, 15, 16) },
            SeasonWatch(14, emptyMap()), 23))
    }

    @Test fun initialScrollWaitsForTheGapAndEarlierWatchedEpisodes() {
        val watch = SeasonWatch(14, emptyMap())
        assertEquals(setOf(13, 15), viewingProgressLoadTargets(watch, 23))
        assertEquals(setOf(13, 15), viewingProgressLoadTargets(watch, 0))
        assertNull(viewingProgressIndex(episodes.take(5), watch, 23, waitForProgress = true))
        assertNull(viewingProgressIndex(episodes.take(14), watch, 23, waitForProgress = true))
        assertNull(viewingProgressIndex(episodes.filter { it.number in setOf(5, 15) },
            watch, 23, waitForProgress = true))
        assertEquals(12, viewingProgressIndex(episodes.take(23), watch, 23, waitForProgress = true))
        assertEquals(1, viewingProgressIndex(episodes.filter { it.number in setOf(4, 12, 15) },
            watch, 23, waitForProgress = true))
    }

    @Test fun completedSeasonsWaitForTheLastEpisodeWhenLoading() {
        val watch = SeasonWatch(23, emptyMap())
        assertEquals(setOf(23), viewingProgressLoadTargets(watch, 23))
        assertNull(viewingProgressIndex(episodes.take(5), watch, 23, waitForProgress = true))
        assertEquals(4, viewingProgressIndex(episodes.take(5), watch, 23))
        assertEquals(22, viewingProgressIndex(episodes.take(23), watch, 23, waitForProgress = true))
    }

    @Test fun initialScrollWaitsUntilTheCompletedLoadReachesTheList() {
        val watch = SeasonWatch(14, emptyMap())
        val cached = episodes.take(5)
        val full = episodes.take(23)
        val completedNumbers = full.map { it.number }.toSet()

        for (snapshot in listOf(null, completedNumbers)) {
            val waiting = viewingProgressLoadPending(cached.map { it.number }.toSet(), snapshot)
            assertTrue(waiting)
            assertNull(viewingProgressIndex(cached, watch, 23, waitForProgress = waiting))
        }
        val waiting = viewingProgressLoadPending(completedNumbers, completedNumbers)
        assertFalse(waiting)
        assertEquals(12, viewingProgressIndex(full, watch, 23, waitForProgress = waiting))
    }

    @Test fun aSettledLoadFallsBackWhenTheNextEpisodeIsNotAvailable() {
        val aired = episodes.take(15)
        val watch = SeasonWatch(15, emptyMap())
        val published = aired.map { it.number }.toSet()
        assertFalse(viewingProgressLoadPending(published, published))
        assertEquals(13, viewingProgressIndex(aired, watch, 0,
            waitForProgress = viewingProgressLoadPending(published, published)))

        val sparse = episodes.filter { it.number in setOf(5, 12, 21) }
        assertEquals(1, viewingProgressIndex(sparse, watch, 23))
        val completed = episodes.filter { it.number == 21 || it.number == 30 }
        assertEquals(0, viewingProgressIndex(completed, SeasonWatch(23, emptyMap()), 23))
    }

    @Test fun aSecondDragFromASelectedEpisodeRemovesTheCrossedRange() {
        val add = EpisodeDragAction.forStart(selected = false)
        val selected = add.applyTo(setOf(2, 9), 3..7)
        assertEquals(setOf(2, 3, 4, 5, 6, 7, 9), selected)

        val remove = EpisodeDragAction.forStart(selected = 7 in selected)
        val remaining = remove.applyTo(selected, 5..7)
        assertEquals(setOf(2, 3, 4, 9), remaining)
        assertEquals(remaining, remove.applyTo(remaining, 5..8))
        assertEquals(setOf(2, 3, 4, 5, 9), EpisodeDragAction.forStart(5 in remaining).applyTo(remaining, 5..5))
    }

    @Test fun aLinkedSeasonCanOpenBeforeItsMetadataLoads() {
        val entry = EntryEntity(dedupeKey = "series", title = "Series")
        val seasons = episodeSeasons(entry, emptyList(), initialSeason = 3)
        assertEquals(listOf(1, 3), seasons.map { it.seasonNumber })
    }

    @Test fun detailPickerUsesThirtyEpisodePagesAndKeepsPartialSeasonIndices() {
        val season = episodes.take(72)
        assertTrue(episodeRanges(season.take(30), 30, EpisodePickerPageSize).isEmpty())
        assertEquals(
            listOf(EpisodeRange(1, 30, 0), EpisodeRange(31, 60, 30), EpisodeRange(61, 72, 60)),
            episodeRanges(season, 72, EpisodePickerPageSize),
        )
        val cached = season.filter { it.number in setOf(30, 31, 72) }
        assertEquals(
            listOf(EpisodeRange(1, 30, 0), EpisodeRange(31, 60, 1), EpisodeRange(61, 72, 2)),
            episodeRanges(cached, 72, EpisodePickerPageSize),
        )
    }

    @Test fun filtersIntersectWithinCurrentSeasonAndSupportExactNumbers() {
        val watch = SeasonWatch(0, mapOf(13 to true, 80 to true))
        val filter = EpisodeFilter("episode", WatchFilter.Seen, true, true)
        val favorites = setOf(3, 13, 80)
        val notes = setOf(3, 80)
        assertEquals(listOf(80), filter.apply(episodes, watch, favorites, notes).map { it.number })
        assertEquals(listOf(3), filter.copy(query = "第 3 集", status = WatchFilter.Unseen)
            .apply(episodes, watch, favorites, notes).map { it.number })
        assertTrue(filter.apply(emptyList(), watch, favorites, notes).isEmpty())
    }

    @Test fun numericSearchIsExact() {
        val found = EpisodeFilter("13", WatchFilter.All, false, false)
            .apply(episodes, SeasonWatch(0, emptyMap()), emptySet(), emptySet())
        assertEquals(13, found.single().number)
    }

    @Test fun specialsCachedOutsideMetadataAreSelectable() {
        val entry = EntryEntity(dedupeKey = "test", title = "Series",
            seasonsJson = """[{"seasonNumber":1,"name":"Season 1","episodeCount":167}]""")
        val seasons = episodeSeasons(entry, listOf(EpisodeInfo(1, 0, "SP")))
        assertEquals(listOf(0, 1), seasons.map { it.seasonNumber })
        assertEquals(167, seasons.last().episodeCount)
    }

    @Test fun manualWatchRangeWorksWithoutAnyEpisodeMetadata() {
        val entry = EntryEntity(id = 4, dedupeKey = "manual", title = "Unmatched")
        assertTrue(MetadataCodec.episodes(entry).isEmpty())
        assertNull(entry.tmdbId)
        val range = checkNotNull(manualWatchRange(" 8 ", "10"))
        val marked = watchEdits(entry, 1, range.toSet(), true, emptyList(), 10).map { it.after }
        val one = checkNotNull(manualWatchRange("9", ""))
        val unmarked = watchEdits(entry, 1, one.toSet(), false, marked, 11).single().after
        val watch = entry.watchFor(1, marked.filterNot { it.number == 9 } + unmarked)
        assertEquals(listOf(8, 10), (1..12).filter(watch::watched))
        assertNull(manualWatchRange("0", "1"))
        assertNull(manualWatchRange("8", "7"))
        assertNull(manualWatchRange("8", "bad"))
        assertNull(manualWatchRange("1", Int.MAX_VALUE.toString()))
        assertEquals(Int.MAX_VALUE..Int.MAX_VALUE, manualWatchRange(Int.MAX_VALUE.toString(), ""))
    }

    @Test fun standaloneSeasonNeverOffersUnownedCachedOrRequestedSeasons() {
        val own = EntryEntity(dedupeKey = "standalone", title = "S2", animeType = "season", seasonNumber = 2,
            seasonsJson = """[{"seasonNumber":1,"name":"S1","episodeCount":26},
                {"seasonNumber":2,"name":"S2","episodeCount":7},{"seasonNumber":3,"name":"S3","episodeCount":11}]""")
        val cached = listOf(EpisodeInfo(1, 3, "Other"), EpisodeInfo(1, 4, "Later"))
        val seasons = episodeSeasons(own, cached, initialSeason = 3)
        assertEquals(2, seasons.single().seasonNumber)
        assertEquals(7, seasons.single().episodeCount)
        assertTrue(adjacentSeasons(seasons.map { it.seasonNumber }, 0).isEmpty())
        assertEquals(0, episodeSeasons(own.copy(seasonNumber = 0), cached).single().seasonNumber)
        assertEquals(listOf(1, 2, 3, 4), episodeSeasons(own.copy(animeType = "series", seasonNumber = null),
            cached).map { it.seasonNumber })
    }
}
