package com.example.data.sync

import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.Note
import com.example.data.model.NoteType
import com.example.ui.components.InlineNoteMediaHelper
import com.example.ui.components.RichSpan
import com.example.ui.components.RichTextCodec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NoteExportFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    RTF("rtf", "application/rtf"),
    HTML("html", "text/html"),
    PDF("pdf", "application/pdf"),
    TEXT("txt", "text/plain")
}

object NoteExportFormatter {

    data class RtfImagePayload(
        val filename: String,
        val bytes: ByteArray,
        val width: Int = 0,
        val height: Int = 0,
        val displayWidthPercent: Int = 92
    )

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

    internal fun simpleRichTextToMarkdown(text: String, spans: List<RichSpan>, includeHtml: Boolean = true): String =
        RichTextCodec.simpleRichToMarkdown(text, spans, includeHtml)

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

    fun toFormattedRtf(
        note: Note,
        images: Map<String, RtfImagePayload> = emptyMap()
    ): String {
        val colorEntries = mutableListOf(
            Triple(30, 29, 27),             // 1: ink
            colorToRgb(note.color.accent.value), // 2: accent
            Triple(95, 90, 82),             // 3: muted
            Triple(255, 241, 118),          // 4: highlight yellow
            Triple(236, 230, 220)           // 5: code background
        )
        val colorIndexMap = mutableMapOf<Triple<Int, Int, Int>, Int>()
        colorEntries.forEachIndexed { idx, rgb -> colorIndexMap[rgb] = idx + 1 }

        fun registerHexColor(hex: String?): Int? {
            val rgb = parseHexRgb(hex) ?: return null
            return colorIndexMap.getOrPut(rgb) {
                colorEntries.add(rgb)
                colorEntries.size
            }
        }

        val defaultFontIdx = when (note.fontStyleOverride) {
            EditorFontStyle.SERIF -> 1
            EditorFontStyle.MONO -> 2
            else -> 0
        }
        val baseHalfPt = when (note.fontSizeOverride) {
            EditorFontSize.SMALL -> 22
            EditorFontSize.LARGE -> 28
            else -> 24
        }

        val placed = mutableSetOf<String>()
        val bodyBlocks = mutableListOf<String>()

        val title = note.title.trim()
        if (title.isNotEmpty()) {
            bodyBlocks += "{\\pard\\sa160\\sb40\\f1\\fs36\\b\\cf2 ${escapeRtf(title)}\\par}"
        }
        if (note.tags.isNotEmpty()) {
            val tagsText = note.tags.joinToString(" ") { "#$it" }
            bodyBlocks += "{\\pard\\sa140\\f$defaultFontIdx\\fs${(baseHalfPt - 4).coerceAtLeast(18)}\\i\\cf3 ${escapeRtf(tagsText)}\\par}"
        }
        if (title.isNotEmpty() || note.tags.isNotEmpty()) {
            bodyBlocks += "{\\pard\\brdrb\\brdrs\\brdrw10\\brsp40\\sa160\\par}"
        }

        fun emitImageParagraph(filename: String): String? {
            val img = images[filename] ?: return null
            if (img.bytes.isEmpty()) return null
            placed += filename
            return "{\\pard\\sa140\\sb60 ${buildRtfPictGroup(img)}\\par}"
        }

        if (note.type == NoteType.MARKDOWN) {
            val mdPattern = Regex("""`([^`]+)`|\*\*([^*\n]+)\*\*|\*([^*\n]+)\*|~~([^~\n]+)~~|==([^=\n]+)==|<u>([\s\S]*?)</u>|\[([^\]]+)]\((?:<([^>]+)>|([^)\s]+))\)""", RegexOption.IGNORE_CASE)
            fun formatInlineMd(raw: String): String {
                val sb = StringBuilder()
                var cursor = 0
                for (m in mdPattern.findAll(raw)) {
                    if (m.range.first > cursor) sb.append(escapeRtf(raw.substring(cursor, m.range.first)))
                    when {
                        m.groups[1] != null -> sb.append("{\\f2\\highlight5 ").append(escapeRtf(m.groupValues[1])).append('}')
                        m.groups[2] != null -> sb.append("{\\b ").append(formatInlineMd(m.groupValues[2])).append('}')
                        m.groups[3] != null -> sb.append("{\\i ").append(formatInlineMd(m.groupValues[3])).append('}')
                        m.groups[4] != null -> sb.append("{\\strike ").append(formatInlineMd(m.groupValues[4])).append('}')
                        m.groups[5] != null -> sb.append("{\\highlight4 ").append(formatInlineMd(m.groupValues[5])).append('}')
                        m.groups[6] != null -> sb.append("{\\ul ").append(formatInlineMd(m.groupValues[6])).append('}')
                        m.groups[7] != null -> {
                            val label = m.groupValues[7]
                            val href = m.groupValues[8].ifEmpty { m.groupValues[9] }
                            val display = if (label == href || href.isBlank()) label else "$label ($href)"
                            sb.append("{\\cf2\\ul ").append(escapeRtf(display)).append('}')
                        }
                    }
                    cursor = m.range.last + 1
                }
                if (cursor < raw.length) sb.append(escapeRtf(raw.substring(cursor)))
                return sb.toString()
            }

            var inCode = false
            for (rawLine in note.content.replace("\r\n", "\n").split('\n')) {
                val trimmed = rawLine.trim()
                if (trimmed.startsWith("```")) {
                    inCode = !inCode
                    continue
                }
                if (inCode) {
                    bodyBlocks += "{\\pard\\li240\\sa40\\f2\\fs${(baseHalfPt - 2).coerceAtLeast(18)}\\highlight5 ${escapeRtf(rawLine)}\\par}"
                    continue
                }
                val imgMatch = InlineNoteMediaHelper.imageMarkerLineRegex.matchEntire(trimmed)
                if (imgMatch != null) {
                    val imgPara = emitImageParagraph(imgMatch.groupValues[3])
                    if (imgPara != null) {
                        bodyBlocks += imgPara
                        continue
                    }
                }
                bodyBlocks += when {
                    trimmed.startsWith("### ") ->
                        "{\\pard\\sb140\\sa80\\f$defaultFontIdx\\fs${baseHalfPt + 4}\\b\\cf2 ${formatInlineMd(trimmed.removePrefix("### "))}\\par}"
                    trimmed.startsWith("## ") ->
                        "{\\pard\\sb160\\sa100\\f1\\fs${baseHalfPt + 8}\\b\\cf2 ${formatInlineMd(trimmed.removePrefix("## "))}\\par}"
                    trimmed.startsWith("# ") ->
                        "{\\pard\\sb200\\sa120\\f1\\fs${baseHalfPt + 12}\\b\\cf2 ${formatInlineMd(trimmed.removePrefix("# "))}\\par}"
                    trimmed == "---" || trimmed == "***" ->
                        "{\\pard\\brdrb\\brdrs\\brdrw10\\brsp20\\sa140\\par}"
                    trimmed.startsWith("> ") ->
                        "{\\pard\\li360\\sa100\\i\\cf3 ${formatInlineMd(trimmed.removePrefix("> "))}\\par}"
                    trimmed.startsWith("- [ ] ") ->
                        "{\\pard\\li360\\fi-220\\sa60 \\u9744?\\tab ${formatInlineMd(trimmed.removePrefix("- [ ] "))}\\par}"
                    trimmed.startsWith("- [x] ", true) ->
                        "{\\pard\\li360\\fi-220\\sa60 \\u9745?\\tab {\\strike\\cf3 ${formatInlineMd(trimmed.drop(6))}}\\par}"
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") ->
                        "{\\pard\\li360\\fi-220\\sa60 \\u8226?\\tab ${formatInlineMd(trimmed.drop(2))}\\par}"
                    Regex("""^\d+\.\s+.*""").matches(trimmed) -> {
                        val num = trimmed.substringBefore(' ')
                        val rest = trimmed.substringAfter(' ')
                        "{\\pard\\li360\\fi-260\\sa60 ${escapeRtf(num)}\\tab ${formatInlineMd(rest)}\\par}"
                    }
                    trimmed.isEmpty() -> "{\\pard\\sa100\\par}"
                    else -> "{\\pard\\sa100\\f$defaultFontIdx\\fs$baseHalfPt\\cf1 ${formatInlineMd(rawLine)}\\par}"
                }
            }
        } else {
            val spans = RichTextCodec.decodeSpans(note.formattingJson)
            val normalized = note.content.replace("\r\n", "\n")
            var index = 0
            for (line in normalized.split('\n')) {
                val lineStart = index
                val lineEnd = lineStart + line.length
                val imgMatch = InlineNoteMediaHelper.imageMarkerLineRegex.matchEntire(line.trim())
                if (imgMatch != null) {
                    val imgPara = emitImageParagraph(imgMatch.groupValues[3])
                    if (imgPara != null) {
                        bodyBlocks += imgPara
                        index = lineEnd + 1
                        continue
                    }
                }
                if (line.isEmpty()) {
                    bodyBlocks += "{\\pard\\sa100\\par}"
                } else {
                    val lineSpans = spans.filter { it.start < lineEnd && it.end > lineStart }
                    val cuts = sortedSetOf(lineStart, lineEnd)
                    for (sp in lineSpans) {
                        cuts.add(sp.start.coerceIn(lineStart, lineEnd))
                        cuts.add(sp.end.coerceIn(lineStart, lineEnd))
                    }
                    val points = cuts.toList()
                    val runs = StringBuilder()
                    for (i in 0 until points.size - 1) {
                        val segStart = points[i]
                        val segEnd = points[i + 1]
                        if (segEnd <= segStart) continue
                        val active = lineSpans.filter { it.start <= segStart && it.end >= segEnd }
                        val colorIdx = registerHexColor(active.lastOrNull { !it.textColorHex.isNullOrBlank() }?.textColorHex) ?: 1
                        val hlIdx = registerHexColor(active.lastOrNull { !it.highlightHex.isNullOrBlank() }?.highlightHex)
                        val maxScale = active.mapNotNull { it.fontScale }.maxOrNull() ?: 1.0f
                        val halfPt = (baseHalfPt * maxScale).toInt().coerceIn(16, 48)
                        val ctrl = buildString {
                            append("\\f").append(defaultFontIdx)
                            append("\\fs").append(halfPt)
                            append("\\cf").append(colorIdx)
                            if (active.any { it.bold }) append("\\b")
                            if (active.any { it.italic }) append("\\i")
                            if (active.any { it.underline }) append("\\ul")
                            if (active.any { it.strikethrough }) append("\\strike")
                            if (hlIdx != null) append("\\highlight").append(hlIdx)
                        }
                        runs.append('{').append(ctrl).append(' ')
                            .append(escapeRtf(normalized.substring(segStart, segEnd)))
                            .append('}')
                    }
                    bodyBlocks += "{\\pard\\sa100 $runs\\par}"
                }
                index = lineEnd + 1
            }
        }

        for ((filename, img) in images) {
            if (filename !in placed && img.bytes.isNotEmpty()) {
                bodyBlocks += "{\\pard\\sb140\\sa140 ${buildRtfPictGroup(img)}\\par}"
            }
        }

        val fonttbl = "{\\fonttbl{\\f0\\fswiss Helvetica;}{\\f1\\froman Georgia;}{\\f2\\fmodern Courier New;}}"
        val colortbl = buildString {
            append("{\\colortbl ;")
            for ((r, g, b) in colorEntries) {
                append("\\red").append(r).append("\\green").append(g).append("\\blue").append(b).append(';')
            }
            append('}')
        }

        return "{\\rtf1\\ansi\\ansicpg1252\\deff$defaultFontIdx\\uc1\n$fonttbl\n$colortbl\n${bodyBlocks.joinToString("\n")}\n}"
    }

    private fun escapeRtf(text: String): String {
        val sb = StringBuilder(text.length + 16)
        for (ch in text) {
            when (ch) {
                '\r' -> Unit
                '\n' -> sb.append("\\line ")
                '\t' -> sb.append("\\tab ")
                '\\', '{', '}' -> sb.append('\\').append(ch)
                else -> {
                    val code = ch.code
                    if (code < 128) {
                        sb.append(ch)
                    } else {
                        val signed = if (code > 32767) code - 65536 else code
                        sb.append("\\u").append(signed).append('?')
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun buildRtfPictGroup(img: RtfImagePayload): String {
        val isPng = img.bytes.size >= 4 &&
            img.bytes[0] == 0x89.toByte() &&
            img.bytes[1] == 0x50.toByte() &&
            img.bytes[2] == 0x4E.toByte() &&
            img.bytes[3] == 0x47.toByte()
        val blip = if (isPng) "\\pngblip" else "\\jpegblip"
        val pxW = img.width.takeIf { it > 0 } ?: 600
        val pxH = img.height.takeIf { it > 0 } ?: 400
        val pct = img.displayWidthPercent.coerceIn(25, 100)
        val goalW = (8640 * pct) / 100
        val goalH = ((goalW * pxH) / pxW).coerceAtLeast(360)
        val hex = StringBuilder(img.bytes.size * 2 + (img.bytes.size / 64) + 16)
        var col = 0
        for (b in img.bytes) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4]).append(HEX_CHARS[v and 0x0F])
            col += 2
            if (col >= 128) {
                hex.append('\n')
                col = 0
            }
        }
        return "{\\pict$blip\\picw$pxW\\pich$pxH\\picwgoal$goalW\\pichgoal$goalH\n$hex\n}"
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    private fun parseHexRgb(raw: String?): Triple<Int, Int, Int>? {
        val v = raw?.trim() ?: return null
        val m = Regex("""^#([0-9a-fA-F]{6})$""").matchEntire(v) ?: return null
        val rgb = m.groupValues[1].toInt(16)
        return Triple((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
    }

    private fun colorToRgb(packedColor: ULong): Triple<Int, Int, Int> {
        val argb = (packedColor shr 32).toInt()
        return Triple((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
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
