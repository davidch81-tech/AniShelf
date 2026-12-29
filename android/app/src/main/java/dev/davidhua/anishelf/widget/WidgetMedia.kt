package dev.davidhua.anishelf.widget

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.job.JobWorkItem
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import coil.ImageLoader
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.ui.backdropUrl
import dev.davidhua.anishelf.ui.posterUrl
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject

internal fun Card.artworkUrls(posterFirst: Boolean): List<String> {
    val poster = posterUrl(entry.posterPath)
    val backdrop = backdropUrl(entry.backdropPath)
    val still = backdropUrl(stillPath)
    return if (posterFirst) listOfNotNull(poster, backdrop, still).distinct()
        else listOfNotNull(still, backdrop, poster).distinct()
}

internal data class MediaRequest(
    val card: Card, val posterFirst: Boolean, val synopsis: Boolean, val pictures: Boolean,
    val posterOnly: Boolean = false, val coverColor: Boolean = false
) {
    val needsArtwork get() = pictures || coverColor

    fun urls(enriched: Card): List<String> = if (posterOnly) listOfNotNull(posterUrl(enriched.entry.posterPath))
        else enriched.artworkUrls(posterFirst || !pictures)
}

internal fun mediaRequest(card: Card, kind: Kind, options: Options, bounds: Bounds): MediaRequest {
    if (options.usesPosters(kind)) {
        // Poster metadata lives on the work. Do not query a specific episode or fall back to a still.
        return MediaRequest(card.copy(episode = null, stillPath = null), posterFirst = true,
            synopsis = false, pictures = options.showImages(kind, bounds), posterOnly = true, coverColor = options.cover)
    }
    val poster = kind == Kind.Shelf && (bounds.horizontal || bounds.compact ||
        bounds.height >= bounds.width * 1.2f)
    val synopsis = kind == Kind.Shelf && !bounds.compact
    return MediaRequest(card, poster, synopsis, options.showImages(kind, bounds), coverColor = options.cover)
}

internal class WidgetMedia(private val app: AniShelfApp, private val loader: ImageLoader = app.imageLoader) {
    private val metadata = app.getSharedPreferences("widget_media", Context.MODE_PRIVATE)
    private val language = app.container.prefs.resolvedLanguage()
    private val canFetch = app.container.prefs.tmdbKey.isNotBlank()
    private val requests = mutableSetOf<MediaRequest>()
    private val missingTimes = mutableMapOf<Long, Int>()
    private val loaded = mutableMapOf<String, Bitmap?>()

    private fun key(card: Card): String {
        val type = if (card.entry.mediaType == "movie") "movie" else "tv"
        val suffix = if (card.episode != null) "/${card.season}/${card.episode}" else ""
        return "$language/$type/${card.entry.tmdbId}$suffix"
    }

    private fun details(card: Card): JSONObject? {
        if (card.entry.tmdbId == null) return null
        val raw = metadata.getString(key(card), null) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()
    }

    private fun enriched(card: Card, info: JSONObject?): Card {
        if (info == null) return card
        fun field(name: String) = info.optString(name).takeIf { it.isNotBlank() }
        val entry = card.entry
        if (card.episode != null) {
            return card.copy(
                episodeName = card.episodeName ?: episodeName(field("name"), card.episode),
                stillPath = card.stillPath ?: field("still_path")
            )
        }
        return card.copy(entry = entry.copy(
            posterPath = entry.posterPath?.takeIf(String::isNotBlank) ?: field("poster_path"),
            backdropPath = entry.backdropPath?.takeIf(String::isNotBlank) ?: field("backdrop_path"),
            overview = entry.overview?.takeIf(String::isNotBlank) ?: field("overview")
        ))
    }

    private fun needsDetails(request: MediaRequest, info: JSONObject?): Boolean {
        val card = request.card
        if (!canFetch || card.entry.tmdbId == null) return false
        if (info != null && System.currentTimeMillis() - info.optLong("fetched") < 86_400_000L) return false
        if (card.episode != null) return card.episodeName == null || (request.pictures && card.stillPath == null) ||
            (request.coverColor && request.urls(card).isEmpty())
        val missingImage = if (request.posterFirst || !request.pictures) card.entry.posterPath.isNullOrBlank() else card.entry.backdropPath.isNullOrBlank()
        return request.needsArtwork && missingImage || request.synopsis && card.entry.overview.isNullOrBlank()
    }

    private suspend fun image(url: String, online: Boolean): Bitmap? {
        val request = ImageRequest.Builder(app).data(url).size(600, 450).allowHardware(false)
            .networkCachePolicy(if (online) CachePolicy.ENABLED else CachePolicy.DISABLED).build()
        return loader.execute(request).drawable?.toBitmap()
    }

    // Broadcast receivers render cached content immediately. Missing media is fetched by JobScheduler.
    suspend fun cached(request: MediaRequest): Pair<Card, Bitmap?> {
        val source = request.card
        if (source.missingAirTime) source.entry.tmdbId?.let { missingTimes[source.entry.id] = it }
        val info = details(source)
        if (needsDetails(request, info)) requests.add(request)
        val card = enriched(request.card, info)
        if (request.needsArtwork) {
            val urls = request.urls(card)
            for (url in urls) {
                if (url !in loaded) loaded[url] = image(url, false)
                loaded[url]?.let { return card to it }
                // Keep the preferred URL queued even when a later fallback is already cached.
                requests.add(request)
            }
        }
        return card to null
    }

    private fun lookupKey(id: Long, tmdbId: Int) = "airTime/$id/$tmdbId"

    private fun dueTimes(now: Long): Map<Long, Int> {
        val prefs = app.container.prefs
        if (!prefs.airingTimeLookup || prefs.tmdbKey.isBlank()) return emptyMap()
        return missingTimes.filter { (id, tmdbId) ->
            val previous = metadata.getLong(lookupKey(id, tmdbId), 0L)
            previous == 0L || now < previous || now - previous >= 6L * 60 * 60 * 1000
        }
    }

    // Only the connected job claims attempts. Rendering or previewing never starts the cooldown.
    suspend fun refreshAirTimes(
        now: Long = System.currentTimeMillis(),
        fetch: suspend (Set<Long>) -> Unit = { app.container.repository.ensureAirTimes(entryIds = it) }
    ) {
        val ids = synchronized(WidgetMedia::class.java) {
            val due = dueTimes(now)
            if (due.isEmpty()) return
            val edit = metadata.edit()
            due.forEach { (id, tmdbId) -> edit.putLong(lookupKey(id, tmdbId), now) }
            edit.apply()
            due.keys
        }
        try {
            fetch(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AniShelfWidget", "Cannot refresh upcoming times", e)
        }
    }

    fun schedule() {
        if (requests.isEmpty() && dueTimes(System.currentTimeMillis()).isEmpty()) return
        val scheduler = app.getSystemService(JobScheduler::class.java)
        val job = JobInfo.Builder(45217, ComponentName(app, WidgetDownloadService::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build()
        scheduler.enqueue(job, JobWorkItem(Intent()))
    }

    suspend fun downloadPending() {
        val pending = requests.toList()
        requests.clear()
        val slots = Semaphore(3)
        coroutineScope {
            pending.map { request ->
                async {
                    slots.withPermit {
                        try {
                            download(request)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.w("AniShelfWidget", "Cannot load media for ${request.card.entry.id}", e)
                        }
                    }
                }
            }.awaitAll()
        }
        loaded.clear()
    }

    private suspend fun download(request: MediaRequest) {
        val card = request.card
        val entry = card.entry
        var info = details(card)
        if (needsDetails(request, info)) {
            try {
                val values = app.container.tmdb.widgetMetadata(
                    requireNotNull(entry.tmdbId), entry.mediaType == "movie", language,
                    card.season.takeIf { card.episode != null }, card.episode
                )
                info = JSONObject(values).put("fetched", System.currentTimeMillis())
                metadata.edit().putString(key(card), info.toString()).apply()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A failed metadata lookup must not prevent a known poster from loading.
            }
        }
        if (request.needsArtwork) {
            for (url in request.urls(enriched(card, info))) {
                if (image(url, true) != null) break
            }
        }
    }
}

class WidgetDownloadService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as AniShelfApp
        running = scope.launch {
            try {
                while (isActive) {
                    val batch = generateSequence { params.dequeueWork() }.take(64).toList()
                    // dequeueWork() completes an empty job when no items are outstanding.
                    if (batch.isEmpty()) return@launch
                    withContext(Dispatchers.IO) { app.downloadWidgetMedia() }
                    batch.forEach(params::completeWork)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("AniShelfWidget", "Media job failed", e)
                jobFinished(params, true)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
