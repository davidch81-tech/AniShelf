package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.NotebookImageOptions
import java.nio.file.Files
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class NotebookToolsTest {
    @Test
    fun directEditorRequiresBothTheEntryAndItsInitialNotes() {
        val work = EntryEntity(dedupeKey = "A", title = "A", notes = "已有总评")
        assertFalse(notebookReadyToEdit(null, null))
        assertFalse(notebookReadyToEdit(null, emptyList()))
        assertFalse(notebookReadyToEdit(work, null))
        assertTrue(notebookReadyToEdit(work, emptyList()))
    }

    @Test
    fun closingPreviewRemovesItsFileAndKeepsRecentSharesUntilExpiry() = runBlocking {
        val cache = Files.createTempDirectory("notebook-cache").toFile()
        try {
            val shared = cache.resolve("notebook-share/note-sent.png")
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                withSharePreview(cache) { preview ->
                    preview.parentFile!!.mkdirs()
                    preview.writeText("preview")
                    preview.copyTo(shared)
                    awaitCancellation()
                }
            }
            val preview = cache.resolve("notebook-preview").listFiles()!!.single()
            job.cancelAndJoin()
            assertFalse(preview.exists())
            assertEquals("preview", shared.readText())
            preview.writeText("interrupted")
            val capture = cache.resolve("notebook-camera/note-active.jpg")
            capture.parentFile!!.mkdirs()
            capture.writeText("photo")
            val start = maxOf(capture.lastModified(), shared.lastModified(), preview.lastModified()) + 1000L
            cleanNotebookCache(cache, start)
            assertFalse(preview.exists())
            assertTrue(shared.exists())
            assertTrue(capture.exists())
            cleanNotebookCache(cache, start + 86_400_000L)
            assertFalse(shared.exists())
            assertFalse(capture.exists())
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun textOnlyExportNeverPassesAttachmentIdsOrLabelsToTheRenderer() {
        val id = "0123456789abcdef0123456789abcdef"
        val note = "正文![私人照片](anishelf-image:$id)\n![截图](anishelf-image:$id)\n结尾"
        val options = NotebookImageOptions(textOnly = true, includeLogo = true)
        val plain = notebookShareParts(note, options)
        assertEquals(listOf(NotebookEditorPart(0, "正文［插图］\n［插图］\n结尾")), plain)
        assertEquals(listOf(id, id), notebookShareParts(note, options.copy(textOnly = false)).mapNotNull { it.imageId })
    }

    @Test
    fun sharePhotosAreSampledToFitAndInvalidBoundsAreRejected() {
        assertEquals(8, sharePhotoSize(8000, 8000)!!.sample)
        assertEquals(8, sharePhotoSize(400, 8000)!!.sample)
        assertEquals(16, sharePhotoSize(16384, 1)!!.sample)
        assertEquals(1, sharePhotoSize(200, 300)!!.sample)
        assertNull(sharePhotoSize(0, 200))
        assertNull(sharePhotoSize(16385, 1))
        assertNull(sharePhotoSize(8000, 8001))
    }

    @Test
    fun timedQuotesRoundTripAndReadCleanlyInExcerpts() {
        val quote = notebookToolText(NotebookTool.Quote, "第一句\n第二句", "12:35")!!
        val lines = quote.lines().mapNotNull(::parseNotebookToolLine)
        assertEquals(listOf("第一句", "第二句"), lines.map { it.text })
        assertTrue(lines.all { it.time == "12:35" })
        assertEquals("12:35 · “第一句”\n12:35 · “第二句”", noteExcerpt(quote))
    }

    @Test
    fun validatesTimeAndKeepsTagsSearchable() {
        assertNull(notebookToolText(NotebookTool.Time, "12:60"))
        assertNull(notebookToolText(NotebookTool.Quote, "一句话", "soon"))
        assertNull(notebookToolText(NotebookTool.Tag, "多\n行"))
        assertEquals(NotebookToolLine(NotebookTool.Time, "12:35"),
            parseNotebookToolLine(notebookToolText(NotebookTool.Time, "12:35")!!))
        assertEquals("#镜头语言", noteExcerpt(notebookToolText(NotebookTool.Tag, "镜头语言")!!))
        assertEquals("旧标题\n• 旧列表", noteExcerpt("# 旧标题\n- 旧列表"))
    }

    @Test
    fun existingImagesAndToolsStaySeparateFromEditableBody() {
        val id = "0123456789abcdef0123456789abcdef"
        val text = "# 标题\n![插图](anishelf-image:$id)\n> [12:35] 一句台词\n#[标签]\n正文"
        val parts = notebookEditorParts(text)

        assertEquals(listOf("# 标题", "正文"), parts.filter { it.tool == null && it.imageId == null }.map { it.text })
        assertEquals(id, parts[1].imageId)
        assertEquals("12:35", parts[2].tool?.time)
        assertEquals(NotebookTool.Tag, parts[3].tool?.tool)
        val tag = parts[3]
        val updated = removeNotebookBlock(text, tag.start, tag.start + tag.text.length)
        assertEquals(text.replace("#[标签]\n", ""), updated.text)
        assertEquals(text + "\n@[01:02]\n", appendNotebookBlock(text, "@[01:02]").text)
    }

    @Test
    fun legacyFormattingRendersWithValidCaretOffsets() {
        val text = "# 旧标题\n- **粗体**和*斜体*"
        val rendered = formatNotebookText(text)
        assertEquals("旧标题\n• 粗体和斜体", rendered.text.text)
        assertEquals(2, rendered.offsetMapping.transformedToOriginal(0))
        assertEquals(3, rendered.text.spanStyles.size)
        for (offset in 0..rendered.text.length) {
            val original = rendered.offsetMapping.transformedToOriginal(offset)
            assertEquals(offset, rendered.offsetMapping.originalToTransformed(original))
        }
    }

    @Test
    fun inferredDialogueKeepsOrdinaryEmphasisAndCanBeCleared() {
        val line = "12:35 *等我回来。*"
        assertTrue(inferredNotebookDialogue(line))
        assertTrue(inferredNotebookDialogue("小楠：等我回来。"))
        assertTrue(inferredNotebookDialogue("「等我回来。」"))
        assertFalse(inferredNotebookDialogue("我喜欢这里的*停顿*"))
        assertFalse(inferredNotebookDialogue("12:35 看见庭院"))

        val rendered = formatNotebookText(line)
        assertEquals("▎ 12:35 等我回来。", rendered.text.text)
        assertEquals("12:35 等我回来。", formatNotebookText(line, unfinishedEnd = true).text.text)
        for (offset in 0..rendered.text.length) {
            assertTrue(rendered.offsetMapping.transformedToOriginal(offset) in 0..line.length)
        }

        val cleared = keepNotebookItalic(androidx.compose.ui.text.input.TextFieldValue(line))
        assertFalse(inferredNotebookDialogue(cleared.text))
        assertEquals("12:35 等我回来。", formatNotebookText(cleared.text).text.text)
    }

    @Test
    fun formattingUsesTheSelectionAndPreservesOtherParagraphs() {
        val value = androidx.compose.ui.text.input.TextFieldValue("开场\n正文", androidx.compose.ui.text.TextRange(3, 5))
        val bold = toggleNotebookEmphasis(value, "**")
        assertEquals("开场\n**正文**", bold.text)
        assertEquals(value, toggleNotebookEmphasis(bold, "**"))
        assertEquals("开场\n# 正文", setNotebookParagraphPrefix(value, "# ").text)
        assertEquals("开场\n- 正文", setNotebookParagraphPrefix(value, "- ").text)
    }

    @Test
    fun imageInsertionPreservesFollowingParagraphAndCursor() {
        val id = "0123456789abcdef0123456789abcdef"
        val image = "![插图](anishelf-image:$id)"
        val draft = androidx.compose.ui.text.input.TextFieldValue("上文\n下文", androidx.compose.ui.text.TextRange(1))
        val updated = insertNotebookBlock(draft, image)
        assertEquals("上文\n$image\n下文", updated.text)
        assertEquals(updated.text.indexOf("下文"), updated.selection.start)
        assertEquals(id, notebookEditorParts(updated.text, splitTools = false)[1].imageId)
    }
}
