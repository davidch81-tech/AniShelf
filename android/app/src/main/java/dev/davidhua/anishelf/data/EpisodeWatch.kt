package dev.davidhua.anishelf.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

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
    @Query("SELECT * FROM episode_watch WHERE entryId = :id")
    fun observe(id: Long): Flow<List<EpisodeWatch>>

    @Query("""SELECT w.* FROM episode_watch w JOIN entries e ON e.id = w.entryId
        WHERE w.season = COALESCE(e.seasonNumber, 1)""")
    fun observeMainSeasons(): Flow<List<EpisodeWatch>>

    @Query("SELECT * FROM episode_watch WHERE entryId = :id")
    suspend fun records(id: Long): List<EpisodeWatch>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(records: List<EpisodeWatch>)

    @Query("DELETE FROM episode_watch WHERE entryId = :id AND season = :season AND number = :number")
    suspend fun remove(id: Long, season: Int, number: Int)
}

// A legacy prefix stays immutable. Explicit false values represent gaps inside it.
internal class SeasonWatch(private val prefix: Int, private val marks: Map<Int, Boolean>) {
    fun watched(number: Int): Boolean = marks[number] ?: (number in 1..prefix)

    val count: Int get() = countThrough(Int.MAX_VALUE)

    fun countThrough(limit: Int): Int {
        val end = prefix.coerceIn(0, limit)
        return end + marks.count { (number, value) -> value && number > end && number <= limit } -
            marks.count { (number, value) -> !value && number in 1..end }
    }

    fun continuous(): Int {
        val gap = marks.keys.filter { it in 1..prefix && !watched(it) }.minOrNull()
        if (gap != null) return gap - 1
        var end = prefix.coerceAtLeast(0)
        while (end < Int.MAX_VALUE && marks[end + 1] == true) end++
        return end
    }
}

internal fun EntryEntity.watchFor(season: Int, rows: List<EpisodeWatch>) = SeasonWatch(
    progressForSeason(season),
    rows.filter { it.season == season }.associate { it.number to it.watched },
)

internal fun ExportEntry.seasonWatches(): Map<Int, SeasonWatch> {
    val defaults = androidSeasonProgress.orEmpty().toMutableMap()
    androidCurrentEpisode?.let { defaults.putIfAbsent(seasonNumber ?: 1, it) }
    val overrides = androidEpisodeWatch.groupBy { it.season }
    return (defaults.keys + overrides.keys).associateWith { season ->
        SeasonWatch(defaults[season] ?: 0, overrides[season].orEmpty().associate { it.number to it.watched })
    }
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

internal data class WatchEdit(val before: EpisodeWatch?, val after: EpisodeWatch)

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
        if ((old?.watched ?: (number <= prefix)) == watched) return@mapNotNull null
        val stamp = maxOf(now, (old?.updatedAt ?: 0L) + 1)
        WatchEdit(old, EpisodeWatch(entry.id, season, number, watched, stamp))
    }
}

internal fun List<WatchEdit>.stillCurrent(records: List<EpisodeWatch>): List<WatchEdit> {
    val current = records.toHashSet()
    return filter { it.after in current }
}
