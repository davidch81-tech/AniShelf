package dev.davidhua.anishelf.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement

/**
 * AniShelf（iOS 版）导出的 JSON 结构。
 *
 * 对应 Swift 源码：MyAnimeList/Sources/Utils/LibraryExportManager.swift
 * 导出文件示例见 sample/anishelf-export-sample.json。
 */
@Serializable
data class AniShelfExport(
    val app: String = "AniShelf",
    val formatVersion: Int = 1,
    val exportedAt: String? = null,
    val entryCount: Int? = null,
    val entries: List<ExportEntry> = emptyList(),
    val scoreScale: Int? = null,
    val categories: List<ExportCategory> = emptyList(),
    // Validate each value during restore so one malformed attachment cannot reject the library.
    val androidNotebookImages: Map<String, JsonElement> = emptyMap(),
    @Transient val appleWatchProjection: Boolean = false,
)

@Serializable
data class ExportEntry(
    val title: String,
    val parentSeriesTitle: String? = null,
    val releaseYear: Int? = null,
    val releaseDate: String? = null,
    /** movie / series / season */
    val animeType: String = "series",
    val seasonNumber: Int? = null,
    val detailsURL: String? = null,
    val dateSaved: String? = null,
    /** planned / watching / watched / dropped */
    val watchStatus: String = "planned",
    val dateStarted: String? = null,
    val dateFinished: String? = null,
    val score: Double? = null,
    val favorite: Boolean = false,
    // Missing review data cannot express a deletion. Android exports always supply a string.
    val notes: String? = null,
    val androidNotesEditedAt: Long? = null,
    val episodeNotes: List<ExportEpisodeNote> = emptyList(),
    val androidDeletedEpisodeNotes: List<DeletedEpisodeNote> = emptyList(),
    val androidCurrentEpisode: Int? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.json.JsonNames("episodeProgress")
    val androidSeasonProgress: Map<Int, Int>? = null,
    val androidEpisodeWatch: List<ExportWatch> = emptyList(),
    // Presence identifies backups whose legacy fields are projections, rather than the override baseline.
    val androidEpisodeWatchBaselineV1: Map<Int, Int>? = null,
    val bookmarkedEpisodes: List<ExportAnchor> = emptyList(),
    val categoryNames: List<String> = emptyList(),
    val tmdbId: Int? = null,
    val tmdbSeasonId: Int? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val totalEpisodes: Int? = null,
    val androidAirReminder: Boolean? = null,
    val androidAirReminderMuted: Boolean? = null,
    val androidAirReminderLeadMinutes: Int? = null,
    val usingCustomPoster: Boolean = false,
    val isRewatching: Boolean = false,
    val rewatchCount: Int = 0,
    @Transient val originalUtcDay: String? = null,
)

@Serializable
data class DeletedEpisodeNote(val anchor: ExportAnchor, val deletedAt: Long)

@Serializable
data class ExportEpisodeNote(
    val anchor: ExportAnchor = ExportAnchor(),
    val text: String = "",
    /** Swift 默认把 Date 编码成“2001-01-01 起算的秒数”，这里原始保留，导入时再转换。 */
    val updatedAt: JsonElement? = null,
)

@Serializable
data class ExportAnchor(
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
)


@Serializable
data class ExportCategory(val name: String, val rule: String = "", val colorIndex: Int = 0)
