package com.example.ui.components

import com.example.data.model.HeadingBlock
import com.example.data.model.Note
import com.example.data.model.NoteType
import com.example.data.model.PlumeDocument
import java.text.Normalizer

data class HeadingAnchor(
    val blockId: String,
    val level: Int,
    val text: String,
    val slug: String,
    val blockIndex: Int = 0
)

data class ParsedInternalLink(
    val noteId: String,
    val targetId: String?
)

object InternalLinkHelper {
    private val fenceRegex = Regex("""^ {0,3}(`{3,}|~{3,})""")
    private val fenceCloseRegex = Regex("""^ {0,3}(?:`{3,}|~{3,})\s*$""")
    private val headingRegex = Regex("""^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val internalUrlRegex = Regex("""^plume://note/([a-zA-Z0-9_-]+)(?:#([a-zA-Z0-9_-]+))?$""", RegexOption.IGNORE_CASE)
    private val diacriticsRegex = Regex("""[\u0300-\u036f]""")
    private val nonSlugRegex = Regex("""[^a-z0-9\s-]""")
    private val spacesRegex = Regex("""\s+""")
    private val multiDashRegex = Regex("""-+""")

    fun slugify(text: String): String {
        val decomposed = Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        return decomposed
            .replace(diacriticsRegex, "")
            .replace(nonSlugRegex, "")
            .trim()
            .replace(spacesRegex, "-")
            .replace(multiDashRegex, "-")
            .ifBlank { "section" }
    }

    fun extractHeadings(document: PlumeDocument): List<HeadingAnchor> {
        val result = mutableListOf<HeadingAnchor>()
        val seen = mutableMapOf<String, Int>()
        document.blocks.forEachIndexed { idx, block ->
            if (block !is HeadingBlock) return@forEachIndexed
            val text = BlockDocumentCodec.runsPlainText(block.runs).trim()
            if (text.isEmpty()) return@forEachIndexed
            val base = slugify(text)
            val count = seen[base] ?: 0
            seen[base] = count + 1
            val slug = if (count == 0) base else "$base-${count + 1}"
            result.add(
                HeadingAnchor(
                    blockId = block.id,
                    level = block.level.coerceIn(1, 6),
                    text = text,
                    slug = slug,
                    blockIndex = idx
                )
            )
        }
        return result
    }

    fun extractHeadings(note: Note): List<HeadingAnchor> {
        if (note.documentJson.isNotBlank()) {
            val doc = BlockDocumentCodec.decode(note.documentJson)
            return extractHeadings(doc)
        }
        return extractHeadingsFromMarkdown(note.content)
    }

    fun extractHeadings(
        content: String,
        type: NoteType = NoteType.MARKDOWN,
        documentJson: String = ""
    ): List<HeadingAnchor> {
        if (documentJson.isNotBlank()) {
            return extractHeadings(BlockDocumentCodec.decode(documentJson))
        }
        return if (type == NoteType.MARKDOWN) {
            extractHeadingsFromMarkdown(content)
        } else {
            extractHeadings(BlockDocumentCodec.fromMarkdown(content))
        }
    }

    fun extractHeadingsFromMarkdown(markdown: String): List<HeadingAnchor> {
        val result = mutableListOf<HeadingAnchor>()
        val seen = mutableMapOf<String, Int>()
        var inFence = false
        var fenceChar = ' '

        markdown.lines().forEachIndexed { lineIndex, line ->
            val fenceMatch = fenceRegex.find(line)
            if (fenceMatch != null) {
                val marker = fenceMatch.groupValues[1][0]
                if (!inFence) {
                    inFence = true
                    fenceChar = marker
                } else if (marker == fenceChar && fenceCloseRegex.matches(line)) {
                    inFence = false
                    fenceChar = ' '
                }
                return@forEachIndexed
            }
            if (inFence) return@forEachIndexed

            val match = headingRegex.find(line) ?: return@forEachIndexed
            val level = match.groupValues[1].length
            val text = match.groupValues[2].trim()
            val base = slugify(text)
            val count = seen[base] ?: 0
            seen[base] = count + 1
            val slug = if (count == 0) base else "$base-${count + 1}"
            result.add(
                HeadingAnchor(
                    blockId = slug,
                    level = level,
                    text = text,
                    slug = slug,
                    blockIndex = lineIndex
                )
            )
        }
        return result
    }

    fun resolveTargetBlockId(doc: PlumeDocument, targetIdOrSlug: String?): String? {
        if (targetIdOrSlug.isNullOrBlank()) return null
        if (doc.blocks.any { it.id == targetIdOrSlug }) return targetIdOrSlug
        return extractHeadings(doc).firstOrNull { it.slug == targetIdOrSlug }?.blockId
    }

    fun buildLink(noteId: String, blockId: String? = null): String =
        if (!blockId.isNullOrBlank()) "plume://note/$noteId#$blockId" else "plume://note/$noteId"

    fun parseLink(raw: String): ParsedInternalLink? {
        val match = internalUrlRegex.matchEntire(raw.trim()) ?: return null
        val noteId = match.groupValues[1]
        val targetId = match.groupValues[2].ifBlank { null }
        return ParsedInternalLink(noteId = noteId, targetId = targetId)
    }

    fun isInternalLink(raw: String): Boolean = parseLink(raw) != null
}
