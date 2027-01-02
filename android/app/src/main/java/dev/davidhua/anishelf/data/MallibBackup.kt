package dev.davidhua.anishelf.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.InputStream
import java.time.Instant
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val MaxArchiveBytes = 256L * 1024 * 1024
private const val AppleEpoch = 978307200L
private val uuidPattern = Regex("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")
private val archiveJson = Json { ignoreUnknownKeys = true }

/** Imports the Apple store as library rows. The archive never opens over the Android database. */
internal object MallibBackup {
    fun read(input: InputStream, cache: File): AniShelfExport {
        val folder = java.nio.file.Files.createTempDirectory(cache.toPath(), "mallib-").toFile()
        try {
            unpack(input, folder)
            val categoryFile = folder.resolve("UserSettings.json")
            val categoriesById = if (categoryFile.isFile) {
                val settings = archiveJson.parseToJsonElement(categoryFile.readText()).jsonObject
                (settings["LibraryCategories"] as? kotlinx.serialization.json.JsonArray).orEmpty().associate { category ->
                    val objectValue = category.jsonObject
                    objectValue.getValue("id").jsonPrimitive.content.lowercase() to
                        objectValue.getValue("name").jsonPrimitive.content
                }
            } else {
                emptyMap()
            }
            val store = folder.resolve("mal.store")
            require(store.isFile) { "备份中缺少 AniShelf 的 mal.store" }
            return SQLiteDatabase.openDatabase(store.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                db.rawQuery("PRAGMA quick_check(1)", null).use {
                    check(it.moveToFirst() && it.getString(0) == "ok") { "AniShelf 备份数据库不完整" }
                }
                val appleLibrary = readLibrary(db, categoriesById)
                val androidLibrary = folder.resolve("AndroidLibrary.json")
                if (androidLibrary.isFile) {
                    val exported = archiveJson.decodeFromString<AniShelfExport>(androidLibrary.readText())
                    require(exported.app == "AniShelf" && exported.formatVersion == 1 &&
                        exported.entries.size == appleLibrary.entries.size) { "安卓补充数据与 Apple 资料库不一致" }
                    exported
                } else appleLibrary.copy(appleWatchProjection = true)
            }
        } finally {
            folder.deleteRecursively()
        }
    }

    private fun unpack(input: InputStream, folder: File) {
        // Restore WAL beside the store. The transient SHM is recreated by SQLite.
        val files = setOf("mal.store", "mal.store-wal", "UserSettings.json", "AndroidLibrary.json")
        var total = 0L
        var count = 0
        val seen = mutableSetOf<String>()
        var parentPath: String? = null
        var walPath: String? = null
        ZipInputStream(input.buffered()).use { zip ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val archiveEntry = zip.nextEntry ?: break
                require(++count <= 4096) { "备份包含过多文件" }
                val name = archiveEntry.name.substringAfterLast('/')
                val keep = name in files && !archiveEntry.isDirectory
                if (keep) {
                    require(seen.add(name)) { "备份包含重复的数据库或设置文件" }
                    if (name == "mal.store") parentPath = archiveEntry.name.substringBeforeLast('/', "")
                    if (name == "mal.store-wal") walPath = archiveEntry.name.substringBeforeLast('/', "")
                }
                val maxSize = if (name == "UserSettings.json") 2L * 1024 * 1024 else MaxArchiveBytes
                var size = 0L
                (if (keep) folder.resolve(name).outputStream() else null).use { output ->
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        size += read
                        total += read
                        require(size <= maxSize && total <= MaxArchiveBytes) { "备份文件过大" }
                        output?.write(buffer, 0, read)
                    }
                }
                zip.closeEntry()
            }
        }
        require(walPath == null || walPath == parentPath) { "备份的数据库与 WAL 不在同一目录" }
    }

    private fun readLibrary(db: SQLiteDatabase, categoryNames: Map<String, String>): AniShelfExport {
        val names = db.rawQuery("SELECT Z_PK, ZNAME FROM ZANIMEENTRY", null).use { cursor ->
            buildMap { while (cursor.moveToNext()) put(cursor.getLong(0), cursor.getString(1)) }
        }
        val totals = if (db.hasTable("ZANIMEENTRYDETAIL")) {
            db.rawQuery("SELECT Z_PK, ZEPISODECOUNT FROM ZANIMEENTRYDETAIL", null).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        if (!cursor.isNull(1)) put(cursor.getLong(0), cursor.getInt(1))
                    }
                }
            }
        } else emptyMap()
        val progress = if (db.hasTable("ZANIMEENTRYEPISODEPROGRESS")) {
            db.rawQuery(
                "SELECT ZENTRY, ZSEASONNUMBER, ZWATCHEDTHROUGHEPISODE FROM ZANIMEENTRYEPISODEPROGRESS ORDER BY ZUPDATEDAT",
                null,
            ).use { cursor ->
                buildMap<Long, MutableMap<Int, Int>> {
                    while (cursor.moveToNext()) {
                        getOrPut(cursor.getLong(0)) { mutableMapOf() }[cursor.getInt(1)] = cursor.getInt(2)
                    }
                }
            }
        } else emptyMap()

        val seasonParents = db.rawQuery(
            "SELECT DISTINCT ZPARENTSERIESENTRY FROM ZANIMEENTRY WHERE ZONDISPLAY = 1 AND ZSEASONNUMBER IS NOT NULL",
            null,
        ).use { cursor ->
            buildSet { while (cursor.moveToNext()) if (!cursor.isNull(0)) add(cursor.getLong(0)) }
        }
        val entries = db.rawQuery("SELECT * FROM ZANIMEENTRY", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val title = cursor.string("ZNAME")?.trim().orEmpty()
                    if (title.isEmpty() || cursor.integer("ZONDISPLAY") == 0L) continue
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow("Z_PK"))
                    val season = cursor.integer("ZSEASONNUMBER")?.toInt()
                    val airTime = cursor.appleDate("ZONAIRDATE")
                    val date = if (season != null || id in seasonParents) {
                        airTime?.let { applePremiereDay(Instant.parse(it)) }
                    } else airTime?.take(10)
                    val score = cursor.integer("ZSCORE")?.let {
                        it.toDouble() + if (cursor.integer("ZSCOREHASHALF") == 1L) 0.5 else 0.0
                    }
                    add(ExportEntry(
                        title = title,
                        parentSeriesTitle = names[cursor.integer("ZPARENTSERIESENTRY")],
                        seasonNumber = season,
                        animeType = when {
                            season != null -> "season"
                            cursor.string("ZMOVIE") != null -> "movie"
                            else -> "series"
                        },
                        releaseDate = date,
                        originalUtcDay = airTime?.take(10)?.takeUnless { it == date },
                        releaseYear = date?.take(4)?.toIntOrNull(),
                        tmdbId = cursor.integer(if (season == null) "ZTMDBID" else "ZPARENTSERIESID")
                            ?.toInt()?.takeIf { it > 0 },
                        tmdbSeasonId = cursor.integer("ZTMDBID")?.toInt()?.takeIf { season != null && it > 0 },
                        posterPath = cursor.string("ZCUSTOMPOSTERPATH")
                            ?.takeIf { cursor.integer("ZUSINGCUSTOMPOSTER") == 1L }
                            ?: cursor.string("ZPOSTERPATH"),
                        backdropPath = cursor.string("ZBACKDROPPATH"),
                        totalEpisodes = totals[cursor.integer("ZDETAIL")]?.takeIf { it > 0 },
                        detailsURL = cursor.string("ZLINKTODETAILS"),
                        dateSaved = cursor.appleDate("ZDATESAVED"),
                        dateStarted = cursor.appleDate("ZDATESTARTED"),
                        dateFinished = cursor.appleDate("ZDATEFINISHED"),
                        favorite = cursor.integer("ZFAVORITE") == 1L,
                        watchStatus = when {
                            cursor.string("ZWATCHED") != null -> "watched"
                            cursor.string("ZWATCHING") != null -> "watching"
                            cursor.string("ZDROPPED") != null -> "dropped"
                            else -> "planned"
                        },
                        score = score,
                        notes = cursor.string("ZNOTES"),
                        episodeNotes = cursor.blob("ZEPISODENOTESDATA")?.let {
                            archiveJson.decodeFromString<List<ExportEpisodeNote>>(it.decodeToString())
                        }.orEmpty(),
                        bookmarkedEpisodes = cursor.blob("ZEPISODEBOOKMARKSDATA")?.let {
                            archiveJson.parseToJsonElement(it.decodeToString()).jsonArray
                                .map { it.jsonObject }
                                .filter { it["isBookmarked"]?.jsonPrimitive?.contentOrNull == "true" }
                                .map { archiveJson.decodeFromString<ExportAnchor>(it.getValue("anchor").toString()) }
                        }.orEmpty(),
                        categoryNames = cursor.blob("ZCATEGORYIDS")?.let { blob ->
                            // Core Data stores the string array in a keyed binary property list.
                            // Only accept UUIDs present in the archive's category catalog.
                            uuidPattern.findAll(blob.toString(Charsets.ISO_8859_1))
                                .mapNotNull { categoryNames[it.value.lowercase()] }.distinct().toList()
                        }.orEmpty(),
                        androidSeasonProgress = progress[id],
                        androidCurrentEpisode = progress[id]?.get(season ?: 1),
                        isRewatching = cursor.integer("ZISREWATCHING") == 1L,
                        rewatchCount = cursor.integer("ZREWATCHCOUNT")?.toInt() ?: 0,
                    ))
                }
            }
        }
        return AniShelfExport(
            scoreScale = 5, entryCount = entries.size, entries = entries,
            categories = categoryNames.values.distinct().map { ExportCategory(it) },
        )
    }
}

private fun SQLiteDatabase.hasTable(name: String): Boolean =
    rawQuery("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(name)).use { it.moveToFirst() }

private fun Cursor.field(name: String): Int? = getColumnIndex(name).takeIf { it >= 0 && !isNull(it) }
private fun Cursor.string(name: String): String? = field(name)?.let(::getString)
private fun Cursor.integer(name: String): Long? = field(name)?.let(::getLong)
private fun Cursor.blob(name: String): ByteArray? = field(name)?.let(::getBlob)
private fun Cursor.appleDate(name: String): String? = field(name)?.let(::getDouble)?.let {
    Instant.ofEpochMilli((it * 1000).toLong() + AppleEpoch * 1000).toString()
}

// Apple stores a calendar premiere as local midnight. UTC midnight is already
// canonical. Only roll forward an unambiguous east-of-UTC midnight, never a viewing timestamp.
internal fun applePremiereDay(instant: Instant): String {
    val utc = instant.atOffset(java.time.ZoneOffset.UTC)
    val midnight = utc.hour > 12 && utc.minute == 0 && utc.second == 0 && utc.nano == 0
    return utc.toLocalDate().plusDays(if (midnight) 1 else 0).toString()
}
