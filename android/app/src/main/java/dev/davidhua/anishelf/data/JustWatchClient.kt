package dev.davidhua.anishelf.data

import android.util.LruCache
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

internal class JustWatchClient(
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build(),
) {
    private data class Key(val id: Int, val movie: Boolean, val country: String)
    private data class Cached(val at: Long, val links: Map<String, String>)
    private val cache = LruCache<Key, Cached>(64)
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val query = """
        query AniShelfLinks(${'$'}country: Country!, ${'$'}language: Language!, ${'$'}filter: TitleFilter!) {
            popularTitles(country: ${'$'}country, first: 10, filter: ${'$'}filter) {
                edges { node {
                    objectType
                    content(country: ${'$'}country, language: ${'$'}language) {
                        externalIds { tmdbId }
                    }
                    offers(country: ${'$'}country, platform: WEB) {
                        standardWebURL
                        package { clearName }
                    }
                } }
            }
        }
    """.trimIndent()

    suspend fun links(
        id: Int,
        movie: Boolean,
        country: String,
        loadTitles: suspend () -> List<String>,
    ): Map<String, String> {
        val region = country.uppercase(Locale.ROOT)
        if (!region.matches(Regex("[A-Z]{2}"))) return emptyMap()
        val key = Key(id, movie, region)
        fun cached(): Map<String, String>? = cache.get(key)?.takeIf {
            System.currentTimeMillis() - it.at < if (it.links.isEmpty()) 60_000 else 3_600_000
        }?.links
        cached()?.let { return it }
        return mutex.withLock {
            cached()?.let { return@withLock it }
            var links = emptyMap<String, String>()
            for (title in loadTitles().filter(String::isNotBlank).distinct().take(3)) {
                val response = request(title, region)
                links = parseLinks(response, id, movie)
                if (links.isNotEmpty()) break
            }
            cache.put(key, Cached(System.currentTimeMillis(), links))
            links
        }
    }

    private suspend fun request(title: String, country: String): JsonObject {
        val payload = buildJsonObject {
            put("query", query)
            putJsonObject("variables") {
                put("country", country)
                put("language", if (country == "JP") "ja" else "en")
                putJsonObject("filter") { put("searchQuery", title) }
            }
        }
        val request = Request.Builder().url("https://apis.justwatch.com/graphql")
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        return suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) {
                    continuation.resumeWithException(error)
                }
                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching {
                        response.use {
                            if (!it.isSuccessful) throw IOException("JustWatch HTTP ${it.code}")
                            val result = json.parseToJsonElement(it.body?.string().orEmpty()).jsonObject
                            if (result["errors"] != null && result["errors"] != JsonNull) {
                                throw IOException("JustWatch query failed")
                            }
                            result
                        }
                    })
                }
            })
        }
    }

    internal fun parseLinks(response: JsonObject, tmdbId: Int, movie: Boolean): Map<String, String> {
        val edges = ((response["data"] as? JsonObject)?.get("popularTitles") as? JsonObject)
            ?.get("edges") as? JsonArray ?: return emptyMap()
        val matches = edges.mapNotNull { edge ->
            val node = (edge as? JsonObject)?.get("node") as? JsonObject ?: return@mapNotNull null
            val type = (node["objectType"] as? JsonPrimitive)?.contentOrNull
            val content = node["content"] as? JsonObject
            val ids = content?.get("externalIds") as? JsonObject
            val id = (ids?.get("tmdbId") as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
            node.takeIf { id == tmdbId && type == if (movie) "MOVIE" else "SHOW" }
        }
        val node = matches.singleOrNull() ?: return emptyMap()
        val offers = node["offers"] as? JsonArray ?: return emptyMap()
        val links = linkedMapOf<String, String>()
        for (raw in offers) {
            val offer = raw as? JsonObject ?: continue
            val provider = offer["package"] as? JsonObject ?: continue
            val name = (provider["clearName"] as? JsonPrimitive)?.contentOrNull?.trim()
                ?.takeIf(String::isNotBlank) ?: continue
            val url = (offer["standardWebURL"] as? JsonPrimitive)?.contentOrNull?.toHttpUrlOrNull()
                ?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() && it.port == 443 }
                ?: continue
            links.putIfAbsent(name.lowercase(Locale.ROOT), url.toString())
        }
        return links
    }
}
