package dev.davidhua.anishelf.ui

import android.content.ClipboardManager
import android.content.ContentValues
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.ColorUtils
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.CancellationException
import dev.davidhua.anishelf.data.NotebookImages
import dev.davidhua.anishelf.data.NotebookImageOptions
import dev.davidhua.anishelf.data.notebookImagePattern
import dev.davidhua.anishelf.data.validNotebookImageSize
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive

class NotebookShareProvider : FileProvider()


private fun withoutAttachments(note: String) = notebookImagePattern.replace(note, "［插图］")

internal fun notebookShareParts(note: String, options: NotebookImageOptions): List<NotebookEditorPart> =
    if (options.textOnly) listOf(NotebookEditorPart(0, withoutAttachments(note)))
    else notebookEditorParts(note, splitTools = false)

private fun notebookShareText(title: String, subtitle: String, note: String): String {
    val body = formatNotebookText(withoutAttachments(note)).text.text.trim()
    return listOf(title, subtitle, body).joinToString("\n\n")
}

internal fun copyNotebookText(context: Context, title: String, subtitle: String, note: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText(title, notebookShareText(title, subtitle, note)))
}

internal fun shareNotebookText(context: Context, title: String, subtitle: String, note: String) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, notebookShareText(title, subtitle, note))
    context.startActivity(Intent.createChooser(intent, "分享笔记"))
}

private const val ShareWidth = 720
private const val SharePadding = 44
private const val ContentWidth = ShareWidth - 2 * SharePadding
private const val BlockGap = 20
private const val MaxShareHeight = 14_000

// Drawing and PNG compression are synchronous. Avoid overlapping canvases on rapid preview changes.
private val shareDispatcher = Dispatchers.IO.limitedParallelism(1)

internal data class SharePhotoSize(val width: Int, val height: Int, val sample: Int)

internal fun sharePhotoSize(width: Int, height: Int): SharePhotoSize? {
    if (!validNotebookImageSize(width, height)) return null
    val scale = minOf(ContentWidth.toFloat() / width, 960f / height)
    // Decode the nearest power-of-two sample that still covers the destination rectangle.
    val sample = Integer.highestOneBit((1f / scale).toInt().coerceAtLeast(1))
    return SharePhotoSize((width * scale).toInt().coerceAtLeast(1),
        (height * scale).toInt().coerceAtLeast(1), sample)
}

private sealed interface ShareBlock {
    val height: Int

    class Text(val layout: StaticLayout) : ShareBlock {
        override val height: Int get() = layout.height
    }

    class Photo(val file: File, val size: SharePhotoSize) : ShareBlock {
        override val height: Int get() = size.height
    }
    class Logo(
        val bitmap: Bitmap, val width: Int, val imageHeight: Int, val backing: Int?,
    ) : ShareBlock {
        val inset: Int get() = if (backing == null) 0 else 10
        override val height: Int get() = imageHeight + inset * 2
    }
}

private fun shareTextBlock(text: String, size: Float, color: Int, bold: Boolean = false, width: Int = ContentWidth): ShareBlock.Text {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(7f, 1f)
        .build()
    return ShareBlock.Text(layout)
}

internal class NotebookShareTooLong : Exception()

internal data class NotebookShareImage(val file: File, val aspectRatio: Float)

private const val ShareLifetimeMillis = 24 * 60 * 60 * 1000L

internal fun cleanNotebookCache(cache: File, startedAt: Long) {
    cache.resolve("notebook-camera").listFiles()?.forEach {
        if (it.name.startsWith("note-") && it.lastModified() < startedAt - ShareLifetimeMillis) it.delete()
    }
    cache.resolve("notebook-preview").listFiles()?.forEach {
        if (it.name.startsWith("note-") && it.lastModified() < startedAt) it.delete()
    }
    cleanSharedImages(cache, startedAt)
}

private fun cleanSharedImages(cache: File, now: Long) {
    cache.resolve("notebook-share").listFiles()?.forEach {
        if (it.name.startsWith("note-") && it.lastModified() < now - ShareLifetimeMillis) it.delete()
    }
}

internal suspend fun withSharePreview(cache: File, show: suspend (File) -> Unit) {
    val preview = cache.resolve("notebook-preview/note-${UUID.randomUUID()}.png")
    try {
        show(preview)
    } finally {
        withContext(NonCancellable + Dispatchers.IO) { preview.delete() }
    }
}

internal data class NotebookImagePalette(
    val surface: Int,
    val header: Int,
    val title: Int,
    val text: Int,
    val secondary: Int,
)

internal fun simpleNotebookPalette(dark: Boolean): NotebookImagePalette = if (dark) {
    val background = Color.rgb(19, 21, 25)
    NotebookImagePalette(background, background, Color.rgb(246, 247, 250),
        Color.rgb(231, 233, 238), Color.rgb(180, 193, 216))
} else {
    NotebookImagePalette(Color.WHITE, Color.WHITE, Color.rgb(24, 30, 42),
        Color.rgb(32, 35, 44), Color.rgb(64, 80, 108))
}

internal suspend fun loadShareArtwork(context: Context, url: String?, size: Int): Bitmap? {
    if (url == null) return null
    return try {
        context.imageLoader.execute(
            ImageRequest.Builder(context).data(url).size(size).allowHardware(false).build(),
        ).drawable?.toBitmap()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

private fun logoBacking(logo: Bitmap, background: Int): Int? {
    val light = Color.WHITE
    val dark = Color.rgb(24, 28, 35)
    var visible = 0
    var againstBackground = 0
    var againstLight = 0
    var againstDark = 0
    for (y in 0 until logo.height step maxOf(1, logo.height / 48)) {
        for (x in 0 until logo.width step maxOf(1, logo.width / 48)) {
            val pixel = logo.getPixel(x, y)
            if (Color.alpha(pixel) < 128) continue
            visible++
            fun contrasts(withColor: Int): Boolean =
                ColorUtils.calculateContrast(ColorUtils.compositeColors(pixel, withColor), withColor) >= 3.0
            if (contrasts(background)) againstBackground++
            if (contrasts(light)) againstLight++
            if (contrasts(dark)) againstDark++
        }
    }
    val best = maxOf(againstLight, againstDark)
    if (visible == 0 || againstBackground >= visible * 0.70 || best - againstBackground < visible * 0.15) return null
    return if (againstDark >= againstLight) dark else light
}

private fun drawHeaderPoster(canvas: Canvas, poster: Bitmap, card: RectF, width: Int, paint: Paint) {
    val panelLeft = card.right - width
    val scale = maxOf(width.toFloat() / poster.width, card.height() / poster.height)
    val imageWidth = poster.width * scale
    val imageHeight = poster.height * scale
    val left = panelLeft + (width - imageWidth) / 2
    val top = card.top + (card.height() - imageHeight) / 2
    canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(card, 38f, 38f, Path.Direction.CW) })
    canvas.clipRect(panelLeft, card.top, card.right, card.bottom)
    canvas.drawBitmap(poster, null, RectF(left, top, left + imageWidth, top + imageHeight), paint)
    canvas.restore()
}

internal suspend fun renderNotebookShareImage(
    context: Context,
    preview: File,
    title: String,
    scopeLabel: String,
    episodeTitle: String?,
    note: String,
    options: NotebookImageOptions,
    palette: NotebookImagePalette,
    edited: String?,
    watched: String?,
    posterUrl: String?,
    logoUrl: String?,
    hideTitleWithLogo: Boolean,
): NotebookShareImage =
    withContext(shareDispatcher) {
        val colors = palette
        val images = NotebookImages(context)
        val artwork = loadShareArtwork(context, posterUrl, if (options.expressive) 240 else 420)
        val logo = loadShareArtwork(context, logoUrl, 440)
        val artworkWidth = if (artwork == null) 0 else if (options.expressive) 184 else 208
        val artworkHeight = artwork?.let {
            (it.height * minOf(artworkWidth.toFloat() / it.width, (if (options.expressive) 190f else 296f) / it.height)).toInt().coerceAtLeast(1)
        } ?: 0
        val headingWidth = ContentWidth - if (artwork == null) 0 else artworkWidth + if (options.expressive) 0 else 20
        val heading = buildList<ShareBlock> {
            if (logo != null) {
                val backing = logoBacking(logo, if (options.expressive) colors.header else colors.surface)
                val border = if (backing == null) 0 else 20
                val scale = minOf((headingWidth - border).toFloat() / logo.width, ((if (options.expressive) 92f else 138f) - border) / logo.height)
                add(ShareBlock.Logo(logo, (logo.width * scale).toInt().coerceAtLeast(1),
                    (logo.height * scale).toInt().coerceAtLeast(1), backing))
            }
            if (logo == null || !hideTitleWithLogo) {
                add(shareTextBlock(title, if (options.expressive) 48f else 42f, colors.title, bold = true, width = headingWidth))
            }
            add(shareTextBlock(scopeLabel, 26f, if (options.expressive) colors.title else colors.secondary, width = headingWidth))
            if (episodeTitle != null) {
                add(shareTextBlock(episodeTitle, 36f, colors.title, bold = true, width = headingWidth))
            }
        }
        val metadata = buildList {
            if (options.includeEdited && edited != null) add("编辑时间  $edited")
            if (options.includeWatched && watched != null) add("观看时间  $watched")
        }
        val body = buildList {
            if (metadata.isNotEmpty()) add(shareTextBlock(metadata.joinToString("\n"), 23f, colors.secondary))
            for (part in notebookShareParts(note, options)) {
                ensureActive()
                val id = part.imageId
                if (id != null) {
                    val image = images.file(id)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(image.path, bounds)
                    val size = sharePhotoSize(bounds.outWidth, bounds.outHeight)
                    if (size != null) {
                        add(ShareBlock.Photo(image, size))
                    } else {
                        add(shareTextBlock("［插图无法读取］", 27f, colors.secondary))
                    }
                } else if (part.text.isNotBlank()) {
                    add(shareTextBlock(formatNotebookText(part.text).text.text.trim(), 30f, colors.text))
                }
            }
        }
        val footer = if (options.watermark) {
            shareTextBlock("AniShelf  ·  记录你的追番日常", 23f, colors.secondary, bold = true)
        } else null
        val headingTextHeight = heading.sumOf { it.height } + BlockGap * (heading.size - 1)
        val headerHeight = maxOf(headingTextHeight, artworkHeight)
        val extraHeaderHeight = headerHeight - headingTextHeight
        val headerGap = if (options.expressive) 48 else BlockGap
        val blocks = heading + body
        val height = SharePadding * 2L + blocks.sumOf { it.height.toLong() } +
            BlockGap * (blocks.size - 2L) + headerGap + extraHeaderHeight + (footer?.let { it.height + 48 } ?: 0)
        ensureActive()
        if (height > MaxShareHeight) throw NotebookShareTooLong()
        val bitmap = Bitmap.createBitmap(ShareWidth, height.toInt(), Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(colors.surface)
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.header }
            val headerCard = RectF(20f, 20f, ShareWidth - 20f, SharePadding + headerHeight + 22f)
            if (options.expressive) canvas.drawRoundRect(headerCard, 38f, 38f, accentPaint)
            val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG)
            if (artwork != null && options.expressive) {
                drawHeaderPoster(canvas, artwork, headerCard, artworkWidth, photoPaint)
            } else if (artwork != null) {
                val width = (artwork.width * (artworkHeight.toFloat() / artwork.height)).toInt().coerceAtLeast(1)
                val left = ShareWidth - SharePadding - artworkWidth + (artworkWidth - width) / 2
                val top = SharePadding + (headerHeight - artworkHeight) / 2
                canvas.drawBitmap(artwork, null, Rect(left, top, left + width, top + artworkHeight), photoPaint)
            }
            val titleInset = if (options.expressive) 0 else extraHeaderHeight / 2
            var y = SharePadding + titleInset
            for ((index, block) in blocks.withIndex()) {
                ensureActive()
                when (block) {
                    is ShareBlock.Text -> {
                        canvas.save()
                        canvas.translate(SharePadding.toFloat(), y.toFloat())
                        block.layout.draw(canvas)
                        canvas.restore()
                    }
                    is ShareBlock.Logo -> {
                        block.backing?.let { backing ->
                            accentPaint.color = backing
                            canvas.drawRoundRect(SharePadding.toFloat(), y.toFloat(),
                                (SharePadding + block.width + block.inset * 2).toFloat(),
                                (y + block.height).toFloat(), 14f, 14f, accentPaint)
                        }
                        val left = SharePadding + block.inset
                        val top = y + block.inset
                        canvas.drawBitmap(block.bitmap, null,
                            Rect(left, top, left + block.width, top + block.imageHeight), photoPaint)
                    }
                    is ShareBlock.Photo -> {
                        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = block.size.sample }
                        val photo = BitmapFactory.decodeFile(block.file.path, decodeOptions) ?: error("插图无法读取")
                        try {
                            canvas.drawBitmap(photo, null, Rect(SharePadding, y, SharePadding + block.size.width, y + block.height), photoPaint)
                        } finally {
                            photo.recycle()
                        }
                    }
                }
                val gap = if (index == heading.lastIndex) headerGap + extraHeaderHeight - titleInset else BlockGap
                y += block.height + gap
            }
            footer?.let {
                accentPaint.color = colors.secondary
                canvas.drawLine(SharePadding.toFloat(), y.toFloat(), (ShareWidth - SharePadding).toFloat(), y.toFloat(), accentPaint)
                canvas.save()
                canvas.translate(SharePadding.toFloat(), (y + 28).toFloat())
                it.layout.draw(canvas)
                canvas.restore()
            }
            ensureActive()
            preview.parentFile?.mkdirs()
            preview.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            NotebookShareImage(preview, ShareWidth.toFloat() / height)
        } finally {
            bitmap.recycle()
        }
    }

internal suspend fun shareNotebookImage(context: Context, title: String, file: File) =
    sharePngImage(context, title, file, "分享笔记图片")

internal suspend fun sharePngImage(context: Context, title: String, file: File, chooserTitle: String) {
    // The receiver may read the URI after the preview sheet has closed.
    val shared = context.cacheDir.resolve("notebook-share/note-${UUID.randomUUID()}.png")
    try {
        withContext(Dispatchers.IO) {
            cleanSharedImages(context.cacheDir, System.currentTimeMillis())
            file.copyTo(shared)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.notebook-share", shared)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newUri(context.contentResolver, title, uri)
        openShareChooser(context, intent, chooserTitle)
    } catch (failure: Exception) {
        withContext(NonCancellable + Dispatchers.IO) { shared.delete() }
        throw failure
    }
}

@Suppress("DEPRECATION")
internal suspend fun saveShareImageToGallery(
    context: Context,
    source: File,
    name: String = "AniShelf-${source.nameWithoutExtension}.png",
) = withContext(Dispatchers.IO) {
    val album = "${Environment.DIRECTORY_PICTURES}/AniShelf"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, album)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { output ->
                source.inputStream().use { it.copyTo(output) }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) > 0)
        } catch (failure: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw failure
        }
    } else {
        val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "AniShelf")
        check(folder.isDirectory || folder.mkdirs())
        val target = File(folder, name)
        source.copyTo(target, overwrite = true)
        MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf("image/png"), null)
    }
}
