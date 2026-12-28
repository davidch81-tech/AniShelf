package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.EntryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedControlsTest {
    @Test
    fun tmdbLinksFollowTheCurrentMatchAcrossMediaTypes() {
        val entry = EntryEntity(title = "Example", dedupeKey = "test", tmdbId = 42,
            animeType = "movie", mediaType = "tv")
        assertEquals("https://www.themoviedb.org/tv/42", tmdbPageUrl(entry))
        val season = entry.copy(animeType = "season", seasonNumber = 2)
        assertEquals("https://www.themoviedb.org/tv/42/season/2", tmdbPageUrl(season))
        assertEquals("https://www.themoviedb.org/movie/42", tmdbPageUrl(season.copy(mediaType = "movie")))
    }

    @Test
    fun reminderShowsOnlyTheMinutesThatCanBeSaved() {
        assertEquals(0, parseReminderMinutes("0"))
        assertEquals(120, parseReminderMinutes("120"))
        assertEquals(5, parseReminderMinutes("05"))
        for (invalid in listOf("", "121", "-1", "1.5", "1a2", "999999999999")) {
            assertNull(parseReminderMinutes(invalid))
        }
    }

    @Test
    fun posterFallbackHandlesAbsentPathsAndFullUnicodeCodePoints() {
        assertNull(posterUrl(null))
        assertNull(posterUrl("  "))
        assertEquals("https://image.tmdb.org/t/p/w780/a.jpg", posterUrl("/a.jpg", 780))
        assertEquals("", artworkInitial("   "))
        assertEquals("月", artworkInitial(" 月光"))
        assertEquals("🌙", artworkInitial("  🌙夜"))
    }
}
