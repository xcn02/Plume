package com.example.data.sync

import com.example.data.model.NoteEntity
import com.example.data.model.NoteType
import com.example.ui.components.RichSpan
import com.example.ui.components.RichTextCodec

internal object SafMarkdown {
    fun isFormattedSimple(note: NoteEntity): Boolean =
        !note.isVaulted && note.type == NoteType.SIMPLE &&
            RichTextCodec.decodeSpans(note.formattingJson).any { it.start < note.content.length && it.end > 0 }

    fun render(note: NoteEntity): String {
        val body = NoteExportFormatter.simpleRichTextToMarkdown(
            note.content, RichTextCodec.decodeSpans(note.formattingJson), includeHtml = false
        )
        val title = note.title.trim()
        return if (title.isEmpty()) body else "# $title\n\n$body"
    }

    /** Rebuilds spans from the current file. Block syntax that has no visual span stays in the text. */
    fun parse(markdown: String): Pair<String, String> {
        val text = StringBuilder()
        val spans = mutableListOf<RichSpan>()
        var inFence = false
        val lines = markdown.split('\n')
        lines.forEachIndexed { index, line ->
            val start = text.length
            val fence = line.trimStart().startsWith("```") || line.trimStart().startsWith("~~~")
            if (inFence || fence) {
                text.append(line)
            } else {
                val heading = headingPattern.find(line)
                val inline = if (heading == null) line else line.substring(heading.range.last + 1)
                var end = 0
                inlinePattern.findAll(inline).forEach { match ->
                    text.append(inline.substring(end, match.range.first))
                    val spanStart = text.length
                    val marker = match.groupValues[1]
                    text.append(match.groupValues[2])
                    spans.add(RichSpan(
                        start = spanStart,
                        end = text.length,
                        bold = marker.startsWith("**") || marker.startsWith("__"),
                        italic = marker == "*" || marker == "_" || marker.length == 3 && marker != "~~~",
                        strikethrough = marker == "~~"
                    ))
                    end = match.range.last + 1
                }
                text.append(inline.substring(end))
                if (heading != null && text.length > start) {
                    spans.add(RichSpan(start, text.length, fontScale = if (heading.groupValues[1] == "#") 1.5f else 1.25f))
                }
            }
            if (fence) inFence = !inFence
            if (index < lines.lastIndex) text.append('\n')
        }
        return text.toString() to RichTextCodec.encodeSpans(spans)
    }

    private val headingPattern = Regex("^(#{1,6})[ \\t]+")
    private val inlinePattern = Regex("""(?<!\\)(\*\*\*|___|\*\*|__|~~|\*|_)(?!\s)(.+?)(?<!\s)\1""")
}
