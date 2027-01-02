package dev.davidhua.anishelf.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resumeWithException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

internal enum class SearchType(val endpoint: String, val label: String) {
    ALL("multi", "全部动画"),
    SERIES("tv", "TV 动画"),
    MOVIE("movie", "动画电影"),
}

@Serializable
data class SearchHit(
    val tmdbId: Int,
    val mediaType: String,
    val title: String,
    val originalTitle: String?,
    val year: Int?,
    val posterPath: String?,
    val popularity: Double,
    val overview: String? = null,
    val releaseDate: String? = null,
)

internal enum class PreviewStaffRole(val label: String, private vararg val jobs: String) {
    ORIGINAL("原作", "Original Story", "Original Concept", "Original Series Creator", "Novel", "Comic Book", "Manga", "Book", "Graphic Novel", "Original Film Writer"),
    WRITER("编剧", "Writer", "Screenplay", "Series Composition", "Script", "Script Writer", "Teleplay", "Head Writer"),
    DIRECTOR("导演", "Director", "Series Director", "Chief Director", "Co-Director", "Supervising Director");

    fun matches(job: String) = jobs.any { it.equals(job.trim(), ignoreCase = true) }
}

internal data class SearchWorkDetails(
    val posterPath: String? = null,
    val backdropPath: String? = null,
    val overview: String? = null,
    val companies: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val regions: List<String> = emptyList(),
    val credits: Credits = Credits(),
)

data class TvDetails(
    val posterPath: String?,
    val backdropPath: String?,
    val logoPath: String?,
    val overview: String?,
    val totalEpisodes: Int?,
    val voteAverage: Double?,
    val runtimeMinutes: Int?,
    val seasons: Int?,
    val status: String?,
    val credits: Credits,
    val nextAirDate: String? = null,
    val nextAirSeason: Int? = null,
    val nextAirEpisode: Int? = null,
    val nextAirTitle: String? = null,
    val seasonsList: List<SeasonSummary> = emptyList(),
    val genres: List<String> = emptyList(),
    val tagline: String? = null,
    val originalLanguage: String? = null,
    val releaseDate: String? = null,
    val productionCompanies: List<String> = emptyList(),
)

data class MovieDetails(
    val posterPath: String?,
    val backdropPath: String?,
    val logoPath: String?,
    val overview: String?,
    val voteAverage: Double?,
    val runtimeMinutes: Int?,
    val status: String?,
    val credits: Credits,
    val nextAirDate: String? = null,
    val nextAirSeason: Int? = null,
    val nextAirEpisode: Int? = null,
    val nextAirTitle: String? = null,
    val seasonsList: List<SeasonSummary> = emptyList(),
    val genres: List<String> = emptyList(),
    val tagline: String? = null,
    val originalLanguage: String? = null,
    val releaseDate: String? = null,
    val productionCompanies: List<String> = emptyList(),
)

internal data class TmdbLogo(val path: String, val language: String?, val region: String? = null)

internal data class NotebookLogo(val path: String?, val matchesUserLanguage: Boolean, val translatedTitle: String?)

private fun logoLanguage(tag: String?): String? =
    tag?.substringBefore('-')?.substringBefore('_')?.lowercase()?.let {
        if (it in setOf("cn", "yue")) "zh" else it
    }

internal fun chineseLogoScript(tag: String?, region: String? = null): String? {
    val locale = java.util.Locale.forLanguageTag(tag.orEmpty().replace('_', '-'))
    return locale.script.takeIf { it == "Hans" || it == "Hant" } ?: when (
        region?.uppercase() ?: locale.country
    ) {
        "CN", "SG", "MY" -> "Hans"
        "TW", "HK", "MO" -> "Hant"
        else -> null
    }
}

internal fun selectNotebookLogo(logos: List<TmdbLogo>, wanted: String, original: String?): TmdbLogo? {
    val language = logoLanguage(wanted)
    val matching = logos.filter { logoLanguage(it.language) == language && language != null }
    if (language == "zh") {
        val script = chineseLogoScript(wanted) ?: "Hans"
        return matching.firstOrNull { chineseLogoScript(it.language, it.region) == script }
            ?: matching.firstOrNull { chineseLogoScript(it.language, it.region) == null }
            ?: matching.firstOrNull()
            ?: logos.firstOrNull { logoLanguage(it.language) == logoLanguage(original) && original != null }
            ?: logos.firstOrNull { it.language.isNullOrBlank() }
    }
    return matching.firstOrNull()
        ?: logos.firstOrNull { logoLanguage(it.language) == logoLanguage(original) && original != null }
        ?: logos.firstOrNull { it.language.isNullOrBlank() }
}

internal data class WatchProvider(
    val id: Int,
    val name: String,
    val logoPath: String?,
    val priority: Int,
)

internal data class RegionalWatchProviders(val url: String, val providers: List<WatchProvider>)

internal data class TmdbSocialLink(val platform: String, val url: String)

private val socialHandle = Regex("[A-Za-z0-9_][A-Za-z0-9_.-]*")

internal fun tmdbSocialLinks(ids: JsonObject): List<TmdbSocialLink> = buildList {
    fun addAccount(key: String, platform: String, host: String) {
        val value = (ids[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
        val handle = value?.trim()?.removePrefix("@")?.takeIf(socialHandle::matches) ?: return
        val url = "https://$host".toHttpUrl().newBuilder().addPathSegment(handle).build()
        add(TmdbSocialLink(platform, url.toString()))
    }
    addAccount("facebook_id", "Facebook", "www.facebook.com")
    addAccount("twitter_id", "X", "x.com")
    addAccount("instagram_id", "Instagram", "www.instagram.com")
}

/**
 * 一个很薄的 TMDb v3 客户端：搜索、剧集/电影详情（带演职员）、分集列表。
 *
 * 文档：https://developer.themoviedb.org/reference/intro/getting-started
 */
class TmdbClient(
    private val apiKeyProvider: () -> String,
    private val languageProvider: () -> String = { "zh-CN" },
    private val proxyProvider: () -> Boolean = { false },
    private val posterLanguageProvider: () -> String = { "zh" },
    private val searchLanguageProvider: () -> String = { "zh" },
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build(),
) {
    private val baseUrl: String
        get() = if (proxyProvider()) "https://api.tmdb.org/3" else "https://api.themoviedb.org/3"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // TMDb 会把很多字段返回成 JSON null（例如已完结剧的 next_episode_to_air、
    // 没有海报时的 poster_path）；直接调用 .jsonObject/.jsonPrimitive 会抛
    // “JsonNull is not a JsonObject”，所以统一用安全访问器。
    private fun JsonObject.str(key: String): String? {
        val element = this[key] as? JsonPrimitive ?: return null
        if (element is kotlinx.serialization.json.JsonNull) return null
        return element.contentOrNull
    }

    private fun JsonObject.int(key: String): Int? {
        val element = this[key] as? JsonPrimitive ?: return null
        if (element is kotlinx.serialization.json.JsonNull) return null
        return element.intOrNull
    }

    private fun JsonObject.dbl(key: String): Double? {
        val element = this[key] as? JsonPrimitive ?: return null
        if (element is kotlinx.serialization.json.JsonNull) return null
        return element.doubleOrNull
    }

    private fun JsonObject.arr(key: String): kotlinx.serialization.json.JsonArray? =
        this[key] as? kotlinx.serialization.json.JsonArray

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun key(): String {
        val key = apiKeyProvider().trim()
        if (key.isEmpty()) throw IllegalStateException("还没有填写 TMDb API Key")
        return key
    }

    private suspend fun get(
        path: String,
        params: Map<String, String> = emptyMap(),
        apiKey: String = key(),
    ): JsonObject {
        val primary = baseUrl
        val fallback = if (primary.contains("api.tmdb.org")) {
            "https://api.themoviedb.org/3"
        } else {
            "https://api.tmdb.org/3"
        }
        return try {
            execute(primary, path, params, apiKey)
        } catch (_: IOException) {
            execute(fallback, path, params, apiKey)
        }
    }

    private suspend fun execute(
        host: String,
        path: String,
        params: Map<String, String>,
        apiKey: String,
    ): JsonObject {
        val url = host.toHttpUrl().newBuilder()
            .addPathSegments(path.trimStart('/'))
            .addQueryParameter("api_key", apiKey)
            .apply { params.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()

        // Let the next edit start immediately, even when a previous host is slow.
        return suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching {
                        response.use {
                            if (!it.isSuccessful) {
                                throw IOException("TMDb 请求失败（HTTP ${it.code}）")
                            }
                            json.parseToJsonElement(it.body?.string().orEmpty()).jsonObject
                        }
                    })
                }
            })
        }
    }

    suspend fun validate(candidate: String? = null): Boolean = try {
        get("configuration", apiKey = candidate ?: key())
        true
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private fun searchLanguageTag(): String = when (searchLanguageProvider()) {
        "ja" -> "ja-JP"
        "en" -> "en-US"
        else -> languageProvider()
    }

    private fun imageLanguages(): String = "zh,ja,en,null"

    /** 把 TMDb 的 original_language（zh/ja/en）映射成请求语言 tag。 */
    private fun langTag(lang: String?): String? = when (lang) {
        "zh" -> "zh-CN"
        "ja" -> "ja-JP"
        "en" -> "en-US"
        null, "" -> null
        else -> null
    }

    fun currentLanguage(): String = languageProvider()

    // Existing library reconciliation can also target imported non-animation titles.
    suspend fun searchMulti(query: String): List<SearchHit> =
        searchTitles(query, SearchType.ALL, searchLanguageTag(), animationOnly = false)

    internal suspend fun searchTitles(
        query: String,
        type: SearchType,
        language: String,
        animationOnly: Boolean = true,
    ): List<SearchHit> {
        if (query.isBlank()) return emptyList()
        val languages = listOf(language, "en-US").distinct()
        for (locale in languages) {
            // A mixed first page can contain only people and live-action matches for short titles.
            val limit = if (animationOnly) 3 else 1
            for (page in 1..limit) {
                val obj = get(
                    "search/${type.endpoint}",
                    mapOf(
                        "query" to query,
                        "language" to locale,
                        "include_adult" to "false",
                        "page" to page.toString(),
                    ),
                )
                val hits = parseSearchResults(obj, type, animationOnly)
                if (hits.isNotEmpty()) return hits
                if (page >= (obj.int("total_pages") ?: 1)) break
            }
        }
        return emptyList()
    }

    internal suspend fun weeklyAnimation(type: SearchType, language: String): WeeklyAnimationBatch {
        require(type != SearchType.ALL)
        val hits = linkedMapOf<Int, SearchHit>()
        val target = 12
        for (page in 1..4) {
            val response = try {
                get("trending/${type.endpoint}/week", mapOf("language" to language, "page" to page.toString()))
                    .also {
                        if (it.arr("results") == null) throw IOException("TMDb 趋势响应缺少结果")
                    }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (page == 1) throw error
                return WeeklyAnimationBatch(hits.values.toList(), complete = false)
            }
            // If a host repeats page one, keep its ranking and leave the refresh retryable.
            val reportedPage = response.int("page")
            if (page > 1 && reportedPage != null && reportedPage != page) {
                return WeeklyAnimationBatch(hits.values.toList(), complete = false)
            }

            for (hit in parseSearchResults(response, type, animationOnly = true)) {
                hits.putIfAbsent(hit.tmdbId, hit)
                if (hits.size == target) return WeeklyAnimationBatch(hits.values.toList())
            }
            if (page >= (response.int("total_pages") ?: 1)) break
        }
        return WeeklyAnimationBatch(hits.values.toList())
    }

    private fun parseSearchResults(
        obj: JsonObject,
        filter: SearchType,
        animationOnly: Boolean,
    ): List<SearchHit> {
        return obj.arr("results").orEmpty().mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            val type = o.str("media_type") ?: filter.endpoint
            if (type != "tv" && type != "movie") return@mapNotNull null
            if (filter != SearchType.ALL && type != filter.endpoint) return@mapNotNull null
            if (animationOnly && o.arr("genre_ids").orEmpty().none { (it as? JsonPrimitive)?.intOrNull == 16 }) {
                return@mapNotNull null
            }
            val id = o.int("id") ?: return@mapNotNull null
            val title = o.str("name")
                ?: o.str("title")
                ?: return@mapNotNull null
            val date = o.str("first_air_date")
                ?: o.str("release_date")
            SearchHit(
                tmdbId = id,
                mediaType = type,
                title = title,
                originalTitle = o.str("original_name")
                    ?: o.str("original_title"),
                year = date?.take(4)?.toIntOrNull(),
                releaseDate = date?.takeIf { it.isNotBlank() },
                posterPath = o.str("poster_path"),
                popularity = o.dbl("popularity") ?: 0.0,
                overview = o.str("overview")?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
    }

    private val notebookLogos = android.util.LruCache<Triple<String, Int, String>, NotebookLogo>(64)

    internal suspend fun notebookLogo(mediaType: String, id: Int, userLanguage: String): NotebookLogo {
        val type = if (mediaType == "movie") "movie" else "tv"
        val cacheKey = Triple(type, id, userLanguage)
        notebookLogos.get(cacheKey)?.let { return it }
        val chinese = if (chineseLogoScript(userLanguage) == "Hant") "zh-TW" else "zh-CN"
        val details = get("$type/$id", mapOf("language" to chinese))
        // The images endpoint is deliberately unfiltered so original-language logos can also be found.
        val logos = get("$type/$id/images").arr("logos").orEmpty().mapNotNull { element ->
            val logo = element as? JsonObject ?: return@mapNotNull null
            val path = logo.str("file_path")?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            TmdbLogo(path, logo.str("iso_639_1"), logo.str("iso_3166_1"))
        }
        val selected = selectNotebookLogo(logos, userLanguage, details.str("original_language"))
        val translated = details.str(if (type == "movie") "title" else "name")
        val originalTitle = details.str(if (type == "movie") "original_title" else "original_name")
        return NotebookLogo(
            selected?.path,
            selected != null && logoLanguage(selected.language) == logoLanguage(userLanguage),
            translated?.takeIf { it.isNotBlank() && it != originalTitle },
        ).also { notebookLogos.put(cacheKey, it) }
    }

    // Fetch only the localized fields needed by the desktop, without a library re-match.
    internal suspend fun widgetMetadata(id: Int, movie: Boolean, language: String,
                                        season: Int?, episode: Int?): Map<String, String> {
        val path = when {
            episode != null && season != null -> "tv/$id/season/$season/episode/$episode"
            movie -> "movie/$id"
            else -> "tv/$id"
        }
        val result = get(path, mapOf("language" to language))
        return listOf("poster_path", "backdrop_path", "overview", "name", "still_path").mapNotNull { key ->
            result.str(key)?.takeIf { it.isNotBlank() }?.let { key to it }
        }.toMap()
    }

    internal suspend fun searchWorkDetails(hit: SearchHit, language: String): SearchWorkDetails {
        val type = if (hit.mediaType == "movie") "movie" else "tv"
        val result = get("$type/${hit.tmdbId}", mapOf("language" to language, "append_to_response" to "credits"))
        val regions = result.arr("origin_country").orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.ifEmpty {
                result.arr("production_countries").orEmpty().mapNotNull {
                    (it as? JsonObject)?.str("iso_3166_1")
                }
            }
        return SearchWorkDetails(
            posterPath = result.str("poster_path"),
            backdropPath = result.str("backdrop_path"),
            overview = result.str("overview")?.takeIf { it.isNotBlank() },
            companies = productionCompanies(result),
            genres = parseGenres(result, excludeAnimation = true),
            regions = regions.distinct(),
            credits = parseCredits(result.obj("credits"), preview = true),
        )
    }

    suspend fun tvDetails(id: Int): TvDetails {
        val o = get(
            "tv/$id",
            mapOf(
                "language" to languageProvider(),
                "append_to_response" to "credits,images",
                "include_image_language" to imageLanguages(),
            ),
        )
        val runtimes = o.arr("episode_run_time")
        val runtime = runtimes?.mapNotNull { it.jsonPrimitive.intOrNull }?.firstOrNull()
        val original = o.str("original_language")
        var overview = o.str("overview")
        var tagline = o.str("tagline")
        var logo = pickLogo(o, original)
        if (overview.isNullOrBlank() || tagline.isNullOrBlank() || logo == null) {
            val fallbacks = listOfNotNull(langTag(original), "en-US")
                .filter { it != languageProvider() }
                .distinct()
            for (lang in fallbacks) {
                val f = runCatching {
                    get(
                        "tv/$id",
                        mapOf(
                            "language" to lang,
                            "append_to_response" to "images",
                            "include_image_language" to imageLanguages(),
                        ),
                    )
                }.getOrNull() ?: continue
                if (overview.isNullOrBlank()) overview = f.str("overview")
                if (tagline.isNullOrBlank()) tagline = f.str("tagline")
                if (logo == null) logo = pickLogo(f, original)
                if (!overview.isNullOrBlank() && !tagline.isNullOrBlank() && logo != null) break
            }
        }
        return TvDetails(
            posterPath = o.str("poster_path"),
            backdropPath = o.str("backdrop_path"),
            logoPath = logo,
            overview = overview,
            totalEpisodes = o.int("number_of_episodes"),
            voteAverage = o.dbl("vote_average"),
            runtimeMinutes = runtime,
            seasons = o.int("number_of_seasons"),
            status = o.str("status"),
            credits = parseCredits(o.obj("credits")),
            nextAirDate = o.obj("next_episode_to_air")?.str("air_date"),
            nextAirSeason = o.obj("next_episode_to_air")?.int("season_number"),
            nextAirEpisode = o.obj("next_episode_to_air")?.int("episode_number"),
            nextAirTitle = o.obj("next_episode_to_air")?.str("name"),
            seasonsList = o.arr("seasons")?.mapNotNull { element ->
                val season = element.jsonObject
                val number = season.int("season_number") ?: return@mapNotNull null
                SeasonSummary(
                    seasonNumber = number,
                    name = season.str("name") ?: "第 $number 季",
                    episodeCount = season.int("episode_count") ?: 0,
                    posterPath = season.str("poster_path"),
                    tmdbSeasonId = season.int("id"),
                    airDate = season.str("air_date")?.takeIf { it.isNotBlank() },
                )
            }?.filter { it.seasonNumber > 0 || (it.seasonNumber == 0 && it.episodeCount > 0) }.orEmpty(),
            genres = parseGenres(o),
            tagline = tagline,
            originalLanguage = original,
            releaseDate = o.str("first_air_date"),
            productionCompanies = productionCompanies(o),
        )
    }

    suspend fun movieDetails(id: Int): MovieDetails {
        val o = get(
            "movie/$id",
            mapOf(
                "language" to languageProvider(),
                "append_to_response" to "credits,images",
                "include_image_language" to imageLanguages(),
            ),
        )
        val original = o.str("original_language")
        var overview = o.str("overview")
        var tagline = o.str("tagline")
        var logo = pickLogo(o, original)
        if (overview.isNullOrBlank() || tagline.isNullOrBlank() || logo == null) {
            val fallbacks = listOfNotNull(langTag(original), "en-US")
                .filter { it != languageProvider() }
                .distinct()
            for (lang in fallbacks) {
                val f = runCatching {
                    get(
                        "movie/$id",
                        mapOf(
                            "language" to lang,
                            "append_to_response" to "images",
                            "include_image_language" to imageLanguages(),
                        ),
                    )
                }.getOrNull() ?: continue
                if (overview.isNullOrBlank()) overview = f.str("overview")
                if (tagline.isNullOrBlank()) tagline = f.str("tagline")
                if (logo == null) logo = pickLogo(f, original)
                if (!overview.isNullOrBlank() && !tagline.isNullOrBlank() && logo != null) break
            }
        }
        return MovieDetails(
            posterPath = o.str("poster_path"),
            backdropPath = o.str("backdrop_path"),
            logoPath = logo,
            overview = overview,
            voteAverage = o.dbl("vote_average"),
            runtimeMinutes = o.int("runtime"),
            status = o.str("status"),
            credits = parseCredits(o.obj("credits")),
            genres = parseGenres(o),
            tagline = tagline,
            originalLanguage = original,
            releaseDate = o.str("release_date"),
            productionCompanies = productionCompanies(o),
        )
    }

    private suspend fun externalIds(id: Int, isMovie: Boolean): JsonObject {
        val type = if (isMovie) "movie" else "tv"
        return get("$type/$id/external_ids")
    }

    internal suspend fun socialLinks(id: Int, isMovie: Boolean): List<TmdbSocialLink> =
        tmdbSocialLinks(externalIds(id, isMovie))

    internal suspend fun streamingSearchTitles(id: Int, isMovie: Boolean): List<String> {
        val data = get("${if (isMovie) "movie" else "tv"}/$id", mapOf("language" to "en-US"))
        return listOfNotNull(
            data.str(if (isMovie) "original_title" else "original_name"),
            data.str(if (isMovie) "title" else "name"),
        ).filter(String::isNotBlank).distinct()
    }

    internal suspend fun officialHomepage(id: Int, isMovie: Boolean): String? {
        val data = get("${if (isMovie) "movie" else "tv"}/$id", mapOf("language" to languageProvider()))
        return data.str("homepage")?.let { value ->
            runCatching { value.toHttpUrl() }.getOrNull()?.takeIf {
                it.scheme in setOf("https", "http") && it.username.isEmpty() && it.password.isEmpty()
            }?.toString()
        }
    }

    internal suspend fun watchProviders(
        id: Int,
        isMovie: Boolean,
        season: Int?,
    ): Map<String, RegionalWatchProviders> {
        val path = when {
            isMovie -> "movie/$id"
            season != null -> "tv/$id/season/$season"
            else -> "tv/$id"
        }
        return parseWatchProviders(get("$path/watch/providers"))
    }

    internal fun parseWatchProviders(response: JsonObject): Map<String, RegionalWatchProviders> =
        response.obj("results").orEmpty().mapNotNull { (region, value) ->
            val data = value as? JsonObject ?: return@mapNotNull null
            val url = data.str("link")?.let { raw ->
                runCatching { raw.toHttpUrl() }.getOrNull()?.takeIf {
                    it.isHttps && it.host in setOf("www.themoviedb.org", "themoviedb.org") &&
                        it.username.isEmpty() && it.password.isEmpty()
                }
            } ?: return@mapNotNull null
            val providers = listOf("flatrate", "free", "ads", "rent", "buy")
                .flatMap { data.arr(it).orEmpty() }
                .mapNotNull provider@{ raw ->
                    val item = raw as? JsonObject ?: return@provider null
                    val id = item.int("provider_id") ?: return@provider null
                    val name = item.str("provider_name")?.takeIf(String::isNotBlank)
                        ?: return@provider null
                    WatchProvider(id, name, item.str("logo_path"), item.int("display_priority") ?: Int.MAX_VALUE)
                }
                .distinctBy(WatchProvider::id)
                .sortedWith(compareBy(WatchProvider::priority, WatchProvider::name))
            if (providers.isEmpty()) null else region to RegionalWatchProviders(url.toString(), providers)
        }.toMap()

    /** IMDb id，用于向 TVmaze 查具体开播时间。 */
    suspend fun externalImdbId(tvId: Int): String? =
        externalIds(tvId, isMovie = false).str("imdb_id")?.takeIf { it.startsWith("tt") }

    /** 中文 tagline 常为空，回退取英文。 */
    suspend fun englishTagline(tvId: Int, isMovie: Boolean): String? {
        val path = if (isMovie) "movie/$tvId" else "tv/$tvId"
        val o = get(path, mapOf("language" to "en-US"))
        return o.str("tagline")?.takeIf { it.isNotBlank() }
    }

    private val originalLanguageCache = java.util.concurrent.ConcurrentHashMap<Int, String>()

    suspend fun originalLanguage(tvId: Int): String? {
        originalLanguageCache[tvId]?.let { return it }
        val lang = runCatching {
            get("tv/$tvId", mapOf("language" to "en-US")).str("original_language")
        }.getOrNull()
        if (!lang.isNullOrBlank()) originalLanguageCache[tvId] = lang
        return lang
    }

    suspend fun episodeDetails(
        tvId: Int,
        seasonNumber: Int,
        episodeNumber: Int,
        originalLanguage: String? = null,
    ): EpisodeInfo? {
        suspend fun fetch(language: String) = runCatching {
            get(
                "tv/$tvId/season/$seasonNumber/episode/$episodeNumber",
                mapOf("language" to language),
            )
        }.getOrNull()
        var o = fetch(languageProvider())
        if (o == null || o.str("overview").isNullOrBlank()) {
            val original = originalLanguage
            if (!original.isNullOrBlank() && original != languageProvider()) {
                o = fetch(original) ?: o
            }
        }
        if (o == null || o.str("overview").isNullOrBlank()) {
            o = fetch("en-US") ?: o
        }
        o ?: return null
        return EpisodeInfo(
            number = o.int("episode_number") ?: episodeNumber,
            seasonNumber = o.int("season_number") ?: seasonNumber,
            title = o.str("name") ?: "",
            airDate = o.str("air_date"),
            stillPath = o.str("still_path"),
            overview = o.str("overview"),
            runtime = o.int("runtime"),
            voteAverage = o.dbl("vote_average"),
            voteCount = o.int("vote_count"),
        )
    }

    suspend fun episodeCredits(tvId: Int, seasonNumber: Int, episodeNumber: Int): EpisodeCredits {
        val o = get("tv/$tvId/season/$seasonNumber/episode/$episodeNumber/credits")
        val cast = o.arr("cast")?.mapNotNull { element ->
            val person = element.jsonObject
            val name = person.str("name") ?: return@mapNotNull null
            EpisodeCreditPerson(
                name = name,
                role = person.str("character").orEmpty(),
                profilePath = person.str("profile_path"),
            )
        }?.take(12).orEmpty()
        val crew = o.arr("crew")?.mapNotNull { element ->
            val person = element.jsonObject
            val name = person.str("name") ?: return@mapNotNull null
            val job = person.str("job") ?: return@mapNotNull null
            Triple(
                name,
                job,
                person.str("profile_path"),
            )
        }.orEmpty()
        fun pick(vararg jobs: String): List<EpisodeCreditPerson> = crew
            .filter { it.second in jobs }
            .map { EpisodeCreditPerson(it.first, it.second, it.third) }
            .distinctBy { it.name }
            .take(6)

        return EpisodeCredits(
            guestStars = cast,
            writers = pick("Writer", "Teleplay", "Screenplay", "Story"),
            directors = pick("Director"),
        )
    }

    suspend fun seasonEpisodes(tvId: Int, seasonNumber: Int): List<EpisodeInfo> {
        val o = get(
            "tv/$tvId/season/$seasonNumber",
            mapOf("language" to languageProvider()),
        )
        val episodes = o.arr("episodes") ?: return emptyList()
        return episodes.mapNotNull { element ->
            val e = element.jsonObject
            val number = e["episode_number"]?.let { (it as? JsonPrimitive)?.intOrNull } ?: return@mapNotNull null
            val name = e["name"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: "第 $number 集"
            EpisodeInfo(
                number = number,
                seasonNumber = seasonNumber,
                title = name,
                airDate = e["air_date"]?.let { (it as? JsonPrimitive)?.contentOrNull },
                stillPath = e["still_path"]?.let { (it as? JsonPrimitive)?.contentOrNull },
                overview = e["overview"]?.let { (it as? JsonPrimitive)?.contentOrNull },
                runtime = e["runtime"]?.let { (it as? JsonPrimitive)?.intOrNull },
                voteAverage = e["vote_average"]?.let { (it as? JsonPrimitive)?.doubleOrNull }?.takeIf { it > 0 },
                voteCount = e["vote_count"]?.let { (it as? JsonPrimitive)?.intOrNull },
            )
        }
    }

    /** 优先信息语言 → 原产地语言 → 中文/日文/英文 → 任意 logo。 */
    private fun pickLogo(o: JsonObject, originalLanguage: String? = null): String? {
        val logos = o.obj("images")?.get("logos")?.jsonArray ?: return null
        val candidates = logos.mapNotNull { element ->
            val l = element.jsonObject
            val path = l["file_path"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: return@mapNotNull null
            val lang = l["iso_639_1"]?.let { (it as? JsonPrimitive)?.contentOrNull }
            path to lang
        }
        val wanted = buildList {
            langTag(java.util.Locale.getDefault().language)?.let { add(it.substringBefore("-").lowercase()) }
            add(languageProvider().substringBefore("-").lowercase())
            originalLanguage?.let { add(it) }
            add("zh"); add("ja"); add("en")
        }.distinct()
        return wanted.firstNotNullOfOrNull { lang ->
            candidates.firstOrNull { it.second == lang }?.first
        } ?: candidates.firstOrNull()?.first
    }

    private fun productionCompanies(o: JsonObject): List<String> =
        o.arr("production_companies").orEmpty().mapNotNull {
            (it as? JsonObject)?.str("name")?.takeIf(String::isNotBlank)
        }.distinct()

    private fun parseGenres(o: JsonObject, excludeAnimation: Boolean = false): List<String> =
        o.arr("genres").orEmpty().mapNotNull { value ->
            val genre = value as? JsonObject ?: return@mapNotNull null
            val name = genre.str("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            name.takeUnless { excludeAnimation && (genre.int("id") == 16 || isAnimationGenre(name)) }
        }

    private fun parseCredits(obj: JsonObject?, preview: Boolean = false): Credits {
        if (obj == null) return Credits()
        val characters = obj["cast"]?.jsonArray?.mapNotNull { element ->
            val c = element.jsonObject
            val name = c["name"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: return@mapNotNull null
            val character = c["character"]?.let { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            CreditCharacter(
                name = name,
                character = character,
                profilePath = c["profile_path"]?.let { (it as? JsonPrimitive)?.contentOrNull },
            )
        }?.take(15).orEmpty()

        val preferredJobs = listOf("Director", "Series Director", "Original Story", "Writer", "Screenplay", "Character Designer", "Original Music Composer")
        val staff = obj["crew"]?.jsonArray?.mapNotNull { element ->
            val c = element.jsonObject
            val name = c["name"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: return@mapNotNull null
            val job = c["job"]?.let { (it as? JsonPrimitive)?.contentOrNull } ?: return@mapNotNull null
            CreditStaff(
                name = name,
                job = job,
                profilePath = c["profile_path"]?.let { (it as? JsonPrimitive)?.contentOrNull },
            )
        }.orEmpty()
        val visibleStaff = if (preview) {
            PreviewStaffRole.entries.flatMap { role ->
                staff.filter { role.matches(it.job) }.distinctBy { it.name }.take(3)
            }
        } else staff.sortedBy { staffRank(it.job, preferredJobs) }.take(12)

        return Credits(characters = characters, staff = visibleStaff)
    }

    private fun staffRank(job: String, preferred: List<String>): Int {
        val index = preferred.indexOf(job)
        return if (index >= 0) index else preferred.size
    }
}
