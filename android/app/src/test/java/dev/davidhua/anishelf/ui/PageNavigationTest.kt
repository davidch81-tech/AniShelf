package dev.davidhua.anishelf.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageNavigationTest {
    @Test
    fun keepsSeparateRowsWhenSideActionsWouldCrowdTheTabs() {
        assertTrue(stackFloatingActions(303))
        assertFalse(stackFloatingActions(304))
    }

    @Test
    fun expandsTheSelectedLabelWhenWidthAndFontScalePermit() {
        assertFalse(expandFloatingTab(379, 1f))
        assertFalse(expandFloatingTab(400, 1.5f))
        assertTrue(expandFloatingTab(380, 1f))
    }
}
