package dev.davidhua.anishelf.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TmdbNotebookLogoTest {
    @Test
    fun chineseScriptRanksOverRegionAndOtherScriptIsAccepted() {
        val traditional = TmdbLogo("/traditional.png", "zh", "HK")
        val simplified = TmdbLogo("/simplified.png", "zh-Hans", "CN")
        val candidates = listOf(traditional, simplified)
        assertEquals(simplified, selectNotebookLogo(candidates, "zh-SG", "ja"))
        assertEquals(traditional, selectNotebookLogo(candidates, "zh-Hant-TW", "ja"))
        assertEquals(traditional, selectNotebookLogo(listOf(traditional), "zh-CN", "ja"))
        assertEquals(simplified, selectNotebookLogo(listOf(simplified), "zh-TW", "ja"))
    }

    @Test
    fun unknownChineseScriptStillMatchesAndOriginalLanguagePrecedesNeutral() {
        val genericChinese = TmdbLogo("/zh.png", "zh")
        val japanese = TmdbLogo("/ja.png", "ja")
        val neutral = TmdbLogo("/neutral.png", null)
        assertEquals(genericChinese, selectNotebookLogo(listOf(japanese, genericChinese), "zh-TW", "ja"))
        assertEquals(japanese, selectNotebookLogo(listOf(neutral, japanese), "zh-CN", "ja"))
        assertNull(selectNotebookLogo(listOf(japanese), "zh-CN", "ko"))
    }
}
