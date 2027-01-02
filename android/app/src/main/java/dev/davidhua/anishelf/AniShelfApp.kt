package dev.davidhua.anishelf

import dev.davidhua.anishelf.widget.refreshWidgets
import dev.davidhua.anishelf.widget.observeWidgets
import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import dev.davidhua.anishelf.data.AiClient
import dev.davidhua.anishelf.data.AppDatabase
import dev.davidhua.anishelf.data.LibraryRepository
import dev.davidhua.anishelf.data.Prefs
import dev.davidhua.anishelf.data.TmdbClient
import dev.davidhua.anishelf.data.TvmazeClient
import dev.davidhua.anishelf.reminder.ReminderNotifier
import dev.davidhua.anishelf.reminder.ReminderScheduler
import dev.davidhua.anishelf.ui.cleanNotebookCache
import kotlinx.coroutines.launch

/** 手动依赖容器：项目还小，先不引入 Hilt。 */
class AppContainer(context: Context) {
    internal val clock = kotlinx.coroutines.flow.MutableStateFlow(context.displayClock())
    val prefs = Prefs(context)
    val theme = ThemeController(prefs)
    val db: AppDatabase = AppDatabase.get(context)
    val tmdb = TmdbClient(
        apiKeyProvider = { prefs.tmdbKey },
        languageProvider = { prefs.resolvedLanguage() },
        proxyProvider = { prefs.useTmdbProxy },
        posterLanguageProvider = { prefs.posterLanguage },
        searchLanguageProvider = { prefs.searchLanguage },
    )
    val notebookImages = dev.davidhua.anishelf.data.NotebookImages(context)
    val repository = LibraryRepository(
        db, tmdb, TvmazeClient(), notebookImages,
        metadataTtlDaysProvider = { prefs.metadataRefreshDays },
        airingTimeLookup = { prefs.airingTimeLookup },
        replaceSearchAlarms = { removed, retained ->
            runCatching { ReminderScheduler.replaceEntries(context, removed, retained) }
                .onFailure { android.util.Log.w("AniShelf", "Could not update search reminders", it) }
        },
    )
    val ai = AiClient(prefs)
    val hideLandscapeStatusBar = kotlinx.coroutines.flow.MutableStateFlow(prefs.hideLandscapeStatusBar)

    // 需要「改完立刻生效」的设置，统一放在这里
    val defaultLibraryFilter = kotlinx.coroutines.flow.MutableStateFlow(prefs.defaultLibraryFilter)
    val episodeSpoilerProtection = kotlinx.coroutines.flow.MutableStateFlow(prefs.episodeSpoilerProtection)
    val hideDropped = kotlinx.coroutines.flow.MutableStateFlow(prefs.hideDropped)
    val coverFlowReflection = kotlinx.coroutines.flow.MutableStateFlow(prefs.showCoverFlowReflection)
    val reflectionFraction = kotlinx.coroutines.flow.MutableStateFlow(prefs.reflectionFraction)
    val focusOverviewLines = kotlinx.coroutines.flow.MutableStateFlow(prefs.focusOverviewLines)
    val focusShowRating = kotlinx.coroutines.flow.MutableStateFlow(prefs.focusShowRating)
    val showDetailLogo = kotlinx.coroutines.flow.MutableStateFlow(prefs.showDetailLogo)
    val reduceAnimations = kotlinx.coroutines.flow.MutableStateFlow(prefs.reduceAnimations)
}

class ThemeController(private val prefs: Prefs) {
    val mode = kotlinx.coroutines.flow.MutableStateFlow(prefs.themeMode)
    val accent = kotlinx.coroutines.flow.MutableStateFlow(prefs.accentIndex)

    fun setMode(value: String) {
        prefs.themeMode = value
        mode.value = value
    }

    fun setAccent(value: Int) {
        prefs.accentIndex = value
        accent.value = value
    }
}

class AniShelfApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        container.clock.value = displayClock()
        refreshWidgets()
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        observeWidgets()
        observeClock()
        val startedAt = System.currentTimeMillis()
        container.repository.scheduleImageCleanup()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            cleanNotebookCache(cacheDir, startedAt)
        }
        if (container.prefs.remindersEnabled) {
            ReminderNotifier.ensureChannel(this)
            ReminderScheduler.scheduleDailyFallback(this)
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching { ReminderScheduler.reschedule(applicationContext) }
            }
        }
    }

    /** TMDb 的 logo 有不少是 SVG，默认 ImageLoader 解不了。 */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(SvgDecoder.Factory()) }
        .diskCache {
            coil.disk.DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(container.prefs.imageCacheLimitMb.toLong() * 1024 * 1024)
                .build()
        }
        .crossfade(true)
        .build()
}
