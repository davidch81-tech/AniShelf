package dev.davidhua.anishelf.data

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.SavedStateHandle
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.ui.NotePage
import dev.davidhua.anishelf.ui.NotebookViewModel
import dev.davidhua.anishelf.ui.insertNotebookBlock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NotebookDataTest {
    @Test
    fun deletingANoteOnlyReleasesPhotosAfterTheirLastSavedOrDraftReference() {
        val shared = "1".repeat(32)
        val picked = "2".repeat(32)
        val orphan = "3".repeat(32)
        val stored = setOf(shared, picked, orphan)
        val saved = notebookImageIds(sequenceOf("![图](anishelf-image:$shared)"))
        val drafts = DraftImages()
        val first = Any()
        val second = Any()
        drafts.retain(first, setOf(shared, picked))
        drafts.retain(second, setOf(picked))
        drafts.release(first)
        assertEquals(setOf(orphan), drafts.unused(stored, saved))
        drafts.release(second)
        assertEquals(setOf(orphan, picked), drafts.unused(stored, saved))
        assertEquals(stored, drafts.unused(stored, emptySet()))
    }

    @Test
    fun olderAndroidBackupDeletionWinsATieAgainstTheOriginalNote() {
        val original = EpisodeNoteEntity(1, 0, 2, "note", 1_700_000_000_100L)
        val deleted = original.copy(text = "")
        val backup = ExportEntry("A").withEpisodeNotes(listOf(deleted))
        assertEquals(listOf(deleted), backup.episodeNoteChanges(1, listOf(original)))
        val staleBackup = ExportEntry("A").withEpisodeNotes(listOf(original))
        assertEquals(emptyList<EpisodeNoteEntity>(), staleBackup.episodeNoteChanges(1, listOf(deleted)))
    }

    @Test
    fun episodeDeletionSurvivesBackupMergeUntilANewerEdit() {
        val deleted = EpisodeNoteEntity(1, 0, 2, "", 1_700_000_000_100L)
        val old = deleted.copy(text = "旧记录", updatedAt = deleted.updatedAt - 1)
        val newer = deleted.copy(text = "重写", updatedAt = deleted.updatedAt + 1)
        val other = old.copy(seasonNumber = 1)
        val work = ExportEntry("A")
        val backup = work.withEpisodeNotes(listOf(deleted, other))
        val restored = Json.decodeFromString<ExportEntry>(Json.encodeToString(ExportEntry.serializer(), backup))
        assertEquals(listOf(ExportAnchor(1, 2)), restored.episodeNotes.map { it.anchor })
        assertEquals(setOf(deleted, other), restored.episodeNoteChanges(1, emptyList()).toSet())
        assertEquals(listOf(deleted), restored.episodeNoteChanges(1, listOf(old, other)))
        assertEquals(emptyList<EpisodeNoteEntity>(), restored.episodeNoteChanges(1, listOf(newer, other)))
        val undated = listOf(old.copy(updatedAt = 0), other)
        assertEquals(emptyList<EpisodeNoteEntity>(), work.withEpisodeNotes(listOf(old)).episodeNoteChanges(1, undated))
        assertEquals(emptyList<EpisodeNoteEntity>(), restored.episodeNoteChanges(1, undated))
        val local = listOf(deleted)
        for (time in listOf(0L, old.updatedAt, deleted.updatedAt)) {
            val incoming = work.withEpisodeNotes(listOf(old.copy(updatedAt = time)))
            assertEquals(emptyList<EpisodeNoteEntity>(), incoming.episodeNoteChanges(1, local))
        }
        assertEquals(listOf(newer), work.withEpisodeNotes(listOf(newer)).episodeNoteChanges(1, local))
    }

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
        assertEquals(0, Json.decodeFromString<AniShelfExport>("""{"entries":[]}""").androidNotebookImages.size)
        val backup = AniShelfExport(androidNotebookImages = mapOf(image to JsonPrimitive("/9j/2Q==")))
        val encoded = Json.encodeToJsonElement(AniShelfExport.serializer(), backup).jsonObject
        val legacyImages = Json.decodeFromString<Map<String, String>>(encoded.getValue("androidNotebookImages").toString())
        assertEquals(mapOf(image to "/9j/2Q=="), legacyImages)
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
    fun legacyBackupCannotReplaceAnUndatedLocalReview() {
        // Room 18 -> 19 leaves the review time unknown, even if updatedAt is recent.
        val local = EntryEntity(dedupeKey = "A", title = "A", notes = "本地总评", updatedAt = 500)
        val missing = Json.decodeFromString<ExportEntry>("""{"title":"A","androidNotesEditedAt":600}""")
        val empty = Json.decodeFromString<ExportEntry>("""{"title":"A","notes":""}""")
        val other = empty.copy(notes = "备份总评")
        assertEquals(MergedReview("本地总评", null), missing.mergeReview(local))
        assertEquals(MergedReview("本地总评", null, conflict = true), empty.mergeReview(local))
        assertEquals(MergedReview("本地总评", null, conflict = true), other.mergeReview(local))
        assertEquals(MergedReview("本地总评", null, conflict = true),
            empty.copy(androidNotesEditedAt = 600).mergeReview(local))
        assertEquals(MergedReview("备份总评", null), other.mergeReview(local.copy(notes = "")))
        assertEquals(MergedReview("备份总评", null), other.mergeReview(null))
    }

    @Test
    fun onlyANewerDatedReviewCanReplaceOrClearAnExistingReview() {
        val local = EntryEntity(dedupeKey = "A", title = "A", notes = "local", notesEditedAt = 100)
        val incoming = ExportEntry("A", notes = "new", androidNotesEditedAt = 200)
        assertEquals(MergedReview("new", 200), incoming.mergeReview(local))
        assertEquals(MergedReview("", 200), incoming.copy(notes = "").mergeReview(local))
        assertEquals(MergedReview("local", 100), incoming.copy(androidNotesEditedAt = 50).mergeReview(local))
        assertEquals(MergedReview("local", 100, conflict = true),
            incoming.copy(androidNotesEditedAt = 100).mergeReview(local))
        assertEquals(MergedReview("", 100, conflict = true),
            incoming.copy(androidNotesEditedAt = null).mergeReview(local.copy(notes = "")))
        assertEquals(MergedReview("new", 200), incoming.mergeReview(local.copy(notes = "new")))
    }

    @Test
    fun matchingBackupCannotDateAnUndatedReviewAndEnableALaterDeletion() {
        val local = EntryEntity(dedupeKey = "A", title = "A", notes = "本地总评")
        val first = ExportEntry("A", notes = local.notes, androidNotesEditedAt = 100).mergeReview(local)
        val afterFirst = local.copy(notes = first.text, notesEditedAt = first.editedAt)
        val second = ExportEntry("A", notes = "", androidNotesEditedAt = 200).mergeReview(afterFirst)
        assertEquals(MergedReview("本地总评", null, conflict = true), second)
        assertEquals(MergedReview("本地总评", null), first)
    }

    @Test
    fun mixedBackupSkipsBadAttachmentsOnceAndRestoresBothSidesOfTheFailure() {
        val first = "1".repeat(32)
        val corrupt = "2".repeat(32)
        val invalid = "3".repeat(32)
        val last = "4".repeat(32)
        val existing = "5".repeat(32)
        val malformed = "6".repeat(32)
        val missing = "7".repeat(32)
        // A 1 × 1 grayscale JPEG.
        val jpeg = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8UHRofHh0a" +
            "HBwgJC4nICIsIxwcKDcpLDAxNDQ0Hyc5PTgyPC4zNDL/wAALCAABAAEBAREA/8QAFAABAAAAAAAA" +
            "AAAAAAAAAAAAAP/EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AP//Z"
        val review = "总评 ![a](anishelf-image:$first) ![b](anishelf-image:$corrupt)"
        val episode = "笔记 ![b](anishelf-image:$corrupt) ![c](anishelf-image:$invalid) " +
            "![f](anishelf-image:$malformed) ![g](anishelf-image:$missing) " +
            "![d](anishelf-image:$last) ![e](anishelf-image:$existing)"
        val backup = Json.decodeFromString<AniShelfExport>(
            """{
                "entries":[{"title":"A","notes":"$review","androidCurrentEpisode":3,
                    "episodeNotes":[{"anchor":{"seasonNumber":1,"episodeNumber":2},"text":"$episode"}]}],
                "androidNotebookImages":{"$first":"$jpeg","$corrupt":"/9j/2Q==","$invalid":"***",
                    "$malformed":null,"$last":"$jpeg","$existing":"***","unreferenced":"***"}
            }""",
        )
        val restored = mutableListOf<String>()
        val skipped = backup.restoreNotebookImages(hasLocal = { it == existing }) { id, bytes ->
            // Model the Android decoder rejecting the header-only JPEG.
            require(bytes.size > 4)
            assertEquals(jpeg, java.util.Base64.getEncoder().encodeToString(bytes))
            restored.add(id)
        }
        assertEquals(4, skipped)
        assertEquals(listOf(first, last), restored)
        val entry = backup.entries.single()
        assertEquals(review, entry.mergeReview(null).text)
        assertEquals(episode, entry.episodeNotes.single().text)
        assertEquals(3, entry.seasonWatches().getValue(1).continuous())
    }

    @Test
    fun androidProgressSurvivesBackupRoundTrip() {
        val original = AniShelfExport(entries = listOf(ExportEntry("Series", androidCurrentEpisode = 3,
            androidSeasonProgress = mapOf(1 to 3, 2 to 7))))
        assertEquals(original, Json.decodeFromString<AniShelfExport>(Json.encodeToString(AniShelfExport.serializer(), original)))
    }
}

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class NotebookCaptureTest {
    @Test fun deletingTheLibraryClearsCameraDraftsAndImagesWithoutReadingCheckpoints() = kotlinx.coroutines.runBlocking {
        val app = org.robolectric.RuntimeEnvironment.getApplication() as AniShelfApp
        val repo = app.container.repository
        val images = app.container.notebookImages
        val entries = app.container.db.entryDao()
        val id = entries.insert(EntryEntity(dedupeKey = "delete-all", title = "Delete all"))
        val capture = "note-pending.jpg"
        val imageId = "a".repeat(32)
        repo.saveCameraDraft(capture, listOf(CameraDraftPage(1, 0, "![插图](anishelf-image:$imageId)", 0, 0)))
        val directory = app.noBackupFilesDir.resolve("notebook-camera-drafts")
        directory.resolve("note-unreadable.jpg.json").writeText("invalid checkpoint")
        val photo = images.cameraDirectory.apply { mkdirs() }.resolve(capture)
        photo.writeText("temporary photo")
        val attachment = images.file(imageId).apply { parentFile!!.mkdirs() }
        attachment.writeText("draft attachment")
        val orphan = images.file("b".repeat(32))
        orphan.writeText("unreferenced attachment")

        assertTrue(repo.deleteAll())

        assertEquals(null, entries.getById(id))
        assertTrue(directory.listFiles().isNullOrEmpty())
        assertTrue(images.cameraDirectory.listFiles().isNullOrEmpty())
        assertTrue(images.storedIds().isEmpty())
    }

    @Test fun cameraDraftSurvivesStartupCleanupAndReturnsToTheEditor() = kotlinx.coroutines.runBlocking {
        val app = org.robolectric.RuntimeEnvironment.getApplication() as AniShelfApp
        val images = app.container.notebookImages
        val repo = app.container.repository
        val capture = "note-test.jpg"
        val image = "0123456789abcdef0123456789abcdef"
        val orphan = "a".repeat(32)
        val episode = NotePage(0, 3)
        val review = TextFieldValue("未保存的总评")
        val draft = TextFieldValue("上文\n![插图](anishelf-image:$image)\n下文", TextRange(2, 1))
        fun editor() = NotebookViewModel(app, SavedStateHandle(mapOf("id" to 42L)))
        val original = editor()
        original.drafts[NotePage()] = review
        original.drafts[episode] = draft
        original.saveCameraDraft(capture, episode, draft.selection)

        // At startup the files exist but there are no in-memory owners yet.
        images.file(image).parentFile!!.mkdirs()
        images.file(image).writeText("attachment")
        images.file(orphan).writeText("unused")
        repo.cleanupImages()
        assertEquals(setOf(image), images.storedIds())

        val restored = editor()
        assertEquals(draft.selection, restored.restoreCameraDraft(capture, episode))
        repo.cleanupImages(finishedCapture = capture)
        assertEquals(emptySet<String>(), images.cameraDrafts.pendingImageIds())
        assertEquals("attachment", images.file(image).readText())
        assertEquals(original.drafts.toMap(), restored.drafts.toMap())
        val photo = "![插图](anishelf-image:${"b".repeat(32)})"
        val inserted = insertNotebookBlock(restored.drafts.getValue(episode), photo)
        assertEquals("上文\n$photo\n![插图](anishelf-image:$image)\n下文", inserted.text)
        restored.finishDraft()
    }

    @Test fun retryRestoresCursorOnUnchangedPageWithoutCreatingADraft() = kotlinx.coroutines.runBlocking {
        val app = org.robolectric.RuntimeEnvironment.getApplication() as AniShelfApp
        val capture = "note-retry.jpg"
        val page = NotePage(2, 4)
        val saved = "第一段\n第二段\n第三段"
        val cursor = TextRange(saved.indexOf("第二段"))
        fun editor() = NotebookViewModel(app, SavedStateHandle(mapOf("id" to 42L)))
        val original = editor()
        original.drafts[NotePage()] = TextFieldValue("")
        original.saveCameraDraft(capture, page, cursor)

        val restored = editor()
        val snapshot = app.noBackupFilesDir.resolve("notebook-camera-drafts/$capture.json")
        val temporary = snapshot.resolveSibling("temporarily-unavailable")
        check(snapshot.renameTo(temporary))
        try {
            restored.restoreCameraDraft(capture, page)
            fail("Expected a missing checkpoint to fail recovery")
        } catch (_: java.io.FileNotFoundException) {
            assertTrue(restored.drafts.isEmpty())
        } finally {
            check(temporary.renameTo(snapshot))
        }

        val selection = checkNotNull(restored.restoreCameraDraft(capture, page))
        assertEquals(cursor, selection)
        assertEquals(original.drafts.toMap(), restored.drafts.toMap())
        val inserted = insertNotebookBlock(TextFieldValue(saved, selection), "照片")
        assertEquals("第一段\n第二段\n照片\n第三段", inserted.text)
        app.container.repository.cleanupImages(finishedCapture = capture)
        restored.finishDraft()
    }

    @Test fun portraitCaptureIsReadableAndUprightAfterRemovingTheTemporaryFile() = kotlinx.coroutines.runBlocking {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val directory = context.cacheDir.resolve("notebook-camera").apply { mkdirs() }
        val capture = java.io.File.createTempFile("note-", ".jpg", directory)
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.notebook-share", capture)
        val photo = android.graphics.Bitmap.createBitmap(80, 40, android.graphics.Bitmap.Config.ARGB_8888)
        context.contentResolver.openOutputStream(uri)!!.use {
            check(photo.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it))
        }
        ExifInterface(capture).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
        assertEquals(90, ExifInterface(capture).rotationDegrees)
        val images = NotebookImages(context)
        val id = images.add(android.net.Uri.fromFile(capture))
        check(capture.delete())
        val stored = android.graphics.BitmapFactory.decodeFile(images.file(id).path)
        assertEquals(40, stored.width)
        assertEquals(80, stored.height)
        images.remove(id)
    }
}
