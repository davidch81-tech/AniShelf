package dev.davidhua.anishelf.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbWatchProvidersTest {
    @Test fun retrievesTheRequestedScopeAndKeepsProviderListsRegional() = runBlocking {
        val paths = mutableListOf<String>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            paths.add(request.url.encodedPath)
            val fixture = """
                {"results":{
                    "JP":{"link":"https://www.themoviedb.org/tv/17/watch?locale=JP",
                        "buy":[{"provider_id":9,"provider_name":"Apple TV","display_priority":8}],
                        "flatrate":[{"provider_id":8,"provider_name":"Netflix","logo_path":"/n.png","display_priority":1},
                                   {"provider_id":8,"provider_name":"Netflix","display_priority":1},null]},
                    "US":{"link":"https://www.themoviedb.org/tv/17/watch?locale=US",
                        "ads":[{"provider_id":4,"provider_name":"Crunchyroll"}]},
                    "CN":{"link":"https://www.themoviedb.org/tv/17/watch?locale=CN"},
                    "GB":{"link":"https://example.org/watch","ads":[{"provider_id":4,"provider_name":"Crunchyroll"}]}
                }}
            """.trimIndent()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(fixture.toResponseBody()).build()
        }.build()
        val client = TmdbClient({ "fixture" }, http = http)
        val series = client.watchProviders(17, isMovie = false, season = null)
        client.watchProviders(17, isMovie = false, season = 0)
        client.watchProviders(17, isMovie = true, season = null)
        assertEquals(
            listOf("/3/tv/17/watch/providers", "/3/tv/17/season/0/watch/providers", "/3/movie/17/watch/providers"),
            paths,
        )
        assertEquals(setOf("JP", "US"), series.keys)
        assertEquals("https://www.themoviedb.org/tv/17/watch?locale=JP", series.getValue("JP").url)
        assertEquals(listOf("Netflix", "Apple TV"), series.getValue("JP").providers.map { it.name })
        assertEquals("/n.png", series.getValue("JP").providers.first().logoPath)
        assertTrue(series.getValue("US").providers.single().name == "Crunchyroll")
    }
}
