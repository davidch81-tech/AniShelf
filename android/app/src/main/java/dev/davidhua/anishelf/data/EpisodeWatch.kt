package dev.davidhua.anishelf.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(
    tableName = "episode_watch",
    primaryKeys = ["entryId", "season", "number"],
    foreignKeys = [ForeignKey(
        entity = EntryEntity::class,
        parentColumns = ["id"],
        childColumns = ["entryId"],
        onDelete = ForeignKey.CASCADE,
    )],
)
data class EpisodeWatch(
    val entryId: Long,
    val season: Int,
    val number: Int,
    val watched: Boolean,
    val updatedAt: Long,
)

@Serializable
data class ExportWatch(val season: Int, val number: Int, val watched: Boolean, val updatedAt: Long)

@Dao
interface EpisodeWatchDao {
    @Query("SELECT w.* FROM episode_watch w JOIN entries e ON e.id = w.entryId WHERE e.watchStatus = :status")
    suspend fun forStatus(status: String): List<EpisodeWatch>


    @Query("SELECT * FROM episode_watch")
    fun observeAll(): Flow<List<EpisodeWatch>>

    @Query("SELECT * FROM episode_watch WHERE entryId = :id")
    fun observe(id: Long): Flow<List<EpisodeWatch>>

    @Query("""SELECT w.* FROM episode_watch w JOIN entries e ON e.id = w.entryId
        WHERE w.season = COALESCE(e.seasonNumber, 1)""")
    fun observeMainSeasons(): Flow<List<EpisodeWatch>>

    @Query("SELECT * FROM episode_watch WHERE entryId = :id")
    suspend fun records(id: Long): List<EpisodeWatch>

    @Query("DELETE FROM episode_watch WHERE entryId = :id AND season = :season")
    suspend fun deleteSeason(id: Long, season: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(records: List<EpisodeWatch>)
}

// A legacy prefix stays immutable. Explicit false values represent gaps inside it.
internal class SeasonWatch(private val prefix: Int, private val marks: Map<Int, Boolean>) {
    fun watched(number: Int): Boolean = marks[number] ?: (number in 1..prefix)

    val count: Int get() = countThrough(Int.MAX_VALUE)

    fun countInSeason(total: Int?): Int = countThrough(total?.takeIf { it > 0 } ?: Int.MAX_VALUE)

    fun countThrough(limit: Int): Int {
        val end = prefix.coerceIn(0, limit)
        return end + marks.count { (number, value) -> value && number > end && number <= limit } -
            marks.count { (number, value) -> !value && number in 1..end }
    }

    internal fun recentWatchedThrough(bound: Int, limit: Int): List<Int> {
        if (bound <= 0 || limit <= 0) return emptyList()
        val end = prefix.coerceIn(0, bound)
        val recentMarks = marks.asSequence().filter { (number, value) -> value && number > end && number <= bound }
            .map { it.key }.sortedDescending()
        return (recentMarks + (end downTo 1).asSequence().filter(::watched)).take(limit).toList().asReversed()
    }

    fun nextUnwatched(total: Int? = null): Int? {
        val prefix = continuous()
        return if (prefix < (total ?: Int.MAX_VALUE)) prefix + 1 else null
    }

    fun continuous(): Int {
        val gap = marks.keys.filter { it in 1..prefix && !watched(it) }.minOrNull()
        if (gap != null) return gap - 1
        var end = prefix.coerceAtLeast(0)
        while (end < Int.MAX_VALUE && marks[end + 1] == true) end++
        return end
    }
}

internal fun watchedTotalLabel(count: Int, total: Int?): String =
    if (total == null) "累计已看${count}集" else "累计已看${count}/${total}集"

internal fun nextEpisodeLabel(number: Int, fillsGap: Boolean): String =
    if (fillsGap) "待补第${number}集" else "下一集 第${number}集"

internal fun EntryEntity.watchFor(season: Int, rows: List<EpisodeWatch>) = SeasonWatch(
    progressForSeason(season),
    rows.filter { it.season == season }.associate { it.number to it.watched },
)

internal fun ExportEntry.seasonWatches(): Map<Int, SeasonWatch> {
    val defaults = androidEpisodeWatchBaselineV1 ?: androidSeasonProgress.orEmpty().toMutableMap().apply {
        androidCurrentEpisode?.let { putIfAbsent(seasonNumber ?: 1, it) }
    }
    val overrides = androidEpisodeWatch.groupBy { it.season }
    return (defaults.keys + overrides.keys).associateWith { season ->
        SeasonWatch(defaults[season] ?: 0, overrides[season].orEmpty().associate { it.number to it.watched })
    }
}

internal fun ExportEntry.withEpisodeWatch(entry: EntryEntity, rows: List<EpisodeWatch>): ExportEntry {
    val main = entry.seasonNumber ?: 1
    val baseline = MetadataCodec.seasonProgress(entry).filterKeys { it >= 0 }.toMutableMap()
    entry.currentEpisode?.let { baseline.putIfAbsent(main, it) }
    if (baseline.isEmpty() && rows.isEmpty()) return this
    val full = copy(
        androidEpisodeWatchBaselineV1 = baseline,
        androidEpisodeWatch = rows.map { ExportWatch(it.season, it.number, it.watched, it.updatedAt) },
    )
    val compatible = full.seasonWatches().mapValues { it.value.continuous() }
    return full.copy(
        androidCurrentEpisode = compatible[main],
        androidSeasonProgress = compatible,
    )
}

internal fun ExportEntry.applyWatchBaseline(
    entry: EntryEntity,
    appleWatchProjection: Boolean = false,
): EntryEntity {
    // Prefixes have no edit timestamp. Only a dated episode override can undo a watched episode.
    val main = seasonNumber ?: 1
    val versioned = androidEpisodeWatchBaselineV1.takeUnless { appleWatchProjection }
    val incoming = versioned ?: androidSeasonProgress.orEmpty().toMutableMap().apply {
        androidCurrentEpisode?.let { putIfAbsent(main, it) }
    }
    val extended = incoming.filterKeys { it >= 0 }.mapValues { (season, count) ->
        maxOf(entry.progressForSeason(season), count, 0)
    }
    if (extended.isEmpty()) return entry
    return entry.copy(
        currentEpisode = extended[main] ?: entry.currentEpisode,
        seasonProgressJson = Json.encodeToString(MetadataCodec.seasonProgress(entry) + extended),
    )
}

private fun ExportEntry.latestWatchRows(): List<ExportWatch> = androidEpisodeWatch
    .filter { it.season >= 0 && it.number > 0 && it.updatedAt in 0 until Long.MAX_VALUE }
    .sortedByDescending { it.updatedAt }
    .distinctBy { it.season to it.number }

internal fun ExportEntry.watchChanges(entryId: Long, records: List<EpisodeWatch>): List<EpisodeWatch> {
    val local = records.associateBy { it.season to it.number }
    return latestWatchRows()
        .filter { (local[it.season to it.number]?.updatedAt ?: -1L) < it.updatedAt }
        .map { EpisodeWatch(entryId, it.season, it.number, it.watched, it.updatedAt) }
}

internal fun ExportEntry.mergeWatchTracking(
    entry: EntryEntity,
    records: List<EpisodeWatch>,
    appleWatchProjection: Boolean,
): EntryEntity {
    val local = records.associateBy { it.season to it.number }
    val hasSupersededEdit = latestWatchRows().any {
        (local[it.season to it.number]?.updatedAt ?: -1L) > it.updatedAt
    }
    if (hasSupersededEdit) return entry
    val merged = applyWatchBaseline(entry, appleWatchProjection)
    if (entry.id != 0L && entry.watchStatus != WatchStatus.PLANNED.raw &&
        watchStatus == WatchStatus.PLANNED.raw && watchChanges(entry.id, records).isEmpty()
    ) return merged
    return merged.copy(
        watchStatus = WatchStatus.from(watchStatus).raw,
        dateStarted = dateStarted,
        dateFinished = dateFinished,
        isRewatching = isRewatching,
        rewatchCount = rewatchCount,
    )
}

internal data class WatchBatch(
    val edits: List<WatchEdit>,
    val startedAt: Long? = null,
    val completed: Boolean = false,
)

internal fun EntryEntity.activeWatchSeason(seasons: List<Int>, rows: List<EpisodeWatch>): Int {
    val base = seasonNumber ?: 1
    if (animeType != "series") return base
    val timestamps = rows.groupBy { it.season }.mapValues { (_, marks) -> marks.maxOf { it.updatedAt } }
    return seasons.asSequence().filter { it > 0 && watchFor(it, rows).count > 0 }
        .maxWithOrNull(compareBy<Int> { timestamps[it] ?: Long.MIN_VALUE }.thenBy { it })
        ?: seasons.firstOrNull { it == base } ?: seasons.firstOrNull { it > 0 } ?: base
}

internal fun EntryEntity.watchCompleted(rows: List<EpisodeWatch>): Boolean {
    val numbered = MetadataCodec.seasons(this).filter { it.seasonNumber > 0 }
    val seasons = when (animeType) {
        "series" -> numbered
        "season" -> numbered.filter { it.seasonNumber == seasonNumber }
            .ifEmpty { listOf(SeasonSummary(seasonNumber ?: 1, "", totalEpisodes ?: 0)) }
        else -> emptyList()
    }
    return seasons.isNotEmpty() && seasons.all {
        it.seasonNumber > 0 && it.episodeCount > 0 && watchFor(it.seasonNumber, rows).countThrough(it.episodeCount) == it.episodeCount
    }
}

internal fun EntryEntity.canConfirmWatchCompletion(rows: List<EpisodeWatch>): Boolean =
    watchStatus == WatchStatus.WATCHING.raw && watchCompleted(rows)

internal data class WatchEdit(val previouslyWatched: Boolean, val after: EpisodeWatch) {
    fun restoredAt(now: Long): EpisodeWatch =
        after.copy(watched = previouslyWatched, updatedAt = maxOf(now, after.updatedAt + 1))
}

internal fun watchEdits(
    entry: EntryEntity,
    season: Int,
    numbers: Set<Int>,
    watched: Boolean,
    records: List<EpisodeWatch>,
    now: Long,
): List<WatchEdit> {
    require(season >= 0 && numbers.all { it > 0 })
    val previous = records.filter { it.season == season }.associateBy { it.number }
    val prefix = entry.progressForSeason(season)
    return numbers.mapNotNull { number ->
        val old = previous[number]
        val previousValue = old?.watched ?: (number <= prefix)
        if (previousValue == watched) return@mapNotNull null
        val stamp = maxOf(now, (old?.updatedAt ?: 0L) + 1)
        WatchEdit(previousValue, EpisodeWatch(entry.id, season, number, watched, stamp))
    }
}

internal fun List<WatchEdit>.stillCurrent(records: List<EpisodeWatch>): List<WatchEdit> {
    val current = records.toHashSet()
    return filter { it.after in current }
}
