package dev.davidhua.anishelf.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChoiceLayoutTest {
    @Test
    fun fourOptionsWrapInPairsWhenOnlyThreeFit() {
        assertEquals(4, choiceColumnCount(4, availablePx = 320, minimumPx = 80))
        assertEquals(2, choiceColumnCount(4, availablePx = 319, minimumPx = 80))
        assertEquals(3, choiceColumnCount(3, availablePx = 319, minimumPx = 80))
    }

    @Test
    fun oversizedLabelStillGetsOneColumn() {
        assertEquals(1, choiceColumnCount(4, availablePx = 128, minimumPx = 160))
    }
}
