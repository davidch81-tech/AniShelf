package dev.davidhua.anishelf.data

import android.net.Uri
import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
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
    val preservedAppleEntries: Int = 0,
    val ambiguousAppleEntries: Int = 0,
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

    // Library cards follow the same active season as detail. Stored legacy progress remains the watch baseline.
    fun observeEntries(): Flow<List<EntryEntity>> =
        combine(entries.observeAll(), watch.observeAll()) { library, records ->
            val byEntry = records.groupBy { it.entryId }
            library.map { entry ->
                val rows = byEntry[entry.id].orEmpty()
                val seasons = (MetadataCodec.seasons(entry).map { it.seasonNumber } +
                    MetadataCodec.seasonProgress(entry).keys + rows.map { it.season } +
                    (entry.seasonNumber ?: 1)).distinct()
                val active = entry.activeWatchSeason(seasons, rows)
                entry.copy(
                    currentEpisode = entry.watchFor(active, rows).countInSeason(entry.displaySeasonEpisodeCount(active)),
                    updatedAt = rows.maxOfOrNull { it.updatedAt } ?: entry.updatedAt,
                ).apply {
                    progressSeason = active
                    progressTotal = entry.displaySeasonEpisodeCount(active)
                }
            }
        }.flowOn(Dispatchers.Default)

    internal fun observeWatch(id: Long) = watch.observe(id)

    private val justWatch = JustWatchClient()

    internal suspend fun directProviderLinks(entry: EntryEntity, region: String): Map<String, String> {
        val id = entry.tmdbId ?: return emptyMap()
        return justWatch.links(id, entry.isTmdbMovie, region) {
            val names = try {
                tmdb.streamingSearchTitles(id, entry.isTmdbMovie)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                emptyList()
            }
            names + entry.seriesTitle
        }
    }

    internal suspend fun officialHomepage(entry: EntryEntity): String? =
        entry.tmdbId?.let { tmdb.officialHomepage(it, entry.isTmdbMovie) }

    internal suspend fun watchProviders(entry: EntryEntity): Map<String, RegionalWatchProviders> {
        val tmdbId = entry.tmdbId ?: return emptyMap()
        val season = entry.seasonNumber.takeIf { entry.animeType == "season" }
        return tmdb.watchProviders(tmdbId, entry.isTmdbMovie, season)
    }

    internal suspend fun socialLinks(entry: EntryEntity): List<TmdbSocialLink> {
        val tmdbId = entry.tmdbId ?: return emptyList()
        return tmdb.socialLinks(tmdbId, isMovie = entry.isTmdbMovie)
    }

    fun observeEntry(id: Long): Flow<EntryEntity?> = entries.observeById(id)

    internal fun observeNotebookMetadata() = notes.observeNotebookMetadata()

    internal fun observeLibraryNotes() = notes.observeLibraryNotes()

    fun observeNotes(id: Long): Flow<List<EpisodeNoteEntity>> = notes.observeFor(id)

    // Library cards project the active season into currentEpisode. Statistics need the raw baseline.
    internal fun observeStats() = combine(
        entries.observeAll(), watch.observeAll(), notes.observeLibraryNotes(), ::libraryStats,
    ).flowOn(Dispatchers.Default)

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

    internal suspend fun setEpisodeFavorites(entryId: Long, season: Int, episodes: Set<Int>, favorite: Boolean) {
        require(season >= 0 && episodes.all { it > 0 })
        db.withTransaction {
            if (entries.getById(entryId) == null) return@withTransaction
            if (favorite) {
                favorites.addAll(episodes.map { EpisodeFavoriteEntity(entryId, season, it) })
            } else {
                episodes.chunked(900).forEach { favorites.removeAll(entryId, season, it) }
            }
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
            val name = normalize(entry.displayTitle)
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
            val requested = hit.workIdentity(season)
            val parent = hit.workIdentity()
            val group = entries.tmdbEntries(hit.tmdbId, hit.mediaType)
            if (!parent.sameParent(requested) || group.any { !parent.sameParent(it.workIdentity()) }) {
                throw SeasonIdentityConflict()
            }
            when (val owner = requested.resolveOwner(group)) {
                WorkOwner.Conflict -> throw SeasonIdentityConflict()
                is WorkOwner.Existing -> return@withTransaction owner.entry.id
                WorkOwner.Vacant -> Unit
            }
            val key = availableDedupeKey(dedupeKey(title, animeType, seasonNumber), hit.tmdbId)
            val now = System.currentTimeMillis()
            entries.insert(
                EntryEntity(
                    dedupeKey = key,
                    title = title,
                    parentTitle = hit.title.takeIf { season != null },
                    year = requested.editionYear,
                    releaseDate = requested.releaseDate,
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


    private fun TvDetails.parentIdentity(id: Int) =
        WorkIdentity(id, "tv", "series", releaseDate = releaseDate, seasons = seasonsList)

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
        if (entry.isTmdbMovie) return@withContext Result.failure(IllegalStateException("电影没有分季"))
        val tmdbId = entry.tmdbId
            ?: return@withContext Result.failure(IllegalStateException("这条还没有匹配到 TMDb"))
        val expected = entry.workIdentity()
        if (!expected.valid) return@withContext Result.failure(SeasonIdentityConflict())
        val existing = expected.seasons
        if (!force && existing.count { it.seasonNumber > 0 } >= 2) return@withContext Result.success(existing.size)
        val detail = runCatching { tmdb.tvDetails(tmdbId) }
            .getOrElse { return@withContext Result.failure(it) }
        if (!expected.sameParent(detail.parentIdentity(tmdbId))) return@withContext Result.failure(SeasonIdentityConflict())
        val fullSeasons = buildSeasonList(detail)
        if (fullSeasons.isNotEmpty()) {
            return@withContext db.withTransaction {
                val current = entries.getById(entryId)
                val identity = current?.workIdentity()
                if (identity != expected) {
                    val remote = detail.parentIdentity(tmdbId)
                    if (!force && identity != null && expected.sameScope(identity) &&
                        identity.sameParent(remote) && fullSeasons.all { fresh ->
                            identity.seasons.any { stored ->
                                stored.seasonNumber == fresh.seasonNumber &&
                                    (fresh.tmdbSeasonId == null || stored.tmdbSeasonId == fresh.tmdbSeasonId) &&
                                    stored.episodeCount >= fresh.episodeCount
                            }
                        }
                    ) return@withTransaction Result.success(identity.seasons.size)
                    return@withTransaction Result.failure(SeasonIdentityConflict())
                }
                checkNotNull(current)
                val previous = MetadataCodec.seasons(current)
                val directory = mergeSeasons(fullSeasons, previous)
                val own = directory.firstOrNull { it.seasonNumber == current.seasonNumber }
                entries.update(current.copy(
                    posterPath = if (own == null) current.posterPath else
                        current.seasonPoster(own, detail.posterPath, directory, previous),
                    seasonsJson = json.encodeToString(directory),
                    tmdbSeasonId = current.tmdbSeasonId ?: own?.tmdbSeasonId,
                    year = own?.airDate?.take(4)?.toIntOrNull() ?: current.year,
                    releaseDate = own?.airDate?.takeIf(String::isNotBlank) ?: current.releaseDate,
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
        val identity = entry.workIdentity()
        if (!identity.valid || entry.isTmdbMovie) return@withContext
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
            if (current.workIdentity() != identity) return@withTransaction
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

    private val repair = SeasonRepair(db)
    internal val canUndoSeasonRepair = repair.canUndo
    internal suspend fun previewAppleProgress(backup: AniShelfExport) = repair.previewProgress(backup)
    internal suspend fun previewSeasonRepair(backup: AniShelfExport) = repair.preview(backup)
    internal suspend fun applySeasonRepair(plan: SeasonRepairPlan, selection: Set<Int>) = withNotebookLock {
        repair.apply(plan, selection) { additions ->
            mergeBackup(additions, {}, insertOnly = true)
        }
    }
    internal suspend fun undoSeasonRepair() = withNotebookLock { repair.undo() }

    internal suspend fun correctSeasonDates(parent: WorkIdentity, confirmed: List<EntryEntity>) = db.withTransaction {
        val saved = entries.tmdbEntries(requireNotNull(parent.tmdbId), "tv")
        if (saved.associate { it.id to it.workIdentity() } != confirmed.associate { it.id to it.workIdentity() }) {
            throw SeasonIdentityConflict()
        }
        val changes = parent.correctedSeasonGroup(saved) ?: throw SeasonIdentityConflict()
        changes.filterNot { it in saved }.forEach { entries.update(it) }
    }

    internal fun parseLibraryJson(text: String): AniShelfExport {
        val root = json.parseToJsonElement(text) as? kotlinx.serialization.json.JsonObject
            ?: error("文件中没有 AniShelf 资料库")
        require(root["entries"] is kotlinx.serialization.json.JsonArray) { "文件中没有 AniShelf 资料库" }
        val parsed = json.decodeFromString<AniShelfExport>(text)
        require(parsed.app == "AniShelf" && parsed.formatVersion == 1 &&
            (parsed.entryCount == null || parsed.entryCount == parsed.entries.size)
        ) { "这不是支持的 AniShelf 资料库导出文件" }
        return if (parsed.scoreScale == null && (root.containsKey("androidNotebookImages") ||
            parsed.entries.any { (it.score ?: 0.0) > 5 })) parsed.copy(scoreScale = 10) else parsed
    }

    suspend fun importExport(text: String, onProgress: suspend (String) -> Unit = {}): ImportSummary {
        val parsed = parseLibraryJson(text)
        return importLibrary(parsed.copy(scoreScale = parsed.scoreScale ?: 5), onProgress)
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

    // A replay key only suppresses an identical import. It never authorizes updating a local row.
    private fun ExportEntry.replayKey(payload: AniShelfExport): String {
        val snapshot = "${payload.scoreScale ?: 5}:${payload.appleWatchProjection}:${json.encodeToString(this)}"
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(snapshot.toByteArray())
        return "restore:" + android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP)
    }

    private suspend fun mergeBackup(
        payload: AniShelfExport,
        onProgress: suspend (String) -> Unit,
        insertOnly: Boolean = false,
    ): ImportSummary {
        val list = payload.entries
        require(list.all { it.title.isNotBlank() && it.animeType in setOf("movie", "series", "season") }) {
            "备份中存在无法识别的条目"
        }
        var reviewConflicts = 0
        var preservedAppleEntries = 0
        var ambiguousAppleEntries = 0
        val identities = list.map { it.workIdentity() }
        // A batch with competing claims has no authoritative owner, regardless of its order.
        val ambiguous = identities.filter { it.valid }.groupBy { it.mediaType to it.tmdbId }
            .filterValues { !it.isConsistentGroup() }.keys
        val skippedImages = if (insertOnly) 0 else notebookImages?.restore(payload) ?: 0
        db.withTransaction {
            // Recovery leaves the original JSON row unlinked. Check the original identity
            // evidence even when the repair preview no longer has any changes to propose.
            // Keep the old row intact. Ambiguous evidence must not create another copy.
            val legacyAppleMatches = if (payload.appleWatchProjection && !insertOnly) {
                val unlinkedRows = entries.getAllOnce().filter { it.tmdbId == null }
                    .groupBy { it.dateSaved.savedSecond() }
                val archiveSaves = list.mapNotNull { it.dateSaved.savedSecond() }.groupingBy { it }.eachCount()
                buildMap {
                    for ((index, item) in list.withIndex()) {
                        val identity = identities[index]
                        if (identity.tmdbId != null && !identity.valid) continue
                        val saved = item.dateSaved.savedSecond() ?: continue
                        val sameSave = unlinkedRows[saved].orEmpty().filter { row ->
                            row.mediaType == identity.mediaType && item.matchesAppleSave(row) &&
                                (row.tmdbSeasonId == null || item.tmdbSeasonId == null || row.tmdbSeasonId == item.tmdbSeasonId)
                        }
                        val candidates = sameSave.filter { row ->
                            item.matchesAppleTrackingRecord(row) || item.matchesUndatedAppleSave(row)
                        }
                        if (candidates.isNotEmpty()) {
                            put(index, candidates.singleOrNull()?.let(item::matchesAppleTrackingRecord) == true)
                        } else if (sameSave.size == 1 && archiveSaves[saved] == 1) {
                            // The snapshots may disagree about a renamed or rematched work.
                            // An otherwise unique save instant is a conflict, not proof of identity.
                            put(index, false)
                        }
                    }
                }
            } else emptyMap()
            preservedAppleEntries = legacyAppleMatches.values.count { it }
            ambiguousAppleEntries = legacyAppleMatches.size - preservedAppleEntries
            val importedCategories = list.indices.filterNot { it in legacyAppleMatches }
                .flatMap { list[it].categoryNames }.toSet()
            val skippedCategories = legacyAppleMatches.keys.flatMap { list[it].categoryNames }.toSet() - importedCategories
            val categoryIds = categories.getAll().associate { it.name to it.id }.toMutableMap()
            val categorySpecs = payload.categories.associateBy { it.name }
            ((categorySpecs.keys - skippedCategories) + importedCategories).filter { it.isNotBlank() }.forEach { name ->
                if (name !in categoryIds) {
                    val spec = categorySpecs[name]
                    categoryIds[name] = categories.insert(CategoryEntity(name = name, rule = spec?.rule.orEmpty(), colorIndex = spec?.colorIndex ?: 0))
                }
            }
            val replays = mutableSetOf<Long>()
            val unlinked = list.indices.filter { !identities[it].valid }.mapTo(mutableSetOf()) { list[it].title }
            // An Android re-export adds projections and timestamps to older backups. Recognize the
            // complete current snapshot too, without using a title, note or watch count as identity.
            val snapshots = if (unlinked.isEmpty() || payload.scoreScale == 10 || payload.appleWatchProjection) {
                emptyMap()
            } else {
                val names = categoryIds.entries.associate { it.value to it.key }
                val refs = categories.getAllRefs().groupBy { it.entryId }
                entries.getAllOnce().filter { it.tmdbId == null && it.title in unlinked }.groupBy { entry ->
                    exportEntry(entry, refs[entry.id].orEmpty().mapNotNull { names[it.categoryId] })
                }
            }
            list.forEachIndexed { index, item ->
                if (index in legacyAppleMatches) return@forEachIndexed
                val identity = identities[index]
                val mediaType = identity.mediaType
                val group = identity.scopeKey?.let { entries.tmdbEntries(it.tmdbId, it.mediaType) }.orEmpty()
                val owner = if ((mediaType to identity.tmdbId) in ambiguous) WorkOwner.Conflict
                    else identity.resolveOwner(group)
                // An older reader used the UTC day for a local-midnight premiere. A replay of
                // that exact Apple row must not create a second, unlinked copy or edit its owner.
                if (!insertOnly && payload.appleWatchProjection && owner == WorkOwner.Conflict &&
                    item.originalUtcDay != null && item.dateSaved != null
                ) {
                    val legacy = identity.copy(releaseDate = item.originalUtcDay, year = item.originalUtcDay.take(4).toIntOrNull())
                    val previous = (legacy.resolveOwner(group) as? WorkOwner.Existing)?.entry
                    if (previous != null && previous.dateSaved == item.dateSaved &&
                        previous.releaseDate == item.originalUtcDay && previous.tmdbSeasonId == item.tmdbSeasonId
                    ) return@forEachIndexed
                }
                val saved = (owner as? WorkOwner.Existing)?.entry
                // A historical cross-type rematch may have a different local progress layout.
                val linked = owner != WorkOwner.Conflict && (saved == null ||
                    saved.animeType == item.animeType && saved.seasonNumber == item.seasonNumber)
                if (insertOnly && (saved != null || identity.tmdbId != null && !linked)) {
                    error("作品身份已变化，未覆盖已有条目")
                }
                val existing = saved.takeIf { linked }
                val tmdbId = identity.tmdbId.takeIf { linked }
                val key = if (linked) dedupeKey(item.title, item.animeType, item.seasonNumber) else {
                    val replay = item.replayKey(payload)
                    var candidate = replay
                    var suffix = 1
                    while (true) {
                        val previous = entries.findByDedupeKey(candidate) ?: break
                        if (previous.tmdbId == null && replays.add(previous.id)) return@forEachIndexed
                        candidate = "$replay:${++suffix}"
                    }
                    if (snapshots[item]?.any { replays.add(it.id) } == true) return@forEachIndexed
                    candidate
                }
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
                    mediaType = mediaType,
                    score = item.score?.takeIf(Double::isFinite)?.let {
                        (it * if (payload.scoreScale == 10) 1.0 else 2.0).coerceIn(0.0, 10.0)
                    } ?: existing?.score,
                    favorite = item.favorite || existing?.favorite == true,
                    notes = review.text,
                    notesEditedAt = review.editedAt,
                    dateSaved = item.dateSaved ?: existing?.dateSaved,
                    tmdbId = tmdbId,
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
                if (!linked) replays.add(entryId)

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
            imported = list.size - preservedAppleEntries - ambiguousAppleEntries,
            total = list.size,
            reviewConflicts = reviewConflicts,
            skippedImages = skippedImages,
            preservedAppleEntries = preservedAppleEntries,
            ambiguousAppleEntries = ambiguousAppleEntries,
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
            if (!applyTmdbMatch(current, hit)) return@withContext
            current = entries.getById(id) ?: return@withContext
        }

        val tmdbId = current.tmdbId ?: return@withContext
        val expected = current.workIdentity()
        if (!expected.valid) return@withContext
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
                if (!expected.sameWork(WorkIdentity(tmdbId, "movie", "movie", releaseDate = detail.releaseDate))) return@withContext
                val tagline = detail.tagline?.takeIf(String::isNotBlank)
                    ?: runCatching { tmdb.englishTagline(tmdbId, true) }.getOrNull()
                db.withTransaction {
                    val current = entries.getById(id) ?: return@withTransaction
                    if (current.workIdentity() != expected) return@withTransaction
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
                if (!expected.sameParent(detail.parentIdentity(tmdbId))) return@withContext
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
                    if (current.workIdentity() != expected) return@withTransaction
                    val previous = MetadataCodec.seasons(current)
                    val directory = mergeSeasons(buildSeasonList(detail), previous)
                    val ownSeason = directory.firstOrNull { it.seasonNumber == current.seasonNumber }
                    val poster = current.seasonPoster(ownSeason, detail.posterPath, directory, previous)
                    val premiere = if (current.seasonNumber == null) detail.releaseDate else ownSeason?.airDate
                    entries.update(
                        current.copy(
                            posterPath = poster,
                            year = premiere?.take(4)?.toIntOrNull() ?: current.year,
                            tmdbSeasonId = current.tmdbSeasonId ?: ownSeason?.tmdbSeasonId,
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
                            releaseDate = premiere?.takeIf(String::isNotBlank) ?: current.releaseDate,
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

    private suspend fun exportEntry(entry: EntryEntity, categoryNames: List<String>): ExportEntry =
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
            tmdbSeasonId = entry.workIdentity().savedSeasonId,
            detailsURL = entry.tmdbId?.let {
                "https://www.themoviedb.org/${entry.mediaType}/$it" +
                    (entry.seasonNumber?.takeUnless { entry.isTmdbMovie }?.let { season -> "/season/$season" } ?: "")
            },
            posterPath = entry.posterPath,
            backdropPath = entry.backdropPath,
            totalEpisodes = entry.totalEpisodes,
            bookmarkedEpisodes = favorites.getFor(entry.id).map { ExportAnchor(it.seasonNumber, it.episodeNumber) },
            categoryNames = categoryNames,
            isRewatching = entry.isRewatching == true,
            rewatchCount = entry.rewatchCount ?: 0,
            androidAirReminder = entry.airReminder,
            androidAirReminderMuted = entry.airReminderMuted,
            androidAirReminderLeadMinutes = entry.airReminderLeadMinutes,
        ).withEpisodeNotes(notes.getFor(entry.id)).withEpisodeWatch(entry, watch.records(entry.id))

    internal suspend fun exportLibrary(includeImages: Boolean = true): AniShelfExport = withNotebookLock {
        val payload = db.withTransaction {
            val categoryRows = categories.getAll()
            val categoryNames = categoryRows.associate { it.id to it.name }
            val refs = categories.getAllRefs().groupBy { it.entryId }
            val records = entries.getAllOnce().map { entry ->
                exportEntry(entry, refs[entry.id].orEmpty().mapNotNull { categoryNames[it.categoryId] })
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
        repair.forget()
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
        parent: WorkIdentity? = null,
    ) = withNotebookLock {
        val retained = db.withTransaction {
            val currentEntries = confirmedRemovalGroup(confirmed, parent)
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
        parent: WorkIdentity,
        number: Int,
        confirmed: List<EntryEntity>,
    ) = withNotebookLock {
        val (removed, retained) = db.withTransaction {
            val saved = confirmedRemovalGroup(confirmed, parent, number)
            val whole = saved.filter { it.animeType == "series" }
            val sources = whole + saved.filter { it.animeType == "season" && it.seasonNumber == number }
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
                changed += retainOtherSeasons(source, parent.seasons, number)
                deleteEntryRows(source.id)
            }
            sources.map { it.id } to changed.mapNotNull { entries.getById(it) }
        }
        replaceSearchAlarms(removed, retained)
        scheduleImageCleanup()
    }

    // Both actions can affect every sibling. Re-read the entire namespace inside the write transaction.
    private suspend fun confirmedRemovalGroup(
        confirmed: List<EntryEntity>,
        parent: WorkIdentity?,
        removingSeason: Int? = null,
    ): List<EntryEntity> {
        val saved = if (parent == null) {
            val local = confirmed.singleOrNull() ?: throw SeasonIdentityConflict()
            if (local.tmdbId != null || removingSeason != null) throw SeasonIdentityConflict()
            listOfNotNull(entries.getById(local.id))
        } else {
            entries.tmdbEntries(parent.tmdbId ?: throw SeasonIdentityConflict(), parent.mediaType)
        }
        if (saved.isEmpty() || saved.size != confirmed.size ||
            saved.associate { it.id to it.workIdentity() } != confirmed.associate { it.id to it.workIdentity() } ||
            parent != null && !parent.acceptsCollection(saved, removingSeason)
        ) throw SeasonIdentityConflict()
        return saved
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
            // The transaction checked that every saved season has exactly one owner.
            val existing = tmdbId?.let { entries.findSeason(it, number) }
            val previous = existing?.let { MetadataCodec.seasons(it) }.orEmpty()
            val merged = if (existing == null) directory else mergeSeasons(catalog, previous, directory)
            val season = merged.first { it.seasonNumber == number }
            if (existing != null) {
                val parent = WorkIdentity(tmdbId, "tv", "series",
                    year = series.workIdentity().editionYear.takeIf { whole }, seasons = directory)
                if (!parent.sameParent(existing.workIdentity())) throw SeasonIdentityConflict()
            }
            // Undated prefixes only grow. Explicit watched and unwatched edits still override them by date.
            val existingProgress = existing?.let(MetadataCodec::seasonProgress).orEmpty()
            val progress = listOfNotNull(
                progressBySeason[number], series.currentEpisode?.takeIf { whole && number == 1 },
                existingProgress[number], existing?.currentEpisode,
            ).maxOrNull()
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
                year = premiere?.take(4)?.toIntOrNull() ?: existing?.year,
                favorite = base.favorite || (whole && series.favorite),
                releaseDate = premiere ?: base.releaseDate,
                totalEpisodes = base.totalEpisodes?.takeIf { it > 0 } ?: episodeCount,
                episodesJson = if (existing == null || incoming.isEmpty()) base.episodesJson else {
                    json.encodeToString(mergeEpisodes(MetadataCodec.episodes(existing), incoming))
                },
                seasonsJson = if (existing == null) directoryJson else json.encodeToString(merged),
                currentEpisode = progress,
                seasonProgressJson = if (progress != null && number in existingProgress) {
                    json.encodeToString(existingProgress + (number to progress))
                } else base.seasonProgressJson,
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

    private data class VerifiedMatch(val hit: SearchHit, val parent: WorkIdentity)

    private suspend fun applyTmdbMatch(entry: EntryEntity, match: VerifiedMatch): Boolean = db.withTransaction {
        val current = entries.getById(entry.id) ?: return@withTransaction false
        val original = entry.workIdentity()
        if (current.title != entry.title || current.parentTitle != entry.parentTitle || current.workIdentity() != original) {
            return@withTransaction false
        }
        val hit = match.hit
        val target = original.copy(tmdbId = hit.tmdbId)
        // Recheck ownership in the write transaction. Concurrent syncs can discover the same ID.
        val siblings = entries.tmdbEntries(hit.tmdbId, hit.mediaType).filter { it.id != current.id }
        if (target.resolveOwner(siblings) != WorkOwner.Vacant ||
            siblings.any { !match.parent.sameParent(it.workIdentity()) }
        ) return@withTransaction false
        val own = match.parent.seasons.firstOrNull { it.seasonNumber == current.seasonNumber }
        entries.update(current.copy(
            tmdbId = hit.tmdbId,
            tmdbSeasonId = current.tmdbSeasonId ?: own?.tmdbSeasonId,
            posterPath = current.posterPath ?: own?.posterPath ?: hit.posterPath,
            matchConfidence = 1f,
            metadataFetchedAt = null,
            updatedAt = System.currentTimeMillis(),
        ))
        true
    }


    private suspend fun matchEntry(entry: EntryEntity): VerifiedMatch? {
        val local = entry.workIdentity()
        val season = entry.animeType == "season" && entry.mediaType == "tv"
        if (entry.tmdbId != null && !local.valid) return null
        if (entry.tmdbId == null && local.editionYear == null && (!season || local.savedSeasonId == null)) return null

        val query = if (season) entry.parentTitle?.takeIf(String::isNotBlank) ?: searchQuery(entry) else entry.title
        val wanted = normalize(query)
        if (wanted.isEmpty()) return null
        val hits = runCatching { tmdb.searchMulti(query) }.getOrNull() ?: return null
        val candidates = hits.filter { hit ->
            hit.tmdbId > 0 && hit.mediaType == entry.mediaType && when {
                entry.tmdbId != null -> entry.tmdbId == hit.tmdbId
                normalize(hit.title) != wanted && hit.originalTitle?.let(::normalize) != wanted -> false
                season -> true
                else -> hit.year == local.editionYear
            }
        }
        // Search rank, a poster or a partial title cannot break a tie between editions.
        val hit = candidates.distinctBy { it.tmdbId }.singleOrNull() ?: return null
        val target = local.copy(tmdbId = hit.tmdbId)
        if (!target.sameParent(hit.workIdentity())) return null
        val parent = runCatching {
            if (entry.isTmdbMovie) {
                hit.workIdentity().copy(releaseDate = tmdb.movieDetails(hit.tmdbId).releaseDate)
            } else {
                tmdb.tvDetails(hit.tmdbId).parentIdentity(hit.tmdbId).copy(year = hit.year)
            }
        }.getOrNull() ?: return null
        if (!target.sameParent(parent)) return null
        if (season) {
            val own = parent.seasons.singleOrNull { it.seasonNumber == entry.seasonNumber } ?: return null
            if (local.savedSeasonId != null && local.savedSeasonId != own.tmdbSeasonId) return null
            if (entry.tmdbId == null && local.savedSeasonId == null &&
                own.airDate?.take(4)?.toIntOrNull() != local.editionYear
            ) return null
        }
        return VerifiedMatch(hit, parent)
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
        if (anchor.seasonNumber < 0 || (anchor.episodeNumber <= 0 && anchor != ExportAnchor(0, 0))) return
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
