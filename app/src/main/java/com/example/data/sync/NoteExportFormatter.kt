package com.example.data.sync

import com.example.data.model.AudioBlock
import com.example.data.model.BlockListStyle
import com.example.data.model.CalloutBlock
import com.example.data.model.CalloutTone
import com.example.data.model.CodeBlock
import com.example.data.model.DividerBlock
import com.example.data.model.DrawingBlock
import com.example.data.model.EditorFontSize
import com.example.data.model.EditorFontStyle
import com.example.data.model.HeadingBlock
import com.example.data.model.ImageBlock
import com.example.data.model.ListBlock
import com.example.data.model.Note
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.QuoteBlock
import com.example.data.model.TableBlock
import com.example.data.model.TextRun
import com.example.ui.components.BlockDocumentCodec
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

    fun resolveDocument(note: Note): PlumeDocument {
        return if (note.documentJson.isNotBlank()) {
            BlockDocumentCodec.decode(note.documentJson)
        } else {
            BlockDocumentCodec.fromMarkdown(note.content, attachments = note.attachments)
        }
    }

    fun buildExportFilename(note: Note, format: NoteExportFormat): String {
        val rawTitle = note.title.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\n\\r]"), "_")
            .take(48)
            .trim('_')
        val base = rawTitle.ifBlank { "plume_note" }
        return "$base.${format.extension}"
    }

    fun toPlainText(note: Note): String {
        val docText = if (note.documentJson.isNotBlank()) {
            BlockDocumentCodec.toPlainText(BlockDocumentCodec.decode(note.documentJson))
        } else {
            note.content
        }
        val trimmedTitle = note.title.trim()
        return if (trimmedTitle.isNotEmpty() && !docText.startsWith(trimmedTitle)) {
            "$trimmedTitle\n\n$docText"
        } else {
            docText
        }
    }

    fun toFormattedMarkdown(note: Note): String {
        val doc = resolveDocument(note)
        val body = BlockDocumentCodec.toMarkdown(doc)
        val trimmedTitle = note.title.trim()
        val tagsLine = if (note.tags.isNotEmpty()) {
            "\n\n*Tags: ${note.tags.joinToString(" ") { "#$it" }}*"
        } else {
            ""
        }

        return buildString {
            if (trimmedTitle.isNotEmpty() && !body.trimStart().startsWith("# ")) {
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

        val doc = resolveDocument(note)
        val bodyHtml = BlockDocumentCodec.toHtmlBody(doc)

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
  .content h1, .content h2, .content h3, .content h4, .content h5, .content h6 { color: $accentHex; margin: 16px 0 8px 0; }
  .content blockquote {
    margin: 10px 0;
    padding: 6px 14px;
    border-left: 3px solid $accentHex;
    background: rgba(0, 0, 0, 0.04);
  }
  .content blockquote.callout {
    border-radius: 8px;
    padding: 10px 14px;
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
  .content table {
    width: 100%;
    border-collapse: collapse;
    margin: 12px 0;
  }
  .content th, .content td {
    border: 1px solid rgba(0, 0, 0, 0.14);
    padding: 6px 10px;
    text-align: left;
  }
  .content th { background: rgba(0, 0, 0, 0.05); }
  .content mark { padding: 1px 3px; border-radius: 3px; }
  .content ul, .content ol { margin: 6px 0 10px 0; padding-left: 22px; }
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

        fun formatRuns(runs: List<TextRun>, defaultSizeHalfPt: Int = baseHalfPt, defaultColorIdx: Int = 1): String {
            if (runs.isEmpty()) return ""
            val sb = StringBuilder()
            for (run in runs) {
                if (run.text.isEmpty()) continue
                val m = run.marks
                val colorIdx = if (m.link != null && m.textColor.isNullOrBlank()) {
                    2
                } else {
                    registerHexColor(m.textColor) ?: defaultColorIdx
                }
                val hlIdx = registerHexColor(m.highlightColor)
                val fontIdx = if (m.code) 2 else defaultFontIdx
                val scale = m.fontScale ?: 1.0f
                val halfPt = (defaultSizeHalfPt * scale).toInt().coerceIn(16, 60)
                val ctrl = buildString {
                    append("\\f").append(fontIdx)
                    append("\\fs").append(halfPt)
                    append("\\cf").append(colorIdx)
                    if (m.bold) append("\\b")
                    if (m.italic) append("\\i")
                    if (m.underline || m.link != null) append("\\ul")
                    if (m.strikethrough) append("\\strike")
                    if (hlIdx != null) append("\\highlight").append(hlIdx)
                    else if (m.code) append("\\highlight5")
                }
                val text = if (m.link != null && m.link.url.isNotBlank() && m.link.url != run.text && !m.link.isInternal) {
                    "${run.text} (${m.link.url})"
                } else {
                    run.text
                }
                sb.append('{').append(ctrl).append(' ').append(escapeRtf(text)).append('}')
            }
            return sb.toString()
        }

        val doc = resolveDocument(note)
        for (block in doc.blocks) {
            when (block) {
                is ParagraphBlock -> {
                    val content = formatRuns(block.runs)
                    bodyBlocks += if (content.isBlank()) "{\\pard\\sa100\\par}" else "{\\pard\\sa100 $content\\par}"
                }
                is HeadingBlock -> {
                    val lvl = block.level.coerceIn(1, 6)
                    val extra = when (lvl) {
                        1 -> 12
                        2 -> 8
                        3 -> 4
                        else -> 2
                    }
                    val content = formatRuns(block.runs, defaultSizeHalfPt = baseHalfPt + extra, defaultColorIdx = 2)
                    bodyBlocks += "{\\pard\\sb160\\sa90\\b $content\\par}"
                }
                is ListBlock -> {
                    block.items.forEachIndexed { idx, item ->
                        val leftTwips = 360 + (item.indent.coerceIn(0, 4) * 280)
                        val body = formatRuns(item.runs)
                        bodyBlocks += when (block.style) {
                            BlockListStyle.CHECKLIST -> {
                                val box = if (item.checked) "\\u9745?" else "\\u9744?"
                                val styled = if (item.checked) "{\\strike\\cf3 $body}" else body
                                "{\\pard\\li$leftTwips\\fi-220\\sa60 $box\\tab $styled\\par}"
                            }
                            BlockListStyle.ORDERED -> {
                                "{\\pard\\li$leftTwips\\fi-260\\sa60 ${idx + 1}.\\tab $body\\par}"
                            }
                            BlockListStyle.BULLET -> {
                                "{\\pard\\li$leftTwips\\fi-220\\sa60 \\u8226?\\tab $body\\par}"
                            }
                        }
                    }
                }
                is TableBlock -> {
                    if (block.rows.isNotEmpty()) {
                        val cols = maxOf(1, block.rows.maxOf { it.cells.size })
                        val colWidthTwips = 8640 / cols
                        for ((rIdx, row) in block.rows.withIndex()) {
                            val rowSb = StringBuilder("{\\trowd\\trgaph108\\trleft0")
                            for (c in 0 until cols) {
                                val right = (c + 1) * colWidthTwips
                                rowSb.append("\\clbrdrt\\brdrs\\brdrw10\\clbrdrl\\brdrs\\brdrw10\\clbrdrb\\brdrs\\brdrw10\\clbrdrr\\brdrs\\brdrw10\\cellx$right")
                            }
                            for (c in 0 until cols) {
                                val cellRuns = row.cells.getOrNull(c)?.runs.orEmpty()
                                val formatted = formatRuns(cellRuns)
                                val cellBody = if (row.isHeader || rIdx == 0) "{\\b $formatted}" else formatted
                                rowSb.append("\\pard\\intbl ").append(cellBody).append("\\cell")
                            }
                            rowSb.append("\\row}")
                            bodyBlocks += rowSb.toString()
                        }
                        bodyBlocks += "{\\pard\\sa100\\par}"
                    }
                }
                is QuoteBlock -> {
                    val content = formatRuns(block.runs, defaultColorIdx = 3)
                    bodyBlocks += "{\\pard\\li360\\sa100\\i $content\\par}"
                }
                is CalloutBlock -> {
                    val prefix = when (block.tone) {
                        CalloutTone.WARNING -> "Attention : "
                        CalloutTone.TIP -> "Astuce : "
                        CalloutTone.INFO -> "Note : "
                    }
                    val content = formatRuns(block.runs)
                    bodyBlocks += "{\\pard\\li240\\sa100{\\b\\cf2 ${escapeRtf(prefix)}}$content\\par}"
                }
                is CodeBlock -> {
                    for (codeLine in block.code.replace("\r\n", "\n").split('\n')) {
                        bodyBlocks += "{\\pard\\li240\\sa40\\f2\\fs${(baseHalfPt - 2).coerceAtLeast(18)}\\highlight5 ${escapeRtf(codeLine)}\\par}"
                    }
                }
                is DividerBlock -> {
                    bodyBlocks += "{\\pard\\brdrb\\brdrs\\brdrw10\\brsp20\\sa140\\par}"
                }
                is ImageBlock -> {
                    val img = images[block.filename]
                    if (img != null && img.bytes.isNotEmpty()) {
                        placed += block.filename
                        bodyBlocks += "{\\pard\\sa140\\sb60 ${buildRtfPictGroup(img)}\\par}"
                    } else if (block.caption.isNotBlank()) {
                        bodyBlocks += "{\\pard\\sa100\\i\\cf3 [Image : ${escapeRtf(block.caption)}]\\par}"
                    }
                }
                is AudioBlock -> {
                    val label = block.title.ifBlank { block.filename }
                    bodyBlocks += "{\\pard\\sa100\\i\\cf2 [Audio : ${escapeRtf(label)}]\\par}"
                }
                is DrawingBlock -> {
                    val img = images[block.previewFilename]
                    if (img != null && img.bytes.isNotEmpty()) {
                        placed += block.previewFilename
                        bodyBlocks += "{\\pard\\sa140\\sb60 ${buildRtfPictGroup(img)}\\par}"
                    } else {
                        val label = block.title.ifBlank { "Dessin" }
                        bodyBlocks += "{\\pard\\sa100\\i\\cf2 [Dessin : ${escapeRtf(label)}]\\par}"
                    }
                }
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
