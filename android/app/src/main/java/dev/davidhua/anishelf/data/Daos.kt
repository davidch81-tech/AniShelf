package dev.davidhua.anishelf.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Query("""
        SELECT * FROM entries WHERE tmdbId = :id AND mediaType = :mediaType
        AND animeType = :type AND seasonNumber IS :season LIMIT 1
    """)
    suspend fun findByTmdbIdentity(id: Int, mediaType: String, type: String, season: Int?): EntryEntity?

    @Query("""
        SELECT * FROM entries WHERE tmdbId = :id AND mediaType = :mediaType
        AND (mediaType = 'movie' OR animeType != 'season') ORDER BY id LIMIT 1
    """)
    suspend fun findWholeWork(id: Int, mediaType: String): EntryEntity?

    @Query("SELECT * FROM entries WHERE tmdbId = :id AND mediaType = 'tv' AND animeType IN ('series', 'season') ORDER BY id")
    suspend fun seriesEntries(id: Int): List<EntryEntity>

    @Query("SELECT * FROM entries ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entries WHERE id = :id")
    fun observeById(id: Long): Flow<EntryEntity?>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getById(id: Long): EntryEntity?

    @Query("SELECT * FROM entries WHERE dedupeKey = :dedupeKey LIMIT 1")
    suspend fun findByDedupeKey(dedupeKey: String): EntryEntity?

    @Query("SELECT * FROM entries WHERE dedupeKey = :base OR dedupeKey GLOB :qualified")
    suspend fun findTitleCandidates(base: String, qualified: String): List<EntryEntity>

    @Query("SELECT * FROM entries WHERE posterPath IS NULL ORDER BY title COLLATE NOCASE")
    suspend fun entriesMissingPoster(): List<EntryEntity>

    @Query("SELECT * FROM entries ORDER BY title COLLATE NOCASE")
    suspend fun getAllOnce(): List<EntryEntity>

    @Query("SELECT COUNT(*) FROM entries")
    suspend fun count(): Int

    @Query("DELETE FROM entries")
    suspend fun deleteAll()

    @Insert
    suspend fun insert(entry: EntryEntity): Long

    @Query("UPDATE entries SET notes = :text, notesEditedAt = :time, updatedAt = :time WHERE id = :id AND notes != :text")
    suspend fun updateNotes(id: Long, text: String, time: Long)

    @Query("UPDATE entries SET score = :score, updatedAt = :time WHERE id = :id")
    suspend fun updateScore(id: Long, score: Double?, time: Long)

    @Query("UPDATE entries SET dateStarted = :started, dateFinished = :finished, updatedAt = :time WHERE id = :id")
    suspend fun updateDates(id: Long, started: String?, finished: String?, time: Long)

    @Query("UPDATE entries SET favorite = NOT favorite, updatedAt = :time WHERE id = :id")
    suspend fun toggleFavorite(id: Long, time: Long)

    @Query("UPDATE entries SET tmdbId = NULL, matchConfidence = NULL, metadataFetchedAt = NULL, updatedAt = :time WHERE id = :id")
    suspend fun clearTmdbMatch(id: Long, time: Long)

    @Query("""
        UPDATE entries SET tmdbId = :tmdbId, mediaType = :mediaType,
            posterPath = COALESCE(posterPath, :posterPath), matchConfidence = :confidence, updatedAt = :time
        WHERE id = :id AND tmdbId IS NULL
    """)
    suspend fun applyTmdbMatch(id: Long, tmdbId: Int, mediaType: String, posterPath: String?, confidence: Float, time: Long): Int

    @Query("""
        UPDATE entries SET nextAirAtMillis = CASE WHEN nextAirAtMillis <= :through THEN NULL ELSE nextAirAtMillis END,
            updatedAt = :time WHERE id = :id
    """)
    suspend fun markAiringNotified(id: Long, through: Long, time: Long)

    @Query("UPDATE entries SET notifiedAirDate = :airDate, updatedAt = :time WHERE id = :id")
    suspend fun markAirNotified(id: Long, airDate: String, time: Long)

    @Update
    suspend fun update(entry: EntryEntity)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun delete(id: Long)
}

private const val LIBRARY_NOTES = """
        SELECT id AS entryId, title AS entryTitle, 0 AS seasonNumber, 0 AS episodeNumber, notes AS text, posterPath, notesEditedAt AS editedAt, backdropPath
        FROM entries WHERE notes != ''
        UNION ALL
        SELECT entries.id, entries.title, episode_notes.seasonNumber, episode_notes.episodeNumber, episode_notes.text, entries.posterPath, episode_notes.updatedAt, entries.backdropPath
        FROM episode_notes JOIN entries ON entries.id = episode_notes.entryId
        WHERE episode_notes.text != '' AND episode_notes.episodeNumber > 0
"""

@Dao
interface EpisodeNoteDao {
    // Read each season cache only once, even if the work has hundreds of notes.
    @Query("SELECT id, episodesJson FROM entries WHERE id IN (SELECT entryId FROM episode_notes WHERE text != '')")
    fun observeNotebookMetadata(): Flow<List<NotebookMetadata>>

    @Query("""
        SELECT notes FROM entries WHERE instr(notes, 'anishelf-image:') > 0
        UNION ALL
        SELECT text FROM episode_notes WHERE instr(text, 'anishelf-image:') > 0
    """)
    suspend fun textsWithImages(): List<String>

    @Query(LIBRARY_NOTES + " ORDER BY entryTitle COLLATE NOCASE, entryId, seasonNumber, episodeNumber")
    fun observeLibraryNotes(): Flow<List<LibraryNote>>

    @Query("SELECT * FROM (" + LIBRARY_NOTES + """)
        WHERE trim(text, char(9,10,13,32,12288)) != ''
        ORDER BY editedAt DESC, entryTitle, entryId, seasonNumber, episodeNumber LIMIT :limit""")
    suspend fun recentNotes(limit: Int): List<LibraryNote>

    @Query("SELECT EXISTS(SELECT 1 FROM (" + LIBRARY_NOTES + """)
        WHERE entryId = :id AND seasonNumber = :season AND episodeNumber = :episode)""")
    suspend fun hasNote(id: Long, season: Int, episode: Int): Boolean

    @Query("SELECT * FROM episode_notes WHERE entryId = :entryId AND text != '' ORDER BY seasonNumber, episodeNumber")
    fun observeFor(entryId: Long): Flow<List<EpisodeNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notes: List<EpisodeNoteEntity>)

    @Query("""
        INSERT OR REPLACE INTO episode_notes (entryId, seasonNumber, episodeNumber, text, updatedAt)
        VALUES (:entryId, :season, :episode, :text, MAX(:time, COALESCE((
            SELECT CASE WHEN updatedAt < 9223372036854775807 THEN updatedAt + 1 ELSE updatedAt END
            FROM episode_notes WHERE entryId = :entryId AND seasonNumber = :season AND episodeNumber = :episode
        ), :time)))
    """)
    suspend fun writeNote(entryId: Long, season: Int, episode: Int, text: String, time: Long)

    @Query("SELECT * FROM episode_notes WHERE entryId = :entryId ORDER BY seasonNumber, episodeNumber")
    suspend fun getFor(entryId: Long): List<EpisodeNoteEntity>

    @Query("SELECT COUNT(DISTINCT entryId) FROM episode_notes WHERE text != ''")
    fun observeEntryCountWithNotes(): Flow<Int>

    @Query("DELETE FROM episode_notes WHERE entryId = :entryId AND seasonNumber = :season AND (:season != 0 OR episodeNumber != 0)")
    suspend fun deleteSeason(entryId: Long, season: Int)

    @Query("DELETE FROM episode_notes WHERE entryId = :entryId")
    suspend fun deleteFor(entryId: Long)

    // Keep the deletion time so merging an older backup cannot resurrect this note.
    @Query("""
        UPDATE episode_notes SET text = '',
            updatedAt = MAX(:time, CASE WHEN updatedAt < 9223372036854775807 THEN updatedAt + 1 ELSE updatedAt END)
        WHERE entryId = :entryId AND seasonNumber = :season AND episodeNumber = :episode AND text != ''
    """)
    suspend fun markDeleted(entryId: Long, season: Int, episode: Int, time: Long)

    @Query("DELETE FROM episode_notes")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT r.entryId FROM entry_categories r JOIN categories c ON c.id = r.categoryId WHERE c.id = :categoryId")
    suspend fun memberIds(categoryId: Long): List<Long>


    @Query("SELECT * FROM entry_categories")
    suspend fun getAllRefs(): List<EntryCategoryCrossRef>

    @Query("DELETE FROM entry_categories")
    suspend fun deleteAllRefs()


    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT categoryId FROM entry_categories WHERE entryId = :entryId")
    suspend fun idsForEntry(entryId: Long): List<Long>

    @Query("SELECT categoryId FROM entry_categories WHERE entryId = :entryId")
    fun observeIdsForEntry(entryId: Long): Flow<List<Long>>

    @Query("SELECT * FROM entry_categories")
    fun observeAllRefs(): Flow<List<EntryCategoryCrossRef>>

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Query("UPDATE categories SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addRef(ref: EntryCategoryCrossRef)

    @Query("DELETE FROM entry_categories WHERE entryId = :entryId AND categoryId = :categoryId")
    suspend fun removeRef(entryId: Long, categoryId: Long)

    @Query("DELETE FROM entry_categories WHERE categoryId = :categoryId")
    suspend fun clearRefs(categoryId: Long)

    @Query("DELETE FROM entry_categories WHERE categoryId = :categoryId")
    suspend fun deleteRefsForCategory(categoryId: Long)

    @Query("DELETE FROM entry_categories WHERE entryId = :entryId")
    suspend fun deleteRefsForEntry(entryId: Long)

    @Query("SELECT * FROM entries WHERE nextAirDate IS NOT NULL ORDER BY nextAirDate")
    suspend fun entriesWithNextAir(): List<EntryEntity>

    @Query("SELECT * FROM entries WHERE nextAirAtMillis IS NOT NULL ORDER BY nextAirAtMillis")
    suspend fun entriesWithAirTimes(): List<EntryEntity>
}

@Dao
interface EpisodeFavoriteDao {
    @Query("DELETE FROM episode_favorites")
    suspend fun deleteAll()


    @Query("SELECT * FROM episode_favorites WHERE entryId = :entryId")
    fun observeFor(entryId: Long): Flow<List<EpisodeFavoriteEntity>>

    @Query("SELECT * FROM episode_favorites WHERE entryId = :entryId")
    suspend fun getFor(entryId: Long): List<EpisodeFavoriteEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM episode_favorites WHERE entryId = :entryId AND seasonNumber = :season AND episodeNumber = :episode)")
    fun observeIsFavorite(entryId: Long, season: Int, episode: Int): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM episode_favorites WHERE entryId = :entryId AND seasonNumber = :season AND episodeNumber = :episode)")
    suspend fun isFavorite(entryId: Long, season: Int, episode: Int): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(favorite: EpisodeFavoriteEntity)

    @Query("DELETE FROM episode_favorites WHERE entryId = :entryId AND seasonNumber = :season AND episodeNumber = :episode")
    suspend fun remove(entryId: Long, season: Int, episode: Int)

    @Query("DELETE FROM episode_favorites WHERE entryId = :entryId AND seasonNumber = :season")
    suspend fun deleteSeason(entryId: Long, season: Int)

    @Query("DELETE FROM episode_favorites WHERE entryId = :entryId")
    suspend fun deleteFor(entryId: Long)
}
