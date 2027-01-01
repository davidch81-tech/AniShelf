package dev.davidhua.anishelf.data

import java.time.LocalDate

/** A TMDb number is only meaningful in its namespace. Season zero is distinct from a whole TV show. */
internal data class WorkScope(val mediaType: String, val tmdbId: Int, val seasonNumber: Int?)

internal data class WorkIdentity(
    val tmdbId: Int?,
    val mediaType: String,
    val animeType: String,
    val seasonNumber: Int? = null,
    val tmdbSeasonId: Int? = null,
    val year: Int? = null,
    val releaseDate: String? = null,
    val seasons: List<SeasonSummary> = emptyList(),
    val declaredSeasonCount: Int? = null,
    private val conflictingLink: Boolean = false,
) {
    // Older matches could change the TMDb namespace while retaining the local tracking format.
    val scopeKey: WorkScope? = when {
        tmdbId == null || tmdbId <= 0 -> null
        mediaType == "movie" -> WorkScope(mediaType, tmdbId, null)
        mediaType != "tv" -> null
        animeType == "season" && seasonNumber != null && seasonNumber >= 0 -> WorkScope(mediaType, tmdbId, seasonNumber)
        animeType != "season" && seasonNumber == null -> WorkScope(mediaType, tmdbId, null)
        else -> null
    }
    val savedSeasonId: Int? = tmdbSeasonId ?: seasons.firstNotNullOfOrNull {
        if (it.seasonNumber == seasonNumber) it.tmdbSeasonId else null
    }
    val editionYear: Int? = year ?: releaseDate.dateYear()
    val valid: Boolean = scopeKey != null && !conflictingLink &&
        compatibleDates(year, releaseDate, null, null) &&
        (mediaType == "movie" || ((tmdbSeasonId == null || seasonNumber != null) && consistentSeasons(this)))

    fun sameScope(other: WorkIdentity): Boolean = scopeKey != null && scopeKey == other.scopeKey

    fun sameWork(other: WorkIdentity): Boolean = sameScope(other) && sameParent(other)

    fun sameParent(other: WorkIdentity): Boolean {
        if (!valid || !other.valid || tmdbId != other.tmdbId || mediaType != other.mediaType) return false
        if (sameScope(other) && !compatibleDates(year, releaseDate, other.year, other.releaseDate)) return false
        if (mediaType == "movie") return true
        // A later season need not share the series premiere. Specials can even predate the show.
        val parent = if (seasonNumber == null) this else other
        val child = if (seasonNumber == null) other else this
        if (parent.seasonNumber == null && (child.seasonNumber ?: 0) > 0 &&
            parent.editionYear != null && child.editionYear != null && child.editionYear < parent.editionYear
        ) return false
        // Legacy search additions copied the series year into an undated season.
        if (parent.seasonNumber == null && child.seasonNumber != null && child.year == parent.editionYear &&
            child.year != null && child.releaseDate.isNullOrBlank()
        ) return consistentSeasons(parent, child.copy(year = null))
        return consistentSeasons(this, other)
    }
}

/** Only one local owner may occupy a scope. Sibling seasons can share a parent. */
internal fun List<WorkIdentity>.isConsistentGroup(): Boolean {
    val scopes = mutableSetOf<WorkScope>()
    return all { it.valid && scopes.add(requireNotNull(it.scopeKey)) } &&
        all { member -> all { other -> member === other || member.sameParent(other) } }
}

/** An empty slot permits insertion. A conflict never grants ownership of an existing row. */
internal sealed interface WorkOwner {
    data object Vacant : WorkOwner
    data object Conflict : WorkOwner
    data class Existing(val entry: EntryEntity) : WorkOwner
}

private fun WorkIdentity.acceptsGroup(group: List<WorkIdentity>): Boolean =
    valid && group.isConsistentGroup() && group.all(::sameParent)

internal fun WorkIdentity.resolveOwner(entries: List<EntryEntity>): WorkOwner {
    val group = entries.map { it.workIdentity() }
    if (!acceptsGroup(group)) return WorkOwner.Conflict
    val index = group.indexOfFirst(::sameScope)
    return if (index < 0) WorkOwner.Vacant else WorkOwner.Existing(entries[index])
}

/** Validate the remote parent and raw TMDb summaries, never the picker’s synthesized season choices. */
internal fun WorkIdentity.acceptsCollection(entries: List<EntryEntity>, removingSeason: Int? = null): Boolean {
    val group = entries.map { it.workIdentity() }
    if (seasonNumber != null || !acceptsGroup(group)) return false
    if (group.isEmpty()) return removingSeason == null
    val premiere = releaseDate.fullDate() ?: return false
    if (mediaType == "movie") return removingSeason == null

    val remote = seasons.associateBy { it.seasonNumber }
    if (remote.size != seasons.size) return false
    val cached = group.flatMap { it.seasons }.groupBy { it.seasonNumber }
    val saved = group.filter { it.seasonNumber != null }.associateBy { it.seasonNumber }
    fun verified(number: Int): Boolean {
        val summary = remote[number] ?: return false
        val remoteDate = summary.airDate.fullDate()
        if (summary.tmdbSeasonId == null && remoteDate == null) return false
        val local = saved[number]
        val id = local?.tmdbSeasonId ?: cached[number]?.firstNotNullOfOrNull { it.tmdbSeasonId }
        val date = local?.releaseDate.fullDate() ?: cached[number]?.firstNotNullOfOrNull { it.airDate.fullDate() }
        if (number > 0 && (date != null && date < premiere || remoteDate != null && remoteDate < premiere)) return false
        // Compatibility already excludes contradictory claims. Require overlap when we have local evidence.
        return id == null && date == null || id != null && id == summary.tmdbSeasonId ||
            date != null && date == remoteDate
    }
    if (!saved.keys.filterNotNull().all(::verified)) return false
    // Catalog completeness follows whole-TV identity scope. A rematch can keep animeType "movie".
    val whole = group.any { it.scopeKey?.seasonNumber == null }
    if (whole) {
        // Both deleting and splitting a whole entry affect every season, including cached ones.
        val regular = remote.keys.filter { it > 0 }
        val count = declaredSeasonCount ?: regular.size
        if (remote.isEmpty() || regular.size != count || regular.any { it > count } ||
            cached.keys.any { it > 0 && it !in remote } || !remote.keys.all(::verified)
        ) return false
    }
    if (removingSeason == null) return true
    return group.all { it.animeType == "series" || it.animeType == "season" } &&
        (whole || removingSeason in saved) && verified(removingSeason)
}

private fun String?.fullDate(): LocalDate? =
    this?.takeIf { it.length == 10 }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun String?.dateYear() = this?.take(4)?.toIntOrNull()

private fun compatibleDates(year: Int?, date: String?, otherYear: Int?, otherDate: String?): Boolean {
    val years = listOfNotNull(year, date.dateYear(), otherYear, otherDate.dateYear())
    if (years.any { it <= 0 || it != years.first() }) return false
    val day = date?.takeIf { it.length >= 10 }?.take(10)
    val otherDay = otherDate?.takeIf { it.length >= 10 }?.take(10)
    return day == null || otherDay == null || day == otherDay
}

// Validate every claim together. A missing field must not hide a conflict between two other sources.
private fun consistentSeasons(vararg identities: WorkIdentity): Boolean {
    val ids = mutableMapOf<Int, Int>()
    val numbers = mutableMapOf<Int, Int>()
    val years = mutableMapOf<Int, Int>()
    val dates = mutableMapOf<Int, String>()
    fun register(number: Int, id: Int?, year: Int?, date: String?): Boolean {
        if (number < 0) return false
        if (id != null) {
            if (id <= 0 || ids.put(number, id)?.let { it != id } == true ||
                numbers.put(id, number)?.let { it != number } == true
            ) return false
        }
        if (!compatibleDates(year, date, years[number], dates[number])) return false
        (year ?: date.dateYear())?.let { years[number] = it }
        if (date != null && date.length >= 10) dates[number] = date
        return true
    }
    for (work in identities) {
        if (work.seasonNumber != null &&
            !register(work.seasonNumber, work.tmdbSeasonId, work.year, work.releaseDate)
        ) return false
        for (season in work.seasons) {
            if (!register(season.seasonNumber, season.tmdbSeasonId, null, season.airDate)) return false
        }
    }
    return true
}

internal fun EntryEntity.workIdentity() = WorkIdentity(
    tmdbId, mediaType, animeType, seasonNumber, tmdbSeasonId, year, releaseDate, MetadataCodec.seasons(this),
)

internal fun SearchHit.workIdentity(season: SeasonSummary? = null) = WorkIdentity(
    tmdbId, mediaType, when {
        season != null -> "season"
        mediaType == "movie" -> "movie"
        else -> "series"
    },
    season?.seasonNumber, season?.tmdbSeasonId, year.takeIf { season == null },
    if (season == null) releaseDate else season.airDate,
)

private val tmdbLink = Regex(
    """^https?://(?:www\.)?themoviedb\.org/(tv|movie)/(\d+)(?:-[^/?#]*)?(?:/season/(\d+))?/?(?:[?#].*)?$""",
    RegexOption.IGNORE_CASE,
)

internal fun ExportEntry.workIdentity(): WorkIdentity {
    val link = detailsURL?.trim()?.let(tmdbLink::matchEntire)?.groupValues
    val linkedId = link?.get(2)?.toIntOrNull()
    val mediaType = link?.get(1)?.lowercase() ?: if (animeType == "movie") "movie" else "tv"
    val linkedSeason = link?.get(3)?.takeIf { it.isNotEmpty() }
    return WorkIdentity(
        tmdbId ?: linkedId, mediaType, animeType, seasonNumber, tmdbSeasonId, releaseYear, releaseDate,
        conflictingLink = link != null && (linkedId == null || tmdbId != null && linkedId != tmdbId ||
            linkedSeason != null && (mediaType != "tv" || seasonNumber == null || linkedSeason.toIntOrNull() != seasonNumber)),
    )
}
