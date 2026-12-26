package dev.davidhua.anishelf.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFileExportTest {
    private val sample = AniShelfExport(entries = listOf(
        ExportEntry(title = "动画 & \"剧场版\"", score = 3.5, notes = "=1+1\n附注"),
    ))

    @Test
    fun csvQuotesMultilineNotesAndProtectsFormulaLikeText() {
        val output = ByteArrayOutputStream()
        LibraryFileExport.write(LibraryExportFormat.Csv, sample, output)
        val csv = output.toString("UTF-8")
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"动画 & \"\"剧场版\"\"\""))
        assertTrue(csv.contains("\"'=1+1\n附注\""))
    }

    @Test
    fun excelWritesReadableXmlWithNumericRatingAndLiteralNote() {
        val output = ByteArrayOutputStream()
        LibraryFileExport.write(LibraryExportFormat.Excel, sample, output)
        val parts = ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
            buildMap {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    put(entry.name, zip.readBytes())
                }
            }
        }
        assertEquals(5, parts.size)
        val sheet = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(
            ByteArrayInputStream(parts.getValue("xl/worksheets/sheet1.xml")),
        )
        assertEquals("3.5", sheet.getElementsByTagName("v").item(0).textContent)
        assertEquals(0, sheet.getElementsByTagName("f").length)
        assertTrue(sheet.documentElement.textContent.contains("动画 & \"剧场版\""))
    }

    @Test
    fun fantasyLabelNormalizesOlderCachedSpelling() {
        val entry = EntryEntity(
            dedupeKey = "sample", title = "Test",
            genresJson = """["SciFi and Fanstsy","Sci-Fi & Fantasy","动作"]""",
        )
        assertEquals(listOf("奇幻&科幻", "动作"), MetadataCodec.genres(entry))
    }
}
