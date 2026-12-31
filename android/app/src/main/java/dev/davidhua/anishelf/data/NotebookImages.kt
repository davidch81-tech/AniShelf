package dev.davidhua.anishelf.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

internal val notebookImagePattern =
    Regex("""!\[([^\]\n]*)\]\(anishelf-image:([0-9a-f]{32})\)""")

// Compressed size alone cannot bound bitmap memory. Allow older photos above the picker size.
internal fun validNotebookImageSize(width: Int, height: Int): Boolean =
    width in 1..16_384 && height in 1..16_384 && width.toLong() * height <= 64_000_000L

class NotebookImages(context: Context) {
    private val app = context.applicationContext
    private val folder = app.filesDir.resolve("notebook-images")
    private val cameraDraftDirectory = app.noBackupFilesDir.resolve("notebook-camera-drafts")
    internal val cameraDirectory = app.cacheDir.resolve("notebook-camera")
    internal val cameraDrafts = CameraDraftStore(cameraDraftDirectory)

    internal fun clearLibraryFiles(): Boolean {
        var cleared = true
        for (directory in listOf(cameraDraftDirectory, cameraDirectory, folder)) {
            try {
                if (!directory.deleteRecursively()) cleared = false
            } catch (_: SecurityException) {
                cleared = false
            }
        }
        return cleared
    }

    internal fun file(id: String): File {
        require(id.matches(Regex("[0-9a-f]{32}")))
        return folder.resolve("$id.jpg")
    }

    suspend fun add(uri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "无法读取这张图片" }
        val options = BitmapFactory.Options()
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
        options.inSampleSize = sample
        val orientation = try {
            resolver.openInputStream(uri)?.use { ExifInterface(it) }
        } catch (_: IOException) {
            null
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("无法读取这张图片")
        val bitmap = if (orientation != null && (orientation.isFlipped || orientation.rotationDegrees != 0)) {
            val matrix = Matrix().apply {
                if (orientation.isFlipped) postScale(-1f, 1f)
                postRotate(orientation.rotationDegrees.toFloat())
            }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it !== decoded) decoded.recycle() }
        } else decoded
        val id = UUID.randomUUID().toString().replace("-", "")
        try {
            val bytes = java.io.ByteArrayOutputStream()
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 83, bytes))
            store(id, bytes.toByteArray())
        } finally {
            bitmap.recycle()
        }
        id
    }

    @OptIn(ExperimentalEncodingApi::class)
    internal fun export(ids: Set<String>): Map<String, JsonPrimitive> {
        var total = 0L
        return buildMap {
            for (id in ids) {
                val attachment = file(id)
                if (!attachment.isFile) continue
                total += attachment.length()
                require(total <= MaxBackupBytes) { "笔记插图超过 32 MB，请减少插图后再导出" }
                put(id, JsonPrimitive(Base64.encode(attachment.readBytes())))
            }
        }
    }

    internal fun restore(backup: AniShelfExport): Int =
        backup.restoreNotebookImages(hasLocal = { file(it).isFile }) { id, bytes ->
            store(id, bytes, replace = false)
        }

    internal fun storedIds(): Set<String> = folder.list().orEmpty().mapNotNullTo(mutableSetOf()) {
        storedImageName.matchEntire(it)?.groupValues?.get(1)
    }

    internal fun remove(id: String) {
        android.util.AtomicFile(file(id)).delete()
    }

    private fun store(id: String, bytes: ByteArray, replace: Boolean = true) {
        val target = file(id)
        if (!replace && target.isFile) return
        require(bytes.size in 4..MaxImageBytes && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte())
        if (!replace) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(validNotebookImageSize(bounds.outWidth, bounds.outHeight)) { "备份中的笔记插图尺寸无效或过大" }
            // A readable JPEG header alone does not establish that the pixel data decodes.
            val probe = BitmapFactory.Options().apply {
                inSampleSize = Integer.highestOneBit(maxOf(bounds.outWidth, bounds.outHeight))
            }
            requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, probe)).recycle()
        }
        folder.mkdirs()
        val atomic = android.util.AtomicFile(target)
        val stream = atomic.startWrite()
        try {
            stream.write(bytes)
            atomic.finishWrite(stream)
        } catch (e: Exception) {
            atomic.failWrite(stream)
            throw e
        }
    }
}

private const val MaxImageBytes = 2 * 1024 * 1024
private const val MaxBackupBytes = 32L * 1024 * 1024
private val storedImageName = Regex("""([0-9a-f]{32})\.jpg(?:\.bak|\.new)?""")

@Serializable
internal data class CameraDraftPage(
    val season: Int,
    val episode: Int,
    // A null body records only the selection. An empty string is an unsaved deletion.
    val text: String?,
    val selectionStart: Int,
    val selectionEnd: Int,
)

// Accessed under the repository's notebook lock, including during startup cleanup.
internal class CameraDraftStore(private val directory: File) {
    private fun file(capture: String) = directory.resolve("$capture.json")

    fun save(capture: String, pages: List<CameraDraftPage>) {
        directory.mkdirs()
        val pending = directory.resolve("$capture.tmp")
        try {
            pending.writeText(Json.encodeToString(pages))
            check(pending.renameTo(file(capture)))
        } finally {
            pending.delete()
        }
    }

    fun read(capture: String): List<CameraDraftPage> = Json.decodeFromString(file(capture).readText())

    fun remove(capture: String) {
        file(capture).delete()
    }

    fun pendingImageIds(now: Long = System.currentTimeMillis()): Set<String> {
        // An unreadable directory cannot establish that attachments are unused.
        if (Files.notExists(directory.toPath())) return emptySet()
        val snapshots = directory.listFiles() ?: throw IOException("Cannot list camera drafts")
        // Abandoned captures expire with the camera output after a day.
        val cutoff = now - 24 * 60 * 60 * 1000L
        return buildSet {
            for (snapshot in snapshots) {
                if (snapshot.extension == "tmp" || Files.getLastModifiedTime(snapshot.toPath()).toMillis() < cutoff) {
                    snapshot.delete()
                } else if (snapshot.extension == "json") {
                    val pages = read(snapshot.nameWithoutExtension)
                    addAll(notebookImageIds(pages.asSequence().mapNotNull { it.text }))
                }
            }
        }
    }
}

// A draft may move an image across pages or restore it from undo history.
internal class DraftImages {
    private val owners = mutableMapOf<Any, MutableSet<String>>()

    @Synchronized
    fun retain(owner: Any, ids: Set<String>) {
        if (ids.isNotEmpty()) owners.getOrPut(owner) { mutableSetOf() }.addAll(ids)
    }

    @Synchronized
    fun release(owner: Any) {
        owners.remove(owner)
    }

    @Synchronized
    fun unused(stored: Set<String>, saved: Set<String>): Set<String> =
        stored - saved - owners.values.flatten().toSet()
}

internal fun AniShelfExport.referencedNotebookImages(): Set<String> =
    notebookImageIds(entries.asSequence().flatMap {
        sequenceOf(it.notes.orEmpty()) + it.episodeNotes.asSequence().map { note -> note.text }
    })

@OptIn(ExperimentalEncodingApi::class)
internal fun AniShelfExport.restoreNotebookImages(
    hasLocal: (String) -> Boolean,
    store: (String, ByteArray) -> Unit,
): Int {
    var remaining = MaxBackupBytes
    var skipped = 0
    for (id in referencedNotebookImages()) {
        if (hasLocal(id)) continue
        val encoded = (androidNotebookImages[id] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (encoded == null || encoded.length > MaxImageBytes * 2) {
            skipped++
            continue
        }
        try {
            val bytes = Base64.decode(encoded)
            require(bytes.size <= MaxImageBytes && bytes.size <= remaining)
            store(id, bytes)
            remaining -= bytes.size
        } catch (_: IllegalArgumentException) {
            skipped++
        } catch (_: IOException) {
            skipped++
        }
    }
    return skipped
}

internal fun notebookImageIds(notes: Sequence<String>): Set<String> =
    notes.flatMap { note -> notebookImagePattern.findAll(note).map { it.groupValues[2] } }.toSet()
