package dev.davidhua.anishelf.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.util.Log
import androidx.room.InvalidationTracker
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.MainActivity
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ShelfProvider : WidgetProvider()
class WatchProvider : WidgetProvider()
class NextProvider : WidgetProvider()
class StackProvider : WidgetProvider()
class NotesProvider : WidgetProvider()

private val providers = mapOf(
    ShelfProvider::class.java to Kind.Shelf,
    WatchProvider::class.java to Kind.Watch,
    NextProvider::class.java to Kind.Next,
    StackProvider::class.java to Kind.Stack,
    NotesProvider::class.java to Kind.Notes
)
private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val updates = Mutex()
private const val STEP = "dev.davidhua.anishelf.widget.STEP"
private const val PAGE = "dev.davidhua.anishelf.widget.PAGE"
private const val SWAP = "dev.davidhua.anishelf.widget.SWAP"

internal fun Context.widgetKind(id: Int): Kind? {
    val component = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
    return providers.entries.firstOrNull { ComponentName(this, it.key) == component }?.value
}

internal fun Context.widgetBounds(id: Int, kind: Kind): Bounds {
    val bundle = AppWidgetManager.getInstance(this).getAppWidgetOptions(id)
    val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val w = bundle.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val h = bundle.getInt(if (wide) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    if (Build.VERSION.SDK_INT >= 31) {
        @Suppress("DEPRECATION")
        val sizes = bundle.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        val actual = sizes?.filter { it.width > 0 && it.height > 0 }?.minByOrNull {
            kotlin.math.abs(it.width - w) + kotlin.math.abs(it.height - h)
        }
        if (actual != null) return Bounds(actual.width.toInt(), actual.height.toInt(), resources.configuration.fontScale)
    }
    val fallbackHeight = when (kind) {
        Kind.Stack -> 340
        Kind.Notes -> 72
        else -> 160
    }
    return Bounds(w.takeIf { it > 0 } ?: 320, h.takeIf { it > 0 } ?: fallbackHeight, resources.configuration.fontScale)
}

private fun Context.widgetPrefs() = getSharedPreferences("desktop_widgets", Context.MODE_PRIVATE)

// Earlier versions wrote a placeholder shelf interval for stacks but always refreshed them daily.
private fun rotationKey(id: Int, kind: Kind) = if (kind == Kind.Stack) "$id.stackRotation" else "$id.rotation"

internal fun Context.options(id: Int, kind: Kind) = widgetPrefs().run {
    Options(
        getInt("$id.small", kind.defaultCompactStyle), getInt("$id.large", 0),
        getBoolean("$id.cover", false), getInt("$id.offset", 0),
        if (contains("$id.images")) getBoolean("$id.images", false) else null,
        ShelfScope.entries.firstOrNull { it.name == getString("$id.scope", null) } ?: ShelfScope.ALL,
        Rotation.entries.firstOrNull { it.name == getString(rotationKey(id, kind), null) }
            ?: if (contains("$id.small")) Rotation.DAILY else Rotation.SIX,
        categoryId = getLong("$id.category", 0L).takeIf { it > 0L },
        posters = getBoolean("$id.posters", false),
        posterShape = PosterShape.fromSaved(getString("$id.posterShape", null)),
        airingCursor = getString("$id.airingCursor", null)
    )
}

private fun Context.saveOptions(id: Int, kind: Kind, value: Options) {
    widgetPrefs().edit().putInt("$id.small", value.compactStyle).putInt("$id.large", value.wideStyle)
        .putBoolean("$id.cover", value.cover).putInt("$id.offset", value.offset)
        .putLong("$id.category", value.categoryId ?: 0L).putBoolean("$id.posters", value.posters)
        .putString("$id.posterShape", value.posterShape.name).putString("$id.airingCursor", value.airingCursor)
        .putString("$id.scope", value.shelfScope.name).putString(rotationKey(id, kind), value.rotation.name)
        .also { editor ->
            if (value.images == null) editor.remove("$id.images") else editor.putBoolean("$id.images", value.images)
        }.apply()
}

private fun Context.clearOptions(id: Int) {
    widgetPrefs().edit().remove("$id.small").remove("$id.large")
        .remove("$id.cover").remove("$id.offset").remove("$id.images")
        .remove("$id.scope").remove("$id.rotation").remove("$id.stackRotation")
        .remove("$id.category").remove("$id.posters").remove("$id.posterShape").remove("$id.airingCursor").apply()
}

internal suspend fun AniShelfApp.configure(id: Int, kind: Kind, draft: Options) = updates.withLock {
    check(widgetKind(id) == kind)
    val current = options(id, kind)
    val selected = draft.copy(offset = current.offset, airingCursor = current.airingCursor)
    val renderer = WidgetRenderer(this)
    val views = renderer.render(id, kind, selected, widgetBounds(id, kind))
    AppWidgetManager.getInstance(this).updateAppWidget(id, views)
    saveOptions(id, kind, selected)
    renderer.media.schedule()
}

internal suspend fun AniShelfApp.downloadWidgetMedia() {
    val manager = AppWidgetManager.getInstance(this)
    val data = WidgetData(container)
    val media = WidgetMedia(this)
    for ((type, kind) in providers) {
        if (kind == Kind.Notes) continue
        for (id in manager.getAppWidgetIds(ComponentName(this, type))) {
            val bounds = widgetBounds(id, kind)
            val selected = options(id, kind).normalized(kind)
            for (card in data.cards(kind, selected, bounds)) {
                media.cached(mediaRequest(card, kind, selected, bounds), selected.cover)
            }
        }
    }
    media.downloadPending()
    // Re-read IDs, preferences and library after I/O. A user may have resized or changed a card.
    updates.withLock { refresh(scheduleDownloads = false) }
}

private suspend fun AniShelfApp.refresh(scheduleDownloads: Boolean = true) {
    val manager = AppWidgetManager.getInstance(this)
    val renderer = WidgetRenderer(this)
    providers.forEach { (type, kind) ->
        for (id in manager.getAppWidgetIds(ComponentName(this, type))) {
            try {
                manager.updateAppWidget(id, renderer.render(id, kind, options(id, kind), widgetBounds(id, kind)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AniShelfWidget", "Update failed for $id", e)
            }
        }
    }
    if (scheduleDownloads) renderer.media.schedule()
}

internal fun AniShelfApp.refreshWidgets() {
    scope.launch { updates.withLock { refresh() } }
}

internal fun AniShelfApp.observeWidgets() {
    container.db.invalidationTracker.addObserver(object : InvalidationTracker.Observer("entries", "episode_notes", "episode_watch", "categories", "entry_categories") {
        private var pending: Job? = null
        override fun onInvalidated(tables: Set<String>) {
            pending?.cancel()
            pending = scope.launch {
                delay(350)
                updates.withLock { refresh() }
            }
        }
    })
}

internal const val EXTRA_SCHEDULE_EPISODE = "widgetScheduleEpisode"

internal fun Context.openEntry(card: Card?, widgetId: Int, row: Int): PendingIntent {
    val id = card?.entry?.id
    val target = card?.scheduleTarget
    val path = if (target != null) "schedule/$widgetId/$row/$target" else "open/$widgetId/$row/${id ?: 0}"
    val intent = Intent(this, MainActivity::class.java)
        .setAction("dev.davidhua.anishelf.widget.OPEN")
        .setData(Uri.parse("anishelf-widget://$path"))
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    if (target != null) intent.putExtra(EXTRA_SCHEDULE_EPISODE, target)
    else if (id != null) intent.putExtra("widgetEntry", id)
    return PendingIntent.getActivity(this, widgetId * 8 + row, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

internal fun Context.nextAiring(id: Int, card: Card): PendingIntent {
    val intent = Intent(this, NextProvider::class.java).setAction(PAGE)
        .setData(Uri.parse("anishelf-widget://airing/$id/${card.airingKey}"))
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    return PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

internal fun Context.widgetAction(id: Int, card: Card, swap: Boolean): PendingIntent {
    val confirm = !swap && card.fillsGap
    val target = when {
        swap && card.swapGroup -> StackProvider::class.java
        swap -> ShelfProvider::class.java
        confirm -> WidgetGapActivity::class.java
        else -> WatchProvider::class.java
    }
    val intent = Intent(this, target).setAction(if (swap) SWAP else STEP)
        .setData(Uri.parse("anishelf-widget://action/$id/${card.entry.id}/${card.season}/${card.next}"))
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra("entry", card.entry.id).putExtra("season", card.season).putExtra("episode", card.next ?: 0)
    val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    if (confirm) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        return PendingIntent.getActivity(this, 0, intent, flags)
    }
    return PendingIntent.getBroadcast(this, 0, intent, flags)
}

open class WidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as AniShelfApp
        val pending = goAsync()
        scope.launch {
            try {
                updates.withLock {
                    val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                    when (intent.action) {
                        STEP -> if (app.widgetKind(id) == Kind.Watch) {
                            app.container.markFromWidget(intent.getLongExtra("entry", -1),
                                intent.getIntExtra("season", -1), intent.getIntExtra("episode", -1))
                        }
                        PAGE -> {
                            if (this@WidgetProvider !is NextProvider || app.widgetKind(id) != Kind.Next) return@withLock
                            val bounds = app.widgetBounds(id, Kind.Next)
                            val old = app.options(id, Kind.Next)
                            if (!old.pagesSchedule(bounds)) return@withLock
                            val renderer = WidgetRenderer(app)
                            val card = renderer.data.cards(Kind.Next, old, bounds).firstOrNull()
                            // Ignore double taps and events that expired while the launcher was idle.
                            val page = card?.page
                            val selected = if (page != null && card.airingKey == intent.data?.lastPathSegment)
                                old.copy(airingCursor = page.nextCursor) else old
                            val views = renderer.render(id, Kind.Next, selected, bounds)
                            AppWidgetManager.getInstance(app).updateAppWidget(id, views)
                            if (selected != old) app.saveOptions(id, Kind.Next, selected)
                            renderer.media.schedule()
                            return@withLock
                        }
                        SWAP -> {
                            val kind = app.widgetKind(id) ?: return@withLock
                            if (!kind.rotatesLibrary || providers[this@WidgetProvider.javaClass] != kind) return@withLock
                            val old = app.options(id, kind)
                            if (kind == Kind.Stack && old.rotation != Rotation.MANUAL) return@withLock
                            app.saveOptions(id, kind, old.copy(offset = old.offset + 1))
                        }
                        AppWidgetManager.ACTION_APPWIDGET_DELETED -> {
                            val deleted = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                            if (deleted != null) deleted.forEach { app.clearOptions(it) }
                            else if (id != AppWidgetManager.INVALID_APPWIDGET_ID && id > 0) app.clearOptions(id)
                            return@withLock
                        }
                        AppWidgetManager.ACTION_APPWIDGET_RESTORED -> {
                            val old = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS).orEmptyIds()
                            val new = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS).orEmptyIds()
                            val kind = providers[this@WidgetProvider.javaClass] ?: return@withLock
                            val saved = old.map { app.options(it, kind) }
                            old.forEach { app.clearOptions(it) }
                            new.zip(saved).forEach { (key, value) -> app.saveOptions(key, kind, value) }
                        }
                        AppWidgetManager.ACTION_APPWIDGET_UPDATE,
                        AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED -> Unit
                        else -> return@withLock
                    }
                    app.refresh()
                }
            } catch (e: Exception) {
                Log.e("AniShelfWidget", "Widget action failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}

private fun IntArray?.orEmptyIds() = this?.toList().orEmpty()
