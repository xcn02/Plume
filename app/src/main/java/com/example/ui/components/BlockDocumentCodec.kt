package com.example.ui.components

import com.example.data.model.AudioBlock
import com.example.data.model.BlockListStyle
import com.example.data.model.CalloutBlock
import com.example.data.model.CalloutTone
import com.example.data.model.CodeBlock
import com.example.data.model.DividerBlock
import com.example.data.model.DrawingBlock
import com.example.data.model.HeadingBlock
import com.example.data.model.ImageBlock
import com.example.data.model.LinkRef
import com.example.data.model.ListBlock
import com.example.data.model.ListItemData
import com.example.data.model.NoteAttachment
import com.example.data.model.PLUME_DOCUMENT_SCHEMA_VERSION
import com.example.data.model.ParagraphBlock
import com.example.data.model.PlumeBlock
import com.example.data.model.PlumeDocument
import com.example.data.model.QuoteBlock
import com.example.data.model.TableBlock
import com.example.data.model.TableCellData
import com.example.data.model.TableRowData
import com.example.data.model.TextMarks
import com.example.data.model.TextRun
import com.example.data.model.newBlockUuid
import kotlinx.serialization.json.Json

object BlockDocumentCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        classDiscriminator = "type"
    }

    fun createEmpty(): PlumeDocument =
        PlumeDocument(
            schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION,
            blocks = listOf(ParagraphBlock())
        )

    fun encode(doc: PlumeDocument): String {
        val normalized = if (doc.blocks.isEmpty()) {
            doc.copy(schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION, blocks = listOf(ParagraphBlock()))
        } else {
            doc.copy(schemaVersion = doc.schemaVersion.coerceAtLeast(PLUME_DOCUMENT_SCHEMA_VERSION))
        }
        return json.encodeToString(PlumeDocument.serializer(), normalized)
    }

    fun decode(rawJson: String): PlumeDocument {
        if (rawJson.isBlank()) return createEmpty()
        return runCatching {
            val decoded = json.decodeFromString(PlumeDocument.serializer(), rawJson)
            if (decoded.blocks.isEmpty()) {
                decoded.copy(blocks = listOf(ParagraphBlock()))
            } else {
                decoded
            }
        }.getOrElse { createEmpty() }
    }

    fun decodeOrFromMarkdown(
        rawJson: String,
        fallbackMarkdown: String = "",
        attachments: List<NoteAttachment> = emptyList()
    ): PlumeDocument {
        if (rawJson.isNotBlank()) {
            val decoded = runCatching { json.decodeFromString(PlumeDocument.serializer(), rawJson) }.getOrNull()
            if (decoded != null) {
                return if (decoded.blocks.isEmpty()) decoded.copy(blocks = listOf(ParagraphBlock())) else decoded
            }
        }
        return if (fallbackMarkdown.isNotBlank()) {
            fromMarkdown(fallbackMarkdown, attachments = attachments)
        } else {
            createEmpty()
        }
    }

    fun runsPlainText(runs: List<TextRun>): String =
        buildString {
            runs.forEach { append(it.text) }
        }

    fun mergeAdjacentRuns(runs: List<TextRun>): List<TextRun> {
        val out = mutableListOf<TextRun>()
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val prev = out.lastOrNull()
            if (prev != null && prev.marks == run.marks) {
                out[out.lastIndex] = prev.copy(text = prev.text + run.text)
            } else {
                out.add(run)
            }
        }
        return out
    }

    fun splitRunsAtOffset(runs: List<TextRun>, offset: Int): Pair<List<TextRun>, List<TextRun>> {
        val totalLen = runs.sumOf { it.text.length }
        val clamped = offset.coerceIn(0, totalLen)
        val before = mutableListOf<TextRun>()
        val after = mutableListOf<TextRun>()
        var cursor = 0
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val start = cursor
            val end = cursor + run.text.length
            when {
                end <= clamped -> before.add(run)
                start >= clamped -> after.add(run)
                else -> {
                    val splitIdx = clamped - start
                    val left = run.text.substring(0, splitIdx)
                    val right = run.text.substring(splitIdx)
                    if (left.isNotEmpty()) before.add(run.copy(text = left))
                    if (right.isNotEmpty()) after.add(run.copy(text = right))
                }
            }
            cursor = end
        }
        return mergeAdjacentRuns(before) to mergeAdjacentRuns(after)
    }

    fun splitRunsByLine(runs: List<TextRun>): List<List<TextRun>> {
        val lines = mutableListOf<MutableList<TextRun>>(mutableListOf())
        for (run in runs) {
            if (run.text.isEmpty()) continue
            var start = 0
            while (start <= run.text.length) {
                val nl = run.text.indexOf('\n', start)
                if (nl < 0) {
                    val tail = run.text.substring(start)
                    if (tail.isNotEmpty()) {
                        lines.last().add(run.copy(text = tail))
                    }
                    break
                } else {
                    val seg = run.text.substring(start, nl)
                    if (seg.isNotEmpty()) {
                        lines.last().add(run.copy(text = seg))
                    }
                    lines.add(mutableListOf())
                    start = nl + 1
                }
            }
        }
        return lines.map { mergeAdjacentRuns(it) }
    }

    fun extractSelectedLines(
        runs: List<TextRun>,
        selStart: Int,
        selEnd: Int
    ): Triple<List<TextRun>, List<TextRun>, List<TextRun>> {
        val full = runsPlainText(runs)
        val len = full.length
        val sMin = minOf(selStart, selEnd).coerceIn(0, len)
        val sMax = maxOf(selStart, selEnd).coerceIn(sMin, len)
        val lineStart = if (sMin == 0) 0 else (full.lastIndexOf('\n', sMin - 1) + 1)
        val effectiveEnd = if (sMax > sMin && full.getOrNull(sMax - 1) == '\n') sMax - 1 else sMax
        val lineEndRaw = full.indexOf('\n', effectiveEnd)
        val lineEnd = if (lineEndRaw < 0) len else lineEndRaw

        val (beforeWithNl, rest) = splitRunsAtOffset(runs, lineStart)
        val (selected, afterWithNl) = splitRunsAtOffset(rest, (lineEnd - lineStart).coerceAtLeast(0))

        val trimmedBefore = if (lineStart > 0) {
            splitRunsAtOffset(beforeWithNl, (lineStart - 1).coerceAtLeast(0)).first
        } else {
            emptyList()
        }
        val trimmedAfter = if (lineEnd < len) {
            splitRunsAtOffset(afterWithNl, 1).second
        } else {
            emptyList()
        }
        return Triple(trimmedBefore, selected, trimmedAfter)
    }

    fun runsToRichSpans(runs: List<TextRun>): Pair<String, List<RichSpan>> {
        val sb = StringBuilder()
        val spans = mutableListOf<RichSpan>()
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val start = sb.length
            sb.append(run.text)
            val end = sb.length
            val m = run.marks
            if (!m.isEmpty()) {
                spans.add(
                    RichSpan(
                        start = start,
                        end = end,
                        bold = m.bold,
                        italic = m.italic,
                        underline = m.underline,
                        strikethrough = m.strikethrough,
                        textColorHex = m.textColor,
                        highlightHex = m.highlightColor,
                        fontScale = m.fontScale,
                        linkUrl = m.link?.url,
                        code = m.code
                    )
                )
            }
        }
        return sb.toString() to spans
    }

    fun richSpansToRuns(text: String, spans: List<RichSpan>): List<TextRun> {
        if (text.isEmpty()) return emptyList()
        if (spans.isEmpty()) return listOf(TextRun(text = text))
        val cuts = sortedSetOf(0, text.length)
        spans.forEach { sp ->
            val s = sp.start.coerceIn(0, text.length)
            val e = sp.end.coerceIn(s, text.length)
            if (e > s) {
                cuts.add(s)
                cuts.add(e)
            }
        }
        val pts = cuts.toList()
        val runs = mutableListOf<TextRun>()
        for (i in 0 until pts.lastIndex) {
            val s = pts[i]
            val e = pts[i + 1]
            if (e <= s) continue
            val active = spans.filter { it.start <= s && e <= it.end }
            val linkUrl = active.lastOrNull { !it.linkUrl.isNullOrBlank() }?.linkUrl
            val parsedInternal = linkUrl?.let { InternalLinkHelper.parseLink(it) }
            val marks = TextMarks(
                bold = active.any { it.bold },
                italic = active.any { it.italic },
                underline = active.any { it.underline },
                strikethrough = active.any { it.strikethrough },
                code = active.any { it.code },
                textColor = active.lastOrNull { !it.textColorHex.isNullOrBlank() }?.textColorHex,
                highlightColor = active.lastOrNull { !it.highlightHex.isNullOrBlank() }?.highlightHex,
                fontScale = active.lastOrNull { it.fontScale != null && it.fontScale != 1.0f }?.fontScale,
                link = linkUrl?.let {
                    LinkRef(
                        url = it,
                        noteId = parsedInternal?.noteId,
                        blockId = parsedInternal?.targetId
                    )
                }
            )
            runs.add(TextRun(text = text.substring(s, e), marks = marks))
        }
        return mergeAdjacentRuns(runs)
    }

    fun toPlainText(doc: PlumeDocument): String {
        val lines = mutableListOf<String>()
        for (block in doc.blocks) {
            when (block) {
                is ParagraphBlock -> lines.add(runsPlainText(block.runs))
                is HeadingBlock -> lines.add(runsPlainText(block.runs))
                is QuoteBlock -> lines.add(runsPlainText(block.runs))
                is CalloutBlock -> lines.add(runsPlainText(block.runs))
                is ListBlock -> {
                    block.items.forEachIndexed { idx, item ->
                        val indent = "  ".repeat(item.indent.coerceIn(0, 4))
                        val prefix = when (block.style) {
                            BlockListStyle.CHECKLIST -> if (item.checked) "☑ " else "☐ "
                            BlockListStyle.ORDERED -> "${idx + 1}. "
                            BlockListStyle.BULLET -> "• "
                        }
                        lines.add("$indent$prefix${runsPlainText(item.runs)}")
                    }
                }
                is TableBlock -> {
                    block.rows.forEach { row ->
                        lines.add(row.cells.joinToString(" · ") { runsPlainText(it.runs).trim() })
                    }
                }
                is CodeBlock -> lines.add(block.code)
                is DividerBlock -> lines.add("──────────")
                is ImageBlock -> if (block.caption.isNotBlank()) lines.add(block.caption.trim())
                is AudioBlock -> {
                    val label = block.title.ifBlank { block.filename }
                    lines.add("🎵 $label")
                }
                is DrawingBlock -> {
                    val label = block.title.ifBlank { "Dessin" }
                    lines.add("✏️ $label")
                }
            }
        }
        return lines.joinToString("\n").trim()
    }

    private fun runsToMarkdown(runs: List<TextRun>): String = buildString {
        for (run in runs) {
            if (run.text.isEmpty()) continue
            var chunk = run.text
            val m = run.marks
            if (!m.isEmpty()) {
                if (m.code) {
                    chunk = "`$chunk`"
                } else {
                    if (m.bold && m.italic) chunk = "***$chunk***"
                    else if (m.bold) chunk = "**$chunk**"
                    else if (m.italic) chunk = "*$chunk*"
                    if (m.strikethrough) chunk = "~~$chunk~~"
                    if (m.underline) chunk = "<u>$chunk</u>"
                    if (!m.highlightColor.isNullOrBlank()) {
                        chunk = "<mark style=\"background-color:${m.highlightColor}\">$chunk</mark>"
                    }
                    if (!m.textColor.isNullOrBlank()) {
                        chunk = "<span style=\"color:${m.textColor}\">$chunk</span>"
                    }
                }
                if (m.link != null) {
                    chunk = "[$chunk](${m.link.url})"
                }
            }
            append(chunk)
        }
    }

    fun toMarkdown(doc: PlumeDocument): String {
        val parts = mutableListOf<String>()
        for (block in doc.blocks) {
            when (block) {
                is ParagraphBlock -> parts.add(runsToMarkdown(block.runs))
                is HeadingBlock -> {
                    val lvl = block.level.coerceIn(1, 6)
                    parts.add("${"#".repeat(lvl)} ${runsToMarkdown(block.runs)}")
                }
                is ListBlock -> {
                    val lines = block.items.mapIndexed { idx, item ->
                        val pad = "  ".repeat(item.indent.coerceIn(0, 4))
                        val body = runsToMarkdown(item.runs)
                        when (block.style) {
                            BlockListStyle.CHECKLIST -> "$pad- [${if (item.checked) "x" else " "}] $body"
                            BlockListStyle.ORDERED -> "$pad${idx + 1}. $body"
                            BlockListStyle.BULLET -> "$pad- $body"
                        }
                    }
                    parts.add(lines.joinToString("\n"))
                }
                is TableBlock -> {
                    if (block.rows.isNotEmpty()) {
                        val cols = maxOf(1, block.rows.maxOf { it.cells.size })
                        fun fmtRow(cells: List<TableCellData>): String =
                            "| " + (0 until cols).joinToString(" | ") { idx ->
                                runsToMarkdown(cells.getOrNull(idx)?.runs.orEmpty())
                                    .replace("\n", " ")
                                    .replace("|", "\\|")
                                    .trim()
                            } + " |"
                        val header = fmtRow(block.rows[0].cells)
                        val sep = "| " + List(cols) { "---" }.joinToString(" | ") + " |"
                        val body = block.rows.drop(1).map { fmtRow(it.cells) }
                        parts.add((listOf(header, sep) + body).joinToString("\n"))
                    }
                }
                is QuoteBlock -> {
                    val text = runsToMarkdown(block.runs)
                    parts.add(text.lines().joinToString("\n") { "> $it" })
                }
                is CalloutBlock -> {
                    val tag = when (block.tone) {
                        CalloutTone.WARNING -> "WARNING"
                        CalloutTone.TIP -> "TIP"
                        CalloutTone.INFO -> "NOTE"
                    }
                    val text = runsToMarkdown(block.runs)
                    parts.add("> [!$tag]\n" + text.lines().joinToString("\n") { "> $it" })
                }
                is CodeBlock -> parts.add("```${block.language}\n${block.code}\n```")
                is DividerBlock -> parts.add("---")
                is ImageBlock -> {
                    val cap = block.caption.trim().ifBlank { "Image" }
                    parts.add("![$cap](.plume-assets/${block.filename})")
                }
                is AudioBlock -> {
                    val title = block.title.trim().ifBlank { block.filename }
                    parts.add("[🎵 $title](.plume-assets/${block.filename})")
                }
                is DrawingBlock -> {
                    val title = block.title.trim().ifBlank { "Dessin" }
                    parts.add("![✏️ $title](.plume-assets/${block.previewFilename})<!--plume-draw:${block.drawingFilename}-->")
                }
            }
        }
        return parts.joinToString("\n\n").replace(Regex("\n{3,}"), "\n\n").trimEnd()
    }

    private val inlineTokenRegex = Regex(
        """(<span style="color:(#[0-9A-Fa-f]{6});?">([\s\S]*?)</span>|<mark style="background-color:(#[0-9A-Fa-f]{6});?">([\s\S]*?)</mark>|<u>([\s\S]*?)</u>|<(?:s|del)>([\s\S]*?)</(?:s|del)>|\[([^\]]+)\]\(([^)\s]+)\)|`([^`]+)`|\*\*\*([\s\S]+?)\*\*\*|\*\*([\s\S]+?)\*\*|==([\s\S]+?)==|~~([\s\S]+?)~~|\*([^*\n]+)\*)"""
    )

    fun parseInlineMarkdownToRuns(raw: String, inherited: TextMarks = TextMarks()): List<TextRun> {
        if (raw.isEmpty()) return emptyList()
        val runs = mutableListOf<TextRun>()
        var lastIdx = 0
        for (m in inlineTokenRegex.findAll(raw)) {
            if (m.range.first > lastIdx) {
                runs.add(TextRun(text = raw.substring(lastIdx, m.range.first), marks = inherited))
            }
            when {
                m.groups[2] != null && m.groups[3] != null -> {
                    runs.addAll(parseInlineMarkdownToRuns(m.groups[3]!!.value, inherited.copy(textColor = m.groups[2]!!.value)))
                }
                m.groups[4] != null && m.groups[5] != null -> {
                    runs.addAll(parseInlineMarkdownToRuns(m.groups[5]!!.value, inherited.copy(highlightColor = m.groups[4]!!.value)))
                }
                m.groups[6] != null -> {
                    runs.addAll(parseInlineMarkdownToRuns(m.groups[6]!!.value, inherited.copy(underline = true)))
                }
                m.groups[7] != null -> {
                    runs.addAll(parseInlineMarkdownToRuns(m.groups[7]!!.value, inherited.copy(strikethrough = true)))
                }
                m.groups[8] != null && m.groups[9] != null -> {
                    val url = m.groups[9]!!.value.trim()
                    val parsed = InternalLinkHelper.parseLink(url)
                    val linkMarks = inherited.copy(
                        link = LinkRef(
                            url = url,
                            noteId = parsed?.noteId,
                            blockId = parsed?.targetId
                        )
                    )
                    runs.addAll(parseInlineMarkdownToRuns(m.groups[8]!!.value, linkMarks))
                }
                m.groups[10] != null -> runs.add(TextRun(text = m.groups[10]!!.value, marks = inherited.copy(code = true)))
                m.groups[11] != null -> runs.addAll(parseInlineMarkdownToRuns(m.groups[11]!!.value, inherited.copy(bold = true, italic = true)))
                m.groups[12] != null -> runs.addAll(parseInlineMarkdownToRuns(m.groups[12]!!.value, inherited.copy(bold = true)))
                m.groups[13] != null -> runs.addAll(parseInlineMarkdownToRuns(m.groups[13]!!.value, inherited.copy(highlightColor = "#FFF176")))
                m.groups[14] != null -> runs.addAll(parseInlineMarkdownToRuns(m.groups[14]!!.value, inherited.copy(strikethrough = true)))
                m.groups[15] != null -> runs.addAll(parseInlineMarkdownToRuns(m.groups[15]!!.value, inherited.copy(italic = true)))
            }
            lastIdx = m.range.last + 1
        }
        if (lastIdx < raw.length) {
            runs.add(TextRun(text = raw.substring(lastIdx), marks = inherited))
        }
        return mergeAdjacentRuns(runs)
    }

    private data class ParsedListLine(
        val style: BlockListStyle,
        val indent: Int,
        val checked: Boolean,
        val text: String
    )

    private fun parseListLine(line: String): ParsedListLine? {
        val indentChars = line.takeWhile { it == ' ' || it == '\t' }
        val indent = (indentChars.sumOf { if (it == '\t') 2 else 1 } / 2).coerceIn(0, 4)
        val t = line.trimStart()
        val chk = Regex("""^[-+*]\s+\[([ xX])\]\s*(.*)$""").matchEntire(t)
        if (chk != null) {
            return ParsedListLine(
                style = BlockListStyle.CHECKLIST,
                indent = indent,
                checked = chk.groupValues[1].equals("x", ignoreCase = true),
                text = chk.groupValues[2]
            )
        }
        if (t.startsWith("☐ ")) return ParsedListLine(BlockListStyle.CHECKLIST, indent, false, t.removePrefix("☐ "))
        if (t.startsWith("☑ ")) return ParsedListLine(BlockListStyle.CHECKLIST, indent, true, t.removePrefix("☑ "))
        val ord = Regex("""^\d+\.\s+(.*)$""").matchEntire(t)
        if (ord != null) return ParsedListLine(BlockListStyle.ORDERED, indent, false, ord.groupValues[1])
        val bul = Regex("""^(?:[-+*]|•)\s+(.*)$""").matchEntire(t)
        if (bul != null) return ParsedListLine(BlockListStyle.BULLET, indent, false, bul.groupValues[1])
        return null
    }

    fun fromMarkdown(
        markdown: String,
        existingDoc: PlumeDocument? = null,
        attachments: List<NoteAttachment> = emptyList()
    ): PlumeDocument {
        val existingHeadings = existingDoc?.let { InternalLinkHelper.extractHeadings(it) }.orEmpty()
        val usedIds = mutableSetOf<String>()
        fun pickHeadingId(level: Int, text: String): String {
            val slug = InternalLinkHelper.slugify(text)
            val match = existingHeadings.firstOrNull { it.blockId !in usedIds && it.level == level && it.text == text }
                ?: existingHeadings.firstOrNull { it.blockId !in usedIds && it.slug == slug }
            val chosen = match?.blockId ?: newBlockUuid()
            usedIds.add(chosen)
            return chosen
        }

        val lines = markdown.replace("\r\n", "\n").split('\n')
        val blocks = mutableListOf<PlumeBlock>()
        var i = 0
        val fenceRegex = Regex("""^ {0,3}(`{3,}|~{3,})(.*)$""")
        val headingRegex = Regex("""^\s{0,3}(#{1,6})\s+(.+?)\s*#*\s*$""")
        val dividerRegex = Regex("""^(?:---|\*\*\*|──────────)$""")
        val drawingRegex = Regex("""^!\[✏️\s*([^\]]*)\]\(\.?plume-assets/([\w.-]+)\)(?:<!--plume-draw:([\w.-]+)-->)?$""")
        val imageRegex = Regex("""^!\[([^\]]*)\]\(\.?plume-assets/([\w.-]+)\)$""")
        val audioRegex = Regex("""^\[🎵\s*([^\]]*)\]\(\.?plume-assets/([\w.-]+)\)$""")
        val tableSepRegex = Regex("""^\s*\|?(?:\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?\s*$""")

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }

            val fenceMatch = fenceRegex.matchEntire(line)
            if (fenceMatch != null) {
                val fenceChar = fenceMatch.groupValues[1][0]
                val fenceLen = fenceMatch.groupValues[1].length
                val language = fenceMatch.groupValues[2].trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size) {
                    val close = Regex("""^ {0,3}(`{3,}|~{3,})\s*$""").matchEntire(lines[i])
                    if (close != null && close.groupValues[1][0] == fenceChar && close.groupValues[1].length >= fenceLen) {
                        i++
                        break
                    }
                    codeLines.add(lines[i])
                    i++
                }
                blocks.add(CodeBlock(id = newBlockUuid(), language = language, code = codeLines.joinToString("\n")))
                continue
            }

            val headingMatch = headingRegex.matchEntire(line)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length.coerceIn(1, 6)
                val runs = parseInlineMarkdownToRuns(headingMatch.groupValues[2].trim())
                blocks.add(
                    HeadingBlock(
                        id = pickHeadingId(level, runsPlainText(runs)),
                        level = level,
                        runs = runs
                    )
                )
                i++
                continue
            }

            if (dividerRegex.matches(trimmed)) {
                blocks.add(DividerBlock(id = newBlockUuid()))
                i++
                continue
            }

            val drawMatch = drawingRegex.matchEntire(trimmed)
            if (drawMatch != null) {
                val previewName = drawMatch.groupValues[2]
                val drawName = drawMatch.groupValues[3]
                val att = attachments.firstOrNull { it.filename == previewName }
                blocks.add(
                    DrawingBlock(
                        id = newBlockUuid(),
                        attachmentId = att?.id ?: previewName,
                        previewFilename = previewName,
                        drawingFilename = drawName.ifBlank { att?.companionFilename.orEmpty() },
                        title = drawMatch.groupValues[1].trim(),
                        width = att?.width ?: 0,
                        height = att?.height ?: 0
                    )
                )
                i++
                continue
            }

            val imgMatch = imageRegex.matchEntire(trimmed)
            if (imgMatch != null) {
                val filename = imgMatch.groupValues[2]
                val att = attachments.firstOrNull { it.filename == filename }
                blocks.add(
                    ImageBlock(
                        id = newBlockUuid(),
                        attachmentId = att?.id ?: filename,
                        filename = filename,
                        caption = imgMatch.groupValues[1].takeIf { it != "Image" }.orEmpty(),
                        displayWidthPercent = att?.displayWidthPercent ?: 92
                    )
                )
                i++
                continue
            }

            val audioMatch = audioRegex.matchEntire(trimmed)
            if (audioMatch != null) {
                val filename = audioMatch.groupValues[2]
                val att = attachments.firstOrNull { it.filename == filename }
                blocks.add(
                    AudioBlock(
                        id = newBlockUuid(),
                        attachmentId = att?.id ?: filename,
                        filename = filename,
                        title = audioMatch.groupValues[1].trim(),
                        durationMs = att?.durationMs ?: 0L
                    )
                )
                i++
                continue
            }

            if (trimmed.startsWith("|") && i + 1 < lines.size && tableSepRegex.matches(lines[i + 1].trim())) {
                val rows = mutableListOf<TableRowData>()
                var rIdx = 0
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    val rawCells = lines[i].trim().removePrefix("|").removeSuffix("|").split(Regex("""(?<!\\)\|"""))
                    val isSep = rawCells.all { Regex("""^:?-{2,}:?$""").matches(it.trim()) }
                    if (!isSep) {
                        rows.add(
                            TableRowData(
                                id = newBlockUuid(),
                                isHeader = rIdx == 0,
                                cells = rawCells.map { cell ->
                                    TableCellData(
                                        id = newBlockUuid(),
                                        runs = parseInlineMarkdownToRuns(cell.trim().replace("\\|", "|"))
                                    )
                                }
                            )
                        )
                        rIdx++
                    }
                    i++
                }
                if (rows.isNotEmpty()) {
                    blocks.add(TableBlock(id = newBlockUuid(), rows = rows))
                    continue
                }
            }

            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines.add(lines[i].trim().removePrefix(">").removePrefix(" "))
                    i++
                }
                val first = quoteLines.firstOrNull()?.trim().orEmpty()
                val callout = Regex("""^\[!(NOTE|INFO|WARNING|TIP)\]$""", RegexOption.IGNORE_CASE).matchEntire(first)
                if (callout != null) {
                    val tone = when (callout.groupValues[1].uppercase()) {
                        "WARNING" -> CalloutTone.WARNING
                        "TIP" -> CalloutTone.TIP
                        else -> CalloutTone.INFO
                    }
                    blocks.add(
                        CalloutBlock(
                            id = newBlockUuid(),
                            tone = tone,
                            runs = parseInlineMarkdownToRuns(quoteLines.drop(1).joinToString("\n"))
                        )
                    )
                } else {
                    blocks.add(
                        QuoteBlock(
                            id = newBlockUuid(),
                            runs = parseInlineMarkdownToRuns(quoteLines.joinToString("\n"))
                        )
                    )
                }
                continue
            }

            val firstList = parseListLine(line)
            if (firstList != null) {
                val style = firstList.style
                val items = mutableListOf<ListItemData>()
                while (i < lines.size) {
                    val parsed = parseListLine(lines[i])
                    if (parsed == null || parsed.style != style) break
                    items.add(
                        ListItemData(
                            id = newBlockUuid(),
                            indent = parsed.indent,
                            checked = parsed.checked,
                            runs = parseInlineMarkdownToRuns(parsed.text)
                        )
                    )
                    i++
                }
                blocks.add(ListBlock(id = newBlockUuid(), style = style, items = items))
                continue
            }

            val paraLines = mutableListOf(line)
            i++
            while (i < lines.size) {
                val next = lines[i]
                val nextTrim = next.trim()
                if (nextTrim.isEmpty() ||
                    fenceRegex.matches(next) ||
                    headingRegex.matches(next) ||
                    dividerRegex.matches(nextTrim) ||
                    nextTrim.startsWith(">") ||
                    nextTrim.startsWith("|") ||
                    drawingRegex.matches(nextTrim) ||
                    imageRegex.matches(nextTrim) ||
                    audioRegex.matches(nextTrim) ||
                    parseListLine(next) != null
                ) {
                    break
                }
                paraLines.add(next)
                i++
            }
            blocks.add(
                ParagraphBlock(
                    id = newBlockUuid(),
                    runs = parseInlineMarkdownToRuns(paraLines.joinToString("\n"))
                )
            )
        }

        return PlumeDocument(
            schemaVersion = PLUME_DOCUMENT_SCHEMA_VERSION,
            blocks = blocks.ifEmpty { listOf(ParagraphBlock()) }
        )
    }

    fun toHtmlBody(doc: PlumeDocument): String {
        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

        fun runsHtml(runs: List<TextRun>): String = buildString {
            for (run in runs) {
                if (run.text.isEmpty()) continue
                var h = esc(run.text).replace("\n", "<br>")
                val m = run.marks
                if (m.code) {
                    h = "<code>$h</code>"
                } else {
                    if (m.bold) h = "<strong>$h</strong>"
                    if (m.italic) h = "<em>$h</em>"
                    if (m.underline) h = "<u>$h</u>"
                    if (m.strikethrough) h = "<s>$h</s>"
                    val styles = buildList {
                        if (!m.textColor.isNullOrBlank()) add("color:${esc(m.textColor)}")
                        if (!m.highlightColor.isNullOrBlank()) add("background-color:${esc(m.highlightColor)}")
                    }
                    if (styles.isNotEmpty()) h = "<span style=\"${styles.joinToString(";")}\">$h</span>"
                }
                if (m.link != null) {
                    h = "<a href=\"${esc(m.link.url)}\">$h</a>"
                }
                append(h)
            }
        }

        return buildString {
            for (block in doc.blocks) {
                when (block) {
                    is ParagraphBlock -> appendLine("<p>${runsHtml(block.runs)}</p>")
                    is HeadingBlock -> {
                        val lvl = block.level.coerceIn(1, 6)
                        appendLine("<h$lvl id=\"${esc(block.id)}\">${runsHtml(block.runs)}</h$lvl>")
                    }
                    is ListBlock -> {
                        val tag = if (block.style == BlockListStyle.ORDERED) "ol" else "ul"
                        appendLine("<$tag>")
                        for (item in block.items) {
                            val box = if (block.style == BlockListStyle.CHECKLIST) {
                                if (item.checked) "☑ " else "☐ "
                            } else ""
                            appendLine("  <li>$box${runsHtml(item.runs)}</li>")
                        }
                        appendLine("</$tag>")
                    }
                    is TableBlock -> {
                        appendLine("<table><tbody>")
                        block.rows.forEachIndexed { idx, row ->
                            val cellTag = if (row.isHeader || idx == 0) "th" else "td"
                            append("<tr>")
                            row.cells.forEach { cell -> append("<$cellTag>${runsHtml(cell.runs)}</$cellTag>") }
                            appendLine("</tr>")
                        }
                        appendLine("</tbody></table>")
                    }
                    is QuoteBlock -> appendLine("<blockquote>${runsHtml(block.runs)}</blockquote>")
                    is CalloutBlock -> appendLine("<blockquote class=\"callout\">${runsHtml(block.runs)}</blockquote>")
                    is CodeBlock -> appendLine("<pre><code>${esc(block.code)}</code></pre>")
                    is DividerBlock -> appendLine("<hr />")
                    is ImageBlock -> appendLine("<p>[Image: ${esc(block.caption.ifBlank { block.filename })}]</p>")
                    is AudioBlock -> appendLine("<p>🎵 ${esc(block.title.ifBlank { block.filename })}</p>")
                    is DrawingBlock -> appendLine("<p>✏️ ${esc(block.title.ifBlank { "Dessin" })}</p>")
                }
            }
        }
    }
}
