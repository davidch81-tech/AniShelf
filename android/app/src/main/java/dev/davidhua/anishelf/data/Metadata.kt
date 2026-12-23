package dev.davidhua.anishelf.data

import kotlinx.serialization.json.Json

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
        entry.episodesJson?.let { runCatching { json.decodeFromString<List<EpisodeInfo>>(it) }.getOrNull() }
            ?: emptyList()

    fun genres(entry: EntryEntity): List<String> =
        entry.genresJson?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrNull() }
            ?: emptyList()

    fun seasons(entry: EntryEntity): List<SeasonSummary> =
        entry.seasonsJson?.let { runCatching { json.decodeFromString<List<SeasonSummary>>(it) }.getOrNull() }
            ?: emptyList()
}
