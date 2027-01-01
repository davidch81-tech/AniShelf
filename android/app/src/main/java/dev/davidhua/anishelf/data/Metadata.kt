package dev.davidhua.anishelf.data

import kotlinx.serialization.json.Json

private val animationGenreNames = setOf("动画", "動畫", "アニメーション", "アニメ", "animation")

internal fun isAnimationGenre(name: String) = name.trim().lowercase() in animationGenreNames

/** 从数据库里存的 JSON 还原角色 / 分集数据。解析失败就当没有。 */
object MetadataCodec {
    fun seasonProgress(entry: EntryEntity): Map<Int, Int> =
        entry.seasonProgressJson
            ?.takeIf { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString<Map<Int, Int>>(it) }.getOrNull() }
            ?: emptyMap()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun credits(entry: EntryEntity): Credits =
        entry.creditsJson?.let { runCatching { json.decodeFromString<Credits>(it) }.getOrNull() } ?: Credits()

    fun episodes(entry: EntryEntity): List<EpisodeInfo> =
        decodeEpisodes(entry.episodesJson)

    fun decodeEpisodes(raw: String?): List<EpisodeInfo> =
        raw?.let { runCatching { json.decodeFromString<List<EpisodeInfo>>(it) }.getOrNull() }
            ?: emptyList()

    fun genres(entry: EntryEntity): List<String> =
        entry.genresJson?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
            .orEmpty().map { genre ->
                when (genre.trim().lowercase()) {
                    "sci-fi & fantasy", "sci-fi and fantasy", "sci-fi and fanstsy",
                    "science fiction & fantasy", "scifi and fantasy", "scifi and fanstsy", "科幻与奇幻" -> "奇幻&科幻"
                    else -> genre
                }
            }.distinct()

    fun productionCompanies(entry: EntryEntity): List<String> =
        entry.productionCompaniesJson?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }.orEmpty()

    fun seasons(entry: EntryEntity): List<SeasonSummary> =
        entry.seasonsJson?.let { runCatching { json.decodeFromString<List<SeasonSummary>>(it) }.getOrNull() }
            ?: emptyList()
}

// A new TMDb match can have a different media type from the original library entry.
internal val EntryEntity.isTmdbMovie: Boolean get() = mediaType == "movie"

internal fun EntryEntity.expectedEpisodeCount(season: Int): Int? =
    MetadataCodec.seasons(this).find { it.seasonNumber == season }?.episodeCount
        ?.takeIf { it > 0 }
        ?: totalEpisodes?.takeIf { it > 0 && animeType == "season" && seasonNumber == season }

// Legacy totals are season totals only for a standalone season or a series
// with no evidence of another regular season. A series-wide total is not a season bound.
internal fun EntryEntity.displaySeasonEpisodeCount(season: Int): Int? {
    expectedEpisodeCount(season)?.let { return it }
    if (season != (seasonNumber ?: 1)) return null
    val legacyTotal = totalEpisodes?.takeIf { it > 0 } ?: return null
    if (animeType == "season") return legacyTotal
    if (animeType != "series" || season <= 0) return null

    val otherSeason = MetadataCodec.seasons(this).any { it.seasonNumber > 0 && it.seasonNumber != season } ||
        MetadataCodec.seasonProgress(this).keys.any { it > 0 && it != season } ||
        MetadataCodec.episodes(this).any { it.seasonNumber > 0 && it.seasonNumber != season }
    return legacyTotal.takeUnless { otherSeason }
}

fun EntryEntity.progressForSeason(season: Int): Int = MetadataCodec.seasonProgress(this)[season]
    ?: if ((seasonNumber ?: 1) == season) currentEpisode ?: 0 else 0

internal fun canUseSeasonCache(
    cached: List<EpisodeInfo>,
    expected: Int?,
    requiredEpisodes: Set<Int>,
    force: Boolean,
): Boolean {
    if (force || cached.isEmpty()) return false
    val numbers = cached.mapNotNull { it.number.takeIf { number -> number > 0 } }.toSet()
    return numbers.size >= (expected ?: 0) && numbers.containsAll(requiredEpisodes)
}
