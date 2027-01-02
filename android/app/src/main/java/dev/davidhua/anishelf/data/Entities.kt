package dev.davidhua.anishelf.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class WatchStatus(val raw: String, val label: String) {
    PLANNED("planned", "想看"),
    WATCHING("watching", "在看"),
    WATCHED("watched", "看过"),
    DROPPED("dropped", "搁置");

    companion object {
        fun from(raw: String?): WatchStatus =
            entries.firstOrNull { it.raw == raw } ?: PLANNED
    }
}

/**
 * 一条资料库条目。字段先按“够用”来设计：标题、状态、评分、收藏、笔记、
 * 当前看到第几集，以及从 TMDb 补全的海报与集数。
 */
@Entity(tableName = "entries", indices = [Index(value = ["dedupeKey"], unique = true)])
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Unique storage key. Only WorkIdentity can authorize merging two records. */
    val dedupeKey: String,
    val title: String,
    val parentTitle: String? = null,
    val year: Int? = null,
    val releaseDate: String? = null,
    /** movie / series / season */
    val animeType: String = "series",
    val seasonNumber: Int? = null,
    /** 每季进度：JSON map season -> episode */
    val seasonProgressJson: String? = null,
    /** tmdb 的媒体类型，用于拼 API 路径：tv / movie */
    val mediaType: String = "tv",
    val tmdbId: Int? = null,
    val watchStatus: String = WatchStatus.PLANNED.raw,
    val score: Double? = null,
    val favorite: Boolean = false,
    val notes: String = "",
    val notesEditedAt: Long? = null,
    val dateSaved: String? = null,
    val dateStarted: String? = null,
    val dateFinished: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val overview: String? = null,
    val tagline: String? = null,
    val totalEpisodes: Int? = null,
    val currentEpisode: Int? = null,
    /** 0..1，自动匹配的置信度，方便以后做“手动纠正”界面 */
    val matchConfidence: Float? = null,
    val updatedAt: Long = 0L,

    // ---- TMDb 详情（打开详情页时补全） ----
    val voteAverage: Double? = null,
    val runtimeMinutes: Int? = null,
    /** 角色 + 制作人员，序列化后的 JSON */
    val creditsJson: String? = null,
    /** 分集列表，序列化后的 JSON */
    val episodesJson: String? = null,
    val logoPath: String? = null,
    val seasonsJson: String? = null,
    val genresJson: String? = null,
    val productionCompaniesJson: String? = null,
    val airReminder: Boolean = false,
    val airReminderMuted: Boolean? = null,
    val airReminderLeadMinutes: Int? = null,
    val isRewatching: Boolean? = null,
    val rewatchCount: Int? = null,
    val tmdbSeasonId: Int? = null,
    val seriesStatus: String? = null,
    // 下一集播出信息（TMDb next_episode_to_air）
    val nextAirDate: String? = null,
    val nextAirSeason: Int? = null,
    val nextAirEpisode: Int? = null,
    val nextAirTitle: String? = null,
    /** 下一集开播的绝对时间（毫秒，来自 TVmaze airstamp）；用于精确提前提醒 */
    val nextAirAtMillis: Long? = null,
    val upcomingAirJson: String? = null,
    val metadataLang: String? = null,
    val notifiedAirDate: String? = null,
    val metadataFetchedAt: Long? = null,
) {
    @androidx.room.Ignore var progressSeason: Int? = null
    @androidx.room.Ignore var progressTotal: Int? = null

    val displayTitle: String
        get() = if (animeType == "season") seasonDisplayTitle(title, parentTitle, seasonNumber) else title
    val seriesTitle: String
        get() = parentTitle?.takeIf { animeType == "season" && it.isNotBlank() } ?: title
}

@Serializable
data class CreditCharacter(
    val name: String,
    val character: String,
    val profilePath: String? = null,
)

@Serializable
data class CreditStaff(
    val name: String,
    val job: String,
    val profilePath: String? = null,
)

@Serializable
data class Credits(
    val characters: List<CreditCharacter> = emptyList(),
    val staff: List<CreditStaff> = emptyList(),
)

@Serializable
data class SeasonSummary(
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
    val posterPath: String? = null,
    val tmdbSeasonId: Int? = null,
    val airDate: String? = null,
)

@Serializable
data class EpisodeInfo(
    val number: Int,
    val seasonNumber: Int = 1,
    val title: String,
    val airDate: String? = null,
    val stillPath: String? = null,
    val overview: String? = null,
    val runtime: Int? = null,
    val voteAverage: Double? = null,
    val voteCount: Int? = null,
)

@Entity(
    tableName = "episode_favorites",
    primaryKeys = ["entryId", "seasonNumber", "episodeNumber"],
)
data class EpisodeFavoriteEntity(
    val entryId: Long,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "episode_notes",
    primaryKeys = ["entryId", "seasonNumber", "episodeNumber"],
)
data class EpisodeNoteEntity(
    val entryId: Long,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val text: String,
    val updatedAt: Long = 0L,
)

data class LibraryNote(
    val entryId: Long,
    val entryTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val text: String,
    val posterPath: String? = null,
    val editedAt: Long? = null,
    val backdropPath: String? = null,
    val seriesName: String? = null,
    val entrySeason: Int? = null,
) {
    val displayTitle: String
        get() = seasonDisplayTitle(entryTitle, seriesName, entrySeason)
}

data class NotebookMetadata(val id: Long, val episodesJson: String?)

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** 0..5，用来给分类标签上色 */
    val colorIndex: Int = 0,
    /** 自然语言分类规则，AI 按它重新匹配 */
    val rule: String = "",
)

@Entity(tableName = "entry_categories", primaryKeys = ["entryId", "categoryId"])
data class EntryCategoryCrossRef(
    val entryId: Long,
    val categoryId: Long,
)

@Serializable
data class EpisodeCreditPerson(
    val name: String,
    val role: String,
    val profilePath: String? = null,
)

@Serializable
data class EpisodeCredits(
    val guestStars: List<EpisodeCreditPerson> = emptyList(),
    val writers: List<EpisodeCreditPerson> = emptyList(),
    val directors: List<EpisodeCreditPerson> = emptyList(),
)

private val genericSeason = Regex("""(?:第\s*[零〇一二三四五六七八九十百两0-9]+\s*[季期]|(?:Season|S)\s*\d+|特别篇|Specials?)""", RegexOption.IGNORE_CASE)

// Keep the original season name intact for backup, identity and matching.
internal fun seasonDisplayTitle(raw: String, parent: String?, number: Int?): String {
    val series = parent?.trim()?.takeIf { it.isNotEmpty() } ?: return raw
    val name = raw.trim()
    val label = when (number) {
        null -> name
        0 -> "特别篇"
        else -> "第${number}季"
    }
    return when {
        name.isEmpty() || name.equals(series, true) || genericSeason.matches(name) -> "$series $label".trim()
        name.startsWith(series, true) -> name
        else -> "$series · $name"
    }
}
