package com.example.ui.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.NoteType

data class ChecklistLine(
    val lineIndex: Int,
    val checked: Boolean,
    val text: String,
    val indent: String = "",
    val markdownSyntax: Boolean = true
)

data class ChecklistPreviewItem(
    val checked: Boolean,
    val text: String
)

data class ChecklistStats(
    val checked: Int,
    val total: Int,
    val previewItems: List<ChecklistPreviewItem>
)

object ChecklistHelper {

    fun isChecklistLine(line: String): Boolean {
        val trimmed = line.trimStart()
        return trimmed.startsWith("☐ ") ||
            trimmed.startsWith("☑ ") ||
            trimmed.startsWith("- [ ] ") ||
            trimmed.startsWith("- [x] ", ignoreCase = true) ||
            trimmed == "☐" ||
            trimmed == "☑" ||
            trimmed == "- [ ]" ||
            trimmed.equals("- [x]", ignoreCase = true)
    }

    fun hasChecklistContent(content: String): Boolean {
        if (content.isBlank()) return false
        return content.lineSequence().any { isChecklistLine(it) }
    }

    fun parseLine(lineIndex: Int, line: String, defaultMarkdown: Boolean): ChecklistLine? {
        val indentLen = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) line.length else it }
        val indent = line.substring(0, indentLen)
        val trimmed = line.substring(indentLen)
        return when {
            trimmed.startsWith("- [ ] ") -> ChecklistLine(lineIndex, false, trimmed.removePrefix("- [ ] "), indent, true)
            trimmed == "- [ ]" -> ChecklistLine(lineIndex, false, "", indent, true)
            trimmed.startsWith("- [x] ", ignoreCase = true) ->
                ChecklistLine(lineIndex, true, trimmed.substring(6), indent, true)
            trimmed.equals("- [x]", ignoreCase = true) ->
                ChecklistLine(lineIndex, true, "", indent, true)
            trimmed.startsWith("☐ ") -> ChecklistLine(lineIndex, false, trimmed.removePrefix("☐ "), indent, false)
            trimmed == "☐" -> ChecklistLine(lineIndex, false, "", indent, false)
            trimmed.startsWith("☑ ") -> ChecklistLine(lineIndex, true, trimmed.removePrefix("☑ "), indent, false)
            trimmed == "☑" -> ChecklistLine(lineIndex, true, "", indent, false)
            else -> null
        }
    }

    fun formatLine(item: ChecklistLine): String {
        val prefix = if (item.markdownSyntax) {
            if (item.checked) "- [x] " else "- [ ] "
        } else {
            if (item.checked) "☑ " else "☐ "
        }
        return "${item.indent}$prefix${item.text}"
    }

    fun parseAllLines(content: String, noteType: NoteType): List<ChecklistLine> {
        val defaultMd = noteType == NoteType.MARKDOWN
        return content.lines().mapIndexedNotNull { idx, line ->
            parseLine(idx, line, defaultMd)
        }
    }

    fun ensureChecklistContent(content: String, noteType: NoteType): String {
        val defaultMd = noteType == NoteType.MARKDOWN
        val prefix = if (defaultMd) "- [ ] " else "☐ "
        if (content.isBlank()) return prefix
        val lines = content.lines()
        val hasAny = lines.any { isChecklistLine(it) }
        if (hasAny) return content
        return lines.joinToString("\n") { line ->
            val trimmed = line.trimStart()
            if (trimmed.isEmpty()) {
                ""
            } else {
                val indentLen = line.length - trimmed.length
                val indent = line.substring(0, indentLen)
                val body = when {
                    trimmed.startsWith("- ") -> trimmed.removePrefix("- ")
                    trimmed.startsWith("* ") -> trimmed.removePrefix("* ")
                    trimmed.startsWith("• ") -> trimmed.removePrefix("• ")
                    else -> trimmed
                }
                "$indent$prefix$body"
            }
        }
    }

    fun toggleItemAtLine(content: String, lineIndex: Int): String {
        val lines = content.lines().toMutableList()
        if (lineIndex !in lines.indices) return content
        val parsed = parseLine(lineIndex, lines[lineIndex], true) ?: return content
        lines[lineIndex] = formatLine(parsed.copy(checked = !parsed.checked))
        return lines.joinToString("\n")
    }

    fun updateItemTextAtLine(content: String, lineIndex: Int, newText: String): String {
        val cleanText = newText.replace("\n", " ")
        val lines = content.lines().toMutableList()
        if (lineIndex !in lines.indices) return content
        val parsed = parseLine(lineIndex, lines[lineIndex], true) ?: return content
        lines[lineIndex] = formatLine(parsed.copy(text = cleanText))
        return lines.joinToString("\n")
    }

    fun insertItemAfterLine(content: String, afterLineIndex: Int?, noteType: NoteType): Pair<String, Int> {
        val defaultMd = noteType == NoteType.MARKDOWN
        val lines = if (content.isEmpty()) mutableListOf() else content.lines().toMutableList()
        val templateMd = if (afterLineIndex != null && afterLineIndex in lines.indices) {
            parseLine(afterLineIndex, lines[afterLineIndex], defaultMd)?.markdownSyntax ?: defaultMd
        } else {
            parseAllLines(content, noteType).lastOrNull()?.markdownSyntax ?: defaultMd
        }
        val newLine = if (templateMd) "- [ ] " else "☐ "
        val insertIdx = if (afterLineIndex != null && afterLineIndex in lines.indices) {
            afterLineIndex + 1
        } else {
            lines.size
        }
        lines.add(insertIdx, newLine)
        return lines.joinToString("\n") to insertIdx
    }

    fun removeItemAtLine(content: String, lineIndex: Int): String {
        val lines = content.lines().toMutableList()
        if (lineIndex !in lines.indices) return content
        lines.removeAt(lineIndex)
        return lines.joinToString("\n")
    }

    fun uncheckAll(content: String): String {
        return content.lines().mapIndexed { idx, line ->
            val parsed = parseLine(idx, line, true)
            if (parsed != null && parsed.checked) formatLine(parsed.copy(checked = false)) else line
        }.joinToString("\n")
    }

    fun deleteChecked(content: String): String {
        return content.lines().filterIndexed { idx, line ->
            val parsed = parseLine(idx, line, true)
            parsed == null || !parsed.checked
        }.joinToString("\n")
    }

    fun countChecklistStats(content: String): ChecklistStats {
        if (content.isBlank()) return ChecklistStats(0, 0, emptyList())
        val items = content.lines().mapIndexedNotNull { idx, line -> parseLine(idx, line, true) }
        if (items.isEmpty()) return ChecklistStats(0, 0, emptyList())
        val checked = items.count { it.checked }
        val preview = items.take(4).map { ChecklistPreviewItem(it.checked, it.text) }
        return ChecklistStats(checked = checked, total = items.size, previewItems = preview)
    }

    /**
     * When the user types a single newline '\n' in a text field right after a checklist or bullet line,
     * auto-continues the prefix on the next line — or exits the list if the current item was empty.
     */
    fun applyListAutoContinuation(oldValue: TextFieldValue, newValue: TextFieldValue): TextFieldValue? {
        val oldText = oldValue.text
        val newText = newValue.text
        if (newText.length != oldText.length + 1) return null
        val cursor = newValue.selection.start
        if (!newValue.selection.collapsed || cursor <= 0 || cursor > newText.length) return null
        if (newText[cursor - 1] != '\n') return null

        val insertedAt = cursor - 1
        // Verify everything before and after the inserted '\n' matches oldText
        if (oldText.substring(0, insertedAt) != newText.substring(0, insertedAt)) return null
        if (oldText.substring(insertedAt) != newText.substring(cursor)) return null

        val prevLineStart = oldText.lastIndexOf('\n', insertedAt - 1).let { if (it < 0) 0 else it + 1 }
        val prevLineBeforeCursor = oldText.substring(prevLineStart, insertedAt)
        val indentLen = prevLineBeforeCursor.indexOfFirst { !it.isWhitespace() }
            .let { if (it < 0) prevLineBeforeCursor.length else it }
        val indent = prevLineBeforeCursor.substring(0, indentLen)
        val trimmed = prevLineBeforeCursor.substring(indentLen)

        val continuationPrefix: String?
        val currentPrefixOnly: Boolean
        when {
            trimmed.startsWith("- [ ] ") || trimmed == "- [ ]" -> {
                continuationPrefix = "$indent- [ ] "
                currentPrefixOnly = trimmed.removePrefix("- [ ]").isBlank()
            }
            trimmed.startsWith("- [x] ", ignoreCase = true) || trimmed.equals("- [x]", ignoreCase = true) -> {
                continuationPrefix = "$indent- [ ] "
                currentPrefixOnly = trimmed.drop(5).isBlank()
            }
            trimmed.startsWith("☐ ") || trimmed == "☐" -> {
                continuationPrefix = "${indent}☐ "
                currentPrefixOnly = trimmed.removePrefix("☐").isBlank()
            }
            trimmed.startsWith("☑ ") || trimmed == "☑" -> {
                continuationPrefix = "${indent}☐ "
                currentPrefixOnly = trimmed.removePrefix("☑").isBlank()
            }
            trimmed.startsWith("• ") || trimmed == "•" -> {
                continuationPrefix = "${indent}• "
                currentPrefixOnly = trimmed.removePrefix("•").isBlank()
            }
            trimmed.startsWith("- ") || trimmed == "-" -> {
                continuationPrefix = "$indent- "
                currentPrefixOnly = trimmed.removePrefix("-").isBlank()
            }
            trimmed.startsWith("* ") || trimmed == "*" -> {
                continuationPrefix = "$indent* "
                currentPrefixOnly = trimmed.removePrefix("*").isBlank()
            }
            Regex("^(\\d+)\\.\\s.*").matches(trimmed) || Regex("^(\\d+)\\.$").matches(trimmed) -> {
                val num = trimmed.substringBefore(".").toIntOrNull()
                if (num != null) {
                    continuationPrefix = "$indent${num + 1}. "
                    currentPrefixOnly = trimmed.substringAfter(".").isBlank()
                } else {
                    continuationPrefix = null
                    currentPrefixOnly = false
                }
            }
            else -> {
                continuationPrefix = null
                currentPrefixOnly = false
            }
        }

        if (continuationPrefix == null) return null

        return if (currentPrefixOnly) {
            // Clear the empty list marker on the previous line and keep a clean line
            val resultText = oldText.substring(0, prevLineStart) + oldText.substring(insertedAt)
            TextFieldValue(text = resultText, selection = TextRange(prevLineStart))
        } else {
            val resultText = newText.substring(0, cursor) + continuationPrefix + newText.substring(cursor)
            TextFieldValue(text = resultText, selection = TextRange(cursor + continuationPrefix.length))
        }
    }
}
