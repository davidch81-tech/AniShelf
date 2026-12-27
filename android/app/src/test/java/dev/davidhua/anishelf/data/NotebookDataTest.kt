package dev.davidhua.anishelf.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class NotebookDataTest {
    @Test
    fun legacyProgressBelongsToItsOriginalSeason() {
        val entry = EntryEntity(dedupeKey = "series", title = "Series", seasonNumber = 2, currentEpisode = 4)
        assertEquals(4, entry.progressForSeason(2))
        assertEquals(0, entry.progressForSeason(1))
        val withSeasonProgress = entry.copy(seasonProgressJson = """{"1":7,"2":3}""")
        assertEquals(7, withSeasonProgress.progressForSeason(1))
        assertEquals(3, withSeasonProgress.progressForSeason(2))
    }

    @Test
    fun backupKeepsDistinctImageReferencesAndAcceptsLegacyExports() {
        val image = "cafebabe".repeat(4)
        val note = "Line\n![插图](anishelf-image:$image)"
        assertEquals(setOf(image), notebookImageIds(sequenceOf(note, note, "![x](anishelf-image:../unsafe)")))
        assertEquals(emptyMap<String, String>(), Json.decodeFromString<AniShelfExport>("""{"entries":[]}""").androidNotebookImages)
    }

    @Test
    fun overallNoteTimeIsOptionalAndRoundTripsWithoutAnEntryTimestamp() {
        val legacy = Json.decodeFromString<ExportEntry>("""{"title":"A","notes":"old"}""")
        assertEquals(null, legacy.androidNotesEditedAt)
        val edited = legacy.copy(notes = "new", androidNotesEditedAt = 1234567890123L)
        val encoded = Json.encodeToString(ExportEntry.serializer(), edited)
        assertEquals(edited, Json.decodeFromString<ExportEntry>(encoded))
    }

    @Test
    fun androidProgressSurvivesBackupRoundTrip() {
        val original = AniShelfExport(entries = listOf(ExportEntry("Series", androidCurrentEpisode = 3,
            androidSeasonProgress = mapOf(1 to 3, 2 to 7))))
        assertEquals(original, Json.decodeFromString<AniShelfExport>(Json.encodeToString(AniShelfExport.serializer(), original)))
    }
}
