package com.example.ui.components

import java.text.Normalizer

data class HeadingAnchor(
    val level: Int,
    val text: String,
    val slug: String,
    val lineIndex: Int
)

data class ParsedInternalLink(
    val noteId: String,
    val slug: String?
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

    fun extractHeadings(markdown: String): List<HeadingAnchor> {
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
            result.add(HeadingAnchor(level = level, text = text, slug = slug, lineIndex = lineIndex))
        }
        return result
    }

    fun buildLink(noteId: String, slug: String? = null): String =
        if (!slug.isNullOrBlank()) "plume://note/$noteId#$slug" else "plume://note/$noteId"

    fun parseLink(raw: String): ParsedInternalLink? {
        val match = internalUrlRegex.matchEntire(raw.trim()) ?: return null
        val noteId = match.groupValues[1]
        val slug = match.groupValues[2].ifBlank { null }
        return ParsedInternalLink(noteId = noteId, slug = slug)
    }

    fun isInternalLink(raw: String): Boolean = parseLink(raw) != null
}
