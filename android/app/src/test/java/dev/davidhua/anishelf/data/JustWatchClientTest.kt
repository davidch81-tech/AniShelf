package dev.davidhua.anishelf.data

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JustWatchClientTest {
    private fun response(id: Int = 278196, type: String = "SHOW"): JsonObject =
        Json.parseToJsonElement("""
            {"data":{"popularTitles":{"edges":[{"node":{
                "objectType":"$type","content":{"externalIds":{"tmdbId":"$id"}},
                "offers":[
                    {"standardWebURL":"https://www.disneyplus.com/browse/entity-fixture",
                     "package":{"clearName":"Disney Plus"}},
                    {"standardWebURL":"https://www.disneyplus.com/browse/entity-fixture",
                     "package":{"clearName":"Disney Plus"}},
                    {"standardWebURL":"https://www.netflix.com/title/123","package":{"clearName":"Netflix"}},
                    {"standardWebURL":"https://crunchyroll.pxf.io/xk92Nv?u=https%3A%2F%2Fwww.crunchyroll.com%2Fwatch%2FGE00324920ARSA",
                     "package":{"clearName":"Crunchyroll"}},
                    {"standardWebURL":"javascript:alert(1)","package":{"clearName":"Invalid"}},
                    {"standardWebURL":"https://user:password@example.com/","package":{"clearName":"Invalid user"}}
                ]
            }}]}}}
        """.trimIndent()).jsonObject

    @Test fun requiresAnUnambiguousTmdbIdInTheCorrectNamespace() {
        val client = JustWatchClient()
        assertEquals(
            mapOf("disney plus" to "https://www.disneyplus.com/browse/entity-fixture",
                "netflix" to "https://www.netflix.com/title/123",
                "crunchyroll" to "https://www.crunchyroll.com/watch/GE00324920ARSA"),
            client.parseLinks(response(), 278196, movie = false),
        )
        assertTrue(client.parseLinks(response(id = 8), 278196, false).isEmpty())
        assertTrue(client.parseLinks(response(type = "MOVIE"), 278196, false).isEmpty())
        val node = response()["data"]!!.jsonObject["popularTitles"]!!.jsonObject["edges"]!!.jsonArray.single()
        val ambiguous = buildJsonObject {
            putJsonObject("data") { putJsonObject("popularTitles") {
                put("edges", JsonArray(listOf(node, node)))
            } }
        }
        assertTrue(client.parseLinks(ambiguous, 278196, false).isEmpty())
    }

    @Test fun cachesTitleAndCountryAndSendsTheOriginalSearchText() = runBlocking {
        val requests = mutableListOf<JsonObject>()
        var titleLoads = 0
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val buffer = okio.Buffer()
            chain.request().body!!.writeTo(buffer)
            requests.add(Json.parseToJsonElement(buffer.readUtf8()).jsonObject)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(response().toString().toResponseBody()).build()
        }.build()
        val client = JustWatchClient(http)
        suspend fun links(country: String) = client.links(278196, false, country) {
            titleLoads++
            listOf("ヒカルが死んだ夏", "The Summer")
        }
        assertFalse(links("JP").isEmpty())
        assertEquals(links("JP"), links("JP"))
        assertEquals(1, titleLoads)
        assertEquals(1, requests.size)
        val variables = requests.single()["variables"]!!.jsonObject
        assertEquals("JP", variables["country"]!!.jsonPrimitive.content)
        assertEquals("ヒカルが死んだ夏", variables["filter"]!!.jsonObject["searchQuery"]!!.jsonPrimitive.content)
        links("US")
        assertEquals(2, requests.size)
        assertEquals(2, titleLoads)
    }
}
