package dev.davidhua.anishelf.ui

import dev.davidhua.anishelf.data.SeasonSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTest {
    @Test
    fun seasonThirtyIsPreservedWithOrWithoutIndividualMetadata() {
        val seasons = (1..30).map { SeasonSummary(it, "第 $it 季", it) }
        assertEquals(seasons, seasonChoices(seasons, 30, null))
        val fallback = seasonChoices(emptyList(), 30, 301)
        assertEquals(30, fallback.size)
        assertEquals(SeasonSummary(30, "第 30 季", 11), fallback.last())
    }

    @Test
    fun keysAreUniqueAndSpecialsDoNotBecomeSelectableSeasons() {
        val last = SeasonSummary(30, "最后一季", 9)
        val special = SeasonSummary(0, "特别篇", 2)
        assertEquals(listOf(last), seasonChoices(listOf(special, last, last), 30, 301))
        assertTrue(seasonChoices(listOf(special), null, null).isEmpty())
        assertTrue(seasonChoices(emptyList(), 0, 0).isEmpty())
    }

    @Test
    fun cancellingDoesNotCommitEvenIfASecondEventArrives() {
        val decision = DialogDecision()
        val events = mutableListOf<String>()
        decision.finish({ events.add("dismiss") })
        decision.finish({ events.add("dismiss") }) { events.add("delete") }
        assertEquals(listOf("dismiss"), events)
    }

    @Test
    fun rapidConfirmationDismissesAndCommitsExactlyOnce() {
        val decision = DialogDecision()
        val events = mutableListOf<String>()
        repeat(2) {
            decision.finish({ events.add("dismiss") }) { events.add("save") }
        }
        assertEquals(listOf("dismiss", "save"), events)
    }
}
