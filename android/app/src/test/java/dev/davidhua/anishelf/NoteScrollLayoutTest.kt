package dev.davidhua.anishelf.widget

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.TextView
import androidx.compose.material3.darkColorScheme
import dev.davidhua.anishelf.AniShelfApp
import dev.davidhua.anishelf.R
import dev.davidhua.anishelf.data.AiringCodec
import dev.davidhua.anishelf.data.AiringEpisode
import dev.davidhua.anishelf.data.EntryEntity
import dev.davidhua.anishelf.data.LibraryNote
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteScrollLayoutTest {
    @Test fun widgetStylesInflateWithLibraryData() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val tomorrow = ZonedDateTime.now().plusDays(1)
        repeat(4) { index ->
            app.container.db.entryDao().insert(EntryEntity(
                dedupeKey = "widget-$index",
                title = "作品 ${index + 1}",
                watchStatus = "watching",
                totalEpisodes = 12,
                currentEpisode = 5,
                overview = "这是一段用于验证布局的作品简介。",
                nextAirDate = tomorrow.toLocalDate().toString(),
                nextAirSeason = 1,
                nextAirEpisode = 6,
                upcomingAirJson = AiringCodec.encode(listOf(AiringEpisode(tomorrow.toInstant().toEpochMilli(), 1, 6, null, tomorrow.toLocalDate().toString())))
            ))
        }

        val renderer = WidgetRenderer(app)
        val host = AppWidgetHostView(app)
        for (size in listOf(Bounds(164, 164), Bounds(356, 172), Bounds(176, 276), Bounds(372, 368))) {
            for (kind in Kind.entries.filter { it != Kind.Notes }) {
                val styles = if (size.compact) kind.compact else kind.wide
                val options = styles.indices.map { Options(compactStyle = it, wideStyle = it, images = false) } +
                    PosterShape.entries.map { Options(posters = true, posterShape = it, images = false) }
                        .filter { it.usesPosters(kind) }
                for (choice in options) {
                    val views = renderer.render(7, kind, choice, size)
                    assertEquals("widget $kind at $size", R.layout.widget_column, views.layoutId)
                    views.apply(app, host)
                }
            }
        }
    }

    @Test fun widgetsRenderAnEmptyLibraryAndThenUseOnlyAvailableWorksAndNotes() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val entries = app.container.db.entryDao()
        entries.getAllOnce().forEach { entries.delete(it.id) }
        val host = AppWidgetHostView(app)
        val bounds = Bounds(372, 368)
        val options = Options(images = false, rotation = Rotation.MANUAL)
        suspend fun render(kind: Kind, choice: Options = options, size: Bounds = bounds): View =
            WidgetRenderer(app).render(7, kind, choice, size).apply(app, host)

        val emptyMessages = mapOf(
            Kind.Shelf to "打开资料库添加作品",
            Kind.Stack to "打开资料库添加作品",
            Kind.Watch to "暂无在看作品",
            Kind.Next to "暂无后续播出",
            Kind.Notes to "打开笔记本，写下第一条笔记"
        )
        for ((kind, message) in emptyMessages) {
            val view = render(kind, options.copy(posters = true))
            val empty = requireNotNull(view.findViewById<TextView>(R.id.widget_empty)) { "Missing empty state for $kind" }
            assertEquals(message, empty.text.toString())
            assertTrue(empty.isClickable)
        }

        repeat(2) { index ->
            val title = "作品 ${index + 1}"
            val id = entries.insert(EntryEntity(dedupeKey = title, title = title))
            val expected = (1..index + 1).map { "作品 $it" }.toSet()
            for (posters in listOf(false, true)) {
                val view = render(Kind.Stack, options.copy(posters = posters))
                val container = view.findViewById<ViewGroup>(
                    if (posters) R.id.widget_poster_strip else R.id.widget_column
                )
                assertEquals(expected.size, container.childCount)
                val titles = (0 until container.childCount).map { row ->
                    val card = container.getChildAt(row)
                    assertTrue(card.findViewById<View>(R.id.widget_body).isClickable)
                    card.findViewById<TextView>(R.id.widget_title).text.toString()
                }
                assertEquals(expected, titles.toSet())
            }
            for (size in listOf(bounds, Bounds(356, 172))) {
                val featured = render(Kind.Shelf, size = size)
                assertTrue(featured.findViewById<TextView>(R.id.widget_title).text.toString() in expected)
                assertEquals(if (index == 0) View.GONE else View.VISIBLE,
                    featured.findViewById<View>(R.id.widget_swap).visibility)
            }
            val emptyFolder = render(Kind.Stack, options.copy(categoryId = 999))
            assertEquals("此分类暂无作品，请检查展示范围",
                emptyFolder.findViewById<TextView>(R.id.widget_empty).text.toString())
            if (index == 0) {
                assertEquals(emptyMessages[Kind.Notes],
                    render(Kind.Notes).findViewById<TextView>(R.id.widget_empty).text.toString())
            }

            entries.updateNotes(id, "今天的观看笔记 $title", index + 1L)
            val notes = render(Kind.Notes)
            assertEquals(View.VISIBLE, notes.findViewById<View>(R.id.first_note_row).visibility)
            assertEquals(if (index == 0) View.GONE else View.VISIBLE,
                notes.findViewById<View>(R.id.second_note_row).visibility)
        }
    }

    @Test fun longNotesFitTheirTextAndScrollIndependently() {
        val app = RuntimeEnvironment.getApplication() as AniShelfApp
        val notes = listOf(
            LibraryNote(1, "玻璃灯塔", 1, 6, "0:51 雾里传来第一声汽笛。\n01：18 灯塔亮了，信号却断了。\n镜头转向空荡荡的码头。\n原来那封信一直放在窗边。\n第五行\n第六行\n末行"),
            LibraryNote(2, "彗星铁道", 2, 9, "# 末班列车\n「下一站就是春天。」\n这一句让我想起了第一集。\n原来那封信一直放在窗边。\n第五行\n第六行\n末行")
        )
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val density = app.resources.displayMetrics.density
        fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY)
        for ((height, count) in listOf(172 to 1, 276 to 2, 172 to 2, 368 to 2, 72 to 1)) {
            val bounds = Bounds(356, height)
            val host = AppWidgetHostView(activity)
            activity.setContentView(host)
            val view = app.noteCards(7, notes.take(count), bounds, darkColorScheme(), false).apply(app, host)
            host.addView(view)
            view.measure(exact(bounds.width), exact(height))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            val lists = listOf(R.id.first_note_scroll, R.id.second_note_scroll).take(count)
                .map { view.findViewById<ListView>(it) }
            for (list in lists) {
                assertEquals(7, list.count)
                fun checkRows() {
                    assertTrue(list.childCount > 0)
                    for (i in 0 until list.childCount) {
                        val text = list.getChildAt(i).findViewById<TextView>(R.id.note_excerpt)
                        val space = text.height - text.paddingTop - text.paddingBottom
                        assertTrue("height=$height count=$count space=$space need=${text.layout.height}",
                            space >= text.layout.height)
                    }
                }
                checkRows()
                val firstPageLines = NoteLayout(bounds.copy(height = height / count)).lines
                val row = list.getChildAt(firstPageLines - 1)
                assertTrue(row.bottom - row.findViewById<TextView>(R.id.note_excerpt).paddingBottom
                    <= list.height - list.paddingBottom)
                assertTrue(list.canScrollVertically(1))
                // Send a drag through the entire RemoteViews hierarchy, including
                // the clickable outer card. A launcher may still intercept this.
                val start = SystemClock.uptimeMillis()
                val area = Rect()
                list.getDrawingRect(area)
                (view as ViewGroup).offsetDescendantRectToMyCoords(list, area)
                fun touch(action: Int, fraction: Float, elapsed: Long) {
                    val event = MotionEvent.obtain(start, start + elapsed, action,
                        area.exactCenterX(), area.top + list.height * fraction, 0)
                    view.dispatchTouchEvent(event)
                    event.recycle()
                }
                touch(MotionEvent.ACTION_DOWN, .85f, 0)
                touch(MotionEvent.ACTION_MOVE, .55f, 100)
                touch(MotionEvent.ACTION_MOVE, .15f, 200)
                touch(MotionEvent.ACTION_CANCEL, .15f, 240)
                assertTrue("drag height=$height count=$count area=$area", list.canScrollVertically(-1))

                // ListView caps one scroll step at the viewport height.
                repeat(list.count) { list.scrollListBy(list.height) }
                checkRows()
                assertEquals(list.count - 1, list.lastVisiblePosition)
                assertFalse(list.canScrollVertically(1))
                assertTrue(list.canScrollVertically(-1))
                lists.filter { it != list }.forEach { assertFalse(it.canScrollVertically(-1)) }
                val last = list.getChildAt(list.childCount - 1)
                assertEquals("末行", last.findViewById<TextView>(R.id.note_excerpt).text.toString())
                assertTrue(last.bottom <= list.height - list.paddingBottom)
                repeat(list.count) { list.scrollListBy(-list.height) }
                assertFalse(list.canScrollVertically(-1))
            }
        }
    }
}
