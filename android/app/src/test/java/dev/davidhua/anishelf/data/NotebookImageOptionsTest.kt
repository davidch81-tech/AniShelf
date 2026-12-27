package dev.davidhua.anishelf.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NotebookImageOptionsTest {
    @Test
    fun roundTripPreservesAllChoicesWhileTextOnlyMasksArtwork() {
        val edited = NotebookImageOptions(
            tone = NotebookImageTone.Dark,
            includePoster = false,
            includeLogo = true,
            textOnly = true,
            expressive = true,
            includeEdited = true,
            includeWatched = true,
            watermark = false,
        )
        val restored = decodeNotebookImageOptions(encodeNotebookImageOptions(edited))
        assertEquals(edited, restored)
        assertFalse(restored.showsLogo)
        assertEquals(true, restored.copy(textOnly = false).showsLogo)
    }

    @Test
    fun missingAndMalformedPreferencesFallBackToDefaults() {
        assertEquals(NotebookImageOptions(), decodeNotebookImageOptions(null))
        assertEquals(NotebookImageOptions(), decodeNotebookImageOptions("invalid"))
        assertEquals(NotebookImageOptions(expressive = true), decodeNotebookImageOptions("""{"expressive":true}"""))
    }
}
