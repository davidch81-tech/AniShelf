package dev.davidhua.anishelf

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StreamingLinksTest {
    private fun route(provider: String, title: String = "光 & 夏天?#", region: String = "JP") =
        Uri.parse(requireNotNull(streamingOpenUrl(provider, title, region)))

    private class RecordingContext(
        base: Context,
        val accept: (Intent) -> Boolean,
    ) : ContextWrapper(base) {
        val attempts = mutableListOf<Intent>()
        override fun startActivity(intent: Intent) {
            attempts.add(Intent(intent))
            if (!accept(intent)) throw ActivityNotFoundException()
        }
    }

    @Test fun recognizedProvidersUseOfficialSitesAndPreserveSearchText() {
        val providers = listOf("Disney Plus", "Netflix Standard with Ads", "Amazon Prime Video",
            "dAnime Amazon Channel", "Hulu", "FOD", "Crunchyroll", "Apple TV")
        for (name in providers) {
            val target = requireNotNull(streamingTarget(route(name)))
            assertTrue(target.webUrl.startsWith("https://"))
            assertFalse(target.webUrl.contains("themoviedb"))
            assertFalse(target.webUrl.contains("justwatch"))
        }
        for ((provider, key) in listOf("Netflix" to "q", "Hulu" to "q",
            "Amazon Video" to "phrase", "Crunchyroll" to "q")) {
            val target = requireNotNull(streamingTarget(route(provider)))
            assertEquals("光 & 夏天?#", Uri.parse(target.webUrl).getQueryParameter(key))
        }
        assertEquals("prime", streamingTarget(route("dAnime Amazon Channel"))?.service)
        assertEquals("prime", streamingTarget(route("Crunchyroll Amazon Channel"))?.service)
        assertEquals("jp.happyon.android", streamingTarget(route("Hulu"))?.packages?.single())
        assertEquals("com.hulu.plus", streamingTarget(route("Hulu", region = "US"))?.packages?.single())
        assertNull(streamingOpenUrl("Unmapped provider", "Title", "JP"))
        assertNull(streamingOpenUrl("Amazon DVD / Blu-ray", "Title", "US"))
        assertNull(streamingOpenUrl("Amazon MX Player", "Title", "US"))
    }

    @Test fun exactLinksUseTheCorrectPlatformAndFallBackToItsTitlePage() {
        val exact = "https://www.disneyplus.com/browse/entity-fixture"
        val uri = Uri.parse(streamingOpenUrl("Disney Plus", "Title", "JP", exact))
        val target = requireNotNull(streamingTarget(uri))
        assertTrue(target.exactTitle)
        assertFalse(target.requiresPastedTitle)
        assertEquals(exact, target.webUrl)
        val context = RecordingContext(RuntimeEnvironment.getApplication()) { it.getPackage() == null }
        assertTrue(openStreamingProvider(context, uri))
        assertEquals(exact, context.attempts.last().dataString)
        for (bad in listOf(
            "https://www.disneyplus.com.example.org/title/1",
            "https://evil.example/disneyplus.com",
            "https://account@www.disneyplus.com/title/1",
            "http://www.disneyplus.com/title/1",
        )) {
            val unsafe = Uri.parse(streamingOpenUrl("Disney Plus", "Title", "JP", bad))
            assertFalse(requireNotNull(streamingTarget(unsafe)).exactTitle)
        }
        val affiliate = "https://crunchyroll.pxf.io/xk92Nv?u=https%3A%2F%2Fwww.crunchyroll.com%2Fwatch%2FGE00324920ARSA"
        val crunchyroll = requireNotNull(streamingTarget(Uri.parse(
            streamingOpenUrl("Crunchyroll", "Title", "US", affiliate),
        )))
        assertTrue(crunchyroll.exactTitle)
        assertEquals("https://www.crunchyroll.com/watch/GE00324920ARSA", crunchyroll.webUrl)
        val amazon = requireNotNull(streamingTarget(Uri.parse(
            streamingOpenUrl("Amazon Prime Video", "Title", "NL", "https://watch.amazon.nl/detail?gti=fixture"),
        )))
        assertEquals("watch.amazon.nl", Uri.parse(amazon.webUrl).host)
        val appPrime = requireNotNull(streamingTarget(Uri.parse(
            streamingOpenUrl("Amazon Prime Video", "Title", "NL", "https://app.primevideo.com/detail?gti=fixture"),
        )))
        assertTrue(appPrime.exactTitle)
        assertEquals("app.primevideo.com", Uri.parse(appPrime.webUrl).host)
        val hijacked = requireNotNull(streamingTarget(Uri.parse(
            streamingOpenUrl(
                "Crunchyroll", "Title", "US",
                "https://crunchyroll.pxf.io/xk92Nv?u=https%3A%2F%2Fevil.example%2Fwatch%2F1",
            ),
        )))
        assertFalse(hijacked.exactTitle)
        assertEquals(
            "https://www.netflix.com/title/123",
            directProviderLink(mapOf("netflix" to "https://www.netflix.com/title/123"), "Netflix Standard with Ads"),
        )
        assertEquals(
            "https://tv.apple.com/us/show/fixture",
            directProviderLink(
                mapOf(
                    "apple tv store" to "https://tv.apple.com/us/show/store",
                    "apple tv" to "https://tv.apple.com/us/show/fixture",
                ),
                "Apple TV Plus",
            ),
        )
        val channel = "https://watch.amazon.com/detail?gti=channel"
        val amazonVideo = "https://watch.amazon.com/detail?gti=amazon"
        val mixedPrime = linkedMapOf(
            "crunchyroll amazon channel" to channel,
            "amazon video" to amazonVideo,
        )
        assertEquals(amazonVideo, directProviderLink(mixedPrime, "Amazon Prime Video"))
        assertEquals(amazonVideo, directProviderLink(mixedPrime, "Prime Video"))
        assertNull(directProviderLink(mapOf("crunchyroll amazon channel" to channel), "Amazon Prime Video"))
        assertNull(directProviderLink(mixedPrime, "HBO Max Amazon Channel"))
        assertEquals(
            channel,
            directProviderLink(
                linkedMapOf(
                    "apple tv amazon channel" to channel,
                    "amazon video" to amazonVideo,
                ),
                "Apple TV Plus Amazon Channel",
            ),
        )
        assertNull(
            directProviderLink(
                mapOf("apple tv" to "https://tv.apple.com/us/show/fixture"),
                "Apple TV Store",
            ),
        )
        assertNull(
            directProviderLink(
                mapOf("apple tv store" to "https://tv.apple.com/us/show/store"),
                "Apple TV",
            ),
        )
    }

    @Test fun installedAppReceivesTheOfficialLinkWithoutOpeningABrowser() {
        val context = RecordingContext(RuntimeEnvironment.getApplication()) {
            it.getPackage() == "com.disney.disneyplus"
        }
        assertTrue(openStreamingProvider(context, route("Disney Plus")))
        assertEquals(1, context.attempts.size)
        assertEquals(Intent.ACTION_VIEW, context.attempts.single().action)
        assertEquals("www.disneyplus.com", context.attempts.single().data?.host)
        val clipboard = context.getSystemService(ClipboardManager::class.java)!!
        assertEquals("光 & 夏天?#", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test fun missingAppFallsBackToTheOfficialWebsiteAndMissingBrowserIsReported() {
        val context = RecordingContext(RuntimeEnvironment.getApplication()) { it.getPackage() == null }
        assertTrue(openStreamingProvider(context, route("Disney Plus")))
        assertEquals("com.disney.disneyplus", context.attempts.first().getPackage())
        assertNull(context.attempts.last().getPackage())
        assertEquals("https://www.disneyplus.com/", context.attempts.last().dataString)

        val unavailable = RecordingContext(RuntimeEnvironment.getApplication()) { false }
        assertFalse(openStreamingProvider(unavailable, route("Netflix")))
        assertNull(streamingTarget(Uri.parse("https://example.com/?service=disney")))
        assertNull(streamingTarget(Uri.parse("anishelf-provider://open?service=unknown")))
    }
}
