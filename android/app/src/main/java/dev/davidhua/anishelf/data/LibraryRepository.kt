package dev.davidhua.anishelf.data

import android.net.Uri
import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

data class ImportSummary(
    val imported: Int,
    val total: Int,
    val reviewConflicts: Int = 0,
    val skippedImages: Int = 0,
)
data class MatchSummary(val matched: Int, val total: Int)

internal class SeasonIdentityConflict : IllegalStateException("Conflicting season identities")

internal data class MergedReview(val text: String, val editedAt: Long?, val conflict: Boolean = false)

internal fun ExportEntry.mergeReview(local: EntryEntity?): MergedReview {
    val current = MergedReview(local?.notes.orEmpty(), local?.notesEditedAt?.takeIf { it > 0 })
    val incoming = notes ?: return current
    val time = androidNotesEditedAt?.takeIf { it > 0 }
    // Equal text cannot date a migrated local review. A later import may carry an older deletion.
    if (local != null && current.text == incoming && current.editedAt == null) return current
    if (current.text.isBlank() && current.editedAt == null) return MergedReview(incoming, time)
    if (current.editedAt == null || time == null || current.editedAt == time) {
        return current.copy(conflict = current.text != incoming)
    }
    return if (time > current.editedAt) MergedReview(incoming, time) else current
}

/**
 * 所有读写资料库的操作都收在这里。
 * 界面层（ViewModel）只调用这些函数，不直接碰 Room / OkHttp。
 */
class LibraryRepository(
    private val db: AppDatabase,
    private val tmdb: TmdbClient,
    private val tvmaze: TvmazeClient = TvmazeClient(),
    private val notebookImages: NotebookImages? = null,
    private val metadataTtlDaysProvider: () -> Int = { 7 },
    private val airingTimeLookup: () -> Boolean = { true },
    private val replaceSearchAlarms: (List<Long>, List<EntryEntity>) -> Unit = { _, _ -> },
) {
    private val entries = db.entryDao()
    private val notes = db.episodeNoteDao()
    private val categories = db.categoryDao()
    private val favorites = db.episodeFavoriteDao()
    private val notebookMutex = Mutex()
    private val draftImages = DraftImages()
    private val cleanupScope = CoroutineScope(Dispatchers.IO)
    // encodeDefaults：导出 JSON 时把空列表/false/0 也写出来，保证和 iOS 格式一致
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    private val watch = db.episodeWatchDao()

    // List consumers display counts. Detail and backup paths read the original prefix from Room.
    fun observeEntries(): Flow<List<EntryEntity>> =
        combine(entries.observeAll(), watch.observeMainSeasons()) { library, records ->
            val byEntry = records.groupBy { it.entryId }
            library.map { entry ->
                val rows = byEntry[entry.id] ?: return@map entry
                entry.copy(currentEpisode = entry.watchFor(entry.seasonNumber ?: 1, rows).count)
            }
        }.flowOn(Dispatchers.Default)

    internal fun observeWatch(id: Long) = watch.observe(id)

    internal suspend fun socialLinks(entry: EntryEntity): List<TmdbSocialLink> {
        val tmdbId = entry.tmdbId ?: return emptyList()
        return tmdb.socialLinks(tmdbId, isMovie = entry.isTmdbMovie)
    }

    fun observeEntry(id: Long): Flow<EntryEntity?> = entries.observeById(id)

    internal fun observeNotebookMetadata() = notes.observeNotebookMetadata()

    internal fun observeLibraryNotes() = notes.observeLibraryNotes()

    fun observeNotes(id: Long): Flow<List<EpisodeNoteEntity>> = notes.observeFor(id)

    fun observeEntriesWithEpisodeNotes(): Flow<Int> = notes.observeEntryCountWithNotes()

    // ---------------------------------------------------------------- 分集收藏
    fun observeEpisodeFavorites(entryId: Long): Flow<List<EpisodeFavoriteEntity>> =
        favorites.observeFor(entryId)

    fun observeEpisodeFavorite(entryId: Long, season: Int, episode: Int): Flow<Boolean> =
        favorites.observeIsFavorite(entryId, season, episode)

    suspend fun isEpisodeFavorite(entryId: Long, season: Int, episode: Int): Boolean =
        withContext(Dispatchers.IO) { favorites.isFavorite(entryId, season, episode) }

    suspend fun toggleEpisodeFavorite(entryId: Long, season: Int, episode: Int): Boolean =
        withContext(Dispatchers.IO) {
            val now = favorites.isFavorite(entryId, season, episode)
            if (now) {
                favorites.remove(entryId, season, episode)
                false
            } else {
                favorites.add(EpisodeFavoriteEntity(entryId, season, episode))
                true
            }
        }

    // ---------------------------------------------------------------- 分类

    fun observeCategories(): Flow<List<CategoryEntity>> = categories.observeAll()

    fun observeCategoryRefs(): Flow<List<EntryCategoryCrossRef>> = categories.observeAllRefs()

    fun observeCategoryIdsForEntry(entryId: Long): Flow<List<Long>> = categories.observeIdsForEntry(entryId)

    suspend fun createCategory(name: String, rule: String = ""): Long = withContext(Dispatchers.IO) {
        categories.insert(
            CategoryEntity(
                name = name.trim(),
                colorIndex = (name.hashCode() and 0x7FFFFFFF) % 6,
                rule = rule.trim(),
            ),
        )
    }

    suspend fun clearCategoryEntries(categoryId: Long) = withContext(Dispatchers.IO) {
        categories.clearRefs(categoryId)
    }

    suspend fun renameCategory(id: Long, name: String) = withContext(Dispatchers.IO) {
        if (name.isNotBlank()) categories.rename(id, name.trim())
    }

    suspend fun deleteCategory(id: Long) = withContext(Dispatchers.IO) {
        categories.deleteRefsForCategory(id)
        categories.deleteCategory(id)
    }

    /** 按标题（AI 返回的）批量打分类，返回匹配条数。 */
    suspend fun assignCategoryByTitles(categoryId: Long, titles: List<String>): Int = withContext(Dispatchers.IO) {
        if (titles.isEmpty()) return@withContext 0
        val wanted = titles.map { normalize(it) }.filter { it.isNotEmpty() }.toSet()
        val all = entries.getAllOnce()
        var matched = 0
        all.forEach { entry ->
            val name = normalize(entry.title)
            val hit = wanted.any { w -> name == w || (name.isNotEmpty() && (name.contains(w) || w.contains(name))) }
            if (hit) {
                categories.addRef(EntryCategoryCrossRef(entry.id, categoryId))
                matched++
            }
        }
        matched
    }

    suspend fun updateEntryCategories(entryId: Long, added: Set<Long>, removed: Set<Long>) {
        db.withTransaction {
            checkNotNull(entries.getById(entryId))
            val existing = categories.getAll().map { it.id }.toSet()
            check(existing.containsAll(added))
            removed.forEach { categories.removeRef(entryId, it) }
            added.forEach { categories.addRef(EntryCategoryCrossRef(entryId, it)) }
        }
    }

    suspend fun addEntriesToCategory(categoryId: Long, entryIds: Set<Long>) {
        db.withTransaction {
            check(categories.getAll().any { it.id == categoryId })
            entryIds.forEach { entryId ->
                checkNotNull(entries.getById(entryId))
                categories.addRef(EntryCategoryCrossRef(entryId, categoryId))
            }
        }
    }

    suspend fun setEntryCategory(entryId: Long, categoryId: Long, assigned: Boolean) = withContext(Dispatchers.IO) {
        if (assigned) {
            categories.addRef(EntryCategoryCrossRef(entryId, categoryId))
        } else {
            categories.removeRef(entryId, categoryId)
        }
    }

    // ---------------------------------------------------------------- 分集笔记

    // Serialize pruning with imports, exports and saves across the Room and file boundaries.
    private suspend fun <T> withNotebookLock(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { notebookMutex.withLock { block() } }

    private suspend fun pruneImages() {
        val images = notebookImages ?: return
        val pending = images.cameraDrafts.pendingImageIds()
        val stored = images.storedIds()
        if (stored.isEmpty()) return
        val saved = notebookImageIds(notes.textsWithImages().asSequence())
        draftImages.unused(stored, saved + pending).forEach(images::remove)
    }

    internal suspend fun cleanupImages(finishedDraft: Any? = null, finishedCapture: String? = null) = withNotebookLock {
        if (finishedDraft != null) draftImages.release(finishedDraft)
        if (finishedCapture != null) notebookImages?.cameraDrafts?.remove(finishedCapture)
        pruneImages()
    }

    internal fun scheduleImageCleanup(finishedDraft: Any? = null, finishedCapture: String? = null) {
        cleanupScope.launch {
            try {
                cleanupImages(finishedDraft, finishedCapture)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("Notebook", "Image cleanup deferred", error)
            }
        }
    }

    internal suspend fun saveCameraDraft(capture: String, pages: List<CameraDraftPage>) = withNotebookLock {
        checkNotNull(notebookImages).cameraDrafts.save(capture, pages)
    }

    internal suspend fun restoreCameraDraft(capture: String, owner: Any) = withNotebookLock {
        val pages = checkNotNull(notebookImages).cameraDrafts.read(capture)
        draftImages.retain(owner, notebookImageIds(pages.asSequence().mapNotNull { it.text }))
        pages
    }

    internal suspend fun addDraftImage(owner: Any, uri: Uri): String = withNotebookLock {
        val id = checkNotNull(notebookImages).add(uri)
        draftImages.retain(owner, setOf(id))
        id
    }

    internal fun retainDraftImages(owner: Any, text: String) {
        draftImages.retain(owner, notebookImageIds(sequenceOf(text)))
    }

    suspend fun saveEpisodeNote(entryId: Long, season: Int, episode: Int, text: String) = withNotebookLock {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            notes.markDeleted(entryId, season, episode, System.currentTimeMillis())
        } else {
            notes.writeNote(entryId, season, episode, trimmed, System.currentTimeMillis())
        }
        scheduleImageCleanup()
    }

    // ---------------------------------------------------------------- 添加新番

    suspend fun addFromSearch(
        hit: SearchHit,
        season: SeasonSummary? = null,
        status: WatchStatus = WatchStatus.PLANNED,
    ): Long =
        db.withTransaction {
            require(season == null || hit.mediaType == "tv")
            val animeType = when {
                hit.mediaType == "movie" -> "movie"
                season != null -> "season"
                else -> "series"
            }
            val title = if (season != null) {
                "${hit.title} 第${season.seasonNumber}季"
            } else {
                hit.title
            }
            val seasonNumber = season?.seasonNumber
            val existing = if (seasonNumber == null) {
                entries.findWholeWork(hit.tmdbId, hit.mediaType)
            } else {
                entries.findByTmdbIdentity(hit.tmdbId, hit.mediaType, animeType, seasonNumber)
            }
            if (existing != null) return@withTransaction existing.id
            val key = availableDedupeKey(dedupeKey(title, animeType, seasonNumber), hit.tmdbId)
            val now = System.currentTimeMillis()
            entries.insert(
                EntryEntity(
                    dedupeKey = key,
                    title = title,
                    parentTitle = hit.title.takeIf { season != null },
                    year = season?.airDate?.take(4)?.toIntOrNull() ?: hit.year,
                    releaseDate = season?.airDate,
                    animeType = animeType,
                    mediaType = hit.mediaType,
                    tmdbId = hit.tmdbId,
                    posterPath = season?.posterPath ?: hit.posterPath,
                    overview = hit.overview.takeIf { season == null },
                    seasonNumber = season?.seasonNumber,
                    tmdbSeasonId = season?.tmdbSeasonId,
                    totalEpisodes = season?.episodeCount?.takeIf { it > 0 },
                    watchStatus = status.raw,
                    dateStarted = LocalDate.now().toString().takeIf { status == WatchStatus.WATCHING || status == WatchStatus.WATCHED },
                    dateFinished = LocalDate.now().toString().takeIf { status == WatchStatus.WATCHED },
                    dateSaved = LocalDate.now().toString(),
                    matchConfidence = 1f,
                    updatedAt = now,
                ),
            )
        }

    // ---------------------------------------------------------------- 播出提醒

    /** TVmaze supplies a clock time only for a matching TMDb premiere. */
    private suspend fun refreshAirTime(entry: EntryEntity, today: LocalDate, now: Long, reportFailure: Boolean = false) {
        val tmdbId = entry.tmdbId ?: return
        val imdb = runCatching { tmdb.externalImdbId(tmdbId) }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException || reportFailure) throw it
            null
        }
        val fetched = tvmaze.upcomingEpisodes(
            imdbId = imdb,
            fromMillis = now - 7L * 24 * 60 * 60 * 1000,
            toMillis = now + 35L * 24 * 60 * 60 * 1000,
            reportFailure = reportFailure,
        )
        db.withTransaction {
            val current = entries.getById(entry.id) ?: return@withTransaction
            if (current.tmdbId != tmdbId) return@withTransaction
            val premieres = current.premiereDates(today).associateBy { it.season to it.number }
            val matching = (fetched + AiringCodec.decode(current.upcomingAirJson))
                .filter { episode ->
                    premieres[episode.season to episode.number]?.matchesAiring(episode) == true
                }.distinctBy { it.season to it.number }.sortedBy { it.startsAtMillis }
            val upcoming = matching.takeIf { it.isNotEmpty() }?.let(AiringCodec::encode)
            val next = matching.firstOrNull { it.startsAtMillis >= now }?.startsAtMillis
            if (upcoming != current.upcomingAirJson || next != current.nextAirAtMillis) {
                entries.update(current.copy(nextAirAtMillis = next, upcomingAirJson = upcoming))
            }
        }
    }

    /** 组合 TMDb 季列表；缺失的季用总季数补齐，保证每一季都能看到。 */
    internal fun buildSeasonList(detail: TvDetails): List<SeasonSummary> {
        val parsed = detail.seasonsList
        val declared = detail.seasons ?: 0
        if (declared <= parsed.count { it.seasonNumber > 0 }) return parsed
        val existingNumbers = parsed.map { it.seasonNumber }.toSet()
        val missing = (1..declared)
            .filter { it !in existingNumbers }
            .map { number ->
                SeasonSummary(
                    seasonNumber = number,
                    name = "第 $number 季",
                    episodeCount = 0,
                )
            }
        return (parsed + missing).sortedBy { it.seasonNumber }
    }

    // TMDb may declare a season but omit its summary. Fill missing fields without mixing different season IDs.
    private fun mergeSeasons(vararg catalogs: List<SeasonSummary>): List<SeasonSummary> =
        catalogs.flatMap { it }.groupingBy { it.seasonNumber }.reduce { number, first, fallback ->
            if (first.tmdbSeasonId != null && fallback.tmdbSeasonId != null &&
                first.tmdbSeasonId != fallback.tmdbSeasonId
            ) return@reduce first
            first.copy(
                name = if (first.name.isBlank() || first.name == "第 $number 季") fallback.name.ifBlank { first.name } else first.name,
                episodeCount = first.episodeCount.takeIf { it > 0 } ?: fallback.episodeCount,
                posterPath = first.posterPath?.takeIf { it.isNotBlank() } ?: fallback.posterPath,
                tmdbSeasonId = first.tmdbSeasonId ?: fallback.tmdbSeasonId,
                airDate = first.airDate?.takeIf { it.isNotBlank() } ?: fallback.airDate,
            )
        }.values.sortedBy { it.seasonNumber }

    private fun mergeEpisodes(preferred: List<EpisodeInfo>, fallback: List<EpisodeInfo>): List<EpisodeInfo> =
        (preferred + fallback).groupingBy { it.seasonNumber to it.number }.reduce { _, first, other ->
            if (first.airDate.isNullOrBlank() && !other.airDate.isNullOrBlank()) first.copy(airDate = other.airDate)
            else first
        }.values.sortedWith(compareBy({ it.seasonNumber }, { it.number }))

    private fun EntryEntity.conflictsWithSeason(summary: SeasonSummary?, parentYear: Int?): Boolean {
        if (animeType != "season" || seasonNumber == null) return false
        val localId = savedSeasonId
        val remoteId = summary?.tmdbSeasonId
        if (localId != null && remoteId != null && localId != remoteId) return true
        val knownYear = editionYear ?: return false
        // A season added before its own date was available can carry its parent's premiere year.
        if (knownYear == parentYear && (releaseDate == null || releaseDate.take(4).toIntOrNull() == parentYear)) {
            return false
        }
        val remoteYear = summary?.airDate?.take(4)?.toIntOrNull()
        if (remoteYear != null) return yearsConflict(knownYear, remoteYear)
        return seasonNumber > 0 && parentYear != null && knownYear < parentYear && yearsConflict(knownYear, parentYear)
    }

    private fun EntryEntity.conflictsWithDetails(detail: TvDetails): Boolean =
        conflictsWithSeason(detail.seasonsList.firstOrNull { it.seasonNumber == seasonNumber },
            detail.releaseDate?.take(4)?.toIntOrNull())

    private fun EntryEntity.seasonPoster(
        own: SeasonSummary?,
        parentPoster: String?,
        directory: List<SeasonSummary>,
        previous: List<SeasonSummary>,
    ): String? {
        val replacement = own?.posterPath ?: return posterPath ?: parentPoster
        val fallback = posterPath == null || posterPath == parentPoster ||
            (previous + directory).any { it.seasonNumber != seasonNumber && it.posterPath == posterPath }
        return if (fallback) replacement else posterPath
    }

    suspend fun rematchTmdb(entryId: Long): Boolean = withContext(Dispatchers.IO) {
        val original = entries.getById(entryId) ?: return@withContext false
        val hit = matchEntry(original) ?: return@withContext false
        applyTmdbMatch(original, hit)
    }

    suspend fun ensureSeasons(entryId: Long, force: Boolean = false): Result<Int> = withContext(Dispatchers.IO) {
        val entry = entries.getById(entryId) ?: return@withContext Result.failure(IllegalStateException("条目不存在"))
        if (entry.animeType == "movie") return@withContext Result.failure(IllegalStateException("电影没有分季"))
        val tmdbId = entry.tmdbId
            ?: return@withContext Result.failure(IllegalStateException("这条还没有匹配到 TMDb"))
        val existing = MetadataCodec.seasons(entry)
        if (!force && existing.count { it.seasonNumber > 0 } >= 2) return@withContext Result.success(existing.size)
        val detail = runCatching { tmdb.tvDetails(tmdbId) }
            .getOrElse { return@withContext Result.failure(it) }
        val fullSeasons = buildSeasonList(detail)
        if (fullSeasons.isNotEmpty()) {
            return@withContext db.withTransaction {
                val current = entries.getById(entryId)
                if (current == null || current.tmdbId != tmdbId || current.conflictsWithDetails(detail)) {
                    return@withTransaction Result.failure(SeasonIdentityConflict())
                }
                val previous = MetadataCodec.seasons(current)
                val directory = mergeSeasons(fullSeasons, previous)
                val own = directory.firstOrNull { it.seasonNumber == current.seasonNumber }
                entries.update(current.copy(
                    posterPath = if (own == null) current.posterPath else
                        current.seasonPoster(own, detail.posterPath, directory, previous),
                    seasonsJson = json.encodeToString(directory),
                    totalEpisodes = if (current.animeType == "season") current.totalEpisodes
                        else detail.totalEpisodes ?: current.totalEpisodes,
                    updatedAt = System.currentTimeMillis(),
                ))
                Result.success(directory.size)
            }
        }
        Result.success(existing.size)
    }

    /** 按需加载某一季的分集，合并进缓存。 */
    suspend fun loadSeasonEpisodes(
        entryId: Long,
        seasonNumber: Int,
        requiredEpisodes: Set<Int> = emptySet(),
        reportFailure: Boolean = false,
        force: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val entry = entries.getById(entryId) ?: return@withContext
        val tmdbId = entry.tmdbId ?: return@withContext
        val cached = MetadataCodec.episodes(entry).filter { it.seasonNumber == seasonNumber }
        val expected = entry.expectedEpisodeCount(seasonNumber)
        if (canUseSeasonCache(cached, expected, requiredEpisodes, force)) return@withContext
        val fresh = try {
            tmdb.seasonEpisodes(tmdbId, seasonNumber)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (error: Exception) {
            if (reportFailure) throw error
            return@withContext
        }
        if (fresh.isEmpty()) return@withContext
        db.withTransaction {
            val current = entries.getById(entryId) ?: return@withTransaction
            if (current.tmdbId != tmdbId) return@withTransaction
            val merged = mergeEpisodes(fresh, MetadataCodec.episodes(current))
            entries.update(current.copy(episodesJson = json.encodeToString(merged)))
        }
    }

    suspend fun loadEpisodeCredits(entryId: Long, seasonNumber: Int, episodeNumber: Int): EpisodeCredits =
        withContext(Dispatchers.IO) {
            val entry = entries.getById(entryId) ?: return@withContext EpisodeCredits()
            val tmdbId = entry.tmdbId ?: return@withContext EpisodeCredits()
            runCatching { tmdb.episodeCredits(tmdbId, seasonNumber, episodeNumber) }
                .getOrDefault(EpisodeCredits())
        }

    /** 所有有下一集播出日期的条目（给提醒调度用）。 */
    suspend fun entriesWithAirTimes(): List<EntryEntity> = withContext(Dispatchers.IO) {
        categories.entriesWithAirTimes()
    }

    suspend fun entry(id: Long): EntryEntity? = withContext(Dispatchers.IO) {
        entries.getById(id)
    }

    /** 补全所有“下一集”的精确开播时间，并返回带时间的条目。 */
    suspend fun episodeDetails(entryId: Long, seasonNumber: Int, episodeNumber: Int): EpisodeInfo? =
        withContext(Dispatchers.IO) {
            val entry = entries.getById(entryId) ?: return@withContext null
            val tvId = entry.tmdbId ?: return@withContext null
            tmdb.episodeDetails(
                tvId = tvId,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                originalLanguage = tmdb.originalLanguage(tvId),
            )
        }

    suspend fun ensureAirTimes(
        reportFailure: Boolean = false,
        entryIds: Set<Long>? = null,
    ): List<EntryEntity> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val candidates = if (!airingTimeLookup()) emptyList() else entries.getAllOnce()
            .filter { entry ->
                (entryIds == null || entry.id in entryIds) && entry.tmdbId != null && entry.premiereSchedule(today).any {
                    it.date in today..today.plusDays(35) && it.atMillis == null
                }
            }.take(40)
        coroutineScope {
            val permits = Semaphore(3)
            candidates.map { entry ->
                async { permits.withPermit { refreshAirTime(entry, today, now, reportFailure) } }
            }.awaitAll()
        }
        categories.entriesWithAirTimes().filter { it.confirmedAlarmPremiere(today) != null }
    }

    suspend fun entriesWithNextAir(): List<EntryEntity> = withContext(Dispatchers.IO) {
        categories.entriesWithNextAir()
    }

    suspend fun setAirReminder(entryId: Long, enabled: Boolean) {
        db.withTransaction {
            val entry = entries.getById(entryId) ?: return@withTransaction
            entries.update(entry.copy(airReminder = enabled, airReminderMuted = !enabled, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setEntryReminderLead(entryId: Long, minutes: Int?) {
        db.withTransaction {
            val entry = entries.getById(entryId) ?: return@withTransaction
            entries.update(entry.copy(airReminderLeadMinutes = minutes?.coerceIn(0, 120)))
        }
    }

    suspend fun clearReminders() {
        db.withTransaction {
            entries.getAllOnce().filter { it.wantsAiringReminder() }.forEach {
                entries.update(it.copy(airReminder = false, airReminderMuted = true, airReminderLeadMinutes = null))
            }
        }
    }

    suspend fun markAiringNotified(entryId: Long, at: Long) = withContext(Dispatchers.IO) {
        entries.markAiringNotified(entryId, at + 1, System.currentTimeMillis())
    }

    suspend fun markAirNotified(entryId: Long, airDate: String) = withContext(Dispatchers.IO) {
        entries.markAirNotified(entryId, airDate, System.currentTimeMillis())
    }

    suspend fun count(): Int = withContext(Dispatchers.IO) { entries.count() }

    // ---------------------------------------------------------------- 导入

    suspend fun importExport(text: String, onProgress: suspend (String) -> Unit = {}): ImportSummary {
        val root = json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
            ?: error("文件中没有 AniShelf 资料库")
        require(root["entries"] is kotlinx.serialization.json.JsonArray) { "文件中没有 AniShelf 资料库" }
        val parsed = json.decodeFromString<AniShelfExport>(text)
        require(parsed.app == "AniShelf" && parsed.formatVersion == 1 &&
            (parsed.entryCount == null || parsed.entryCount == parsed.entries.size)
        ) { "这不是支持的 AniShelf 资料库导出文件" }
        val scoreScale = parsed.scoreScale ?: if (root.containsKey("androidNotebookImages") ||
            parsed.entries.any { (it.score ?: 0.0) > 5 }) 10 else 5
        return importLibrary(parsed.copy(scoreScale = scoreScale), onProgress)
    }

    internal suspend fun importLibrary(
        payload: AniShelfExport,
        onProgress: suspend (String) -> Unit = {},
    ): ImportSummary = withNotebookLock {
        try {
            mergeBackup(payload, onProgress)
        } finally {
            scheduleImageCleanup()
        }
    }

    private data class BackupIdentity(val id: Int?, val mediaType: String, val type: String, val season: Int?)

    private fun ExportEntry.backupIdentity(): BackupIdentity {
        val link = detailsURL?.let { TMDB_DETAILS_URL.find(it)?.groupValues }
        val linkedId = link?.get(2)?.toIntOrNull()
        val id = tmdbId ?: linkedId
        val mediaType = link?.get(1)?.takeIf { linkedId == id } ?: if (animeType == "movie") "movie" else "tv"
        return BackupIdentity(id, mediaType, animeType, seasonNumber)
    }

    private val ExportEntry.editionYear get() = releaseYear ?: releaseDate?.take(4)?.toIntOrNull()
    private val EntryEntity.editionYear get() = year ?: releaseDate?.take(4)?.toIntOrNull()

    private val EntryEntity.savedSeasonId: Int?
        get() = tmdbSeasonId ?: seasonNumber?.let { number ->
            MetadataCodec.seasons(this).firstOrNull { it.seasonNumber == number }?.tmdbSeasonId
        }

    private fun ExportEntry.hasDifferentSeasonId(local: EntryEntity): Boolean {
        if (animeType != "season" || tmdbSeasonId == null) return false
        return local.savedSeasonId?.let { it != tmdbSeasonId } ?: false
    }

    private suspend fun mergeBackup(
        payload: AniShelfExport,
        onProgress: suspend (String) -> Unit,
    ): ImportSummary {
        val list = payload.entries
        require(list.all { it.title.isNotBlank() && it.animeType in setOf("movie", "series", "season") }) {
            "备份中存在无法识别的条目"
        }
        var reviewConflicts = 0
        val keys = list.map { dedupeKey(it.title, it.animeType, it.seasonNumber) }
        val titleCounts = keys.groupingBy { it }.eachCount()
        val identities = list.map { it.backupIdentity() }
        // Older automatic matches could assign the same ID to a remake and its original.
        val conflicts = list.indices.filter { identities[it].id != null }
            .groupBy({ identities[it] }, { list[it] })
            .filterValues { items ->
                items.mapNotNull { it.editionYear }.distinct().size > 1 ||
                    items.mapNotNull { it.tmdbSeasonId }.distinct().size > 1
            }.keys
        val skippedImages = notebookImages?.restore(payload) ?: 0
        db.withTransaction {
            val categoryIds = categories.getAll().associate { it.name to it.id }.toMutableMap()
            val categorySpecs = payload.categories.associateBy { it.name }
            (categorySpecs.keys + list.flatMap { it.categoryNames }).filter { it.isNotBlank() }.forEach { name ->
                if (name !in categoryIds) {
                    val spec = categorySpecs[name]
                    categoryIds[name] = categories.insert(CategoryEntity(name = name, rule = spec?.rule.orEmpty(), colorIndex = spec?.colorIndex ?: 0))
                }
            }
            // A backup can contain several indistinguishable local editions. Each row has one destination.
            val restoredIds = mutableSetOf<Long>()
            list.forEachIndexed { index, item ->
                val key = keys[index]
                val identity = identities[index]
                val mediaType = identity.mediaType
                val matched = identity.id?.let {
                    entries.findByTmdbIdentity(it, mediaType, item.animeType, item.seasonNumber)
                }
                // Compare the same season across backups. The parent premiere can legitimately be years earlier.
                val localConflict = matched != null &&
                    (yearsConflict(item.editionYear, matched.editionYear) || item.hasDifferentSeasonId(matched))
                val disputed = identity in conflicts || localConflict || matched?.id in restoredIds
                val exact = matched?.takeIf {
                    it.id !in restoredIds && !localConflict && (!disputed || it.editionYear == item.editionYear)
                }
                val tmdbId = identity.id.takeUnless { disputed && exact == null }
                val existing = exact ?: matchBackupTitle(
                    key, item, tmdbId, disputed || titleCounts.getValue(key) > 1, restoredIds,
                )
                val localWatch = if (existing != null && item.androidEpisodeWatch.isNotEmpty()) {
                    watch.records(existing.id)
                } else emptyList()
                val review = item.mergeReview(existing)
                if (review.conflict) reviewConflicts++
                val base = existing ?: EntryEntity(dedupeKey = availableDedupeKey(key, tmdbId), title = item.title)
                val entity = base.copy(
                    title = item.title,
                    parentTitle = item.parentSeriesTitle ?: existing?.parentTitle,
                    year = item.releaseYear ?: existing?.year,
                    releaseDate = item.releaseDate ?: existing?.releaseDate,
                    animeType = item.animeType,
                    seasonNumber = item.seasonNumber,
                    mediaType = if (tmdbId == null && existing != null) existing.mediaType else mediaType,
                    score = item.score?.takeIf(Double::isFinite)?.let {
                        (it * if (payload.scoreScale == 10) 1.0 else 2.0).coerceIn(0.0, 10.0)
                    },
                    favorite = item.favorite,
                    notes = review.text,
                    notesEditedAt = review.editedAt,
                    dateSaved = item.dateSaved ?: existing?.dateSaved,
                    tmdbId = tmdbId ?: existing?.tmdbId,
                    tmdbSeasonId = item.tmdbSeasonId ?: existing?.tmdbSeasonId,
                    posterPath = item.posterPath ?: existing?.posterPath,
                    backdropPath = item.backdropPath ?: existing?.backdropPath,
                    totalEpisodes = item.totalEpisodes ?: existing?.totalEpisodes,
                    airReminder = item.androidAirReminder ?: existing?.airReminder ?: false,
                    airReminderMuted = item.androidAirReminderMuted ?: existing?.airReminderMuted,
                    airReminderLeadMinutes = item.androidAirReminderLeadMinutes?.coerceIn(0, 120)
                        ?: existing?.airReminderLeadMinutes,
                    updatedAt = System.currentTimeMillis(),
                ).let { item.mergeWatchTracking(it, localWatch, payload.appleWatchProjection) }
                val entryId = if (existing == null) entries.insert(entity) else existing.id.also { entries.update(entity) }
                restoredIds.add(entryId)

                if (item.androidEpisodeWatch.isNotEmpty()) {
                    watch.put(item.watchChanges(entryId, localWatch))
                }
                val importedNotes = item.episodeNoteChanges(entryId, notes.getFor(entryId))
                if (importedNotes.isNotEmpty()) notes.upsertAll(importedNotes)
                item.bookmarkedEpisodes.filter { it.seasonNumber >= 0 && it.episodeNumber > 0 }.distinct().forEach {
                    favorites.add(EpisodeFavoriteEntity(entryId, it.seasonNumber, it.episodeNumber))
                }
                item.categoryNames.mapNotNull(categoryIds::get).distinct().forEach {
                    categories.addRef(EntryCategoryCrossRef(entryId, it))
                }
                if (index % 20 == 0) onProgress("导入 ${index + 1} / ${list.size}")
            }
        }
        return ImportSummary(
            imported = list.size,
            total = list.size,
            reviewConflicts = reviewConflicts,
            skippedImages = skippedImages,
        )
    }

    // ---------------------------------------------------------------- 元数据补全

    /**
     * 一次性把整库补齐：先按标题匹配 TMDb，再拉详情（海报/评分/集数/角色/分集）。
     * 并发 8 路，进度回调可能来自不同协程。
     */
    /** 强制刷新所有条目的 TMDb 元数据（标语 / Logo / 季列表等）。 */
    suspend fun refreshAllMetadata(
        onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        if (!tmdb.validate()) throw IllegalStateException("TMDb API Key 无效或未填写")
        val all = entries.getAllOnce()
        if (all.isEmpty()) return@withContext 0
        val semaphore = Semaphore(4)
        val done = AtomicInteger(0)
        val failed = AtomicInteger(0)
        coroutineScope {
            all.map { entry ->
                async {
                    semaphore.withPermit {
                        if (entry.tmdbId == null) {
                            runCatching { enrich(entry.id) }.onFailure { failed.incrementAndGet() }
                        } else {
                            runCatching { enrich(entry.id, force = true) }.onFailure { failed.incrementAndGet() }
                        }
                        val d = done.incrementAndGet()
                        onProgress(d, all.size)
                    }
                }
            }.awaitAll()
        }
        failed.get()
    }

    suspend fun syncAll(
        onProgress: suspend (done: Int, total: Int, label: String) -> Unit = { _, _, _ -> },
    ): Int = withContext(Dispatchers.IO) {
        if (!tmdb.validate()) throw IllegalStateException("TMDb API Key 无效或未填写")
        val all = entries.getAllOnce()
        if (all.isEmpty()) return@withContext 0
        val semaphore = Semaphore(8)
        val done = AtomicInteger(0)
        val matched = AtomicInteger(0)

        coroutineScope {
            all.map { entry ->
                async {
                    semaphore.withPermit {
                        var current = entry
                        if (current.tmdbId == null) {
                            val hit = runCatching { matchEntry(current) }.getOrNull()
                            if (hit != null) {
                                if (applyTmdbMatch(current, hit)) matched.incrementAndGet()
                                current = entries.getById(entry.id) ?: current
                            }
                        }
                        if (current.tmdbId != null) {
                            runCatching { enrich(current.id) }
                        }
                        val finished = done.incrementAndGet()
                        if (finished % 5 == 0 || finished == all.size) {
                            onProgress(finished, all.size, entry.title)
                        }
                    }
                }
            }.awaitAll()
        }
        matched.get()
    }

    /** 打开详情页时补全简介、评分、集数、角色、分集列表。 */
    suspend fun refreshEntryMetadata(id: Long): Boolean {
        val before = entries.getById(id)?.metadataFetchedAt
        enrich(id, force = true)
        val after = entries.getById(id)?.metadataFetchedAt
        return after != null && before != after
    }

    suspend fun enrich(id: Long, force: Boolean = false) = withContext(Dispatchers.IO) {
        val entry = entries.getById(id) ?: return@withContext
        var current = entry

        if (current.tmdbId == null) {
            val hit = runCatching { matchEntry(current) }.getOrNull() ?: return@withContext
            applyTmdbMatch(current, hit)
            current = entries.getById(id) ?: return@withContext
        }

        val tmdbId = current.tmdbId ?: return@withContext
        val fetchedAt = current.metadataFetchedAt
        val ttlDays = metadataTtlDaysProvider()
        val desiredLang = tmdb.currentLanguage()
        val isFresh = ttlDays > 0 && fetchedAt != null &&
            current.metadataLang == desiredLang &&
            System.currentTimeMillis() - fetchedAt < ttlDays * 24L * 60L * 60L * 1000L
        if (!force && isFresh && current.creditsJson != null && current.productionCompaniesJson != null) return@withContext

        runCatching {
            if (current.mediaType == "movie") {
                val detail = tmdb.movieDetails(tmdbId)
                val tagline = detail.tagline?.takeIf(String::isNotBlank)
                    ?: runCatching { tmdb.englishTagline(tmdbId, true) }.getOrNull()
                db.withTransaction {
                    val current = entries.getById(id) ?: return@withTransaction
                    if (current.tmdbId != tmdbId) return@withTransaction
                    entries.update(
                        current.copy(
                            posterPath = current.posterPath ?: detail.posterPath,
                            backdropPath = detail.backdropPath ?: current.backdropPath,
                            logoPath = detail.logoPath ?: current.logoPath,
                            overview = detail.overview ?: current.overview,
                            voteAverage = detail.voteAverage ?: current.voteAverage,
                            runtimeMinutes = detail.runtimeMinutes ?: current.runtimeMinutes,
                            seriesStatus = detail.status ?: current.seriesStatus,
                            nextAirDate = detail.nextAirDate,
                            nextAirSeason = detail.nextAirSeason,
                            nextAirEpisode = detail.nextAirEpisode,
                            nextAirTitle = detail.nextAirTitle,
                            creditsJson = json.encodeToString(detail.credits),
                            genresJson = json.encodeToString(detail.genres),
                            productionCompaniesJson = json.encodeToString(detail.productionCompanies),
                            releaseDate = current.releaseDate?.takeIf(String::isNotBlank) ?: detail.releaseDate?.takeIf(String::isNotBlank),
                            tagline = tagline ?: current.tagline,
                            totalEpisodes = current.totalEpisodes ?: 1,
                            metadataFetchedAt = System.currentTimeMillis(),
                            metadataLang = desiredLang,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            } else {
                val detail = tmdb.tvDetails(tmdbId)
                if (current.conflictsWithDetails(detail)) return@withContext
                val season = current.seasonNumber ?: 1
                val episodes = runCatching { tmdb.seasonEpisodes(tmdbId, season) }.getOrDefault(emptyList())
                // 季数不多时把所有季的分集一起拉下来，避免“只有第一季”
                val seasonCount = detail.seasons ?: 1
                val extraEpisodes = if (seasonCount in 2..8) {
                    (2..seasonCount).flatMap { number ->
                        runCatching { tmdb.seasonEpisodes(tmdbId, number) }.getOrDefault(emptyList())
                    }
                } else {
                    emptyList()
                }
                val allEpisodes = mergeEpisodes(episodes, extraEpisodes)
                val tagline = detail.tagline?.takeIf(String::isNotBlank)
                    ?: runCatching { tmdb.englishTagline(tmdbId, false) }.getOrNull()
                db.withTransaction {
                    val current = entries.getById(id) ?: return@withTransaction
                    if (current.tmdbId != tmdbId || current.conflictsWithDetails(detail)) return@withTransaction
                    val previous = MetadataCodec.seasons(current)
                    val directory = mergeSeasons(buildSeasonList(detail), previous)
                    val ownSeason = directory.firstOrNull { it.seasonNumber == current.seasonNumber }
                    val poster = current.seasonPoster(ownSeason, detail.posterPath, directory, previous)
                    entries.update(
                        current.copy(
                            posterPath = poster,
                            year = ownSeason?.airDate?.take(4)?.toIntOrNull() ?: current.year ?: detail.releaseDate?.take(4)?.toIntOrNull(),
                            backdropPath = detail.backdropPath ?: current.backdropPath,
                            logoPath = detail.logoPath ?: current.logoPath,
                            overview = detail.overview ?: current.overview,
                            voteAverage = detail.voteAverage ?: current.voteAverage,
                            runtimeMinutes = detail.runtimeMinutes ?: current.runtimeMinutes,
                            seriesStatus = detail.status ?: current.seriesStatus,
                            nextAirDate = detail.nextAirDate,
                            nextAirSeason = detail.nextAirSeason,
                            nextAirEpisode = detail.nextAirEpisode,
                            nextAirTitle = detail.nextAirTitle,
                            creditsJson = json.encodeToString(detail.credits),
                            seasonsJson = directory.takeIf { it.isNotEmpty() }
                                ?.let { json.encodeToString(it) } ?: current.seasonsJson,
                            genresJson = json.encodeToString(detail.genres),
                            productionCompaniesJson = json.encodeToString(detail.productionCompanies),
                            releaseDate = ownSeason?.airDate ?: current.releaseDate?.takeIf(String::isNotBlank)
                                ?: detail.releaseDate?.takeIf(String::isNotBlank),
                            tagline = tagline ?: current.tagline,
                            episodesJson = if (allEpisodes.isEmpty()) current.episodesJson else {
                                // Replace refreshed seasons, retaining cached dates for the same episode only.
                                val refreshed = allEpisodes.map { it.seasonNumber }.toSet()
                                val keys = allEpisodes.map { it.seasonNumber to it.number }.toSet()
                                val cached = MetadataCodec.episodes(current).filter {
                                    it.seasonNumber !in refreshed || (it.seasonNumber to it.number) in keys
                                }
                                json.encodeToString(mergeEpisodes(allEpisodes, cached))
                            },
                            totalEpisodes = when {
                                current.animeType == "season" -> ownSeason?.episodeCount?.takeIf { it > 0 }
                                    ?: episodes.size.takeIf { it > 0 } ?: current.totalEpisodes
                                detail.totalEpisodes != null && detail.totalEpisodes > 0 -> detail.totalEpisodes
                                episodes.isNotEmpty() -> episodes.size
                                else -> current.totalEpisodes
                            },
                            metadataFetchedAt = System.currentTimeMillis(),
                            metadataLang = desiredLang,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
        }
    }

    internal suspend fun exportLibrary(includeImages: Boolean = true): AniShelfExport = withNotebookLock {
        val payload = db.withTransaction {
            val categoryRows = categories.getAll()
            val categoryNames = categoryRows.associate { it.id to it.name }
            val refs = categories.getAllRefs().groupBy { it.entryId }
            val records = entries.getAllOnce().map { entry ->
                ExportEntry(
                    title = entry.title,
                    parentSeriesTitle = entry.parentTitle,
                    releaseYear = entry.year,
                    releaseDate = entry.releaseDate,
                    animeType = entry.animeType,
                    seasonNumber = entry.seasonNumber,
                    dateSaved = entry.dateSaved ?: Instant.ofEpochMilli(entry.updatedAt).toString(),
                    watchStatus = entry.watchStatus,
                    dateStarted = entry.dateStarted,
                    dateFinished = entry.dateFinished,
                    score = entry.score?.div(2.0),
                    favorite = entry.favorite,
                    notes = entry.notes,
                    androidNotesEditedAt = entry.notesEditedAt,
                    tmdbId = entry.tmdbId,
                    tmdbSeasonId = entry.savedSeasonId,
                    detailsURL = entry.tmdbId?.let {
                        "https://www.themoviedb.org/${entry.mediaType}/$it" +
                            (entry.seasonNumber?.takeUnless { entry.isTmdbMovie }?.let { season -> "/season/$season" } ?: "")
                    },
                    posterPath = entry.posterPath,
                    backdropPath = entry.backdropPath,
                    totalEpisodes = entry.totalEpisodes,
                    bookmarkedEpisodes = favorites.getFor(entry.id).map { ExportAnchor(it.seasonNumber, it.episodeNumber) },
                    categoryNames = refs[entry.id].orEmpty().mapNotNull { categoryNames[it.categoryId] },
                    isRewatching = entry.isRewatching == true,
                    rewatchCount = entry.rewatchCount ?: 0,
                    androidAirReminder = entry.airReminder,
                    androidAirReminderMuted = entry.airReminderMuted,
                    androidAirReminderLeadMinutes = entry.airReminderLeadMinutes,
                ).withEpisodeNotes(notes.getFor(entry.id)).withEpisodeWatch(entry, watch.records(entry.id))
            }
            AniShelfExport(
                exportedAt = Instant.now().toString(),
                entryCount = records.size,
                entries = records,
                scoreScale = 5,
                categories = categoryRows.map { ExportCategory(it.name, it.rule, it.colorIndex) },
            )
        }
        if (!includeImages) payload else payload.copy(
            androidNotebookImages = notebookImages?.export(payload.referencedNotebookImages()).orEmpty(),
        )
    }

    suspend fun deleteAll(): Boolean = withNotebookLock {
        db.withTransaction {
            favorites.deleteAll()
            categories.deleteAllRefs()
            notes.deleteAll()
            entries.deleteAll()
        }
        notebookImages?.clearLibraryFiles() ?: true
    }

    // ---------------------------------------------------------------- 修改

    suspend fun setStatus(id: Long, status: WatchStatus) = db.withTransaction {
        val entry = entries.getById(id) ?: return@withTransaction
        updateWatchStatus(entry, status)
    }

    internal suspend fun canConfirmWatchCompletion(id: Long): Boolean = db.withTransaction {
        val entry = entries.getById(id) ?: return@withTransaction false
        entry.canConfirmWatchCompletion(watch.records(id))
    }

    internal suspend fun confirmWatchCompletion(id: Long): Boolean = db.withTransaction {
        val entry = entries.getById(id) ?: return@withTransaction false
        if (!entry.canConfirmWatchCompletion(watch.records(id))) return@withTransaction false
        updateWatchStatus(entry, WatchStatus.WATCHED)
        true
    }

    private suspend fun updateWatchStatus(entry: EntryEntity, status: WatchStatus) {
        if (entry.watchStatus == status.raw) return
        val today = LocalDate.now().toString()
        val updated = when (status) {
            WatchStatus.PLANNED -> entry.copy(
                watchStatus = status.raw,
                dateStarted = null,
                dateFinished = null,
            )
            WatchStatus.WATCHING -> entry.copy(
                watchStatus = status.raw,
                dateStarted = entry.dateStarted ?: today,
                dateFinished = null,
            )
            WatchStatus.WATCHED -> entry.copy(
                watchStatus = status.raw,
                dateStarted = entry.dateStarted ?: today,
                dateFinished = entry.dateFinished ?: today,
            )
            WatchStatus.DROPPED -> entry.copy(watchStatus = status.raw)
        }
        entries.update(updated.copy(
            isRewatching = entry.isRewatching == true && status == WatchStatus.WATCHING,
            rewatchCount = if (entry.isRewatching == true && status == WatchStatus.WATCHED) {
                (entry.rewatchCount ?: 0) + 1
            } else entry.rewatchCount,
            updatedAt = System.currentTimeMillis(),
        ))
    }

    suspend fun setScore(id: Long, score: Double?) = withContext(Dispatchers.IO) {
        entries.updateScore(id, score, System.currentTimeMillis())
    }

    suspend fun setDates(id: Long, started: String?, finished: String?) = withContext(Dispatchers.IO) {
        entries.updateDates(id, started, finished, System.currentTimeMillis())
    }

    suspend fun toggleFavorite(id: Long) = withContext(Dispatchers.IO) {
        entries.toggleFavorite(id, System.currentTimeMillis())
    }

    suspend fun saveNotes(id: Long, text: String) = withNotebookLock {
        entries.updateNotes(id, text, System.currentTimeMillis())
        scheduleImageCleanup()
    }

    internal suspend fun markEpisodes(
        id: Long,
        season: Int,
        numbers: Set<Int>,
        watched: Boolean,
    ): WatchBatch = db.withTransaction {
        val entry = checkNotNull(entries.getById(id))
        val now = System.currentTimeMillis()
        val before = watch.records(id)
        val edits = watchEdits(entry, season, numbers, watched, before, now)
        if (edits.isEmpty()) return@withTransaction WatchBatch(emptyList())
        watch.put(edits.map { it.after })
        val start = watched && entry.watchStatus == WatchStatus.PLANNED.raw
        if (start) entries.update(entry.copy(watchStatus = WatchStatus.WATCHING.raw, updatedAt = now))
        val completed = watched && season > 0 &&
            (start || entry.watchStatus == WatchStatus.WATCHING.raw) &&
            !entry.watchCompleted(before) && entry.watchCompleted(watch.records(id))
        WatchBatch(edits, startedAt = now.takeIf { start }, completed = completed)
    }

    internal suspend fun undoEpisodes(id: Long, batch: WatchBatch): Int = db.withTransaction {
        val records = watch.records(id)
        val valid = batch.edits.stillCurrent(records)
        val now = System.currentTimeMillis()
        watch.put(valid.map { it.restoredAt(now) })
        // Revert an automatic transition only if no subsequent tracking action superseded it.
        val start = batch.startedAt
        val batchRecords = valid.map { it.after }.toSet()
        if (start != null && valid.size == batch.edits.size && records.none { it.updatedAt > start && it !in batchRecords }) {
            val current = entries.getById(id)
            if (current?.watchStatus == WatchStatus.WATCHING.raw && current.updatedAt == start) {
                entries.update(current.copy(watchStatus = WatchStatus.PLANNED.raw))
            }
        }
        valid.size
    }

    suspend fun deleteEntry(id: Long) = deleteEntries(listOf(id))

    suspend fun deleteEntries(ids: List<Long>) = withNotebookLock {
        db.withTransaction { ids.forEach { deleteEntryRows(it) } }
        scheduleImageCleanup()
    }

    internal suspend fun removeSearchEntries(
        confirmed: List<EntryEntity>,
        parentYear: Int? = null,
        catalog: List<SeasonSummary> = emptyList(),
    ) = withNotebookLock {
        val retained = db.withTransaction {
            // A rematch or restore can change the work behind an open confirmation dialog.
            val currentEntries = confirmed.map { entry ->
                val current = checkNotNull(entries.getById(entry.id))
                check(current.mediaType == entry.mediaType && current.tmdbId == entry.tmdbId &&
                    current.animeType == entry.animeType && current.seasonNumber == entry.seasonNumber)
                current
            }
            validateRemovalVersions(currentEntries, catalog, parentYear)
            val changed = mutableSetOf<Long>()
            for (current in currentEntries) {
                // A local-only season has no TMDb group. Keep cross-season edits under new local IDs.
                if (confirmed.size == 1 && current.animeType == "season" && current.tmdbId == null) {
                    changed += retainOtherSeasons(current, emptyList(), current.seasonNumber)
                }
                deleteEntryRows(current.id)
            }
            changed.mapNotNull { entries.getById(it) }
        }
        replaceSearchAlarms(confirmed.map { it.id }, retained)
        scheduleImageCleanup()
    }

    private suspend fun deleteEntryRows(id: Long) {
        notes.deleteFor(id)
        favorites.deleteFor(id)
        categories.deleteRefsForEntry(id)
        entries.delete(id)
    }

    internal suspend fun removeSearchSeason(
        tmdbId: Int,
        number: Int,
        catalog: List<SeasonSummary>,
        parentYear: Int? = null,
    ) = withNotebookLock {
        val (removed, retained) = db.withTransaction {
            val saved = entries.seriesEntries(tmdbId)
            val whole = saved.filter { it.animeType == "series" }
            // A partial season list must never drive replacement of a whole-series record.
            check(whole.isEmpty() || catalog.any { it.seasonNumber == number })
            val sources = whole + saved.filter { it.animeType == "season" && it.seasonNumber == number }
            check(sources.isNotEmpty())
            validateRemovalVersions(saved, catalog, parentYear)
            // The episode browser stores edits on the open row, even after navigating to a sibling season.
            for (sibling in saved.filter { it.animeType == "season" && it.seasonNumber != number }) {
                watch.deleteSeason(sibling.id, number)
                favorites.deleteSeason(sibling.id, number)
                notes.deleteSeason(sibling.id, number)
                val progress = MetadataCodec.seasonProgress(sibling)
                if (number in progress) {
                    entries.update(sibling.copy(
                        seasonProgressJson = json.encodeToString(progress - number),
                        updatedAt = System.currentTimeMillis(),
                    ))
                }
            }
            val changed = mutableSetOf<Long>()
            for (source in sources) {
                changed += retainOtherSeasons(source, catalog, number)
                deleteEntryRows(source.id)
            }
            sources.map { it.id } to changed.mapNotNull { entries.getById(it) }
        }
        replaceSearchAlarms(removed, retained)
        scheduleImageCleanup()
    }

    private fun validateRemovalVersions(
        saved: List<EntryEntity>,
        catalog: List<SeasonSummary>,
        parentYear: Int?,
    ) {
        validateSeasonIdentities(saved, catalog)
        val seasons = catalog.associateBy { it.seasonNumber }
        for (entry in saved) {
            val conflict = if (entry.animeType == "season" && entry.mediaType == "tv") {
                entry.conflictsWithSeason(seasons[entry.seasonNumber], parentYear)
            } else {
                yearsConflict(entry.editionYear, parentYear)
            }
            if (conflict) throw SeasonIdentityConflict()
        }
    }

    private fun validateSeasonIdentities(saved: List<EntryEntity>, catalog: List<SeasonSummary>) {
        val seasonIds = mutableMapOf<Int, Int>()
        fun register(number: Int?, id: Int?) {
            if (number == null || id == null) return
            val previous = seasonIds.put(number, id)
            if (previous != null && previous != id) throw SeasonIdentityConflict()
        }
        catalog.forEach { register(it.seasonNumber, it.tmdbSeasonId) }
        saved.forEach { row ->
            register(row.seasonNumber, row.tmdbSeasonId)
            MetadataCodec.seasons(row).forEach { register(it.seasonNumber, it.tmdbSeasonId) }
        }
    }

    private suspend fun retainOtherSeasons(
        series: EntryEntity,
        catalog: List<SeasonSummary>,
        excluded: Int?,
    ): List<Long> {
        val tmdbId = series.tmdbId
        val whole = series.animeType == "series"
        val parent = if (whole) series.title else series.parentTitle ?: searchQuery(series)
        val watched = watch.records(series.id).groupBy { it.season }
        val episodeNotes = notes.getFor(series.id)
            .filter { whole || it.seasonNumber != 0 || it.episodeNumber > 0 }
            .groupBy { it.seasonNumber }
        val episodeFavorites = favorites.getFor(series.id).groupBy { it.seasonNumber }
        val episodes = MetadataCodec.episodes(series).groupBy { it.seasonNumber }
        val categoryIds = if (whole) categories.idsForEntry(series.id) else emptyList()
        val progressBySeason = MetadataCodec.seasonProgress(series)
        val airings = AiringCodec.decode(series.upcomingAirJson).groupBy { it.season }
        val known = mergeSeasons(catalog, MetadataCodec.seasons(series))
            .associateBy { it.seasonNumber }
        // A work-level note uses (0, 0). Only numbered notes establish a specials season.
        val notedSeasons = episodeNotes.filter { (season, notes) ->
            season != 0 || notes.any { it.episodeNumber > 0 }
        }.keys
        // Browsing another season writes under the open entry ID. Preloading alone is not a collection action.
        val included = if (whole) known.keys + episodes.keys else emptySet()
        val seasonNumbers = (included + watched.keys + notedSeasons + episodeFavorites.keys + progressBySeason.keys +
            if (whole && series.currentEpisode != null) setOf(series.seasonNumber ?: 1) else emptySet())
            .filter { it >= 0 && it != excluded }
            .sorted()
        val directory = (known.values + seasonNumbers.filterNot { it in known }.map { number ->
            SeasonSummary(number, if (number == 0) "特别篇" else "第 $number 季", episodes[number]?.size ?: 0)
        }).sortedBy { it.seasonNumber }
        val directoryJson = json.encodeToString(directory)
        return seasonNumbers.mapIndexed { index, number ->
            val title = "$parent 第${number}季"
            val existing = tmdbId?.let { entries.findByTmdbIdentity(it, "tv", "season", number) }
            val previous = existing?.let { MetadataCodec.seasons(it) }.orEmpty()
            val merged = if (existing == null) directory else mergeSeasons(catalog, previous, directory)
            val season = merged.first { it.seasonNumber == number }
            val parentYear = series.year.takeIf { whole }
            if (existing?.conflictsWithSeason(season, parentYear) == true) throw SeasonIdentityConflict()
            val progress = progressBySeason[number] ?: series.currentEpisode?.takeIf {
                whole && (series.seasonNumber ?: 1) == number
            }
            val episodeCount = season.episodeCount.takeIf { it > 0 } ?: episodes[number]?.size
            val template = if (whole) series else EntryEntity(
                dedupeKey = "", title = title, tmdbId = tmdbId,
                watchStatus = if (watched[number].orEmpty().any { it.watched } || (progress ?: 0) > 0)
                    WatchStatus.WATCHING.raw else WatchStatus.PLANNED.raw,
                dateSaved = series.dateSaved,
            )
            val base = existing ?: template.copy(
                id = 0,
                dedupeKey = availableDedupeKey(dedupeKey(title, "season", number), tmdbId),
                title = title,
                parentTitle = parent,
                animeType = "season",
                seasonNumber = number,
                releaseDate = null,
                currentEpisode = progress,
                seasonProgressJson = null,
                totalEpisodes = null,
                episodesJson = episodes[number]?.let { json.encodeToString(it) },
                metadataFetchedAt = null,
                notes = "",
                notesEditedAt = null,
            )
            // Existing standalone entries can lack the TMDb episode dates needed to validate an alarm.
            val incoming = episodes[number].orEmpty()
            val parentPoster = series.posterPath.takeIf { whole }
            val premiere = season.airDate?.takeIf { it.isNotBlank() }
            val preserved = base.copy(
                tmdbSeasonId = season.tmdbSeasonId ?: base.tmdbSeasonId,
                posterPath = base.seasonPoster(season, parentPoster, merged, previous),
                year = premiere?.take(4)?.toIntOrNull() ?: base.year,
                releaseDate = premiere ?: base.releaseDate,
                totalEpisodes = base.totalEpisodes?.takeIf { it > 0 } ?: episodeCount,
                episodesJson = if (existing == null || incoming.isEmpty()) base.episodesJson else {
                    json.encodeToString(mergeEpisodes(MetadataCodec.episodes(existing), incoming))
                },
                seasonsJson = if (existing == null) directoryJson else json.encodeToString(merged),
                currentEpisode = base.currentEpisode ?: progress.takeUnless {
                    MetadataCodec.seasonProgress(base).containsKey(number)
                },
                notes = if (whole && index == 0) listOf(base.notes, series.notes).filter { it.isNotBlank() }
                    .distinct().joinToString("\n\n") else base.notes,
                notesEditedAt = if (whole && index == 0) maxOf(base.notesEditedAt ?: 0, series.notesEditedAt ?: 0)
                    .takeIf { it > 0 } else base.notesEditedAt,
                updatedAt = System.currentTimeMillis(),
            ).let { if (whole) it.withSeasonAirings(series, airings[number].orEmpty(), existing) else it }
            val id = if (existing == null) entries.insert(preserved) else {
                entries.update(preserved)
                existing.id
            }
            val currentNotes = notes.getFor(id).associateBy { it.seasonNumber to it.episodeNumber }
            val retainedNotes = episodeNotes[number].orEmpty() +
                if (index == 0 && number != 0) episodeNotes[0].orEmpty().filter { it.episodeNumber == 0 } else emptyList()
            notes.upsertAll(retainedNotes.filter {
                val current = currentNotes[it.seasonNumber to it.episodeNumber]
                current == null || it.updatedAt > current.updatedAt
            }.map { it.copy(entryId = id) })
            val currentWatch = watch.records(id).associateBy { it.season to it.number }
            watch.put(watched[number].orEmpty().filter {
                val current = currentWatch[it.season to it.number]
                current == null || it.updatedAt > current.updatedAt
            }.map { it.copy(entryId = id) })
            episodeFavorites[number].orEmpty().forEach { favorites.add(it.copy(entryId = id)) }
            categoryIds.forEach { categories.addRef(EntryCategoryCrossRef(id, it)) }
            id
        }
    }

    // ---------------------------------------------------------------- 工具

    private fun confidence(entry: EntryEntity, hit: SearchHit): Float =
        (scoreOf(entry, hit) / 135f).coerceIn(0f, 1f)

    private suspend fun applyTmdbMatch(entry: EntryEntity, hit: SearchHit): Boolean = db.withTransaction {
        val current = entries.getById(entry.id) ?: return@withTransaction false
        if (current.title != entry.title || current.tmdbId != entry.tmdbId || current.mediaType != entry.mediaType ||
            current.editionYear != entry.editionYear || current.animeType != entry.animeType ||
            current.seasonNumber != entry.seasonNumber
        ) return@withTransaction false
        // Sync can match several records concurrently. Check ownership and write in one transaction.
        val owner = if (current.animeType == "season" && hit.mediaType == "tv") {
            entries.findByTmdbIdentity(hit.tmdbId, "tv", "season", current.seasonNumber)
        } else entries.findWholeWork(hit.tmdbId, hit.mediaType)
        if (owner != null && owner.id != current.id) return@withTransaction false
        val now = System.currentTimeMillis()
        if (current.tmdbId != null) entries.clearTmdbMatch(current.id, now)
        check(entries.applyTmdbMatch(current.id, hit.tmdbId, hit.mediaType, hit.posterPath, confidence(current, hit), now) > 0)
        true
    }

    private fun yearsConflict(first: Int?, second: Int?) =
        first != null && second != null && abs(first.toLong() - second) > 1

    private suspend fun matchEntry(entry: EntryEntity): SearchHit? {
        bestHit(entry, runCatching { tmdb.searchMulti(searchQuery(entry)) }.getOrDefault(emptyList()))?.let {
            return it
        }
        // 季条目经常搜不到（标题带“第二季”），退而搜父系列名
        val parent = entry.parentTitle?.takeIf { it.isNotBlank() } ?: return null
        return bestHit(entry, runCatching { tmdb.searchMulti(parent) }.getOrDefault(emptyList()))
    }

    private fun bestHit(entry: EntryEntity, hits: List<SearchHit>): SearchHit? {
        // A season can premiere years after the parent TV show returned by search.
        val compatible = hits.filter {
            (entry.animeType == "season" && it.mediaType == "tv") || !yearsConflict(entry.editionYear, it.year)
        }
        val sameType = compatible.filter { it.mediaType == entry.mediaType }
        val candidates = sameType.ifEmpty { compatible }
        val best = candidates.maxByOrNull { scoreOf(entry, it) } ?: return null
        return best.takeIf { scoreOf(entry, it) >= 40 }
    }

    private fun scoreOf(entry: EntryEntity, hit: SearchHit): Int {
        val wanted = normalize(entry.title)
        val title = normalize(hit.title)
        val original = hit.originalTitle?.let(::normalize)
        var score = 0
        if (title == wanted || (original != null && original == wanted)) {
            score += 100
        } else if (title.isNotEmpty() && wanted.isNotEmpty() &&
            (title.contains(wanted) || wanted.contains(title))
        ) {
            score += 40
        }
        val hitYear = hit.year
        val entryYear = entry.editionYear
        if (hitYear != null && entryYear != null) {
            score += if (hitYear == entryYear) 30 else if (abs(hitYear - entryYear) <= 1) 15 else 0
        }
        if (hit.posterPath != null) score += 5
        return score
    }

    /** “XX 第二季”“Season 2”这种标题在 TMDb 上搜不到，去掉季号再搜。 */
    private fun searchQuery(entry: EntryEntity): String {
        val stripped = entry.title.replace(
            Regex("\\s*(第\\s*[一二三四五六七八九十0-9]+\\s*[季期]|Season\\s*\\d+|S\\d+)\\s*$", RegexOption.IGNORE_CASE),
            "",
        ).trim()
        return stripped.ifEmpty { entry.title }
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}·・]+"), "")

    private fun dedupeKey(title: String, animeType: String, seasonNumber: Int?): String =
        "$animeType:${seasonNumber ?: 0}:${normalize(title)}"

    private suspend fun matchBackupTitle(
        key: String,
        item: ExportEntry,
        tmdbId: Int?,
        multipleEditions: Boolean,
        restoredIds: Set<Long>,
    ): EntryEntity? {
        // Two editions explicitly present in a backup must survive either import order.
        if (multipleEditions && tmdbId != null) return null
        val year = item.editionYear
        // Normalized keys contain no glob metacharacters. Include suffixes created on earlier restores.
        val candidates = entries.findTitleCandidates(key, "$key:*").filter { local ->
            val localYear = local.editionYear
            when {
                local.id in restoredIds -> false
                local.animeType != item.animeType || local.seasonNumber != item.seasonNumber -> false
                item.hasDifferentSeasonId(local) -> false
                multipleEditions -> local.tmdbId == null && localYear == year
                tmdbId != null && local.tmdbId != null -> false
                else -> year == null || localYear == null || year == localYear
            }
        }
        val preferred = candidates.filter { it.tmdbId == null }.ifEmpty { candidates }
        if (multipleEditions && preferred.size > 1) {
            // An older export can lack identifiers. Compare the episode data before breaking ties by row ID.
            val sameId = preferred.filter { item.tmdbSeasonId != null && it.savedSeasonId == item.tmdbSeasonId }
            val pool = sameId.ifEmpty { preferred }
            val sameEpisodes = pool.filter { item.matchesEpisodeData(it.id) }
            return sameEpisodes.ifEmpty { pool }.minWithOrNull(
                compareByDescending<EntryEntity> { item.dateSaved != null && it.dateSaved == item.dateSaved }
                    .thenByDescending { it.notes == item.notes }
                    .thenByDescending { it.currentEpisode == item.androidCurrentEpisode }
                    .thenBy { it.id },
            )
        }
        return preferred.singleOrNull() ?: preferred.singleOrNull { it.editionYear == year }
    }

    private suspend fun ExportEntry.matchesEpisodeData(id: Long): Boolean {
        val savedNotes = this@LibraryRepository.notes.getFor(id).filter { it.text.isNotBlank() }
            .associate { ExportAnchor(it.seasonNumber, it.episodeNumber) to it.text }
        if (savedNotes != episodeNotes.associate { it.anchor to it.text }) return false
        val savedFavorites = favorites.getFor(id).map { ExportAnchor(it.seasonNumber, it.episodeNumber) }
        if (savedFavorites.toSet() != bookmarkedEpisodes.toSet()) return false
        val savedWatch = watch.records(id).associate { (it.season to it.number) to it.watched }
        return savedWatch == androidEpisodeWatch.associate { (it.season to it.number) to it.watched }
    }

    private suspend fun availableDedupeKey(base: String, tmdbId: Int?): String {
        if (entries.findByDedupeKey(base) == null) return base
        val qualified = if (tmdbId == null) "$base:local" else "$base:tmdb:$tmdbId"
        var candidate = qualified
        var suffix = 2
        while (entries.findByDedupeKey(candidate) != null) {
            candidate = "$qualified:${suffix++}"
        }
        return candidate
    }

    private companion object {
        val TMDB_DETAILS_URL = Regex("""^https?://(?:www\.)?themoviedb\.org/(tv|movie)/(\d+)""")

        /** 元数据缓存 7 天，过期后进详情页会静默刷新 */
        const val METADATA_TTL_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}

private const val REFERENCE_EPOCH_MILLIS = 978307200000L

internal fun ExportEntry.withEpisodeNotes(rows: List<EpisodeNoteEntity>): ExportEntry = copy(
    episodeNotes = rows.filter { it.text.isNotBlank() }.map {
        ExportEpisodeNote(
            ExportAnchor(it.seasonNumber, it.episodeNumber),
            it.text,
            JsonPrimitive((it.updatedAt - REFERENCE_EPOCH_MILLIS) / 1000.0),
        )
    },
    androidDeletedEpisodeNotes = rows.filter { it.text.isEmpty() && it.updatedAt > 0 }.map {
        DeletedEpisodeNote(ExportAnchor(it.seasonNumber, it.episodeNumber), it.updatedAt)
    },
)

/** Swift 默认把 Date 写成“2001-01-01 起的秒数”；也兼容 ISO8601 字符串。 */
private fun epochMillis(element: JsonElement?): Long {
    if (element !is JsonPrimitive) return 0L
    val seconds = element.doubleOrNull
    if (seconds != null && seconds.isFinite()) {
        return if (seconds >= 100_000_000_000) seconds.toLong()
            else REFERENCE_EPOCH_MILLIS + Math.round(seconds * 1000.0)
    }
    return runCatching { Instant.parse(element.content).toEpochMilli() }.getOrDefault(0L)
}

internal fun ExportEntry.episodeNoteChanges(
    entryId: Long,
    local: List<EpisodeNoteEntity>,
): List<EpisodeNoteEntity> {
    val saved = local.associateBy { ExportAnchor(it.seasonNumber, it.episodeNumber) }
    val changes = mutableMapOf<ExportAnchor, EpisodeNoteEntity>()
    fun consider(anchor: ExportAnchor, text: String, time: Long) {
        if (anchor.seasonNumber < 0 || anchor.episodeNumber <= 0) return
        val current = changes[anchor] ?: saved[anchor]
        if (current != null) {
            if (time < current.updatedAt) return
            // A deletion wins a tie, including records exported before deletions advanced the clock.
            if (time == current.updatedAt && (text.isNotEmpty() || current.text.isEmpty())) return
            // An identical backup cannot date an undated note for a later deletion.
            if (current.updatedAt <= 0 && (text.isEmpty() || text == current.text)) return
        }
        changes[anchor] = EpisodeNoteEntity(entryId, anchor.seasonNumber, anchor.episodeNumber, text, time)
    }
    for (note in episodeNotes) {
        if (note.text.isNotBlank()) consider(note.anchor, note.text, epochMillis(note.updatedAt))
    }
    for (deletion in androidDeletedEpisodeNotes) {
        if (deletion.deletedAt > 0) consider(deletion.anchor, "", deletion.deletedAt)
    }
    return changes.values.toList()
}
