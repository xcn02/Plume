package com.example

import com.example.data.model.BlockListStyle
import com.example.data.model.ListBlock
import com.example.data.model.ListItemData
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.TaskRecurrence
import com.example.data.model.TextRun
import com.example.features.drawing.DrawingNormRect
import com.example.features.drawing.DrawingPoint
import com.example.features.drawing.DrawingStroke
import com.example.features.drawing.DrawingTool
import com.example.features.drawing.clipStrokesByRect
import com.example.features.tasks.DueBucket
import com.example.features.tasks.TasksManager
import com.example.ui.components.BlockDocumentCodec
import com.example.ui.components.InNoteSearchHelper
import com.example.ui.components.MarkdownExcerptHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class PlumeV2FixesTest {

    @Test
    fun `clipStrokesByRect splits crossing stroke strictly at rectangle edges`() {
        val crossing = DrawingStroke(
            id = "cross",
            tool = DrawingTool.PEN,
            colorArgb = 0xFF000000L,
            strokeWidth = 0.004f,
            points = listOf(
                DrawingPoint(0.0f, 0.5f),
                DrawingPoint(1.0f, 0.5f)
            )
        )
        val rect = DrawingNormRect(minX = 0.25f, minY = 0.25f, maxX = 0.75f, maxY = 0.75f)
        val result = clipStrokesByRect(listOf(crossing), rect)

        assertEquals(1, result.selectedIds.size)
        assertEquals(3, result.strokes.size)
        val inside = result.strokes.first { it.id in result.selectedIds }
        assertEquals(0.25f, inside.points.first().x, 1e-4f)
        assertEquals(0.75f, inside.points.last().x, 1e-4f)
    }

    @Test
    fun `tasks buckets recurrence toggle and move work accurately in local time`() {
        fun localTime(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
            return Calendar.getInstance().apply {
                set(year, monthZeroBased, day, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val now = localTime(2026, Calendar.JUNE, 10, 10, 0)
        val overdue = localTime(2026, Calendar.JUNE, 10, 8, 0)
        val laterToday = localTime(2026, Calendar.JUNE, 10, 18, 0)
        val tomorrow = localTime(2026, Calendar.JUNE, 11, 9, 0)
        val thisWeek = localTime(2026, Calendar.JUNE, 14, 9, 0)
        val nextMonth = localTime(2026, Calendar.JULY, 10, 9, 0)

        assertEquals(DueBucket.OVERDUE, TasksManager.bucketForTimestamp(overdue, now))
        assertEquals(DueBucket.TODAY, TasksManager.bucketForTimestamp(laterToday, now))
        assertEquals(DueBucket.TOMORROW, TasksManager.bucketForTimestamp(tomorrow, now))
        assertEquals(DueBucket.THIS_WEEK, TasksManager.bucketForTimestamp(thisWeek, now))
        assertEquals(DueBucket.LATER, TasksManager.bucketForTimestamp(nextMonth, now))
        assertEquals(DueBucket.NONE, TasksManager.bucketForTimestamp(null, now))

        val nextDaily = TasksManager.computeNextRecurrence(overdue, TaskRecurrence.DAILY, now)
        assertTrue(nextDaily > now)

        val doc = PlumeDocument(
            blocks = listOf(
                ListBlock(
                    id = "b1",
                    style = BlockListStyle.CHECKLIST,
                    items = listOf(
                        ListItemData(
                            id = "i1",
                            indent = 0,
                            checked = false,
                            runs = listOf(TextRun(text = "Sport")),
                            dueAt = overdue,
                            reminderAt = overdue - 15 * 60_000L,
                            recurrence = TaskRecurrence.DAILY
                        )
                    )
                )
            )
        )

        val (toggledDoc, scheduledNext) = TasksManager.toggleTaskWithRecurrence(doc, "b1", "i1", now)
        val toggledItem = (toggledDoc.blocks.first() as ListBlock).items.first()
        assertFalse(toggledItem.checked)
        assertNotNull(scheduledNext)
        assertEquals(scheduledNext, toggledItem.dueAt)
        assertTrue((toggledItem.dueAt ?: 0L) > now)
        assertEquals((toggledItem.dueAt ?: 0L) - 15 * 60_000L, toggledItem.reminderAt)

        val target = PlumeDocument(blocks = listOf(ParagraphBlock(id = "p1")))
        val moved = TasksManager.moveTaskBetweenDocuments(doc, target, "b1", "i1")
        assertNotNull(moved)
        val (updatedSource, updatedTarget) = moved!!
        assertTrue(updatedSource.blocks.none { it is ListBlock && it.items.any { it.id == "i1" } })
        val targetList = updatedTarget.blocks.first() as ListBlock
        assertEquals("Sport", targetList.items.first().runs.joinToString("") { it.text })
    }

    @Test
    fun `parseInlineMarkdownToRuns recursively stacks marks and handles s and del tags`() {
        val raw = """<u><mark style="background-color:#FFF176">***combo***</mark></u> <s>raye</s> <del>suppr</del>"""
        val runs = BlockDocumentCodec.parseInlineMarkdownToRuns(raw)

        val combo = runs.firstOrNull { it.text == "combo" }
        assertNotNull(combo)
        assertTrue(combo!!.marks.bold)
        assertTrue(combo.marks.italic)
        assertTrue(combo.marks.underline)
        assertEquals("#FFF176", combo.marks.highlightColor)

        val strike = runs.firstOrNull { it.text == "raye" }
        assertNotNull(strike)
        assertTrue(strike!!.marks.strikethrough)

        val deleted = runs.firstOrNull { it.text == "suppr" }
        assertNotNull(deleted)
        assertTrue(deleted!!.marks.strikethrough)
    }

    @Test
    fun `InNoteSearchHelper matches accent-insensitively and preserves original offsets`() {
        assertEquals("cafe resume ecole", InNoteSearchHelper.normalize("Café résumé ÉCOLE"))

        val text = "Allons au café pour le résumé."
        val matches = InNoteSearchHelper.findMatches(text, "cafe")
        assertEquals(1, matches.size)
        assertEquals("café", text.substring(matches.first()))

        val resumeMatches = InNoteSearchHelper.findMatches(text, "RESUME")
        assertEquals(1, resumeMatches.size)
        assertEquals("résumé", text.substring(resumeMatches.first()))
    }

    @Test
    fun `MarkdownExcerptHelper decodes nbsp and numeric HTML entities cleanly`() {
        val cleaned = MarkdownExcerptHelper.clean("1235\n&nbsp;\n&#160;\n&#xA0;\nHello&#33;")
        assertFalse(cleaned.contains("&nbsp;", ignoreCase = true))
        assertFalse(cleaned.contains("&#160;"))
        assertFalse(cleaned.contains("&#xA0;", ignoreCase = true))
        assertTrue(cleaned.contains("1235"))
        assertTrue(cleaned.contains("Hello!"))
    }
}
