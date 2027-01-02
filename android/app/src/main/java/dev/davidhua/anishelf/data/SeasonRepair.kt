package dev.davidhua.anishelf.data

import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// The legacy key is evidence of a collision, never authority to update an owner.
private fun ExportEntry.legacyKey(): String =
    "season:$seasonNumber:" + title.lowercase().replace(Regex("""[\s\p{Punct}·・]+"""), "")

internal data class SeasonRepairChoice(
    val source: ExportEntry,
    val description: String,
    val before: EntryEntity? = null,
    val corrected: EntryEntity? = null,
    val progress: Int? = null,
    val confirmTitle: Boolean = false,
) {
    val title get() = if (source.seasonNumber == null) source.title + "（整部）"
        else seasonDisplayTitle(source.title, source.parentSeriesTitle, source.seasonNumber)
    val insertion get() = before == null
}

internal data class SeasonRepairPlan(
    val source: AniShelfExport,
    val choices: List<SeasonRepairChoice>,
    val skipped: List<String>,
    val progressOnly: Boolean = false,
)

internal fun String?.savedSecond() = this?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() }

// Apple JSON omits IDs, so require the original save instant and calendar evidence.
internal fun ExportEntry.matchesAppleTrackingRecord(row: EntryEntity): Boolean {
    if (!matchesAppleSave(row) || row.releaseDate == null ||
        (row.releaseDate != releaseDate && row.releaseDate != originalUtcDay)
    ) return false
    val saved = dateSaved.savedSecond()
    if (title == row.title) return true
    // A localized series title may change between exports. Require a second timestamp.
    val started = dateStarted.savedSecond()
    return animeType == "series" && started != null && started != saved && started == row.dateStarted.savedSecond()
}

internal fun ExportEntry.matchesAppleSave(row: EntryEntity): Boolean =
    animeType == row.animeType && seasonNumber == row.seasonNumber && parentSeriesTitle == row.parentTitle &&
        dateSaved.savedSecond()?.let { it == row.dateSaved.savedSecond() } == true

// Undated rows cannot be verified by premiere. Report a possible duplicate if the
// original save instant, raw title and scope still agree.
internal fun ExportEntry.matchesUndatedAppleSave(row: EntryEntity): Boolean =
    (releaseDate == null || row.releaseDate == null) && title == row.title && matchesAppleSave(row) &&
        (releaseYear == null || row.year == null || releaseYear == row.year)

private fun ExportEntry.sameAppleRecord(row: EntryEntity): Boolean =
    row.animeType == "season" && row.mediaType == "tv" && row.seasonNumber == seasonNumber &&
        row.parentTitle == parentSeriesTitle && row.title == title &&
        dateSaved.savedSecond()?.let { it == row.dateSaved.savedSecond() } == true &&
        (row.releaseDate == releaseDate || originalUtcDay != null && row.releaseDate == originalUtcDay)

private fun ExportEntry.prefix() = androidSeasonProgress?.get(seasonNumber) ?: androidCurrentEpisode ?: 0

// Only change the owned calendar fields. A contradictory cached season ID is never repaired by date.
internal fun EntryEntity.correctSeasonDay(number: Int, seasonId: Int, day: String): EntryEntity? {
    if (animeType != "season" || mediaType != "tv" || seasonNumber != number ||
        tmdbSeasonId != seasonId || seasonId <= 0
    ) return null
    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
    val prior = date.minusDays(1)
    if (releaseDate !in setOf(prior.toString(), day) || year != null && year != releaseDate?.take(4)?.toIntOrNull()) return null
    val cached = MetadataCodec.seasons(this)
    val revised = cached.map {
        if (it.seasonNumber == number && it.tmdbSeasonId == seasonId && it.airDate == prior.toString())
            it.copy(airDate = day) else it
    }
    val result = copy(releaseDate = day, year = date.year,
        seasonsJson = if (revised == cached) seasonsJson else Json.encodeToString(revised))
    return result.takeIf { it.workIdentity().valid }
}

internal fun WorkIdentity.correctedSeasonGroup(rows: List<EntryEntity>): List<EntryEntity>? {
    if (mediaType != "tv" || !valid || acceptsCollection(rows)) return null
    val corrected = rows.map { row ->
        val own = seasons.singleOrNull { it.seasonNumber == row.seasonNumber }
        if (own?.tmdbSeasonId == null || own.airDate == null) row
        else row.correctSeasonDay(own.seasonNumber, own.tmdbSeasonId, own.airDate) ?: row
    }
    return corrected.takeIf { it != rows && acceptsCollection(it) }
}

private data class RepairSnapshot(
    val entry: EntryEntity,
    val notes: Set<EpisodeNoteEntity>,
    val watches: Set<EpisodeWatch>,
    val favorites: Set<EpisodeFavoriteEntity>,
    val categories: Set<Long>,
)

private data class RepairUndo(
    val previous: Map<Long, EntryEntity>,
    val written: List<RepairSnapshot>,
    val createdCategories: Set<CategoryEntity>,
)

// One process-local undo. A failed transaction never replaces the previous checkpoint.
internal class SeasonRepair(private val db: AppDatabase) {
    private val dao = db.entryDao()
    private val categories = db.categoryDao()
    private var checkpoint: RepairUndo? = null
    private val _canUndo = MutableStateFlow(false)
    val canUndo = _canUndo.asStateFlow()

    private suspend fun snapshot(id: Long) = RepairSnapshot(
        checkNotNull(dao.getById(id)), db.episodeNoteDao().getFor(id).toSet(),
        db.episodeWatchDao().records(id).toSet(), db.episodeFavoriteDao().getFor(id).toSet(),
        categories.idsForEntry(id).toSet(),
    )

    suspend fun preview(backup: AniShelfExport): SeasonRepairPlan = db.withTransaction {
        require(backup.app == "AniShelf" && backup.formatVersion == 1 &&
            (backup.entryCount == null || backup.entryCount == backup.entries.size) &&
            (backup.appleWatchProjection || backup.scoreScale == null && backup.androidNotebookImages.isEmpty())
        ) { "请选择原始 Apple 备份或 iOS 导出的 JSON" }
        val seasons = backup.entries.filter {
            it.animeType == "season" && !it.parentSeriesTitle.isNullOrBlank() && !it.title.isBlank() &&
                (it.seasonNumber ?: -1) >= 0
        }
        // Some Apple libraries intentionally contain both a series and its first season.
        // A whole entry added later is not evidence that the season should be restored.
        val parents = backup.entries.filter { it.animeType == "series" && it.seasonNumber == null }
        val relevant = seasons + parents.filter { parent -> seasons.any { it.parentSeriesTitle == parent.title } }
        val source = backup.copy(entries = relevant, entryCount = relevant.size)
        val library = dao.getAllOnce()
        val choices = mutableListOf<SeasonRepairChoice>()
        val skipped = mutableListOf<String>()
        val collisions = seasons.groupBy { it.legacyKey() }
        val duplicates = seasons.groupBy { it.workIdentity().scopeKey }.filterValues { it.size > 1 }
        val repeatedIds = seasons.mapNotNull { it.tmdbSeasonId }.groupingBy { it }.eachCount()
        val verifiedParents = mutableMapOf<EntryEntity, ExportEntry>()
        for (parent in source.entries.filter { it.animeType == "series" }) {
            val match = library.singleOrNull { row ->
                row.animeType == "series" && row.mediaType == "tv" && row.seasonNumber == null &&
                    row.title == parent.title && (row.tmdbId == null || parent.tmdbId == null || row.tmdbId == parent.tmdbId) &&
                    row.releaseDate != null && (row.releaseDate == parent.releaseDate || row.releaseDate == parent.originalUtcDay) &&
                    parent.dateSaved.savedSecond()?.let { it == row.dateSaved.savedSecond() } == true
            }
            if (match != null && parents.count { it.title == parent.title } == 1) verifiedParents[match] = parent
        }
        for (item in seasons) {
            val number = requireNotNull(item.seasonNumber)
            val name = seasonDisplayTitle(item.title, item.parentSeriesTitle, number)
            val identity = item.workIdentity()
            val id = identity.tmdbId
            val group = collisions.getValue(item.legacyKey())
            val otherParents = group.filter { it.parentSeriesTitle != item.parentSeriesTitle }
            val linked = id != null && identity.valid && identity.mediaType == "tv"
            val relatives = library.filter { it.mediaType == "tv" && id != null && it.tmdbId == id }
            val owners = library.filter { row ->
                row.animeType == "season" && row.seasonNumber == number && (
                    linked && row.mediaType == "tv" && row.tmdbId == id ||
                        item.sameAppleRecord(row) ||
                        row.parentTitle == item.parentSeriesTitle && (row.tmdbId == null || id == null)
                    )
            }
            val conflict = id != null && (!linked || identity.scopeKey in duplicates) ||
                item.tmdbSeasonId != null && ((repeatedIds[item.tmdbSeasonId] ?: 0) > 1 || library.any {
                    it.mediaType == "tv" && it.tmdbSeasonId == item.tmdbSeasonId &&
                        (it.tmdbId != id || it.seasonNumber != number)
                })
            if (conflict || owners.size > 1 || group.count { it.parentSeriesTitle == item.parentSeriesTitle } > 1) {
                skipped += "$name · 作品或季度身份冲突"
                continue
            }
            val existing = owners.singleOrNull()
            if (existing == null) {
                if (otherParents.isEmpty()) continue
                val anchor = otherParents.any { peer ->
                    library.any { row ->
                        row.dedupeKey == item.legacyKey() && (peer.sameAppleRecord(row) ||
                            peer.tmdbId != null && row.tmdbId == peer.tmdbId && row.mediaType == "tv" &&
                            row.seasonNumber == number && row.tmdbSeasonId != null && row.tmdbSeasonId == peer.tmdbSeasonId)
                    }
                }
                val whole = library.filter { row ->
                    row.mediaType == "tv" && row.seasonNumber == null &&
                        (row in relatives || row.title == item.parentSeriesTitle)
                }
                if (!anchor || whole.any { row ->
                        val parent = verifiedParents[row]
                        parent == null || parent.title != item.parentSeriesTitle || parent.tmdbId != item.tmdbId
                    } ||
                    linked && identity.resolveOwner(relatives) != WorkOwner.Vacant ||
                    !linked && (item.tmdbSeasonId != null || item.dateSaved.savedSecond() == null ||
                        library.any { it.mediaType == "tv" && it.seasonNumber != null && it.seriesTitle == item.parentSeriesTitle })
                ) {
                    skipped += "$name · 无法排除重复或整部已加入"
                    continue
                }
                val info = if (linked) "补回单季 · 原进度 ${item.prefix()} 集" else "补回本地单季 · JSON 缺少 TMDb 身份"
                choices += SeasonRepairChoice(item, info)
                continue
            }
            if (!backup.appleWatchProjection || !linked || item.tmdbSeasonId == null) continue
            val original = item.sameAppleRecord(existing)
            val restoreLink = existing.tmdbId == null && original && existing.tmdbSeasonId == null
            if (!restoreLink && (existing.tmdbId != id || existing.tmdbSeasonId != item.tmdbSeasonId)) {
                skipped += "$name · 季 ID 不一致"
                continue
            }
            val base = if (restoreLink) existing.copy(tmdbId = id, tmdbSeasonId = item.tmdbSeasonId) else existing
            val fixed = if (item.originalUtcDay != null && item.releaseDate != null &&
                base.releaseDate in listOf(item.originalUtcDay, item.releaseDate)
            ) base.correctSeasonDay(number, item.tmdbSeasonId, item.releaseDate) else base
            if (fixed == null || !identity.sameWork(fixed.workIdentity()) ||
                !((relatives.filterNot { it.id == existing.id } + fixed).map { it.workIdentity() }).isConsistentGroup()
            ) {
                skipped += "$name · 日期或缓存有其他冲突"
                continue
            }
            if (fixed != existing) {
                val info = listOfNotNull(
                    "关联 TMDb $id".takeIf { restoreLink },
                    "首播日 ${existing.releaseDate} → ${fixed.releaseDate}".takeIf { fixed.releaseDate != existing.releaseDate },
                    "校正季度缓存".takeIf { fixed.seasonsJson != existing.seasonsJson },
                ).joinToString(" · ")
                choices += SeasonRepairChoice(item, info, existing, fixed)
            }
            val old = existing.progressForSeason(number)
            val total = item.totalEpisodes ?: continue
            val donor = otherParents.firstOrNull { it.prefix() == old } ?: continue
            if (original && existing.dedupeKey == item.legacyKey() && old > total && total > 0 &&
                existing.totalEpisodes == total && existing.currentEpisode == old && item.prefix() in 0..total &&
                (existing.seasonProgressJson == null || MetadataCodec.seasonProgress(existing)[number] == old)
            ) {
                val info = "疑似沿用《${donor.parentSeriesTitle}》的进度。连续已看 $old → ${item.prefix()} 集（共 $total 集），保留逐集标记。"
                choices += SeasonRepairChoice(item, info, existing, progress = item.prefix())
            }
        }
        if (backup.appleWatchProjection) for ((row, parent) in verifiedParents) {
            val day = parent.releaseDate ?: continue
            if (row.tmdbId == null || row.tmdbId != parent.tmdbId || row.releaseDate != parent.originalUtcDay ||
                row.year != row.releaseDate?.take(4)?.toIntOrNull() || !parent.workIdentity().valid ||
                !seasons.any { it.tmdbId == row.tmdbId && it.parentSeriesTitle == parent.title }
            ) continue
            val fixed = row.copy(releaseDate = day, year = parent.releaseYear)
            val group = library.filter { it.mediaType == "tv" && it.tmdbId == row.tmdbId && it.id != row.id }
            if ((group + fixed).map { it.workIdentity() }.isConsistentGroup()) {
                choices += SeasonRepairChoice(parent, "首播日 ${row.releaseDate} → $day", row, fixed)
            }
        }
        SeasonRepairPlan(source, choices, skipped)
    }

    suspend fun previewProgress(backup: AniShelfExport): SeasonRepairPlan = db.withTransaction {
        require(backup.app == "AniShelf" && backup.formatVersion == 1 &&
            (backup.entryCount == null || backup.entryCount == backup.entries.size) &&
            (backup.appleWatchProjection || backup.scoreScale == null && backup.androidNotebookImages.isEmpty())
        ) { "请选择原始 Apple 备份或包含分集进度的 iOS JSON" }
        val rows = dao.getAllOnce()
        val choices = mutableListOf<SeasonRepairChoice>()
        val skipped = mutableListOf<String>()
        val claimed = mutableSetOf<Long>()
        val conflicts = mutableSetOf<Long>()
        for (item in backup.entries) {
            if (item.animeType !in setOf("series", "season")) continue
            val main = item.seasonNumber ?: 1
            if ((item.animeType == "season") != (item.seasonNumber != null)) continue
            val incoming = item.androidSeasonProgress.orEmpty().toMutableMap()
            item.androidCurrentEpisode?.let { incoming.putIfAbsent(main, it) }
            if (incoming.values.none { it > 0 }) continue
            val name = seasonDisplayTitle(item.title, item.parentSeriesTitle, item.seasonNumber)
            val identity = item.workIdentity()
            val candidates = rows.filter { row ->
                if (row.animeType != item.animeType || row.mediaType != "tv" ||
                    row.seasonNumber != item.seasonNumber ||
                    row.tmdbSeasonId != null && item.tmdbSeasonId != null && row.tmdbSeasonId != item.tmdbSeasonId
                ) return@filter false
                val sameRecord = item.matchesAppleTrackingRecord(row)
                when {
                    identity.tmdbId != null && (!identity.valid || identity.mediaType != "tv") -> false
                    row.tmdbId == null || identity.tmdbId == null -> sameRecord
                    row.tmdbId != identity.tmdbId -> false
                    else -> identity.sameWork(row.workIdentity()) || sameRecord &&
                        row.releaseDate == item.originalUtcDay && row.workIdentity().valid &&
                        identity.copy(releaseDate = row.releaseDate, year = row.year).sameWork(row.workIdentity())
                }
            }
            val row = candidates.singleOrNull()
            if (row == null || (row.isRewatching ?: false) != item.isRewatching || (row.rewatchCount ?: 0) != item.rewatchCount) {
                skipped += "$name · 未找到唯一匹配的同一轮观看记录"
                continue
            }
            if (row.tmdbId != null && !rows.filter { it.tmdbId == row.tmdbId && it.mediaType == "tv" }
                    .map { it.workIdentity() }.isConsistentGroup()
            ) {
                skipped += "$name · 当前作品的季度身份冲突"
                continue
            }
            if (!claimed.add(row.id)) {
                conflicts += row.id
                skipped += "$name · 来源存在重复记录"
                continue
            }
            val stored = MetadataCodec.seasonProgress(row)
            if (!row.seasonProgressJson.isNullOrBlank() && stored.isEmpty() &&
                row.seasonProgressJson.trim() != "{}") {
                skipped += "$name · 本地进度无法核对"
                continue
            }
            val changed = incoming.filter { (season, count) ->
                season > 0 && (item.seasonNumber == null || season == main) &&
                    count > row.progressForSeason(season) && count > 0
            }
            if (changed.isEmpty()) continue
            val merged = stored + changed
            val corrected = row.copy(
                currentEpisode = changed[main] ?: row.currentEpisode,
                seasonProgressJson = Json.encodeToString(merged),
            )
            val description = changed.toSortedMap().map { (season, count) ->
                "第${season}季 · 连续已看 ${row.progressForSeason(season)} → $count 集"
            }.joinToString("\n")
            val renamed = item.title != row.title
            val message = if (renamed) "当前记录《${row.displayTitle}》，请核对是否为同一作品。\n$description" else description
            choices += SeasonRepairChoice(item, message, row, corrected, confirmTitle = renamed)
        }
        SeasonRepairPlan(backup, choices.filterNot { it.before?.id in conflicts }, skipped, progressOnly = true)
    }

    suspend fun apply(plan: SeasonRepairPlan, selection: Set<Int>, insert: suspend (AniShelfExport) -> Unit) {
        val undo = db.withTransaction {
            require(selection.isNotEmpty() && selection.all { it in plan.choices.indices })
            val latest = if (plan.progressOnly) previewProgress(plan.source) else preview(plan.source)
            check(latest == plan) { "资料库已变化，请重新选择文件核对" }
            val selected = plan.choices.filterIndexed { index, _ -> index in selection }
            val previous = selected.mapNotNull { it.before }.associateBy { it.id }
            val oldCategories = categories.getAll().toSet()
            val beforeIds = dao.getAllOnce().mapTo(mutableSetOf()) { it.id }
            val additions = selected.filter { it.insertion }.map { it.source }
            if (additions.isNotEmpty()) {
                val names = additions.flatMap { it.categoryNames }.toSet()
                insert(plan.source.copy(entries = additions, entryCount = additions.size,
                    categories = plan.source.categories.filter { it.name in names }))
            }
            val newIds = dao.getAllOnce().map { it.id }.filterNot { it in beforeIds }
            check(newIds.size == additions.size) { "发现重复条目，修复已撤销" }
            for ((id, original) in previous) {
                val edits = selected.filter { it.before?.id == id }
                var row = edits.firstNotNullOfOrNull { it.corrected } ?: original
                edits.firstNotNullOfOrNull { it.progress }?.let { count ->
                    val season = requireNotNull(row.seasonNumber)
                    val progress = MetadataCodec.seasonProgress(row) + (season to count)
                    row = row.copy(currentEpisode = count, seasonProgressJson = Json.encodeToString(progress))
                }
                dao.update(row)
            }
            val affected = (newIds + previous.keys).map { snapshot(it) }
            val groups = affected.mapNotNull { it.entry.tmdbId }.distinct()
            check(groups.all { id -> dao.tmdbEntries(id, "tv").map { it.workIdentity() }.isConsistentGroup() }) {
                "季度身份不一致，修复已撤销"
            }
            RepairUndo(previous, affected, categories.getAll().toSet() - oldCategories)
        }
        checkpoint = undo
        _canUndo.value = true
    }

    suspend fun undo() {
        db.withTransaction {
            val undo = checkNotNull(checkpoint) { "没有可撤销的修复" }
            check(undo.written.all { dao.getById(it.entry.id) != null && snapshot(it.entry.id) == it }) {
                "修复后条目已变化，为保留新数据，未执行撤销"
            }
            undo.written.forEach {
                val id = it.entry.id
                val original = undo.previous[id]
                if (original != null) dao.update(original) else {
                    db.episodeNoteDao().deleteFor(id)
                    db.episodeFavoriteDao().deleteFor(id)
                    categories.deleteRefsForEntry(id)
                    dao.delete(id)
                }
            }
            categories.getAll().filter { it in undo.createdCategories }.forEach {
                if (categories.memberIds(it.id).isEmpty()) categories.deleteCategory(it.id)
            }
        }
        forget()
    }

    fun forget() {
        checkpoint = null
        _canUndo.value = false
    }
}
