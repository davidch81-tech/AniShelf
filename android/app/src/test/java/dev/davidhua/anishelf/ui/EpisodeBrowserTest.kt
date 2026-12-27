package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.*
import org.junit.Assert.*
import org.junit.Test

class EpisodeBrowserTest {
    private val episodes = (1..1203).map { EpisodeInfo(it, title = "Episode $it") }

    @Test fun jumpsUseVisibleIndicesAndHandleShortAndLongTails() {
        assertTrue(episodeRanges(episodes.take(12), 12).isEmpty())
        assertEquals(EpisodeRange(151, 167, 150), episodeRanges(episodes.take(167), 167).last())
        assertEquals(EpisodeRange(1201, 1203, 1200), episodeRanges(episodes, 1203).last())
        val filtered = episodes.filter { it.number == 3 || it.number == 1051 }
        assertEquals(EpisodeRange(1051, 1100, 1), episodeRanges(filtered, 1203).last())
        assertEquals(1, episodeAnchor(filtered, 80))
        assertEquals(1, episodeAnchor(filtered, 1203))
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

    @Test fun intervalsRequireAllNumbersAndNumericSearchIsExact() {
        val cached = listOf(1, 2, 4, 5, 6)
        assertFalse(isContinuousRange(cached, 1, 6))
        assertFalse(isContinuousRange(cached, 3, 6))
        assertFalse(isContinuousRange(cached, 6, 1))
        assertTrue(isContinuousRange(cached, 4, 6))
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
}
