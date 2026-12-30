package com.example.data.sync

import com.example.data.model.NoteAttachmentCodec
import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.data.model.ParagraphBlock
import com.example.ui.components.BlockDocumentCodec

internal object SafMarkdown {
    fun isFormattedSimple(note: NoteEntity): Boolean {
        if (note.isVaulted || note.type != NoteType.SIMPLE || note.documentJson.isBlank()) return false
        val doc = BlockDocumentCodec.decode(note.documentJson)
        return doc.blocks.any { blk ->
            when (blk) {
                is ParagraphBlock -> blk.runs.any { !it.marks.isEmpty() }
                else -> true
            }
        }
    }

    fun render(note: NoteEntity): String {
        val body = if (note.documentJson.isNotBlank()) {
            BlockDocumentCodec.toMarkdown(BlockDocumentCodec.decode(note.documentJson))
        } else {
            note.content
        }
        val title = note.title.trim()
        return if (title.isEmpty()) body else "# $title\n\n$body"
    }

    /** Rebuilds a canonical PlumeDocument JSON + plain text from a Markdown string. */
    fun parse(markdown: String, attachmentsJson: String = ""): Pair<String, String> {
        val attachments = NoteAttachmentCodec.decode(attachmentsJson)
        val doc = BlockDocumentCodec.fromMarkdown(markdown, attachments = attachments)
        return BlockDocumentCodec.toPlainText(doc) to BlockDocumentCodec.encode(doc)
    }
}
