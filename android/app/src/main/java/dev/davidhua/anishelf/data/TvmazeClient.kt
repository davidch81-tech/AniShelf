package dev.davidhua.anishelf.data

import java.io.IOException
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** 下一集的具体开播时间。 */
@Serializable
data class AiringEpisode(
    val startsAtMillis: Long,
    val season: Int?,
    val number: Int?,
    val name: String?,
)

/**
 * TVmaze 免费、无需 key，能给出 airstamp（ISO 时间）——TMDb 只给日期，做不到“提前 15 分钟”。
 */
class TvmazeClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    /** 未来一段时间内的全部已排期剧集（TVmaze 会提前列出若干周）。 */
    suspend fun upcomingEpisodes(
        imdbId: String?,
        fromMillis: Long,
        toMillis: Long,
    ): List<AiringEpisode> = withContext(Dispatchers.IO) {
        val imdb = imdbId?.trim().orEmpty()
        if (!imdb.startsWith("tt")) return@withContext emptyList()
        runCatching {
            val showId = showIdByImdb(imdb) ?: return@withContext emptyList()
            val list = getArray("https://api.tvmaze.com/shows/$showId/episodes")
            list.mapNotNull { element ->
                val o = element.jsonObject
                val stamp = o.string("airstamp") ?: return@mapNotNull null
                val millis = runCatching {
                    OffsetDateTime.parse(stamp).toInstant().toEpochMilli()
                }.getOrNull() ?: return@mapNotNull null
                if (millis < fromMillis || millis > toMillis) return@mapNotNull null
                AiringEpisode(
                    startsAtMillis = millis,
                    season = o.int("season"),
                    number = o.int("number"),
                    name = o.string("name"),
                )
            }.sortedBy { it.startsAtMillis }
        }.getOrDefault(emptyList())
    }

    suspend fun nextEpisodeByImdb(imdbId: String?): AiringEpisode? = withContext(Dispatchers.IO) {
        val imdb = imdbId?.trim().orEmpty()
        if (!imdb.startsWith("tt")) return@withContext null
        runCatching {
            val showId = showIdByImdb(imdb) ?: return@withContext null
            val show = get("https://api.tvmaze.com/shows/$showId", mapOf("embed[]" to "nextepisode"))
            val next = show["_embedded"]?.jsonObject?.get("nextepisode")?.jsonObject
                ?: return@withContext null
            val stamp = next.string("airstamp") ?: return@withContext null
            val millis = OffsetDateTime.parse(stamp).toInstant().toEpochMilli()
            AiringEpisode(
                startsAtMillis = millis,
                season = next.int("season"),
                number = next.int("number"),
                name = next.string("name"),
            )
        }.getOrNull()
    }

    private fun showIdByImdb(imdbId: String): Int? {
        val hit = get("https://api.tvmaze.com/lookup/shows", mapOf("imdb" to imdbId))
        return hit.int("id")
    }

    private fun getArray(url: String): kotlinx.serialization.json.JsonArray {
        val request = Request.Builder()
            .url(url.toHttpUrl())
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("TVmaze 请求失败（HTTP ${response.code}）")
            return json.parseToJsonElement(body).jsonArray
        }
    }

    private fun get(url: String, params: Map<String, String>): JsonObject {
        val builder = url.toHttpUrl().newBuilder()
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val request = Request.Builder()
            .url(builder.build())
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("TVmaze 请求失败（HTTP ${response.code}）")
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun JsonObject.string(key: String): String? {
        val element = this[key] ?: return null
        if (element is kotlinx.serialization.json.JsonNull) return null
        return element.jsonPrimitive.contentOrNull
    }

    private fun JsonObject.int(key: String): Int? {
        val element = this[key] ?: return null
        if (element is kotlinx.serialization.json.JsonNull) return null
        return element.jsonPrimitive.intOrNull
    }
}

/** upcomingAirJson 的编码/解码。 */
object AiringCodec {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    fun encode(list: List<AiringEpisode>): String = json.encodeToString<List<AiringEpisode>>(list)
    fun decode(raw: String?): List<AiringEpisode> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AiringEpisode>>(raw) }
            .getOrDefault(emptyList())
    }
}
