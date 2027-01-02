package dev.davidhua.anishelf.widget

import android.content.res.Configuration
import android.graphics.*
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.ui.dominantColor
import dev.davidhua.anishelf.ui.theme.schemeForAccent
import kotlin.math.*

internal class WidgetRenderer(private val app: AniShelfApp) {
    val data = WidgetData(app.container)
    private val dark = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    private val density = app.resources.displayMetrics.density
    private val radius = if (Build.VERSION.SDK_INT >= 31) {
        app.resources.getDimension(android.R.dimen.system_app_widget_background_radius) / density
    } else 24f
    private val system = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(app) else dynamicLightColorScheme(app)
    } else schemeForAccent(androidx.compose.ui.graphics.Color(0xFF7563BF), dark)
    val media = WidgetMedia(app)

    suspend fun render(id: Int, kind: Kind, options: Options, bounds: Bounds, preview: Boolean = false): RemoteViews {
        val result = RemoteViews(app.packageName, R.layout.widget_column)
        result.removeAllViews(R.id.widget_column)
        if (kind == Kind.Notes) {
            val notes = app.container.db.episodeNoteDao().recentNotes(options.noteCount(bounds))
            if (notes.isEmpty()) return RemoteViews(app.packageName, R.layout.widget_initial).apply {
                setTextViewText(R.id.widget_empty, "打开笔记本，写下第一条笔记")
                setOnClickPendingIntent(R.id.widget_empty, app.openNote(id, null))
            }
            return app.noteCards(id, notes, bounds, system, preview)
        }
        val cards = data.cards(kind, options, bounds)
        if (cards.isEmpty()) {
            val message = when (kind) {
                Kind.Notes -> error("Notes are rendered separately")
                Kind.Watch -> "暂无在看作品"
                Kind.Next -> "暂无后续播出"
                Kind.Shelf, Kind.Stack -> when {
                    options.categoryId != null -> "此分类暂无作品，请检查展示范围"
                    options.shelfScope == ShelfScope.ALL -> "打开资料库添加作品"
                    else -> "当前范围暂无作品"
                }
            }
            return RemoteViews(app.packageName, R.layout.widget_initial).apply {
                setTextViewText(R.id.widget_empty, message)
                setOnClickPendingIntent(R.id.widget_empty, app.openEntry(null, id, 0))
            }
        }
        val posters = options.usesPosters(kind)
        val heading = if (posters && bounds.height < 166) 0 else bounds.headingHeight(kind)
        if (heading > 0) {
            val label = RemoteViews(app.packageName, R.layout.widget_heading)
            label.setTextViewText(R.id.widget_heading_text,
                app.getString(if (kind == Kind.Next) R.string.widget_next else R.string.widget_watch))
            label.setInt(R.id.widget_heading_bg, "setColorFilter", system.surfaceContainerHigh.toArgb())
            label.setTextColor(R.id.widget_heading_text, system.onSurface.toArgb())
            label.setTextViewTextSize(R.id.widget_heading_text, TypedValue.COMPLEX_UNIT_DIP,
                (14f * bounds.scale).coerceIn(12f, 18f))
            result.addView(R.id.widget_column, label)
        }
        if (posters) {
            val strip = RemoteViews(app.packageName, R.layout.widget_poster_strip)
            val height = bounds.height - heading
            val width = min(bounds.width / cards.size, (height * .92f).roundToInt()).coerceAtLeast(1)
            val edge = pixels(((bounds.width - cards.size * width) / 2).coerceAtLeast(0))
            strip.setViewPadding(R.id.widget_poster_strip, edge, 0, edge, 0)
            strip.removeAllViews(R.id.widget_poster_strip)
            cards.forEachIndexed { index, card ->
                strip.addView(R.id.widget_poster_strip, posterTile(id, kind, options, bounds, card, index, width, height))
            }
            result.addView(R.id.widget_column, strip)
            return result
        }
        val rowHeight = (bounds.height - heading) / cards.size
        cards.forEachIndexed { index, card ->
            val row = makeRow(id, kind, options.normalized(kind), bounds, card, index, rowHeight)
            result.addView(R.id.widget_column, row)
        }
        return result
    }

    private fun pixels(dp: Int) = (density * dp).roundToInt()

    // A host can reinflate RemoteViews at a different display density after saving
    // or refreshing artwork. Keep distances in dp until the host lays out each row.
    private fun RemoteViews.insets(id: Int, left: Int, top: Int, right: Int, bottom: Int) {
        if (Build.VERSION.SDK_INT >= 31) {
            setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, left.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, top.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            setViewLayoutMargin(id, RemoteViews.MARGIN_RIGHT, right.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
            setViewLayoutMargin(id, RemoteViews.MARGIN_BOTTOM, bottom.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
        } else {
            setViewPadding(id, pixels(left), pixels(top), pixels(right), pixels(bottom))
        }
    }

    private suspend fun posterTile(
        id: Int, kind: Kind, options: Options, bounds: Bounds, card: Card, index: Int, width: Int, available: Int
    ): RemoteViews {
        val layout = options.posterShape.layout(kind, index, width, available, bounds.scale)
        val height = layout.height
        val request = mediaRequest(card, kind, options, bounds)
        val bitmap = media.cached(request).second
        val palette = if (options.cover && bitmap != null)
            schemeForAccent(dominantColor(Bitmap.createScaledBitmap(bitmap, 36, 36, true)), dark) else system
        val art = bitmap.takeIf { request.pictures }
        val inverted = index % 2 == 1
        val scale = minOf(density, 1.6f, 760f / max(bounds.width, bounds.height)).coerceAtLeast(.1f)
        val image = Bitmap.createBitmap(max(1, (width * scale).roundToInt()),
            max(1, (height * scale).roundToInt()), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.scale(scale, scale)
        val rect = RectF(2.5f, 0f, width - 2.5f, height.toFloat())
        val seam = rect.bottom - layout.stub
        val mask = Path().apply {
            val radii = with(layout) {
                floatArrayOf(topLeft, topLeft, topRight, topRight, bottomRight, bottomRight, bottomLeft, bottomLeft)
            }
            addRoundRect(rect, radii, Path.Direction.CW)
            if (layout.stub > 0) {
                val cuts = Path().apply {
                    addCircle(rect.left, seam, 6f, Path.Direction.CW)
                    addCircle(rect.right, seam, 6f, Path.Direction.CW)
                }
                op(cuts, Path.Op.DIFFERENCE)
            }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.clipPath(mask)
        canvas.drawColor(if (inverted) palette.tertiaryContainer.toArgb() else palette.primaryContainer.toArgb())
        if (art != null) {
            val zoom = max(rect.width() / art.width, seam / art.height)
            val matrix = Matrix().apply {
                setScale(zoom, zoom)
                postTranslate(rect.centerX() - art.width * zoom / 2, seam / 2 - art.height * zoom / 2)
            }
            canvas.save()
            canvas.clipRect(rect.left, rect.top, rect.right, seam)
            canvas.drawBitmap(art, matrix, paint)
            canvas.restore()
        }
        if (art != null && layout.stub == 0) {
            val shade = min(height * .86f, 128f)
            paint.shader = LinearGradient(0f, height - shade, 0f, height.toFloat(),
                intArrayOf(0x000C0919, 0xC00C0919.toInt(), 0xF50C0919.toInt()),
                floatArrayOf(0f, .56f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(rect, paint)
        }
        val ink = when {
            art != null && layout.stub == 0 -> Color.WHITE
            inverted -> palette.onTertiaryContainer.toArgb()
            else -> palette.onPrimaryContainer.toArgb()
        }
        val short = height < 136
        if (layout.stub > 0) {
            paint.color = ColorUtils.setAlphaComponent(ink, 105)
            paint.strokeWidth = 1f
            paint.pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
            canvas.drawLine(rect.left + 9, seam, rect.right - 9, seam, paint)
        }
        val textScale = bounds.scale.coerceIn(.9f, if (short) 1f else 1.2f)
        val face = card.airingFace()
        val info = when (kind) {
            Kind.Next -> if (short) "${face.day} ${face.time}" else "${face.day} · ${face.episode}"
            Kind.Watch -> card.detail.substringAfter(" · ")
            else -> card.detail
        }
        return RemoteViews(app.packageName, R.layout.widget_poster).apply {
            setImageViewBitmap(R.id.widget_art, image)
            setViewPadding(R.id.widget_row, 0, pixels(layout.top), 0, pixels(layout.bottom))
            insets(R.id.widget_body, 10, 0, 10, layout.captionPadding)
            setTextViewText(R.id.widget_title, card.entry.displayTitle)
            setTextViewText(R.id.widget_sub, info)
            setTextColor(R.id.widget_title, ink)
            setTextColor(R.id.widget_sub, ink)
            setInt(R.id.widget_title, "setMaxLines", if (height >= 177) 2 else 1)
            setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_DIP,
                (if (width >= 138) 16f else 14f) * textScale)
            setTextViewTextSize(R.id.widget_sub, TypedValue.COMPLEX_UNIT_DIP,
                fitTime(info, width - 23f, 12f * textScale))
            if (kind == Kind.Next && !short) {
                setViewVisibility(R.id.widget_time, View.VISIBLE)
                setTextViewText(R.id.widget_time, face.time)
                setTextColor(R.id.widget_time, ink)
                setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP,
                    fitTime(face.time, width - 30f, 18f * textScale))
            }
            val season = card.watchSeasonTarget.takeIf { kind == Kind.Watch }
            setContentDescription(R.id.widget_body, listOfNotNull(card.entry.displayTitle,
                card.time.takeIf { kind == Kind.Next }, card.detail, card.watchStepLabel,
                "打开分集列表".takeIf { season != null }).filter { it.isNotBlank() }.joinToString("，"))
            setOnClickPendingIntent(R.id.widget_body, app.openEntry(card, id, index, season))
            if (card.swapGroup) showSwap(id, card, palette.primary.toArgb(), palette.onPrimary.toArgb())
            if (kind == Kind.Watch && card.next != null) {
                setViewVisibility(R.id.widget_poster_step, View.VISIBLE)
                setInt(R.id.widget_plus_bg, "setColorFilter", palette.primary.toArgb())
                setTextColor(R.id.widget_action, palette.onPrimary.toArgb())
                setTextViewText(R.id.widget_action, "+1")
                val verb = if (card.fillsGap) "确认补看" else "标记已看"
                setContentDescription(R.id.widget_action, "${card.entry.displayTitle}，$verb，第${card.next}集")
                setOnClickPendingIntent(R.id.widget_action, app.widgetAction(id, card, false))
            }
        }
    }

    private suspend fun makeRow(id: Int, kind: Kind, options: Options, bounds: Bounds, source: Card,
                                index: Int, height: Int): RemoteViews {
        val style = options.style(bounds)
        val width = bounds.width
        val small = bounds.compact
        val narrow = width < 240
        val timed = kind == Kind.Watch && small && style == 2
        val split = kind == Kind.Watch && small && style == 0
        val irregular = when (kind) {
            Kind.Watch -> !small && style == 1
            Kind.Next -> !small && style == 0
            Kind.Stack -> style == 0
            else -> false
        }
        val request = mediaRequest(source, kind, options, bounds)
        val (card, bitmap) = media.cached(request)
        val sidePoster = kind == Kind.Shelf && bounds.horizontal
        val circle = kind == Kind.Next && small && style == 1
        val airCard = kind == Kind.Next && small && !circle
        val soft = airCard && style == 0
        val shelfCard = kind == Kind.Shelf && !sidePoster && (!small || style == 0 && request.pictures)
        val feature = airCard || shelfCard
        // Reserve a separate footer only when the remaining artwork has room for the title.
        val footer = if (shelfCard && !narrow && style == 0 && height >= 220 && card.synopsis() != null)
            (height * .27f).roundToInt().coerceIn(72, 116) else 0
        val scheme = if (options.cover && bitmap != null) {
            schemeForAccent(dominantColor(Bitmap.createScaledBitmap(bitmap, 36, 36, true)), dark)
        } else system
        val art = bitmap.takeIf { request.pictures }
        val fullArt = art != null && !sidePoster
        val background = if ((kind == Kind.Next && index == 0) || (options.cover && kind != Kind.Watch))
            scheme.primaryContainer.toArgb() else scheme.surfaceContainerHigh.toArgb()
        val fill = ColorUtils.blendARGB(background, scheme.primary.toArgb(), if (dark) .38f else .27f)
        val ink = if (fullArt || dark) Color.WHITE else Color.BLACK
        val action = kind == Kind.Watch && card.next != null
        val inset = if (irregular && index % 3 == 1) (width * .04f).roundToInt() else 0
        val trailing = if (irregular && index % 3 == 2) (width * .04f).roundToInt() else 0
        val top = if (soft) 16 else if (timed) 18 else if (feature) 0 else 2
        val bottom = if (soft && card.page != null) 10 else if (split) 48 else if (feature) 0 else 2
        val scale = minOf(density, 1.5f, 760f / max(width, bounds.height)).coerceAtLeast(.1f)
        val image = Bitmap.createBitmap(max(1, (width * scale).toInt()), max(1, (height * scale).toInt()), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        canvas.scale(scale, scale)
        val rect = RectF(inset.toFloat(), top.toFloat(), (width - trailing).toFloat(), (height - bottom).toFloat())
        if (circle) {
            val radius = min(width, height) * .5f
            rect.set(width / 2f - radius, height / 2f - radius, width / 2f + radius, height / 2f + radius)
        }
        val silhouette = when {
            kind == Kind.Shelf && small && style == 2 -> petals(rect)
            kind == Kind.Shelf && style == 1 -> ticket(rect)
            circle -> Path().apply { addOval(rect, Path.Direction.CW) }
            soft && card.page != null -> Path().apply {
                addRoundRect(rect, floatArrayOf(38f,38f,20f,20f,42f,42f,24f,24f), Path.Direction.CW)
            }
            timed || irregular || soft -> asymmetric(rect, index)
            else -> Path().apply {
                val r = if (kind == Kind.Watch && !small) rect.height() / 2 else radius
                addRoundRect(rect, r, r, Path.Direction.CW)
            }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.color = background
        canvas.drawPath(silhouette, paint)
        canvas.save()
        canvas.clipPath(silhouette)
        if (card.progress != null) {
            paint.color = fill
            val progress = RectF(rect).apply { right = left + width() * card.progress }
            canvas.drawRoundRect(progress, 19f, 19f, paint)
        }
        val coverWidth = if (sidePoster && art != null) minOf(width * .34f, height * .73f).toInt() else 0
        if (art != null) {
            val target = RectF(rect)
            if (sidePoster) target.right = coverWidth.toFloat()
            if (footer > 0) {
                target.inset(10f, 10f)
                target.bottom = height - footer.toFloat()
                canvas.clipPath(Path().apply { addRoundRect(target, 20f, 20f, Path.Direction.CW) })
            }
            val zoom = max(target.width() / art.width, target.height() / art.height)
            val matrix = Matrix().apply {
                setScale(zoom, zoom)
                postTranslate(target.centerX() - art.width * zoom / 2, target.centerY() - art.height * zoom / 2)
            }
            canvas.clipRect(target)
            canvas.drawBitmap(art, matrix, paint.apply { alpha = 255 })
            if (fullArt) {
                if (feature) {
                    val shade = Paint().apply {
                        shader = LinearGradient(0f, target.top, 0f, target.bottom,
                            intArrayOf(0x160D0A19, 0x280D0A19, 0xBD0D0A19.toInt(), 0xF50D0A19.toInt()),
                            floatArrayOf(0f, .23f, if (request.synopsis && footer == 0) .48f else .67f, 1f),
                            Shader.TileMode.CLAMP)
                    }
                    canvas.drawRect(target, shade)
                } else canvas.drawColor(0xA6000000.toInt())
                if (card.progress != null) {
                    paint.color = ColorUtils.setAlphaComponent(scheme.primaryContainer.toArgb(), 105)
                    canvas.drawRoundRect(RectF(rect).apply { right = left + width() * card.progress }, 18f, 18f, paint)
                }
            }
        }
        canvas.restore()
        if (circle) {
            return circleRow(id, card, bounds, image,
                if (fullArt) Color.WHITE else scheme.onPrimaryContainer.toArgb(),
                scheme.primary.toArgb(), scheme.onPrimary.toArgb())
        }
        if (split) {
            paint.color = scheme.primaryContainer.toArgb()
            canvas.drawRoundRect(0f, height - 45f, width.toFloat(), height.toFloat(), 24f, 24f, paint)
        }
        if (feature) {
            val strongChip = !fullArt && background == scheme.primaryContainer.toArgb()
            val chip = if (strongChip) scheme.primary else scheme.primaryContainer
            val chipInk = if (strongChip) scheme.onPrimary else scheme.onPrimaryContainer
            return featureRow(id, card, bounds, image, airCard, soft, footer, ink,
                scheme.onSurface.toArgb(), chip.toArgb(), chipInk.toArgb())
        }
        val compactAction = action && small
        val layout = when {
            split -> R.layout.widget_row_split
            compactAction || timed -> R.layout.widget_row_bottom
            else -> R.layout.widget_row
        }
        val views = RemoteViews(app.packageName, layout)
        views.setImageViewBitmap(R.id.widget_art, image)
        val title = card.entry.displayTitle
        val episodeDetail = card.episodeLabel(compact = false)
        val detail = when {
            kind == Kind.Next && narrow -> card.time.replace('\n', ' ') + "\n" + episodeDetail
            kind == Kind.Next -> episodeDetail
            else -> card.detail
        }
        val padding = if (small && kind == Kind.Shelf && style == 2) 20 else 12
        val right = if (action && !compactAction) 56 else padding
        val topPadding = when {
            timed -> 38
            card.canSwapWork && coverWidth == 0 -> if (height < 135) 41 else 49
            else -> 1
        }
        val bottomPadding = when {
            split -> 48
            compactAction && height >= 134 -> 43
            compactAction -> 33
            else -> 1
        }
        views.insets(R.id.widget_body, if (card.swapGroup) 55 else padding + inset + coverWidth,
            topPadding, right + trailing, bottomPadding)
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_sub, detail)
        val space = height / bounds.scale
        if (timed && space < 136) {
            views.setTextViewTextSize(R.id.widget_sub, TypedValue.COMPLEX_UNIT_DIP, 11f)
        }
        val synopsis = if (request.synopsis) card.synopsis() else null
        if (synopsis != null && space >= 68) {
            views.setViewVisibility(R.id.widget_synopsis, View.VISIBLE)
            views.setTextViewText(R.id.widget_synopsis, synopsis)
            views.setTextColor(R.id.widget_synopsis, ink)
            val lines = ((space - 52) / 18).toInt().coerceIn(1, 3)
            views.setInt(R.id.widget_synopsis, "setMaxLines", lines)
        }
        if (kind == Kind.Next) {
            val lines = if (space >= 94) 3 else if (space >= 68) 2 else 1
            views.setInt(R.id.widget_sub, "setMaxLines", lines)
            views.setContentDescription(R.id.widget_body, "${card.entry.displayTitle}，${card.time}，$episodeDetail")
        }
        val titleLines = if (space >= 145 && !compactAction && !timed && kind != Kind.Next) 2 else 1
        views.setInt(R.id.widget_title, "setMaxLines", titleLines)
        views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP,
            if (timed && space >= 140) 18f else if (height <= 80 || narrow) 14f else 19f)
        if (timed && space < 136) {
            views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_DIP, 14f)
        }
        if (kind == Kind.Next && !narrow) {
            views.setViewVisibility(R.id.widget_time, View.VISIBLE)
            views.setTextViewText(R.id.widget_time, card.time)
            val timeWidth = (width * .31f).coerceIn(72f, 112f)
            views.setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP,
                fitTime(card.time.substringAfter('\n'), timeWidth, 15f * bounds.scale))
        }
        if (timed) {
            views.setViewVisibility(R.id.widget_badge, View.VISIBLE)
            views.setTextViewText(R.id.widget_badge, card.time)
            views.setTextViewTextSize(R.id.widget_badge, TypedValue.COMPLEX_UNIT_DIP,
                fitTime(card.time, width - 57f, minOf(20f, 16f * bounds.scale)))
            views.setContentDescription(R.id.widget_badge, "上次观看 ${card.time}")
        }
        for (viewId in listOf(R.id.widget_title, R.id.widget_sub, R.id.widget_time, R.id.widget_action)) {
            views.setTextColor(viewId, ink)
        }
        val season = card.watchSeasonTarget.takeIf { kind == Kind.Watch }
        views.setOnClickPendingIntent(R.id.widget_body, app.openEntry(card, id, index, season))
        if (kind == Kind.Watch) {
            val count = card.detail.substringAfter(" · ")
            val available = (width - padding - inset - coverWidth - right - trailing).toFloat()
            val preferredSize = 13f * bounds.scale
            val full = card.watchStepLabel?.let { "${card.detail} · $it" }
            val line = listOfNotNull(full, card.detail).firstOrNull {
                fitTime(it, available, preferredSize) > 10f
            } ?: count
            views.setTextViewText(R.id.widget_sub, line)
            views.setTextViewTextSize(R.id.widget_sub, TypedValue.COMPLEX_UNIT_DIP,
                fitTime(line, available, preferredSize))
            views.setContentDescription(R.id.widget_body, listOfNotNull(card.entry.displayTitle, card.detail,
                card.watchStepLabel, if (season != null) "打开分集列表" else null).joinToString("，"))
        }
        if (split && !action) {
            views.setTextColor(R.id.widget_action, scheme.onPrimaryContainer.toArgb())
            views.setTextViewText(R.id.widget_action, if (season != null) "分集列表" else "查看详情")
            views.setViewVisibility(R.id.widget_action, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.widget_action, app.openEntry(card, id, index, season))
        }
        if (card.canSwapWork || card.swapGroup) {
            views.showSwap(id, card, scheme.primary.toArgb(), scheme.onPrimary.toArgb())
        }
        if (action) {
            views.setViewVisibility(R.id.widget_action, View.VISIBLE)
            if (split) {
                views.setTextColor(R.id.widget_action, scheme.onPrimaryContainer.toArgb())
            } else {
                views.setViewVisibility(R.id.widget_plus_bg, View.VISIBLE)
                views.setInt(R.id.widget_plus_bg, "setColorFilter", scheme.primary.toArgb())
                views.setTextColor(R.id.widget_action, scheme.onPrimary.toArgb())
            }
            views.setTextViewText(R.id.widget_action, if (split) "+1 集" else "+1")
            val verb = if (card.fillsGap) "确认补看" else "标记已看"
            views.setContentDescription(R.id.widget_action, "${card.entry.displayTitle}，$verb，第${card.next}集")
            views.setOnClickPendingIntent(R.id.widget_action, app.widgetAction(id, card, false))
        }
        return views
    }

    private fun RemoteViews.showSwap(id: Int, card: Card, color: Int, ink: Int) {
        setViewVisibility(R.id.widget_swap, View.VISIBLE)
        setInt(R.id.widget_swap_bg, "setColorFilter", color)
        setInt(R.id.widget_swap_icon, "setColorFilter", ink)
        setContentDescription(R.id.widget_swap, if (card.swapGroup) "换一组" else "换一部")
        setOnClickPendingIntent(R.id.widget_swap, app.widgetAction(id, card, true))
    }

    private fun fitTime(time: String, available: Float, preferred: Float): Float {
        val paint = Paint().apply { typeface = Typeface.DEFAULT_BOLD; textSize = 100f }
        return minOf(preferred, available * 96f / paint.measureText(time).coerceAtLeast(1f)).coerceAtLeast(10f)
    }

    private fun RemoteViews.showPage(id: Int, card: Card, color: Int, ink: Int) {
        val page = card.page ?: return
        setViewVisibility(R.id.widget_page, View.VISIBLE)
        setInt(R.id.widget_page_bg, "setColorFilter", color)
        setInt(R.id.widget_page_icon, "setColorFilter", ink)
        setContentDescription(R.id.widget_page,
            "下一条播出，当前第${page.index + 1}条，共${page.count}条")
        setOnClickPendingIntent(R.id.widget_page, app.nextAiring(id, card))
    }

    private fun circleRow(
        id: Int, card: Card, bounds: Bounds, image: Bitmap, ink: Int, chip: Int, chipInk: Int
    ): RemoteViews = RemoteViews(app.packageName, R.layout.widget_circle).apply {
        val face = card.airingFace().copy(day = card.displayDay())
        val diameter = min(bounds.width, bounds.height).toFloat()
        val factor = (diameter / 164f).coerceIn(.66f, 1.2f)
        val textScale = factor * bounds.scale.coerceIn(.9f, 1.15f)
        val innerWidth = diameter * .82f
        val pad = ((bounds.width - innerWidth) / 2f).roundToInt()
        val dx = pixels(((bounds.width - diameter) / 2).roundToInt())
        val dy = pixels(((bounds.height - diameter) / 2).roundToInt())
        setViewPadding(R.id.widget_page_anchor, dx, dy, dx, 0)
        showPage(id, card, chip, chipInk)
        val smallPage = card.page != null && diameter < 148
        insets(R.id.widget_body, pad, if (smallPage) 10 else 0, pad, 0)
        if (smallPage) {
            val side = pixels(4)
            setViewPadding(R.id.widget_badge, side, pixels(2), side, pixels(2))
        }
        setImageViewBitmap(R.id.widget_art, image)
        setInt(R.id.widget_chip_background, "setColorFilter", chip)
        setTextColor(R.id.widget_badge, chipInk)
        setTextViewText(R.id.widget_badge, face.day)
        setTextViewText(R.id.widget_time, face.time)
        setTextViewText(R.id.widget_title, face.title)
        setTextViewText(R.id.widget_sub, face.episode)
        // Leave enough room for the system's localized AM/PM text without wrapping the clock.
        setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP,
            fitTime(face.time, innerWidth, (if (smallPage) 35f else 42f) * factor))
        setTextViewTextSize(R.id.widget_badge, TypedValue.COMPLEX_UNIT_DIP, 11f * textScale)
        setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_DIP, 16f * textScale)
        setTextViewTextSize(R.id.widget_sub, TypedValue.COMPLEX_UNIT_DIP, 12f * textScale)
        for (viewId in listOf(R.id.widget_time, R.id.widget_title, R.id.widget_sub)) setTextColor(viewId, ink)
        setContentDescription(R.id.widget_body,
            "${face.day} ${face.time}，${face.title}，${card.episodeLabel(false)}")
        setOnClickPendingIntent(R.id.widget_body, app.openEntry(card, id, 0))
    }

    private fun featureRow(
        id: Int, card: Card, bounds: Bounds, image: Bitmap, air: Boolean, soft: Boolean, footer: Int,
        ink: Int, surfaceInk: Int, chip: Int, chipInk: Int
    ): RemoteViews = RemoteViews(app.packageName, R.layout.widget_feature).apply {
        val width = bounds.width
        val scale = bounds.scale.coerceAtLeast(1f)
        val inset = if (footer > 0) 19 else if (width < 148) 8 else 12
        val available = (width - 2 * inset).coerceAtLeast(80)
        val compactHeader = available < 132 || scale > 1.2f
        val space = (bounds.height - footer - inset * 2) / scale
        val day = card.time.substringBefore('\n')
        val time = card.time.substringAfter('\n', "待定")
        val subtitle = if (air) card.episodeLabel(compact = true) else card.detail
        val summary = if (air || bounds.compact) null else card.synopsis()
        setImageViewBitmap(R.id.widget_art, image)
        setOnClickPendingIntent(R.id.widget_row, app.openEntry(card, id, 0))
        // RemoteViews can be reapplied to the same layout after a resize.
        setViewVisibility(R.id.widget_footer_text, View.GONE)
        setViewVisibility(R.id.widget_synopsis, View.GONE)
        setInt(R.id.widget_title, "setMaxLines", 1)
        if (soft) {
            val label = card.displayDay()
            insets(R.id.widget_header, 0, 6, 10, 0)
            setViewVisibility(R.id.widget_badge, View.GONE)
            setViewVisibility(R.id.widget_soft_date, View.VISIBLE)
            setTextViewText(R.id.widget_soft_date, label)
            setInt(R.id.widget_chip_background, "setColorFilter", chip)
            setTextColor(R.id.widget_time, chipInk)
            setTextViewText(R.id.widget_time, time)
            val short = bounds.height < 136
            val size = fitTime(time, width - 32f, if (short) 16f else minOf(25f, 22f * scale))
            setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP, size)
            setTextViewTextSize(R.id.widget_soft_date, TypedValue.COMPLEX_UNIT_DIP, if (width < 145) 10f else 11f)
            setContentDescription(R.id.widget_row, "${card.entry.displayTitle}，$label $time，${card.episodeLabel(false)}")
            showPage(id, card, chip, chipInk)
        } else if (air) {
            insets(R.id.widget_header, inset, inset - 2, inset, 0)
            setTextViewText(R.id.widget_badge, day)
            val tight = compactHeader || time.length > 5
            if (tight) {
                setViewPadding(R.id.widget_badge, pixels(4), pixels(4), pixels(4), pixels(4))
                setTextViewTextSize(R.id.widget_badge, TypedValue.COMPLEX_UNIT_DIP, 11f)
            }
            setInt(R.id.widget_chip_background, "setColorFilter", chip)
            setTextColor(R.id.widget_time, chipInk)
            setTextViewText(R.id.widget_time, time)
            val labelWidth = (if (day.contains('/')) 33 else 24) + (if (tight) 8 else 16)
            val size = fitTime(time, available - labelWidth - 19f, minOf(25f, 22f * scale))
            setTextViewTextSize(R.id.widget_time, TypedValue.COMPLEX_UNIT_DIP, size)
            setContentDescription(R.id.widget_row, "${card.entry.displayTitle}，$day $time，${card.episodeLabel(false)}")
        } else {
            setViewVisibility(R.id.widget_header, View.GONE)
            if (card.canSwapWork) showSwap(id, card, chip, chipInk)
            if (footer > 0) {
                setViewVisibility(R.id.widget_footer_text, View.VISIBLE)
                if (Build.VERSION.SDK_INT >= 31) {
                    setViewLayoutHeight(R.id.widget_footer_text, footer.toFloat(), TypedValue.COMPLEX_UNIT_DIP)
                }
                setTextViewText(R.id.widget_footer_text, summary)
                setTextColor(R.id.widget_footer_text, surfaceInk)
                setInt(R.id.widget_footer_text, "setMaxLines", ((footer - 20) / (20 * scale)).toInt().coerceIn(1, 5))
            }
        }
        val paged = soft && card.page != null
        insets(R.id.widget_body, inset + 1, 0, if (paged) 50 else inset + 1,
            if (paged) 21 else if (footer > 0) 0 else inset + 1)
        setTextViewText(R.id.widget_title, card.entry.displayTitle)
        insets(R.id.widget_sub, 0, 4, 0, if (footer > 0) 12 else 0)
        setTextViewText(R.id.widget_sub, subtitle)
        setTextColor(R.id.widget_title, ink)
        setTextColor(R.id.widget_sub, ink)
        val titleSize = if (space < 108) 15f else 18f
        if (soft) {
            val short = bounds.height < 136
            val titleDp = if (short) 13f else if (paged) 16f else 18f
            val textScale = scale.coerceAtMost(if (short) 1f else 1.15f)
            setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_DIP, titleDp * textScale)
            setTextViewTextSize(R.id.widget_sub, TypedValue.COMPLEX_UNIT_DIP, (if (short) 10f else 12f) * textScale)
            if (paged && bounds.height >= 170 && scale <= 1.1f) setInt(R.id.widget_title, "setMaxLines", 2)
        } else setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, titleSize)
        if (space >= (if (bounds.compact) 120 else 175) && !air && (summary == null || footer > 0 || space >= 225)) {
            setInt(R.id.widget_title, "setMaxLines", 2)
        }
        if (summary != null && footer == 0) {
            setViewVisibility(R.id.widget_synopsis, View.VISIBLE)
            setTextColor(R.id.widget_synopsis, ink)
            setTextViewText(R.id.widget_synopsis, summary)
            setInt(R.id.widget_synopsis, "setMaxLines", ((space - 126) / 18).toInt().coerceIn(1, 3))
        }
    }
}

internal fun ticket(rect: RectF) = Path().apply {
    fillType = Path.FillType.EVEN_ODD
    addRoundRect(rect, 22f, 22f, Path.Direction.CW)
    val cutouts = Path()
    for (x in listOf(rect.left, rect.right)) {
        cutouts.addCircle(x, rect.centerY(), 9f, Path.Direction.CW)
    }
    op(cutouts, Path.Op.DIFFERENCE)
}

internal fun asymmetric(rect: RectF, index: Int): Path {
    val corners = when (index % 3) {
        0 -> listOf(40f, 20f, 12f, 26f)
        1 -> listOf(12f, 40f, 26f, 32f)
        else -> listOf(24f, 13f, 44f, 28f)
    }
    return Path().apply {
        addRoundRect(rect, FloatArray(8) { corners[it / 2] }, Path.Direction.CW)
    }
}

internal fun petals(rect: RectF) = Path().apply {
    for (i in 0..160) {
        val angle = i * PI / 80
        val r = .96 + .04 * cos(10 * angle)
        val x = rect.centerX() + (rect.width() * .5 * cos(angle) * r).toFloat()
        val y = rect.centerY() + (rect.height() * .5 * sin(angle) * r).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
