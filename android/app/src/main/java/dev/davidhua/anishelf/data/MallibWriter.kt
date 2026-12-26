package dev.davidhua.anishelf.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val AppleEpochSeconds = 978307200L

/** Writes a 2.8.6 Apple store from the schema-only asset and the portable library snapshot. */
internal object MallibWriter {
    private val json = Json { encodeDefaults = true }

    fun write(context: Context, payload: AniShelfExport, output: OutputStream) {
        val folder = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "mallib-export-").toFile()
        try {
            val store = folder.resolve("mal.store")
            val categoryIds = (payload.categories.map { it.name } + payload.entries.flatMap { it.categoryNames })
                .distinct().associateWith { UUID.randomUUID().toString().uppercase() }
            createStore(context, store, payload.entries, categoryIds)
            val root = UUID.randomUUID().toString().uppercase()
            ZipOutputStream(output).use { zip ->
                fun part(name: String, value: String) {
                    zip.putNextEntry(ZipEntry("$root/$name"))
                    zip.write(value.encodeToByteArray())
                    zip.closeEntry()
                }
                part("", "")
                part("SchemaVersion.txt", """{"major":2,"minor":8,"patch":6}""")
                part("UserSettings.json", json.encodeToString(mapOf(
                    "LibraryCategories" to categoryIds.map { (name, id) -> mapOf("id" to id, "name" to name) },
                )))
                part("AndroidLibrary.json", json.encodeToString(payload))
                part("DataProvider/", "")
                zip.putNextEntry(ZipEntry("$root/DataProvider/mal.store"))
                store.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                // Apple restore requires the two sidecar filenames. The exported database is already committed.
                part("DataProvider/mal.store-shm", "")
                part("DataProvider/mal.store-wal", "")
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun createStore(
        context: Context,
        store: File,
        entries: List<ExportEntry>,
        categories: Map<String, String>,
    ) {
        val knownParents = entries.withIndex().filter { it.value.animeType == "series" }
            .associate { (index, entry) -> parentKey(entry.title, entry.tmdbId) to (index + 1) }
        val generatedParents = entries.filter { it.animeType == "season" && !it.parentSeriesTitle.isNullOrBlank() }
            .distinctBy { parentKey(it.parentSeriesTitle.orEmpty(), it.tmdbId) }
            .filterNot { parentKey(it.parentSeriesTitle.orEmpty(), it.tmdbId) in knownParents }
            .map { ExportEntry(title = it.parentSeriesTitle.orEmpty(), tmdbId = it.tmdbId, posterPath = it.posterPath) }
        val parentIds = knownParents + generatedParents.withIndex().associate { (index, entry) ->
            parentKey(entry.title, entry.tmdbId) to entries.size + index + 1
        }
        SQLiteDatabase.openOrCreateDatabase(store, null).use { db ->
            db.beginTransaction()
            try {
                context.assets.open("apple-store-2.8.6.sql").bufferedReader().useLines { lines ->
                    lines.filter { it.isNotBlank() && !it.startsWith("--") }.forEach { db.execSQL(it) }
                }
                db.execSQL("UPDATE Z_METADATA SET Z_UUID = ?", arrayOf(UUID.randomUUID().toString().uppercase()))
                val now = Instant.now().epochSecond.toDouble() - AppleEpochSeconds
                var progressId = 0
                var detailId = 0
                val all = entries + generatedParents
                all.forEachIndexed { index, entry ->
                    val id = index + 1
                    val parentId = entry.parentSeriesTitle?.let { parentIds[parentKey(it, entry.tmdbId)] }
                    val detail = entry.totalEpisodes?.let { ++detailId }
                    db.insertOrThrow("ZANIMEENTRY", null, entry.values(id, parentId, detail, categories, now, index < entries.size))
                    if (detail != null) {
                        db.insertOrThrow("ZANIMEENTRYDETAIL", null, modelRow(detail, 3).apply {
                            put("ZENTRY", id)
                            put("ZTITLE", entry.title)
                            put("ZLANGUAGE", "zh-CN")
                            put("ZEPISODECOUNT", entry.totalEpisodes)
                            put("ZGENREIDS", appleStringArray(emptyList()).encodeToByteArray())
                        })
                    }
                    val progress = entry.androidSeasonProgress.orEmpty().toMutableMap()
                    entry.androidCurrentEpisode?.let { progress.putIfAbsent(entry.seasonNumber ?: 1, it) }
                    progress.forEach { (season, watched) ->
                        db.insertOrThrow("ZANIMEENTRYEPISODEPROGRESS", null, modelRow(++progressId, 4).apply {
                            put("ZENTRY", id)
                            put("ZSEASONNUMBER", season)
                            put("ZWATCHEDTHROUGHEPISODE", watched)
                            put("ZUPDATEDAT", now)
                        })
                    }
                }
                db.execSQL("UPDATE Z_PRIMARYKEY SET Z_MAX = ? WHERE Z_ENT = 1", arrayOf(all.size))
                db.execSQL("UPDATE Z_PRIMARYKEY SET Z_MAX = ? WHERE Z_ENT = 3", arrayOf(detailId))
                db.execSQL("UPDATE Z_PRIMARYKEY SET Z_MAX = ? WHERE Z_ENT = 4", arrayOf(progressId))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private fun ExportEntry.values(
        id: Int,
        parent: Int?,
        detail: Int?,
        categories: Map<String, String>,
        now: Double,
        visible: Boolean,
    ) = modelRow(id, 1).apply {
        put("ZNAME", title)
        put("ZNAMETRANSLATIONS", "{}".encodeToByteArray())
        put("ZOVERVIEWTRANSLATIONS", "{}".encodeToByteArray())
        put("ZTMDBID", tmdbSeasonId ?: tmdbId ?: 0)
        put("ZSEASONNUMBER", seasonNumber)
        if (seasonNumber != null) put("ZPARENTSERIESID", tmdbId ?: 0)
        put("ZPARENTSERIESENTRY", parent)
        put("ZDETAIL", detail)
        put("ZONDISPLAY", visible)
        when (animeType) {
            "movie" -> put("ZMOVIE", "movie")
            "series" -> put("ZSERIES", "series")
        }
        val status = when (WatchStatus.from(watchStatus)) {
            WatchStatus.PLANNED -> "ZPLANTOWATCH" to "planToWatch"
            WatchStatus.WATCHING -> "ZWATCHING" to "watching"
            WatchStatus.WATCHED -> "ZWATCHED" to "watched"
            WatchStatus.DROPPED -> "ZDROPPED" to "dropped"
        }
        put(status.first, status.second)
        put("ZISDATETRACKINGENABLED", true)
        put("ZDATESAVED", dateSaved.appleSeconds() ?: now)
        put("ZDATESTARTED", dateStarted.appleSeconds())
        put("ZDATEFINISHED", dateFinished.appleSeconds())
        put("ZONAIRDATE", releaseDate.appleSeconds() ?: releaseYear?.let { "$it-01-01".appleSeconds() })
        put("ZPOSTERPATH", posterPath)
        put("ZBACKDROPPATH", backdropPath)
        put("ZLINKTODETAILS", detailsURL)
        put("ZNOTES", notes)
        put("ZFAVORITE", favorite)
        put("ZISREWATCHING", isRewatching)
        put("ZREWATCHCOUNT", rewatchCount)
        put("ZUSINGCUSTOMPOSTER", false)
        put("ZLIBRARYUPDATEDAT", now)
        put("ZTRACKINGUPDATEDAT", now)
        put("ZCATEGORIESUPDATEDAT", now)
        val halfSteps = score?.let { kotlin.math.round(it.coerceIn(0.0, 5.0) * 2).toInt() }
        put("ZSCORE", halfSteps?.div(2))
        put("ZSCOREHASHALF", halfSteps?.rem(2) == 1)
        put("ZCATEGORYIDS", appleStringArray(categoryNames.mapNotNull(categories::get)).encodeToByteArray())
        put("ZEPISODENOTESDATA", json.encodeToString(episodeNotes).encodeToByteArray())
        put("ZEPISODEBOOKMARKSDATA", json.encodeToString(bookmarkedEpisodes.map {
            AppleBookmark(it, updatedAt = now)
        }).encodeToByteArray())
    }

    private fun modelRow(id: Int, entity: Int) = ContentValues().apply {
        put("Z_PK", id)
        put("Z_ENT", entity)
        put("Z_OPT", 1)
    }

    private fun parentKey(name: String, tmdbId: Int?): String = tmdbId?.let { "id:$it" } ?: "name:$name"

    private fun String?.appleSeconds(): Double? = this?.let { value ->
        val instant = runCatching { Instant.parse(value) }.getOrNull()
            ?: runCatching { LocalDate.parse(value.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC) }.getOrNull()
        instant?.let { it.epochSecond.toDouble() + it.nano / 1_000_000_000.0 - AppleEpochSeconds }
    }

    // Foundation's XML representation of an NSKeyedArchiver NSArray of UUID strings.
    private fun appleStringArray(ids: List<String>): String = buildString {
        fun uid(number: Int) = "<dict><key>CF\$UID</key><integer>$number</integer></dict>"
        append("""<?xml version="1.0" encoding="UTF-8"?><plist version="1.0"><dict>""")
        append("<key>\$archiver</key><string>NSKeyedArchiver</string><key>\$objects</key><array><string>\$null</string>")
        append("<dict><key>\$class</key>${uid(ids.size + 2)}<key>NS.objects</key><array>")
        ids.indices.forEach { append(uid(it + 2)) }
        append("</array></dict>")
        ids.forEach { append("<string>$it</string>") }
        append("<dict><key>\$classes</key><array><string>NSArray</string><string>NSObject</string></array>")
        append("<key>\$classname</key><string>NSArray</string></dict></array>")
        append("<key>\$top</key><dict><key>root</key>${uid(1)}</dict><key>\$version</key><integer>100000</integer>")
        append("</dict></plist>")
    }

    @kotlinx.serialization.Serializable
    private data class AppleBookmark(val anchor: ExportAnchor, val updatedAt: Double, val isBookmarked: Boolean = true)
}
