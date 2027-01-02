package dev.davidhua.anishelf.widget

import android.app.PendingIntent
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.widget.RemoteViewsService
import kotlinx.coroutines.runBlocking
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.MainActivity
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.data.LibraryNote
import dev.davidhua.anishelf.ui.NotePage
import dev.davidhua.anishelf.data.notebookImagePattern
import dev.davidhua.anishelf.ui.NotebookTool
import dev.davidhua.anishelf.ui.formatNotebookText
import dev.davidhua.anishelf.ui.inferredNotebookDialogue
import dev.davidhua.anishelf.ui.parseNotebookToolLine
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

internal const val EXTRA_NOTE = "widgetNote"

internal suspend fun noteRoute(key: String, exists: suspend (Long, Int, Int) -> Boolean): String? {
    val parts = key.split('/', limit = 4)
    if (parts.size != 3) return null
    val id = parts[0].toLongOrNull() ?: return null
    val season = parts[1].toIntOrNull() ?: return null
    val episode = parts[2].toIntOrNull() ?: return null
    if (id <= 0 || season < 0 || episode < 0 || (episode == 0 && season != 0)) return null
    return if (exists(id, season, episode)) "notebook/$id/$season/$episode" else null
}

internal fun AniShelfApp.openNote(widgetId: Int, note: LibraryNote?): PendingIntent {
    val key = note?.let { "${it.entryId}/${it.seasonNumber}/${it.episodeNumber}" } ?: "all"
    val intent = Intent(this, MainActivity::class.java)
        .setData(Uri.parse("anishelf-widget://notes/$widgetId/$key"))
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra(EXTRA_NOTE, key)
    return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

internal fun noteStamp(time: Long?, now: ZonedDateTime, clock: DateTimeFormatter): String {
    val date = Instant.ofEpochMilli(time?.takeIf { it > 0 } ?: return "").atZone(now.zone)
    return when {
        date.toLocalDate() == now.toLocalDate() -> date.format(clock)
        date.toLocalDate() == now.toLocalDate().minusDays(1) -> "昨天"
        date.year == now.year -> "${date.monthValue}/${date.dayOfMonth}"
        else -> date.toLocalDate().toString()
    }
}

// Bounds refer to a single rendered note, including its two 2 dp outer margins.
internal class NoteLayout(row: Bounds) {
    val scale = row.scale.coerceIn(.9f, minOf(1.45f, (row.height / 50f).coerceAtLeast(1f)))
    private val available = row.height / scale.coerceAtLeast(1f)
    val titleSize = (if (available < 114) 11.5f else 12.5f) * scale
    val bodySize = (if (available < 90) 13f else 14f) * scale
    val footerInset = when {
        available < 58 -> 1
        available < 114 -> 3
        else -> 7
    }
    val gutter = if (row.width < 260 * scale) 10 else 14
    val separateTime = row.width >= 235 * scale
    // Give each line its own equal-height slot. Never expose a partial next line.
    val lines = when {
        available < 72 -> 1
        available < 104 -> 2
        available < 154 -> 3
        else -> 4 + ((available - 154) / 28).toInt()
    }.coerceAtMost(16)
    private val footer = maxOf(16, kotlin.math.ceil(titleSize * 1.4f).toInt()) + 2 * footerInset
    private val pitch = when {
        available < 80 -> 20
        available < 114 -> 23
        else -> 28
    }
    // Budget roughly 1.5 em for CJK glyphs. Adjust only the whitespace,
    // leaving the actual height to TextView for headings and fallback fonts.
    val scrollPadding = ((pitch * scale - bodySize * 1.5f) / 2).coerceIn(1f, 5f)
    val bodyInset = ((row.height - 8 - footer - lines * pitch * scale) / 2)
        .toInt().coerceIn(0, if (available < 90) 6 else 16)
}

internal enum class NoteStyle { BODY, HEADING, QUOTE }
internal data class NotePart(val text: String, val time: String? = null, val style: NoteStyle = NoteStyle.BODY)

private val leadingStamp = Regex("""^((?:\d{1,2}[:：]\s*)?\d{1,4}[:：]\s*[0-5]\d)(?!\d)\s*""")

// Parse the raw lines before stripping markup, including the editor's explicit dialogue opt-out.
internal fun noteParts(source: String): List<NotePart> = buildList {
    var pending: String? = null
    val plain = notebookImagePattern.replace(source, "［插图］")
    for (line in plain.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
        val tool = parseNotebookToolLine(line)
        val heading = line.startsWith("# ")
        val value = when (tool?.tool) {
            NotebookTool.Time -> tool.text
            NotebookTool.Quote -> tool.text
            NotebookTool.Tag -> tool.display
            null -> line.removePrefix("# ")
        }
        val prefix = if (tool?.time == null) leadingStamp.find(value) else null
        val time = tool?.time ?: prefix?.groupValues?.get(1)?.replace('：', ':')?.filterNot { it.isWhitespace() }
        val body = value.drop(prefix?.value?.length ?: 0).trim()
        if (time != null && pending != null) {
            add(NotePart(pending))
            pending = null
        }
        if (body.isEmpty() && time != null) {
            pending = time
            continue
        }
        val style = when {
            heading -> NoteStyle.HEADING
            tool?.tool == NotebookTool.Quote || inferredNotebookDialogue(body) -> NoteStyle.QUOTE
            else -> NoteStyle.BODY
        }
        var text = formatNotebookText(body, unfinishedEnd = true).text.text.trim()
        if (text.isEmpty()) continue
        if (style == NoteStyle.QUOTE && text.first() !in "“「『\"" && text.last() !in "”」』\"") {
            text = "“$text”"
        }
        add(NotePart(text, time ?: pending, style))
        pending = null
    }
    if (pending != null) add(NotePart(pending))
}

private fun NotePart.hasColumn(timed: Boolean) = timed && (style != NoteStyle.HEADING || time != null)

private fun NoteLayout.font(part: NotePart) =
    if (part.style == NoteStyle.HEADING) bodySize + 1.5f * scale else bodySize

// Measure with Android's line breaker so CJK punctuation and mixed scripts wrap as a unit.
private fun NoteLayout.wrap(parts: List<NotePart>, width: Int, density: Float, timed: Boolean): List<NotePart> {
    val result = mutableListOf<NotePart>()
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    for (part in parts) {
        val column = part.hasColumn(timed)
        val content = if (column || part.time == null) part.text else "${part.time}  ${part.text}"
        val dp = width - 8 - 2 * gutter - 12 - (if (column) 57 else 0) - 3
        paint.textSize = font(part) * density
        paint.typeface = if (part.style == NoteStyle.HEADING) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        val layout = StaticLayout.Builder.obtain(content, 0, content.length, paint, (dp * density).toInt().coerceAtLeast(1))
            .setIncludePad(false).build()
        for (i in 0 until layout.lineCount) {
            val text = content.substring(layout.getLineStart(i), layout.getLineEnd(i)).trimEnd()
            result.add(part.copy(text = text, time = part.time.takeIf { i == 0 && column }))
        }
    }
    return result
}

internal fun noteFirstPage(rows: List<NotePart>, limit: Int): List<NotePart> {
    if (rows.size <= limit) return rows
    return rows.take(limit).toMutableList().apply {
        this[lastIndex] = last().copy(text = last().text.trimEnd().removeSuffix("…") + "…")
    }
}

private data class NoteSlot(val root: Int, val bg: Int, val paper: Int, val lines: Int, val list: Int, val footer: Int)
private val slots = listOf(
    NoteSlot(R.id.first_note_row, R.id.first_note_background, R.id.first_note_paper,
        R.id.first_note_lines, R.id.first_note_scroll, R.id.first_note_footer_slot),
    NoteSlot(R.id.second_note_row, R.id.second_note_background, R.id.second_note_paper,
        R.id.second_note_lines, R.id.second_note_scroll, R.id.second_note_footer_slot)
)

internal fun AniShelfApp.noteCards(
    id: Int, notes: List<LibraryNote>, bounds: Bounds, colors: ColorScheme, preview: Boolean
) = RemoteViews(packageName, R.layout.widget_note).apply {
    val row = bounds.copy(height = bounds.height / notes.size)
    slots.forEachIndexed { index, slot ->
        val note = notes.getOrNull(index)
        setViewVisibility(slot.root, if (note == null) View.GONE else View.VISIBLE)
        removeAllViews(slot.footer)
        removeAllViews(slot.lines)
        if (note != null) {
            val link = openNote(id, note)
            val footer = noteFooter(note, row, colors, index == 0)
            footer.setOnClickPendingIntent(R.id.note_footer, link)
            addView(slot.footer, footer)
            setOnClickPendingIntent(slot.root, link)
            val paper = colors.surfaceContainerLowest.toArgb()
            val accent = (if (index == 0) colors.primary else colors.secondary).toArgb()
            setInt(slot.bg, "setColorFilter", noteBackground(colors, index == 0))
            setInt(slot.paper, "setColorFilter", paper)
            val body = NoteRows(this@noteCards, note.text, row, paper, colors.onSurface.toArgb(), accent)
            val scroll = !preview && body.rows.size > body.layout.lines
            setViewVisibility(slot.list, if (scroll) View.VISIBLE else View.GONE)
            setViewVisibility(slot.lines, if (scroll) View.GONE else View.VISIBLE)
            val x = body.px(body.layout.gutter)
            val y = body.px(body.layout.bodyInset)
            setViewPadding(if (scroll) slot.list else slot.lines, x, y, x, y)
            if (scroll) {
                setPendingIntentTemplate(slot.list, link)
                body.attach(this, id, slot.list, note)
            } else {
                val visible = noteFirstPage(body.rows, body.layout.lines)
                repeat(body.layout.lines) { i ->
                    addView(slot.lines, body.line(visible.getOrNull(i) ?: NotePart(""), false))
                }
            }
        }
    }
}

private fun noteBackground(colors: ColorScheme, latest: Boolean): Int {
    val accent = if (latest) colors.primary else colors.secondary
    return ColorUtils.blendARGB(colors.surfaceContainerHigh.toArgb(), accent.toArgb(), if (latest) .17f else .08f)
}

private fun AniShelfApp.noteFooter(
    note: LibraryNote, bounds: Bounds, colors: ColorScheme, latest: Boolean
) = RemoteViews(packageName, R.layout.widget_note_footer).apply {
    val layout = NoteLayout(bounds)
    val accent = if (latest) colors.primary else colors.secondary
    val bg = noteBackground(colors, latest)
    val secondaryInk = colors.onSurfaceVariant.toArgb().takeIf {
        ColorUtils.calculateContrast(it, bg) >= 4.5
    } ?: colors.onSurface.toArgb()
    val slim = bounds.width < 290 * layout.scale
    fun px(dp: Int) = (resources.displayMetrics.density * dp).roundToInt()
    val footerPad = px(layout.footerInset)
    setInt(R.id.note_disc, "setColorFilter", accent.toArgb())
    setInt(R.id.note_pen, "setColorFilter", (if (latest) colors.onPrimary else colors.onSecondary).toArgb())
    setViewPadding(R.id.note_footer, px(16), footerPad, px(17), footerPad)
    setTextViewText(R.id.note_title, note.displayTitle)
    val label = NotePage(note.seasonNumber, note.episodeNumber).label
    setTextViewText(R.id.note_page, if (slim) label.substringAfter(" · ") else label)
    val stamp = noteStamp(note.editedAt, ZonedDateTime.now(), container.clock.value.time)
    setTextViewText(R.id.note_time, stamp)
    setViewVisibility(R.id.note_time, if (stamp.isBlank() || bounds.width < 215 * layout.scale) View.GONE else View.VISIBLE)
    fun text(id: Int, size: Float, color: Int) {
        setTextColor(id, color)
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size)
    }
    text(R.id.note_title, layout.titleSize, colors.onSurface.toArgb())
    text(R.id.note_page, 10.5f * layout.scale, secondaryInk)
    text(R.id.note_time, 10.5f * layout.scale, secondaryInk)
}

private class NoteRows(
    private val app: AniShelfApp, text: String, private val bounds: Bounds,
    private val paper: Int, private val ink: Int, private val tint: Int
) {
    val layout = NoteLayout(bounds)
    private val density = app.resources.displayMetrics.density
    private val timed: Boolean
    val rows: List<NotePart>

    init {
        val parts = noteParts(text)
        timed = layout.separateTime && parts.any { it.time != null }
        rows = layout.wrap(parts, bounds.width, density, timed)
    }

    private val quoteInk = if (ColorUtils.calculateContrast(tint, paper) >= 4.5) tint else ink
    private val chip = ColorUtils.blendARGB(paper, tint, .13f)
    private val chipInk = if (ColorUtils.calculateContrast(tint, chip) >= 4.5) tint else ink

    fun px(dp: Int) = (density * dp).roundToInt()

    fun line(part: NotePart, scrolling: Boolean): RemoteViews {
        val heading = part.style == NoteStyle.HEADING
        val quote = part.style == NoteStyle.QUOTE
        val resource = if (scrolling) R.layout.widget_note_scroll_line else R.layout.widget_note_line
        return RemoteViews(app.packageName, resource).apply {
            if (scrolling) {
                // Let the host wrap again if its font is wider than our measured typeface.
                val pad = (layout.scrollPadding * density).roundToInt()
                setViewPadding(R.id.note_excerpt, 0, pad, 0, pad)
                setOnClickFillInIntent(R.id.note_item, Intent())
            }
            val visibility = when {
                !part.hasColumn(timed) -> View.GONE
                part.time == null -> View.INVISIBLE
                else -> View.VISIBLE
            }
            setViewVisibility(R.id.note_clock_slot, visibility)
            setInt(R.id.note_clock_bg, "setColorFilter", chip)
            setTextViewText(R.id.note_clock, part.time.orEmpty())
            setTextColor(R.id.note_clock, chipInk)
            val clockSize = if ((part.time?.length ?: 0) > 5) 9f else 11f * layout.scale.coerceAtMost(1.15f)
            setTextViewTextSize(R.id.note_clock, TypedValue.COMPLEX_UNIT_DIP, clockSize)
            setInt(R.id.note_margin, "setBackgroundColor",
                if (quote || heading) tint else ColorUtils.blendARGB(paper, tint, .21f))
            setInt(R.id.note_rule, "setBackgroundColor", ColorUtils.blendARGB(paper, tint, .12f))
            setViewVisibility(R.id.note_rule, if (heading) View.GONE else View.VISIBLE)
            val value = if (heading) SpannableString(part.text).apply {
                setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else part.text
            setTextViewText(R.id.note_excerpt, value)
            setTextColor(R.id.note_excerpt, if (quote) quoteInk else ink)
            setTextViewTextSize(R.id.note_excerpt, TypedValue.COMPLEX_UNIT_DIP, layout.font(part))
        }
    }

    @Suppress("DEPRECATION")
    fun attach(view: RemoteViews, widgetId: Int, listId: Int, note: LibraryNote) {
        // Bound inline parcels for the two lists together. Older launchers and very
        // long notes request individual lines from the guarded service instead.
        if (Build.VERSION.SDK_INT >= 31 && rows.size <= 80) {
            val items = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(1)
            rows.forEachIndexed { i, part -> items.addItem(i.toLong(), line(part, true)) }
            view.setRemoteAdapter(listId, items.build())
        } else {
            val key = noteAdapterKey(widgetId, listId, note, bounds, paper, ink, tint)
            val intent = Intent(app, NoteRowsService::class.java)
                .setData(Uri.parse("anishelf-widget://lines/$key"))
                .putExtra("entry", note.entryId).putExtra("season", note.seasonNumber)
                .putExtra("episode", note.episodeNumber).putExtra("width", bounds.width)
                .putExtra("height", bounds.height).putExtra("scale", bounds.scale)
                .putExtra("paper", paper).putExtra("ink", ink).putExtra("tint", tint)
            view.setRemoteAdapter(listId, intent)
        }
    }
}

// Extras are ignored when Android compares adapter intents. Include the exact
// page, slot, revision and presentation in the URI, never the note body.
internal fun noteAdapterKey(widgetId: Int, listId: Int, note: LibraryNote, bounds: Bounds,
    paper: Int, ink: Int, tint: Int) = listOf(widgetId, listId, note.entryId, note.seasonNumber,
    note.episodeNumber, note.editedAt, bounds.width, bounds.height, bounds.scale, paper, ink, tint).joinToString("/")

class NoteRowsService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = object : RemoteViewsFactory {
        private var body: NoteRows? = null
        override fun onCreate() = Unit
        override fun onDestroy() { body = null }
        override fun onDataSetChanged() {
            val app = application as AniShelfApp
            val bounds = Bounds(intent.getIntExtra("width", 320), intent.getIntExtra("height", 72),
                intent.getFloatExtra("scale", 1f))
            // Factory callbacks run off the main thread. Match the requested page
            // instead of trusting its rank, which may have changed during binding.
            val note = runBlocking { app.container.db.episodeNoteDao().recentNotes(2) }.firstOrNull {
                it.entryId == intent.getLongExtra("entry", -1L) &&
                    it.seasonNumber == intent.getIntExtra("season", -1) &&
                    it.episodeNumber == intent.getIntExtra("episode", -1)
            }
            body = note?.let { NoteRows(app, it.text, bounds, intent.getIntExtra("paper", 0),
                intent.getIntExtra("ink", 0), intent.getIntExtra("tint", 0)) }
        }
        override fun getCount() = body?.rows?.size ?: 0
        override fun getViewAt(position: Int): RemoteViews? = body?.let { page ->
            page.rows.getOrNull(position)?.let { page.line(it, true) }
        }
        override fun getItemId(position: Int) = position.toLong()
        override fun hasStableIds() = false
        override fun getViewTypeCount() = 1
        override fun getLoadingView(): RemoteViews? = null
    }
}
