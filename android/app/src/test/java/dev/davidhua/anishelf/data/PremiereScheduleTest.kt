package dev.davidhua.anishelf.data

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PremiereScheduleTest {
    private val today = LocalDate.parse("2026-12-23")

    @Test
    fun laterDistributionOfAnAiredEpisodeCannotCreateACalendarEntryOrAlarm() {
        val international = Instant.parse("2026-12-24T12:25:00Z").toEpochMilli()
        val entry = EntryEntity(
            dedupeKey = "welsh-shedar",
            title = "Welsh & Shedar",
            episodesJson = Json.encodeToString(listOf(
                EpisodeInfo(9, 1, "Apple Compote", "2026-11-27"),
                EpisodeInfo(12, 1, "Welsh & Shedar", "2026-12-18"),
            )),
            nextAirAtMillis = international,
            upcomingAirJson = AiringCodec.encode(listOf(AiringEpisode(international, 1, 9, "Apple Compote"))),
        )

        val premieres = entry.premiereSchedule(today)
        assertEquals(listOf("2026-11-27", "2026-12-18"), premieres.map { it.date.toString() })
        assertEquals(listOf(null, null), premieres.map { it.atMillis })
        assertNull(entry.confirmedAlarmPremiere(today))
    }

    @Test
    fun restoresAnExactTimeOnlyForTheMatchingSeasonAndPremiereDate() {
        val correct = Instant.parse("2026-12-26T23:45:00Z").toEpochMilli()
        val repeated = Instant.parse("2026-12-28T01:00:00Z").toEpochMilli()
        val entry = EntryEntity(
            dedupeKey = "ongoing",
            title = "Ongoing series",
            nextAirDate = "2026-12-27",
            nextAirSeason = 2,
            nextAirEpisode = 3,
            nextAirAtMillis = correct,
            upcomingAirJson = AiringCodec.encode(listOf(
                AiringEpisode(correct, 1, 3, "Different season", "2026-12-27"),
                AiringEpisode(repeated, 2, 3, "Rebroadcast", "2026-12-28"),
                AiringEpisode(correct, 2, 3, "Premiere", "2026-12-27"),
            )),
        )

        assertEquals(correct, entry.confirmedAlarmPremiere(today)?.atMillis)
        assertEquals(emptyList<EpisodePremiere>(), entry.copy(seriesStatus = "Ended").premiereSchedule(today))
        assertEquals(emptyList<EpisodePremiere>(), entry.copy(seasonNumber = 1).premiereSchedule(today))
    }

    @Test
    fun ignoresAnUpstreamTimeWithoutAPremiereDate() {
        val time = Instant.parse("2026-12-24T12:25:00Z").toEpochMilli()
        val entry = EntryEntity(
            dedupeKey = "unknown",
            title = "Unconfirmed premiere",
            nextAirAtMillis = time,
            upcomingAirJson = AiringCodec.encode(listOf(AiringEpisode(time, 1, 9, null))),
        )
        assertEquals(emptyList<EpisodePremiere>(), entry.premiereSchedule(today))
        assertNull(entry.confirmedAlarmPremiere(today))
    }
}
