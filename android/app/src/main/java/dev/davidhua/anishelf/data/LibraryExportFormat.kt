package dev.davidhua.anishelf.data

import java.io.OutputStream
import java.io.OutputStreamWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal enum class LibraryExportFormat(val label: String, val extension: String, val mime: String) {
    AppleBackup("Apple 备份", "mallib", "application/x-anishelf-library"),
    JsonFile("JSON 备份", "json", "application/json"),
    Text("纯文本", "txt", "text/plain"),
    Csv("CSV", "csv", "text/csv"),
    Tsv("TSV", "tsv", "text/tab-separated-values"),
    Excel("Excel", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
}

internal object LibraryFileExport {
    private val json = Json { encodeDefaults = true; prettyPrint = true }
    private val headings = listOf(
        "片名", "所属剧集", "年份", "类型", "季", "观看状态", "已看集数", "评分（5 分制）", "收藏",
        "分类", "开始观看", "完成观看", "总笔记", "分集笔记",
    )

    fun write(format: LibraryExportFormat, library: AniShelfExport, stream: OutputStream) {
        when (format) {
            LibraryExportFormat.AppleBackup -> error("Apple 备份使用 SwiftData 导出")
            LibraryExportFormat.JsonFile -> stream.write(json.encodeToString(library).encodeToByteArray())
            LibraryExportFormat.Text -> stream.bufferedWriter().use { writer ->
                library.entries.forEach { entry ->
                    writer.appendLine(entry.title)
                    headings.zip(entry.cells()).drop(1).filter { it.second.isNotBlank() }.forEach { (name, value) ->
                        writer.appendLine("$name  $value")
                    }
                    writer.newLine()
                }
            }
            LibraryExportFormat.Csv, LibraryExportFormat.Tsv -> stream.bufferedWriter().use { writer ->
                val separator = if (format == LibraryExportFormat.Csv) "," else "\t"
                writer.write("\uFEFF")
                (sequenceOf(headings) + library.entries.asSequence().map { it.cells() }).forEach { row ->
                    writer.write(row.joinToString(separator, transform = ::quoteCell))
                    writer.write("\r\n")
                }
            }
            LibraryExportFormat.Excel -> writeWorkbook(library, stream)
        }
    }

    private fun ExportEntry.cells(): List<String> = listOf(
        title, parentSeriesTitle.orEmpty(), releaseYear?.toString().orEmpty(),
        when (animeType) { "movie" -> "电影"; "season" -> "单季"; else -> "剧集" },
        seasonNumber?.toString().orEmpty(), WatchStatus.from(watchStatus).label,
        seasonWatches()[seasonNumber ?: 1]?.count?.toString().orEmpty(), score?.toString().orEmpty(), if (favorite) "是" else "",
        categoryNames.joinToString("、"), dateStarted.orEmpty(), dateFinished.orEmpty(), notes.orEmpty(),
        episodeNotes.joinToString("\n") { "S${it.anchor.seasonNumber}E${it.anchor.episodeNumber} ${it.text}" },
    )

    private fun quoteCell(value: String): String {
        val first = value.trimStart().firstOrNull()
        val safe = if (first != null && first in "=+-@") "'$value" else value
        return "\"${safe.replace("\"", "\"\"")}\""
    }

    private fun writeWorkbook(library: AniShelfExport, stream: OutputStream) {
        ZipOutputStream(stream).use { zip ->
            fun part(name: String, payload: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(payload.encodeToByteArray())
                zip.closeEntry()
            }
            part("[Content_Types].xml", """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                <Default Extension="xml" ContentType="application/xml"/>
                <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>""".trimIndent())
            part("_rels/.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>""".trimIndent())
            part("xl/workbook.xml", """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                <sheets><sheet name="AniShelf" sheetId="1" r:id="rId1"/></sheets></workbook>""".trimIndent())
            part("xl/_rels/workbook.xml.rels", """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                </Relationships>""".trimIndent())
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val writer = OutputStreamWriter(zip, Charsets.UTF_8).buffered()
            writer.write("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            (sequenceOf(headings) + library.entries.asSequence().map { it.cells() }).forEachIndexed { index, row ->
                val number = index + 1
                writer.write("<row r=\"$number\">")
                row.forEachIndexed { column, cell ->
                    val address = "${'A' + column}$number"
                    val numberCell = index > 0 && column in setOf(2, 4, 6, 7) && cell.toDoubleOrNull()?.isFinite() == true
                    if (numberCell) {
                        writer.write("<c r=\"$address\"><v>$cell</v></c>")
                    } else {
                        writer.write("<c r=\"$address\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlCell(cell)}</t></is></c>")
                    }
                }
                writer.write("</row>")
            }
            writer.write("</sheetData></worksheet>")
            writer.flush()
            zip.closeEntry()
        }
    }

    private fun xmlCell(value: String): String = buildString {
        value.take(32767).forEach { char ->
            when (char) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '\t', '\r', '\n' -> append(char)
                else -> if (char >= ' ' && char != '\uFFFE' && char != '\uFFFF') append(char)
            }
        }
    }
}
