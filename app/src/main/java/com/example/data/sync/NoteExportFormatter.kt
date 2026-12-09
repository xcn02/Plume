package com.example.data.sync

import com.example.data.model.EditorFontStyle
import com.example.data.model.Note
import com.example.data.model.NoteType
import com.example.ui.components.RichSpan
import com.example.ui.components.RichTextCodec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NoteExportFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    HTML("html", "text/html"),
    PDF("pdf", "application/pdf"),
    TEXT("txt", "text/plain")
}

object NoteExportFormatter {

    fun buildExportFilename(note: Note, format: NoteExportFormat): String {
        val rawTitle = note.title.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\n\\r]"), "_")
            .take(48)
            .trim('_')
        val base = rawTitle.ifBlank { "plume_note" }
        return "$base.${format.extension}"
    }

    fun toPlainText(note: Note): String {
        val trimmedTitle = note.title.trim()
        return if (trimmedTitle.isNotEmpty() && !note.content.startsWith(trimmedTitle)) {
            "$trimmedTitle\n\n${note.content}"
        } else {
            note.content
        }
    }

    fun toFormattedMarkdown(note: Note): String {
        val trimmedTitle = note.title.trim()
        if (note.type == NoteType.MARKDOWN) {
            val body = note.content
            return if (trimmedTitle.isNotEmpty() && !body.trimStart().startsWith("# ")) {
                "# $trimmedTitle\n\n$body"
            } else {
                body
            }
        }

        val spans = RichTextCodec.decodeSpans(note.formattingJson)
        val body = if (spans.isEmpty()) {
            note.content
        } else {
            simpleRichTextToMarkdown(note.content, spans)
        }

        val tagsLine = if (note.tags.isNotEmpty()) {
            "\n\n*Tags: ${note.tags.joinToString(" ") { "#$it" }}*"
        } else {
            ""
        }

        return buildString {
            if (trimmedTitle.isNotEmpty()) {
                append("# ").append(trimmedTitle).append("\n\n")
            }
            append(body)
            append(tagsLine)
        }
    }

    fun toFormattedHtml(note: Note): String {
        val displayTitle = escapeHtml(note.title.ifBlank { "Plume" })
        val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(note.updatedAt))
        val bgHex = colorToCssHex(note.color.lightBg.value)
        val accentHex = colorToCssHex(note.color.accent.value)
        val fontCss = when (note.fontStyleOverride) {
            EditorFontStyle.SERIF -> "Georgia, 'Times New Roman', serif"
            EditorFontStyle.MONO -> "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace"
            else -> "-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif"
        }

        val bodyHtml = if (note.type == NoteType.MARKDOWN) {
            markdownToHtml(note.content)
        } else {
            simpleRichTextToHtml(note.content, RichTextCodec.decodeSpans(note.formattingJson))
        }

        val tagsHtml = if (note.tags.isNotEmpty()) {
            "<div class=\"tags\">" +
                note.tags.joinToString(" ") { "<span class=\"tag\">#${escapeHtml(it)}</span>" } +
                "</div>"
        } else {
            ""
        }

        return """
<!DOCTYPE html>
<html lang="fr">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>$displayTitle</title>
<style>
  body {
    margin: 0;
    padding: 28px 16px;
    background: #F4F1EC;
    color: #1E1D1B;
    font-family: $fontCss;
    line-height: 1.6;
  }
  article.sheet {
    max-width: 760px;
    margin: 0 auto;
    background: $bgHex;
    border: 1px solid rgba(0, 0, 0, 0.08);
    border-radius: 16px;
    padding: 28px 32px;
    box-shadow: 0 6px 24px rgba(0, 0, 0, 0.06);
  }
  h1.note-title {
    margin: 0 0 6px 0;
    font-size: 1.85rem;
    color: #1E1D1B;
  }
  .meta {
    font-size: 0.85rem;
    color: #6B655D;
    margin-bottom: 12px;
  }
  .tags { margin-bottom: 14px; }
  .tag {
    display: inline-block;
    background: rgba(0, 0, 0, 0.06);
    color: $accentHex;
    padding: 2px 8px;
    border-radius: 999px;
    font-size: 0.8rem;
    margin-right: 6px;
  }
  hr.sep {
    border: none;
    border-top: 1px solid rgba(0, 0, 0, 0.12);
    margin: 14px 0 20px 0;
  }
  .content p { margin: 0 0 10px 0; white-space: pre-wrap; }
  .content h1, .content h2, .content h3 { color: $accentHex; margin: 16px 0 8px 0; }
  .content blockquote {
    margin: 10px 0;
    padding: 6px 14px;
    border-left: 3px solid $accentHex;
    background: rgba(0, 0, 0, 0.04);
  }
  .content pre {
    background: #ECE6DC;
    padding: 12px;
    border-radius: 8px;
    overflow-x: auto;
  }
  .content code {
    background: #ECE6DC;
    padding: 1px 5px;
    border-radius: 4px;
    font-family: ui-monospace, monospace;
  }
  .content pre code { background: transparent; padding: 0; }
  .content mark { padding: 1px 3px; border-radius: 3px; }
  .content ul { margin: 6px 0 10px 0; padding-left: 22px; }
</style>
</head>
<body>
  <article class="sheet">
    <h1 class="note-title">$displayTitle</h1>
    <div class="meta">$dateStr</div>
    $tagsHtml
    <hr class="sep" />
    <div class="content">
      $bodyHtml
    </div>
  </article>
</body>
</html>
""".trimIndent()
    }

    internal fun simpleRichTextToMarkdown(text: String, spans: List<RichSpan>, includeHtml: Boolean = true): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder()
        var index = 0
        val lines = text.split('\n')
        for ((lineIdx, line) in lines.withIndex()) {
            val lineStart = index
            val lineEnd = lineStart + line.length
            val lineSpans = spans.filter { it.start < lineEnd && it.end > lineStart }
            val maxScale = lineSpans.mapNotNull { it.fontScale }.maxOrNull() ?: 1.0f
            when {
                maxScale >= 1.45f && line.isNotBlank() -> sb.append("# ")
                maxScale >= 1.20f && line.isNotBlank() -> sb.append("## ")
            }

            if (line.isNotEmpty()) {
                val cuts = sortedSetOf(lineStart, lineEnd)
                for (sp in lineSpans) {
                    cuts.add(sp.start.coerceIn(lineStart, lineEnd))
                    cuts.add(sp.end.coerceIn(lineStart, lineEnd))
                }
                val points = cuts.toList()
                for (i in 0 until points.size - 1) {
                    val segStart = points[i]
                    val segEnd = points[i + 1]
                    if (segEnd <= segStart) continue
                    var seg = text.substring(segStart, segEnd)
                    val active = lineSpans.filter { it.start <= segStart && it.end >= segEnd }
                    if (active.isNotEmpty()) {
                        val isBold = active.any { it.bold }
                        val isItalic = active.any { it.italic }
                        val isStrike = active.any { it.strikethrough }
                        val isUnderline = active.any { it.underline }
                        val colorHex = active.lastOrNull { !it.textColorHex.isNullOrBlank() }?.textColorHex
                        val hlHex = active.lastOrNull { !it.highlightHex.isNullOrBlank() }?.highlightHex

                        if (isBold) seg = "**$seg**"
                        if (isItalic) seg = "*$seg*"
                        if (isStrike) seg = "~~$seg~~"
                        if (includeHtml && isUnderline) seg = "<u>$seg</u>"
                        if (includeHtml && !hlHex.isNullOrBlank()) {
                            seg = "<mark style=\"background-color:$hlHex;\">$seg</mark>"
                        }
                        if (includeHtml && !colorHex.isNullOrBlank()) {
                            seg = "<span style=\"color:$colorHex;\">$seg</span>"
                        }
                    }
                    sb.append(seg)
                }
            }
            if (lineIdx < lines.lastIndex) sb.append('\n')
            index = lineEnd + 1
        }
        return sb.toString()
    }

    private fun simpleRichTextToHtml(text: String, spans: List<RichSpan>): String {
        if (text.isEmpty()) return "<p></p>"
        val sb = StringBuilder()
        var index = 0
        val lines = text.split('\n')
        for (line in lines) {
            val lineStart = index
            val lineEnd = lineStart + line.length
            if (line.isEmpty()) {
                sb.append("<p><br/></p>\n")
            } else {
                sb.append("<p>")
                val lineSpans = spans.filter { it.start < lineEnd && it.end > lineStart }
                val cuts = sortedSetOf(lineStart, lineEnd)
                for (sp in lineSpans) {
                    cuts.add(sp.start.coerceIn(lineStart, lineEnd))
                    cuts.add(sp.end.coerceIn(lineStart, lineEnd))
                }
                val points = cuts.toList()
                for (i in 0 until points.size - 1) {
                    val segStart = points[i]
                    val segEnd = points[i + 1]
                    if (segEnd <= segStart) continue
                    var seg = escapeHtml(text.substring(segStart, segEnd))
                    val active = lineSpans.filter { it.start <= segStart && it.end >= segEnd }
                    if (active.isNotEmpty()) {
                        if (active.any { it.bold }) seg = "<strong>$seg</strong>"
                        if (active.any { it.italic }) seg = "<em>$seg</em>"
                        if (active.any { it.underline }) seg = "<u>$seg</u>"
                        if (active.any { it.strikethrough }) seg = "<s>$seg</s>"
                        val colorHex = active.lastOrNull { !it.textColorHex.isNullOrBlank() }?.textColorHex
                        val hlHex = active.lastOrNull { !it.highlightHex.isNullOrBlank() }?.highlightHex
                        val scale = active.mapNotNull { it.fontScale }.maxOrNull()
                        val styles = buildList {
                            if (!colorHex.isNullOrBlank()) add("color:$colorHex")
                            if (!hlHex.isNullOrBlank()) add("background-color:$hlHex;padding:0 2px;border-radius:3px")
                            if (scale != null && scale != 1.0f) add("font-size:${scale}em")
                        }
                        if (styles.isNotEmpty()) {
                            seg = "<span style=\"${styles.joinToString(";")}\">$seg</span>"
                        }
                    }
                    sb.append(seg)
                }
                sb.append("</p>\n")
            }
            index = lineEnd + 1
        }
        return sb.toString()
    }

    private fun markdownToHtml(markdown: String): String {
        val sb = StringBuilder()
        val lines = markdown.lines()
        var inCodeBlock = false
        var inList = false

        fun closeListIfOpen() {
            if (inList) {
                sb.append("</ul>\n")
                inList = false
            }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trimStart()
            if (trimmed.startsWith("```")) {
                closeListIfOpen()
                if (!inCodeBlock) {
                    inCodeBlock = true
                    sb.append("<pre><code>")
                } else {
                    inCodeBlock = false
                    sb.append("</code></pre>\n")
                }
                continue
            }
            if (inCodeBlock) {
                sb.append(escapeHtml(rawLine)).append('\n')
                continue
            }

            when {
                trimmed.startsWith("# ") -> {
                    closeListIfOpen()
                    sb.append("<h1>").append(formatInlineMarkdownHtml(trimmed.removePrefix("# "))).append("</h1>\n")
                }
                trimmed.startsWith("## ") -> {
                    closeListIfOpen()
                    sb.append("<h2>").append(formatInlineMarkdownHtml(trimmed.removePrefix("## "))).append("</h2>\n")
                }
                trimmed.startsWith("### ") -> {
                    closeListIfOpen()
                    sb.append("<h3>").append(formatInlineMarkdownHtml(trimmed.removePrefix("### "))).append("</h3>\n")
                }
                trimmed == "---" || trimmed == "***" -> {
                    closeListIfOpen()
                    sb.append("<hr/>\n")
                }
                trimmed.startsWith("> ") -> {
                    closeListIfOpen()
                    sb.append("<blockquote>").append(formatInlineMarkdownHtml(trimmed.removePrefix("> "))).append("</blockquote>\n")
                }
                trimmed.startsWith("- [ ] ") -> {
                    if (!inList) { sb.append("<ul>\n"); inList = true }
                    sb.append("<li>☐ ").append(formatInlineMarkdownHtml(trimmed.removePrefix("- [ ] "))).append("</li>\n")
                }
                trimmed.startsWith("- [x] ") || trimmed.startsWith("- [X] ") -> {
                    if (!inList) { sb.append("<ul>\n"); inList = true }
                    sb.append("<li>☑ <s>").append(formatInlineMarkdownHtml(trimmed.drop(6))).append("</s></li>\n")
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    if (!inList) { sb.append("<ul>\n"); inList = true }
                    sb.append("<li>").append(formatInlineMarkdownHtml(trimmed.drop(2))).append("</li>\n")
                }
                trimmed.isEmpty() -> {
                    closeListIfOpen()
                    sb.append("<p><br/></p>\n")
                }
                else -> {
                    closeListIfOpen()
                    sb.append("<p>").append(formatInlineMarkdownHtml(rawLine)).append("</p>\n")
                }
            }
        }
        closeListIfOpen()
        if (inCodeBlock) sb.append("</code></pre>\n")
        return sb.toString()
    }

    private fun formatInlineMarkdownHtml(text: String): String {
        var s = escapeHtml(text)
        s = s.replace(Regex("""`([^`]+)`""")) { "<code>${it.groupValues[1]}</code>" }
        s = s.replace(Regex("""\*\*([^*]+)\*\*""")) { "<strong>${it.groupValues[1]}</strong>" }
        s = s.replace(Regex("""\*([^*]+)\*""")) { "<em>${it.groupValues[1]}</em>" }
        s = s.replace(Regex("""~~([^~]+)~~""")) { "<s>${it.groupValues[1]}</s>" }
        s = s.replace(Regex("""==([^=]+)==""")) { "<mark style=\"background:#FFF176;\">${it.groupValues[1]}</mark>" }
        s = s.replace(Regex("""&lt;u&gt;(.*?)&lt;/u&gt;""")) { "<u>${it.groupValues[1]}</u>" }
        s = s.replace(Regex("""\[([^\]]+)]\(([^)]+)\)""")) { "<a href=\"${it.groupValues[2]}\">${it.groupValues[1]}</a>" }
        return s
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun colorToCssHex(packedColor: ULong): String {
        val argb = (packedColor shr 32).toInt()
        return String.format(Locale.US, "#%06X", argb and 0xFFFFFF)
    }
}
