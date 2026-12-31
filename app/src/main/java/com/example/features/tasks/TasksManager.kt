package com.example.features.tasks

import com.example.data.model.BlockListStyle
import com.example.data.model.ListBlock
import com.example.data.model.ListItemData
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.TaskRecurrence
import com.example.data.model.TextRun
import com.example.ui.components.BlockDocumentCodec
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DueBucket {
    OVERDUE,
    TODAY,
    TOMORROW,
    THIS_WEEK,
    LATER,
    NONE
}

val DUE_BUCKET_ORDER: List<DueBucket> = listOf(
    DueBucket.OVERDUE,
    DueBucket.TODAY,
    DueBucket.TOMORROW,
    DueBucket.THIS_WEEK,
    DueBucket.LATER,
    DueBucket.NONE
)

data class TaskMetaPatch(
    val updateDueAt: Boolean = false,
    val dueAt: Long? = null,
    val updateReminderAt: Boolean = false,
    val reminderAt: Long? = null,
    val updateRecurrence: Boolean = false,
    val recurrence: TaskRecurrence? = null
)

data class PlumeTaskItem(
    val noteId: String,
    val noteTitle: String,
    val noteColor: NoteColor,
    val blockId: String,
    val itemId: String,
    val text: String,
    val checked: Boolean,
    val indent: Int,
    val noteUpdatedAt: Long,
    val dueAt: Long? = null,
    val reminderAt: Long? = null,
    val recurrence: TaskRecurrence? = null
)

data class PlumeReminderItem(
    val noteId: String,
    val noteTitle: String,
    val noteColor: NoteColor,
    val reminderAt: Long
)

data class TaskTargetNote(
    val id: String,
    val title: String,
    val color: NoteColor,
    val hasChecklist: Boolean,
    val updatedAt: Long
)

object TasksManager {

    fun startOfLocalDay(timestamp: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestamp
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun bucketForTimestamp(timestamp: Long?, now: Long = System.currentTimeMillis()): DueBucket {
        if (timestamp == null) return DueBucket.NONE
        val todayStart = startOfLocalDay(now)
        val dayMs = 86_400_000L
        val tomorrowStart = todayStart + dayMs
        val dayAfterTomorrowStart = tomorrowStart + dayMs
        val weekEnd = todayStart + 7 * dayMs
        return when {
            timestamp < now && timestamp < tomorrowStart -> DueBucket.OVERDUE
            timestamp < tomorrowStart -> DueBucket.TODAY
            timestamp < dayAfterTomorrowStart -> DueBucket.TOMORROW
            timestamp < weekEnd -> DueBucket.THIS_WEEK
            else -> DueBucket.LATER
        }
    }

    fun bucketLabel(bucket: DueBucket, isFrench: Boolean): String = when (bucket) {
        DueBucket.OVERDUE -> if (isFrench) "En retard" else "Overdue"
        DueBucket.TODAY -> if (isFrench) "Aujourd’hui" else "Today"
        DueBucket.TOMORROW -> if (isFrench) "Demain" else "Tomorrow"
        DueBucket.THIS_WEEK -> if (isFrench) "Cette semaine" else "This week"
        DueBucket.LATER -> if (isFrench) "Plus tard" else "Later"
        DueBucket.NONE -> if (isFrench) "Sans échéance" else "No due date"
    }

    fun formatLocalDateTimeShort(timestamp: Long, now: Long = System.currentTimeMillis(), isFrench: Boolean = true): String {
        val todayStart = startOfLocalDay(now)
        val targetStart = startOfLocalDay(timestamp)
        val dayDiff = Math.round((targetStart - todayStart).toDouble() / 86_400_000.0).toInt()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val timeStr = timeFmt.format(Date(timestamp))
        return when (dayDiff) {
            0 -> if (isFrench) "Aujourd’hui, $timeStr" else "Today, $timeStr"
            1 -> if (isFrench) "Demain, $timeStr" else "Tomorrow, $timeStr"
            -1 -> if (isFrench) "Hier, $timeStr" else "Yesterday, $timeStr"
            else -> {
                val dateFmt = SimpleDateFormat("d MMM, HH:mm", if (isFrench) Locale.FRENCH else Locale.ENGLISH)
                dateFmt.format(Date(timestamp))
            }
        }
    }

    fun recurrenceLabel(recurrence: TaskRecurrence?, isFrench: Boolean = true): String = when (recurrence) {
        null -> if (isFrench) "Aucune" else "None"
        TaskRecurrence.DAILY -> if (isFrench) "Tous les jours" else "Daily"
        TaskRecurrence.WEEKDAYS -> if (isFrench) "Jours ouvrés" else "Weekdays"
        TaskRecurrence.WEEKLY -> if (isFrench) "Toutes les semaines" else "Weekly"
        TaskRecurrence.MONTHLY -> if (isFrench) "Tous les mois" else "Monthly"
        TaskRecurrence.YEARLY -> if (isFrench) "Tous les ans" else "Yearly"
    }

    fun computeNextRecurrence(
        baseTimestamp: Long?,
        recurrence: TaskRecurrence,
        now: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = baseTimestamp ?: now
        fun advanceOnce() {
            when (recurrence) {
                TaskRecurrence.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
                TaskRecurrence.WEEKDAYS -> {
                    do {
                        cal.add(Calendar.DAY_OF_YEAR, 1)
                    } while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                        cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                    )
                }
                TaskRecurrence.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
                TaskRecurrence.MONTHLY -> cal.add(Calendar.MONTH, 1)
                TaskRecurrence.YEARLY -> cal.add(Calendar.YEAR, 1)
            }
        }
        var guard = 0
        do {
            advanceOnce()
            guard++
        } while (cal.timeInMillis <= now && guard < 400)
        return cal.timeInMillis
    }

    fun presetLaterToday(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour < 17) {
            cal.set(Calendar.HOUR_OF_DAY, maxOf(hour + 2, 18))
            cal.set(Calendar.MINUTE, 0)
        } else {
            cal.add(Calendar.HOUR_OF_DAY, 2)
        }
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun presetTomorrowMorning(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun presetNextWeekMorning(now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 7)
            set(Calendar.HOUR_OF_DAY, 8)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun extractTasks(notes: List<Note>): List<PlumeTaskItem> {
        val result = mutableListOf<PlumeTaskItem>()
        for (note in notes) {
            if (note.isDeleted || note.isArchived || note.isVaulted) continue
            val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
            for (block in doc.blocks) {
                if (block !is ListBlock || block.style != BlockListStyle.CHECKLIST) continue
                for (item in block.items) {
                    val plain = BlockDocumentCodec.runsPlainText(item.runs).trim()
                    if (plain.isEmpty()) continue
                    result += PlumeTaskItem(
                        noteId = note.id,
                        noteTitle = note.title,
                        noteColor = note.color,
                        blockId = block.id,
                        itemId = item.id,
                        text = plain,
                        checked = item.checked,
                        indent = item.indent,
                        noteUpdatedAt = note.updatedAt,
                        dueAt = item.dueAt,
                        reminderAt = item.reminderAt,
                        recurrence = item.recurrence
                    )
                }
            }
        }
        return result.sortedWith(
            compareBy<PlumeTaskItem> { it.checked }
                .thenBy { it.dueAt ?: Long.MAX_VALUE }
                .thenByDescending { it.noteUpdatedAt }
        )
    }

    fun extractNoteReminders(notes: List<Note>): List<PlumeReminderItem> {
        return notes
            .asSequence()
            .filter { !it.isDeleted && !it.isArchived && !it.isVaulted && it.reminderAt != null }
            .map { note ->
                PlumeReminderItem(
                    noteId = note.id,
                    noteTitle = note.title,
                    noteColor = note.color,
                    reminderAt = note.reminderAt!!
                )
            }
            .sortedBy { it.reminderAt }
            .toList()
    }

    fun extractTargetNotes(notes: List<Note>): List<TaskTargetNote> {
        return notes
            .asSequence()
            .filter { !it.isDeleted && !it.isArchived && !it.isVaulted }
            .map { note ->
                val doc = BlockDocumentCodec.decodeOrFromMarkdown(note.documentJson, note.content)
                val hasChecklist = doc.blocks.any { it is ListBlock && it.style == BlockListStyle.CHECKLIST }
                TaskTargetNote(
                    id = note.id,
                    title = note.title,
                    color = note.color,
                    hasChecklist = hasChecklist,
                    updatedAt = note.updatedAt
                )
            }
            .sortedWith(
                compareByDescending<TaskTargetNote> { it.hasChecklist }
                    .thenByDescending { it.updatedAt }
            )
            .toList()
    }

    fun addTaskToDocument(
        doc: PlumeDocument,
        taskText: String,
        dueAt: Long? = null,
        reminderAt: Long? = null,
        recurrence: TaskRecurrence? = null
    ): PlumeDocument {
        val clean = taskText.trim()
        if (clean.isEmpty()) return doc
        val newItem = ListItemData(
            checked = false,
            indent = 0,
            runs = listOf(TextRun(text = clean)),
            dueAt = dueAt,
            reminderAt = reminderAt,
            recurrence = recurrence
        )
        return appendItemToChecklist(doc, newItem)
    }

    private fun appendItemToChecklist(doc: PlumeDocument, newItem: ListItemData): PlumeDocument {
        val checklistIdx = doc.blocks.indexOfFirst { it is ListBlock && it.style == BlockListStyle.CHECKLIST }
        val mutable = doc.blocks.toMutableList()
        if (checklistIdx >= 0) {
            val existing = mutable[checklistIdx] as ListBlock
            val nonBlankItems = if (
                existing.items.size == 1 &&
                BlockDocumentCodec.runsPlainText(existing.items.first().runs).isBlank()
            ) {
                emptyList()
            } else {
                existing.items
            }
            mutable[checklistIdx] = existing.copy(items = nonBlankItems + newItem)
        } else {
            val newBlock = ListBlock(
                style = BlockListStyle.CHECKLIST,
                items = listOf(newItem)
            )
            val onlyEmptyParagraph = mutable.size == 1 &&
                mutable.first() is ParagraphBlock &&
                BlockDocumentCodec.runsPlainText((mutable.first() as ParagraphBlock).runs).isBlank()
            if (onlyEmptyParagraph) {
                mutable[0] = newBlock
            } else {
                mutable.add(newBlock)
            }
        }
        return doc.copy(blocks = mutable)
    }

    fun toggleTaskInDocument(
        doc: PlumeDocument,
        blockId: String,
        itemId: String
    ): PlumeDocument {
        val nextBlocks = doc.blocks.map { blk ->
            if (blk is ListBlock && blk.style == BlockListStyle.CHECKLIST &&
                (blockId.isBlank() || blk.id == blockId)
            ) {
                val nextItems = blk.items.map { item ->
                    if (item.id == itemId) item.copy(checked = !item.checked) else item
                }
                blk.copy(items = nextItems)
            } else {
                blk
            }
        }
        return doc.copy(blocks = nextBlocks)
    }

    /**
     * Toggles a task; if it is being checked AND has a recurrence rule, keeps it unchecked
     * and advances its dueAt (and reminderAt preserving offset) to the next occurrence.
     */
    fun toggleTaskWithRecurrence(
        doc: PlumeDocument,
        blockId: String,
        itemId: String,
        now: Long = System.currentTimeMillis()
    ): Pair<PlumeDocument, Long?> {
        var nextScheduledDue: Long? = null
        val nextBlocks = doc.blocks.map { blk ->
            if (blk is ListBlock && blk.style == BlockListStyle.CHECKLIST &&
                (blockId.isBlank() || blk.id == blockId)
            ) {
                val nextItems = blk.items.map { item ->
                    if (item.id == itemId) {
                        val rec = item.recurrence
                        if (!item.checked && rec != null) {
                            val nextDue = computeNextRecurrence(item.dueAt, rec, now)
                            val reminderDelta = if (item.dueAt != null && item.reminderAt != null) {
                                item.reminderAt - item.dueAt
                            } else null
                            val nextReminder = when {
                                reminderDelta != null -> nextDue + reminderDelta
                                item.reminderAt != null -> computeNextRecurrence(item.reminderAt, rec, now)
                                else -> null
                            }
                            nextScheduledDue = nextDue
                            item.copy(
                                checked = false,
                                dueAt = nextDue,
                                reminderAt = nextReminder
                            )
                        } else {
                            item.copy(checked = !item.checked)
                        }
                    } else {
                        item
                    }
                }
                blk.copy(items = nextItems)
            } else {
                blk
            }
        }
        return doc.copy(blocks = nextBlocks) to nextScheduledDue
    }

    fun updateTaskMetaInDocument(
        doc: PlumeDocument,
        blockId: String,
        itemId: String,
        patch: TaskMetaPatch
    ): PlumeDocument {
        val nextBlocks = doc.blocks.map { blk ->
            if (blk is ListBlock && blk.style == BlockListStyle.CHECKLIST &&
                (blockId.isBlank() || blk.id == blockId)
            ) {
                val nextItems = blk.items.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            dueAt = if (patch.updateDueAt) patch.dueAt else item.dueAt,
                            reminderAt = if (patch.updateReminderAt) patch.reminderAt else item.reminderAt,
                            recurrence = if (patch.updateRecurrence) patch.recurrence else item.recurrence
                        )
                    } else {
                        item
                    }
                }
                blk.copy(items = nextItems)
            } else {
                blk
            }
        }
        return doc.copy(blocks = nextBlocks)
    }

    fun renameTaskInDocument(
        doc: PlumeDocument,
        blockId: String,
        itemId: String,
        newText: String
    ): PlumeDocument {
        val clean = newText.trim()
        if (clean.isEmpty()) return doc
        val nextBlocks = doc.blocks.map { blk ->
            if (blk is ListBlock && blk.style == BlockListStyle.CHECKLIST &&
                (blockId.isBlank() || blk.id == blockId)
            ) {
                val nextItems = blk.items.map { item ->
                    if (item.id == itemId) item.copy(runs = listOf(TextRun(text = clean))) else item
                }
                blk.copy(items = nextItems)
            } else {
                blk
            }
        }
        return doc.copy(blocks = nextBlocks)
    }

    fun deleteTaskFromDocument(
        doc: PlumeDocument,
        blockId: String,
        itemId: String
    ): PlumeDocument {
        val nextBlocks = doc.blocks.mapNotNull { blk ->
            if (blk is ListBlock && blk.style == BlockListStyle.CHECKLIST &&
                (blockId.isBlank() || blk.id == blockId)
            ) {
                val remaining = blk.items.filterNot { it.id == itemId }
                if (remaining.isEmpty()) null else blk.copy(items = remaining)
            } else {
                blk
            }
        }.ifEmpty { listOf(ParagraphBlock()) }
        return doc.copy(blocks = nextBlocks)
    }

    fun moveTaskBetweenDocuments(
        sourceDoc: PlumeDocument,
        targetDoc: PlumeDocument,
        blockId: String,
        itemId: String
    ): Pair<PlumeDocument, PlumeDocument>? {
        var found: ListItemData? = null
        for (blk in sourceDoc.blocks) {
            if (blk is ListBlock && blk.style == BlockListStyle.CHECKLIST &&
                (blockId.isBlank() || blk.id == blockId)
            ) {
                val hit = blk.items.firstOrNull { it.id == itemId }
                if (hit != null) {
                    found = hit
                    break
                }
            }
        }
        val movedItem = found ?: return null
        val updatedSource = deleteTaskFromDocument(sourceDoc, blockId, itemId)
        val updatedTarget = appendItemToChecklist(targetDoc, movedItem)
        return updatedSource to updatedTarget
    }
}
