package dev.davidhua.anishelf.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// Shared by the timetable and desktop links. Keep the saved widget cursor format stable.
internal fun scheduleEpisodeKey(entryId: Long, season: Int, number: Int) = "$entryId:$season:$number"

internal data class EpisodePremiere(
    val season: Int,
    val number: Int,
    val title: String?,
    val date: LocalDate,
    val atMillis: Long? = null,
)

internal fun EntryEntity.premiereDates(today: LocalDate): List<EpisodePremiere> {
    if (animeType == "movie" || mediaType == "movie") return emptyList()
    val ended = seriesStatus.equals("Ended", true) || seriesStatus.equals("Canceled", true) ||
        seriesStatus.equals("Cancelled", true)
    val episodes = MetadataCodec.episodes(this)
        .filter { seasonNumber == null || it.seasonNumber == seasonNumber }
    val dates = episodes.mapNotNull { episode ->
        episode.airDate.asAirDate()?.let {
            EpisodePremiere(episode.seasonNumber, episode.number, episode.title, it)
        }
    }.distinctBy { it.season to it.number }
    val nextDate = nextAirDate.asAirDate()
    val nextSeason = nextAirSeason
    val nextEpisode = nextAirEpisode
    val next = if (nextDate != null && nextSeason != null && nextEpisode != null &&
        dates.none { it.date == nextDate }
    ) {
        // Older versions could write TVmaze episode numbers into the TMDb next-air fields.
        EpisodePremiere(nextSeason, nextEpisode, nextAirTitle, nextDate)
            .takeIf { candidate -> dates.none { it.season == candidate.season && it.number == candidate.number } }
    } else {
        null
    }
    return (dates + listOfNotNull(next)).filter {
        it.number > 0 && it.season > 0 && (seasonNumber == null || seasonNumber == it.season) &&
            (!ended || it.date <= today)
    }
}

internal fun EpisodePremiere.matchesAiring(airing: AiringEpisode): Boolean {
    if (season != airing.season || number != airing.number) return false
    val networkDate = airing.airDate.asAirDate()
    if (networkDate != null) return networkDate == date

    // Saved schedules before network dates were retained only have an instant.
    val utcDate = Instant.ofEpochMilli(airing.startsAtMillis).atOffset(ZoneOffset.UTC).toLocalDate()
    return abs(ChronoUnit.DAYS.between(date, utcDate)) <= 1
}

internal fun EntryEntity.premiereSchedule(today: LocalDate): List<EpisodePremiere> {
    val cached = AiringCodec.decode(upcomingAirJson).groupBy { it.season to it.number }
    return premiereDates(today).map { premiere ->
        val airing = cached[premiere.season to premiere.number].orEmpty().firstOrNull(premiere::matchesAiring)
        premiere.copy(atMillis = airing?.startsAtMillis)
    }
}

internal fun EntryEntity.confirmedAlarmPremiere(today: LocalDate): EpisodePremiere? {
    val time = nextAirAtMillis ?: return null
    return premiereSchedule(today).firstOrNull { it.atMillis == time }
}

// A split changes the entry ID. Only carry over TVmaze times supported by this season's TMDb dates.
internal fun EntryEntity.withSeasonAirings(
    series: EntryEntity,
    airings: List<AiringEpisode>,
    existing: EntryEntity?,
): EntryEntity {
    val next = series.takeIf { it.nextAirSeason == seasonNumber }
        ?: existing?.takeIf { it.nextAirSeason == seasonNumber }
    val cached = AiringCodec.decode(existing?.upcomingAirJson).filter { it.season == seasonNumber }
    // An earlier airing on the same date must not mask a rescheduled future premiere.
    val now = System.currentTimeMillis()
    val merged = (airings + cached).filter { it.startsAtMillis > now }.distinct().sortedBy { it.startsAtMillis }
    val projected = copy(
        nextAirSeason = next?.nextAirSeason,
        nextAirEpisode = next?.nextAirEpisode,
        nextAirDate = next?.nextAirDate,
        nextAirTitle = next?.nextAirTitle,
        notifiedAirDate = next?.notifiedAirDate,
        upcomingAirJson = merged.takeIf { it.isNotEmpty() }?.let(AiringCodec::encode),
        airReminder = airReminder || (existing != null && !wantsAiringReminder() &&
            airReminderMuted != true && series.wantsAiringReminder()),
        airReminderLeadMinutes = airReminderLeadMinutes ?: series.airReminderLeadMinutes,
    )
    val upcoming = projected.premiereSchedule(LocalDate.now()).mapNotNull { it.atMillis }.minOrNull()
    return projected.copy(nextAirAtMillis = upcoming)
}

private fun String?.asAirDate(): LocalDate? = this?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

internal fun EntryEntity.wantsAiringReminder(): Boolean =
    airReminderMuted != true && (airReminder || watchStatus == WatchStatus.WATCHING.raw)
