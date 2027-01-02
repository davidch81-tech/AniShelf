package dev.davidhua.anishelf.widget

import android.app.job.JobScheduler
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import dev.davidhua.anishelf.R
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
import dev.davidhua.anishelf.data.AiringCodec
import dev.davidhua.anishelf.data.AiringEpisode
import dev.davidhua.anishelf.data.EntryEntity
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.navigateToShortcut
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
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

    @Test fun favoriteFeatureKeepsStatusAboveMultilineSynopsisAcrossSizes() = runBlocking {
        val db = app.container.db
        val entry = EntryEntity(dedupeKey = "feature", title = "第一季", parentTitle = "Long title ".repeat(8),
            seasonNumber = 1, animeType = "season", year = 2025, favorite = true, overview = "First line\n\n" + "Long text ".repeat(20))
        val id = db.entryDao().insert(entry)
        try {
            val renderer = WidgetRenderer(app)
            val options = Options(shelfScope = ShelfScope.FAVORITES, images = false)
            for (bounds in listOf(Bounds(240, 220), Bounds(354, 290), Bounds(320, 320, 1.5f), Bounds(380, 430, 2f))) {
                val remote = renderer.render(42, Kind.Shelf, options, bounds)
                val root = remote.apply(app, FrameLayout(app))
                fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * app.resources.displayMetrics.density).toInt(),
                    View.MeasureSpec.EXACTLY)
                root.measure(exact(bounds.width), exact(bounds.height))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                val title = root.findViewById<TextView>(R.id.widget_title)
                val status = root.findViewById<TextView>(R.id.widget_sub)
                val footer = root.findViewById<TextView>(R.id.widget_footer_text)
                assertTrue(title.text.startsWith("Long title"))
                assertTrue(status.text.endsWith(" · 2025"))
                assertEquals(View.VISIBLE, footer.visibility)
                assertTrue(footer.text.startsWith("First line Long text"))
                assertSame(status.parent, footer.parent)
                assertTrue(title.bottom <= status.top && status.bottom <= footer.top)
                assertTrue(footer.height > 0 && status.height > 0)
            }
        } finally {
            app.container.repository.deleteEntry(id)
        }
    }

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

    @Test fun dateOnlyUpcomingSchedulesConnectedLookupWithoutArtworkAndBacksOffOnFailure() = runBlocking {
        val prefs = app.container.prefs
        prefs.tmdbKey = "test"
        prefs.remindersEnabled = false
        prefs.airingTimeLookup = false
        val now = Instant.parse("2026-12-29T00:00:00Z").toEpochMilli()
        val entry = EntryEntity(id = 7, dedupeKey = "date", title = "Date", tmdbId = 77,
            nextAirDate = "2026-12-29", nextAirSeason = 1, nextAirEpisode = 2, nextAirTitle = "Pilot")
        val known = entry.copy(id = 8, tmdbId = 88,
            upcomingAirJson = AiringCodec.encode(listOf(AiringEpisode(now + 60000, 1, 2, null, "2026-12-29"))))
        val cards = upcoming(listOf(entry, known, entry.copy(id = 9, tmdbId = null),
            entry.copy(id = 10, nextAirDate = "2027-03-01")), now, ZoneOffset.UTC, DateTimeFormatter.ISO_LOCAL_TIME)
        suspend fun pending(posters: Boolean): WidgetMedia {
            val media = WidgetMedia(app)
            cards.forEach {
                media.cached(mediaRequest(it, Kind.Next, Options(images = false, posters = posters), Bounds(356, 172)))
            }
            return media
        }
        val scheduler = app.getSystemService(JobScheduler::class.java)
        val render = pending(false)
        render.schedule()
        assertNull(scheduler.getPendingJob(45217))
        prefs.airingTimeLookup = true
        render.schedule()
        assertEquals(WidgetDownloadService::class.java.name, scheduler.getPendingJob(45217)?.service?.className)

        val calls = mutableListOf<Set<Long>>()
        pending(true).refreshAirTimes(now) { calls.add(it); throw java.io.IOException("offline") }
        val sixHours = 6L * 60 * 60 * 1000
        pending(false).refreshAirTimes(now + sixHours - 1) { calls.add(it) }
        assertEquals(listOf(setOf(7L)), calls)
        prefs.airingTimeLookup = false
        pending(false).refreshAirTimes(now + sixHours) { calls.add(it) }
        assertEquals(1, calls.size)
        prefs.airingTimeLookup = true
        pending(false).refreshAirTimes(now + sixHours) { calls.add(it) }
        assertEquals(listOf(setOf(7L), setOf(7L)), calls)
    }

    @Test fun libraryVisibilityChangesRedrawBothLibraryWidgetsWithoutRoomWrites() = runBlocking {
        val hidden = MutableStateFlow(false)
        val work = EntryEntity(id = 1, dedupeKey = "dropped", title = "Dropped", watchStatus = WatchStatus.DROPPED.raw)
        val sizes = mutableListOf<List<Int>>()
        val observer = observeLibraryVisibility(hidden) {
            sizes.add(Kind.entries.filter { it.rotatesLibrary }.map { kind ->
                Options().libraryCards(listOf(work), null, hidden.value, 3, java.time.ZonedDateTime.now(), kind).size
            })
        }
        try {
            hidden.value = true
            yield()
            hidden.value = true
            yield()
            hidden.value = false
            yield()
            assertEquals(listOf(listOf(0, 0), listOf(1, 1)), sizes)
        } finally {
            observer.cancelAndJoin()
        }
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

    @Test fun cachedBackdropDoesNotBlockPreferredPosterOrEpisodeStill() = runBlocking {
        val fallback = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val preferred = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val downloads = mutableListOf<String>()
        val loader = ImageLoader.Builder(app).components {
            add { chain ->
                val file = chain.request.data.toString().substringAfterLast('/')
                val online = chain.request.networkCachePolicy == CachePolicy.ENABLED
                if (online) downloads.add(file)
                val bitmap = when {
                    file == "background.jpg" -> fallback
                    file in downloads -> preferred
                    else -> null
                }
                if (bitmap == null) ErrorResult(null, chain.request, IllegalStateException("Cache miss"))
                else SuccessResult(BitmapDrawable(app.resources, bitmap), chain.request,
                    if (online) DataSource.NETWORK else DataSource.DISK)
            }
        }.build()
        try {
            val card = Card(EntryEntity(dedupeKey = "preferred", title = "Preferred",
                posterPath = "/poster.jpg", backdropPath = "/background.jpg"), "")
            val bounds = Bounds(164, 164)
            val options = Options(images = true)
            val requests = listOf(
                mediaRequest(card, Kind.Shelf, options, bounds),
                mediaRequest(card.copy(episode = 1, stillPath = "/still.jpg"), Kind.Next, options, bounds)
            )
            for (request in requests) {
                val media = WidgetMedia(app, loader)
                assertSame(fallback, media.cached(request).second)
                media.downloadPending()
                assertSame(preferred, media.cached(request).second)
                media.downloadPending()
            }
            assertEquals(listOf("poster.jpg", "still.jpg"), downloads)
        } finally {
            loader.shutdown()
        }
    }

    @Test fun watchingSeasonIntentDoesNotReplaceTheWorkDetailIntent() {
        val entry = EntryEntity(id = 42, dedupeKey = "show", title = "Show")
        val card = Card(entry, "", season = 3)
        val season = shadowOf(app.openEntry(card, 7, 0, card.watchSeasonTarget)).savedIntent
        val detail = shadowOf(app.openEntry(card, 7, 0)).savedIntent
        assertEquals(42L, season.getLongExtra("widgetEntry", 0L))
        assertEquals(3, season.getIntExtra(EXTRA_WATCH_SEASON, -1))
        assertFalse(detail.hasExtra(EXTRA_WATCH_SEASON))
        assertNotEquals(season.data, detail.data)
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

    @Test
    @Config(sdk = [35], qualifiers = "xxhdpi")
    fun savingSoftTimeAndRefreshingRowsPreservesHostInsets() = runBlocking {
        val db = app.container.db
        val tomorrow = java.time.LocalDate.now().plusDays(1).toString()
        val ids = (1..4).map { n ->
            db.entryDao().insert(EntryEntity(dedupeKey = "air$n", title = "一部标题很长的作品".repeat(3),
                watchStatus = "watching", totalEpisodes = 12, nextAirDate = tomorrow, nextAirSeason = 1,
                nextAirEpisode = n, nextAirTitle = "播出标题".repeat(4)))
        }
        try {
            // The provider can run under a different density from the launcher.
            RuntimeEnvironment.setQualifiers("+mdpi")
            val renderer = WidgetRenderer(app)
            RuntimeEnvironment.setQualifiers("+xxhdpi")
            val density = app.resources.displayMetrics.density
            assertEquals(3f, density, 0.01f)
            fun dp(value: Int) = (value * density).toInt()
            fun measure(view: View, bounds: Bounds) {
                view.measure(View.MeasureSpec.makeMeasureSpec(dp(bounds.width), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(dp(bounds.height), View.MeasureSpec.EXACTLY))
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            }
            fun rect(root: View, id: Int): android.graphics.Rect {
                val child = root.findViewById<View>(id)
                return android.graphics.Rect(0, 0, child.width, child.height).also {
                    (root as android.view.ViewGroup).offsetDescendantRectToMyCoords(child, it)
                }
            }
            for (bounds in listOf(Bounds(158, 164), Bounds(180, 178), Bounds(170, 146, 1.6f))) {
                val options = Options(compactStyle = 0, images = false)
                val root = renderer.render(43, Kind.Next, options, bounds, preview = true).apply(app, FrameLayout(app))
                var previous: List<android.graphics.Rect>? = null
                repeat(3) {
                    if (it > 0) renderer.render(43, Kind.Next, options, bounds).reapply(app, root)
                    measure(root, bounds)
                    val clock = rect(root, R.id.widget_time)
                    val date = rect(root, R.id.widget_soft_date)
                    val title = rect(root, R.id.widget_title)
                    val sub = rect(root, R.id.widget_sub)
                    val positions = listOf(clock, date, title, sub)
                    assertTrue(positions.toString(), positions.all { box -> box.width() > 0 && box.height() > 0 &&
                        box.left >= dp(8) && box.right <= root.width - dp(8) && box.bottom <= root.height - dp(8) })
                    assertTrue(positions.toString(), clock.bottom <= date.top && date.bottom <= title.top && title.bottom <= sub.top)
                    assertTrue(title.right <= root.width - dp(48))
                    previous?.let { saved -> assertEquals(saved, positions) }
                    previous = positions
                }
            }
            for (kind in listOf(Kind.Next, Kind.Watch)) {
                val bounds = Bounds(300, 262)
                val remote = renderer.render(44, kind, Options(images = false), bounds)
                val root = remote.apply(app, FrameLayout(app)) as android.view.ViewGroup
                remote.reapply(app, root)
                measure(root, bounds)
                assertTrue(root.childCount >= 3)
                for (i in 1 until root.childCount) {
                    val row = root.getChildAt(i)
                    val body = rect(row, R.id.widget_body)
                    val title = rect(row, R.id.widget_title)
                    val detail = rect(row, R.id.widget_sub)
                    assertTrue(body.toString(), body.left >= dp(12) && body.right <= row.width - dp(12))
                    assertTrue(title.top > 0 && title.bottom <= detail.top && detail.bottom < row.height)
                }
            }
        } finally {
            ids.forEach { app.container.repository.deleteEntry(it) }
        }
    }
}
