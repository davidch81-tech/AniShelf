package dev.davidhua.anishelf.ui

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import org.junit.Assert.*
import org.junit.Test

class StarRatingTest {
    @Test
    fun horizontalKeysStepHalfAStarAndLeaveFocusNavigationAvailable() {
        assertEquals(0.5f, ratingKeyDelta(Key.DirectionRight, rtl = false))
        assertEquals(-0.5f, ratingKeyDelta(Key.DirectionLeft, rtl = false))
        assertEquals(-0.5f, ratingKeyDelta(Key.DirectionRight, rtl = true))
        assertEquals(0.5f, ratingKeyDelta(Key.DirectionLeft, rtl = true))
        assertNull(ratingKeyDelta(Key.DirectionDown, rtl = false))
        assertNull(ratingKeyDelta(Key.Tab, rtl = false))
    }

    @Test
    fun tenTapZonesFollowTheVisualDirection() {
        for (step in 1..10) {
            val x = (step - 0.5f) / 10
            assertEquals(step.toDouble(), scoreAtPosition(x, false), 0.0)
            assertEquals(step.toDouble(), scoreAtPosition(1 - x, true), 0.0)
        }
        assertEquals(1.0, scoreAtPosition(0f, false), 0.0)
        assertEquals(10.0, scoreAtPosition(1f, false), 0.0)
    }

    @Test
    fun semanticsAdvertiseHalfStarIncrementsAndWriteTheRepositoryScale() {
        val changes = mutableListOf<Double?>()
        val node = SemanticsConfiguration().apply { ratingSemantics(7.0, changes::add) }
        val range = node[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(3.5f, range.current)
        assertEquals(0f..5f, range.range)
        assertEquals(9, range.steps)
        assertTrue(node[SemanticsProperties.StateDescription].contains("3.5 星"))
        val adjust = node[SemanticsActions.SetProgress].action!!
        assertFalse(adjust(3.5f))
        assertTrue(adjust(4f))
        assertTrue(adjust(3f))
        assertTrue(adjust(0f))
        assertEquals(listOf(8.0, 6.0, null), changes)
    }

    @Test
    fun unratedAndImportedValuesArePreservedUntilAnExplicitChange() {
        val changes = mutableListOf<Double?>()
        val empty = SemanticsConfiguration().apply { ratingSemantics(null, changes::add) }
        assertEquals("未评分", empty[SemanticsProperties.StateDescription])
        val imported = SemanticsConfiguration().apply { ratingSemantics(7.5, changes::add) }
        assertEquals(3.75f, imported[SemanticsProperties.ProgressBarRangeInfo].current)
        assertFalse(changeRating(null, -1f, changes::add))
        assertFalse(changeRating(10.0, 6f, changes::add))
        assertFalse(changeRating(3.0, Float.NaN, changes::add))
        assertTrue(changes.isEmpty())
        assertTrue(changeRating(null, 0.5f, changes::add))
        assertTrue(changeRating(1.0, 4.9f, changes::add))
        assertEquals(listOf(1.0, 10.0), changes)
    }
}
