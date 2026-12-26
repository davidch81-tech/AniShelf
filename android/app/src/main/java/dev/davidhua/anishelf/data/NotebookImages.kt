package dev.davidhua.anishelf.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val notebookImagePattern =
    Regex("""!\[([^\]\n]*)\]\(anishelf-image:([0-9a-f]{32})\)""")

class NotebookImages(context: Context) {
    private val app = context.applicationContext
    private val folder = app.filesDir.resolve("notebook-images")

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
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("无法读取这张图片")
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
    internal fun export(ids: Set<String>): Map<String, String> {
        var total = 0L
        return buildMap {
            for (id in ids) {
                val attachment = file(id)
                if (!attachment.isFile) continue
                total += attachment.length()
                require(total <= MaxBackupBytes) { "笔记插图超过 32 MB，请减少插图后再导出" }
                put(id, Base64.encode(attachment.readBytes()))
            }
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    internal fun restore(images: Map<String, String>, allowed: Set<String>) {
        var total = 0L
        for ((id, encoded) in images) {
            if (id !in allowed) continue
            require(encoded.length <= MaxImageBytes * 2)
            val bytes = Base64.decode(encoded)
            total += bytes.size
            require(total <= MaxBackupBytes) { "备份中的笔记插图超过 32 MB" }
            store(id, bytes, replace = false)
        }
    }

    internal fun remove(ids: Set<String>) {
        ids.forEach { id -> android.util.AtomicFile(file(id)).delete() }
    }

    private fun store(id: String, bytes: ByteArray, replace: Boolean = true) {
        val target = file(id)
        if (!replace && target.isFile) return
        require(bytes.size in 4..MaxImageBytes && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte())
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

    private companion object {
        const val MaxImageBytes = 2 * 1024 * 1024
        const val MaxBackupBytes = 32L * 1024 * 1024
    }
}

internal fun notebookImageIds(notes: Sequence<String>): Set<String> =
    notes.flatMap { note -> notebookImagePattern.findAll(note).map { it.groupValues[2] } }.toSet()
