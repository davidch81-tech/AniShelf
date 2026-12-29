package dev.davidhua.anishelf.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import coil.ImageLoader
import coil.decode.DataSource
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.SuccessResult
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.LauncherShortcut
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.navigateToShortcut
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetRegressionTest {
    private val app get() = RuntimeEnvironment.getApplication() as AniShelfApp

    @Test fun lastWidgetStepOffersCompletionWithoutChangingStatusUntilConfirmed() = runBlocking {
        val container = app.container
        val dao = container.db.entryDao()
        val id = dao.insert(EntryEntity(dedupeKey = "final", title = "Final", animeType = "season",
            seasonNumber = 1, totalEpisodes = 2, watchStatus = WatchStatus.WATCHING.raw))
        val first = requireNotNull(container.widgetStep(id, 1, 1, false))
        assertEquals(WatchProvider::class.java.name, shadowOf(app.widgetAction(7, first, false)).savedIntent.component?.className)
        assertEquals(WidgetMark.MARKED, container.markFromWidget(id, 1, 1))
        val last = requireNotNull(container.widgetStep(id, 1, 2, false))
        val intent = shadowOf(app.widgetAction(7, last, false)).savedIntent
        assertEquals(WidgetGapActivity::class.java.name, intent.component?.className)
        assertFalse(intent.getBooleanExtra("gap", true))
        assertEquals(WidgetMark.STALE, container.markFromWidget(id, 1, 2))
        assertEquals(WidgetMark.CONFIRM_COMPLETION, container.markFromWidget(id, 1, 2, fromActivity = true))
        assertEquals(WidgetMark.STALE, container.markFromWidget(id, 1, 2, fromActivity = true))
        assertEquals(WatchStatus.WATCHING.raw, dao.getById(id)?.watchStatus)
        assertTrue(container.repository.canConfirmWatchCompletion(id))

        // A later edit invalidates an open dialog. Filling that gap must also offer completion.
        container.repository.markEpisodes(id, 1, setOf(1), false)
        assertFalse(container.repository.confirmWatchCompletion(id))
        assertEquals(WidgetMark.STALE, container.markFromWidget(id, 1, 1, fromActivity = true))
        assertEquals(WidgetMark.CONFIRM_COMPLETION,
            container.markFromWidget(id, 1, 1, confirmedGap = true, fromActivity = true))
        assertTrue(container.repository.confirmWatchCompletion(id))
        assertEquals(WatchStatus.WATCHED.raw, dao.getById(id)?.watchStatus)
    }

    @Test fun restoreKeepsBothLegacySettingsWhenProvidersExchangeIds() {
        val prefs = app.getSharedPreferences("desktop_widgets", Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("1.small", 2).putLong("1.category", 12).putString("1.rotation", "THREE")
            .putInt("2.small", 1).putBoolean("2.images", false).putBoolean("2.cover", true)
            .apply()

        val shelf = app.options(1, Kind.Shelf)
        val watch = app.options(2, Kind.Watch)
        assertEquals(12L, shelf.categoryId)
        assertEquals(Rotation.THREE, shelf.rotation)
        assertEquals(false, watch.images)
        assertTrue(watch.cover)

        app.restoreWidgetOptions(Kind.Shelf, listOf(1), listOf(2))
        assertEquals(watch, app.options(2, Kind.Watch))
        app.restoreWidgetOptions(Kind.Watch, listOf(2), listOf(1))

        assertEquals(shelf, app.options(2, Kind.Shelf))
        assertEquals(watch, app.options(1, Kind.Watch))
        assertFalse(prefs.contains("1.small"))
        assertFalse(prefs.contains("2.small"))
    }

    @Test fun coverPaletteFetchesColdArtworkWithoutEnablingImages() = runBlocking {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        var onlineLoads = 0
        var cached = false
        val loader = ImageLoader.Builder(app).components {
            add { chain ->
                val online = chain.request.networkCachePolicy == CachePolicy.ENABLED
                if (online) {
                    onlineLoads++
                    cached = true
                }
                if (cached) {
                    SuccessResult(BitmapDrawable(app.resources, bitmap), chain.request,
                        if (online) DataSource.NETWORK else DataSource.DISK)
                } else {
                    ErrorResult(null, chain.request, IllegalStateException("Cold cache"))
                }
            }
        }.build()

        try {
            val media = WidgetMedia(app, loader)
            val card = Card(EntryEntity(dedupeKey = "cover", title = "Cover", posterPath = "/cover.jpg"), "")
            val bounds = Bounds(164, 164)
            val system = mediaRequest(card, Kind.Shelf, Options(images = false), bounds)
            assertNull(media.cached(system).second)
            media.downloadPending()
            assertEquals(0, onlineLoads)

            val cover = mediaRequest(card, Kind.Shelf, Options(images = false, cover = true), bounds)
            assertFalse(cover.pictures)
            assertNull(media.cached(cover).second)
            media.downloadPending()
            assertEquals(1, onlineLoads)
            assertSame(bitmap, media.cached(cover).second)
        } finally {
            loader.shutdown()
        }
    }

    @Test fun emptyWidgetTapReturnsAnOpenAppToTheExistingLibrary() {
        val nav = NavHostController(app)
        nav.navigatorProvider.addNavigator(ComposeNavigator())
        nav.graph = nav.createGraph(startDestination = "library") {
            composable("library") {}
            composable("settings") {}
        }
        val library = nav.currentBackStackEntry
        nav.navigate("settings")

        val intent = shadowOf(app.openEntry(null, widgetId = 7, row = 0)).savedIntent
        val shortcut = requireNotNull(LauncherShortcut.fromAction(intent.action))
        nav.navigateToShortcut(shortcut)

        assertEquals("library", nav.currentDestination?.route)
        assertSame(library, nav.currentBackStackEntry)
        assertNull(nav.previousBackStackEntry)
    }
}
