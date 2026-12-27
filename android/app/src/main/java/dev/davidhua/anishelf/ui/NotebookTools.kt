package dev.davidhua.anishelf.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.unit.sp
import dev.davidhua.anishelf.data.notebookImagePattern
import androidx.compose.ui.unit.dp

internal enum class NotebookTool(val label: String) {
    Quote("台词"), Time("时间点"), Tag("标签")
}

private val noteTime = Regex("""[0-9]{1,4}:[0-5][0-9]""")
private val timeLine = Regex("""@\[([0-9]{1,4}:[0-5][0-9])]""")
private val quoteTime = Regex("""^\[([0-9]{1,4}:[0-5][0-9])] (.+)$""")
private val tagLine = Regex("""#\[([^\[\]]{1,40})]""")

internal data class NotebookToolLine(val tool: NotebookTool, val text: String, val time: String? = null) {
    val display: String get() = when (tool) {
        NotebookTool.Quote -> listOfNotNull(time, "“$text”").joinToString(" · ")
        NotebookTool.Time -> text
        NotebookTool.Tag -> "#$text"
    }
}

internal fun parseNotebookToolLine(line: String): NotebookToolLine? {
    timeLine.matchEntire(line)?.let { return NotebookToolLine(NotebookTool.Time, it.groupValues[1]) }
    tagLine.matchEntire(line)?.let { return NotebookToolLine(NotebookTool.Tag, it.groupValues[1]) }
    val quote = line.removePrefix("> ")
    if (quote == line || quote.isBlank()) return null
    val timed = quoteTime.matchEntire(quote)
    return NotebookToolLine(NotebookTool.Quote, timed?.groupValues?.get(2) ?: quote, timed?.groupValues?.get(1))
}

internal fun notebookToolText(tool: NotebookTool, input: String, timestamp: String = ""): String? {
    val value = input.trim()
    val time = timestamp.trim()
    return when (tool) {
        NotebookTool.Quote -> value.takeIf { it.isNotEmpty() && (time.isEmpty() || noteTime.matches(time)) }
            ?.lines()?.joinToString("\n") { line ->
                if (line.isBlank()) "" else if (time.isEmpty()) "> $line" else "> [$time] $line"
            }
        NotebookTool.Time -> value.takeIf(noteTime::matches)?.let { "@[$it]" }
        NotebookTool.Tag -> value.takeIf { tagLine.matches("#[$it]") && '\n' !in it && '\r' !in it }?.let { "#[$it]" }
    }
}

internal data class NotebookEditorPart(
    val start: Int,
    val text: String,
    val tool: NotebookToolLine? = null,
    val imageId: String? = null,
    val imageLabel: String = "",
)

private val nonEmptyNoteLine = Regex("""(?m)^[^\r\n]+""")

internal fun notebookEditorParts(text: String, splitTools: Boolean = true): List<NotebookEditorPart> = buildList {
    val images = notebookImagePattern.findAll(text).map {
        NotebookEditorPart(it.range.first, it.value, imageId = it.groupValues[2], imageLabel = it.groupValues[1])
    }.toList()
    val tools = nonEmptyNoteLine.findAll(text).mapNotNull {
        val tool = parseNotebookToolLine(it.value) ?: return@mapNotNull null
        NotebookEditorPart(it.range.first, it.value, tool = tool)
    }.filter { tool ->
        images.none { image -> image.start in tool.start until tool.start + tool.text.length }
    }
    var cursor = 0
    for (block in (images + if (splitTools) tools.toList() else emptyList()).sortedBy { it.start }) {
        // Keep the delimiter outside the editable body so deleting body text cannot merge two blocks.
        val end = if (block.start > cursor && text[block.start - 1] == '\n') block.start - 1 else block.start
        if (block.start > cursor) add(NotebookEditorPart(cursor, text.substring(cursor, end)))
        add(block)
        cursor = block.start + block.text.length
        if (text.getOrNull(cursor) == '\n') cursor++
    }
    add(NotebookEditorPart(cursor, text.substring(cursor)))
}

internal fun replaceNotebookPart(text: String, start: Int, end: Int, replacement: String): TextFieldValue =
    TextFieldValue(text.replaceRange(start, end, replacement), TextRange(start + replacement.length))

internal fun appendNotebookBlock(text: String, block: String): TextFieldValue {
    val delimiter = if (text.isEmpty() || text.endsWith('\n')) "" else "\n"
    return TextFieldValue(text + delimiter + block + "\n")
}

internal fun insertNotebookBlock(value: TextFieldValue, block: String): TextFieldValue {
    val end = value.text.indexOf('\n', value.selection.max).let { if (it == -1) value.text.length else it }
    if (end == value.text.length) {
        val appended = appendNotebookBlock(value.text, block)
        return appended.copy(selection = TextRange(appended.text.length))
    }
    val start = end + 1
    return replaceNotebookPart(value.text, start, start, "$block\n")
}

internal fun removeNotebookBlock(text: String, start: Int, end: Int): TextFieldValue {
    val after = if (text.getOrNull(end) == '\n') end + 1 else end
    return replaceNotebookPart(text, start, after, "")
}

@Composable
internal fun NotebookBodyField(
    part: NotebookEditorPart,
    value: TextFieldValue,
    enabled: Boolean,
    sourceMode: Boolean = false,
    placeholder: String,
    onChange: (TextFieldValue) -> Unit,
) {
    fun TextRange.relative(): TextRange = TextRange(
        (start - part.start).coerceIn(0, part.text.length),
        (end - part.start).coerceIn(0, part.text.length),
    )
    val composition = value.composition?.takeIf {
        it.min >= part.start && it.max <= part.start + part.text.length
    }
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val unfinishedEnd = focused && value.selection.collapsed && value.selection.end == part.start + part.text.length
    TextField(
        value = TextFieldValue(part.text, value.selection.relative(), composition?.relative()),
        onValueChange = onChange,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        visualTransformation = if (sourceMode) androidx.compose.ui.text.input.VisualTransformation.None else
            androidx.compose.ui.text.input.VisualTransformation {
                formatNotebookText(it.text, colors.primary, colors.secondaryContainer, composition?.relative(), unfinishedEnd)
            },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
        ),
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.bodyLarge,
        placeholder = { Text(placeholder) },
    )
}

internal const val plainItalic = "<!-- anishelf:plain-italic -->"
private val leadingTime = Regex("""^([0-9]{1,4}[:：][0-5][0-9])(?=\s|$)""")
private val dialogueEmphasis = Regex("""\*([^*]+)\*|_([^_]+)_""")
private val spokenLine = Regex("""\p{L}[\p{L}\p{N}·]{0,7}(?:：\s*|:\s+)\S.*""")
private val inlineTag = Regex("""(?<![\p{L}\p{N}#])#[\p{L}\p{N}_-]{1,40}""")

internal fun inferredNotebookDialogue(line: String): Boolean {
    if (plainItalic in line) return false
    val body = line.drop(leadingTime.find(line)?.value?.length ?: 0).trim()
    return dialogueEmphasis.matches(body) || spokenLine.matches(body) ||
        listOf("“”", "「」", "『』", "\"\"").any { pair ->
            body.length > 2 && body.first() == pair.first() && body.last() == pair.last()
        }
}

internal fun notebookParagraphRange(value: TextFieldValue): IntRange {
    val start = value.text.lastIndexOf('\n', value.selection.min - 1) + 1
    val last = if (value.selection.collapsed) value.selection.max else value.selection.max - 1
    val end = value.text.indexOf('\n', last).takeIf { it >= 0 } ?: value.text.length
    return start until end
}

internal fun setNotebookParagraphPrefix(value: TextFieldValue, prefix: String): TextFieldValue {
    val range = notebookParagraphRange(value)
    val paragraph = value.text.substring(range.first, range.last + 1)
    val updated = paragraph.lines().joinToString("\n") { line ->
        val existing = listOf("# ", "- ", "> ").firstOrNull { line.startsWith(it) }.orEmpty()
        val body = line.removePrefix(existing).removeSuffix(plainItalic)
        (if (existing == prefix) "" else prefix) + body
    }
    return replaceNotebookPart(value.text, range.first, range.last + 1, updated)
}

internal fun keepNotebookItalic(value: TextFieldValue): TextFieldValue {
    val range = notebookParagraphRange(value)
    val line = value.text.substring(range.first, range.last + 1)
    return if (inferredNotebookDialogue(line) && !line.startsWith("> ")) {
        replaceNotebookPart(value.text, range.first, range.last + 1, line + plainItalic)
    } else value
}

internal fun toggleNotebookEmphasis(value: TextFieldValue, marker: String): TextFieldValue {
    val start = value.selection.min
    val end = value.selection.max
    if (start >= marker.length && value.text.substring(start - marker.length, start) == marker &&
        value.text.startsWith(marker, end)) {
        val body = value.text.substring(start, end)
        return replaceNotebookPart(value.text, start - marker.length, end + marker.length, body)
            .copy(selection = TextRange(start - marker.length, end - marker.length))
    }
    val body = value.text.substring(start, end)
    val wrapped = body.lines().joinToString("\n") { if (it.isEmpty()) it else marker + it + marker }
    val replacement = if (body.isEmpty()) marker + marker else wrapped
    return replaceNotebookPart(value.text, start, end, replacement)
        .copy(selection = TextRange(start + marker.length, start + replacement.length - marker.length))
}

private val notebookLinePrefix = Regex("""(?m)^(# |- )""")
private val notebookEmphasis = Regex("""(\*\*)([^*\r\n]+)(\*\*)|(\*)([^*\r\n]+)(\*)|(_)([^_\r\n]+)(_)""")

// Apply presentation without changing the saved document or its selection offsets.
internal fun formatNotebookText(
    source: String,
    accent: Color = Color.Unspecified,
    accentBackground: Color = Color.Unspecified,
    composing: TextRange? = null,
    unfinishedEnd: Boolean = false,
): TransformedText {
    val omitted = BooleanArray(source.length)
    val opening = BooleanArray(source.length)
    val bullets = mutableSetOf<Int>()
    val quoteBars = mutableSetOf<Int>()
    val styles = mutableListOf<Pair<IntRange, SpanStyle>>()
    fun hide(range: IntRange, opens: Boolean = false) {
        range.forEach {
            omitted[it] = true
            opening[it] = opens
        }
    }
    for (prefix in notebookLinePrefix.findAll(source)) {
        if (prefix.value == "- ") {
            bullets.add(prefix.range.first)
        } else {
            hide(prefix.range, opens = true)
            val start = prefix.range.last + 1
            val end = source.indexOf('\n', start).takeIf { it >= 0 } ?: source.length
            styles.add((start until end) to SpanStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp))
        }
    }
    for (emphasis in notebookEmphasis.findAll(source)) {
        if (composing != null && emphasis.range.first < composing.max && emphasis.range.last >= composing.min) continue
        val bold = emphasis.groups[1] != null
        val marker = if (bold) 1 else if (emphasis.groups[4] != null) 4 else 7
        hide(requireNotNull(emphasis.groups[marker]).range, opens = true)
        hide(requireNotNull(emphasis.groups[marker + 2]).range)
        styles.add(requireNotNull(emphasis.groups[marker + 1]).range to
            if (bold) SpanStyle(fontWeight = FontWeight.Bold) else SpanStyle(fontStyle = FontStyle.Italic))
    }
    var lineStart = 0
    for (line in source.split('\n')) {
        val start = lineStart
        val end = start + line.length
        lineStart = end + 1
        val legacy = parseNotebookToolLine(line)
        val optOut = line.indexOf(plainItalic)
        if (optOut >= 0) hide((start + optOut) until (start + optOut + plainItalic.length))
        if (composing != null && composing.min <= end && composing.max >= start) continue
        if (legacy != null) {
            when (legacy.tool) {
                NotebookTool.Quote -> {
                    quoteBars.add(start)
                    hide(start until start + 2, opens = true)
                    styles.add((start + 2 until end) to SpanStyle(color = accent, fontStyle = FontStyle.Italic))
                }
                NotebookTool.Time, NotebookTool.Tag -> {
                    hide((start + 1)..(start + 1), opens = true)
                    if (legacy.tool == NotebookTool.Time) hide(start..start, opens = true)
                    hide((end - 1) until end)
                    styles.add((start until end) to SpanStyle(color = accent, background = accentBackground))
                }
            }
            continue
        }
        if (unfinishedEnd && end == source.length) continue
        if (inferredNotebookDialogue(line)) {
            quoteBars.add(start)
            styles.add((start until end) to SpanStyle(color = accent, fontStyle = FontStyle.Italic))
        }
        leadingTime.find(line)?.let {
            styles.add((start until start + it.value.length) to SpanStyle(color = accent, background = accentBackground,
                fontStyle = FontStyle.Normal, fontWeight = FontWeight.Medium))
        }
        inlineTag.findAll(line).forEach {
            styles.add((start + it.range.first..start + it.range.last) to SpanStyle(color = accent, background = accentBackground))
        }
    }
    val rendered = AnnotatedString.Builder()
    val forward = IntArray(source.length + 1)
    val reverse = mutableListOf(0)
    source.forEachIndexed { index, char ->
        if (index in quoteBars) {
            val start = rendered.length
            rendered.append("▎ ")
            rendered.addStyle(SpanStyle(color = accent), start, rendered.length)
            repeat(rendered.length - start) { reverse.add(index) }
            forward[index] = rendered.length
        }
        if (omitted[index]) {
            if (opening[index]) reverse[rendered.length] = index + 1
        } else {
            rendered.append(if (index in bullets) '•' else char)
            reverse.add(index + 1)
        }
        forward[index + 1] = rendered.length
    }
    for ((range, style) in styles) {
        val start = forward[range.first]
        val end = forward[range.last + 1]
        if (start < end) rendered.addStyle(style, start, end)
    }
    return TransformedText(rendered.toAnnotatedString(), object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int = forward[offset]
        override fun transformedToOriginal(offset: Int): Int = reverse[offset]
    })
}

@Composable
internal fun NotebookToolPreview(line: NotebookToolLine) {
    val colors = MaterialTheme.colorScheme
    val quote = line.tool == NotebookTool.Quote
    Surface(
        modifier = Modifier.padding(vertical = 3.dp).then(if (quote) Modifier.fillMaxWidth() else Modifier),
        shape = RoundedCornerShape(12.dp),
        color = if (quote) colors.surfaceContainerHigh else colors.secondaryContainer,
        contentColor = if (quote) colors.onSurface else colors.onSecondaryContainer,
    ) {
        Text(
            text = if (line.tool == NotebookTool.Time) "时间点 · ${line.display}" else line.display,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = if (quote) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.labelLarge,
        )
    }
}
