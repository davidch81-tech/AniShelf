package dev.davidhua.anishelf.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotebookHeadingTest {
    @Test
    fun togglingTheCurrentLinePreservesOtherLinesAndSelection() {
        val body = TextFieldValue("第一行\n第二行\n第三行", TextRange(5, 7))
        val title = setNotebookHeading(body, true)
        assertEquals("第一行\n# 第二行\n第三行", title.text)
        assertEquals(TextRange(7, 9), title.selection)
        assertTrue(notebookHeadingAtCursor(title))
        assertEquals(body, setNotebookHeading(title, false))
    }
}
