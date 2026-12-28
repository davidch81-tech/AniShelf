package dev.davidhua.anishelf.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class TmdbSocialLinksTest {
    @Test fun mapsSupportedSocialAccountsToHttpsProfiles() {
        val ids = Json.parseToJsonElement(
            """
            {
              "facebook_id": "123456",
              "twitter_id": " @Example_Anime ",
              "instagram_id": "example.anime",
              "imdb_id": "tt123456",
              "tvdb_id": 42
            }
            """.trimIndent(),
        ).jsonObject
        assertEquals(
            listOf(
                TmdbSocialLink("Facebook", "https://www.facebook.com/123456"),
                TmdbSocialLink("X", "https://x.com/Example_Anime"),
                TmdbSocialLink("Instagram", "https://www.instagram.com/example.anime"),
            ),
            tmdbSocialLinks(ids),
        )
    }

    @Test fun ignoresMissingMalformedAndNonSocialIds() {
        val ids = Json.parseToJsonElement(
            """
            {
              "facebook_id": null,
              "twitter_id": "https://example.net/fake",
              "instagram_id": "   ",
              "imdb_id": "tt123456",
              "tvdb_id": 42
            }
            """.trimIndent(),
        ).jsonObject
        assertEquals(emptyList<TmdbSocialLink>(), tmdbSocialLinks(ids))
    }
}
