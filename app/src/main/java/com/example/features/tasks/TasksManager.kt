package com.example.features.tasks

import com.example.data.model.BlockListStyle
import com.example.data.model.ListBlock
import com.example.data.model.ListItemData
import com.example.data.model.Note
import com.example.data.model.NoteColor
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.TextRun
import com.example.ui.components.BlockDocumentCodec

data class PlumeTaskItem(
    val noteId: String,
    val noteTitle: String,
    val noteColor: NoteColor,
    val blockId: String,
    val itemId: String,
    val text: String,
    val checked: Boolean,
    val indent: Int,
    val noteUpdatedAt: Long
)

data class TaskTargetNote(
    val id: String,
    val title: String,
    val color: NoteColor,
    val hasChecklist: Boolean,
    val updatedAt: Long
)

object TasksManager {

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
                        noteUpdatedAt = note.updatedAt
                    )
                }
            }
        }
        return result.sortedWith(
            compareBy<PlumeTaskItem> { it.checked }
                .thenByDescending { it.noteUpdatedAt }
        )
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

    fun addTaskToDocument(doc: PlumeDocument, taskText: String): PlumeDocument {
        val clean = taskText.trim()
        if (clean.isEmpty()) return doc
        val newItem = ListItemData(
            checked = false,
            indent = 0,
            runs = listOf(TextRun(text = clean))
        )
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
}
