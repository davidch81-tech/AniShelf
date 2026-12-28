package dev.davidhua.anishelf.ui

import android.text.Layout
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.WatchStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class EntryShareTest {
    @Test fun captionPositionsKeepMixedScriptsOnTheSamePhysicalEdge() {
        for (title in listOf("123 العربية", "עברית")) {
            assertEquals(Layout.Alignment.ALIGN_OPPOSITE, captionAlignment(title, 0f))
            assertEquals(Layout.Alignment.ALIGN_NORMAL, captionAlignment(title, 1f))
            assertEquals(Layout.Alignment.ALIGN_CENTER, captionAlignment(title, 0.5f))
        }
        val metadata = "观看状态 · 看过"
        assertEquals(Layout.Alignment.ALIGN_NORMAL, captionAlignment(metadata, 0f))
        assertEquals(Layout.Alignment.ALIGN_OPPOSITE, captionAlignment(metadata, 1f))
    }

    @Test fun captionKeepsTitleAboveSelectedViewingFields() {
        val entry = EntryEntity(
            title = "Example",
            dedupeKey = "example",
            watchStatus = WatchStatus.WATCHED.raw,
            dateStarted = "2026-03-10",
            dateFinished = "2026-03-15",
            score = 9.0,
            notes = "Personal notes",
            voteAverage = 7.2,
        )
        assertEquals(listOf("Example"), shareCaption(entry, emptySet()))
        assertEquals(listOf("Example", "观看状态 · 看过"), shareCaption(entry, setOf(ShareCaptionField.Status)))
        assertEquals(
            listOf("Example", "观看时间 · 2026-03-10 至 2026-03-15"),
            shareCaption(entry, setOf(ShareCaptionField.Date)),
        )
        assertEquals(listOf("Example", "个人评分 · ★ 4.5"), shareCaption(entry, setOf(ShareCaptionField.Rating)))
    }
}
