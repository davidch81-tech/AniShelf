package dev.davidhua.anishelf.widget

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import dev.davidhua.anishelf.data.EpisodeInfo
import dev.davidhua.anishelf.data.AiringCodec
import dev.davidhua.anishelf.data.AiringEpisode
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.EpisodeWatch
import dev.davidhua.anishelf.data.displaySeasonEpisodeCount
import dev.davidhua.anishelf.data.watchFor
import dev.davidhua.anishelf.ui.episodeSeasons
import dev.davidhua.anishelf.ui.scheduleSlots
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class WidgetDataTest {
    private val clock = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
    private val zone = ZoneId.of("Asia/Shanghai")
    private val entry = EntryEntity(id = 1, dedupeKey = "a", title = "A", currentEpisode = 3,
        totalEpisodes = 5, watchStatus = "watching")

    @Test fun notesFitOneOrTwoRows() {
        val options = Options(posters = true, images = true)
        assertFalse(options.usesPosters(Kind.Notes))
        assertEquals(1, options.noteCount(Bounds(350, 72)))
        assertEquals(1, options.noteCount(Bounds(350, 130, 1.4f)))
        assertEquals(2, options.noteCount(Bounds(350, 168)))
        assertEquals(2, options.noteCount(Bounds(350, 360)))
        assertEquals(1, options.copy(wideStyle = 1).noteCount(Bounds(350, 168)))
    }

    @Test fun notesUseTheHeightOfEachVisibleCard() {
        fun lines(h: Int, count: Int, scale: Float = 1f) = NoteLayout(Bounds(356, h / count, scale)).lines
        assertEquals(1, lines(48, 1))
        assertEquals(2, lines(72, 1))
        assertEquals(2, lines(164, 2))
        assertEquals(4, lines(164, 1))
        assertEquals(3, lines(276, 2))
        assertTrue(lines(276, 1) > lines(164, 1))
        assertTrue(lines(164, 1, 1.45f) in 2..4)
        assertEquals(1, Options().noteCount(Bounds(356, 143)))
        assertEquals(2, Options().noteCount(Bounds(356, 144)))
        for (h in 48..420) for (font in listOf(.9f, 1f, 1.1f, 1.15f, 1.3f, 1.45f, 2f)) {
            val count = Options().noteCount(Bounds(356, h, font))
            assertTrue(lines(h, count, font) >= count)
            assertTrue(lines(h + 1, 1, font) >= lines(h, 1, font))
        }
    }

    @Test fun notesKeepParagraphsAndAttachTimestampToText() {
        assertEquals(listOf(NotePart("雾里有灯。", "0:51"), NotePart("收到回信。", "01:18")),
            noteParts("0:51\n雾里有灯。\n\n01： 18 收到回信。"))
        assertEquals(listOf(NotePart("回信", "123:04")), noteParts("@[123:04]\n回信"))
        assertEquals(listOf(NotePart("看".repeat(250))), noteParts("看".repeat(250)))
        assertEquals(NotePart("还在下雨", "1:03:59"), noteParts("1:03:59 还在下雨").single())
        assertEquals(NotePart("12:99 错误时间"), noteParts("12:99 错误时间").single())
    }

    @Test fun notesKeepTitleAndQuoteStyles() {
        assertEquals(listOf(
            NotePart("标题", style = NoteStyle.HEADING),
            NotePart("第一段"), NotePart("“等我回来。”", "12:35", NoteStyle.QUOTE),
            NotePart("「灯亮了」", "01:18", NoteStyle.QUOTE),
            NotePart("“小楠：出发！”", style = NoteStyle.QUOTE),
            NotePart("“停顿”", "01:20", NoteStyle.QUOTE),
            NotePart("• 旧列表"), NotePart("#夜景")
        ), noteParts("# 标题\n**第一段**\n> [12:35] 等我回来。\n01：18 「灯亮了」\n小楠：出发！\n01:20 *停顿*\n- 旧列表\n#[夜景]"))
        assertEquals(NotePart("等我回来。"), noteParts("*等我回来。*<!-- anishelf:plain-italic -->").single())
        assertEquals(NoteStyle.QUOTE, noteParts("> 这是台词").single().style)
    }

    @Test fun scrollableNotesKeepTheTailAndOnlyPreviewIsShortened() {
        val last = "文".repeat(5000) + "结尾"
        val rows = noteParts((1..100).joinToString("\n") { "第${it}段" } + "\n" + last)
        assertEquals(101, rows.size)
        assertEquals("第4段…", noteFirstPage(rows, 4).last().text)
        assertEquals(last, rows.last().text)
        assertEquals("第100段", rows[99].text)
    }

    @Test fun noteAdapterSeparatesSlotsPagesAndEdits() {
        val note = dev.davidhua.anishelf.data.LibraryNote(9L, "A", 1, 2, "private text", editedAt = 1L)
        fun key(id: Int = 1, slot: Int = 2, page: dev.davidhua.anishelf.data.LibraryNote = note, width: Int = 300) =
            noteAdapterKey(id, slot, page, Bounds(width, 160), 0, 1, 2)
        assertFalse(key().contains(note.text))
        assertEquals(6, setOf(key(), key(id=2), key(slot=3), key(page=note.copy(episodeNumber=3)),
            key(page=note.copy(editedAt=2L)), key(width=301)).size)
    }

    @Test fun notesLinkOnlyToExistingPages() = kotlinx.coroutines.runBlocking {
        suspend fun exists(id: Long, season: Int, number: Int) =
            id == 7L && (season == 0 || season == 2) && number in 0..6
        assertEquals("notebook/7/0/0", noteRoute("7/0/0", ::exists))
        assertEquals("notebook/7/0/2", noteRoute("7/0/2", ::exists))
        assertEquals("notebook/7/2/6", noteRoute("7/2/6", ::exists))
        for (key in listOf("all", "7/2/7", "8/0/0", "7/2/0", "7/-1/2", "7/2/6?write=true")) {
            assertNull(noteRoute(key, ::exists))
        }
    }

    @Test fun notesUseLocalDayAndClock() {
        val now = Instant.parse("2026-12-28T16:01:00Z").atZone(zone)
        assertEquals("00:01", noteStamp(now.toInstant().toEpochMilli(), now, clock))
        assertEquals("昨天", noteStamp(now.minusMinutes(2).toInstant().toEpochMilli(), now, clock))
        assertEquals("12/27", noteStamp(now.minusDays(2).toInstant().toEpochMilli(), now, clock))
        assertEquals("", noteStamp(null, now, clock))
    }

    @Test fun respectsLegacyProgressAndGaps() {
        val marks = listOf(EpisodeWatch(1, 1, 2, false, 12), EpisodeWatch(1, 1, 5, true, 10))
        val card = watchCard(entry, marks, zone, clock)
        assertEquals(2, card.next)
        assertEquals("第1季 · 累计已看3/5集", card.detail)
        assertEquals("待补第2集", card.watchStepLabel)
        assertEquals(1, card.watchSeasonTarget)
        assertEquals(10L, card.last)
        assertEquals(0.6f, card.progress)
        assertEquals(4, watchCard(entry, marks.drop(1), zone, clock).next)
        assertNull(watchCard(entry.copy(currentEpisode = 5), emptyList(), zone, clock).next)
        assertNull(watchCard(entry.copy(totalEpisodes = null), emptyList(), zone, clock).next)
        assertNull(watchCard(entry.copy(animeType = "movie"), emptyList(), zone, clock).next)
    }

    @Test fun zeroCountSeasonUsesTheSameLegacyTotalInTheBrowserDetailAndWidget() {
        val show = entry.copy(animeType = "season", seasonNumber = 2, currentEpisode = 14, totalEpisodes = 23,
            seasonsJson = """[{"seasonNumber":2,"name":"S2","episodeCount":0}]""")
        val marks = listOf(EpisodeWatch(show.id, 2, 30, true, 12))
        val browserTotal = episodeSeasons(show, emptyList()).single().episodeCount
        val detailTotal = show.displaySeasonEpisodeCount(2)
        assertEquals(23, browserTotal)
        assertEquals(detailTotal, browserTotal)
        assertEquals(14, show.watchFor(2, marks).countInSeason(detailTotal))
        assertEquals("第2季 · 累计已看14/23集", watchCard(show, marks, zone, clock).detail)
    }

    @Test fun watchingLinksToAnUncachedActiveSeasonButMoviesKeepWorkDetail() {
        val show = entry.copy(animeType = "series", seasonNumber = null)
        val card = watchCard(show, listOf(EpisodeWatch(show.id, 3, 4, true, 12)), zone, clock)
        assertEquals(3, card.watchSeasonTarget)
        assertEquals("第3季 · 累计已看1集", card.detail)
        assertNull(watchCard(entry.copy(animeType = "movie"), emptyList(), zone, clock).watchSeasonTarget)
    }

    @Test fun sortsByLocalTimeAndKeepsUnknownTime() {
        val now = Instant.parse("2026-12-28T16:00:00Z").toEpochMilli()
        fun timed(id: Long, delta: Long) = entry.copy(id = id,
            nextAirDate = "2026-12-28", nextAirSeason = 1, nextAirEpisode = 4,
            upcomingAirJson = AiringCodec.encode(listOf(AiringEpisode(now + delta, 1, 4, null, "2026-12-28"))))
        val unknown = entry.copy(id = 2, nextAirDate = "2026-12-29", nextAirSeason = 1, nextAirEpisode = 4)
        val cards = upcoming(listOf(unknown, timed(3, -1000), timed(1, 60000)), now, zone, clock)
        assertEquals(listOf(1L, 2L), cards.map { it.entry.id })
        assertEquals("今天\n00:01", cards.first().time)
        assertEquals("今天\n待定", cards.last().time)
        assertEquals(2, cards.first().todayCount)
    }

    @Test fun sizesAndIndependentStyles() {
        val sizes = listOf(Bounds(164,164), Bounds(356,172), Bounds(176,276), Bounds(276,276), Bounds(372,368))
        assertEquals(listOf(1,2,3,4,5), sizes.map { it.count(Kind.Watch) })
        assertEquals(3, sizes.last().count(Kind.Stack))
        assertEquals(5, Bounds(400,600).count(Kind.Stack))
        val choice = Options(compactStyle = 2, wideStyle = 1)
        assertEquals(listOf(2,1,1,1,1), sizes.map(choice::style))
    }

    @Test fun restoringEditorAcrossSizesKeepsPostersSeparateFromCompactClassic() {
        val scope = androidx.compose.runtime.saveable.SaverScope { true }
        fun roundTrip(draft: StyleDraft) = with(StyleDraft.saver) {
            requireNotNull(restore(requireNotNull(scope.save(draft))))
        }
        val small = Bounds(164, 164)
        val large = Bounds(356, 172)
        val kind = Kind.Next
        val classic = roundTrip(StyleDraft(0, 1, false).select(kind, small, 2))
        assertEquals(1, classic.selected(large, kind.wide.size))
        assertFalse(classic.posters)
        val posters = roundTrip(classic.select(kind, large, kind.wide.size))
        assertEquals(kind.compact.size, posters.selected(small, kind.compact.size))
        val regular = roundTrip(posters.select(kind, large, 0))
        assertEquals(2, regular.selected(small, kind.compact.size))
        assertFalse(regular.posters)
        assertEquals(StyleDraft(1, 1, false), regular.select(Kind.Notes, small, 1))
    }

    @Test fun compactShelfShapesFollowTheActualBounds() {
        val petals = Options(wideStyle = 2).normalized(Kind.Shelf)
        assertEquals(2, petals.style(Bounds(180, 218)))
        assertEquals(0, petals.style(Bounds(170, 252)))
        assertEquals(0, petals.style(Bounds(356, 172)))
        assertEquals(1, Options(compactStyle = 1).style(Bounds(164, 164)))
        assertFalse(Bounds(145, 205).compact)
        assertTrue(Bounds(356, 172).horizontal)
        assertFalse(Bounds(276, 276).horizontal)
    }

    @Test fun artworkPlansArePerEntryAndIndependentOfRowShape() {
        val wide = Bounds(356, 172)
        val rows = (1L..3L).map { id ->
            Card(entry.copy(id = id, posterPath = "/$id-p.jpg", backdropPath = "/$id-b.jpg"), "")
        }
        assertEquals(3, rows.map { it.artworkUrls(false).first() }.distinct().size)
        assertTrue(rows[1].artworkUrls(false).first().endsWith("/2-b.jpg"))
        assertTrue(rows[2].artworkUrls(true).first().endsWith("/3-p.jpg"))
        assertTrue(rows.first().copy(stillPath = "/still.jpg").artworkUrls(false).first().endsWith("/still.jpg"))
        for (kind in Kind.entries) {
            for (style in kind.wide.indices) {
                val setting = Options(wideStyle = style, images = true)
                assertEquals(kind != Kind.Notes, mediaRequest(rows.first(), kind, setting, wide).pictures)
                assertFalse(mediaRequest(rows.first(), kind, setting.copy(images = false), wide).pictures)
            }
        }
        assertFalse(Options(wideStyle = 1).normalized(Kind.Stack).showImages(Kind.Stack, wide))
    }

    @Test fun episodeTitlesUseCurrentLanguageAndExactEpisode() {
        val now = Instant.parse("2026-12-28T16:00:00Z").toEpochMilli()
        val show = entry.copy(nextAirDate = "2026-12-29", nextAirSeason = 2, nextAirEpisode = 4,
            nextAirTitle = "归途", metadataLang = "zh-CN")
        assertEquals("归途", upcoming(listOf(show), now, zone, clock, "zh-CN").single().episodeName)
        assertNull(upcoming(listOf(show), now, zone, clock, "ja-JP").single().episodeName)
        assertNull(episodeName(" 第 4 集 ", 4))
        assertNull(episodeName("Episode 4", 4))
        assertEquals("归途", episodeName(" 归途 ", 4))
    }

    @Test fun compactUpcomingDefaultsToArtworkWithShortEpisodeLabel() {
        val bounds = Bounds(164, 164)
        val options = Options(compactStyle = Kind.Next.defaultCompactStyle)
        val next = Card(entry, "第2季 · 第6集", "今天\n22:30", episode = 6, episodeName = "海雾里的信号灯")
        assertEquals("经典卡", Kind.Next.compact[options.style(bounds)])
        assertTrue(mediaRequest(next, Kind.Next, options, bounds).pictures)
        assertFalse(mediaRequest(next, Kind.Next, options.copy(images = false), bounds).pictures)
        assertEquals("第6集 · 海雾里的信号灯", next.episodeLabel(true))
        assertEquals("第2季 · 第6集 · 海雾里的信号灯", next.episodeLabel(false))
        assertEquals("第6集", next.copy(episodeName = null).episodeLabel(true))
    }

    @Test fun shelfOverviewIsIndependentOfArtworkShapeAndOrientation() {
        val card = Card(entry.copy(overview = " 简介 ", tagline = "短句"), "在看")
        for (size in listOf(Bounds(145,205), Bounds(176,276), Bounds(276,276), Bounds(372,368), Bounds(356,172))) {
            for (style in Kind.Shelf.wide.indices) for (images in listOf(true, false)) {
                val options = Options(wideStyle = style, images = images)
                val plan = mediaRequest(card, Kind.Shelf, options, size)
                assertTrue(plan.synopsis)
                assertEquals(images, plan.pictures)
                assertEquals(size.horizontal || size.height > size.width, plan.posterFirst)
                assertFalse(mediaRequest(card, Kind.Next, options, size).synopsis)
            }
        }
        assertFalse(mediaRequest(card, Kind.Shelf, Options(), Bounds(164,164)).synopsis)
        assertEquals("简介", card.synopsis())
        assertEquals("短句", card.copy(entry = card.entry.copy(overview = " ")).synopsis())
        assertNull(card.copy(entry = entry).synopsis())
    }

    @Test fun headingReservesRoomOnlyForWatchAndNextLists() {
        val wide = Bounds(356, 172)
        for (kind in listOf(Kind.Watch, Kind.Next)) {
            assertEquals(34, wide.headingHeight(kind))
            assertEquals(2, wide.count(kind))
            assertEquals(0, Bounds(164, 164).headingHeight(kind))
            assertEquals(1, Bounds(288, 125).count(kind))
            assertEquals(1, Bounds(356, 172, 1.8f).count(kind))
        }
        assertEquals(0, wide.headingHeight(Kind.Stack))
        assertEquals(0, wide.headingHeight(Kind.Shelf))
    }

    @Test fun watchAndScheduleUseTheSameClockForTheSameInstant() {
        val instant = Instant.parse("2026-12-29T14:30:00Z").toEpochMilli()
        val airing = entry.copy(nextAirDate = "2026-12-29", nextAirSeason = 1, nextAirEpisode = 4,
            upcomingAirJson = AiringCodec.encode(listOf(AiringEpisode(instant, 1, 4, null, "2026-12-29"))))
        for ((pattern, expected) in listOf("HH:mm" to "22:30", "h:mm a" to "10:30 PM")) {
            val formats = dev.davidhua.anishelf.DisplayClock(java.util.Locale.US, pattern)
            val watch = watchCard(entry, listOf(EpisodeWatch(1, 1, 1, true, instant)), zone, formats.time)
            assertEquals(expected, watch.time)
            assertEquals("今天\n$expected", upcoming(listOf(airing), instant - 60000, zone, formats.time).single().time)
            assertEquals("2026-12-29 $expected", Instant.ofEpochMilli(instant).atZone(zone).format(formats.full))
        }
    }

    @Test fun shelfCanRestrictRotationWithoutLeakingOtherEntries() {
        val favorite = entry.copy(id = 2, favorite = true, watchStatus = "planned")
        val watched = entry.copy(id = 3, watchStatus = "watched")
        val entries = listOf(entry, favorite, watched)
        assertEquals(listOf(favorite), entries.filter(ShelfScope.FAVORITES::includes))
        assertEquals(listOf(entry), entries.filter(ShelfScope.WATCHING::includes))
        assertEquals(listOf(favorite), entries.filter(ShelfScope.PLANNED::includes))
        assertEquals(listOf(watched), entries.filter(ShelfScope.WATCHED::includes))
        assertTrue(listOf(entry).none(ShelfScope.FAVORITES::includes))
    }

    @Test fun rotationSlotsAreStableBetweenLocalBoundaries() {
        val now = Instant.parse("2026-12-29T15:59:00Z").atZone(zone)
        for (rotation in Rotation.entries) {
            assertEquals(rotation.slot(now), rotation.slot(now.minusMinutes(30)))
            val expected = if (rotation == Rotation.MANUAL) 0L else 1L
            assertEquals(rotation.slot(now) + expected, rotation.slot(now.plusMinutes(1)))
        }
        assertEquals(4L, Rotation.SIX.slot(now.plusDays(1)) - Rotation.SIX.slot(now))
        assertEquals(0L, Rotation.MANUAL.slot(now.plusYears(1)))
    }

    @Test fun promptsOnlyForTheFirstMissingEpisodeInsideThisSeason() {
        val series = entry.copy(currentEpisode = 6, totalEpisodes = 12)
        val marks = (10..12).map { EpisodeWatch(1, 1, it, true, 10L) }.toMutableList()
        for (missing in 7..9) {
            val card = watchCard(series, marks, zone, clock)
            assertEquals(missing, card.next)
            assertTrue(card.fillsGap)
            assertFalse(card.matchesStep(1, missing, false))
            assertTrue(card.matchesStep(1, missing, true))
            assertFalse(card.matchesStep(2, missing, true))
            assertFalse(card.matchesStep(1, missing - 1, true))
            marks.add(EpisodeWatch(1, 1, missing, true, 20L))
        }
        val complete = watchCard(series, marks, zone, clock)
        assertNull(complete.next)
        assertFalse(complete.fillsGap)
        assertFalse(complete.matchesStep(1, 9, true))
    }

    @Test fun normalStepSkipsConfirmationButCannotBypassANewGap() {
        val series = entry.copy(currentEpisode = 6, totalEpisodes = 12)
        val direct = watchCard(series, emptyList(), zone, clock)
        assertTrue(direct.matchesStep(1, 7, false))
        assertFalse(direct.matchesStep(1, 7, true))
        val nowSkipped = watchCard(series, listOf(EpisodeWatch(1, 1, 10, true, 30L)), zone, clock)
        assertFalse(nowSkipped.matchesStep(1, 7, false))
        assertTrue(nowSkipped.matchesStep(1, 7, true))
        val outside = watchCard(series, listOf(EpisodeWatch(1, 1, 13, true, 30L)), zone, clock)
        assertFalse(outside.fillsGap)
    }

    @Test fun gapCanBeAnExplicitUndoInsideImportedProgress() {
        val series = entry.copy(currentEpisode = 12, totalEpisodes = 12)
        val marks = (7..9).map { EpisodeWatch(1, 1, it, false, 15L) }
        assertTrue(watchCard(series, marks, zone, clock).matchesStep(1, 7, true))
        assertTrue(watchCard(series, listOf(EpisodeWatch(1, 1, 12, false, 15L)), zone, clock)
            .matchesStep(1, 12, false))
    }

    @Test fun circleUsesActualAirDayAndTimeEvenWhenTodayIsEmpty() {
        val air = Card(entry.copy(title = "玻璃灯塔"), "第1季 · 第6集", "1/4\n22:30",
            todayCount = 0, episode = 6, episodeName = "海雾里的信号灯")
        assertEquals(AiringFace("1/4", "22:30", "玻璃灯塔", "第6集"), air.airingFace())
        assertEquals("下午10:30", air.copy(time = "今天\n下午10:30").airingFace().time)
        assertEquals("待定", air.copy(time = "明天\n待定").airingFace().time)
        val size = Bounds(164, 184)
        val option = Options(compactStyle = 1)
        assertFalse(option.showImages(Kind.Next, size))
        assertTrue(option.copy(images = true).showImages(Kind.Next, size))
    }

    @Test fun smallAndPortraitShelfPreferPosterButRetainBackdropFallback() {
        val card = Card(entry.copy(posterPath = "/p.jpg", backdropPath = "/b.jpg"), "")
        for (bounds in listOf(Bounds(164,164), Bounds(180,208), Bounds(176,276), Bounds(288,420))) {
            for (style in Kind.Shelf.compact.indices) {
                val options = Options(compactStyle = style, images = true)
                val plan = mediaRequest(card, Kind.Shelf, options, bounds)
                assertTrue(plan.urls(card).first().endsWith("/p.jpg"))
                assertEquals(!bounds.compact, plan.synopsis)
                assertTrue(plan.urls(card.copy(entry = card.entry.copy(posterPath = null))).single().endsWith("/b.jpg"))
                assertFalse(mediaRequest(card, Kind.Shelf, options.copy(images = false), bounds).pictures)
            }
        }
        for (size in listOf(Bounds(276,276), Bounds(372,368))) {
            assertTrue(mediaRequest(card, Kind.Shelf, Options(), size).urls(card).first().endsWith("/b.jpg"))
        }
        assertTrue(mediaRequest(card, Kind.Stack, Options(), Bounds(176,276)).urls(card).first().endsWith("/b.jpg"))
    }

    @Test fun stackAndShelfStayInTheSameFolderWithIndependentPaging() {
        val entries = (1L..9L).map { entry.copy(id = it) }
        val now = Instant.parse("2026-12-29T15:59:00Z").atZone(zone)
        val members = setOf(1L, 3L, 4L, 6L, 8L)
        val opt = Options(categoryId = 4L, rotation = Rotation.MANUAL)
        fun group(o: Options, ids: Set<Long>? = members, kind: Kind = Kind.Stack) =
            o.libraryCards(entries, ids, false, 3, now, kind)
        assertEquals(listOf(1L, 3L, 4L), group(opt).map { it.entry.id })
        assertEquals(listOf(true,false,false), group(opt).map { it.swapGroup })
        assertEquals(listOf(6L, 8L, 1L), group(opt.copy(offset = 1, posters = true)).map { it.entry.id })
        assertEquals(3L, group(opt.copy(offset = 1), kind = Kind.Shelf).single().entry.id)
        assertEquals(1L, group(opt, setOf(1L)).single().entry.id)
        assertFalse(group(opt, setOf(1L)).single().swapGroup)
        assertTrue(group(opt, emptySet()).isEmpty())
        assertTrue(group(opt, null).isEmpty())
        assertEquals(listOf(3L,1L), group(opt.copy(offset=1),setOf(1L,3L)).map { it.entry.id })
    }

    @Test fun stackRotatesWholeGroupsAtBoundariesAndRespectsVisibility() {
        val now = Instant.parse("2026-12-29T15:59:00Z").atZone(zone)
        val entries = (1L..8L).map { entry.copy(id = it, favorite = it < 8,
            watchStatus = if (it == 7L) "dropped" else "watching") }
        for (rotation in Rotation.entries) {
            val opt = Options(rotation = rotation, shelfScope = ShelfScope.FAVORITES)
            fun ids(time: java.time.ZonedDateTime) =
                opt.libraryCards(entries, null, true, 3, time, Kind.Stack).map { it.entry.id }
            assertEquals(ids(now), ids(now.minusMinutes(5)))
            val next = ids(now.plusMinutes(1))
            if (rotation == Rotation.MANUAL) assertEquals(ids(now), next)
            else assertEquals((1L..6L).toSet(), (ids(now) + next).toSet())
        }
    }

    @Test fun shelfFolderMembershipSurvivesRenameAndNeverFallsBackToAll() {
        val selected = Options(categoryId = 5L)
        assertTrue(selected.acceptsShelfEntry(entry, setOf(entry.id, 2L)))
        assertFalse(selected.acceptsShelfEntry(entry, setOf(2L)))
        assertFalse(selected.acceptsShelfEntry(entry, emptySet()))
        assertFalse(selected.acceptsShelfEntry(entry, null))
        assertEquals(5L, selected.normalized(Kind.Shelf).categoryId)
        assertTrue(Options().acceptsShelfEntry(entry, null))
        assertFalse(Options(shelfScope = ShelfScope.FAVORITES).acceptsShelfEntry(entry, null))
    }

    @Test fun savedPosterShapeSurvivesResizeAndOldPostersKeepTheirArches() {
        assertEquals(PosterShape.ARCH, PosterShape.fromSaved(null))
        assertEquals(PosterShape.ARCH, PosterShape.fromSaved("unknown"))
        for (shape in PosterShape.entries) {
            val choice = Options(posters = true, posterShape = PosterShape.fromSaved(shape.name))
            for (kind in listOf(Kind.Next, Kind.Watch, Kind.Stack)) {
                assertEquals(shape, choice.normalized(kind).posterShape)
                assertTrue(choice.usesPosters(kind))
                assertEquals(shape, choice.copy(posters = false).normalized(kind).posterShape)
            }
        }
    }

    @Test fun posterShapesHaveIndependentSilhouettesAndSafeInsets() {
        for (height in listOf(118, 138, 164, 177, 308, 420)) {
            fun tile(shape: PosterShape, index: Int) = shape.layout(Kind.Next, index, 118, height, 1.2f)
            val regular = tile(PosterShape.REGULAR, 0)
            assertEquals(regular, tile(PosterShape.REGULAR, 1))
            assertEquals(regular.topLeft, regular.bottomRight)
            assertEquals(tile(PosterShape.ARCH, 0).topLeft, tile(PosterShape.ARCH, 1).bottomLeft)
            val leaf = tile(PosterShape.LEAF, 0)
            assertEquals(leaf.bottom, tile(PosterShape.LEAF, 1).top)
            assertEquals(height, leaf.top + leaf.height + leaf.bottom)
            assertTrue(leaf.topLeft > leaf.topRight)
            assertEquals(leaf.topLeft, tile(PosterShape.LEAF, 1).topRight)
            if (height >= 177) assertTrue(leaf.bottom > 0)
            assertTrue(tile(PosterShape.TICKET, 1).stub in 48..height - 40)
        }
    }

    @Test fun posterColumnsRespondToWidthAndFontScale() {
        assertEquals(1, Bounds(164, 164).posterCount())
        assertEquals(1, Bounds(176, 276).posterCount())
        assertEquals(2, Bounds(276, 276).posterCount())
        assertEquals(3, Bounds(356, 172).posterCount())
        assertEquals(3, Bounds(372, 368).posterCount())
        assertEquals(2, Bounds(372, 368, 1.4f).posterCount())
        assertEquals(3, Bounds(960, 510).posterCount())
    }

    @Test fun posterModeRequestsOnlyWorkArtAndNoSynopsisAtEverySize() {
        val card = Card(entry.copy(posterPath = "/poster.jpg", backdropPath = "/landscape.jpg"),
            "第1集", episode = 1, stillPath = "/still.jpg")
        for (kind in listOf(Kind.Next, Kind.Watch, Kind.Stack)) {
            val choice = Options(posters = true).normalized(kind)
            for (size in listOf(Bounds(164,164), Bounds(276,276), Bounds(372,368))) {
                val request = mediaRequest(card, kind, choice, size)
                assertTrue(request.pictures && request.posterOnly)
                assertFalse(request.synopsis)
                assertNull(request.card.episode)
                assertTrue(request.urls(card).single().endsWith("/poster.jpg"))
                assertTrue(request.urls(card.copy(entry = card.entry.copy(posterPath = null))).isEmpty())
                assertFalse(mediaRequest(card, kind, choice.copy(images = false), size).pictures)
            }
        }
        assertFalse(Options(posters = true).usesPosters(Kind.Shelf))
        assertFalse(Options().usesPosters(Kind.Next))
    }

    @Test fun compactPagingBelongsToOnlyTheTwoAiringStyles() {
        val square = Bounds(164, 164)
        for (style in 0..1) {
            val opt = Options(compactStyle = style)
            assertTrue(opt.pagesSchedule(square))
            assertFalse(opt.copy(posters = true).pagesSchedule(square))
            assertFalse(opt.pagesSchedule(Bounds(176,276)))
            assertFalse(opt.pagesSchedule(Bounds(356,172)))
        }
        assertFalse(Options(compactStyle = 2).pagesSchedule(square))
    }

    @Test fun pageMovesByEpisodeAndSurvivesScheduleChanges() {
        val events = (1..4).map { n -> Card(entry, "第1季 · 第${n}集", "1/4\n下午10:30", season = 1, episode = n) }
        assertNull(emptyList<Card>().airingPage(null))
        assertNull(events.take(1).airingPage(null)!!.page)
        var cursor: String? = null
        for (i in events.indices) {
            val selected = events.airingPage(cursor)!!
            assertEquals(i+1, selected.episode)
            assertEquals("1月4日", selected.displayDay())
            assertEquals(i, selected.page!!.index)
            assertEquals(4, selected.page.count)
            cursor = selected.page.nextCursor
        }
        assertNull(cursor)
        assertEquals(1, events.airingPage(cursor)!!.episode)
        assertEquals(3, events.drop(1).airingPage(events[2].airingKey)!!.episode)
        assertEquals(2, events.drop(1).airingPage(events[0].airingKey)!!.episode)
        assertEquals("明天", events[0].copy(time="明天\n待定").displayDay())
    }

    @Test fun posterScheduleShowsOneUpcomingEpisodePerWork() {
        val now = Instant.parse("2026-12-28T16:00:00Z").toEpochMilli()
        fun series(id: Long, episodes: IntRange) = entry.copy(id = id, nextAirDate = "2026-12-29",
            episodesJson = Json.encodeToString(episodes.map { EpisodeInfo(it, 1, "Episode $it", "2026-12-29") }),
            nextAirSeason = 1, nextAirEpisode = episodes.first, upcomingAirJson = AiringCodec.encode(
                episodes.map { AiringEpisode(now + it * 60000L, 1, it, null, "2026-12-29") }
            ))
        val entries = listOf(series(1L, 1..5), series(2L, 6..6), series(3L, 7..7))
        val posters = upcoming(entries, now, zone, clock, distinctWorks = true)
        assertEquals(listOf(1L, 2L, 3L), posters.map { it.entry.id })
        assertEquals(1, posters.first().episode)
        assertEquals(5, upcoming(entries, now, zone, clock).size)
        val pages = upcoming(entries, now, zone, clock, limit = Int.MAX_VALUE)
        assertEquals(7, pages.size)
        val fourth = pages.airingPage(pages[3].airingKey)!!
        assertEquals(4, fourth.page!!.count)
        assertNull(fourth.page.nextCursor)
        assertEquals(1, pages.airingPage(pages[4].airingKey)!!.episode)
        assertEquals(1, pages.airingPage(pages.last().airingKey)!!.episode)
        assertEquals(5, pages[4].episode) // Large lists retain their fifth event.
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val slots = entries.flatMap { it.scheduleSlots(day) }
        for (card in pages + posters) {
            val target = slots.single { it.key == card.scheduleTarget }
            assertEquals(card.entry.id, target.entry.id)
            assertEquals(card.season, target.season)
            assertEquals(card.episode, target.number)
        }
        assertNull(Card(entry, "在看").scheduleTarget)
        assertNull(watchCard(entry, emptyList(), zone, clock).scheduleTarget)
    }

    @Test fun compactLoopIsBoundedAndWrapsForEveryQueueLength() {
        for (count in 1..9) {
            val queue = (1..count).map { Card(entry, "", season = 2, episode = it) }
            val visible = minOf(count, 4)
            var cursor: String? = null
            repeat(visible * 2) { i ->
                val card = queue.airingPage(cursor)!!
                assertEquals(i % visible + 1, card.episode)
                if (count == 1) assertNull(card.page) else assertEquals(visible, card.page!!.count)
                cursor = card.page?.nextCursor
            }
        }
    }
}
