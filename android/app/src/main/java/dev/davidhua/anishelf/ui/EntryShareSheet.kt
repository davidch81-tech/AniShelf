package dev.davidhua.anishelf.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.AlignmentSpan
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.NorthEast
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.South
import androidx.compose.material.icons.outlined.SouthEast
import androidx.compose.material.icons.outlined.SouthWest
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.text.TextDirectionHeuristicsCompat
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.WatchStatus
import dev.davidhua.anishelf.ui.theme.PagePadding
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PosterWidth = 780
private const val PosterHeight = 1170

internal enum class ShareCaptionField(val label: String) {
    Status("观看状态"), Date("观看时间"), Rating("个人评分");

    val bit: Int get() = 1 shl ordinal
}

private enum class CaptionPosition(val label: String, val icon: ImageVector, val x: Float, val y: Float) {
    TopLeft("左上角", Icons.Outlined.NorthWest, 0f, 0f),
    TopRight("右上角", Icons.Outlined.NorthEast, 1f, 0f),
    BottomLeft("左下角", Icons.Outlined.SouthWest, 0f, 1f),
    BottomCenter("下方居中", Icons.Outlined.South, 0.5f, 1f),
    BottomRight("右下角", Icons.Outlined.SouthEast, 1f, 1f),
}

internal fun shareCaption(entry: EntryEntity, fields: Set<ShareCaptionField>): List<String> = buildList {
    add(entry.displayTitle)
    if (ShareCaptionField.Status in fields) add("观看状态 · ${WatchStatus.from(entry.watchStatus).label}")
    if (ShareCaptionField.Date in fields) {
        val dates = listOfNotNull(entry.dateStarted, entry.dateFinished)
            .filter(String::isNotBlank).map(::dateLabel).distinct()
        add("观看时间 · ${dates.joinToString(" 至 ").ifBlank { "未记录" }}")
    }
    if (ShareCaptionField.Rating in fields) add("个人评分 · ${scoreText5(entry.score)}")
}

private data class ShareArtwork(val urls: List<String>, val bitmap: Bitmap?)
private data class SharePreviewInput(
    val artwork: Bitmap?,
    val lines: List<String>,
    val position: CaptionPosition,
    val background: Int,
    val backgroundEnd: Int,
)
private data class SharePreview(val input: SharePreviewInput, val bitmap: Bitmap?)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun EntryShareSheet(entry: EntryEntity, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var captionMask by rememberSaveable { mutableIntStateOf(0) }
    val selectedFields = remember(captionMask) {
        ShareCaptionField.entries.filterTo(linkedSetOf()) { captionMask and it.bit != 0 }
    }
    var position by rememberSaveable { mutableStateOf(CaptionPosition.BottomLeft) }
    var optionsExpanded by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val urls = listOfNotNull(posterUrl(entry.posterPath, 780), backdropUrl(entry.backdropPath))
    val artwork by produceState<ShareArtwork?>(null, context, urls) {
        val bitmap = withContext(Dispatchers.IO) {
            var result: Bitmap? = null
            for (url in urls) {
                result = loadShareArtwork(context, url, PosterHeight)
                if (result != null) break
            }
            result
        }
        value = ShareArtwork(urls, bitmap)
    }
    val activeArtwork = artwork?.takeIf { it.urls == urls }
    val colors = MaterialTheme.colorScheme
    val input = activeArtwork?.let {
        SharePreviewInput(
            artwork = it.bitmap,
            lines = shareCaption(entry, selectedFields),
            position = position,
            background = colors.primaryContainer.toArgb(),
            backgroundEnd = colors.surfaceContainerHighest.toArgb(),
        )
    }
    val rendered by produceState<SharePreview?>(null, input) {
        if (input == null) return@produceState
        val bitmap = withContext(Dispatchers.Default) { renderSharePoster(input) }
        value = SharePreview(input, bitmap)
    }
    val preview = rendered?.takeIf { it.input == input }
    val bitmap = preview?.bitmap
    val displayBitmap = if (preview != null) bitmap else rendered?.bitmap

    fun export(image: Bitmap, share: Boolean) {
        busy = true
        message = null
        error = null
        scope.launch {
            try {
                withSharePreview(context.cacheDir) { file ->
                    withContext(Dispatchers.IO) {
                        file.parentFile?.mkdirs()
                        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    }
                    if (share) {
                        sharePngImage(context, entry.displayTitle, file, "分享作品图片")
                    } else {
                        val fileName = "AniShelf-${UUID.randomUUID().toString().take(8)}.png"
                        saveShareImageToGallery(context, file, fileName)
                    }
                }
                if (!share) message = "已保存到相册的 AniShelf 文件夹"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("AniShelfShare", "Work image export failed", failure)
                error = when {
                    !share -> "无法保存图片，请检查相册权限或设备存储"
                    failure is ActivityNotFoundException -> "系统分享面板不可用，仍可保存图片"
                    failure is SecurityException -> "系统限制了分享操作，仍可保存图片"
                    else -> "无法分享图片，请重试或先保存图片"
                }
            } finally {
                busy = false
            }
        }
    }

    var pendingSave by remember { mutableStateOf<Bitmap?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val image = pendingSave
        pendingSave = null
        if (granted && image != null) export(image, share = false)
        else if (!granted) error = "未授予相册写入权限"
    }

    val canDismiss = !busy && pendingSave == null
    AppSheet(onDismiss = onDismiss, dismissEnabled = canDismiss) {
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(horizontal = PagePadding)) {
            val optionsHeight = minOf(272.dp, maxHeight * 0.36f)
            Column(
                Modifier.fillMaxSize().padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "分享图片",
                        Modifier.weight(1f).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(enabled = canDismiss, onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, "关闭分享预览")
                    }
                }
                BoxWithConstraints(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val ratio = PosterWidth.toFloat() / PosterHeight
                    val posterWidth = minOf(maxWidth, maxHeight * ratio, 312.dp)
                    if (posterWidth > 0.dp) {
                        Box(
                            Modifier.width(posterWidth).aspectRatio(ratio).clip(MaterialTheme.shapes.medium),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                displayBitmap != null -> Image(
                                    displayBitmap.asImageBitmap(),
                                    "作品分享图片预览",
                                    Modifier.fillMaxSize(),
                                )
                                preview != null -> SheetError("无法生成预览图片")
                                else -> ContentLoading("正在生成分享图片")
                            }
                        }
                    }
                }
                if (activeArtwork != null && activeArtwork.bitmap == null && urls.isNotEmpty()) {
                    Text("海报暂不可用，预览使用渐变背景", style = MaterialTheme.typography.bodySmall)
                }
                TextButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canDismiss,
                    onClick = { optionsExpanded = !optionsExpanded },
                ) {
                    Text(if (optionsExpanded) "收起选项" else "更多选项")
                    Icon(if (optionsExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                }
                if (optionsExpanded) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = optionsHeight)
                            .nestedScroll(SharePreviewScroll)
                            .verticalScroll(rememberScrollState(), overscrollEffect = null),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExportOptionGroup("附加信息") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ShareCaptionField.entries.forEach { field ->
                                    FilterChip(
                                        selected = field in selectedFields,
                                        enabled = canDismiss,
                                        onClick = { captionMask = captionMask xor field.bit },
                                        label = { Text(field.label) },
                                    )
                                }
                            }
                        }
                        ExportOptionGroup("文字位置") {
                            CaptionPositionButtons(position, enabled = canDismiss) { position = it }
                        }
                        TextButton(enabled = canDismiss, onClick = { shareTitle(context, entry) }) {
                            Text("分享文字链接")
                        }
                    }
                }
                error?.let { SheetError(it) }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(
                        enabled = canDismiss && bitmap != null,
                        onClick = { bitmap?.let { export(it, share = true) } },
                    ) { Text("系统分享") }
                    Button(
                        enabled = canDismiss && bitmap != null,
                        onClick = {
                            val image = bitmap ?: return@Button
                            if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.WRITE_EXTERNAL_STORAGE,
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                pendingSave = image
                                launchPicker(onFailure = {
                                    pendingSave = null
                                    error = "无法打开相册权限请求"
                                }) { permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
                            } else export(image, share = false)
                        },
                    ) { Text(if (busy) "正在处理…" else "保存到相册") }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CaptionPositionButtons(
    position: CaptionPosition,
    enabled: Boolean,
    onSelect: (CaptionPosition) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CaptionPosition.entries.forEach { choice ->
            val selected = choice == position
            Surface(
                selected = selected,
                enabled = enabled,
                onClick = { if (!selected) onSelect(choice) },
                modifier = Modifier.size(48.dp).semantics { role = Role.RadioButton },
                shape = MaterialTheme.shapes.medium,
                color = if (selected) colors.primaryContainer else colors.surfaceContainerHighest,
                contentColor = when {
                    !enabled -> colors.onSurface.copy(alpha = 0.38f)
                    selected -> colors.onPrimaryContainer
                    else -> colors.onSurfaceVariant
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(choice.icon, choice.label)
                }
            }
        }
    }
}

// Keep drags on the handle native when the options reach a scroll boundary.
private object SharePreviewScroll : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        Offset(0f, available.y)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(0f, available.y)
}

private fun renderSharePoster(input: SharePreviewInput): Bitmap? {
    return try {
        val bitmap = Bitmap.createBitmap(PosterWidth, PosterHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val artwork = input.artwork
        if (artwork == null) {
            val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, PosterWidth.toFloat(), PosterHeight.toFloat(),
                    input.background, input.backgroundEnd, Shader.TileMode.CLAMP,
                )
            }
            canvas.drawPaint(background)
        } else {
            val scale = maxOf(PosterWidth.toFloat() / artwork.width, PosterHeight.toFloat() / artwork.height)
            val width = artwork.width * scale
            val height = artwork.height * scale
            val left = (PosterWidth - width) / 2f
            val top = (PosterHeight - height) / 2f
            canvas.drawBitmap(
                artwork, null, RectF(left, top, left + width, top + height), Paint(Paint.FILTER_BITMAP_FLAG),
            )
        }
        drawShareCaption(canvas, input)
        bitmap
    } catch (failure: RuntimeException) {
        Log.w("AniShelfShare", "Could not render the work preview", failure)
        null
    }
}

internal fun captionAlignment(paragraph: String, x: Float): Layout.Alignment {
    if (x == 0.5f) return Layout.Alignment.ALIGN_CENTER
    // StaticLayout aligns relative to the first strong character, but the buttons select physical edges.
    val rtl = TextDirectionHeuristicsCompat.FIRSTSTRONG_LTR.isRtl(paragraph, 0, paragraph.length)
    return if ((x == 1f) == rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
}

private fun alignedCaption(text: String, x: Float): SpannableString {
    val caption = SpannableString(text)
    var start = 0
    for (paragraph in text.splitToSequence('\n')) {
        val end = start + paragraph.length
        if (end > start) {
            val span = AlignmentSpan.Standard(captionAlignment(paragraph, x))
            caption.setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        start = end + 1
    }
    return caption
}

private fun drawShareCaption(canvas: Canvas, input: SharePreviewInput) {
    val margin = 48f
    val width = PosterWidth - 2 * margin.toInt()
    val text = input.lines.mapIndexed { index, line ->
        val title = index == 0
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (title) Color.WHITE else Color.rgb(239, 236, 244)
            textSize = if (title) 72f else 34f
            typeface = if (title) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setShadowLayer(4f, 0f, 2f, Color.argb(150, 0, 0, 0))
        }
        val caption = alignedCaption(line, input.position.x)
        StaticLayout.Builder.obtain(caption, 0, caption.length, paint, width)
            .setMaxLines(if (title) 3 else 2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }
    val titleGap = 20f
    val detailGap = 8f
    val height = text.sumOf { it.height }.toFloat() +
        if (text.size > 1) titleGap + (text.size - 2) * detailGap else 0f
    val topAligned = input.position.y == 0f
    val top = if (topAligned) margin else PosterHeight - margin - height

    val edgeY = if (topAligned) 0f else PosterHeight.toFloat()
    val fadeLength = maxOf(PosterHeight * 0.40f, height + margin + 150f)
    val fadeStart = edgeY + if (topAligned) fadeLength else -fadeLength
    val textStart = (fadeLength - height - margin) / fadeLength
    val shade = Paint().apply {
        shader = LinearGradient(
            0f, fadeStart, 0f, edgeY,
            intArrayOf(Color.TRANSPARENT, Color.argb(176, 0, 0, 0), Color.argb(231, 0, 0, 0)),
            floatArrayOf(0f, textStart, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawPaint(shade)
    canvas.save()
    canvas.translate(margin, top)
    text.forEachIndexed { index, line ->
        line.draw(canvas)
        canvas.translate(0f, line.height + if (index == 0) titleGap else detailGap)
    }
    canvas.restore()
}
